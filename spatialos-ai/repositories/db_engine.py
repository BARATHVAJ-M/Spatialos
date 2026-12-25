from __future__ import annotations

from contextlib import contextmanager
from pathlib import Path
from typing import Iterator

from sqlalchemy import Engine, create_engine, text
from sqlalchemy.engine import URL
from sqlalchemy.orm import Session, sessionmaker

from config.settings_loader import AppSettings
from repositories.models import Base


class DatabaseManager:
    """Manages SQLAlchemy Engine, session factory, and schema creation cleanly."""

    def __init__(self, engine: Engine) -> None:
        self.engine = engine
        self._session_factory = sessionmaker(
            bind=self.engine,
            autoflush=False,
            expire_on_commit=False,
        )

    @classmethod
    def from_url(cls, url: str | URL, pool_size: int = 5) -> "DatabaseManager":
        url_str = str(url)
        if url_str.startswith("sqlite"):
            engine = create_engine(
                url,
                connect_args={"check_same_thread": False},
                future=True,
            )
        else:
            engine = create_engine(
                url,
                pool_size=max(1, int(pool_size)),
                pool_pre_ping=True,
                future=True,
            )
        return cls(engine=engine)

    @classmethod
    def from_sqlite_path(cls, db_path: Path | str) -> "DatabaseManager":
        resolved = Path(db_path).resolve()
        resolved.parent.mkdir(parents=True, exist_ok=True)
        url = URL.create("sqlite+pysqlite", database=str(resolved))
        return cls.from_url(url)

    @classmethod
    def from_settings(cls, settings: AppSettings) -> "DatabaseManager":
        db_cfg = settings.database
        if db_cfg.url:
            return cls.from_url(db_cfg.url, pool_size=db_cfg.pool_size)

        if db_cfg.backend.lower() == "sqlite":
            return cls.from_sqlite_path(settings.resolve_memory_db_path())

        url = URL.create(
            drivername="postgresql+psycopg",
            username=db_cfg.user,
            password=db_cfg.password or None,
            host=db_cfg.host,
            port=int(db_cfg.port),
            database=db_cfg.database,
        )
        return cls.from_url(url, pool_size=db_cfg.pool_size)

    def init_schema(self) -> None:
        """Creates all ORM tables idempotently."""
        Base.metadata.create_all(self.engine)

    def ping(self) -> bool:
        try:
            with self.engine.connect() as conn:
                conn.execute(text("SELECT 1"))
            return True
        except Exception:
            return False

    @contextmanager
    def session_scope(self) -> Iterator[Session]:
        session = self._session_factory()
        try:
            yield session
            session.commit()
        except Exception:
            session.rollback()
            raise
        finally:
            session.close()

    def dispose(self) -> None:
        self.engine.dispose()


def ensure_postgres_database_exists(settings: AppSettings) -> bool:
    """Creates the target PostgreSQL database if missing. Returns True on success."""
    db_cfg = settings.database
    if db_cfg.backend.lower() != "postgresql":
        return True

    admin_url = URL.create(
        drivername="postgresql+psycopg",
        username=db_cfg.user,
        password=db_cfg.password or None,
        host=db_cfg.host,
        port=int(db_cfg.port),
        database="postgres",
    )
    engine = create_engine(admin_url, isolation_level="AUTOCOMMIT", future=True)
    try:
        with engine.connect() as conn:
            row = conn.execute(
                text("SELECT 1 FROM pg_database WHERE datname = :name"),
                {"name": db_cfg.database},
            ).first()
            if row is None:
                safe_name = "".join(c for c in db_cfg.database if c.isalnum() or c == "_")
                if not safe_name:
                    raise ValueError("Invalid database name.")
                conn.execute(text(f'CREATE DATABASE "{safe_name}"'))
        return True
    finally:
        engine.dispose()
