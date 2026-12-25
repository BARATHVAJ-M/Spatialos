from __future__ import annotations

from typing import Any

from schemas.hud_schemas import MediaAttachment
from tools_and_agents.tool_contracts import ToolResult


class CaptureSearchTool:
    name: str = "capture_search"
    description: str = (
        "Lists recently saved camera captures from data/captures/ so the user can view them in the HUD."
    )

    def __init__(self, capture_service: Any) -> None:
        self._capture_service = capture_service

    async def run(self, query: str, **kwargs: Any) -> ToolResult:
        limit = max(1, min(10, int(kwargs.get("limit", 5))))
        records = self._capture_service.list_recent(limit=limit)
        if not records:
            return ToolResult(
                tool_name=self.name,
                success=True,
                summary="No saved camera captures found in data/captures/ yet.",
                data={"count": 0},
                media=[],
                sources=[],
            )

        media = [
            MediaAttachment(
                kind="image",
                url=rec.url,
                caption=f"Saved capture: {rec.filename} ({rec.width}x{rec.height})",
                source_path=rec.filename,
                tags=["capture", "saved"],
            )
            for rec in records
        ]
        summary_lines = [f"- {rec.filename} ({rec.url})" for rec in records]
        return ToolResult(
            tool_name=self.name,
            success=True,
            summary="Saved captures:\n" + "\n".join(summary_lines),
            data={"count": len(records)},
            media=media,
            sources=[rec.filename for rec in records],
        )
