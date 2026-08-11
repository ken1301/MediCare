import io
import json
import os
import unittest
from types import SimpleNamespace
from unittest.mock import patch
import urllib.error

import config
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


class ProviderRetryContractTest(unittest.TestCase):
    @staticmethod
    def _settings(**overrides):
        values = {
            "ai_api_key": "test-secret",
            "ai_base_url": "https://example.test/v1beta/models",
            "ai_provider": "gemini",
            "ai_provider_attempt_timeout_ms": 4000,
            "ai_provider_total_timeout_ms": 13000,
            "ai_provider_max_retries": 2,
            "has_api_key": True,
        }
        values.update(overrides)
        return SimpleNamespace(**values)

    @staticmethod
    def _call():
        return provider_client.call_structured_response(
            model="test-model",
            instructions="test",
            user_input="hello",
            schema_name="test",
            schema={"type": "object"},
        )

    def test_http_400_does_not_retry_or_expose_response_body(self):
        error = urllib.error.HTTPError(
            "https://example.test",
            400,
            "Bad Request",
            {},
            io.BytesIO(b"sensitive-upstream-body"),
        )
        with patch.object(provider_client, "settings", self._settings()), patch(
            "provider_client.urllib.request.urlopen", side_effect=error
        ) as urlopen, patch("provider_client.time.sleep") as sleep:
            with self.assertRaises(provider_client.NonRetryableAiProviderError) as raised:
                self._call()

        self.assertEqual(urlopen.call_count, 1)
        sleep.assert_not_called()
        self.assertNotIn("sensitive-upstream-body", str(raised.exception))

    def test_http_429_retries(self):
        error = urllib.error.HTTPError(
            "https://example.test", 429, "Too Many Requests", {}, None
        )
        with patch.object(provider_client, "settings", self._settings()), patch(
            "provider_client.urllib.request.urlopen", side_effect=error
        ) as urlopen, patch("provider_client.time.sleep") as sleep:
            with self.assertRaises(provider_client.AiProviderError):
                self._call()

        self.assertEqual(urlopen.call_count, 3)
        self.assertEqual(sleep.call_count, 2)

    def test_http_500_retries(self):
        error = urllib.error.HTTPError(
            "https://example.test", 500, "Server Error", {}, None
        )
        with patch.object(provider_client, "settings", self._settings()), patch(
            "provider_client.urllib.request.urlopen", side_effect=error
        ) as urlopen, patch("provider_client.time.sleep") as sleep:
            with self.assertRaises(provider_client.AiProviderError):
                self._call()

        self.assertEqual(urlopen.call_count, 3)
        self.assertEqual(sleep.call_count, 2)

    def test_malformed_provider_json_does_not_retry(self):
        with patch.object(provider_client, "settings", self._settings()), patch(
            "provider_client.urllib.request.urlopen", return_value=_MalformedResponse()
        ) as urlopen, patch("provider_client.time.sleep") as sleep:
            with self.assertRaises(provider_client.NonRetryableAiProviderError):
                self._call()

        self.assertEqual(urlopen.call_count, 1)
        sleep.assert_not_called()

    def test_connection_error_retries_then_succeeds(self):
        with patch.object(provider_client, "settings", self._settings()), patch(
            "provider_client.urllib.request.urlopen",
            side_effect=[urllib.error.URLError("offline"), _Response()],
        ) as urlopen, patch("provider_client.time.sleep") as sleep:
            result = self._call()

        self.assertEqual(result, {"ok": True})
        self.assertEqual(urlopen.call_count, 2)
        self.assertEqual(sleep.call_count, 1)

    def test_total_budget_caps_attempt_and_prevents_late_sleep(self):
        settings = self._settings(
            ai_provider_attempt_timeout_ms=5000,
            ai_provider_total_timeout_ms=2000,
        )
        with patch.object(provider_client, "settings", settings), patch(
            "provider_client.time.monotonic", side_effect=[100.0, 100.0, 102.1]
        ), patch(
            "provider_client.urllib.request.urlopen",
            side_effect=urllib.error.URLError("offline"),
        ) as urlopen, patch("provider_client.time.sleep") as sleep:
            with self.assertRaises(provider_client.AiProviderError):
                self._call()

        self.assertEqual(urlopen.call_count, 1)
        self.assertEqual(urlopen.call_args.kwargs["timeout"], 2.0)
        sleep.assert_not_called()

    def test_new_environment_names_override_legacy_aliases(self):
        new_environment = {
            "AI_PROVIDER_ATTEMPT_TIMEOUT_MS": "4500",
            "AI_TIMEOUT_MS": "9000",
            "AI_PROVIDER_TOTAL_TIMEOUT_MS": "14000",
            "AI_PROVIDER_MAX_RETRIES": "4",
            "AI_MAX_RETRIES": "1",
        }
        with patch.dict(os.environ, new_environment, clear=True):
            loaded = config.load_settings()
        self.assertEqual(loaded.ai_provider_attempt_timeout_ms, 4500)
        self.assertEqual(loaded.ai_provider_total_timeout_ms, 14000)
        self.assertEqual(loaded.ai_provider_max_retries, 4)

        legacy_environment = {"AI_TIMEOUT_MS": "9000", "AI_MAX_RETRIES": "1"}
        with patch.dict(os.environ, legacy_environment, clear=True):
            loaded = config.load_settings()
        self.assertEqual(loaded.ai_provider_attempt_timeout_ms, 9000)
        self.assertEqual(loaded.ai_provider_total_timeout_ms, 13000)
        self.assertEqual(loaded.ai_provider_max_retries, 1)


if __name__ == "__main__":
    unittest.main()
