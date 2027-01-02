import json
import re
import time
import urllib.error
import urllib.request
from typing import Any

from config import settings


class AiProviderError(RuntimeError):
    pass


class NonRetryableAiProviderError(AiProviderError):
    pass


class UnreadableAiOutputError(NonRetryableAiProviderError):
    """The model answered, but not with a JSON object. Asking once more usually helps."""


_EMAIL_REGEX = re.compile(
    r'\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b'
)

_PHONE_INTL_REGEX = re.compile(
    r'(?<!\w)(?:'
    r'\(\+\d{1,4}\)[\s\.\-]*\(\d{1,4}\)(?:[\s\.\-]*\d){4,12}|'
    r'\(\+\d{1,4}\)(?:[\s\.\-]*\d){6,14}|'
    r'\+\d{1,4}[\s\.\-]*\(\d{1,4}\)(?:[\s\.\-]*\d){4,12}|'
    r'\+\d{1,4}(?:[\s\.\-]*\d){6,14}'
    r')\b'
)

_PHONE_DOMESTIC_REGEX = re.compile(
    r'(?<!\d)(?:'
    r'\(0\d{1,3}\)(?:[\s\.\-]*\d){6,9}|'
    r'\(0\)(?:[\s\.\-]*\d){9,10}|'
    r'0(?:[\s\.\-]*\d){9,10}'
    r')(?!\d)'
)

_PHONE_HOTLINE_REGEX = re.compile(
    r'(?<!\d)(?:'
    r'\((?:1800|1900)\)(?:[\s\.\-]*\d){4,8}|'
    r'(?:1800|1900)(?:[\s\.\-]*\d){4,8}'
    r')(?!\d)'
)

_ID_REGEX = re.compile(
    r'(?i)\b('
    r'(?:s[ốoô]\s+)?'
    r'(?:cmnd|cccd|'
    r'(?:căn|can|cân)\s*(?:cước|cuoc|cươc|cưoc|cưóc|cuớc)(?:\s*(?:công|cong)\s*(?:dân|dan))?|'
    r'(?:định|dinh|dịnh|đinh)\s*danh(?:\s*(?:cá|ca)\s*(?:nhân|nhan))?|'
    r'identity(?:\s*id|\s*number|\s*card)?|national\s*(?:id|number|card)|'
    r'citizen\s*(?:id|number|card)|id\s*card|id)'
    r')'
    r'([\s:#\-=]+)'
    r'((?<!\d)(?:\d{12}|\d{3}[\s\-]\d{3}[\s\-]\d{3}[\s\-]\d{3}|\d{4}[\s\-]\d{4}[\s\-]\d{4}|\d{9}|\d{3}[\s\-]\d{3}[\s\-]\d{3})(?!\d))'
)


def sanitize_user_input(text: str) -> str:
    if not isinstance(text, str):
        raise AiProviderError("user_input must be a string.")

    text = _EMAIL_REGEX.sub("[REDACTED_EMAIL]", text)
    text = _PHONE_INTL_REGEX.sub("[REDACTED_PHONE]", text)
    text = _PHONE_DOMESTIC_REGEX.sub("[REDACTED_PHONE]", text)
    text = _PHONE_HOTLINE_REGEX.sub("[REDACTED_PHONE]", text)
    text = _ID_REGEX.sub(r"\1\2[REDACTED_ID]", text)
    return text


def _strip_unsupported_schema_keys(schema: dict[str, Any]) -> dict[str, Any]:
    if not isinstance(schema, dict):
        return schema
    cleaned = {}
    for k, v in schema.items():
        if k == "additionalProperties":
            continue
        if isinstance(v, dict):
            cleaned[k] = _strip_unsupported_schema_keys(v)
        elif isinstance(v, list):
            cleaned[k] = [_strip_unsupported_schema_keys(i) if isinstance(i, dict) else i for i in v]
        else:
            cleaned[k] = v
    return cleaned


def call_structured_response(
    *,
    model: str,
    instructions: str,
    user_input: str,
    schema_name: str,
    schema: dict[str, Any],
    total_timeout_ms: int | None = None,
) -> dict[str, Any]:
    if not isinstance(user_input, str):
        raise AiProviderError("user_input must be a string.")

    if not settings.has_api_key:
        raise AiProviderError("AI_API_KEY is missing.")

    require_zero_retention = getattr(settings, "ai_require_zero_retention", True)
    allow_unverified_retention = getattr(settings, "ai_allow_unverified_retention", False)

    sanitized_input = sanitize_user_input(user_input)

    if settings.ai_provider == "gemini":
        if require_zero_retention and not allow_unverified_retention:
            raise NonRetryableAiProviderError(
                "Gemini provider does not support verified zero-retention data controls."
            )
        gemini_schema = _strip_unsupported_schema_keys(schema)
        payload = {
            "contents": [{"role": "user", "parts": [{"text": sanitized_input}]}],
            "systemInstruction": {"parts": [{"text": instructions}]},
            "generationConfig": {
                "responseMimeType": "application/json",
                "responseSchema": gemini_schema
            }
        }
    elif settings.ai_provider == "openai":
        if require_zero_retention and not getattr(settings, "ai_openai_zdr_approved", False):
            raise NonRetryableAiProviderError(
                "OpenAI Zero Data Retention has not been approved for this project."
            )
        payload = {
            "model": model,
            "instructions": instructions,
            "input": sanitized_input,
            "store": False,
            "text": {
                "format": {
                    "type": "json_schema",
                    "name": schema_name,
                    "schema": schema,
                    "strict": True,
                }
            },
        }
    else:
        raise AiProviderError(f"Unsupported AI_PROVIDER: {settings.ai_provider}")

    last_error: Exception | None = None
    max_retries = getattr(settings, "ai_provider_max_retries", getattr(settings, "ai_max_retries", 2))
    attempts = max(1, max_retries + 1)
    per_attempt_ms = getattr(
        settings,
        "ai_provider_attempt_timeout_ms",
        getattr(settings, "ai_timeout_ms", 4000),
    )
    total_ms = getattr(settings, "ai_provider_total_timeout_ms", 13000)
    if total_timeout_ms is not None:
        total_ms = min(total_ms, total_timeout_ms)
    per_attempt_seconds = max(0.001, per_attempt_ms / 1000.0)
    deadline = time.monotonic() + max(0.001, total_ms / 1000.0)

    unreadable = False
    for attempt in range(attempts):
        remaining = deadline - time.monotonic()
        if remaining <= 0:
            break
        timeout_for_attempt = min(per_attempt_seconds, remaining)

        try:
            if settings.ai_provider == "gemini":
                return _post_gemini(payload, model, timeout=timeout_for_attempt)
            else:
                return _post_json(payload, timeout=timeout_for_attempt)
        except UnreadableAiOutputError as error:
            # Each try is paid for, so only one more, within the same deadline.
            if unreadable:
                raise
            unreadable = True
            last_error = error
        except NonRetryableAiProviderError:
            raise
        except AiProviderError as error:
            last_error = error
            if attempt < attempts - 1:
                remaining = deadline - time.monotonic()
                delay = 0.4 * (attempt + 1)
                if remaining <= delay:
                    break
                time.sleep(delay)

    if last_error:
        raise last_error
    raise AiProviderError("AI provider request deadline exceeded.")


def _post_gemini(
    payload: dict[str, Any],
    model: str,
    timeout: float | None = None,
) -> dict[str, Any]:
    base_url = settings.ai_base_url.rstrip("/")
    url = f"{base_url}/{model}:generateContent"
    if timeout is None:
        timeout = getattr(
            settings,
            "ai_provider_attempt_timeout_ms",
            getattr(settings, "ai_timeout_ms", 4000),
        ) / 1000.0
    
    request = urllib.request.Request(
        url,
        data=json.dumps(payload).encode("utf-8"),
        headers={
            "x-goog-api-key": settings.ai_api_key,
            "Content-Type": "application/json",
        },
        method="POST",
    )

    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            body = response.read().decode("utf-8")
    except urllib.error.HTTPError as error:
        if 400 <= error.code < 500 and error.code not in (408, 429):
            raise NonRetryableAiProviderError(f"Gemini API HTTP {error.code}") from error
        raise AiProviderError(f"Gemini API HTTP {error.code}") from error
    except urllib.error.URLError as error:
        raise AiProviderError(f"Gemini API connection failed: {error.reason}") from error
    except TimeoutError as error:
        raise AiProviderError("Gemini API request timed out.") from error

    try:
        data = json.loads(body)
    except json.JSONDecodeError as error:
        raise NonRetryableAiProviderError("Gemini API returned invalid JSON.") from error

    try:
        output_text = data.get("candidates", [])[0].get("content", {}).get("parts", [])[0].get("text", "")
    except (IndexError, AttributeError, TypeError):
        raise NonRetryableAiProviderError("Gemini API response did not include valid output text.")

    if not isinstance(output_text, str) or not output_text.strip():
        raise NonRetryableAiProviderError("Gemini API response output text was empty.")

    try:
        parsed = json.loads(output_text)
    except json.JSONDecodeError as error:
        raise UnreadableAiOutputError("Gemini API output did not match JSON contract.") from error

    if not isinstance(parsed, dict):
        raise UnreadableAiOutputError("Gemini API output root must be a JSON object.")
    return parsed


def _post_json(payload: dict[str, Any], timeout: float | None = None) -> dict[str, Any]:
    if timeout is None:
        timeout = getattr(
            settings,
            "ai_provider_attempt_timeout_ms",
            getattr(settings, "ai_timeout_ms", 4000),
        ) / 1000.0

    request = urllib.request.Request(
        settings.ai_base_url,
        data=json.dumps(payload).encode("utf-8"),
        headers={
            "Authorization": f"Bearer {settings.ai_api_key}",
            "Content-Type": "application/json",
        },
        method="POST",
    )

    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            body = response.read().decode("utf-8")
    except urllib.error.HTTPError as error:
        if 400 <= error.code < 500 and error.code not in (408, 429):
            raise NonRetryableAiProviderError(f"AI provider HTTP {error.code}") from error
        raise AiProviderError(f"AI provider HTTP {error.code}") from error
    except urllib.error.URLError as error:
        raise AiProviderError(f"AI provider connection failed: {error.reason}") from error
    except TimeoutError as error:
        raise AiProviderError("AI provider request timed out.") from error

    try:
        data = json.loads(body)
    except json.JSONDecodeError as error:
        raise NonRetryableAiProviderError("AI provider returned invalid JSON.") from error

    output_text = _extract_output_text(data)
    try:
        parsed = json.loads(output_text)
    except json.JSONDecodeError as error:
        raise UnreadableAiOutputError("AI provider output did not match JSON contract.") from error

    if not isinstance(parsed, dict):
        raise UnreadableAiOutputError("AI provider output root must be a JSON object.")
    return parsed


def _extract_output_text(data: dict[str, Any]) -> str:
    direct = data.get("output_text")
    if isinstance(direct, str) and direct.strip():
        return direct

    for item in data.get("output", []):
        if not isinstance(item, dict):
            continue
        for content in item.get("content", []):
            if not isinstance(content, dict):
                continue
            text = content.get("text")
            if isinstance(text, str) and text.strip():
                return text

    raise NonRetryableAiProviderError("AI provider response did not include output text.")
