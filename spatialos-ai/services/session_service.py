from __future__ import annotations

from domain.contracts import ChatMessageRecord, ChatRepositoryProtocol, ChatSessionRecord


class SessionService:
    """Tier-3 application service coordinating persistent multi-turn chat sessions."""

    def __init__(self, repository: ChatRepositoryProtocol) -> None:
        self._repo = repository

    def get_active_session(self, device_id: str = "default") -> ChatSessionRecord:
        return self._repo.get_or_create_active_session(device_id=device_id)

    def get_prompt_history(
        self,
        device_id: str = "default",
        limit: int = 8,
    ) -> list[dict[str, str]]:
        session = self._repo.get_or_create_active_session(device_id=device_id)
        rows = self._repo.list_messages(session.id, limit=limit)
        return [{"role": r.role, "text": r.content} for r in rows[-limit:]]

    def record_turn(
        self,
        user_text: str,
        assistant_text: str,
        device_id: str = "default",
    ) -> ChatSessionRecord:
        session = self._repo.get_or_create_active_session(device_id=device_id)
        if user_text.strip():
            self._repo.append_message(session.id, role="user", content=user_text.strip()[:400])
        if assistant_text.strip():
            self._repo.append_message(
                session.id, role="assistant", content=assistant_text.strip()[:500]
            )
        return session

    def set_anchor_image(self, anchor_ref: str, device_id: str = "default") -> None:
        session = self._repo.get_or_create_active_session(device_id=device_id)
        self._repo.set_anchor_image(session.id, anchor_ref)

    def start_new_chat(self, device_id: str = "default") -> ChatSessionRecord:
        return self._repo.archive_and_start_new(device_id=device_id)

    def restore_previous_chat(
        self, device_id: str = "default"
    ) -> tuple[ChatSessionRecord, list[ChatMessageRecord]] | None:
        return self._repo.restore_previous_archived(device_id=device_id)

    def list_sessions(self, device_id: str = "default", limit: int = 20) -> list[ChatSessionRecord]:
        return self._repo.list_sessions(device_id=device_id, limit=limit)
