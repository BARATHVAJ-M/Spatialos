from __future__ import annotations

import json
from datetime import datetime, timezone

from domain.contracts import RagDocumentRecord
from repositories.db_engine import DatabaseManager
from repositories.models import RagDocumentModel


class SqlRagDocumentRepository:
    """Tier-2 repository cataloging indexed RAG vault documents & media items."""

    def __init__(self, db: DatabaseManager) -> None:
        self._db = db

    def sync_entries(self, entries: list[RagDocumentRecord]) -> int:
        now = datetime.now(timezone.utc).isoformat()
        with self._db.session_scope() as session:
            session.query(RagDocumentModel).delete()
            for entry in entries:
                session.add(
                    RagDocumentModel(
                        filename=entry.filename,
                        source_path=entry.source_path,
                        media_kind=entry.media_kind,
                        caption=entry.caption,
                        tags_json=json.dumps(entry.tags),
                        chunk_count=int(entry.chunk_count),
                        indexed_at=entry.indexed_at or now,
                    )
                )
        return len(entries)

    def list_all(self) -> list[RagDocumentRecord]:
        with self._db.session_scope() as session:
            rows = session.query(RagDocumentModel).order_by(RagDocumentModel.id.asc()).all()
            return [
                RagDocumentRecord(
                    id=int(r.id),
                    filename=str(r.filename),
                    source_path=str(r.source_path),
                    media_kind=r.media_kind,  # type: ignore[arg-type]
                    caption=str(r.caption),
                    tags=[str(t) for t in json.loads(r.tags_json or "[]")],
                    chunk_count=int(r.chunk_count),
                    indexed_at=str(r.indexed_at),
                )
                for r in rows
            ]
