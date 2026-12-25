from __future__ import annotations

import json
from datetime import datetime, timezone

from domain.vector_math import compute_hashed_embedding, cosine_similarity, tokenize_words
from repositories.db_engine import DatabaseManager
from repositories.models import ExplicitMemoryModel
from schemas.memory_schemas import ExplicitMemoryItem, MemorySearchResult


class SqlMemoryRepository:
    """Tier-2 repository persisting explicit user memories in PostgreSQL or SQLite."""

    def __init__(self, db: DatabaseManager) -> None:
        self._db = db

    def insert_item(
        self,
        content: str,
        source_utterance: str,
        tags: list[str] | None = None,
        device_id: str = "default",
    ) -> ExplicitMemoryItem:
        clean_tags = [str(t).strip() for t in (tags or []) if str(t).strip()]
        created_at = datetime.now(timezone.utc).isoformat()
        tag_text = " ".join(clean_tags)
        embedding = compute_hashed_embedding(f"{content} {tag_text}".strip())

        with self._db.session_scope() as session:
            row = ExplicitMemoryModel(
                device_id=device_id or "default",
                content=content,
                tags_json=json.dumps(clean_tags),
                source_utterance=source_utterance,
                embedding_json=json.dumps(embedding),
                created_at=created_at,
            )
            session.add(row)
            session.flush()
            row_id = int(row.id)

        return ExplicitMemoryItem(
            id=row_id,
            content=content,
            tags=clean_tags,
            source_utterance=source_utterance,
            created_at=created_at,
        )

    def search_items(
        self,
        query: str,
        top_k: int = 5,
        device_id: str | None = None,
    ) -> MemorySearchResult:
        if top_k <= 0 or not (query or "").strip():
            return MemorySearchResult(query=query, items=[], scores=[])

        q_vec = compute_hashed_embedding(query)
        q_tokens = set(tokenize_words(query))

        with self._db.session_scope() as session:
            stmt = session.query(ExplicitMemoryModel)
            if device_id:
                stmt = stmt.filter(ExplicitMemoryModel.device_id == device_id)
            rows = stmt.order_by(ExplicitMemoryModel.id.desc()).all()

        scored: list[tuple[float, ExplicitMemoryItem]] = []
        for row in rows:
            tags = [str(t) for t in json.loads(row.tags_json or "[]")]
            emb = [float(x) for x in json.loads(row.embedding_json or "[]")]
            cos = cosine_similarity(q_vec, emb)

            doc_tokens = set(tokenize_words(f"{row.content} {' '.join(tags)}"))
            overlap = (
                len(q_tokens & doc_tokens) / float(len(q_tokens))
                if q_tokens and doc_tokens
                else 0.0
            )
            score = round(0.55 * cos + 0.45 * overlap, 6)
            item = ExplicitMemoryItem(
                id=int(row.id),
                content=str(row.content),
                tags=tags,
                source_utterance=str(row.source_utterance),
                created_at=str(row.created_at),
            )
            scored.append((score, item))

        scored.sort(key=lambda pair: (pair[0], pair[1].id or 0), reverse=True)
        top = scored[:top_k]
        return MemorySearchResult(
            query=query,
            items=[item for _, item in top],
            scores=[score for score, _ in top],
        )

    def list_recent(self, limit: int = 20, device_id: str | None = None) -> list[ExplicitMemoryItem]:
        if limit <= 0:
            return []
        with self._db.session_scope() as session:
            stmt = session.query(ExplicitMemoryModel)
            if device_id:
                stmt = stmt.filter(ExplicitMemoryModel.device_id == device_id)
            rows = stmt.order_by(ExplicitMemoryModel.id.desc()).limit(int(limit)).all()

        return [
            ExplicitMemoryItem(
                id=int(r.id),
                content=str(r.content),
                tags=[str(t) for t in json.loads(r.tags_json or "[]")],
                source_utterance=str(r.source_utterance),
                created_at=str(r.created_at),
            )
            for r in rows
        ]

    def delete_item(self, item_id: int) -> bool:
        with self._db.session_scope() as session:
            row = session.get(ExplicitMemoryModel, int(item_id))
            if row is None:
                return False
            session.delete(row)
            return True
