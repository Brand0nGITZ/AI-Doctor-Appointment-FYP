from __future__ import annotations

import json
import os
import tempfile
from functools import lru_cache
from pathlib import Path
from statistics import median

from fastapi import FastAPI, File, HTTPException, UploadFile
from paddleocr import PaddleOCR

MAX_BYTES = 10 * 1024 * 1024
ALLOWED_TYPES = {"application/pdf", "image/jpeg", "image/png"}

app = FastAPI(title="CareLink PaddleOCR service", version="0.1.0")


def _device() -> str:
    """Use the NVIDIA GPU when the GPU build of Paddle is installed and a GPU is present, otherwise the CPU."""
    configured = os.getenv("OCR_DEVICE")
    if configured:
        return configured
    import paddle
    return "gpu:0" if paddle.device.is_compiled_with_cuda() and paddle.device.cuda.device_count() > 0 else "cpu"


@lru_cache(maxsize=1)
def model() -> PaddleOCR:
    return PaddleOCR(
        device=_device(),
        text_detection_model_name=os.getenv("OCR_DETECTION_MODEL", "PP-OCRv5_mobile_det"),
        text_recognition_model_name=os.getenv("OCR_RECOGNITION_MODEL", "en_PP-OCRv5_mobile_rec"),
        use_doc_orientation_classify=False,
        use_doc_unwarping=False,
        use_textline_orientation=False,
        text_det_limit_side_len=int(os.getenv("OCR_MAX_SIDE", "1280")),
        text_recognition_batch_size=int(os.getenv("OCR_RECOGNITION_BATCH", "16")),
    )


@app.on_event("startup")
def warm_model() -> None:
    model()


def _aligned(payload: dict[str, object]) -> tuple[list[str], list[float], list[object]]:
    """Drop blank recognitions while keeping each text paired with its own score and box.

    PaddleOCR returns parallel lists, and blanks are common on text the recognition
    model cannot read (e.g. the Chinese column of a bilingual report).
    """
    raw_texts = payload.get("rec_texts") or []
    raw_scores = payload.get("rec_scores") or []
    raw_boxes = next((candidate for candidate in (payload.get(key) for key in ("rec_polys", "rec_boxes", "dt_polys"))
                      if candidate is not None and len(candidate) == len(raw_texts)), [])
    texts: list[str] = []
    scores: list[float] = []
    boxes: list[object] = []
    for index, value in enumerate(raw_texts):
        text = str(value).strip()
        if not text:
            continue
        texts.append(text)
        scores.append(float(raw_scores[index]) if index < len(raw_scores) else 0.0)
        boxes.append(raw_boxes[index] if index < len(raw_boxes) else None)
    return texts, scores, boxes


def _page_slope(boxes: list[object]) -> float:
    """Estimate how far a photographed page is rotated from the top edges of wide text lines."""
    slopes: list[float] = []
    for box in boxes:
        if not isinstance(box, (list, tuple)) or len(box) < 4 or not isinstance(box[0], (list, tuple)):
            continue
        (left_x, left_y), (right_x, right_y) = box[0][:2], box[1][:2]
        width = float(right_x) - float(left_x)
        height = max(float(point[1]) for point in box) - min(float(point[1]) for point in box)
        if width >= 40 and width >= height * 2:
            slopes.append((float(right_y) - float(left_y)) / width)
    slope = median(slopes) if slopes else 0.0
    return slope if abs(slope) <= 0.15 else 0.0


def _rows(texts: list[str], scores: list[float], boxes: list[object]) -> list[dict[str, object]]:
    slope = _page_slope(boxes)
    cells: list[dict[str, object]] = []
    for index, text in enumerate(texts):
        box = boxes[index] if index < len(boxes) else None
        if not isinstance(box, (list, tuple)) or len(box) < 4:
            continue
        if isinstance(box[0], (list, tuple)):
            points = [(float(point[0]), float(point[1])) for point in box]
        else:
            x1, y1, x2, y2 = map(float, box[:4])
            points = [(x1, y1), (x2, y1), (x2, y2), (x1, y2)]
        # Undo page rotation so rows and table columns line up in a tilted photo.
        xs = [x + slope * y for x, y in points]
        ys = [y - slope * x for x, y in points]
        left, top, right, bottom = min(xs), min(ys), max(xs), max(ys)
        cells.append({
            "text": text,
            "confidence": scores[index] if index < len(scores) else 0.0,
            "box": [left, top, right, bottom],
            "centerY": (top + bottom) / 2,
            "height": max(1.0, bottom - top),
        })
    if not cells:
        return [{"text": text, "cells": [{"text": text, "confidence": scores[index] if index < len(scores) else 0.0}]}
                for index, text in enumerate(texts)]

    threshold = max(8.0, median(cell["height"] for cell in cells) * 0.65)
    grouped: list[list[dict[str, object]]] = []
    for cell in sorted(cells, key=lambda item: (item["centerY"], item["box"][0])):
        target = next((row for row in reversed(grouped)
                       if abs(cell["centerY"] - sum(item["centerY"] for item in row) / len(row)) <= threshold), None)
        if target is None:
            grouped.append([cell])
        else:
            target.append(cell)

    rows: list[dict[str, object]] = []
    for row in grouped:
        ordered = sorted(row, key=lambda item: item["box"][0])
        public_cells = [{"text": item["text"], "confidence": item["confidence"], "box": item["box"]}
                        for item in ordered]
        rows.append({
            "text": " ".join(item["text"] for item in ordered),
            "confidence": sum(item["confidence"] for item in ordered) / len(ordered),
            "cells": public_cells,
        })
    return rows


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}


@app.post("/ocr")
async def extract(file: UploadFile = File(...)) -> dict[str, object]:
    if file.content_type not in ALLOWED_TYPES:
        raise HTTPException(415, "Only PDF, JPEG, and PNG reports are supported.")
    content = await file.read(MAX_BYTES + 1)
    if not content or len(content) > MAX_BYTES:
        raise HTTPException(413, "Medical report must be between 1 byte and 10 MB.")

    suffix = Path(file.filename or "report").suffix.lower()
    if suffix not in {".pdf", ".jpg", ".jpeg", ".png"}:
        suffix = ".pdf" if file.content_type == "application/pdf" else ".jpg"

    temporary_path = ""
    try:
        with tempfile.NamedTemporaryFile(delete=False, suffix=suffix) as temporary:
            temporary.write(content)
            temporary_path = temporary.name

        pages: list[dict[str, object]] = []
        all_text: list[str] = []
        for page_number, result in enumerate(model().predict(temporary_path), start=1):
            document = result.json
            payload = document.get("res", document)
            texts, scores, boxes = _aligned(payload)
            rows = _rows(texts, scores, boxes)
            all_text.extend(str(row["text"]) for row in rows)
            pages.append({"page": page_number, "lines": texts, "confidence": scores, "rows": rows})

        return {
            "text": "\n".join(all_text),
            "structuredData": json.dumps({"pages": pages}, ensure_ascii=False),
        }
    except HTTPException:
        raise
    except Exception as exception:
        raise HTTPException(422, "The document could not be processed by OCR.") from exception
    finally:
        if temporary_path:
            Path(temporary_path).unlink(missing_ok=True)
