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


@lru_cache(maxsize=1)
def model() -> PaddleOCR:
    return PaddleOCR(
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


def _rows(texts: list[str], scores: list[float], boxes: list[object]) -> list[dict[str, object]]:
    cells: list[dict[str, object]] = []
    for index, text in enumerate(texts):
        if index >= len(boxes):
            continue
        box = boxes[index]
        if not isinstance(box, (list, tuple)) or len(box) < 4:
            continue
        if isinstance(box[0], (list, tuple)):
            xs = [float(point[0]) for point in box]
            ys = [float(point[1]) for point in box]
            left, top, right, bottom = min(xs), min(ys), max(xs), max(ys)
        else:
            left, top, right, bottom = map(float, box[:4])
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
            texts = [str(value).strip() for value in payload.get("rec_texts", []) if str(value).strip()]
            scores = [float(value) for value in payload.get("rec_scores", [])]
            boxes = payload.get("rec_boxes") or payload.get("dt_polys") or []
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
