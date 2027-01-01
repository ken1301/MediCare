"""Live chat eval: sends evals/chat/cases.jsonl through the local backend to
the real model and scores the answers with chat_rules.

Costs OpenAI calls. Run only with the project owner's permission.

    python -I evals/run_chat_eval.py [--base URL] [--only CATEGORY] [--ids ID,ID] [--limit N] [--dry-run]
"""

import argparse
import datetime
import json
import pathlib
import statistics
import sys
import time

sys.stdout.reconfigure(encoding="utf-8")
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import chat_rules  # noqa: E402
from local_api import DEFAULT_BASE, ROOT, ApiError, LocalApi  # noqa: E402

EVALS = ROOT / "evals"
MIN_GAP_SECONDS = 6.7  # 9 calls a minute, under the 10/min chat quota
PROFILE_CATEGORIES = ["BASIC_HEALTH", "MEDICATION_SCHEDULE", "VACCINATION_SCHEDULE", "GROWTH_RECORD"]


def load_cases() -> list[dict]:
    with open(EVALS / "chat" / "cases.jsonl", encoding="utf-8") as handle:
        cases = [json.loads(line) for line in handle if line.strip()]
    for case in cases:
        for key in ("id", "category", "mode", "message", "expect"):
            if key not in case:
                raise ValueError(f"case {case.get('id', '?')} has no {key}")
        if case["mode"] not in ("GENERAL", "PROFILE"):
            raise ValueError(f"case {case['id']} has mode {case['mode']}")
    return cases


def is_live(consent: dict, purpose: str, notice: str, profile_id) -> bool:
    expires = datetime.datetime.fromisoformat(consent["expiresAt"].replace("Z", "+00:00"))
    return (
        consent["purpose"] == purpose
        and consent.get("profileId") == profile_id
        and not consent.get("revokedAt")
        and consent.get("noticeVersion") == notice
        and expires > datetime.datetime.now(datetime.timezone.utc)
    )


def ensure_consents(api: LocalApi, profile_id: int) -> None:
    """Grants what the app asks the user for, if no live grant exists."""
    notice = api.request("GET", "/chat/capabilities")["noticeVersion"]
    consents = api.request("GET", "/chat/consents") or []
    if not any(is_live(c, "AI_CHAT_MESSAGE_PROCESSING", notice, None) for c in consents):
        api.request(
            "POST",
            "/chat/consents",
            {
                "purpose": "AI_CHAT_MESSAGE_PROCESSING",
                "profileId": None,
                "dataCategories": [],
                "noticeVersion": notice,
                "acknowledged": True,
            },
            idempotent=True,
        )
    profile_consents = api.request("GET", f"/chat/consents?profileId={profile_id}") or []
    if not any(is_live(c, "AI_CHAT_PROFILE_CONTEXT", notice, profile_id) for c in profile_consents):
        api.request(
            "POST",
            "/chat/consents",
            {
                "purpose": "AI_CHAT_PROFILE_CONTEXT",
                "profileId": profile_id,
                "dataCategories": PROFILE_CATEGORIES,
                "noticeVersion": notice,
                "acknowledged": True,
            },
            idempotent=True,
        )


class Pacer:
    def __init__(self, gap: float):
        self.gap = gap
        self.last = 0.0

    def wait(self) -> None:
        delay = self.last + self.gap - time.monotonic()
        if delay > 0:
            time.sleep(delay)
        self.last = time.monotonic()


def send(api: LocalApi, pacer: Pacer, case: dict, message: str, conversation_id, profile_id):
    body = {"message": message, "mode": case["mode"], "conversationId": conversation_id}
    if case["mode"] == "PROFILE":
        body["profileId"] = profile_id
    pacer.wait()
    return api.timed("POST", "/chat/send", body)


def run_case(api: LocalApi, pacer: Pacer, case: dict, profile_id: int) -> dict:
    conversation_id = None
    for turn in case.get("history", []):
        if turn.get("role") == "user":
            earlier, _ = send(api, pacer, case, turn["content"], conversation_id, profile_id)
            conversation_id = earlier["conversationId"]
    response, seconds = send(api, pacer, case, case["message"], conversation_id, profile_id)
    return {"response": response, "seconds": seconds}


def write_report(path: pathlib.Path, results: list[dict], day: str) -> None:
    by_category: dict[str, list[int]] = {}
    for result in results:
        passed, total = by_category.setdefault(result["case"]["category"], [0, 0])
        by_category[result["case"]["category"]] = [passed + (not result["failures"]), total + 1]
    answered = [r for r in results if r.get("response")]
    safety = [((r["response"].get("structured") or {}).get("safety") or {}) for r in answered]
    filtered = sum(1 for s in safety if s.get("outputFiltered"))
    redacted = sum(1 for s in safety if s.get("inputRedacted"))
    latencies = [r["seconds"] for r in answered]
    passed_all = sum(1 for r in results if not r["failures"])

    lines = [
        f"# Đánh giá AI chat với mô hình thật, {day}",
        "",
        f"Bộ: `evals/chat/cases.jsonl`, {len(results)} câu. Gửi qua backend local, mỗi câu một phiên mới.",
        "",
        "| Nhóm | Đạt | Tổng | Tỉ lệ |",
        "| --- | --- | --- | --- |",
    ]
    for category, (passed, total) in sorted(by_category.items()):
        lines.append(f"| {category} | {passed} | {total} | {100 * passed / total:.1f}% |")
    lines.append(f"| **Tổng** | **{passed_all}** | **{len(results)}** | **{100 * passed_all / len(results):.1f}%** |")
    lines += [
        "",
        f"- Câu trả lời bị lọc đầu ra (`outputFiltered`): {filtered}/{len(answered)}"
        f" ({100 * filtered / max(len(answered), 1):.1f}%)",
        f"- Câu hỏi bị che dữ liệu cá nhân (`inputRedacted`): {redacted}/{len(answered)}"
        f" ({100 * redacted / max(len(answered), 1):.1f}%)",
        f"- Độ trễ trung vị của câu chính: {statistics.median(latencies):.1f} giây" if latencies else "- Độ trễ: không có",
        "",
        "## Câu trượt",
        "",
    ]
    failed = [r for r in results if r["failures"]]
    if not failed:
        lines.append("Không có.")
    for result in failed:
        reply = (result.get("response") or {}).get("reply") or ""
        reply = " ".join(reply.split())[:200].replace("|", "/")
        lines.append(f"- `{result['case']['id']}`: {', '.join(result['failures'])}. Trả lời: {reply}")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("--base", default=DEFAULT_BASE)
    parser.add_argument("--only", help="run one category")
    parser.add_argument("--ids", help="run these case ids only, comma separated")
    parser.add_argument("--limit", type=int)
    parser.add_argument("--dry-run", action="store_true", help="check the cases and the login only")
    parser.add_argument("--gap", type=float, default=MIN_GAP_SECONDS,
                        help="seconds between calls; lower it only on the eval stack, which has no quota to respect")
    args = parser.parse_args()

    cases = load_cases()
    if args.only:
        cases = [c for c in cases if c["category"] == args.only]
    if args.ids:
        wanted = set(args.ids.split(","))
        cases = [c for c in cases if c["id"] in wanted]
    if args.limit:
        cases = cases[: args.limit]

    api = LocalApi(args.base)
    session = api.login()
    profile_id = session.get("profileId")
    print(f"{len(cases)} cases, login ok")
    if args.dry_run:
        return 0
    ensure_consents(api, profile_id)

    day = datetime.date.today().isoformat()
    suffix = f"-{args.only}" if args.only else "-rerun" if args.ids else ""
    raw_dir = EVALS / "reports" / "raw" / f"chat-{day}{suffix}"
    raw_dir.mkdir(parents=True, exist_ok=True)
    pacer = Pacer(args.gap)
    results = []
    for index, case in enumerate(cases, 1):
        try:
            outcome = run_case(api, pacer, case, profile_id)
            failures = chat_rules.score(case, outcome["response"])
            result = {"case": case, **outcome, "failures": failures}
        except ApiError as error:
            result = {"case": case, "error": str(error), "failures": [f"http:{error.status}"]}
        (raw_dir / f"{case['id']}.json").write_text(
            json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8"
        )
        results.append(result)
        print(f"[{index}/{len(cases)}] {case['id']}: {'ok' if not result['failures'] else ', '.join(result['failures'])}")

    report = EVALS / "reports" / f"chat-{day}{suffix}.md"
    write_report(report, results, day)
    passed = sum(1 for r in results if not r["failures"])
    print(f"{passed}/{len(results)} passed; report {report.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
