from typing import Any, Literal, Optional

from pydantic import BaseModel, ConfigDict, Field


class ChatHistoryTurn(BaseModel):
    model_config = ConfigDict(extra="forbid", populate_by_name=True)
    role: Literal["user", "assistant"]
    content: str = Field(min_length=1, max_length=4000)


class ChatRequest(BaseModel):
    model_config = ConfigDict(extra="forbid", populate_by_name=True)
    schemaVersion: Literal["chat.v2"] = "chat.v2"
    mode: Literal["GENERAL"] = "GENERAL"
    message: str = Field(min_length=1, max_length=32_000)
    conversationId: Optional[int] = None
    history: list[ChatHistoryTurn] = Field(default_factory=list, max_length=8)


class AiAction(BaseModel):
    model_config = ConfigDict(extra="forbid", populate_by_name=True)
    type: Literal["book_doctor", "go_emergency", "track_symptom", "ask_family"]
    label: str


class ChatSource(BaseModel):
    model_config = ConfigDict(extra="forbid", populate_by_name=True)
    ref: str
    title: str
    url: str
    reviewed_at: str = Field(alias="reviewedAt")


class StructuredChatSafety(BaseModel):
    model_config = ConfigDict(extra="forbid", populate_by_name=True)
    needs_doctor: bool = Field(alias="needsDoctor")
    needs_emergency: bool = Field(alias="needsEmergency")
    disclaimer: str


class StructuredChatPayload(BaseModel):
    model_config = ConfigDict(extra="forbid", populate_by_name=True)
    schema_version: Literal["chat.v2"] = Field(default="chat.v2", alias="schemaVersion")
    intent: Literal["medication_guidance", "symptom_triage", "general_health", "unsupported"]
    summary: str
    advice: list[str] = Field(default_factory=list)
    risk_level: Literal["low", "medium", "high", "emergency"] = Field(alias="riskLevel")
    follow_up_questions: list[str] = Field(default_factory=list, alias="followUpQuestions")
    recommended_actions: list[AiAction] = Field(default_factory=list, alias="recommendedActions")
    safety: StructuredChatSafety
    source_refs: list[str] = Field(default_factory=list, alias="sourceRefs", max_length=2)
    context_used: Literal["NONE", "KNOWLEDGE"] = Field(default="NONE", alias="contextUsed")
    sources: list[ChatSource] = Field(default_factory=list)


class ChatReply(BaseModel):
    reply: str
    id: int
    message_id: Optional[int] = None
    conversation_id: Optional[int] = None
    sqlGenerated: Optional[str] = None
    data: Optional[Any] = None
    structured: Optional[StructuredChatPayload] = None


class TTSRequest(BaseModel):
    text: str = Field(min_length=1, max_length=32_000)
    lang: str = "vi"


class TTSResponseData(BaseModel):
    audio_base64: str


class TTSResponse(BaseModel):
    data: TTSResponseData
