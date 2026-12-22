from typing import Literal, Optional, Union

from pydantic import BaseModel, ConfigDict, Field, model_validator

Intent = Literal["medication_guidance", "symptom_triage", "general_health", "unsupported"]
RiskLevel = Literal["low", "medium", "high", "emergency"]
Action = Literal["book_doctor", "go_emergency", "track_symptom", "ask_family"]
Category = Literal["BASIC_HEALTH", "MEDICATION_SCHEDULE", "VACCINATION_SCHEDULE", "GROWTH_RECORD"]
ContextUsed = Literal["NONE", "KNOWLEDGE", "PROFILE_FACTS"]

MAX_MESSAGE_LENGTH = 4000
MAX_FACTS = 100
MAX_SNIPPETS = 10
MAX_HISTORY = 12
MAX_HISTORY_CONTENT = 1000


class _Strict(BaseModel):
    model_config = ConfigDict(extra="forbid")


class KnowledgeSnippet(_Strict):
    ref: str = Field(min_length=1, max_length=160, pattern=r"^kb:[A-Za-z0-9:._-]+$")
    title: str = Field(min_length=1, max_length=200)
    text: str = Field(min_length=1, max_length=2000)


class HistoryTurn(_Strict):
    """An earlier turn of the same chat session, chosen and trimmed by the backend."""

    role: Literal["user", "assistant"]
    content: str = Field(min_length=1, max_length=MAX_HISTORY_CONTENT)


class ProfileFact(_Strict):
    ref: str = Field(min_length=1, max_length=160, pattern=r"^profile:[a-z0-9:-]+$")
    category: Category
    label: str = Field(min_length=1, max_length=120)
    value: str = Field(min_length=1, max_length=500)
    # Jackson may write an Instant as an ISO string or as epoch seconds.
    updatedAt: Optional[Union[str, float]] = None


class ProfileContext(_Strict):
    profileRef: Literal["subject"]
    asOf: Optional[Union[str, float]] = None
    facts: list[ProfileFact] = Field(default_factory=list, max_length=MAX_FACTS)


class ChatV2Request(_Strict):
    """What the backend sends. Context is already filtered and authorised there."""

    schemaVersion: Literal["chat.v2"]
    mode: Literal["GENERAL", "PROFILE"]
    message: str = Field(min_length=1, max_length=MAX_MESSAGE_LENGTH)
    locale: Literal["vi-VN"] = "vi-VN"
    knowledgeSnippets: list[KnowledgeSnippet] = Field(default_factory=list, max_length=MAX_SNIPPETS)
    profileContext: Optional[ProfileContext] = None
    history: list[HistoryTurn] = Field(default_factory=list, max_length=MAX_HISTORY)

    @model_validator(mode="after")
    def _context_matches_mode(self) -> "ChatV2Request":
        if self.mode == "GENERAL" and self.profileContext is not None:
            raise ValueError("GENERAL mode must not carry profile context.")
        if self.mode == "PROFILE" and self.profileContext is None:
            raise ValueError("PROFILE mode requires profile context.")
        return self


class ChatV2Safety(_Strict):
    needsDoctor: bool
    needsEmergency: bool
    disclaimer: str


class ChatV2Structured(_Strict):
    schemaVersion: Literal["chat.v2"] = "chat.v2"
    intent: Intent
    summary: str
    advice: list[str]
    riskLevel: RiskLevel
    followUpQuestions: list[str]
    recommendedActions: list[Action]
    safety: ChatV2Safety
    sourceRefs: list[str]
    contextUsed: ContextUsed


class ChatV2Reply(_Strict):
    reply: str
    structured: ChatV2Structured


class TTSRequest(BaseModel):
    text: str = Field(min_length=1, max_length=32_000)
    lang: str = "vi"


class TTSResponseData(BaseModel):
    audio_base64: str


class TTSResponse(BaseModel):
    data: TTSResponseData
