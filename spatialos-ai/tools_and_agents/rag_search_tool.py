from __future__ import annotations

from typing import Any

from schemas.plugin_contracts import RAGPlugin
from tools_and_agents.tool_contracts import ToolResult


class RagSearchTool:
    name: str = "rag_search"
    description: str = (
        "Searches the local multimodal knowledge vault for untrusted document excerpts "
        "and matching visual media attachments."
    )

    def __init__(self, rag_plugin: RAGPlugin) -> None:
        self._rag = rag_plugin

    async def run(self, query: str, **kwargs: Any) -> ToolResult:
        clean_query = (query or "").strip()
        if not clean_query:
            return ToolResult(
                tool_name=self.name,
                success=False,
                summary="Empty RAG query.",
                error="Query cannot be empty.",
            )

        top_k = max(1, int(kwargs.get("top_k", 4)))
        try:
            search_res = self._rag.search(clean_query, top_k=top_k)
        except Exception as exc:
            return ToolResult(
                tool_name=self.name,
                success=False,
                summary=f"RAG search failed: {exc}",
                error=str(exc),
            )

        excerpts = [chunk.tagged_text for chunk in search_res.chunks]
        sources: list[str] = []
        for chunk in search_res.chunks:
            if chunk.source_path and chunk.source_path not in sources:
                sources.append(chunk.source_path)

        summary = "\n\n".join(excerpts) if excerpts else "No matching vault documents found."
        return ToolResult(
            tool_name=self.name,
            success=True,
            summary=summary,
            data={
                "chunks": [chunk.model_dump() for chunk in search_res.chunks],
                "chunk_count": len(search_res.chunks),
                "media_count": len(search_res.media),
            },
            media=list(search_res.media),
            sources=sources,
        )
