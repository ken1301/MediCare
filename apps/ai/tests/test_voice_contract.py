import asyncio
import os
import unittest
from types import SimpleNamespace
from unittest.mock import patch

from fastapi import HTTPException

from config import load_settings
from routers import voice
from schemas.chat_schemas import TTSRequest


class VoiceContractTest(unittest.TestCase):
    def test_config_default_and_parsing(self):
        env_without_tts = os.environ.copy()
        env_without_tts.pop("AI_TTS_MOCK_ENABLED", None)
        with patch.dict(os.environ, env_without_tts, clear=True):
            settings = load_settings()
            self.assertFalse(settings.ai_tts_mock_enabled)

        with patch.dict(os.environ, {"AI_TTS_MOCK_ENABLED": "true"}):
            settings = load_settings()
            self.assertTrue(settings.ai_tts_mock_enabled)

        with patch.dict(os.environ, {"AI_TTS_MOCK_ENABLED": "false"}):
            settings = load_settings()
            self.assertFalse(settings.ai_tts_mock_enabled)

    def test_tts_disabled_returns_503_and_no_fake_audio(self):
        mock_settings = SimpleNamespace(ai_tts_mock_enabled=False)
        with patch.object(voice, "settings", mock_settings):
            with self.assertRaises(HTTPException) as ctx:
                asyncio.run(voice.generate_tts(TTSRequest(text="Xin chào")))

        self.assertEqual(ctx.exception.status_code, 503)
        self.assertEqual(ctx.exception.detail, "TTS provider is not configured.")

    def test_tts_enabled_returns_existing_mock_response(self):
        mock_settings = SimpleNamespace(ai_tts_mock_enabled=True)
        with patch.object(voice, "settings", mock_settings):
            response = asyncio.run(voice.generate_tts(TTSRequest(text="Xin chào")))

        self.assertEqual(response.data.audio_base64, voice.MOCK_MP3_BASE64)


if __name__ == "__main__":
    unittest.main()
