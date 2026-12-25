from __future__ import annotations

import logging
from pathlib import Path
from typing import Any

from pypdf import PdfReader

from safety_guard.path_guard import PathGuard

logger = logging.getLogger(__name__)

_SUPPORTED_DOC_EXTS = {".pdf", ".md", ".txt"}


class VaultDocumentLoader:
    """Loads and chunks .pdf, .md, and .txt files from the RAG vault safely."""

    def __init__(
        self,
        vault_dir: Path | str,
        path_guard: PathGuard,
        chunk_chars: int = 700,
        overlap_chars: int = 100,
    ) -> None:
        if chunk_chars <= 0:
            raise ValueError("chunk_chars must be positive.")
        if overlap_chars < 0 or overlap_chars >= chunk_chars:
            raise ValueError("overlap_chars must be >= 0 and < chunk_chars.")
        self.path_guard = path_guard
        self.vault_dir = self.path_guard.validate_path(vault_dir, must_exist=False)
        self.chunk_chars = int(chunk_chars)
        self.overlap_chars = int(overlap_chars)

    def load_all(self) -> list[dict[str, Any]]:
        if not self.vault_dir.exists() or not self.vault_dir.is_dir():
            return []

        chunks: list[dict[str, Any]] = []
        candidates = sorted(
            (p for p in self.vault_dir.rglob("*") if p.is_file()),
            key=lambda p: p.as_posix(),
        )
        for candidate in candidates:
            if candidate.suffix.lower() not in _SUPPORTED_DOC_EXTS:
                continue
            try:
                validated = self.path_guard.validate_path(candidate, must_exist=True)
                raw_text = self._extract_text(validated)
            except Exception as exc:
                logger.warning("Skipping unreadable vault document '%s': %s", candidate.name, exc)
                continue

            cleaned = "\n".join(line.rstrip() for line in raw_text.splitlines()).strip()
            if not cleaned:
                continue

            rel_path = validated.relative_to(self.vault_dir).as_posix()
            title = self._extract_title(validated, cleaned)
            for idx, chunk_text in enumerate(self._chunk_text(cleaned)):
                chunks.append(
                    {
                        "source_path": rel_path,
                        "title": title,
                        "chunk_index": idx,
                        "text": chunk_text,
                    }
                )
        return chunks

    def _extract_text(self, file_path: Path) -> str:
        ext = file_path.suffix.lower()
        if ext in {".md", ".txt"}:
            return file_path.read_text(encoding="utf-8")
        if ext == ".pdf":
            reader = PdfReader(str(file_path))
            pages: list[str] = []
            for page in reader.pages:
                extracted = page.extract_text() or ""
                if extracted.strip():
                    pages.append(extracted.strip())
            if not pages:
                logger.warning(
                    "PDF '%s' yielded 0 extractable text characters (possibly scanned/image-only).",
                    file_path.name,
                )
                return "[PDF contains no extractable text; it may be a scanned or image-only PDF.]"
            return "\n\n".join(pages)
        raise ValueError(f"Unsupported document extension: {ext}")

    @staticmethod
    def _extract_title(file_path: Path, text: str) -> str:
        if file_path.suffix.lower() == ".md":
            for line in text.splitlines():
                stripped = line.strip()
                if stripped.startswith("#"):
                    heading = stripped.lstrip("#").strip()
                    if heading:
                        return heading
        return file_path.stem.replace("_", " ").replace("-", " ").strip().title()

    def _chunk_text(self, text: str) -> list[str]:
        if len(text) <= self.chunk_chars:
            return [text]

        chunks: list[str] = []
        start = 0
        text_len = len(text)
        step = self.chunk_chars - self.overlap_chars

        while start < text_len:
            end = min(text_len, start + self.chunk_chars)
            if end < text_len:
                # Try breaking cleanly on whitespace in the latter 25% of the window
                min_break = start + int(self.chunk_chars * 0.75)
                split_at = text.rfind(" ", min_break, end)
                if split_at != -1 and split_at > start:
                    end = split_at
            piece = text[start:end].strip()
            if piece:
                chunks.append(piece)
            if end >= text_len:
                break
            next_start = max(start + 1, end - self.overlap_chars)
            if next_start <= start:
                next_start = start + step
            start = next_start
        return chunks
