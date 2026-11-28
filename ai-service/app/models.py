from __future__ import annotations

from pydantic import BaseModel, Field, field_validator


class RecommendationCandidate(BaseModel):
    id: str = Field(min_length=1, max_length=100)
    target_type: str = Field(pattern="^(COURSE|LIBRARY_RESOURCE|COMMUNITY_CONTENT)$")
    title: str = Field(min_length=1, max_length=500)
    summary: str = Field(default="", max_length=10000)
    skills: list[str] = Field(default_factory=list, max_length=100)
    difficulty: str | None = Field(default=None, max_length=40)
    prerequisites: list[str] = Field(default_factory=list, max_length=100)
    popularity: float = Field(default=0, ge=0)
    collaborative_score: float = Field(default=0, ge=0)


class RecommendationRequest(BaseModel):
    learner_id: str = Field(min_length=1, max_length=100)
    query: str = Field(default="", max_length=1000)
    learning_goal: str = Field(default="", max_length=1000)
    interests: list[str] = Field(default_factory=list, max_length=100)
    skill_levels: dict[str, float] = Field(default_factory=dict, max_length=100)
    completed_ids: set[str] = Field(default_factory=set, max_length=10000)
    active_ids: set[str] = Field(default_factory=set, max_length=10000)
    candidates: list[RecommendationCandidate] = Field(min_length=1, max_length=2000)
    limit: int = Field(default=10, ge=1, le=50)

    @field_validator("interests")
    @classmethod
    def trim_interests(cls, values: list[str]) -> list[str]:
        return [value.strip()[:120] for value in values if value.strip()]


class ChatMessage(BaseModel):
    role: str = Field(pattern="^(user|assistant)$")
    content: str = Field(min_length=1, max_length=4000)


class ContextDocument(BaseModel):
    id: str = Field(min_length=1, max_length=200)
    title: str = Field(min_length=1, max_length=500)
    content: str = Field(min_length=1, max_length=12000)
    url: str | None = Field(default=None, max_length=1000)


class ChatRequest(BaseModel):
    conversation_id: str = Field(min_length=1, max_length=100)
    learner_id: str = Field(min_length=1, max_length=100)
    messages: list[ChatMessage] = Field(min_length=1, max_length=20)
    context_documents: list[ContextDocument] = Field(default_factory=list, max_length=100)

    @field_validator("messages")
    @classmethod
    def require_latest_user_message(cls, values: list[ChatMessage]) -> list[ChatMessage]:
        if values[-1].role != "user":
            raise ValueError("The last chat message must be from the learner")
        return values[-12:]


class RetrievedSource(BaseModel):
    id: str
    title: str
    url: str | None = None
    relevance: float


class ChatResponse(BaseModel):
    answer: str
    sources: list[RetrievedSource]
    model: str
