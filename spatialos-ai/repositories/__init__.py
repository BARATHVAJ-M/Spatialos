"""Tier 2: Data & Repository Layer (SQLAlchemy + PostgreSQL 18 / SQLite)."""

from repositories.capture_repository import SqlCaptureRepository
from repositories.chat_repository import SqlChatRepository
from repositories.db_engine import DatabaseManager, ensure_postgres_database_exists
from repositories.memory_repository import SqlMemoryRepository
from repositories.models import (
    Base,
    CapturedFrameModel,
    ChatMessageModel,
    ChatSessionModel,
    ExplicitMemoryModel,
    RagDocumentModel,
)
from repositories.rag_document_repository import SqlRagDocumentRepository

__all__ = [
    "Base",
    "CapturedFrameModel",
    "ChatMessageModel",
    "ChatSessionModel",
    "DatabaseManager",
    "ExplicitMemoryModel",
    "RagDocumentModel",
    "SqlCaptureRepository",
    "SqlChatRepository",
    "SqlMemoryRepository",
    "SqlRagDocumentRepository",
    "ensure_postgres_database_exists",
]
