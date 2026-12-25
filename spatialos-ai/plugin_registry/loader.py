from __future__ import annotations

import importlib
from dataclasses import dataclass
from typing import Any, Callable

from config.settings_loader import AppSettings
from safety_guard.action_policy import ActionPolicy
from safety_guard.network_guard import NetworkGuard
from safety_guard.path_guard import PathGuard
from schemas.plugin_contracts import (
    BrainLLMPlugin,
    FramePreprocessorProtocol,
    MemoryPlugin,
    RAGPlugin,
    STTPlugin,
    TTSPlugin,
    WakeWordPlugin,
)

PluginFactory = Callable[[AppSettings, dict[str, Any]], Any]


@dataclass
class PluginContainer:
    settings: AppSettings
    path_guard: PathGuard
    network_guard: NetworkGuard
    action_policy: ActionPolicy
    frame_preprocessor: FramePreprocessorProtocol
    brain_llm: BrainLLMPlugin
    wake_word: WakeWordPlugin
    stt: STTPlugin
    tts: TTSPlugin
    rag: RAGPlugin
    memory: MemoryPlugin
    agent_runner: Any
    state_machine: Any
    db_manager: Any = None
    command_router: Any = None
    memory_service: Any = None
    session_service: Any = None
    capture_service: Any = None


def _build_default_frame_preprocessor(settings: AppSettings, ctx: dict[str, Any]) -> Any:
    fv_mod = importlib.import_module("camera_handler.frame_validator")
    fp_mod = importlib.import_module("camera_handler.frame_preprocessor")
    validator = fv_mod.FrameValidator(max_bytes=settings.camera.max_upload_bytes)
    return fp_mod.FramePreprocessor(
        max_px=settings.camera.max_image_px,
        jpeg_quality=settings.camera.jpeg_quality,
        validator=validator,
    )


def _build_ollama_brain(settings: AppSettings, ctx: dict[str, Any]) -> Any:
    ml_mod = importlib.import_module("llm_ollama.model_lifecycle")
    oc_mod = importlib.import_module("llm_ollama.ollama_client")
    ob_mod = importlib.import_module("llm_ollama.ollama_brain_plugin")
    lifecycle = ml_mod.ModelLifecycleManager(
        base_url=settings.ollama.base_url,
        models_dir=settings.ollama.models_dir,
        keep_alive=settings.ollama.keep_alive,
    )
    client = oc_mod.OllamaClient(
        base_url=settings.ollama.base_url,
        models_dir=settings.ollama.models_dir,
        timeout_sec=settings.ollama.timeout_sec,
    )
    return ob_mod.OllamaBrainPlugin(
        client=client,
        lifecycle=lifecycle,
        vision_model=settings.ollama.vision_model,
        text_model=settings.ollama.text_model,
        think=settings.ollama.think,
        num_predict=settings.ollama.num_predict,
        temperature=settings.ollama.temperature,
        keep_alive=settings.ollama.keep_alive,
    )


def _build_local_wake_word(settings: AppSettings, ctx: dict[str, Any]) -> Any:
    ww_mod = importlib.import_module("voice_audio.wake_word_plugin")
    return ww_mod.LocalWakeWordPlugin(
        wake_phrase=settings.voice.wake_phrase,
        local_commands=settings.voice.local_commands,
    )


def _build_faster_whisper_stt(settings: AppSettings, ctx: dict[str, Any]) -> Any:
    stt_mod = importlib.import_module("voice_audio.faster_whisper_stt_plugin")
    return stt_mod.FasterWhisperSTTPlugin(
        model_size=settings.voice.stt_model_size,
        device=settings.voice.stt_device,
        compute_type=settings.voice.stt_compute_type,
        language=settings.voice.stt_language,
    )


def _build_edge_tts(settings: AppSettings, ctx: dict[str, Any]) -> Any:
    tts_mod = importlib.import_module("voice_audio.tts_dispatcher")
    return tts_mod.EdgeTTSDispatcher(default_max_chars=settings.voice.tts_max_chars)


def _build_db_manager(settings: AppSettings, ctx: dict[str, Any]) -> Any:
    db_mod = importlib.import_module("repositories.db_engine")
    if settings.database.backend.lower() == "postgresql" and settings.database.auto_create_schema:
        try:
            db_mod.ensure_postgres_database_exists(settings)
        except Exception:
            pass
    db = db_mod.DatabaseManager.from_settings(settings)
    if settings.database.auto_create_schema:
        db.init_schema()
    return db


def _build_multimodal_rag(settings: AppSettings, ctx: dict[str, Any]) -> Any:
    dl_mod = importlib.import_module("rag_system.document_loader")
    mi_mod = importlib.import_module("rag_system.media_indexer")
    mr_mod = importlib.import_module("rag_system.multimodal_rag_plugin")
    repo_mod = importlib.import_module("repositories.rag_document_repository")
    vault_dir = settings.resolve_vault_dir()
    vault_dir.mkdir(parents=True, exist_ok=True)
    doc_loader = dl_mod.VaultDocumentLoader(vault_dir=vault_dir, path_guard=ctx["path_guard"])
    media_indexer = mi_mod.VaultMediaIndexer(vault_dir=vault_dir, path_guard=ctx["path_guard"])
    catalog_repo = repo_mod.SqlRagDocumentRepository(db=ctx["db_manager"])
    plugin = mr_mod.MultimodalRAGPlugin(
        doc_loader=doc_loader,
        media_indexer=media_indexer,
        catalog_repo=catalog_repo,
    )
    plugin.refresh_index()
    return plugin


def _build_explicit_memory(settings: AppSettings, ctx: dict[str, Any]) -> Any:
    sg_mod = importlib.import_module("memory_system.save_intent_guard")
    repo_mod = importlib.import_module("repositories.memory_repository")
    em_mod = importlib.import_module("memory_system.explicit_memory_plugin")
    guard = sg_mod.SaveIntentGuard()
    repo = repo_mod.SqlMemoryRepository(db=ctx["db_manager"])
    return em_mod.ExplicitMemoryPlugin(repository=repo, guard=guard)


def _build_default_state_machine(settings: AppSettings, ctx: dict[str, Any]) -> Any:
    sm_mod = importlib.import_module("voice_audio.listening_state_machine")
    return sm_mod.ListeningStateMachine(active_listen_sec=settings.voice.active_listen_sec)


def _build_default_agent_runner(settings: AppSettings, ctx: dict[str, Any]) -> Any:
    rs_mod = importlib.import_module("tools_and_agents.rag_search_tool")
    cs_mod = importlib.import_module("tools_and_agents.capture_search_tool")
    ws_mod = importlib.import_module("tools_and_agents.web_search_tool")
    mt_mod = importlib.import_module("tools_and_agents.memory_tool")
    ar_mod = importlib.import_module("tools_and_agents.agent_runner")

    tools = {
        "rag_search": rs_mod.RagSearchTool(rag_plugin=ctx["rag"]),
        "capture_search": cs_mod.CaptureSearchTool(capture_service=ctx["capture_service"]),
        "web_search": ws_mod.WebSearchTool(
            network_guard=ctx["network_guard"],
            max_results=settings.agent.web_max_results,
            max_fetch_bytes=settings.agent.web_fetch_max_bytes,
            timeout_sec=settings.agent.web_timeout_sec,
        ),
        "memory_recall": mt_mod.MemoryTool(memory_plugin=ctx["memory"]),
    }
    return ar_mod.AgentRunner(
        brain_llm=ctx["brain_llm"],
        action_policy=ctx["action_policy"],
        tools=tools,
        memory_plugin=ctx["memory"],
        rag_plugin=ctx["rag"],
        tts_plugin=ctx["tts"],
        frame_preprocessor=ctx["frame_preprocessor"],
        capture_service=ctx["capture_service"],
        max_tool_hops=settings.agent.max_tool_hops,
    )


class PluginRegistry:
    """Lazy-loading plugin registry that wires PluginContainer from AppSettings."""

    def __init__(self) -> None:
        self._factories: dict[str, dict[str, PluginFactory]] = {
            "db_manager": {"default": _build_db_manager},
            "frame_preprocessor": {"default": _build_default_frame_preprocessor},
            "brain_llm": {"ollama": _build_ollama_brain},
            "wake_word": {"local_phrase": _build_local_wake_word},
            "stt": {"faster_whisper": _build_faster_whisper_stt},
            "tts": {"edge_dispatcher": _build_edge_tts},
            "rag": {"multimodal_vault": _build_multimodal_rag},
            "memory": {"explicit_sqlite": _build_explicit_memory},
            "state_machine": {"default": _build_default_state_machine},
            "agent_runner": {"default": _build_default_agent_runner},
        }

    def register(self, category: str, plugin_id: str, factory: PluginFactory) -> None:
        if not category or not plugin_id:
            raise ValueError("Both category and plugin_id must be non-empty.")
        self._factories.setdefault(category, {})[plugin_id] = factory

    def _resolve(
        self,
        category: str,
        plugin_id: str,
        settings: AppSettings,
        ctx: dict[str, Any],
        overrides: dict[str, Any],
    ) -> Any:
        if category in overrides:
            return overrides[category]
        category_map = self._factories.get(category)
        if not category_map or plugin_id not in category_map:
            raise ValueError(f"Unknown plugin '{plugin_id}' for category '{category}'.")
        return category_map[plugin_id](settings, ctx)

    def build_container(
        self,
        settings: AppSettings,
        overrides: dict[str, Any] | None = None,
    ) -> PluginContainer:
        ov = dict(overrides) if overrides else {}

        vault_dir = settings.resolve_vault_dir()
        data_dir = settings.resolve_data_dir()
        vault_dir.mkdir(parents=True, exist_ok=True)
        data_dir.mkdir(parents=True, exist_ok=True)

        path_guard = (
            ov["path_guard"]
            if "path_guard" in ov
            else PathGuard(allowed_roots=[vault_dir, data_dir])
        )
        network_guard = ov["network_guard"] if "network_guard" in ov else NetworkGuard()
        action_policy = (
            ov["action_policy"]
            if "action_policy" in ov
            else ActionPolicy(max_tool_hops=settings.agent.max_tool_hops)
        )

        ctx: dict[str, Any] = {
            "path_guard": path_guard,
            "network_guard": network_guard,
            "action_policy": action_policy,
        }

        ctx["db_manager"] = self._resolve("db_manager", "default", settings, ctx, ov)
        ctx["frame_preprocessor"] = self._resolve(
            "frame_preprocessor", "default", settings, ctx, ov
        )
        ctx["brain_llm"] = self._resolve(
            "brain_llm", settings.plugins.brain_llm, settings, ctx, ov
        )
        ctx["wake_word"] = self._resolve(
            "wake_word", settings.plugins.wake_word, settings, ctx, ov
        )
        ctx["stt"] = self._resolve("stt", settings.plugins.stt, settings, ctx, ov)
        ctx["tts"] = self._resolve("tts", settings.plugins.tts, settings, ctx, ov)
        ctx["rag"] = self._resolve("rag", settings.plugins.rag, settings, ctx, ov)
        ctx["memory"] = self._resolve("memory", settings.plugins.memory, settings, ctx, ov)
        svc_cmd = importlib.import_module("services.command_router")
        svc_mem = importlib.import_module("services.memory_service")
        svc_sess = importlib.import_module("services.session_service")
        svc_cap = importlib.import_module("services.capture_service")
        repo_chat = importlib.import_module("repositories.chat_repository")
        repo_cap = importlib.import_module("repositories.capture_repository")

        capture_service = ov.get("capture_service") or svc_cap.CaptureService(
            captures_dir=settings.resolve_captures_dir(),
            path_guard=path_guard,
            frame_preprocessor=ctx["frame_preprocessor"],
            repository=repo_cap.SqlCaptureRepository(db=ctx["db_manager"]),
        )
        ctx["capture_service"] = capture_service

        ctx["state_machine"] = self._resolve("state_machine", "default", settings, ctx, ov)
        ctx["agent_runner"] = self._resolve("agent_runner", "default", settings, ctx, ov)

        command_router = ov.get("command_router") or svc_cmd.CommandRouter(wake_word=ctx["wake_word"])
        memory_service = ov.get("memory_service") or svc_mem.MemoryService(plugin=ctx["memory"])
        session_service = ov.get("session_service") or svc_sess.SessionService(
            repository=repo_chat.SqlChatRepository(db=ctx["db_manager"])
        )

        return PluginContainer(
            settings=settings,
            path_guard=path_guard,
            network_guard=network_guard,
            action_policy=action_policy,
            frame_preprocessor=ctx["frame_preprocessor"],
            brain_llm=ctx["brain_llm"],
            wake_word=ctx["wake_word"],
            stt=ctx["stt"],
            tts=ctx["tts"],
            rag=ctx["rag"],
            memory=ctx["memory"],
            agent_runner=ctx["agent_runner"],
            state_machine=ctx["state_machine"],
            db_manager=ctx["db_manager"],
            command_router=command_router,
            memory_service=memory_service,
            session_service=session_service,
            capture_service=capture_service,
        )
