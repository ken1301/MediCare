import base64
import binascii
import json
import os
import subprocess
import tempfile
import threading
from pathlib import Path

from fastapi import HTTPException

MAX_IMAGE_BYTES = 1_048_576
MAX_IMAGE_REQUEST_BYTES = 1_500_000
_inference_slot = threading.BoundedSemaphore(1)


def recognize_image(image_base64: str, settings) -> dict:
    if not settings.ocr_enabled or not settings.vaipe_enabled:
        raise HTTPException(503, "VAIPe image recognition is disabled.")
    if not settings.vaipe_research_root or not settings.vaipe_python:
        raise HTTPException(503, "VAIPe runtime is not configured.")
    root = Path(settings.vaipe_research_root).resolve()
    python = Path(settings.vaipe_python)
    model = root / "dataset/processed/vaipe-ocr-crops/paddleocr/fine-tune-rec64/inference-best"
    required = [python, root / "scripts/ocr-single-image.py", model / "inference.json", model / "inference.pdiparams"]
    if not all(path.is_file() for path in required):
        raise HTTPException(503, "VAIPe runtime or model files are missing.")
    try:
        image = base64.b64decode(image_base64, validate=True)
    except (ValueError, binascii.Error):
        raise HTTPException(400, "Invalid image encoding.") from None
    if not image or len(image) > MAX_IMAGE_BYTES:
        raise HTTPException(413, "Image must be at most 1 MiB.")
    if not (image.startswith(b"\xff\xd8\xff") or image.startswith(b"\x89PNG\r\n\x1a\n")):
        raise HTTPException(400, "Only JPEG and PNG images are accepted.")
    if not _inference_slot.acquire(blocking=False):
        raise HTTPException(503, "VAIPe is busy. Try again later.")
    try:
        # Neither inputs nor model output are retained after this request.
        with tempfile.TemporaryDirectory(prefix="medicare-vaipe-") as directory:
            image_path = Path(directory) / ("input.png" if image.startswith(b"\x89PNG") else "input.jpg")
            image_path.write_bytes(image)
            output_path = Path(directory) / "output.txt"
            env = dict(os.environ, PYTHONIOENCODING="utf-8", PYTHONDONTWRITEBYTECODE="1",
                       PADDLE_PDX_CACHE_HOME=str(root / "runtime/paddlex-cache"),
                       TEMP=directory, TMP=directory)
            with output_path.open("wb") as output:
                subprocess.run(
                    [str(python), str(Path(__file__).with_name("vaipe_worker.py")),
                     "--research-root", str(root), "--image", str(image_path),
                     "--device", settings.vaipe_device],
                    cwd=root, env=env, stdout=output, stderr=subprocess.DEVNULL,
                    check=True, timeout=90,
                )
            if output_path.stat().st_size > 2_000_000:
                raise ValueError("Oversized worker output")
            lines = output_path.read_text(encoding="utf-8").strip().splitlines()
            payload = json.loads(lines[-1])
            text = payload.get("text")
            if not isinstance(text, str) or len(text) > 10000:
                raise ValueError("Invalid worker output")
            return {"rawText": text, "engine": "vaipe-rec64"}
    except subprocess.TimeoutExpired:
        raise HTTPException(504, "VAIPe recognition timed out.") from None
    except (OSError, ValueError, IndexError, AttributeError, subprocess.CalledProcessError):
        raise HTTPException(502, "VAIPe could not process this image.") from None
    finally:
        _inference_slot.release()
