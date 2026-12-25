from __future__ import annotations

import os
from pathlib import Path
from typing import Any

import yaml
from dotenv import load_dotenv
from pydantic import BaseModel, Field

PROJECT_ROOT = Path(__file__).resolve().parent.parent


class ServerSettings(BaseModel):
    host: str = "127.0.0.1"
    port: int = 8000
    ws_path: str = "/ws/live-hud"


class PluginSelectionSettings(BaseModel):
    brain_llm: str = "ollama"
    wake_word: str = "local_phrase"
    stt: str = "faster_whisper"
    tts: str = "edge_dispatcher"
    rag: str = "multimodal_vault"
    memory: str = "explicit_sqlite"


class OllamaSettings(BaseModel):
    base_url: str = "http://127.0.0.1:11434"
    models_dir: str = r"D:\OllamaModels"
    vision_model: str = "qwen3.5:4b"
    text_model: str = "qwen3.5:4b"
    think: bool = False
    num_predict: int = 220
    temperature: float = 0.2
    keep_alive: str = "2m"
    timeout_sec: float = 45.0


class VoiceSettings(BaseModel):
    wake_phrase: str = "hey spatial"
    local_commands: dict[str, list[str]] = Field(
        default_factory=lambda: {
            "sleep": ["sleep", "go to sleep"],
            "stop_speaking": ["stop speaking", "stop talking", "be quiet", "mute"],
            "close_box": ["close box", "hide box", "dismiss"],
            "cancel": ["cancel", "abort"],
        }
    )
    active_listen_sec: float = 10.0
    stt_model_size: str = "tiny"
    stt_device: str = "cpu"
    stt_compute_type: str = "int8"
    stt_language: str = "en"
    voice_auto_send_sec: float = 5.0
    tts_max_chars: int = 1500
    sample_rate: int = 16000


class CameraSettings(BaseModel):
    max_image_px: int = 480
    max_upload_bytes: int = 5_242_880
    jpeg_quality: int = 82


class PathsSettings(BaseModel):
    vault_dir: str = "rag_system/vault"
    data_dir: str = "data"
    captures_dir: str = "data/captures"
    memory_db_path: str = "data/spatialos_memory.db"


class AgentSettings(BaseModel):
    max_tool_hops: int = 3
    web_max_results: int = 4
    web_fetch_max_bytes: int = 65536
    web_timeout_sec: float = 10.0


class DatabaseSettings(BaseModel):
    backend: str = "postgresql"
    host: str = "127.0.0.1"
    port: int = 5432
    user: str = "postgres"
    password: str = Field(default="", repr=False)
    database: str = "spatialos_ai"
    url: str = Field(default="", repr=False)
    pool_size: int = 5
    auto_create_schema: bool = True


class AppSettings(BaseModel):
    project_root: Path = Field(default=PROJECT_ROOT)
    server: ServerSettings = Field(default_factory=ServerSettings)
    plugins: PluginSelectionSettings = Field(default_factory=PluginSelectionSettings)
    ollama: OllamaSettings = Field(default_factory=OllamaSettings)
    voice: VoiceSettings = Field(default_factory=VoiceSettings)
    camera: CameraSettings = Field(default_factory=CameraSettings)
    paths: PathsSettings = Field(default_factory=PathsSettings)
    agent: AgentSettings = Field(default_factory=AgentSettings)
    database: DatabaseSettings = Field(default_factory=DatabaseSettings)

    def resolve_path(self, raw_path: str | Path) -> Path:
        p = Path(raw_path)
        if p.is_absolute():
            return p.resolve()
        return (self.project_root / p).resolve()

    def resolve_vault_dir(self) -> Path:
        return self.resolve_path(self.paths.vault_dir)

    def resolve_data_dir(self) -> Path:
        return self.resolve_path(self.paths.data_dir)

    def resolve_captures_dir(self) -> Path:
        return self.resolve_path(self.paths.captures_dir)

    def resolve_memory_db_path(self) -> Path:
        return self.resolve_path(self.paths.memory_db_path)


class SettingsLoader:
    """Loads configuration from YAML and merges environment / .env overrides."""

    @classmethod
    def load(
        cls,
        config_path: Path | None = None,
        env_path: Path | None = None,
    ) -> AppSettings:
        resolved_config = (
            Path(config_path) if config_path is not None else PROJECT_ROOT / "config" / "settings.yaml"
        )

        if env_path is not None:
            if Path(env_path).exists():
                load_dotenv(dotenv_path=env_path, override=False)
        else:
            for candidate_env in (PROJECT_ROOT / ".env", PROJECT_ROOT / "config" / ".env"):
                if candidate_env.exists():
                    load_dotenv(dotenv_path=candidate_env, override=False)
                    break

        raw_data: dict[str, Any] = {}
        if resolved_config.exists():
            loaded = yaml.safe_load(resolved_config.read_text(encoding="utf-8"))
            if isinstance(loaded, dict):
                raw_data = loaded

        cls._apply_env_overrides(raw_data)
        raw_data.setdefault("project_root", PROJECT_ROOT)
        settings = AppSettings.model_validate(raw_data)
        os.environ.setdefault("OLLAMA_MODELS", settings.ollama.models_dir)
        return settings

    @staticmethod
    def _apply_env_overrides(data: dict[str, Any]) -> None:
        env_map: list[tuple[str, str, str, Any]] = [
            ("SPATIALOS_HOST", "server", "host", str),
            ("SPATIALOS_PORT", "server", "port", int),
            ("SPATIALOS_WS_PATH", "server", "ws_path", str),
            ("SPATIALOS_BRAIN_LLM_PLUGIN", "plugins", "brain_llm", str),
            ("SPATIALOS_WAKE_WORD_PLUGIN", "plugins", "wake_word", str),
            ("SPATIALOS_STT_PLUGIN", "plugins", "stt", str),
            ("SPATIALOS_TTS_PLUGIN", "plugins", "tts", str),
            ("SPATIALOS_RAG_PLUGIN", "plugins", "rag", str),
            ("SPATIALOS_MEMORY_PLUGIN", "plugins", "memory", str),
            ("OLLAMA_BASE_URL", "ollama", "base_url", str),
            ("OLLAMA_MODELS", "ollama", "models_dir", str),
            ("OLLAMA_VISION_MODEL", "ollama", "vision_model", str),
            ("OLLAMA_TEXT_MODEL", "ollama", "text_model", str),
            ("SPATIALOS_ACTIVE_LISTEN_SEC", "voice", "active_listen_sec", float),
            ("SPATIALOS_STT_MODEL_SIZE", "voice", "stt_model_size", str),
            ("SPATIALOS_MAX_IMAGE_PX", "camera", "max_image_px", int),
            ("SPATIALOS_VAULT_DIR", "paths", "vault_dir", str),
            ("SPATIALOS_DATA_DIR", "paths", "data_dir", str),
            ("SPATIALOS_CAPTURES_DIR", "paths", "captures_dir", str),
            ("SPATIALOS_MEMORY_DB", "paths", "memory_db_path", str),
            ("SPATIALOS_MAX_TOOL_HOPS", "agent", "max_tool_hops", int),
            ("SPATIALOS_DB_BACKEND", "database", "backend", str),
            ("PGHOST", "database", "host", str),
            ("PGPORT", "database", "port", int),
            ("PGUSER", "database", "user", str),
            ("PGPASSWORD", "database", "password", str),
            ("PGDATABASE", "database", "database", str),
            ("SPATIALOS_DATABASE_URL", "database", "url", str),
        ]
        for env_key, section, field, caster in env_map:
            val = os.environ.get(env_key)
            if val is not None and val != "":
                sec_dict = data.setdefault(section, {})
                if isinstance(sec_dict, dict):
                    sec_dict[field] = caster(val)
