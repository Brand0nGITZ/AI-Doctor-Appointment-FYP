from __future__ import annotations

import json
import os
import tempfile
from functools import lru_cache
from pathlib import Path

from fastapi import FastAPI, File, HTTPException, UploadFile
from paddleocr import PaddleOCR

MAX_BYTES = 10 * 1024 * 1024
ALLOWED_TYPES = {"application/pdf", "image/jpeg", "image/png"}

app = FastAPI(title="CareLink PaddleOCR service", version="0.1.0")


@lru_cache(maxsize=1)
def model() -> PaddleOCR:
    return PaddleOCR(
        use_doc_orientation_classify=False,
        use_doc_unwarping=False,
        use_textline_orientation=False,
    )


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
            all_text.extend(texts)
            pages.append({"page": page_number, "lines": texts, "confidence": scores})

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
