import os
import unittest
from unittest.mock import patch

from config import load_settings


class ConfigDefaultsTest(unittest.TestCase):
    def test_ai_and_ocr_are_disabled_without_explicit_opt_in(self):
        with patch.dict(os.environ, {}, clear=True):
            settings = load_settings()

        self.assertFalse(settings.ai_enabled)
        self.assertFalse(settings.ocr_enabled)

    def test_ai_and_ocr_require_explicit_true_flags_to_enable(self):
        with patch.dict(os.environ, {"AI_ENABLED": "true", "OCR_ENABLED": "true"}, clear=True):
            settings = load_settings()

        self.assertTrue(settings.ai_enabled)
        self.assertTrue(settings.ocr_enabled)


if __name__ == "__main__":
    unittest.main()
