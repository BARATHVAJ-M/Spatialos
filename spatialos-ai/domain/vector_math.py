from __future__ import annotations

import hashlib
import re

import numpy as np

_TOKEN_RE = re.compile(r"[a-z0-9]+")
EMBED_DIM = 128


def tokenize_words(text: str) -> list[str]:
    """Extracts lowercase alphanumeric tokens from text."""
    return _TOKEN_RE.findall((text or "").lower())


def stem_token(token: str) -> str:
    """Applies a lightweight deterministic suffix stemmer for retrieval recall."""
    if len(token) <= 3:
        return token
    for suffix in ("ations", "ation", "ments", "ment", "ing", "ed", "es", "s"):
        if token.endswith(suffix) and len(token) - len(suffix) >= 3:
            return token[: -len(suffix)]
    return token


def tokenize_stemmed(text: str) -> list[str]:
    """Returns both exact tokens and stems so singular/plural queries match."""
    raw = tokenize_words(text)
    out: list[str] = []
    for tok in raw:
        out.append(tok)
        stemmed = stem_token(tok)
        if stemmed != tok:
            out.append(stemmed)
    return out


def _hash_feature(feature: str, dim: int = EMBED_DIM) -> tuple[int, float]:
    digest = hashlib.blake2b(feature.encode("utf-8"), digest_size=8).digest()
    val = int.from_bytes(digest, "little", signed=False)
    idx = val % dim
    sign = 1.0 if ((val >> 63) & 1) == 0 else -1.0
    return idx, sign


def compute_hashed_embedding(text: str, dim: int = EMBED_DIM) -> list[float]:
    """Deterministic local 128-dim hashed word + char-trigram vector (zero network calls)."""
    vec = np.zeros(dim, dtype=np.float32)
    normalized = " ".join((text or "").lower().split())
    if not normalized:
        return vec.tolist()

    for tok in tokenize_stemmed(normalized):
        idx, sign = _hash_feature(f"w:{tok}", dim)
        vec[idx] += 2.0 * sign

    padded = f" {normalized} "
    for i in range(max(0, len(padded) - 2)):
        trigram = padded[i : i + 3]
        idx, sign = _hash_feature(f"c:{trigram}", dim)
        vec[idx] += 0.5 * sign

    norm = float(np.linalg.norm(vec))
    if norm > 0.0:
        vec /= norm
    return [round(float(x), 6) for x in vec]


def cosine_similarity(vec_a: list[float], vec_b: list[float]) -> float:
    """Computes clamped non-negative cosine similarity between two equal-length vectors."""
    if not vec_a or not vec_b or len(vec_a) != len(vec_b):
        return 0.0
    a = np.asarray(vec_a, dtype=np.float32)
    b = np.asarray(vec_b, dtype=np.float32)
    return max(0.0, float(np.dot(a, b)))
