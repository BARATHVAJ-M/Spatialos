from __future__ import annotations

from typing import Any, Literal

from pydantic import BaseModel, Field

from schemas.runtime_state import AssistantState


class MediaAttachment(BaseModel):
    kind: Literal["image", "gif", "video"]
    url: str
    caption: str = ""
    source_path: str = ""
    tags: list[str] = Field(default_factory=list)


class HudResponse(BaseModel):
    request_id: str
    state: AssistantState
    answer_text: str
    spoken_text: str
    media: list[MediaAttachment] = Field(default_factory=list)
    sources: list[str] = Field(default_factory=list)
    tool_trace: list[str] = Field(default_factory=list)
    active_listen_sec: float = 10.0
    show_box: bool = True
    hud_view: Literal["chat", "media"] = "chat"
    media_filter: list[Literal["image", "gif", "video"]] = Field(default_factory=list)
    ui_action: str | None = None
    error: str | None = None


class HudStateEvent(BaseModel):
    type: Literal[
        "state_update",
        "hud_response",
        "tts_command",
        "ui_action",
        "transcript",
        "error",
        "pong",
    ]
    state: AssistantState
    show_box: bool
    remaining_sec: float = 0.0
    total_sec: float = 0.0
    status_text: str = ""
    payload: dict[str, Any] = Field(default_factory=dict)
