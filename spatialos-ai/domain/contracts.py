from __future__ import annotations

from typing import Any, Literal, Protocol, runtime_checkable

from pydantic import BaseModel, Field

from schemas.memory_schemas import ExplicitMemoryItem, MemorySearchResult
from schemas.runtime_state import LocalCommand


class ChatSessionRecord(BaseModel):
    id: str
    device_id: str = "default"
    title: str = "Active Session"
    anchor_image_path: str = ""
    status: Literal["active", "archived"] = "active"
    created_at: str
    updated_at: str


class ChatMessageRecord(BaseModel):
    id: int | None = None
    session_id: str
    role: Literal["user", "assistant", "system"]
    content: str
    media_json: list[dict[str, Any]] = Field(default_factory=list)
    created_at: str


class CapturedFrameRecord(BaseModel):
    id: int | None = None
    session_id: str | None = None
    device_id: str = "default"
    filename: str
    storage_path: str
    url: str
    width: int = 0
    height: int = 0
    created_at: str


class RagDocumentRecord(BaseModel):
    id: int | None = None
    filename: str
    source_path: str
    media_kind: Literal["document", "image", "gif", "video"]
    caption: str = ""
    tags: list[str] = Field(default_factory=list)
    chunk_count: int = 0
    indexed_at: str


class CommandDecision(BaseModel):
    handled: bool = False
    command: LocalCommand = LocalCommand.NONE
    ui_action: str | None = None
    payload: dict[str, Any] = Field(default_factory=dict)
    stripped_text: str = ""


@runtime_checkable
class MemoryRepositoryProtocol(Protocol):
    def insert_item(
        self,
        content: str,
        source_utterance: str,
        tags: list[str] | None = None,
        device_id: str = "default",
    ) -> ExplicitMemoryItem: ...

    def search_items(
        self,
        query: str,
        top_k: int = 5,
        device_id: str | None = None,
    ) -> MemorySearchResult: ...

    def list_recent(self, limit: int = 20, device_id: str | None = None) -> list[ExplicitMemoryItem]: ...

    def delete_item(self, item_id: int) -> bool: ...


@runtime_checkable
class ChatRepositoryProtocol(Protocol):
    def get_or_create_active_session(self, device_id: str = "default") -> ChatSessionRecord: ...

    def append_message(
        self,
        session_id: str,
        role: Literal["user", "assistant", "system"],
        content: str,
        media: list[dict[str, Any]] | None = None,
    ) -> ChatMessageRecord: ...

    def list_messages(self, session_id: str, limit: int = 50) -> list[ChatMessageRecord]: ...

    def set_anchor_image(self, session_id: str, anchor_image_path: str) -> None: ...

    def archive_and_start_new(self, device_id: str = "default") -> ChatSessionRecord: ...

    def restore_previous_archived(
        self, device_id: str = "default"
    ) -> tuple[ChatSessionRecord, list[ChatMessageRecord]] | None: ...

    def list_sessions(self, device_id: str = "default", limit: int = 20) -> list[ChatSessionRecord]: ...


@runtime_checkable
class CaptureRepositoryProtocol(Protocol):
    def create_record(
        self,
        filename: str,
        storage_path: str,
        url: str,
        width: int,
        height: int,
        session_id: str | None = None,
        device_id: str = "default",
    ) -> CapturedFrameRecord: ...

    def list_recent(self, limit: int = 30, device_id: str | None = None) -> list[CapturedFrameRecord]: ...

    def delete_record(self, capture_id: int) -> bool: ...


@runtime_checkable
class CommandRouterProtocol(Protocol):
    def route(self, text: str) -> CommandDecision: ...
