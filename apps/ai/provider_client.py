import json
import time
import urllib.error
import urllib.request
from typing import Any

from config import settings


class AiProviderError(RuntimeError):
    pass


class NonRetryableAiProviderError(AiProviderError):
    pass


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
) -> dict[str, Any]:
    if not settings.has_api_key:
        raise AiProviderError("AI_API_KEY is missing.")

    if settings.ai_provider == "gemini":
        gemini_schema = _strip_unsupported_schema_keys(schema)
        payload = {
            "contents": [{"role": "user", "parts": [{"text": user_input}]}],
            "systemInstruction": {"parts": [{"text": instructions}]},
            "generationConfig": {
                "responseMimeType": "application/json",
                "responseSchema": gemini_schema
            }
        }
    elif settings.ai_provider == "openai":
        payload = {
            "model": model,
            "instructions": instructions,
            "input": user_input,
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
    per_attempt_seconds = max(0.001, per_attempt_ms / 1000.0)
    deadline = time.monotonic() + max(0.001, total_ms / 1000.0)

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
        raise NonRetryableAiProviderError("Gemini API output did not match JSON contract.") from error

    if not isinstance(parsed, dict):
        raise NonRetryableAiProviderError("Gemini API output root must be a JSON object.")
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
        raise NonRetryableAiProviderError("AI provider output did not match JSON contract.") from error

    if not isinstance(parsed, dict):
        raise NonRetryableAiProviderError("AI provider output root must be a JSON object.")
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
