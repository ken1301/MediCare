"""Live eval of the AI prescription parser (POST /ocr/parse) on
evals/ocr/prescriptions.json, scored on the same fields as the on-device
parser eval (apps/mobile-rn/__tests__/ocrEval.test.ts).

Costs OpenAI calls. Run only with the project owner's permission.

    python -I evals/run_ocr_ai_eval.py [--base URL] [--limit N] [--dry-run] [--rescore]
"""

import argparse
import datetime
import json
import pathlib
import re
import sys

sys.stdout.reconfigure(encoding="utf-8")
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from chat_rules import fold  # noqa: E402
from local_api import DEFAULT_BASE, ROOT, ApiError, LocalApi  # noqa: E402
from run_chat_eval import Pacer  # noqa: E402

EVALS = ROOT / "evals"
MIN_GAP_SECONDS = 12.0  # 5 calls a minute, the OCR quota
FIELDS = ["name", "dose", "unit", "timesPerDay", "asNeeded", "durationDays"]

# Same as PERSONAL_LINE in apps/mobile-rn/src/screens/ocrParse.ts: the app
# drops these lines before the text goes to the AI service.
PERSONAL_LINE = re.compile(
    r"^(ho (va )?ten|ten benh nhan|tuoi|nam sinh|ngay sinh|gioi tinh|dia chi|dien thoai|sdt"
    r"|so dien thoai|ma (so|bn|the|benh)|bhyt|so the|can nang|chan doan|bac si|bs\.?|y si"
    r"|nguoi ke don|ky ten|phong kham|benh vien|trung tam y te|tram y te|so y te|khoa)\b"
)
# Same as UNIT_WORDS in ocrParse.ts.
UNIT_WORDS = [
    (re.compile(r"^vien nang$"), "CAPSULE"),
    (re.compile(r"^(vien|v)$"), "TABLET"),
    (re.compile(r"^goi$"), "SACHET"),
    (re.compile(r"^ml$"), "ML"),
    (re.compile(r"^mg$"), "MG"),
    (re.compile(r"^giot$"), "DROP"),
    (re.compile(r"^ong$"), "AMPOULE"),
    (re.compile(r"^(nhat|xit)$"), "SPRAY"),
    (re.compile(r"^mieng$"), "PATCH"),
    (re.compile(r"^(thia|muong)$"), "DOSE"),
]
KNOWN_UNITS = {unit for _, unit in UNIT_WORDS}
DOSE = re.compile(r"(1/2|½|\d+(?:[.,]\d+)?)\s*([a-z]+(?: nang)?)?")
TIMES = {"ONCE_DAILY": 1, "TWICE_DAILY": 2, "THREE_TIMES_DAILY": 3}


def strip_personal_lines(text: str) -> str:
    lines = [line.strip() for line in text.splitlines()]
    return "\n".join(line for line in lines if line and not PERSONAL_LINE.search(fold(line)))


def normal_name(name: str) -> str:
    """Folded, single spaces, and "125 mg" written as "125mg"."""
    return re.sub(r"(\d)\s+(?=[a-z%])", r"\1", fold(name or "").strip())


def unit_of(word: str | None):
    word = fold(word or "").strip()
    for pattern, unit in UNIT_WORDS:
        if pattern.search(word):
            return unit
    return word.upper() or None


def _number(raw: str) -> float:
    return 0.5 if raw in ("1/2", "½") else float(raw.replace(",", "."))


def read_dose(dosage: str | None, unit_field: str | None):
    """The first number followed by a dose unit; "2 lần" is how often, not how much.
    A bare number takes the unit from the unit field."""
    bare = None
    for match in DOSE.finditer(fold(dosage or "")):
        word = match.group(2)
        if word and unit_of(word) in KNOWN_UNITS:
            return _number(match.group(1)), unit_of(word)
        if not word and bare is None:
            bare = match.group(1)
    if bare is not None:
        return _number(bare), unit_of(unit_field)
    return None, None


def actual_values(item: dict) -> dict:
    """The fields the app would show for one AI result (see draftFromAi)."""
    frequency = item.get("frequency") or ""
    as_needed = frequency == "AS_NEEDED" or "khi can" in fold(frequency)
    weekly = frequency == "WEEKLY"
    times = item.get("timesPerDay")
    if not (isinstance(times, int) and 1 <= times <= 24):
        times = TIMES.get(frequency)
    dose, unit = read_dose(item.get("dosage"), item.get("unit"))
    return {
        "name": normal_name(item.get("medicineName", "")),
        "dose": dose,
        "unit": unit,
        "timesPerDay": None if as_needed else (1 if weekly else times),
        "asNeeded": as_needed,
        "durationDays": item.get("durationDays") or None,
    }


def expected_values(medicine: dict) -> dict:
    return {
        "name": normal_name(medicine["medicineName"]),
        "dose": medicine["doseQuantity"],
        "unit": medicine["doseUnit"],
        "timesPerDay": medicine["timesPerDay"],
        "asNeeded": medicine["asNeeded"],
        "durationDays": medicine["durationDays"],
    }


def _words(name: str) -> set[str]:
    """Name words of four letters or more, so a reordered name still pairs up."""
    return {word for word in re.findall(r"[a-z]+", normal_name(name)) if len(word) >= 4}


def score_items(expected: list[dict], parsed: list[dict]) -> dict[str, tuple[int, int]]:
    """(correct, total) per field. Each expected medicine is matched to the first
    unused AI result that shares a name word; one with no match is wrong on every field."""
    correct = dict.fromkeys(FIELDS, 0)
    unused = list(parsed)
    for medicine in expected:
        match = next(
            (item for item in unused if _words(item.get("medicineName", "")) & _words(medicine["medicineName"])),
            None,
        )
        if match is None:
            continue
        unused.remove(match)
        want, got = expected_values(medicine), actual_values(match)
        for field in FIELDS:
            if want[field] == got[field]:
                correct[field] += 1
    return {field: (correct[field], len(expected)) for field in FIELDS}


def on_device_rates() -> dict[str, str]:
    """Per-field rates from the newest on-device report, if there is one."""
    reports = sorted((EVALS / "reports").glob("ocr-2*.md"))
    rates = {}
    if reports:
        for line in reports[-1].read_text(encoding="utf-8").splitlines():
            cells = [cell.strip() for cell in line.strip("|").split("|")]
            if len(cells) == 4 and cells[0] in FIELDS:
                rates[cells[0]] = cells[3]
    return rates


def write_report(path: pathlib.Path, totals: dict, failures: list[str], count: int, medicines: int, day: str):
    device = on_device_rates()
    lines = [
        f"# Đánh giá nhánh AI của OCR với mô hình thật, {day}",
        "",
        f"Bộ: `evals/ocr/prescriptions.json`, {count} đơn, {medicines} thuốc. Gửi `POST /ocr/parse` qua backend local,"
        " sau khi bỏ các dòng cá nhân như app.",
        "Mỗi thuốc kỳ vọng được ghép với kết quả AI có chung một chữ trong tên; thuốc không ghép được tính sai mọi trường.",
        "",
        "| Trường | Đúng | Tổng | AI | Trên máy |",
        "| --- | --- | --- | --- | --- |",
    ]
    for field in FIELDS:
        right, total = totals[field]
        rate = f"{100 * right / total:.1f}%" if total else "-"
        lines.append(f"| {field} | {right} | {total} | {rate} | {device.get(field, '-')} |")
    lines += ["", "## Ca sai", ""]
    lines += [f"- {failure}" for failure in failures] or ["Không có."]
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("--base", default=DEFAULT_BASE)
    parser.add_argument("--limit", type=int)
    parser.add_argument("--dry-run", action="store_true", help="check the set and the login only")
    parser.add_argument("--rescore", action="store_true", help="score today's saved answers again, no calls")
    parser.add_argument("--gap", type=float, default=MIN_GAP_SECONDS,
                        help="seconds between calls; lower it only on the eval stack, which has no quota to respect")
    args = parser.parse_args()

    cases = json.loads((EVALS / "ocr" / "prescriptions.json").read_text(encoding="utf-8"))
    if args.limit:
        cases = cases[: args.limit]
    day = datetime.date.today().isoformat()
    raw_dir = EVALS / "reports" / "raw" / f"ocr-ai-{day}"
    if not args.rescore:
        api = LocalApi(args.base)
        api.login()
        print(f"{len(cases)} prescriptions, login ok")
        if args.dry_run:
            return 0
        raw_dir.mkdir(parents=True, exist_ok=True)
    pacer = Pacer(args.gap)
    totals = {field: [0, 0] for field in FIELDS}
    failures = []
    for index, case in enumerate(cases, 1):
        if args.rescore:
            saved = json.loads((raw_dir / f"{case['id']}.json").read_text(encoding="utf-8"))
            parsed, seconds = saved["parsed"], saved["seconds"]
            if parsed is None:
                failures.append(f"`{case['id']}`: {saved.get('error', 'no answer')}")
        else:
            pacer.wait()
            try:
                parsed, seconds = api.timed(
                    "POST", "/ocr/parse", {"rawText": strip_personal_lines(case["text"]), "consentGiven": True}
                )
            except ApiError as error:
                parsed, seconds = None, None
                failures.append(f"`{case['id']}`: {error}")
        score = score_items(case["expected"], parsed or [])
        for field, (right, total) in score.items():
            totals[field][0] += right
            totals[field][1] += total
        wrong = [field for field, (right, total) in score.items() if right < total]
        if parsed is not None and wrong:
            names = ", ".join(item.get("medicineName", "?") for item in parsed)
            failures.append(f"`{case['id']}` ({case['note']}): sai {', '.join(wrong)}; AI tách: {names}")
        (raw_dir / f"{case['id']}.json").write_text(
            json.dumps(
                {"case": case["id"], "parsed": parsed, "seconds": seconds, "score": score,
                 "error": next((f.split(": ", 1)[1] for f in failures if f.startswith(f"`{case['id']}`: ")), None)},
                ensure_ascii=False, indent=2,
            ),
            encoding="utf-8",
        )
        print(f"[{index}/{len(cases)}] {case['id']}: {'ok' if not wrong else ', '.join(wrong)}")

    report = EVALS / "reports" / f"ocr-ai-{day}.md"
    medicines = sum(len(case["expected"]) for case in cases)
    write_report(report, {f: tuple(v) for f, v in totals.items()}, failures, len(cases), medicines, day)
    print(f"report {report.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
