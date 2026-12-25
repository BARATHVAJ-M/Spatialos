from __future__ import annotations

import argparse
import logging
import sys
from pathlib import Path
from typing import Any

from fastapi import FastAPI

SPATIALOS_ROOT = Path(__file__).resolve().parent
if str(SPATIALOS_ROOT) not in sys.path:
    sys.path.insert(0, str(SPATIALOS_ROOT))

from config.settings_loader import AppSettings, SettingsLoader  # noqa: E402
from connection.api_server import create_app  # noqa: E402
from plugin_registry.loader import PluginContainer, PluginRegistry  # noqa: E402
from repositories.db_engine import (  # noqa: E402
    DatabaseManager,
    ensure_postgres_database_exists,
)

logger = logging.getLogger(__name__)


class SpatialOSBootstrap:
    """Single authoritative composition root with explicit startup ordering."""

    @staticmethod
    def build_container(
        settings: AppSettings | None = None,
        overrides: dict[str, Any] | None = None,
    ) -> PluginContainer:
        # Step 1: Load & validate hierarchical configuration + .env secrets
        resolved_settings = settings or SettingsLoader.load()

        # Step 2: Ensure filesystem roots exist before PathGuard locks them
        resolved_settings.resolve_vault_dir().mkdir(parents=True, exist_ok=True)
        resolved_settings.resolve_data_dir().mkdir(parents=True, exist_ok=True)
        resolved_settings.resolve_captures_dir().mkdir(parents=True, exist_ok=True)

        # Step 3..6: Safety Guards -> Database & Schema -> Repositories -> Adapters -> Services
        registry = PluginRegistry()
        container = registry.build_container(resolved_settings, overrides=overrides)
        logger.info(
            "SpatialOS-AI bootstrapped cleanly (db_backend=%s, vision_model=%s)",
            resolved_settings.database.backend,
            resolved_settings.ollama.vision_model,
        )
        return container

    @staticmethod
    def init_database(settings: AppSettings | None = None) -> DatabaseManager:
        resolved = settings or SettingsLoader.load()
        if resolved.database.backend.lower() == "postgresql":
            ensure_postgres_database_exists(resolved)
        db = DatabaseManager.from_settings(resolved)
        db.init_schema()
        return db

    @classmethod
    def create_asgi_app(
        cls,
        settings: AppSettings | None = None,
        overrides: dict[str, Any] | None = None,
    ) -> FastAPI:
        container = cls.build_container(settings=settings, overrides=overrides)
        return create_app(container=container)


def bootstrap_application(
    settings: AppSettings | None = None,
    overrides: dict[str, Any] | None = None,
) -> FastAPI:
    """Entry point used by main.py / ASGI servers."""
    return SpatialOSBootstrap.create_asgi_app(settings=settings, overrides=overrides)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="SpatialOS-AI Bootstrap Utility")
    parser.add_argument(
        "--init-db",
        action="store_true",
        help="Ensure target PostgreSQL database exists and create all tables.",
    )
    args = parser.parse_args()
    if args.init_db:
        db = SpatialOSBootstrap.init_database()
        print("Schema initialized cleanly:", db.engine.url.render_as_string(hide_password=True))
    else:
        _ = bootstrap_application()
        print("SpatialOS-AI container and ASGI app verified.")
