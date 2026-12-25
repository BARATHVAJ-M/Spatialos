from __future__ import annotations

from domain.contracts import MemoryRepositoryProtocol
from memory_system.save_intent_guard import SaveIntentGuard
from schemas.memory_schemas import ExplicitMemoryItem, MemorySaveResult, MemorySearchResult


class ExplicitMemoryPlugin:
    """MemoryPlugin enforcing explicit-only save intent before any DB write."""

    def __init__(
        self,
        repository: MemoryRepositoryProtocol,
        guard: SaveIntentGuard | None = None,
    ) -> None:
        self.repository = repository
        self.guard = guard if guard is not None else SaveIntentGuard()

    def is_explicit_save_intent(self, utterance: str) -> bool:
        return self.guard.evaluate(utterance).allowed

    def save_explicit(
        self,
        utterance: str,
        explicit_content: str | None = None,
        tags: list[str] | None = None,
    ) -> MemorySaveResult:
        decision = self.guard.evaluate(utterance, explicit_content=explicit_content)
        if not decision.allowed:
            return MemorySaveResult(saved=False, reason=decision.reason, item=None)

        item = self.repository.insert_item(
            content=decision.extracted_content,
            source_utterance=utterance,
            tags=tags,
        )
        return MemorySaveResult(
            saved=True,
            reason=decision.reason,
            item=item,
        )

    def recall(self, query: str, top_k: int = 5) -> MemorySearchResult:
        return self.repository.search_items(query=query, top_k=top_k)

    def list_recent(self, limit: int = 20) -> list[ExplicitMemoryItem]:
        return self.repository.list_recent(limit=limit)

    def delete_item(self, item_id: int) -> bool:
        return self.repository.delete_item(item_id=item_id)
