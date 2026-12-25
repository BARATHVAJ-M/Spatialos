from __future__ import annotations

from pydantic import BaseModel, Field


class ExplicitMemoryItem(BaseModel):
    id: int | None = None
    content: str
    tags: list[str] = Field(default_factory=list)
    source_utterance: str
    created_at: str


class MemorySaveResult(BaseModel):
    saved: bool
    reason: str
    item: ExplicitMemoryItem | None = None


class MemorySearchResult(BaseModel):
    query: str
    items: list[ExplicitMemoryItem] = Field(default_factory=list)
    scores: list[float] = Field(default_factory=list)
