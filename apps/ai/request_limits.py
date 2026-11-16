import json
from typing import Any, Callable

DEFAULT_MAX_REQUEST_BYTES = 262144

ERROR_413_BODY = json.dumps({"detail": "Request body is too large."}).encode("utf-8")
ERROR_400_BODY = json.dumps({"detail": "Invalid Content-Length header."}).encode("utf-8")


def parse_content_length_header(headers: list[tuple[bytes, bytes]] | None) -> tuple[int | None, bool]:
    """
    Parses Content-Length headers from ASGI scope['headers'].
    Returns (content_length, is_valid).
    If no Content-Length header is present, returns (None, True).
    If invalid, malformed, negative, or conflicting duplicate, returns (None, False).
    """
    if not headers:
        return None, True

    raw_values = [v for k, v in headers if k.lower() == b"content-length"]
    if not raw_values:
        return None, True

    parsed_values: list[int] = []
    for raw in raw_values:
        parts = raw.split(b",")
        for part in parts:
            p = part.strip()
            if not p:
                return None, False
            if not p.isdigit():
                return None, False
            try:
                val = int(p.decode("ascii"))
                if val < 0:
                    return None, False
                parsed_values.append(val)
            except Exception:
                return None, False

    if not parsed_values:
        return None, False

    first_val = parsed_values[0]
    for val in parsed_values[1:]:
        if val != first_val:
            return None, False

    return first_val, True


class RequestLimitMiddleware:
    """
    Pure ASGI middleware to enforce maximum request payload byte limits.
    Rejects oversized declared Content-Length and enforces streaming byte limits
    before downstream side effects.
    """

    def __init__(self, app: Any, max_request_bytes: int = DEFAULT_MAX_REQUEST_BYTES,
                 image_request_bytes: int | None = None) -> None:
        self.app = app
        self.max_request_bytes = max_request_bytes
        self.image_request_bytes = image_request_bytes

    async def __call__(self, scope: dict[str, Any], receive: Callable, send: Callable) -> None:
        if scope.get("type") != "http":
            await self.app(scope, receive, send)
            return

        headers = scope.get("headers", [])
        limit = self.image_request_bytes if scope.get("path") == "/ai/ocr/image" and self.image_request_bytes else self.max_request_bytes
        content_length, is_valid = parse_content_length_header(headers)

        if not is_valid:
            await self._send_error(send, 400, ERROR_400_BODY)
            return

        if content_length is not None and content_length > limit:
            await self._send_error(send, 413, ERROR_413_BODY)
            return

        bytes_received = 0
        response_started = False
        middleware_responded = False

        async def custom_receive() -> dict[str, Any]:
            nonlocal bytes_received, middleware_responded

            if middleware_responded:
                return {"type": "http.disconnect"}

            message = await receive()
            if message.get("type") == "http.request":
                chunk = message.get("body", b"")
                bytes_received += len(chunk)
                if bytes_received > limit:
                    middleware_responded = True
                    if not response_started:
                        await self._send_error(send, 413, ERROR_413_BODY)
                    return {"type": "http.disconnect"}

            return message

        async def custom_send(message: dict[str, Any]) -> None:
            nonlocal response_started

            if middleware_responded:
                return

            if message.get("type") == "http.response.start":
                response_started = True

            await send(message)

        try:
            await self.app(scope, custom_receive, custom_send)
        except Exception:
            if not middleware_responded:
                raise

    async def _send_error(self, send: Callable, status_code: int, body: bytes) -> None:
        await send({
            "type": "http.response.start",
            "status": status_code,
            "headers": [
                (b"content-type", b"application/json"),
                (b"content-length", str(len(body)).encode("ascii")),
            ],
        })
        await send({
            "type": "http.response.body",
            "body": body,
            "more_body": False,
        })
