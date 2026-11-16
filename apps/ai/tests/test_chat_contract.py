import asyncio
import unittest
from types import SimpleNamespace
from unittest.mock import patch

from fastapi import HTTPException
from pydantic import ValidationError

from routers import chat
from schemas.chat_schemas import ChatRequest, StructuredChatPayload


class ChatContractTest(unittest.TestCase):
    @staticmethod
    def _provider_payload(schema_version="chat.v2"):
        return {
            "schemaVersion": schema_version,
            "intent": "general_health",
            "summary": "Health summary",
            "advice": ["Stay hydrated"],
            "riskLevel": "low",
            "followUpQuestions": [],
            "recommendedActions": [],
            "safety": {
                "needsDoctor": False,
                "needsEmergency": False,
                "disclaimer": "Test disclaimer",
            },
            "sourceRefs": [],
            "contextUsed": "NONE",
        }

    def test_json_schema_requires_and_pins_chat_v2(self):
        self.assertIn("schemaVersion", chat.CHAT_JSON_SCHEMA["required"])
        self.assertEqual(
            chat.CHAT_JSON_SCHEMA["properties"]["schemaVersion"]["enum"],
            ["chat.v2"],
        )

    def test_disabled_path_fails_closed(self):
        settings = SimpleNamespace(ai_enabled=False, has_api_key=False)
        with patch.object(chat, "settings", settings):
            with self.assertRaises(HTTPException) as raised:
                asyncio.run(chat.chat_with_ai(ChatRequest(message="hello")))
        self.assertEqual(raised.exception.status_code, 503)

    def test_provider_path_serializes_chat_v2(self):
        settings = SimpleNamespace(
            ai_enabled=True,
            has_api_key=True,
            ai_model_chat="test-model",
        )
        with patch.object(chat, "settings", settings), patch(
            "routers.chat.call_structured_response",
            return_value=self._provider_payload(),
        ) as provider:
            reply = asyncio.run(chat.chat_with_ai(ChatRequest(message="hello")))

        provider.assert_called_once()
        self.assertEqual(reply.structured.schema_version, "chat.v2")
        self.assertEqual(reply.model_dump(by_alias=True)["structured"]["schemaVersion"], "chat.v2")

    def test_model_rejects_invalid_schema_version(self):
        with self.assertRaises(ValidationError):
            StructuredChatPayload(**self._provider_payload("chat.v3"))

    def test_provider_rejects_invalid_schema_version_as_502(self):
        settings = SimpleNamespace(
            ai_enabled=True,
            has_api_key=True,
            ai_model_chat="test-model",
        )
        with patch.object(chat, "settings", settings), patch(
            "routers.chat.call_structured_response",
            return_value=self._provider_payload("chat.v3"),
        ):
            with self.assertRaises(HTTPException) as raised:
                asyncio.run(chat.chat_with_ai(ChatRequest(message="hello")))

        self.assertEqual(raised.exception.status_code, 502)

    def test_provider_rejects_missing_schema_version_as_502(self):
        settings = SimpleNamespace(
            ai_enabled=True,
            has_api_key=True,
            ai_model_chat="test-model",
        )
        payload = self._provider_payload()
        payload.pop("schemaVersion")
        with patch.object(chat, "settings", settings), patch(
            "routers.chat.call_structured_response",
            return_value=payload,
        ):
            with self.assertRaises(HTTPException) as raised:
                asyncio.run(chat.chat_with_ai(ChatRequest(message="hello")))

        self.assertEqual(raised.exception.status_code, 502)


if __name__ == "__main__":
    unittest.main()
