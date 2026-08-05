import json
import unittest
from types import SimpleNamespace
from unittest.mock import patch
import urllib.error

import provider_client


class _Response:
    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc, traceback):
        return False

    def read(self):
        return json.dumps({
            "candidates": [{
                "content": {"parts": [{"text": '{"ok": true}'}]}
            }]
        }).encode("utf-8")


class _MalformedResponse(_Response):
    def read(self):
        return b"not-json"


class ProviderClientTest(unittest.TestCase):
    def test_gemini_key_is_sent_as_header_not_url_query(self):
        settings = SimpleNamespace(
            ai_api_key="test-secret",
            ai_base_url="https://example.test/v1beta/models",
            ai_timeout_ms=1000,
        )

        with patch.object(provider_client, "settings", settings), patch(
            "provider_client.urllib.request.urlopen", return_value=_Response()
        ) as urlopen:
            result = provider_client._post_gemini({"contents": []}, "test-model")

        request = urlopen.call_args.args[0]
        self.assertEqual(result, {"ok": True})
        self.assertNotIn("test-secret", request.full_url)
        self.assertNotIn("?key=", request.full_url)
        self.assertEqual(request.get_header("X-goog-api-key"), "test-secret")

    def test_gemini_invalid_json_is_reported_as_provider_error(self):
        settings = SimpleNamespace(
            ai_api_key="test-secret",
            ai_base_url="https://example.test/v1beta/models",
            ai_timeout_ms=1000,
        )

        with patch.object(provider_client, "settings", settings), patch(
            "provider_client.urllib.request.urlopen", return_value=_MalformedResponse()
        ):
            with self.assertRaisesRegex(provider_client.AiProviderError, "invalid JSON"):
                provider_client._post_gemini({"contents": []}, "test-model")

    def test_gemini_timeout_is_reported_as_provider_error(self):
        settings = SimpleNamespace(
            ai_api_key="test-secret",
            ai_base_url="https://example.test/v1beta/models",
            ai_timeout_ms=1000,
        )

        with patch.object(provider_client, "settings", settings), patch(
            "provider_client.urllib.request.urlopen", side_effect=TimeoutError()
        ):
            with self.assertRaisesRegex(provider_client.AiProviderError, "timed out"):
                provider_client._post_gemini({"contents": []}, "test-model")

    def test_provider_retries_only_within_configured_attempts(self):
        settings = SimpleNamespace(
            ai_api_key="test-secret",
            ai_base_url="https://example.test/v1beta/models",
            ai_timeout_ms=1000,
            ai_provider="gemini",
            ai_max_retries=2,
            has_api_key=True,
        )

        with patch.object(provider_client, "settings", settings), patch(
            "provider_client.urllib.request.urlopen",
            side_effect=urllib.error.URLError("offline"),
        ) as urlopen, patch("provider_client.time.sleep") as sleep:
            with self.assertRaisesRegex(provider_client.AiProviderError, "connection failed"):
                provider_client.call_structured_response(
                    model="test-model",
                    instructions="test",
                    user_input="hello",
                    schema_name="test",
                    schema={"type": "object"},
                )

        self.assertEqual(urlopen.call_count, 3)
        self.assertEqual(sleep.call_count, 2)


if __name__ == "__main__":
    unittest.main()
