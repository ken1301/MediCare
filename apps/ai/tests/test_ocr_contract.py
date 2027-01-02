import asyncio
import unittest
from types import SimpleNamespace
from unittest.mock import patch

from pydantic import ValidationError

from routers.ocr import OCR_MEDICINE_INSTRUCTIONS, RawTextRequest, parse_medicine_text
from schemas.ocr_schemas import OcrMedicationItem


class OcrContractTest(unittest.TestCase):
    def test_instructions_ask_for_vietnamese_text_people_will_read(self):
        rule = next((line for line in OCR_MEDICINE_INSTRUCTIONS.splitlines() if "in Vietnamese" in line), "")
        for field in ("dose_instruction", "frequency", "warnings"):
            self.assertIn(field, rule)

    def test_instructions_keep_the_whole_medicine_name(self):
        rule = next((line for line in OCR_MEDICINE_INSTRUCTIONS.splitlines() if line.startswith("Write name")), "")
        self.assertIn("Siro ho", rule)
        self.assertIn("100ml", rule)

    def test_instructions_keep_schema_talk_out_of_warnings(self):
        rule = next((line for line in OCR_MEDICINE_INSTRUCTIONS.splitlines() if "warnings" in line and "schema" in line), "")
        self.assertIn("Never mention", rule)

    def test_instructions_keep_the_condition_with_the_frequency(self):
        # "khi sốt" left in the dose alone makes an as-needed medicine look like a daily one.
        rule = next((line for line in OCR_MEDICINE_INSTRUCTIONS.splitlines() if line.startswith("Put how often")), "")
        self.assertIn("any condition", rule)
        self.assertIn("khi sốt, cách 4-6 giờ", rule)

    def test_instructions_keep_warnings_short_and_new(self):
        # Warnings used to repeat what the app already marks, each with the same advice.
        rule = next((line for line in OCR_MEDICINE_INSTRUCTIONS.splitlines() if line.startswith("Add a warning only")), "")
        for part in ("At most one", "15 words", "already marks", "ask a doctor"):
            self.assertIn(part, rule)

    def test_positive_total_quantity_retained_in_model_dump(self):
        item = OcrMedicationItem(
            name="Amoxicillin",
            form="tablet",
            route="oral",
            total_quantity=10,
        )
        dumped = item.model_dump()
        self.assertEqual(dumped["total_quantity"], 10)

    def test_zero_total_quantity_is_rejected(self):
        with self.assertRaises(ValidationError):
            OcrMedicationItem(
                name="Amoxicillin",
                form="tablet",
                route="oral",
                total_quantity=0,
            )

    def test_provider_backed_parse_medicine_text_retains_total_quantity(self):
        mock_payload = {
            "schema_version": "ocr.medication.v1",
            "document_type": "prescription",
            "confidence": 0.95,
            "medications": [
                {
                    "name": "Paracetamol",
                    "strength": "500mg",
                    "form": "tablet",
                    "dose_instruction": "1 tablet",
                    "frequency": "2 times daily",
                    "duration_days": 5,
                    "total_quantity": 10,
                    "route": "oral",
                    "confidence": 0.98,
                    "warnings": [],
                }
            ],
            "warnings": [],
            "raw_text": "Paracetamol 500mg, 10 tablets",
            "safety": {
                "requires_confirmation": True,
                "can_save_directly": False,
                "disclaimer": "Verify details",
            },
        }

        mock_settings = SimpleNamespace(
            ocr_enabled=True,
            has_api_key=True,
            ai_model_ocr="test-ocr-model",
        )

        with patch("routers.ocr.settings", mock_settings), patch(
            "routers.ocr.call_structured_response", return_value=mock_payload
        ) as mock_call:
            request = RawTextRequest(raw_text="Paracetamol 500mg, 10 tablets")
            result = asyncio.run(parse_medicine_text(request))
            mock_call.assert_called_once()
            self.assertEqual(result.medications[0].total_quantity, 10)
            self.assertEqual(result.model_dump()["medications"][0]["total_quantity"], 10)


if __name__ == "__main__":
    unittest.main()
