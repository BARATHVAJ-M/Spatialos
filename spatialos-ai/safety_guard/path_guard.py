from __future__ import annotations

import os
from pathlib import Path
from typing import Sequence


class PathSecurityError(ValueError):
    """Raised when a path violates PathGuard containment or link rules."""


def _is_symlink(path: Path) -> bool:
    try:
        return path.is_symlink()
    except OSError:
        return False


def _is_junction(path: Path) -> bool:
    is_junction_fn = getattr(os.path, "isjunction", None)
    if callable(is_junction_fn):
        try:
            return bool(is_junction_fn(path))
        except OSError:
            return False
    return False


class PathGuard:
    """Restricts file access to resolved allowed roots without symlinks or NTFS junctions."""

    def __init__(self, allowed_roots: Sequence[str | Path]) -> None:
        if not allowed_roots:
            raise ValueError("allowed_roots must contain at least one directory.")
        self._raw_roots = [Path(root) for root in allowed_roots]
        self.allowed_roots = [Path(root).resolve() for root in allowed_roots]
        self._strict_ancestors: set[Path] = set()
        for raw_root, resolved_root in zip(self._raw_roots, self.allowed_roots):
            self._strict_ancestors.update(raw_root.parents)
            self._strict_ancestors.update(resolved_root.parents)

    def validate_path(self, candidate: str | Path, must_exist: bool = False) -> Path:
        if not isinstance(candidate, (str, Path)):
            raise PathSecurityError("Path candidate must be a string or Path.")

        raw_str = str(candidate)
        if not raw_str or not raw_str.strip():
            raise PathSecurityError("Empty path is not allowed.")
        if "\x00" in raw_str:
            raise PathSecurityError("Null byte in path is not allowed.")
        if raw_str.startswith("\\\\") or raw_str.startswith("//"):
            raise PathSecurityError("UNC or network paths are not allowed.")

        candidate_path = Path(raw_str)
        if not candidate_path.is_absolute():
            candidate_path = self.allowed_roots[0] / candidate_path

        for part_path in (candidate_path, *candidate_path.parents):
            if part_path in self._strict_ancestors:
                continue
            if _is_symlink(part_path):
                raise PathSecurityError(f"Symlink path blocked: {part_path}")
            if _is_junction(part_path):
                raise PathSecurityError(f"NTFS junction path blocked: {part_path}")

        resolved = candidate_path.resolve()
        if not any(resolved.is_relative_to(root) for root in self.allowed_roots):
            raise PathSecurityError(
                f"Path '{resolved}' is outside allowed roots: {self.allowed_roots}"
            )

        if must_exist and not resolved.exists():
            raise PathSecurityError(f"Required path does not exist: {resolved}")

        return resolved
