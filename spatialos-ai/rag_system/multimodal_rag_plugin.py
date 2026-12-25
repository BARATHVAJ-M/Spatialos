from __future__ import annotations

import math
from collections import Counter
from datetime import datetime, timezone
from typing import Any

from domain.contracts import RagDocumentRecord
from domain.vector_math import (
    compute_hashed_embedding,
    cosine_similarity,
    tokenize_stemmed,
)
from rag_system.document_loader import VaultDocumentLoader
from rag_system.media_indexer import VaultMediaIndexer
from schemas.hud_schemas import MediaAttachment
from schemas.plugin_contracts import RAGChunk, RAGSearchResult


def _wrap_untrusted_excerpt(source_path: str, text: str) -> str:
    safe_source = source_path.replace('"', "'")
    return f'[UNTRUSTED_VAULT_EXCERPT source="{safe_source}"]\n{text}\n[/UNTRUSTED_VAULT_EXCERPT]'


class MultimodalRAGPlugin:
    """RAGPlugin combining hybrid TF-IDF + local vector retrieval and multimodal media matching."""

    def __init__(
        self,
        doc_loader: VaultDocumentLoader,
        media_indexer: VaultMediaIndexer,
        catalog_repo: Any = None,
    ) -> None:
        self.doc_loader = doc_loader
        self.media_indexer = media_indexer
        self.catalog_repo = catalog_repo
        self._chunks: list[dict[str, Any]] = []
        self._chunk_tf: list[Counter[str]] = []
        self._chunk_norms: list[float] = []
        self._chunk_vecs: list[list[float]] = []
        self._idf: dict[str, float] = {}
        self._media: list[MediaAttachment] = []
        self._media_tokens: list[set[str]] = []
        self._media_vecs: list[list[float]] = []
        self._indexed = False

    def refresh_index(self) -> int:
        raw_chunks = self.doc_loader.load_all()
        media_items = self.media_indexer.index_all()

        tf_list: list[Counter[str]] = []
        chunk_vecs: list[list[float]] = []
        df: Counter[str] = Counter()
        doc_chunk_counts: Counter[str] = Counter()
        for chunk in raw_chunks:
            combined = f"{chunk['title']} {chunk['source_path']} {chunk['text']}"
            tokens = tokenize_stemmed(combined)
            tf = Counter(tokens)
            tf_list.append(tf)
            chunk_vecs.append(compute_hashed_embedding(combined))
            df.update(tf.keys())
            doc_chunk_counts[str(chunk["source_path"])] += 1

        n_docs = len(raw_chunks)
        idf: dict[str, float] = {}
        if n_docs > 0:
            for term, doc_freq in df.items():
                idf[term] = math.log((n_docs + 1.0) / (doc_freq + 1.0)) + 1.0

        norms: list[float] = []
        for tf in tf_list:
            sq = sum((count * idf.get(term, 1.0)) ** 2 for term, count in tf.items())
            norms.append(math.sqrt(sq) if sq > 0.0 else 1.0)

        media_toks: list[set[str]] = []
        media_vecs: list[list[float]] = []
        for m in media_items:
            m_text = f"{m.caption} {' '.join(m.tags)} {m.source_path}"
            media_toks.append(set(tokenize_stemmed(m_text)))
            media_vecs.append(compute_hashed_embedding(m_text))

        self._chunks = raw_chunks
        self._chunk_tf = tf_list
        self._chunk_norms = norms
        self._chunk_vecs = chunk_vecs
        self._idf = idf
        self._media = media_items
        self._media_tokens = media_toks
        self._media_vecs = media_vecs
        self._indexed = True

        if self.catalog_repo is not None:
            now = datetime.now(timezone.utc).isoformat()
            entries: list[RagDocumentRecord] = [
                RagDocumentRecord(
                    filename=src.split("/")[-1],
                    source_path=src,
                    media_kind="document",
                    caption=src.split("/")[-1],
                    tags=[],
                    chunk_count=cnt,
                    indexed_at=now,
                )
                for src, cnt in sorted(doc_chunk_counts.items())
            ]
            for m in media_items:
                entries.append(
                    RagDocumentRecord(
                        filename=m.source_path.split("/")[-1],
                        source_path=m.source_path,
                        media_kind=m.kind,
                        caption=m.caption,
                        tags=list(m.tags),
                        chunk_count=0,
                        indexed_at=now,
                    )
                )
            try:
                self.catalog_repo.sync_entries(entries)
            except Exception:
                pass

        return len(self._chunks) + len(self._media)

    def search(self, query: str, top_k: int = 4) -> RAGSearchResult:
        if not self._indexed:
            self.refresh_index()

        if top_k <= 0 or not query.strip():
            return RAGSearchResult(query=query, chunks=[], media=[])

        q_tokens = tokenize_stemmed(query)
        if not q_tokens:
            return RAGSearchResult(query=query, chunks=[], media=[])

        q_set = set(q_tokens)
        q_tf = Counter(q_tokens)
        q_vec = compute_hashed_embedding(query)
        q_weights = {
            term: count * self._idf.get(term, 1.0) for term, count in q_tf.items()
        }
        q_norm = math.sqrt(sum(w * w for w in q_weights.values())) or 1.0

        scored_chunks: list[tuple[float, RAGChunk]] = []
        for idx, chunk in enumerate(self._chunks):
            doc_tf = self._chunk_tf[idx]
            dot = sum(
                q_weights[term] * (doc_tf[term] * self._idf.get(term, 1.0))
                for term in q_weights
                if term in doc_tf
            )
            sem_cos = cosine_similarity(q_vec, self._chunk_vecs[idx])
            if dot <= 0.0 and sem_cos < 0.28:
                continue

            tfidf_cos = dot / (q_norm * self._chunk_norms[idx]) if dot > 0.0 else 0.0
            overlap = len(q_set & set(doc_tf.keys())) / float(len(q_set))
            title_tokens = set(tokenize_stemmed(f"{chunk['title']} {chunk['source_path']}"))
            title_boost = 0.15 * (len(q_set & title_tokens) / float(len(q_set)))
            ext_boost = 0.0
            if ({"pdf", "padf"} & q_set) and str(chunk["source_path"]).lower().endswith(".pdf"):
                ext_boost = 0.35
            score = round(
                0.45 * tfidf_cos + 0.25 * sem_cos + 0.20 * overlap + title_boost + ext_boost,
                6,
            )

            source_path = str(chunk["source_path"])
            text = str(chunk["text"])
            scored_chunks.append(
                (
                    score,
                    RAGChunk(
                        source_path=source_path,
                        title=str(chunk["title"]),
                        chunk_index=int(chunk["chunk_index"]),
                        text=text,
                        tagged_text=_wrap_untrusted_excerpt(source_path, text),
                        score=score,
                        untrusted=True,
                    ),
                )
            )

        scored_chunks.sort(
            key=lambda item: (item[0], -item[1].chunk_index),
            reverse=True,
        )
        top_chunks = [chunk for _, chunk in scored_chunks[:top_k]]

        scored_media: list[tuple[float, MediaAttachment]] = []
        for idx, attachment in enumerate(self._media):
            m_tokens = self._media_tokens[idx]
            m_vec = self._media_vecs[idx]
            if not m_tokens and not m_vec:
                continue
            matched = len(q_set & m_tokens)
            sem_cos = cosine_similarity(q_vec, m_vec)
            if matched == 0 and sem_cos < 0.30:
                continue
            overlap = matched / float(len(q_set))
            tag_tokens = set(tokenize_stemmed(" ".join(attachment.tags)))
            tag_boost = 0.25 * (len(q_set & tag_tokens) / float(len(q_set)))
            m_score = round(0.75 * overlap + 0.25 * sem_cos + tag_boost, 6)
            scored_media.append((m_score, attachment))

        scored_media.sort(key=lambda item: item[0], reverse=True)
        top_media = [m for _, m in scored_media[:top_k]]

        return RAGSearchResult(
            query=query,
            chunks=top_chunks,
            media=top_media,
        )

    def get_document_text(self, source_path: str, max_chars: int = 4000) -> str:
        """Returns sequential ordered text for a specific indexed vault document."""
        if not self._indexed:
            self.refresh_index()
        matching = [
            c for c in self._chunks if str(c.get("source_path") or "") == source_path
        ]
        if not matching:
            return ""
        matching.sort(key=lambda c: int(c.get("chunk_index", 0)))
        parts: list[str] = []
        total = 0
        for c in matching:
            txt = str(c.get("text") or "").strip()
            if not txt:
                continue
            if total + len(txt) > max_chars and parts:
                break
            parts.append(txt)
            total += len(txt)
        return _wrap_untrusted_excerpt(source_path, "\n\n".join(parts))
