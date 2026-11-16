import json
import unittest
from types import SimpleNamespace
from unittest.mock import patch

import main


async def request(body, token="test-token", path="/ai/ocr/image", declared_length=True):
    headers = [(b"content-type", b"application/json")]
    if token is not None:
        headers.append((b"authorization", f"Bearer {token}".encode()))
    if declared_length:
        headers.append((b"content-length", str(len(body)).encode()))
    sent = []
    delivered = False

    async def receive():
        nonlocal delivered
        if delivered:
            return {"type": "http.disconnect"}
        delivered = True
        return {"type": "http.request", "body": body, "more_body": False}

    async def send(message):
        sent.append(message)

    scope = {"type": "http", "asgi": {"version": "3.0"}, "http_version": "1.1",
             "method": "POST", "scheme": "http", "path": path, "root_path": "",
             "query_string": b"", "headers": headers,
             "server": ("test", 80), "client": ("test", 1234)}
    with patch("auth.settings", SimpleNamespace(ai_service_token="test-token")):
        await main.app(scope, receive, send)
    status = next(message["status"] for message in sent if message["type"] == "http.response.start")
    data = b"".join(message.get("body", b"") for message in sent if message["type"] == "http.response.body")
    return status, data


class VaipeRouteTest(unittest.IsolatedAsyncioTestCase):
    async def test_image_route_requires_service_token(self):
        with patch("routers.ocr.recognize_image") as recognize:
            status, _ = await request(b'{"image_base64":"abc"}', token=None)
            self.assertEqual(status, 401)
            recognize.assert_not_called()

    async def test_image_uses_its_own_limit_and_returns_contract(self):
        body = json.dumps({"image_base64": "a" * 300000}).encode()
        with patch("routers.ocr.recognize_image", return_value={"rawText": "Synthetic", "engine": "vaipe-rec64"}):
            status, data = await request(body)
            self.assertEqual(status, 200)
            self.assertEqual(json.loads(data)["engine"], "vaipe-rec64")
        status, _ = await request(body, path="/ai/ocr/medicine/parse")
        self.assertEqual(status, 413)

    async def test_chunked_oversize_is_rejected_before_inference(self):
        with patch("routers.ocr.recognize_image") as recognize:
            status, _ = await request(b"x" * 1500001, declared_length=False)
            self.assertEqual(status, 413)
            recognize.assert_not_called()

    async def test_disabled_recognition_fails_closed(self):
        with patch("routers.ocr.settings", SimpleNamespace(ocr_enabled=False)):
            status, _ = await request(b'{"image_base64":"abc"}')
            self.assertEqual(status, 503)
