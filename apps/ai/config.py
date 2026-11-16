import os
from dataclasses import dataclass


DEFAULT_MAX_REQUEST_BYTES = 262144
MAX_CONFIG_REQUEST_BYTES = 2 * 1024 * 1024


def _as_bool(value: str | None, default: bool = False) -> bool:
    if value is None:
        return default
    return value.strip().lower() in {"1", "true", "yes", "on"}


def _as_int(value: str | None, default: int) -> int:
    try:
        return int(value) if value is not None and value.strip() else default
    except ValueError:
        return default


def _as_request_limit(
    value: str | None,
    default: int = DEFAULT_MAX_REQUEST_BYTES,
    max_bound: int = MAX_CONFIG_REQUEST_BYTES,
) -> int:
    try:
        if value is None or not value.strip():
            return default
        val = int(value)
        if val <= 0 or val > max_bound:
            return default
        return val
    except ValueError:
        return default


@dataclass(frozen=True)
class Settings:
    ai_enabled: bool
    ocr_enabled: bool
    ai_provider: str
    ai_api_key: str
    ai_service_token: str
    ai_base_url: str
    ai_model_chat: str
    ai_model_ocr: str
    ai_timeout_ms: int
    ai_max_retries: int
    ai_provider_attempt_timeout_ms: int
    ai_provider_total_timeout_ms: int
    ai_provider_max_retries: int
    ai_max_request_bytes: int = DEFAULT_MAX_REQUEST_BYTES
    ai_require_zero_retention: bool = True
    ai_allow_unverified_retention: bool = False
    ai_openai_zdr_approved: bool = False
    ai_tts_mock_enabled: bool = False
    vaipe_enabled: bool = False
    vaipe_research_root: str = ""
    vaipe_python: str = ""
    vaipe_device: str = "cpu"

    @property
    def has_api_key(self) -> bool:
        return bool(self.ai_api_key.strip())


def load_settings() -> Settings:
    attempt_timeout = _as_int(
        os.getenv("AI_PROVIDER_ATTEMPT_TIMEOUT_MS"),
        _as_int(os.getenv("AI_TIMEOUT_MS"), 4000),
    )
    total_timeout = _as_int(os.getenv("AI_PROVIDER_TOTAL_TIMEOUT_MS"), 13000)
    max_retries = _as_int(
        os.getenv("AI_PROVIDER_MAX_RETRIES"),
        _as_int(os.getenv("AI_MAX_RETRIES"), 2),
    )
    max_request_bytes = _as_request_limit(os.getenv("AI_MAX_REQUEST_BYTES"), DEFAULT_MAX_REQUEST_BYTES)

    return Settings(
        ai_enabled=_as_bool(os.getenv("AI_ENABLED"), False),
        ocr_enabled=_as_bool(os.getenv("OCR_ENABLED"), False),
        ai_provider=os.getenv("AI_PROVIDER", "gemini").strip() or "gemini",
        ai_api_key=os.getenv("AI_API_KEY", ""),
        ai_service_token=os.getenv("AI_SERVICE_TOKEN", "").strip(),
        ai_base_url=os.getenv("AI_BASE_URL", "https://generativelanguage.googleapis.com/v1beta/models").strip()
        or "https://generativelanguage.googleapis.com/v1beta/models",
        ai_model_chat=os.getenv("AI_MODEL_CHAT", "gemini-2.5-flash").strip() or "gemini-2.5-flash",
        ai_model_ocr=os.getenv("AI_MODEL_OCR", "gemini-2.5-flash").strip() or "gemini-2.5-flash",
        ai_timeout_ms=_as_int(os.getenv("AI_TIMEOUT_MS"), 15000),
        ai_max_retries=_as_int(os.getenv("AI_MAX_RETRIES"), 2),
        ai_provider_attempt_timeout_ms=attempt_timeout,
        ai_provider_total_timeout_ms=total_timeout,
        ai_provider_max_retries=max_retries,
        ai_max_request_bytes=max_request_bytes,
        ai_require_zero_retention=_as_bool(os.getenv("AI_REQUIRE_ZERO_RETENTION"), True),
        ai_allow_unverified_retention=_as_bool(os.getenv("AI_ALLOW_UNVERIFIED_RETENTION"), False),
        ai_openai_zdr_approved=_as_bool(os.getenv("AI_OPENAI_ZDR_APPROVED"), False),
        ai_tts_mock_enabled=_as_bool(os.getenv("AI_TTS_MOCK_ENABLED"), False),
        vaipe_enabled=_as_bool(os.getenv("VAIPE_ENABLED"), False),
        vaipe_research_root=os.getenv("VAIPE_RESEARCH_ROOT", ""),
        vaipe_python=os.getenv("VAIPE_PYTHON", ""),
        vaipe_device=os.getenv("VAIPE_DEVICE", "cpu"),
    )


settings = load_settings()
