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
            ai_require_zero_retention=True,
            ai_allow_unverified_retention=True,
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


def _openai_answer(text, kind="output_text"):
    response = _Response()
    response.read = lambda: json.dumps({
        "output": [{"content": [{"type": kind, "text" if kind == "output_text" else "refusal": text}]}]
    }).encode("utf-8")
    return response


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
            "ai_require_zero_retention": True,
            "ai_allow_unverified_retention": True,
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

    def _call_openai(self, *responses, **overrides):
        settings = self._settings(ai_provider="openai", ai_openai_zdr_approved=True, **overrides)
        with patch.object(provider_client, "settings", settings), patch(
            "provider_client.urllib.request.urlopen", side_effect=responses
        ) as urlopen, patch("provider_client.time.sleep"):
            try:
                return self._call(), urlopen.call_count
            except provider_client.AiProviderError as error:
                return error, urlopen.call_count

    def test_an_unreadable_answer_is_asked_for_once_more(self):
        for unreadable in ('{"ok": tr', "[1]"):
            result, calls = self._call_openai(_openai_answer(unreadable), _openai_answer('{"ok": true}'))
            self.assertEqual((result, calls), ({"ok": True}, 2), unreadable)

    def test_a_second_unreadable_answer_gives_up(self):
        result, calls = self._call_openai(*[_openai_answer('{"secret": tr')] * 3)
        self.assertIsInstance(result, provider_client.AiProviderError)
        self.assertNotIn("secret", str(result))
        self.assertEqual(calls, 2)

    def test_an_unreadable_answer_respects_the_retry_setting(self):
        self.assertEqual(self._call_openai(*[_openai_answer("{")] * 2, ai_provider_max_retries=0)[1], 1)

    def test_a_refusal_is_not_asked_again(self):
        result, calls = self._call_openai(*[_openai_answer("no", kind="refusal")] * 2)
        self.assertIsInstance(result, provider_client.NonRetryableAiProviderError)
        self.assertEqual(calls, 1)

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


class ProviderSanitizationTest(unittest.TestCase):
    @staticmethod
    def _settings(provider="gemini"):
        return SimpleNamespace(
            ai_api_key="test-secret",
            ai_base_url="https://example.test/v1beta/models",
            ai_provider=provider,
            ai_provider_attempt_timeout_ms=4000,
            ai_provider_total_timeout_ms=13000,
            ai_provider_max_retries=1,
            has_api_key=True,
            ai_require_zero_retention=True,
            ai_allow_unverified_retention=True,
        )

    def test_each_pii_class_is_absent_from_serialized_outbound_payload(self):
        input_text = (
            "User email john.doe@example.com, phone 0912345678 and +84912345678, "
            "CMND 123456789 and CCCD 036098123456."
        )
        with patch.object(provider_client, "settings", self._settings()), patch(
            "provider_client.urllib.request.urlopen", return_value=_Response()
        ) as urlopen:
            provider_client.call_structured_response(
                model="test-model",
                instructions="test-instructions",
                user_input=input_text,
                schema_name="test_schema",
                schema={"type": "object"},
            )

        self.assertEqual(urlopen.call_count, 1)
        request = urlopen.call_args.args[0]
        body = request.data.decode("utf-8")

        self.assertNotIn("john.doe@example.com", body)
        self.assertNotIn("0912345678", body)
        self.assertNotIn("+84912345678", body)
        self.assertNotIn("123456789", body)
        self.assertNotIn("036098123456", body)

        self.assertIn("[REDACTED_EMAIL]", body)
        self.assertIn("[REDACTED_PHONE]", body)
        self.assertIn("[REDACTED_ID]", body)

    def test_medical_text_with_dosage_and_date_remains_intact(self):
        medical_text = (
            "Paracetamol 500mg, uong 2 vien/ngay. Ngay ke don: 31/08/2026. "
            "Ma lo: 987654. Tong tien: 500000 VND."
        )
        with patch.object(provider_client, "settings", self._settings()), patch(
            "provider_client.urllib.request.urlopen", return_value=_Response()
        ) as urlopen:
            provider_client.call_structured_response(
                model="test-model",
                instructions="test-instructions",
                user_input=medical_text,
                schema_name="test_schema",
                schema={"type": "object"},
            )

        request = urlopen.call_args.args[0]
        body = request.data.decode("utf-8")
        self.assertIn("Paracetamol 500mg", body)
        self.assertIn("2 vien/ngay", body)
        self.assertIn("31/08/2026", body)
        self.assertIn("987654", body)
        self.assertIn("500000 VND", body)
        self.assertNotIn("REDACTED", body)

    def test_both_provider_payload_shapes_receive_sanitized_input(self):
        input_text = "Contact: patient@hospital.com, phone: 0987654321, ID: 012345678901"

        # Gemini provider
        with patch.object(provider_client, "settings", self._settings("gemini")), patch(
            "provider_client.urllib.request.urlopen", return_value=_Response()
        ) as urlopen_gemini:
            provider_client.call_structured_response(
                model="gemini-1.5-flash",
                instructions="sys-instruct",
                user_input=input_text,
                schema_name="test_schema",
                schema={"type": "object"},
            )
        gemini_request = urlopen_gemini.call_args.args[0]
        gemini_payload = json.loads(gemini_request.data.decode("utf-8"))
        gemini_user_text = gemini_payload["contents"][0]["parts"][0]["text"]
        self.assertNotIn("patient@hospital.com", gemini_user_text)
        self.assertNotIn("0987654321", gemini_user_text)
        self.assertNotIn("012345678901", gemini_user_text)
        self.assertIn("[REDACTED_EMAIL]", gemini_user_text)
        self.assertIn("[REDACTED_PHONE]", gemini_user_text)
        self.assertIn("[REDACTED_ID]", gemini_user_text)

        # OpenAI provider
        class _OpenAiResponse(_Response):
            def read(self):
                return json.dumps({"output_text": '{"ok": true}'}).encode("utf-8")

        approved_settings = self._settings("openai")
        approved_settings.ai_openai_zdr_approved = True
        with patch.object(provider_client, "settings", approved_settings), patch(
            "provider_client.urllib.request.urlopen", return_value=_OpenAiResponse()
        ) as urlopen_openai:
            provider_client.call_structured_response(
                model="gpt-4o",
                instructions="sys-instruct",
                user_input=input_text,
                schema_name="test_schema",
                schema={"type": "object"},
            )
        openai_request = urlopen_openai.call_args.args[0]
        openai_payload = json.loads(openai_request.data.decode("utf-8"))
        openai_input = openai_payload["input"]
        self.assertNotIn("patient@hospital.com", openai_input)
        self.assertNotIn("0987654321", openai_input)
        self.assertNotIn("012345678901", openai_input)
        self.assertIn("[REDACTED_EMAIL]", openai_input)
        self.assertIn("[REDACTED_PHONE]", openai_input)
        self.assertIn("[REDACTED_ID]", openai_input)

    def test_labeled_cmnd_and_cccd_redaction_preserves_label(self):
        cases = [
            ("CMND 123456789", "CMND [REDACTED_ID]"),
            ("CCCD: 036098123456", "CCCD: [REDACTED_ID]"),
            ("Căn cước: 036098123456", "Căn cước: [REDACTED_ID]"),
            ("So dinh danh # 0123-4567-8901", "So dinh danh # [REDACTED_ID]"),
            ("identity ID: 123 456 789", "identity ID: [REDACTED_ID]"),
            ("ID: 012 345 678 901", "ID: [REDACTED_ID]"),
            ("can cuoc cong dân: 036098123456", "can cuoc cong dân: [REDACTED_ID]"),
            ("can cuoc công dân: 036098123456", "can cuoc công dân: [REDACTED_ID]"),
            ("căn cước cong dan: 036098123456", "căn cước cong dan: [REDACTED_ID]"),
            ("so định danh: 036098123456", "so định danh: [REDACTED_ID]"),
            ("số dinh danh: 036098123456", "số dinh danh: [REDACTED_ID]"),
            ("dinh danh cá nhân # 036098123456", "dinh danh cá nhân # [REDACTED_ID]"),
            ("định danh ca nhan # 036098123456", "định danh ca nhan # [REDACTED_ID]"),
        ]
        for original, expected in cases:
            with self.subTest(original=original):
                self.assertEqual(provider_client.sanitize_user_input(original), expected)

    def test_parenthesized_domestic_phone_redaction(self):
        cases = [
            ("(028) 3829 1234", "[REDACTED_PHONE]"),
            ("(024) 3829 1234", "[REDACTED_PHONE]"),
            ("(0)912345678", "[REDACTED_PHONE]"),
            ("SĐT: (028) 3829 1234", "SĐT: [REDACTED_PHONE]"),
            ("Liên hệ (028) 3829 1234 để được hỗ trợ", "Liên hệ [REDACTED_PHONE] để được hỗ trợ"),
            ("(028) 3829-1234", "[REDACTED_PHONE]"),
            ("(028).3829.1234", "[REDACTED_PHONE]"),
            ("(028)38291234", "[REDACTED_PHONE]"),
            ("Thông tin: (sđt 0912345678)", "Thông tin: (sđt [REDACTED_PHONE])"),
            ("Gọi (sđt: (028) 3829 1234)", "Gọi (sđt: [REDACTED_PHONE])"),
        ]
        for original, expected in cases:
            with self.subTest(original=original):
                self.assertEqual(provider_client.sanitize_user_input(original), expected)

    def test_international_and_hotline_phone_delimiter_preservation(self):
        cases = [
            ("(+1) (555) 123-4567", "[REDACTED_PHONE]"),
            ("Contact ((+1) (555) 123-4567)", "Contact ([REDACTED_PHONE])"),
            ("Gọi (+84) 912345678", "Gọi [REDACTED_PHONE]"),
            ("Gọi (1800) 1234", "Gọi [REDACTED_PHONE]"),
            ("Thông tin: (sđt (+84) 912345678)", "Thông tin: (sđt [REDACTED_PHONE])"),
            ("Gọi (hotline (1800) 1234)", "Gọi (hotline [REDACTED_PHONE])"),
        ]
        for original, expected in cases:
            with self.subTest(original=original):
                self.assertEqual(provider_client.sanitize_user_input(original), expected)

    def test_unlabelled_and_non_id_values_are_preserved(self):
        non_id_cases = [
            "100000000 VND",
            "Tong tien: 100000000 VND",
            "100.000.000 VND",
            "Tien thuoc: 100.000.000 VND",
            "192.168.100.100",
            "Server IP: 192.168.100.100",
            "123456789",
            "012345678901",
            "Ma lo: 987654321",
            "Lot #: 012345678901",
            "GTIN: 012345678901",
            "Batch: 123456789",
            "(500) 1234 5678",
        ]
        for text in non_id_cases:
            with self.subTest(text=text):
                self.assertEqual(provider_client.sanitize_user_input(text), text)

    def test_non_string_input_does_not_call_network(self):
        with patch.object(provider_client, "settings", self._settings()), patch(
            "provider_client.urllib.request.urlopen"
        ) as urlopen:
            with self.assertRaises(provider_client.AiProviderError) as raised:
                provider_client.call_structured_response(
                    model="test-model",
                    instructions="test",
                    user_input=12345,  # Non-string input
                    schema_name="test",
                    schema={"type": "object"},
                )
        urlopen.assert_not_called()
        self.assertIn("must be a string", str(raised.exception))


class ProviderDataRetentionTest(unittest.TestCase):
    def test_config_retention_defaults_and_parsing(self):
        with patch.dict(os.environ, {}, clear=True):
            loaded = config.load_settings()
        self.assertTrue(loaded.ai_require_zero_retention)
        self.assertFalse(loaded.ai_allow_unverified_retention)
        self.assertFalse(loaded.ai_openai_zdr_approved)

        custom_env = {
            "AI_REQUIRE_ZERO_RETENTION": "false",
            "AI_ALLOW_UNVERIFIED_RETENTION": "true",
            "AI_OPENAI_ZDR_APPROVED": "true",
        }
        with patch.dict(os.environ, custom_env, clear=True):
            loaded = config.load_settings()
        self.assertFalse(loaded.ai_require_zero_retention)
        self.assertTrue(loaded.ai_allow_unverified_retention)
        self.assertTrue(loaded.ai_openai_zdr_approved)

    def test_openai_payload_always_disables_application_storage(self):
        class _OpenAiResponse(_Response):
            def read(self):
                return json.dumps({"output_text": '{"ok": true}'}).encode("utf-8")

        settings_required = SimpleNamespace(
            ai_api_key="test-secret",
            ai_base_url="https://api.openai.com/v1/responses",
            ai_provider="openai",
            has_api_key=True,
            ai_require_zero_retention=True,
            ai_allow_unverified_retention=False,
            ai_openai_zdr_approved=True,
        )

        with patch.object(provider_client, "settings", settings_required), patch(
            "provider_client.urllib.request.urlopen", return_value=_OpenAiResponse()
        ) as urlopen:
            provider_client.call_structured_response(
                model="gpt-4o",
                instructions="sys",
                user_input="test input",
                schema_name="schema",
                schema={"type": "object"},
            )
        request = urlopen.call_args.args[0]
        payload = json.loads(request.data.decode("utf-8"))
        self.assertIn("store", payload)
        self.assertIs(payload["store"], False)

        settings_not_required = SimpleNamespace(
            ai_api_key="test-secret",
            ai_base_url="https://api.openai.com/v1/responses",
            ai_provider="openai",
            has_api_key=True,
            ai_require_zero_retention=False,
            ai_allow_unverified_retention=False,
        )

        with patch.object(provider_client, "settings", settings_not_required), patch(
            "provider_client.urllib.request.urlopen", return_value=_OpenAiResponse()
        ) as urlopen:
            provider_client.call_structured_response(
                model="gpt-4o",
                instructions="sys",
                user_input="test input",
                schema_name="schema",
                schema={"type": "object"},
            )
        request = urlopen.call_args.args[0]
        payload = json.loads(request.data.decode("utf-8"))
        self.assertIs(payload["store"], False)

    def test_openai_requires_explicit_zero_retention_approval_before_network(self):
        settings = SimpleNamespace(
            ai_provider="openai",
            has_api_key=True,
            ai_require_zero_retention=True,
            ai_openai_zdr_approved=False,
        )
        with patch.object(provider_client, "settings", settings), patch(
            "provider_client.urllib.request.urlopen"
        ) as urlopen:
            with self.assertRaisesRegex(provider_client.NonRetryableAiProviderError, "has not been approved"):
                provider_client.call_structured_response(
                    model="test-model",
                    instructions="sys",
                    user_input="test input",
                    schema_name="schema",
                    schema={"type": "object"},
                )
        urlopen.assert_not_called()

    def test_gemini_fails_closed_without_network_call_when_unverified_retention_disallowed(self):
        settings = SimpleNamespace(
            ai_api_key="test-secret",
            ai_base_url="https://example.test/v1beta/models",
            ai_provider="gemini",
            has_api_key=True,
            ai_require_zero_retention=True,
            ai_allow_unverified_retention=False,
        )

        with patch.object(provider_client, "settings", settings), patch(
            "provider_client.urllib.request.urlopen"
        ) as urlopen:
            with self.assertRaises(provider_client.NonRetryableAiProviderError) as raised:
                provider_client.call_structured_response(
                    model="gemini-2.5-flash",
                    instructions="sys",
                    user_input="test input",
                    schema_name="schema",
                    schema={"type": "object"},
                )

        urlopen.assert_not_called()
        self.assertIn("zero-retention", str(raised.exception).lower())

    def test_gemini_allowed_path_does_not_add_unsupported_flags(self):
        settings = SimpleNamespace(
            ai_api_key="test-secret",
            ai_base_url="https://example.test/v1beta/models",
            ai_provider="gemini",
            has_api_key=True,
            ai_require_zero_retention=True,
            ai_allow_unverified_retention=True,
        )

        with patch.object(provider_client, "settings", settings), patch(
            "provider_client.urllib.request.urlopen", return_value=_Response()
        ) as urlopen:
            result = provider_client.call_structured_response(
                model="gemini-2.5-flash",
                instructions="sys",
                user_input="test input",
                schema_name="schema",
                schema={"type": "object"},
            )

        self.assertEqual(result, {"ok": True})
        request = urlopen.call_args.args[0]
        payload = json.loads(request.data.decode("utf-8"))
        self.assertNotIn("store", payload)
        self.assertNotIn("store", payload.get("generationConfig", {}))


if __name__ == "__main__":
    unittest.main()
