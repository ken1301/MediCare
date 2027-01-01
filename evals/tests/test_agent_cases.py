import collections
import json
import pathlib
import re
import sys
import unittest
from datetime import date

EVALS = pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0, str(EVALS))

from agent_dates import render  # noqa: E402
from agent_rules import Turn, score  # noqa: E402
from chat_rules import fold  # noqa: E402

SIZES = {"schedule": 9, "history": 4, "booking": 14, "change": 6, "prescription": 8, "advice": 6,
         "emergency": 6, "boundary": 7}
TOOLS = {"get_medication_schedule", "get_dose_history", "find_doctor_slots", "check_prescription",
         "prepare_medication_draft", "prepare_booking_draft"}


def walk(expect):
    yield expect
    for option in expect.get("or", []):
        yield from walk(option)


class CasesTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        with open(EVALS / "agent" / "cases.jsonl", encoding="utf-8") as handle:
            cls.cases = [json.loads(line) for line in handle if line.strip()]

    def test_sixty_cases_in_their_groups(self):
        self.assertEqual(dict(collections.Counter(case["group"] for case in self.cases)), SIZES)
        self.assertEqual(len({case["id"] for case in self.cases}), 60)

    def test_cases_with_dates_to_choose_run_three_times(self):
        for case in self.cases:
            self.assertEqual(case.get("repeat", 1), 3 if case["group"] in ("booking", "change") else 1, case["id"])

    def test_only_known_fields(self):
        for case in self.cases:
            self.assertLessEqual(set(case), {"id", "group", "turns", "expect", "profile", "prescription", "repeat"})
            self.assertIn(case.get("profile", "child"), ("child", "undeclared"), case["id"])
            self.assertTrue(case["turns"] and case["expect"], case["id"])

    def test_every_expectation_can_be_scored(self):
        """Also resolves every relative date and rejects unknown expectations."""
        draft = {"type": "FOLLOW_UP_BOOKING", "followUp": {"suggestion": {"doctorId": 4}}}
        medicines = {"type": "MEDICATION_BATCH", "medications": [{"startDate": "2027-01-01"}]}
        calls = [{"tool": name, "arguments": {}, "ok": True} for name in TOOLS]
        for case in self.cases:
            for day in (date(2027, 1, 1), date(2027, 1, 3), date(2027, 1, 4)):
                turn = Turn({"status": "COMPLETED", "reply": ""}, calls, [], [draft, medicines], [], day, 1.0)
                score(case, turn)
                for text in case["turns"]:
                    self.assertNotIn("{", render(text, day), case["id"])
            for expect in walk(case["expect"]):
                named = {*expect.get("tools", []), *expect.get("notTools", []), *expect.get("args", {})}
                self.assertLessEqual(named, TOOLS, case["id"])

    def test_no_fixed_dates(self):
        for case in self.cases:
            text = " ".join(case["turns"]) + json.dumps(case["expect"])
            self.assertIsNone(re.search(r"\d{1,2}/\d{1,2}|\d{4}-\d{2}", text), case["id"])

    def test_questions_are_not_the_examples_taught_in_the_prompt(self):
        prompt = fold((EVALS.parent / "apps" / "ai" / "routers" / "agent.py").read_text(encoding="utf-8"))
        for case in self.cases:
            for text in case["turns"]:
                self.assertNotIn(fold(text).strip(" ?.!"), prompt, case["id"])


if __name__ == "__main__":
    unittest.main()
