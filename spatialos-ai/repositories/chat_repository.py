from __future__ import annotations

import json
import uuid
from datetime import datetime, timezone
from typing import Any, Literal

from domain.contracts import ChatMessageRecord, ChatSessionRecord
from repositories.db_engine import DatabaseManager
from repositories.models import ChatMessageModel, ChatSessionModel


def _now_iso() -> str:
    return datetime.now(timezone.utc).isoformat()


def _to_session_record(row: ChatSessionModel) -> ChatSessionRecord:
    status: Literal["active", "archived"] = (
        "archived" if row.status == "archived" else "active"
    )
    return ChatSessionRecord(
        id=str(row.id),
        device_id=str(row.device_id),
        title=str(row.title),
        anchor_image_path=str(row.anchor_image_path or ""),
        status=status,
        created_at=str(row.created_at),
        updated_at=str(row.updated_at),
    )


def _to_message_record(row: ChatMessageModel) -> ChatMessageRecord:
    raw_role = str(row.role)
    role: Literal["user", "assistant", "system"] = (
        raw_role if raw_role in {"user", "assistant", "system"} else "assistant"
    )
    return ChatMessageRecord(
        id=int(row.id),
        session_id=str(row.session_id),
        role=role,
        content=str(row.content),
        media_json=list(json.loads(row.media_json or "[]")),
        created_at=str(row.created_at),
    )


class SqlChatRepository:
    """Tier-2 repository managing persistent multi-device chat sessions & threads."""

    def __init__(self, db: DatabaseManager) -> None:
        self._db = db

    def get_or_create_active_session(self, device_id: str = "default") -> ChatSessionRecord:
        dev = (device_id or "default").strip() or "default"
        with self._db.session_scope() as session:
            existing = (
                session.query(ChatSessionModel)
                .filter(ChatSessionModel.device_id == dev, ChatSessionModel.status == "active")
                .order_by(ChatSessionModel.updated_at.desc())
                .first()
            )
            if existing is not None:
                return _to_session_record(existing)

            now = _now_iso()
            created = ChatSessionModel(
                id=uuid.uuid4().hex[:16],
                device_id=dev,
                title="Active Session",
                anchor_image_path="",
                status="active",
                created_at=now,
                updated_at=now,
            )
            session.add(created)
            session.flush()
            return _to_session_record(created)

    def append_message(
        self,
        session_id: str,
        role: Literal["user", "assistant", "system"],
        content: str,
        media: list[dict[str, Any]] | None = None,
    ) -> ChatMessageRecord:
        now = _now_iso()
        with self._db.session_scope() as session:
            parent = session.get(ChatSessionModel, session_id)
            if parent is None:
                raise ValueError(f"Unknown chat session '{session_id}'.")
            parent.updated_at = now
            if role == "user" and parent.title == "Active Session" and content.strip():
                parent.title = content.strip()[:64]

            row = ChatMessageModel(
                session_id=session_id,
                role=role,
                content=content,
                media_json=json.dumps(media or []),
                created_at=now,
            )
            session.add(row)
            session.flush()
            return _to_message_record(row)

    def list_messages(self, session_id: str, limit: int = 50) -> list[ChatMessageRecord]:
        with self._db.session_scope() as session:
            rows = (
                session.query(ChatMessageModel)
                .filter(ChatMessageModel.session_id == session_id)
                .order_by(ChatMessageModel.id.asc())
                .limit(max(1, int(limit)))
                .all()
            )
            return [_to_message_record(r) for r in rows]

    def set_anchor_image(self, session_id: str, anchor_image_path: str) -> None:
        with self._db.session_scope() as session:
            parent = session.get(ChatSessionModel, session_id)
            if parent is not None:
                parent.anchor_image_path = anchor_image_path
                parent.updated_at = _now_iso()

    def archive_and_start_new(self, device_id: str = "default") -> ChatSessionRecord:
        dev = (device_id or "default").strip() or "default"
        now = _now_iso()
        with self._db.session_scope() as session:
            active_rows = (
                session.query(ChatSessionModel)
                .filter(ChatSessionModel.device_id == dev, ChatSessionModel.status == "active")
                .all()
            )
            for row in active_rows:
                msg_count = (
                    session.query(ChatMessageModel)
                    .filter(ChatMessageModel.session_id == row.id)
                    .count()
                )
                if msg_count > 0 or row.anchor_image_path:
                    row.status = "archived"
                    row.updated_at = now
                else:
                    session.delete(row)

            fresh = ChatSessionModel(
                id=uuid.uuid4().hex[:16],
                device_id=dev,
                title="Active Session",
                anchor_image_path="",
                status="active",
                created_at=now,
                updated_at=now,
            )
            session.add(fresh)
            session.flush()
            return _to_session_record(fresh)

    def restore_previous_archived(
        self, device_id: str = "default"
    ) -> tuple[ChatSessionRecord, list[ChatMessageRecord]] | None:
        dev = (device_id or "default").strip() or "default"
        now = _now_iso()
        with self._db.session_scope() as session:
            prev = (
                session.query(ChatSessionModel)
                .filter(ChatSessionModel.device_id == dev, ChatSessionModel.status == "archived")
                .order_by(ChatSessionModel.updated_at.desc())
                .first()
            )
            if prev is None:
                return None

            current_actives = (
                session.query(ChatSessionModel)
                .filter(ChatSessionModel.device_id == dev, ChatSessionModel.status == "active")
                .all()
            )
            for row in current_actives:
                msg_count = (
                    session.query(ChatMessageModel)
                    .filter(ChatMessageModel.session_id == row.id)
                    .count()
                )
                if msg_count > 0 or row.anchor_image_path:
                    row.status = "archived"
                else:
                    session.delete(row)

            prev.status = "active"
            prev.updated_at = now
            session.flush()
            msgs = (
                session.query(ChatMessageModel)
                .filter(ChatMessageModel.session_id == prev.id)
                .order_by(ChatMessageModel.id.asc())
                .all()
            )
            return _to_session_record(prev), [_to_message_record(m) for m in msgs]

    def list_sessions(self, device_id: str = "default", limit: int = 20) -> list[ChatSessionRecord]:
        dev = (device_id or "default").strip() or "default"
        with self._db.session_scope() as session:
            rows = (
                session.query(ChatSessionModel)
                .filter(ChatSessionModel.device_id == dev)
                .order_by(ChatSessionModel.updated_at.desc())
                .limit(max(1, int(limit)))
                .all()
            )
            return [_to_session_record(r) for r in rows]
