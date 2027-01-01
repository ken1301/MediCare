import json
import pathlib
import sys
import tempfile
import threading
import unittest
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / "agent"))

from recorder import Recorder, cost, make_server, read_log  # noqa: E402

CALENDAR = ["2027-01-02 Thứ Bảy", "2027-01-03 Chủ Nhật", "2027-01-04 Thứ Hai", "2027-01-05 Thứ Ba"]


def payload(question="Hôm nay uống thuốc gì?", results=(), **extra):
    given = {"question": question, "today": "2027-01-01", "calendar": CALENDAR, "tools": ["x"],
             "pendingBooking": None, "mustAnswer": False, "toolResults": list(results), **extra}
    return {"model": "gpt-5.2", "instructions": "secret instructions", "input": json.dumps(given)}


class FakeOpenAi:
    """Stands in for OpenAI: remembers what it was sent and answers as told."""

    def __init__(self):
        self.requests = []
        self.status = 200
        self.usage = {"input_tokens": 1000, "output_tokens": 100}
        fake = self

        class Handler(BaseHTTPRequestHandler):
            def do_POST(self):
                fake.requests.append(dict(self.headers))
                self.rfile.read(int(self.headers["Content-Length"]))
                step = json.dumps({"action": "tool", "tool": "get_medication_schedule", "date": "2027-01-01"})
                body = {"output": [{"content": [{"text": step}]}], "usage": fake.usage}
                raw = json.dumps(body if fake.status == 200 else {"error": "down"}).encode()
                self.send_response(fake.status)
                self.send_header("Content-Length", str(len(raw)))
                self.end_headers()
                self.wfile.write(raw)

            def log_message(self, *args):
                pass

        self.server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        self.url = f"http://127.0.0.1:{self.server.server_port}"


class RecorderTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.log = pathlib.Path(folder.name) / "calls.jsonl"
        self.openai = FakeOpenAi()
        self.serve(self.openai.server)

    def serve(self, server):
        threading.Thread(target=server.serve_forever, args=(0.01,), daemon=True).start()
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)
        return f"http://127.0.0.1:{server.server_port}"

    def start(self, mode="live", max_calls=10, max_usd=5.0):
        recorder = Recorder(mode, self.log, max_calls, max_usd, upstream=self.openai.url)
        return self.serve(make_server(("127.0.0.1", 0), recorder))

    def post(self, url, body=None):
        request = urllib.request.Request(url, data=json.dumps(body or payload()).encode(), method="POST",
                                         headers={"Authorization": "Bearer sk-very-secret"})
        try:
            with urllib.request.urlopen(request, timeout=10) as response:
                return response.status, json.loads(response.read())
        except urllib.error.HTTPError as error:
            with error:
                return error.code, None

    def step(self, url, **given):
        status, body = self.post(url, payload(**given))
        self.assertEqual(status, 200)
        return json.loads(body["output_text"])

    def calls(self):
        return [line for line in read_log(self.log) if line["status"] not in ("start", "sent")]

    def test_plain_text_from_the_prescription_parser_is_passed_on(self):
        url = self.start()
        for text in ("Paracetamol 500mg\nNgày uống 2 lần", "123"):
            status, _ = self.post(url, {"model": "gpt-6-luna", "input": text})
            self.assertEqual(status, 200)
            self.assertEqual(read_log(self.log)[-1]["input"], {"text": text})
        self.assertEqual(len(self.openai.requests), 2)

    def test_cost_counts_cached_input_at_its_own_price(self):
        self.assertEqual(cost("gpt-5.2", {"input_tokens": 1_000_000, "output_tokens": 0}), 1.75)
        self.assertEqual(cost("gpt-5.2", {"input_tokens": 0, "output_tokens": 1_000_000}), 14.0)
        self.assertAlmostEqual(cost("gpt-5.2", {"input_tokens": 1_000_000, "output_tokens": 0,
                                     "input_tokens_details": {"cached_tokens": 1_000_000}}), 0.175)

    def test_each_model_has_its_own_price(self):
        self.assertAlmostEqual(cost("gpt-6-luna", {"input_tokens": 1_000_000, "output_tokens": 1_000_000}), 0.6)
        self.assertAlmostEqual(cost("gpt-6-luna", {"input_tokens": 3_000_000, "output_tokens": 0, "input_tokens_details": {
            "cached_tokens": 1_000_000, "cache_write_tokens": 1_000_000}}), 0.1 + 0.01 + 0.125)

    def test_a_model_without_a_known_price_is_not_called(self):
        status, _ = self.post(self.start(), {**payload(), "model": "gpt-unknown"})
        self.assertEqual((status, self.openai.requests), (400, []))

    def test_the_key_is_passed_on_but_never_logged(self):
        status, _ = self.post(self.start())
        self.assertEqual(status, 200)
        self.assertEqual(self.openai.requests[0]["Authorization"], "Bearer sk-very-secret")
        written = self.log.read_text(encoding="utf-8")
        self.assertNotIn("sk-very-secret", written)
        self.assertNotIn("Authorization", written)
        call = self.calls()[0]
        self.assertEqual(call["question"], "Hôm nay uống thuốc gì?")
        self.assertEqual(call["step"]["tool"], "get_medication_schedule")
        self.assertEqual(call["status"], 200)
        self.assertAlmostEqual(call["usd"], 0.00315)

    def test_nothing_reaches_openai_past_the_call_cap(self):
        url = self.start(max_calls=1)
        self.assertEqual(self.post(url)[0], 200)
        self.assertEqual(self.post(url)[0], 402)
        self.assertEqual(len(self.openai.requests), 1)
        self.assertEqual(self.calls()[-1]["status"], "budget")

    def test_nothing_reaches_openai_past_the_money_cap(self):
        self.openai.usage = {"input_tokens": 3_000_000, "output_tokens": 0}
        url = self.start(max_usd=5.0)
        self.assertEqual([self.post(url)[0] for _ in range(2)], [200, 402])

    def test_a_restart_keeps_what_was_already_spent(self):
        self.assertEqual(self.post(self.start(max_calls=1))[0], 200)
        self.assertEqual(self.post(self.start(max_calls=1))[0], 402)

    def test_an_openai_error_is_passed_on_and_logged(self):
        self.openai.status = 500
        self.assertEqual(self.post(self.start())[0], 500)
        self.assertEqual(self.calls()[0]["status"], 500)

    def test_arrival_is_noted_before_the_answer(self):
        self.post(self.start())
        self.assertEqual([(line["n"], line["status"]) for line in read_log(self.log)],
                         [(0, "start"), (1, "sent"), (1, 200)])

    def test_an_unreachable_openai_is_told_from_a_slow_one(self):
        self.openai.url = "http://127.0.0.1:9"
        self.assertEqual(self.post(self.start())[0], 503)

    def test_a_cut_off_line_does_not_lose_the_others(self):
        self.log.write_text('{"n": 1, "status": 200}\n{"n": 2, "sta', encoding="utf-8")
        self.assertEqual([line["n"] for line in read_log(self.log)], [1])

    def test_scripted_mode_never_calls_openai(self):
        url = self.start("scripted")
        first = self.step(url)
        self.assertEqual((first["tool"], first["date"]), ("get_medication_schedule", "2027-01-01"))
        found = {"tool": "get_medication_schedule", "arguments": {}, "ok": True, "data": {
            "doses": [{"time": "08:00", "medicine": "Siro", "dose": "2,5 ml"}], "asNeeded": []}}
        answer = self.step(url, results=[found])
        self.assertEqual(answer["action"], "answer")
        self.assertIn("Siro 2,5 ml", answer["reply"])
        self.assertEqual(self.openai.requests, [])
        self.assertEqual(sum(call["usd"] for call in self.calls()), 0)

    def test_the_scripted_booking_picks_the_wrong_weekday_once(self):
        url = self.start("scripted")
        question = "Đặt khám nhi sáng thứ hai"
        doctors = {"tool": "find_doctor_slots", "arguments": {}, "ok": True,
                   "data": {"doctors": [{"doctorRef": "doctor_1"}]}}
        refused = {"tool": "prepare_booking_draft", "arguments": {}, "ok": False, "data": {"hint": "sai thứ"}}
        self.assertEqual(self.step(url, question=question)["tool"], "find_doctor_slots")
        self.assertEqual(self.step(url, question=question, results=[doctors])["date"], "2027-01-05")
        self.assertEqual(self.step(url, question=question, results=[doctors, refused])["date"], "2027-01-04")

    def test_the_scripted_change_keeps_the_rest_of_the_booking(self):
        pending = {"doctorRef": "doctor_1", "visitType": "OFFLINE_CLINIC", "date": "2027-01-04", "shift": "MORNING"}
        step = self.step(self.start("scripted"), question="Cho bé khám buổi chiều thay vì sáng nhé", pendingBooking=pending)
        self.assertEqual((step["tool"], step["date"], step["shift"]),
                         ("prepare_booking_draft", "2027-01-04", "AFTERNOON"))


if __name__ == "__main__":
    unittest.main()
