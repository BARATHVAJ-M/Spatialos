from __future__ import annotations

import time
from pathlib import Path

from domain.contracts import CapturedFrameRecord, CaptureRepositoryProtocol
from safety_guard.path_guard import PathGuard
from schemas.plugin_contracts import FramePreprocessorProtocol


class CaptureService:
    """Tier-3 application service validating, storing, and listing captured frames."""

    def __init__(
        self,
        captures_dir: Path | str,
        path_guard: PathGuard,
        frame_preprocessor: FramePreprocessorProtocol,
        repository: CaptureRepositoryProtocol,
        url_prefix: str = "/captures",
    ) -> None:
        self._captures_dir = path_guard.validate_path(captures_dir, must_exist=False)
        self._path_guard = path_guard
        self._preprocessor = frame_preprocessor
        self._repo = repository
        self._url_prefix = url_prefix.rstrip("/") or "/captures"

    def save_capture(
        self,
        image_b64: str,
        device_id: str = "default",
        session_id: str | None = None,
    ) -> CapturedFrameRecord:
        preprocessed = self._preprocessor.preprocess(base64_or_data_uri=image_b64)
        self._captures_dir.mkdir(parents=True, exist_ok=True)
        filename = f"capture_{int(time.time() * 1000)}_{time.monotonic_ns() % 10000}.jpg"
        candidate = self._captures_dir / filename
        safe_path = self._path_guard.validate_path(candidate, must_exist=False)
        safe_path.write_bytes(preprocessed.jpeg_bytes)

        return self._repo.create_record(
            filename=safe_path.name,
            storage_path=str(safe_path),
            url=f"{self._url_prefix}/{safe_path.name}",
            width=preprocessed.width,
            height=preprocessed.height,
            session_id=session_id,
            device_id=device_id,
        )

    def list_recent(self, limit: int = 30, device_id: str | None = None) -> list[CapturedFrameRecord]:
        return self._repo.list_recent(limit=limit, device_id=device_id)

    def delete_capture(self, capture_id: int) -> bool:
        return self._repo.delete_record(capture_id=capture_id)
