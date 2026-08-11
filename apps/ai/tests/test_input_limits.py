import unittest
import asyncio
from types import SimpleNamespace

from pydantic import ValidationError

import main
from routers.ocr import RawTextRequest
from schemas.chat_schemas import ChatRequest, TTSRequest


class InputLimitTest(unittest.TestCase):
    def test_chat_message_is_bounded(self):
        with self.assertRaises(ValidationError):
            ChatRequest(message="x" * 32_001)

    def test_ocr_text_allows_documents_but_has_a_hard_limit(self):
        RawTextRequest(raw_text="x" * 128_000)
        with self.assertRaises(ValidationError):
            RawTextRequest(raw_text="x" * 128_001)

    def test_tts_text_is_bounded(self):
        with self.assertRaises(ValidationError):
            TTSRequest(text="x" * 32_001)

    def test_declared_oversized_request_is_rejected(self):
        request = SimpleNamespace(headers={"content-length": str(main.MAX_REQUEST_BYTES + 1)})

        response = asyncio.run(main.reject_oversized_requests(request, lambda _: None))

        self.assertEqual(response.status_code, 413)

    def test_invalid_content_length_is_rejected(self):
        request = SimpleNamespace(headers={"content-length": "not-a-number"})

        response = asyncio.run(main.reject_oversized_requests(request, lambda _: None))

        self.assertEqual(response.status_code, 400)


if __name__ == "__main__":
    unittest.main()
