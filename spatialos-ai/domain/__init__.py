"""Tier 1: Pure domain contracts, entities, and vector math (no DB/UI/network imports)."""

from domain.contracts import (
    CapturedFrameRecord,
    CaptureRepositoryProtocol,
    ChatMessageRecord,
    ChatRepositoryProtocol,
    ChatSessionRecord,
    CommandDecision,
    CommandRouterProtocol,
    MemoryRepositoryProtocol,
    RagDocumentRecord,
)
from domain.vector_math import (
    EMBED_DIM,
    compute_hashed_embedding,
    cosine_similarity,
    stem_token,
    tokenize_stemmed,
    tokenize_words,
)

__all__ = [
    "EMBED_DIM",
    "CapturedFrameRecord",
    "CaptureRepositoryProtocol",
    "ChatMessageRecord",
    "ChatRepositoryProtocol",
    "ChatSessionRecord",
    "CommandDecision",
    "CommandRouterProtocol",
    "MemoryRepositoryProtocol",
    "RagDocumentRecord",
    "compute_hashed_embedding",
    "cosine_similarity",
    "stem_token",
    "tokenize_stemmed",
    "tokenize_words",
]
