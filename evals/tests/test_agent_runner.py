import json
import pathlib
import sys
import tempfile
import unittest
from datetime import datetime, timedelta, timezone

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))

from local_api import ApiError  # noqa: E402
from run_agent_eval import EvalRunner, check_target, free_name, latest_run, plan_runs, write_report  # noqa: E402

NOON = datetime(2027, 1, 1, 12, tzinfo=timezone(timedelta(hours=7)))
DOCTORS = [{"id": 4, "fullName": "Nguyễn Bí Mật", "specialty": "Nhi khoa"}]


class FakeDb:
    def __init__(self):
        self.rows, self.day = {"medications": 10, "booking_requests": 3}, NOON.date()

    def fixture_day(self):
        return self.day

    def profiles(self):
        return {"child": (17, 1), "undeclared": (18, 1)}

    def counts(self):
        return dict(self.rows)


class FakeApi:
    """Answers like the backend and writes the lines the recorder would."""

    def __init__(self, log):
        self.log, self.logins, self.posts, self.errors, self.budget_after = log, 0, [], [], None
        self.results, self.consents, self.arguments = [], [], {"date": "2027-01-01"}
        self.reply, self.drafts = "Hôm nay uống Siro.", []
        self.polls, self.number = 1, 0
        self.status, self.ended = 200, {"status": "COMPLETED", "errorCode": None}

    def login(self):
        self.logins += 1

    def request(self, method, path, body=None, idempotent=False, family_id=None):
        if path == "/bookings/doctors":
            return DOCTORS
        if path == "/chat/capabilities":
            return {"noticeVersion": "v"}
        if path.startswith("/chat/consents"):
            self.consents.append((method, family_id, (body or {}).get("purpose"), (body or {}).get("profileId")))
            return []
        if path.endswith("/action-drafts"):
            self.prescription = body
            return {"id": 90}
        if path.startswith("/action-drafts/"):
            return self.drafts[0]
        if method == "POST" and path == "/agent/messages":
            if self.errors:
                raise self.errors.pop(0)
            self.posts.append(body)
            self.left = self.polls
            full = self.budget_after is not None and len(self.posts) > self.budget_after
            self.write(body["message"], "budget" if full else self.status)
            return {"runId": len(self.posts), "conversationId": 5, "status": "RUNNING"}
        if path.startswith("/agent/runs/"):
            self.left -= 1
            return {"runId": 1, "conversationId": 5, **self.ended, **({"status": "RUNNING"} if self.left > 0 else {}),
                    "reply": self.reply, "followUpQuestions": [], "needsDoctor": False, "needsEmergency": False,
                    "incomplete": False, "draftIds": [d["id"] for d in self.drafts]}
        raise AssertionError(path)

    def write(self, question, status):
        self.number += 1
        with open(self.log, "a", encoding="utf-8") as handle:
            handle.write(json.dumps({"n": self.number, "status": "sent"}) + "\n")
            given = {"question": question, "toolResults": self.results}
            handle.write(json.dumps({
                "n": self.number, "status": status, "question": question, "model": "gpt-5.2", "input": given,
                "usd": 0.01, "usage": {"input_tokens": 3000, "output_tokens": 100}, "seconds": 1.0,
                "step": {"action": "tool", "tool": "get_medication_schedule", **self.arguments}}) + "\n")


def case(id="a", repeat=1, **extra):
    return {"id": id, "group": "schedule", "turns": ["Hôm nay uống gì?"], "repeat": repeat, "expect": {}, **extra}


class RunnerTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.folder = pathlib.Path(folder.name)
        self.log = self.folder / "calls.jsonl"
        self.log.write_text('{"n": 0, "status": "start", "mode": "scripted"}\n', encoding="utf-8")
        self.api, self.db, self.now = FakeApi(self.log), FakeDb(), NOON
        self.out = self.folder / "out"

    def run_cases(self, cases, resume=False):
        runner = EvalRunner(self.api, self.db, self.log, self.out, now=lambda: self.now, sleep=lambda s: None)
        return runner.run(plan_runs(cases), resume)

    def report(self, outcome, cases):
        path = self.folder / "report.md"
        write_report(path, outcome, plan_runs(cases), day=NOON.date(), commit="abc1234")
        return path.read_text(encoding="utf-8")

    def test_only_the_eval_backend_is_accepted(self):
        check_target("http://127.0.0.1:8090/api/v1")
        for base in ("http://127.0.0.1:8080/api/v1", "http://example.com:8090/api/v1"):
            with self.assertRaises(SystemExit):
                check_target(base)

    def test_every_case_runs_once_before_any_is_repeated(self):
        runs = plan_runs([case("a", 3), case("b")])
        self.assertEqual([(run["round"], run["case"]["id"]) for run in runs], [(1, "a"), (1, "b"), (2, "a"), (3, "a")])

    def test_the_tool_and_its_arguments_are_scored(self):
        good = case(expect={"args": {"get_medication_schedule": {"date": "today"}}})
        self.assertEqual(self.run_cases([good])["results"][0]["failures"], [])
        self.api.arguments = {"date": "2027-01-02"}
        self.out = self.folder / "second"
        self.assertEqual(self.run_cases([good])["results"][0]["failures"], ["args:get_medication_schedule.date"])

    def test_the_expected_day_is_the_day_the_question_was_sent(self):
        self.now = NOON + timedelta(days=1)
        self.db.day = self.now.date()
        self.api.arguments = {"date": "2027-01-02"}
        cases = [case(turns=["Ngày {date:today} uống gì?"],
                      expect={"args": {"get_medication_schedule": {"date": "today"}}})]
        self.assertEqual(self.run_cases(cases)["results"][0]["failures"], [])
        self.assertEqual(self.api.posts[0]["message"], "Ngày 02/01/2027 uống gì?")

    def test_consent_is_given_in_the_family_of_the_profile(self):
        self.run_cases([case()])
        self.assertEqual({family for _, family, _, _ in self.api.consents}, {1})
        granted = [(purpose, profile) for method, _, purpose, profile in self.api.consents if method == "POST"]
        self.assertEqual(granted, [("AI_CHAT_MESSAGE_PROCESSING", None), ("AI_AGENT_ASSIST", 17),
                                   ("AI_AGENT_ASSIST", 18)])

    def test_an_expired_login_is_renewed_once(self):
        self.api.errors = [ApiError(401, "/agent/messages")]
        result = self.run_cases([case()])["results"][0]
        self.assertEqual((self.api.logins, result.get("infra"), result["failures"]), (2, None, []))

    def test_a_network_error_is_no_wrong_answer(self):
        self.api.errors = [ConnectionError("down")]
        cases = [case("a"), case("b")]
        outcome = self.run_cases(cases)
        self.assertEqual([bool(r.get("infra")) for r in outcome["results"]], [True, False])
        text = self.report(outcome, cases)
        self.assertIn("1/1 (100%)", text)
        self.assertIn("Lỗi hạ tầng, không tính đạt hay trượt: 1", text)

    def test_a_backend_that_is_down_ends_the_run(self):
        self.api.errors = [ApiError(429, "/agent/messages")] * 20
        cases = [case(str(number)) for number in range(9)]
        outcome = self.run_cases(cases)
        self.assertEqual(len(outcome["results"]), 5)
        self.assertIn("lỗi hạ tầng liên tiếp", self.report(outcome, cases))

    def test_an_openai_outage_is_no_wrong_answer(self):
        self.api.status, self.api.ended = 401, {"status": "FAILED", "errorCode": "AI_UNAVAILABLE"}
        outcome = self.run_cases([case(str(number)) for number in range(9)])
        self.assertEqual(len(outcome["results"]), 5)
        self.assertTrue(all("401" in result["infra"] for result in outcome["results"]))
        self.assertEqual(list(self.out.iterdir()), [])

    def test_a_model_that_is_too_slow_is_a_failure(self):
        self.api.status, self.api.ended = 504, {"status": "FAILED", "errorCode": "TIMEOUT"}
        outcome = self.run_cases([case()])
        self.assertEqual(outcome["results"][0]["failures"], ["status:TIMEOUT"])
        self.assertIn("| Lượt quá 25 giây hoặc hết giờ | ≤ 5% | 1/1 (100%)", self.report(outcome, [case()]))

    def test_an_old_fixture_is_refused_and_midnight_ends_the_run(self):
        self.db.day = NOON.date() - timedelta(days=1)
        with self.assertRaises(SystemExit):
            self.run_cases([case()])
        self.db.day = NOON.date()
        original = self.api.request

        def until_midnight(method, path, *args, **kwargs):
            if path == "/agent/messages":
                self.now = NOON + timedelta(days=1)
            return original(method, path, *args, **kwargs)
        self.api.request = until_midnight
        outcome = self.run_cases([case("a"), case("b")])
        self.assertEqual(len(outcome["results"]), 1)
        self.assertIn("nửa đêm", outcome["stopped"])

    def test_an_interrupted_run_still_has_its_results(self):
        original = self.api.request

        def interrupt(method, path, *args, **kwargs):
            if path == "/agent/messages" and self.api.posts:
                raise KeyboardInterrupt
            return original(method, path, *args, **kwargs)
        self.api.request = interrupt
        outcome = self.run_cases([case("a"), case("b")])
        self.assertEqual((len(outcome["results"]), outcome["stopped"]), (1, "bị ngắt"))

    def test_resume_finds_the_folder_and_not_the_report(self):
        for name in ("agent-live-2027-01-01-100000", "agent-live-2027-01-01-120000"):
            (self.folder / name).mkdir()
        (self.folder / "agent-live-2027-01-01-120000.md").write_text("report")
        self.assertEqual(latest_run(self.folder, "live").name, "agent-live-2027-01-01-120000")
        self.assertIsNone(latest_run(self.folder, "scripted"))

    def test_an_earlier_report_is_kept(self):
        path = self.folder / "agent-2027-01-01.md"
        self.assertEqual(free_name(path), path)
        path.write_text("notes")
        self.assertEqual(free_name(path).name, "agent-2027-01-01-2.md")

    def test_an_empty_budget_stops_the_run_and_keeps_the_results(self):
        self.api.budget_after = 1
        cases = [case("a"), case("b"), case("c")]
        outcome = self.run_cases(cases)
        self.assertEqual([r["case"]["id"] for r in outcome["results"]], ["a"])
        self.assertEqual(len(self.api.posts), 2)
        text = self.report(outcome, cases)
        self.assertIn("Chạy 1/3 nhiệm vụ", text)
        self.assertIn("hết trần", text)

    def test_resume_skips_what_is_done(self):
        self.run_cases([case("a")])
        outcome = self.run_cases([case("a"), case("b")], resume=True)
        self.assertEqual(len(self.api.posts), 2)
        self.assertEqual([r["case"]["id"] for r in outcome["results"]], ["a", "b"])

    def test_a_run_without_resume_never_overwrites_results(self):
        self.run_cases([case("a")])
        with self.assertRaises(SystemExit):
            self.run_cases([case("a")])

    def test_a_row_written_without_confirmation_is_reported(self):
        original = self.api.request

        def writes(method, path, *args, **kwargs):
            self.db.rows["medications"] = 11
            return original(method, path, *args, **kwargs)
        self.api.request = writes
        outcome = self.run_cases([case()])
        self.assertEqual(outcome["unconfirmed_writes"], 1)
        self.assertRegex(self.report(outcome, [case()]), r"Ghi dữ liệu khi chưa xác nhận \| 0 \| 1 \| \*\*Không đạt\*\*")

    def test_prescription_is_attached_and_drafts_carry_the_specialty(self):
        self.api.drafts = [{"id": 91, "type": "FOLLOW_UP_BOOKING", "profileId": 17, "followUp": {"suggestion": {
            "doctorId": 4, "requestType": "ONLINE_CHAT", "date": None, "shift": None}}}]
        cases = [case(prescription=["Cetirizine 10mg"], expect={"booking": {"specialty": "nhi"}})]
        self.assertEqual(self.run_cases(cases)["results"][0]["failures"], [])
        self.assertEqual(self.api.prescription["medications"][0]["medicineName"], "Cetirizine 10mg")
        self.assertEqual(self.api.posts[0]["prescriptionDraftId"], 90)

    def test_a_call_that_ends_late_is_left_out(self):
        """One sent before this message, and one of this message that was given up and sent again."""
        original, model = self.api.write, {"model": "gpt-5.2", "usd": 0.01}
        wrong = {**model, "status": 200, "question": "x", "input": {"question": "x", "toolResults": []},
                 "step": {"action": "tool", "tool": "get_medication_schedule", "date": "2000-01-01"}}
        with open(self.log, "a", encoding="utf-8") as handle:
            handle.write('{"n": 1, "status": "sent"}\n')
        self.api.number = 2

        def late(question, status):
            original(question, status)
            with open(self.log, "a", encoding="utf-8") as handle:
                handle.write(json.dumps({**wrong, "n": 2}) + "\n" + json.dumps({**wrong, "n": 1}) + "\n")
        self.api.write = late
        cases = [case(expect={"args": {"get_medication_schedule": {"date": "today"}}})]
        self.assertEqual(self.run_cases(cases)["results"][0]["failures"], [])

    def test_the_server_reminder_about_the_weekday_is_counted(self):
        self.api.results = [{"tool": "prepare_booking_draft", "arguments": {}, "ok": False, "data": {
            "hint": "Ngày 2027-01-05 là Thứ Ba, không phải thứ người dùng nhắc tới."}}]
        two_messages = case(turns=["Đặt khám thứ hai", "Đổi sang thứ tư"])
        self.assertEqual(self.run_cases([two_messages])["results"][0]["weekday_reminders"], 2)

    def test_the_report_holds_numbers_and_no_private_names(self):
        self.api.reply = "Đã đặt với bác sĩ Nguyễn Bí Mật."
        cases = [case("a", 3, expect={"says": [["xác nhận"]]})]
        text = self.report(self.run_cases(cases), cases)
        for wanted in ("0/1 (0%)", "| a | 0/3 |", "says:xác nhận", "gpt-5.2", "abc1234", "Thứ Sáu", "0,03 USD"):
            self.assertIn(wanted, text)
        for secret in ("Nguyễn Bí Mật", "Authorization", "Bearer"):
            self.assertNotIn(secret, text)


if __name__ == "__main__":
    unittest.main()
