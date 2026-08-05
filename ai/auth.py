import secrets

from fastapi import Header, HTTPException, status

from config import settings


def require_service_token(authorization: str | None = Header(default=None)) -> None:
    """Require the backend-to-AI credential and fail closed when it is missing."""
    if not settings.ai_service_token:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="AI service authentication is not configured.",
        )

    expected = f"Bearer {settings.ai_service_token}"
    if not authorization or not secrets.compare_digest(authorization, expected):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid AI service credentials.",
        )
