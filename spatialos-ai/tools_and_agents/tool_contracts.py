from __future__ import annotations

from typing import Any, Protocol, runtime_checkable

from pydantic import BaseModel, Field

from schemas.hud_schemas import MediaAttachment


class ToolResult(BaseModel):
    tool_name: str
    success: bool
    summary: str
    data: dict[str, Any] = Field(default_factory=dict)
    media: list[MediaAttachment] = Field(default_factory=list)
    sources: list[str] = Field(default_factory=list)
    error: str | None = None


@runtime_checkable
class AgentTool(Protocol):
    name: str
    description: str

    async def run(self, query: str, **kwargs: Any) -> ToolResult: ...
