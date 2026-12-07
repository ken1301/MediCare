import asyncio
import os
import unittest
from unittest.mock import patch

from pydantic import ValidationError

import config
from config import Settings, _as_request_limit, load_settings
from request_limits import (
    DEFAULT_MAX_REQUEST_BYTES,
    RequestLimitMiddleware,
    parse_content_length_header,
)
from routers.ocr import RawTextRequest
from schemas.chat_schemas import ChatV2Request, TTSRequest


def _make_send():
    messages = []

    async def send(message):
        messages.append(message)

    return messages, send


def _make_receive(chunks: list[bytes], send_disconnect_at_end: bool = True):
    idx = 0

    async def receive():
        nonlocal idx
        if idx < len(chunks):
            chunk = chunks[idx]
            idx += 1
            more = idx < len(chunks)
            return {
                "type": "http.request",
                "body": chunk,
                "more_body": more,
            }
        if send_disconnect_at_end:
            return {"type": "http.disconnect"}
        return {"type": "http.request", "body": b"", "more_body": False}

    return receive


class InputLimitTest(unittest.TestCase):
    # --- Schema Validation Limits ---
    def test_chat_message_is_bounded(self):
        with self.assertRaises(ValidationError):
            ChatV2Request(schemaVersion="chat.v2", mode="GENERAL", message="x" * 4_001)

    def test_ocr_text_allows_documents_but_has_a_hard_limit(self):
        RawTextRequest(raw_text="x" * 128_000)
        with self.assertRaises(ValidationError):
            RawTextRequest(raw_text="x" * 128_001)

    def test_tts_text_is_bounded(self):
        with self.assertRaises(ValidationError):
            TTSRequest(text="x" * 32_001)

    # --- Config and Setting Limits ---
    def test_config_defaults_and_limits(self):
        # Default
        self.assertEqual(_as_request_limit(None), DEFAULT_MAX_REQUEST_BYTES)
        self.assertEqual(_as_request_limit(""), DEFAULT_MAX_REQUEST_BYTES)

        # Custom valid value
        self.assertEqual(_as_request_limit("524288"), 524288)

        # Nonpositive / invalid values fail-safe to default
        self.assertEqual(_as_request_limit("0"), DEFAULT_MAX_REQUEST_BYTES)
        self.assertEqual(_as_request_limit("-100"), DEFAULT_MAX_REQUEST_BYTES)
        self.assertEqual(_as_request_limit("not-a-number"), DEFAULT_MAX_REQUEST_BYTES)

        # Values exceeding upper bound (2 MiB) fail-safe to default
        self.assertEqual(_as_request_limit(str(3 * 1024 * 1024)), DEFAULT_MAX_REQUEST_BYTES)

    def test_load_settings_reads_ai_max_request_bytes(self):
        with patch.dict(os.environ, {"AI_MAX_REQUEST_BYTES": "131072"}):
            settings = load_settings()
            self.assertEqual(settings.ai_max_request_bytes, 131072)

        with patch.dict(os.environ, {"AI_MAX_REQUEST_BYTES": "invalid"}):
            settings = load_settings()
            self.assertEqual(settings.ai_max_request_bytes, DEFAULT_MAX_REQUEST_BYTES)

    # --- Header Parsing Edge Cases ---
    def test_parse_content_length_header(self):
        # Absent
        self.assertEqual(parse_content_length_header([]), (None, True))
        self.assertEqual(parse_content_length_header(None), (None, True))

        # Single valid
        self.assertEqual(parse_content_length_header([(b"content-length", b"1024")]), (1024, True))
        self.assertEqual(parse_content_length_header([(b"Content-Length", b" 0 ")]), (0, True))

        # Valid duplicate / comma-separated identical values
        self.assertEqual(
            parse_content_length_header([(b"content-length", b"500"), (b"content-length", b"500")]),
            (500, True),
        )
        self.assertEqual(parse_content_length_header([(b"content-length", b"500, 500")]), (500, True))

        # Conflicting duplicates
        self.assertEqual(
            parse_content_length_header([(b"content-length", b"500"), (b"content-length", b"600")]),
            (None, False),
        )
        self.assertEqual(parse_content_length_header([(b"content-length", b"500, 600")]), (None, False))

        # Malformed / negative
        self.assertEqual(parse_content_length_header([(b"content-length", b"-1")]), (None, False))
        self.assertEqual(parse_content_length_header([(b"content-length", b"+100")]), (None, False))
        self.assertEqual(parse_content_length_header([(b"content-length", b"abc")]), (None, False))
        self.assertEqual(parse_content_length_header([(b"content-length", b"")]), (None, False))
        self.assertEqual(parse_content_length_header([(b"content-length", b"100,")]), (None, False))

    # --- Middleware: Declared Content-Length ---
    def test_declared_oversized_request_is_rejected_before_downstream(self):
        downstream_called = False

        async def downstream_app(scope, receive, send):
            nonlocal downstream_called
            downstream_called = True

        middleware = RequestLimitMiddleware(downstream_app, max_request_bytes=1000)
        scope = {
            "type": "http",
            "headers": [(b"content-length", b"1001")],
        }
        messages, send = _make_send()

        asyncio.run(middleware(scope, _make_receive([]), send))

        self.assertFalse(downstream_called)
        self.assertEqual(len(messages), 2)
        self.assertEqual(messages[0]["type"], "http.response.start")
        self.assertEqual(messages[0]["status"], 413)
        self.assertEqual(messages[1]["type"], "http.response.body")
        self.assertIn(b'"detail": "Request body is too large."', messages[1]["body"])

    def test_invalid_negative_conflicting_content_length_is_rejected(self):
        for invalid_headers in [
            [(b"content-length", b"not-a-number")],
            [(b"content-length", b"-50")],
            [(b"content-length", b"100"), (b"content-length", b"200")],
            [(b"content-length", b"100, 200")],
        ]:
            downstream_called = False

            async def downstream_app(scope, receive, send):
                nonlocal downstream_called
                downstream_called = True

            middleware = RequestLimitMiddleware(downstream_app, max_request_bytes=1000)
            scope = {
                "type": "http",
                "headers": invalid_headers,
            }
            messages, send = _make_send()

            asyncio.run(middleware(scope, _make_receive([]), send))

            self.assertFalse(downstream_called)
            self.assertEqual(len(messages), 2)
            self.assertEqual(messages[0]["type"], "http.response.start")
            self.assertEqual(messages[0]["status"], 400)
            self.assertEqual(messages[1]["type"], "http.response.body")
            self.assertIn(b'"detail": "Invalid Content-Length header."', messages[1]["body"])

    # --- Middleware: Streamed / Chunked Requests Under Limit ---
    def test_under_limit_multi_chunk_forwarding(self):
        received_chunks = []
        downstream_called = False

        async def downstream_app(scope, receive, send):
            nonlocal downstream_called
            downstream_called = True
            while True:
                msg = await receive()
                if msg["type"] == "http.request":
                    received_chunks.append(msg.get("body", b""))
                    if not msg.get("more_body", False):
                        break
                elif msg["type"] == "http.disconnect":
                    break
            await send({"type": "http.response.start", "status": 200, "headers": []})
            await send({"type": "http.response.body", "body": b"SUCCESS", "more_body": False})

        middleware = RequestLimitMiddleware(downstream_app, max_request_bytes=1000)
        scope = {"type": "http", "headers": []}  # Absent Content-Length (chunked)
        chunks = [b"chunk1_", b"chunk2_", b"chunk3"]
        receive = _make_receive(chunks)
        messages, send = _make_send()

        asyncio.run(middleware(scope, receive, send))

        self.assertTrue(downstream_called)
        self.assertEqual(received_chunks, chunks)
        self.assertEqual(messages[0]["status"], 200)
        self.assertEqual(messages[1]["body"], b"SUCCESS")

    # --- Middleware: Oversized Chunked Rejection with Downstream Body Reader ---
    def test_oversized_chunked_rejection_with_downstream_body_reader(self):
        provider_called = False
        reader_caught_disconnect = False

        async def downstream_app(scope, receive, send):
            nonlocal provider_called, reader_caught_disconnect
            body = bytearray()
            while True:
                msg = await receive()
                if msg["type"] == "http.request":
                    body.extend(msg.get("body", b""))
                    if not msg.get("more_body", False):
                        break
                elif msg["type"] == "http.disconnect":
                    reader_caught_disconnect = True
                    break

            # Simulate downstream logic that only proceeds if full body was read
            if not reader_caught_disconnect:
                provider_called = True
                await send({"type": "http.response.start", "status": 200, "headers": []})
                await send({"type": "http.response.body", "body": b"OK", "more_body": False})

        middleware = RequestLimitMiddleware(downstream_app, max_request_bytes=300)
        scope = {"type": "http", "headers": []}  # Absent Content-Length (chunked)
        # 3 chunks: 150 + 100 + 100 = 350 bytes > 300 bytes limit
        chunks = [b"a" * 150, b"b" * 100, b"c" * 100]
        receive = _make_receive(chunks)
        messages, send = _make_send()

        asyncio.run(middleware(scope, receive, send))

        # Endpoint / provider side effects must NOT be executed
        self.assertFalse(provider_called)
        self.assertTrue(reader_caught_disconnect)
        # Only the 413 response is sent
        self.assertEqual(len(messages), 2)
        self.assertEqual(messages[0]["type"], "http.response.start")
        self.assertEqual(messages[0]["status"], 413)
        self.assertIn(b'"detail": "Request body is too large."', messages[1]["body"])

    def test_no_second_response_if_downstream_tries_to_respond_after_oversized(self):
        async def downstream_app(scope, receive, send):
            try:
                while True:
                    msg = await receive()
                    if msg.get("type") == "http.disconnect":
                        break
            except Exception:
                pass
            # Downstream unconditionally tries to send a 500 or 200
            await send({"type": "http.response.start", "status": 500, "headers": []})
            await send({"type": "http.response.body", "body": b"ERROR", "more_body": False})

        middleware = RequestLimitMiddleware(downstream_app, max_request_bytes=200)
        scope = {"type": "http", "headers": []}
        chunks = [b"x" * 150, b"y" * 100]  # Total 250 > 200
        receive = _make_receive(chunks)
        messages, send = _make_send()

        asyncio.run(middleware(scope, receive, send))

        # Only status 413 should be present, downstream's 500 must be dropped
        self.assertEqual(len(messages), 2)
        self.assertEqual(messages[0]["status"], 413)

    # --- Middleware: Exact Boundaries ---
    def test_exact_boundary_declared_content_length(self):
        # Exact limit: 500 bytes
        downstream_called = False

        async def downstream_app(scope, receive, send):
            nonlocal downstream_called
            downstream_called = True
            await send({"type": "http.response.start", "status": 200, "headers": []})
            await send({"type": "http.response.body", "body": b"OK", "more_body": False})

        middleware = RequestLimitMiddleware(downstream_app, max_request_bytes=500)

        # 1. Exactly 500 -> Allowed
        scope = {"type": "http", "headers": [(b"content-length", b"500")]}
        messages, send = _make_send()
        asyncio.run(middleware(scope, _make_receive([b"x" * 500]), send))
        self.assertTrue(downstream_called)
        self.assertEqual(messages[0]["status"], 200)

        # 2. Exactly 501 -> 413
        downstream_called = False
        scope = {"type": "http", "headers": [(b"content-length", b"501")]}
        messages, send = _make_send()
        asyncio.run(middleware(scope, _make_receive([b"x" * 501]), send))
        self.assertFalse(downstream_called)
        self.assertEqual(messages[0]["status"], 413)

    def test_exact_boundary_streamed_chunks(self):
        # Exact limit: 500 bytes chunked
        async def downstream_app(scope, receive, send):
            while True:
                msg = await receive()
                if msg.get("type") == "http.request" and not msg.get("more_body", False):
                    break
                if msg.get("type") == "http.disconnect":
                    return
            await send({"type": "http.response.start", "status": 200, "headers": []})
            await send({"type": "http.response.body", "body": b"OK", "more_body": False})

        middleware = RequestLimitMiddleware(downstream_app, max_request_bytes=500)

        # 1. Chunks totaling exactly 500 -> 200
        messages, send = _make_send()
        asyncio.run(middleware({"type": "http", "headers": []}, _make_receive([b"x" * 250, b"y" * 250]), send))
        self.assertEqual(messages[0]["status"], 200)

        # 2. Chunks totaling 501 -> 413
        messages, send = _make_send()
        asyncio.run(middleware({"type": "http", "headers": []}, _make_receive([b"x" * 250, b"y" * 251]), send))
        self.assertEqual(messages[0]["status"], 413)

    # --- Middleware: Non-HTTP Passthrough ---
    def test_non_http_passthrough(self):
        downstream_called = False
        captured_scope = None

        async def downstream_app(scope, receive, send):
            nonlocal downstream_called, captured_scope
            downstream_called = True
            captured_scope = scope

        middleware = RequestLimitMiddleware(downstream_app, max_request_bytes=100)

        # Websocket scope
        ws_scope = {"type": "websocket", "headers": [(b"content-length", b"999999")]}
        asyncio.run(middleware(ws_scope, lambda: None, lambda _: None))
        self.assertTrue(downstream_called)
        self.assertEqual(captured_scope["type"], "websocket")

        # Lifespan scope
        downstream_called = False
        lifespan_scope = {"type": "lifespan"}
        asyncio.run(middleware(lifespan_scope, lambda: None, lambda _: None))
        self.assertTrue(downstream_called)
        self.assertEqual(captured_scope["type"], "lifespan")


if __name__ == "__main__":
    unittest.main()
