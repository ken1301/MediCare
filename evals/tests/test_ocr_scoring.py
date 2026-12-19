"""Scoring of the AI prescription parser against evals/ocr/prescriptions.json."""

import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))

import run_ocr_ai_eval as ocr  # noqa: E402

AMOX = {
    "medicineName": "Amoxicillin 250mg",
    "doseQuantity": 1,
    "doseUnit": "TABLET",
    "timesPerDay": 2,
    "asNeeded": False,
    "durationDays": 5,
}
PARA = {
    "medicineName": "Paracetamol 250mg",
    "doseQuantity": 1,
    "doseUnit": "SACHET",
    "timesPerDay": None,
    "asNeeded": True,
    "durationDays": 5,
}
AMOX_AI = {
    "medicineName": "Amoxicillin 250mg",
    "totalQuantity": 20,
    "unit": "viên",
    "dosage": "1 viên",
    "frequency": "TWICE_DAILY",
    "timesPerDay": 2,
    "frequencyRequiresReview": False,
    "durationDays": 5,
}
PARA_AI = {
    "medicineName": "Paracetamol 250mg",
    "unit": "gói",
    "dosage": "1 gói",
    "frequency": "AS_NEEDED",
    "frequencyRequiresReview": False,
    "durationDays": 5,
}


class ScoreItemsTest(unittest.TestCase):
    def test_full_match_scores_every_field(self):
        score = ocr.score_items([AMOX, PARA], [AMOX_AI, PARA_AI])
        self.assertEqual(set(score), set(ocr.FIELDS))
        for field in ocr.FIELDS:
            self.assertEqual(score[field], (2, 2), field)

    def test_missing_medicine_counts_its_fields_wrong(self):
        score = ocr.score_items([AMOX, PARA], [AMOX_AI])
        for field in ocr.FIELDS:
            self.assertEqual(score[field], (1, 2), field)

    def test_order_of_the_ai_list_does_not_matter(self):
        score = ocr.score_items([AMOX, PARA], [PARA_AI, AMOX_AI])
        self.assertEqual(score["name"], (2, 2))

    def test_as_needed_read_from_vietnamese_frequency(self):
        item = dict(PARA_AI, frequency="Khi cần")
        self.assertEqual(ocr.score_items([PARA], [item])["asNeeded"], (1, 1))

    def test_dose_and_unit_read_from_dosage(self):
        item = dict(AMOX_AI, dosage="1/2 viên", unit=None)
        actual = ocr.actual_values(item)
        self.assertEqual((actual["dose"], actual["unit"]), (0.5, "TABLET"))

    def test_dose_skips_the_times_a_day(self):
        item = dict(AMOX_AI, dosage="Ngày uống 2 lần, mỗi lần 1 viên, sau ăn")
        actual = ocr.actual_values(item)
        self.assertEqual((actual["dose"], actual["unit"]), (1.0, "TABLET"))

    def test_reordered_name_still_matches(self):
        siro = {
            "medicineName": "Siro ho Prospan 100ml",
            "doseQuantity": 5,
            "doseUnit": "ML",
            "timesPerDay": 3,
            "asNeeded": False,
            "durationDays": 5,
        }
        item = {"medicineName": "Prospan (siro ho) 100ml", "dosage": "Sáng 5ml, chiều 5ml, tối 5ml",
                "frequency": "THREE_TIMES_DAILY", "durationDays": 5}
        score = ocr.score_items([siro], [item])
        self.assertEqual(score["name"], (0, 1))
        self.assertEqual(score["dose"], (1, 1))

    def test_space_before_the_unit_does_not_matter(self):
        item = dict(AMOX_AI, medicineName="Amoxicillin 250 mg")
        self.assertEqual(ocr.score_items([AMOX], [item])["name"], (1, 1))

    def test_missing_strength_is_still_wrong(self):
        item = dict(AMOX_AI, medicineName="Amoxicillin")
        self.assertEqual(ocr.score_items([AMOX], [item])["name"], (0, 1))

    def test_wrong_duration_is_counted(self):
        item = dict(AMOX_AI, durationDays=7)
        self.assertEqual(ocr.score_items([AMOX], [item])["durationDays"], (0, 1))


class StripPersonalLinesTest(unittest.TestCase):
    def test_drops_who_and_where(self):
        text = "PHÒNG KHÁM NHI AN BÌNH\nHọ tên: Bé Mẫu A   Tuổi: 4\nChẩn đoán: Viêm họng\n1. Amoxicillin 250mg\nBác sĩ: Mẫu B"
        self.assertEqual(ocr.strip_personal_lines(text), "1. Amoxicillin 250mg")


if __name__ == "__main__":
    unittest.main()
