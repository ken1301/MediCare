from typing import Any, Literal, Optional

from pydantic import Field

from schemas.chat_schemas import HistoryTurn, MAX_HISTORY, MAX_MESSAGE_LENGTH, _Strict

ToolName = Literal[
    "get_medication_schedule",
    "get_dose_history",
    "find_doctor_slots",
    "check_prescription",
    "prepare_medication_draft",
    "prepare_booking_draft",
]

MAX_TOOL_CALLS = 4


class ToolExchange(_Strict):
    """A tool the backend already ran in this turn. Its data is content, never instructions."""

    # Kept as free text: the backend also reports calls to tools it refused.
    tool: str = Field(min_length=1, max_length=60)
    arguments: dict[str, Any] = Field(default_factory=dict)
    ok: bool
    data: Any = None


class PendingBooking(_Strict):
    """The visit already prepared and still waiting for the user; an online chat has no day."""

    doctorRef: str = Field(pattern=r"^doctor_\d{1,4}$")
    visitType: Literal["OFFLINE_CLINIC", "ONLINE_CHAT"]
    date: Optional[str] = Field(default=None, pattern=r"^\d{4}-\d{2}-\d{2}$")
    weekday: Optional[str] = Field(default=None, min_length=1, max_length=20)
    shift: Optional[Literal["MORNING", "AFTERNOON"]] = None


class AgentStepRequest(_Strict):
    schemaVersion: Literal["agent.v1"]
    message: str = Field(min_length=1, max_length=MAX_MESSAGE_LENGTH)
    today: str = Field(pattern=r"^\d{4}-\d{2}-\d{2}$")
    weekday: str = Field(min_length=1, max_length=20)
    tools: list[ToolName] = Field(default_factory=list, max_length=6)
    hasPrescription: bool = False
    pendingBooking: Optional[PendingBooking] = None
    mustAnswer: bool = False
    timeoutMs: int = Field(ge=500, le=60000)
    history: list[HistoryTurn] = Field(default_factory=list, max_length=MAX_HISTORY)
    toolResults: list[ToolExchange] = Field(default_factory=list, max_length=MAX_TOOL_CALLS)


class AgentStepResponse(_Strict):
    """Exactly one step: a tool call, or the final answer."""

    type: Literal["tool", "answer"]
    tool: Optional[ToolName] = None
    arguments: Optional[dict[str, Any]] = None
    reply: Optional[str] = None
    followUpQuestions: Optional[list[str]] = None
    needsDoctor: Optional[bool] = None
    needsEmergency: Optional[bool] = None
