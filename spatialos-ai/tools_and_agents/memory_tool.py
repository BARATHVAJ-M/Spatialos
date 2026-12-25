from __future__ import annotations

from typing import Any

from schemas.plugin_contracts import MemoryPlugin
from tools_and_agents.tool_contracts import ToolResult


class MemoryTool:
    name: str = "memory_recall"
    description: str = (
        "Recalls explicitly saved user notes or saves a new note ONLY when "
        "raw_user_utterance carries explicit save intent."
    )

    def __init__(self, memory_plugin: MemoryPlugin) -> None:
        self._memory = memory_plugin

    async def run(self, query: str, **kwargs: Any) -> ToolResult:
        raw_user_utterance = kwargs.get("raw_user_utterance")
        if (
            isinstance(raw_user_utterance, str)
            and raw_user_utterance.strip()
            and self._memory.is_explicit_save_intent(raw_user_utterance)
        ):
            explicit_content = kwargs.get("explicit_content")
            tags = kwargs.get("tags")
            save_result = self._memory.save_explicit(
                utterance=raw_user_utterance,
                explicit_content=explicit_content,
                tags=tags,
            )
            if save_result.saved and save_result.item is not None:
                return ToolResult(
                    tool_name=self.name,
                    success=True,
                    summary=f"Saved to memory: {save_result.item.content}",
                    data={
                        "action": "save",
                        "saved": True,
                        "item": save_result.item.model_dump(),
                    },
                    sources=["explicit_memory"],
                )
            return ToolResult(
                tool_name=self.name,
                success=False,
                summary=save_result.reason or "Could not save memory item.",
                data={"action": "save", "saved": False, "reason": save_result.reason},
                error=save_result.reason,
            )

        clean_query = (query or "").strip()
        if not clean_query:
            return ToolResult(
                tool_name=self.name,
                success=False,
                summary="Empty memory recall query.",
                error="Query cannot be empty.",
            )

        top_k = max(1, int(kwargs.get("top_k", 5)))
        recall_result = self._memory.recall(clean_query, top_k=top_k)
        if not recall_result.items:
            return ToolResult(
                tool_name=self.name,
                success=True,
                summary="No matching saved memories found.",
                data={"action": "recall", "items": [], "scores": []},
            )

        lines = [f"- {item.content} (saved {item.created_at})" for item in recall_result.items]
        return ToolResult(
            tool_name=self.name,
            success=True,
            summary="\n".join(lines),
            data={
                "action": "recall",
                "items": [item.model_dump() for item in recall_result.items],
                "scores": list(recall_result.scores),
            },
            sources=["explicit_memory"],
        )
