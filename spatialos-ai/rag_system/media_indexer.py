from __future__ import annotations

import json
import logging
from pathlib import Path
from typing import Literal

from safety_guard.path_guard import PathGuard
from schemas.hud_schemas import MediaAttachment

logger = logging.getLogger(__name__)

_EXT_TO_KIND: dict[str, Literal["image", "gif", "video"]] = {
    ".png": "image",
    ".jpg": "image",
    ".jpeg": "image",
    ".svg": "image",
    ".gif": "gif",
    ".mp4": "video",
    ".webm": "video",
}


class VaultMediaIndexer:
    """Indexes images, GIFs, and videos with optional .meta.json sidecars."""

    def __init__(
        self,
        vault_dir: Path | str,
        path_guard: PathGuard,
        media_url_prefix: str = "/media",
    ) -> None:
        self.path_guard = path_guard
        self.vault_dir = self.path_guard.validate_path(vault_dir, must_exist=False)
        prefix = media_url_prefix.strip() or "/media"
        if not prefix.startswith("/"):
            prefix = f"/{prefix}"
        self.media_url_prefix = prefix.rstrip("/")

    def index_all(self) -> list[MediaAttachment]:
        if not self.vault_dir.exists() or not self.vault_dir.is_dir():
            return []

        attachments: list[MediaAttachment] = []
        candidates = sorted(
            (p for p in self.vault_dir.rglob("*") if p.is_file()),
            key=lambda p: p.as_posix(),
        )
        for candidate in candidates:
            ext = candidate.suffix.lower()
            kind = _EXT_TO_KIND.get(ext)
            if kind is None:
                continue

            try:
                validated = self.path_guard.validate_path(candidate, must_exist=True)
            except Exception as exc:
                logger.warning("Skipping blocked media file '%s': %s", candidate.name, exc)
                continue

            rel_posix = validated.relative_to(self.vault_dir).as_posix()
            default_caption = validated.stem.replace("_", " ").replace("-", " ").strip().title()
            caption = default_caption
            tags: list[str] = []

            sidecar = validated.parent / f"{validated.name}.meta.json"
            if sidecar.exists():
                try:
                    validated_sidecar = self.path_guard.validate_path(sidecar, must_exist=True)
                    meta = json.loads(validated_sidecar.read_text(encoding="utf-8"))
                    if isinstance(meta, dict):
                        raw_cap = meta.get("caption")
                        if isinstance(raw_cap, str) and raw_cap.strip():
                            caption = raw_cap.strip()
                        raw_tags = meta.get("tags")
                        if isinstance(raw_tags, list):
                            tags = [
                                str(t).strip()
                                for t in raw_tags
                                if isinstance(t, (str, int, float)) and str(t).strip()
                            ]
                except Exception as exc:
                    logger.warning(
                        "Ignoring malformed sidecar '%s': %s", sidecar.name, exc
                    )

            attachments.append(
                MediaAttachment(
                    kind=kind,
                    url=f"{self.media_url_prefix}/{rel_posix}",
                    caption=caption,
                    source_path=rel_posix,
                    tags=tags,
                )
            )

        return attachments
