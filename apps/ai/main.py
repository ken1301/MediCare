from fastapi import Depends, FastAPI
import uvicorn

from auth import require_service_token
from config import settings
from request_limits import RequestLimitMiddleware
from routers import chat, ocr, voice
from vaipe_client import MAX_IMAGE_REQUEST_BYTES

app = FastAPI(title="MediCare AI Service")
app.add_middleware(RequestLimitMiddleware, max_request_bytes=settings.ai_max_request_bytes,
                   image_request_bytes=MAX_IMAGE_REQUEST_BYTES)

MAX_REQUEST_BYTES = settings.ai_max_request_bytes

app.include_router(chat.router, prefix="/ai", tags=["Chat"], dependencies=[Depends(require_service_token)])
app.include_router(ocr.router, prefix="/ai/ocr", tags=["OCR"], dependencies=[Depends(require_service_token)])
app.include_router(voice.router, prefix="/ai/voice", tags=["Voice"], dependencies=[Depends(require_service_token)])


@app.get("/", dependencies=[Depends(require_service_token)])
def read_root():
    return {
        "message": "AI Service is running",
        "provider": settings.ai_provider,
        "ai_enabled": settings.ai_enabled,
        "ocr_enabled": settings.ocr_enabled,
        "has_api_key": settings.has_api_key,
    }


if __name__ == "__main__":
    uvicorn.run("main:app", host="0.0.0.0", port=8000, reload=True)
