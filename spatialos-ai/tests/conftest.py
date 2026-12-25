from __future__ import annotations

import sys
from pathlib import Path

import pytest

SPATIALOS_ROOT = Path(__file__).resolve().parent.parent
if str(SPATIALOS_ROOT) not in sys.path:
    sys.path.insert(0, str(SPATIALOS_ROOT))

from config.settings_loader import AppSettings, SettingsLoader  # noqa: E402


@pytest.fixture()
def tmp_workspace_dirs(tmp_path: Path) -> tuple[Path, Path]:
    vault_dir = tmp_path / "vault"
    data_dir = tmp_path / "data"
    vault_dir.mkdir(parents=True, exist_ok=True)
    data_dir.mkdir(parents=True, exist_ok=True)
    return vault_dir, data_dir


@pytest.fixture()
def test_settings(tmp_path: Path, tmp_workspace_dirs: tuple[Path, Path]) -> AppSettings:
    vault_dir, data_dir = tmp_workspace_dirs
    settings = SettingsLoader.load()
    return settings.model_copy(
        update={
            "project_root": tmp_path,
            "paths": settings.paths.model_copy(
                update={
                    "vault_dir": str(vault_dir),
                    "data_dir": str(data_dir),
                    "captures_dir": str(data_dir / "captures"),
                    "memory_db_path": str(data_dir / "spatialos_memory.db"),
                }
            ),
            "database": settings.database.model_copy(
                update={
                    "backend": "sqlite",
                    "url": "",
                    "auto_create_schema": True,
                }
            ),
        }
    )
