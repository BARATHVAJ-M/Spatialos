from __future__ import annotations

from schemas.memory_schemas import ExplicitMemoryItem, MemorySaveResult
from schemas.plugin_contracts import MemoryPlugin


class MemoryService:
    """Tier-3 application service enforcing explicit save consent and thresholded recall."""

    def __init__(self, plugin: MemoryPlugin) -> None:
        self._plugin = plugin

    def is_explicit_save(self, utterance: str) -> bool:
        return self._plugin.is_explicit_save_intent(utterance)

    def save_explicit(
        self,
        utterance: str,
        explicit_content: str | None = None,
        tags: list[str] | None = None,
    ) -> MemorySaveResult:
        return self._plugin.save_explicit(
            utterance=utterance,
            explicit_content=explicit_content,
            tags=tags,
        )

    def recall_relevant(
        self,
        query: str,
        top_k: int = 3,
        min_score: float = 0.15,
    ) -> list[ExplicitMemoryItem]:
        res = self._plugin.recall(query=query, top_k=top_k)
        raw_items = getattr(res, "items", res) or []
        raw_scores = getattr(res, "scores", None)
        matched: list[ExplicitMemoryItem] = []
        for idx, item in enumerate(raw_items):
            score = float(raw_scores[idx]) if raw_scores and idx < len(raw_scores) else 1.0
            if getattr(item, "content", "").strip() and score >= min_score:
                matched.append(item)
        return matched

    def list_recent(self, limit: int = 20) -> list[ExplicitMemoryItem]:
        return self._plugin.list_recent(limit=limit)

    def delete_item(self, item_id: int) -> bool:
        return self._plugin.delete_item(item_id=item_id)
