from __future__ import annotations

from datetime import datetime, timezone

from domain.contracts import CapturedFrameRecord
from repositories.db_engine import DatabaseManager
from repositories.models import CapturedFrameModel


def _to_capture_record(row: CapturedFrameModel) -> CapturedFrameRecord:
    return CapturedFrameRecord(
        id=int(row.id),
        session_id=row.session_id,
        device_id=str(row.device_id),
        filename=str(row.filename),
        storage_path=str(row.storage_path),
        url=str(row.url),
        width=int(row.width),
        height=int(row.height),
        created_at=str(row.created_at),
    )


class SqlCaptureRepository:
    """Tier-2 repository tracking captured camera frames stored on disk."""

    def __init__(self, db: DatabaseManager) -> None:
        self._db = db

    def create_record(
        self,
        filename: str,
        storage_path: str,
        url: str,
        width: int,
        height: int,
        session_id: str | None = None,
        device_id: str = "default",
    ) -> CapturedFrameRecord:
        created_at = datetime.now(timezone.utc).isoformat()
        with self._db.session_scope() as session:
            row = CapturedFrameModel(
                session_id=session_id,
                device_id=(device_id or "default").strip() or "default",
                filename=filename,
                storage_path=storage_path,
                url=url,
                width=int(width),
                height=int(height),
                created_at=created_at,
            )
            session.add(row)
            session.flush()
            return _to_capture_record(row)

    def list_recent(self, limit: int = 30, device_id: str | None = None) -> list[CapturedFrameRecord]:
        if limit <= 0:
            return []
        with self._db.session_scope() as session:
            stmt = session.query(CapturedFrameModel)
            if device_id:
                stmt = stmt.filter(CapturedFrameModel.device_id == device_id)
            rows = stmt.order_by(CapturedFrameModel.id.desc()).limit(int(limit)).all()
            return [_to_capture_record(r) for r in rows]

    def delete_record(self, capture_id: int) -> bool:
        with self._db.session_scope() as session:
            row = session.get(CapturedFrameModel, int(capture_id))
            if row is None:
                return False
            session.delete(row)
            return True
