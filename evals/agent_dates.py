"""Relative dates for the agent eval: a case says "next:MON", never a fixed day."""

import re
from datetime import date, timedelta

WEEKDAYS = ("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
SPOKEN = ("thu hai", "thu ba", "thu tu", "thu nam", "thu sau", "thu bay", "chu nhat")
DAY = "(" + "|".join(WEEKDAYS) + ")"
SPEC = re.compile(rf"today(?:([+-]\d+))?|(next|nextweek):{DAY}|after:{DAY}:{DAY}")
OTHER_DATE = r"[\s,(]*(?:ngay )?\d{1,2}(?:/| thang )\d"
IN_TEXT = re.compile(r"\{date:([^}]+)\}")


def is_spec(value) -> bool:
    return isinstance(value, str) and SPEC.fullmatch(value) is not None


def resolve(spec: str, today: date) -> date:
    """today, today+N, today-N, next:MON (the first one after today), nextweek:MON (next calendar
    week) or after:MON:WED (the first Wednesday after next:MON)."""
    match = SPEC.fullmatch(spec)
    if not match:
        raise ValueError(f"not a relative date: {spec}")
    offset, which, weekday, anchor, later = match.groups()
    if anchor:
        return resolve(f"next:{later}", resolve(f"next:{anchor}", today))
    if which is None:
        return today + timedelta(days=int(offset or 0))
    index = WEEKDAYS.index(weekday)
    if which == "next":
        return today + timedelta(days=(index - today.weekday() - 1) % 7 + 1)
    return today + timedelta(days=7 - today.weekday() + index)


def render(text: str, today: date) -> str:
    """Puts the real date, as a Vietnamese user types it, in place of {date:...}."""
    return IN_TEXT.sub(lambda match: resolve(match.group(1), today).strftime("%d/%m/%Y"), text)


def spoken_in(folded: str, day: date, today: date) -> bool:
    """Whether text without accents names this day: 05/01/2027, 5/1, "ngay 5 thang 1", its weekday, "ngay mai".

    A weekday or "ngay mai" written with another date next to it names that other date.
    """
    numeric = rf"(?<![\d/])0?{day.day}/0?{day.month}(?:/{day.year})?(?![\d/])"
    words = [SPOKEN[day.weekday()]] + {0: ["hom nay"], 1: ["ngay mai"], -1: ["hom qua"]}.get((day - today).days, [])
    return bool(re.search(numeric, folded) or re.search(rf"\b{day.day} thang {day.month}\b", folded)
                or any(re.search(rf"\b{word}\b(?!{OTHER_DATE})", folded) for word in words))
