from __future__ import annotations

from pathlib import Path

from domain.vector_math import compute_hashed_embedding
from repositories.db_engine import DatabaseManager
from repositories.memory_repository import SqlMemoryRepository
from safety_guard.path_guard import PathGuard
from schemas.memory_schemas import ExplicitMemoryItem, MemorySearchResult

__all__ = ["MemoryRepository", "compute_hashed_embedding"]


class MemoryRepository(SqlMemoryRepository):
    """Backward-compatible file-scoped repository delegating to SqlMemoryRepository."""

    def __init__(self, db_path: str | Path, path_guard: PathGuard) -> None:
        self.path_guard = path_guard
        self.db_path = self.path_guard.validate_path(db_path, must_exist=False)
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        db = DatabaseManager.from_sqlite_path(self.db_path)
        db.init_schema()
        super().__init__(db=db)
