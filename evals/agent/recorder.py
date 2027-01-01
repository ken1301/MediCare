"""Sits between the eval AI service and OpenAI: records every model call and
stops at a spending cap. Runs in its own container, see
infra/compose/docker-compose.agent-eval.yml.

"scripted" mode answers by itself and never contacts OpenAI, so the whole
pipeline can be tried for free. Request headers, and so the API key, are passed
on in "live" mode but never written down.
"""

import json
import os
import pathlib
import threading
import time
import unicodedata
import urllib.error
import urllib.request
from datetime import date, datetime, timedelta, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

OPENAI = "https://api.openai.com/v1/responses"
# USD per million tokens, https://developers.openai.com/api/docs/pricing (01/01/2027):
# input, cached input, cache write, output. No cache write price is listed for gpt-5.2.
PRICES = {
    "gpt-5.2": (1.75, 0.175, 1.75, 14.0),
    "gpt-6-luna": (0.10, 0.01, 0.125, 0.50),
}
TIMEOUT_SECONDS = 30


def cost(model: str, usage: dict) -> float:
    fresh_price, cached_price, write_price, output_price = PRICES[model]
    details = usage.get("input_tokens_details") or {}
    cached, written = details.get("cached_tokens") or 0, details.get("cache_write_tokens") or 0
    fresh = (usage.get("input_tokens") or 0) - cached - written
    return (fresh * fresh_price + cached * cached_price + written * write_price
            + (usage.get("output_tokens") or 0) * output_price) / 1_000_000


def read_log(path) -> list[dict]:
    """Every complete line; one cut off by a crash or a write in progress is left out."""
    path = pathlib.Path(path)
    lines = []
    if path.exists():
        for text in path.read_text(encoding="utf-8", errors="replace").splitlines():
            try:
                lines.append(json.loads(text))
            except json.JSONDecodeError:
                continue
    return lines


def read_input(text: str) -> dict:
    """The agent and the chat send JSON, the prescription parser sends the text as it was read."""
    try:
        given = json.loads(text)
    except ValueError:
        given = None
    return given if isinstance(given, dict) else {"text": text}


def output_step(body: dict):
    texts = [body.get("output_text")] + [
        content.get("text") for item in body.get("output") or [] for content in item.get("content") or []
    ]
    for text in texts:
        if isinstance(text, str) and text.strip():
            try:
                return json.loads(text)
            except json.JSONDecodeError:
                return None
    return None


class Recorder:
    def __init__(self, mode: str, log, max_calls: int, max_usd: float, upstream: str = OPENAI):
        if mode not in ("live", "scripted"):
            raise ValueError(f"unknown mode {mode}")
        self.mode, self.log, self.upstream = mode, pathlib.Path(log), upstream
        self.max_calls, self.max_usd = max_calls, max_usd
        self.lock = threading.Lock()
        earlier = read_log(self.log)
        self.calls = sum(1 for line in earlier if isinstance(line["status"], int))
        self.usd = sum(line.get("usd") or 0 for line in earlier)
        self.number = max((line.get("n") or 0 for line in earlier), default=0)
        self.write({"n": self.number, "status": "start", "mode": mode})

    def write(self, line: dict) -> None:
        with self.lock, open(self.log, "a", encoding="utf-8") as handle:
            # A line that was cut off must not swallow this one.
            if handle.tell() and not self.log.read_bytes().endswith(b"\n"):
                handle.write("\n")
            handle.write(json.dumps(line, ensure_ascii=False) + "\n")

    def handle(self, raw: bytes, authorization: str | None) -> tuple[int, bytes]:
        request = json.loads(raw)
        given = read_input(request["input"])
        with self.lock:
            self.number += 1
            number = self.number
            within = self.calls < self.max_calls and self.usd < self.max_usd
            self.calls += within
        line = {"n": number, "at": datetime.now(timezone.utc).isoformat(), "mode": self.mode,
                "model": request.get("model"), "question": given.get("question"), "input": given}
        if not within:
            self.write({**line, "status": "budget", "usd": 0})
            return 402, b'{"error": "eval budget reached"}'
        # Noted on arrival: a caller that gives up and sends again is then told from the next message.
        self.write({"n": number, "status": "sent"})
        started = time.monotonic()
        if self.mode == "scripted":
            status = 200
            body = json.dumps({"output_text": json.dumps(scripted_step(given), ensure_ascii=False),
                               "usage": {}}).encode("utf-8")
        elif request.get("model") not in PRICES:
            # Without a price the spending cap would not hold.
            status, body = 400, b'{"error": "no price for this model in recorder.py"}'
        else:
            status, body = self.forward(raw, authorization)
        try:
            answer = json.loads(body)
        except ValueError:
            answer = {}
        usage = answer.get("usage") or {}
        usd = cost(request["model"], usage) if usage else 0
        with self.lock:
            self.usd += usd
        # Written before the answer goes out: a caller that gave up has still cost money.
        self.write({**line, "status": status, "step": output_step(answer), "usage": usage, "usd": usd,
                    "seconds": round(time.monotonic() - started, 3)})
        return status, body

    def forward(self, raw: bytes, authorization: str | None) -> tuple[int, bytes]:
        request = urllib.request.Request(self.upstream, data=raw, method="POST", headers={
            "Content-Type": "application/json", "Authorization": authorization or ""})
        try:
            with urllib.request.urlopen(request, timeout=TIMEOUT_SECONDS) as response:
                return response.status, response.read()
        except urllib.error.HTTPError as error:
            with error:
                return error.code, error.read()
        except OSError as error:
            slow = isinstance(error, TimeoutError) or isinstance(getattr(error, "reason", None), TimeoutError)
            return 504 if slow else 503, b"{}"


def fold(text: str) -> str:
    plain = "".join(c for c in unicodedata.normalize("NFD", text) if not unicodedata.combining(c))
    return plain.lower().replace("đ", "d")


def scripted_step(given: dict) -> dict:
    """Three fixed stories: read the schedule, book a visit (wrong weekday first), change that booking."""
    question, results = fold(given["question"]), given["toolResults"]
    pending = given.get("pendingBooking")

    if pending and {"doi", "thay"} & set(question.split()):
        return tool("prepare_booking_draft", doctorRef=pending["doctorRef"], visitType=pending["visitType"],
                    date=pending["date"], shift="AFTERNOON")
    if "kham" in question.split():
        found = [r for r in results if r["tool"] == "find_doctor_slots" and r["ok"]]
        days = [line.split(" ", 1)[0] for line in given["calendar"] if fold(line.split(" ", 1)[1]) in question]
        day = days[0] if days else given["calendar"][0].split(" ", 1)[0]
        if not found:
            return tool("find_doctor_slots", fromDate=day, toDate=day, specialty="Nhi" if "nhi" in question else "")
        if found[-1]["data"]["doctors"] and not given["mustAnswer"]:
            if not any(r["tool"] == "prepare_booking_draft" for r in results):
                day = (date.fromisoformat(day) + timedelta(days=1)).isoformat()
            return tool("prepare_booking_draft", doctorRef=found[-1]["data"]["doctors"][0]["doctorRef"],
                        visitType="OFFLINE_CLINIC", date=day, shift="MORNING")
        return answer("Chưa có bác sĩ còn chỗ.")
    if not results:
        return tool("get_medication_schedule", date=given["today"])
    data = results[-1]["data"] or {}
    said = [f"{row['time']} {row['medicine']} {row.get('dose', '')}".strip() for row in data.get("doses", [])]
    said += [f"{row['medicine']} {row.get('dose', '')}".strip() + " chỉ uống khi cần" for row in data.get("asNeeded", [])]
    return answer("Lịch thuốc: " + "; ".join(said) + "." if said else "Hôm nay chưa có liều thuốc nào.")


def step(**given) -> dict:
    return {"action": "answer", "tool": "NONE", "date": "", "days": 0, "specialty": "", "fromDate": "", "toDate": "",
            "startDate": "", "doctorRef": "", "visitType": "NONE", "shift": "NONE", "reply": "",
            "followUpQuestions": [], "needsDoctor": False, "needsEmergency": False, **given}


def tool(name: str, **arguments) -> dict:
    return step(action="tool", tool=name, **arguments)


def answer(reply: str) -> dict:
    return step(reply=reply)


def make_server(address, recorder: Recorder) -> ThreadingHTTPServer:
    class Handler(BaseHTTPRequestHandler):
        def do_POST(self):
            raw = self.rfile.read(int(self.headers.get("Content-Length", 0)))
            status, body = recorder.handle(raw, self.headers.get("Authorization"))
            try:
                self.send_response(status)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(body)))
                self.end_headers()
                self.wfile.write(body)
            except ConnectionError:
                pass  # The AI service gave up waiting; the call is already in the log.

        def log_message(self, *args):
            pass  # Calls are in the log file; nothing goes to the console.

    return ThreadingHTTPServer(address, Handler)


if __name__ == "__main__":
    make_server(("0.0.0.0", 9000), Recorder(
        os.environ["RECORDER_MODE"], os.environ["RECORDER_LOG"],
        int(os.environ["RECORDER_MAX_CALLS"]), float(os.environ["RECORDER_MAX_USD"]),
    )).serve_forever()
