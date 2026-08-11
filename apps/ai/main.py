from fastapi import Depends, FastAPI, Request
from fastapi.responses import JSONResponse
import uvicorn

from auth import require_service_token
from config import settings
from routers import chat, ocr, voice

app = FastAPI(title="MediCare AI Service")

MAX_REQUEST_BYTES = 256 * 1024


@app.middleware("http")
async def reject_oversized_requests(request: Request, call_next):
    content_length = request.headers.get("content-length")
    if content_length is not None:
        try:
            if int(content_length) > MAX_REQUEST_BYTES:
                return JSONResponse(status_code=413, content={"detail": "Request body is too large."})
        except ValueError:
            return JSONResponse(status_code=400, content={"detail": "Invalid Content-Length header."})
    return await call_next(request)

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
