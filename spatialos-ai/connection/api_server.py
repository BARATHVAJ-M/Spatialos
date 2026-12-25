from __future__ import annotations

import base64
import json
import logging
from contextlib import asynccontextmanager
from pathlib import Path
from typing import Any

from fastapi import FastAPI, File, HTTPException, Request, UploadFile, WebSocket
from fastapi.responses import HTMLResponse, JSONResponse
from fastapi.staticfiles import StaticFiles
import httpx
from pydantic import BaseModel, Field, ValidationError

from config.settings_loader import SettingsLoader
from connection.live_websocket import LiveHudWebSocketManager
from plugin_registry.loader import PluginContainer, PluginRegistry
from safety_guard.path_guard import PathSecurityError
from schemas.hud_schemas import HudResponse
from schemas.perception_schemas import AssistantQueryRequest
from schemas.runtime_state import AssistantState, LocalCommand

logger = logging.getLogger(__name__)

_PROJECT_ROOT = Path(__file__).resolve().parent.parent
_UI_HUD_DIR = _PROJECT_ROOT / "ui_hud"
_LAPTOP_UI_DIR = _PROJECT_ROOT / "laptop_ui"
_ALLOWED_RAG_EXTENSIONS = frozenset(
    {".pdf", ".md", ".txt", ".png", ".jpg", ".jpeg", ".gif", ".mp4", ".svg"}
)


class MemoryWriteRequest(BaseModel):
    utterance: str
    explicit_content: str | None = None
    tags: list[str] = Field(default_factory=list)


def create_app(container: PluginContainer | None = None) -> FastAPI:
    if container is None:
        settings = SettingsLoader.load()
        container = PluginRegistry().build_container(settings)

    ws_manager = LiveHudWebSocketManager(container)

    @asynccontextmanager
    async def lifespan(_app: FastAPI):
        try:
            yield
        finally:
            await container.state_machine.shutdown()
            await container.brain_llm.close()
            if container.db_manager is not None:
                container.db_manager.dispose()

    app = FastAPI(title="SpatialOS-AI", version="2.0.0", lifespan=lifespan)
    app.state.container = container
    app.state.ws_manager = ws_manager

    vault_dir = container.settings.resolve_vault_dir()
    captures_dir = container.settings.resolve_captures_dir()
    vault_dir.mkdir(parents=True, exist_ok=True)
    captures_dir.mkdir(parents=True, exist_ok=True)
    _UI_HUD_DIR.mkdir(parents=True, exist_ok=True)
    _LAPTOP_UI_DIR.mkdir(parents=True, exist_ok=True)

    app.mount("/hud", StaticFiles(directory=str(_UI_HUD_DIR)), name="hud")
    app.mount("/laptop-assets", StaticFiles(directory=str(_LAPTOP_UI_DIR)), name="laptop_assets")
    app.mount("/media", StaticFiles(directory=str(vault_dir)), name="media")
    app.mount("/captures", StaticFiles(directory=str(captures_dir)), name="captures")

    def _read_hud_html() -> HTMLResponse:
        index_path = _UI_HUD_DIR / "index.html"
        if not index_path.exists():
            raise HTTPException(status_code=404, detail="HUD index.html not found.")
        return HTMLResponse(content=index_path.read_text(encoding="utf-8"))

    def _read_laptop_html() -> HTMLResponse:
        index_path = _LAPTOP_UI_DIR / "index.html"
        if not index_path.exists():
            raise HTTPException(status_code=404, detail="Laptop UI index.html not found.")
        return HTMLResponse(content=index_path.read_text(encoding="utf-8"))

    @app.get("/", response_class=HTMLResponse)
    async def root_hud() -> HTMLResponse:
        return _read_hud_html()

    @app.get("/spatialos/", response_class=HTMLResponse)
    async def spatialos_hud() -> HTMLResponse:
        return _read_hud_html()

    @app.get("/laptop", response_class=HTMLResponse)
    @app.get("/laptop/", response_class=HTMLResponse)
    async def laptop_hud() -> HTMLResponse:
        return _read_laptop_html()

    @app.get("/health")
    async def health() -> dict[str, Any]:
        ollama_online = False
        if container.settings.plugins.brain_llm == "ollama":
            try:
                async with httpx.AsyncClient(timeout=1.5) as hc:
                    r = await hc.get(f"{container.settings.ollama.base_url.rstrip('/')}/api/tags")
                    ollama_online = r.status_code == 200
            except Exception:
                ollama_online = False

        db_online = bool(container.db_manager.ping()) if container.db_manager else False
        return {
            "status": "ok",
            "state": container.state_machine.state.value,
            "ollama_online": ollama_online,
            "db_online": db_online,
            "db_backend": container.settings.database.backend,
            "vision_model": container.settings.ollama.vision_model,
            "max_image_px": container.settings.camera.max_image_px,
            "active_listen_sec": container.settings.voice.active_listen_sec,
            "plugins": {
                "brain_llm": container.settings.plugins.brain_llm,
                "wake_word": container.settings.plugins.wake_word,
                "stt": container.settings.plugins.stt,
                "tts": container.settings.plugins.tts,
                "rag": container.settings.plugins.rag,
                "memory": container.settings.plugins.memory,
            },
        }

    @app.post("/api/spatial/ask")
    async def spatial_ask(request: Request) -> JSONResponse:
        content_type = request.headers.get("content-type", "").lower()
        max_upload_bytes = int(container.settings.camera.max_upload_bytes)
        device_id = (request.headers.get("X-Device-Id") or "http_default").strip() or "http_default"

        if "multipart/form-data" in content_type:
            form = await request.form()
            query_text = str(form.get("query_text") or "").strip()
            raw_followup = str(form.get("is_followup") or "").strip().lower()
            is_followup = raw_followup in {"1", "true", "yes", "on"}
            raw_trigger = str(form.get("trigger") or "api").strip()
            trigger = (
                raw_trigger
                if raw_trigger in {"tap", "wake_word", "followup", "api"}
                else "api"
            )

            image_b64: str | None = None
            upload = form.get("image")
            if upload is not None and hasattr(upload, "read"):
                img_bytes = await upload.read()  # type: ignore[union-attr]
                if len(img_bytes) > max_upload_bytes:
                    raise HTTPException(
                        status_code=413,
                        detail=f"Uploaded image exceeds {max_upload_bytes} byte limit.",
                    )
                if img_bytes:
                    image_b64 = base64.b64encode(img_bytes).decode("ascii")
            else:
                raw_b64 = form.get("image_b64")
                if isinstance(raw_b64, str) and raw_b64.strip():
                    image_b64 = raw_b64.strip()

            query_req = AssistantQueryRequest(
                query_text=query_text,
                image_b64=image_b64,
                is_followup=is_followup,
                trigger=trigger,  # type: ignore[arg-type]
            )
        else:
            try:
                raw_json = await request.json()
            except (json.JSONDecodeError, ValueError) as exc:
                raise HTTPException(status_code=400, detail="Invalid JSON body.") from exc
            try:
                query_req = AssistantQueryRequest.model_validate(raw_json)
            except ValidationError as exc:
                raise HTTPException(status_code=422, detail=exc.errors()) from exc

        sm = container.state_machine
        active_listen_sec = container.settings.voice.active_listen_sec

        decision = container.command_router.route(query_req.query_text)
        if container.command_router.is_state_command(decision.command):
            next_state = await sm.on_local_command(decision.command)
            resp = HudResponse(
                request_id="local",
                state=next_state,
                answer_text=f"Executed local command: {decision.command.value}.",
                spoken_text="",
                active_listen_sec=active_listen_sec,
                show_box=sm.show_box,
            )
            return JSONResponse(status_code=200, content=resp.model_dump(mode="json"))

        if decision.command == LocalCommand.WAKE:
            if not decision.stripped_text:
                next_state = await sm.on_tap_or_wake()
                return JSONResponse(
                    status_code=200,
                    content=HudResponse(
                        request_id="local",
                        state=next_state,
                        answer_text="Listening...",
                        spoken_text="",
                        active_listen_sec=active_listen_sec,
                        show_box=True,
                    ).model_dump(mode="json"),
                )
            query_req = query_req.model_copy(update={"query_text": decision.stripped_text})

        if decision.command == LocalCommand.NEW_CHAT:
            container.session_service.start_new_chat(device_id=device_id)
            return JSONResponse(
                status_code=200,
                content=HudResponse(
                    request_id="local",
                    state=sm.state,
                    answer_text="Started a new chat.",
                    spoken_text="Started a new chat.",
                    active_listen_sec=active_listen_sec,
                    show_box=True,
                    ui_action="new_chat",
                ).model_dump(mode="json"),
            )

        if not query_req.chat_history:
            persisted_history = container.session_service.get_prompt_history(
                device_id=device_id, limit=8
            )
            if persisted_history:
                query_req = query_req.model_copy(update={"chat_history": persisted_history})

        await sm.on_query_submitted()
        expected_gen = sm.query_gen
        try:
            hud_resp = await container.agent_runner.run(query_req)
            has_tts = bool((hud_resp.spoken_text or "").strip())
            next_state = await sm.on_response_ready(
                has_tts=has_tts,
                expected_query_gen=expected_gen,
            )
            final_resp = hud_resp.model_copy(
                update={
                    "state": next_state,
                    "active_listen_sec": active_listen_sec,
                }
            )
            if sm.query_gen == expected_gen and next_state != AssistantState.SLEEPING:
                container.session_service.record_turn(
                    user_text=query_req.query_text,
                    assistant_text=final_resp.answer_text or "",
                    device_id=device_id,
                )
            return JSONResponse(status_code=200, content=final_resp.model_dump(mode="json"))
        except Exception as exc:
            logger.exception("REST /api/spatial/ask error: %s", exc)
            await sm.on_error(
                str(exc) or "Failed to execute query.",
                expected_query_gen=expected_gen,
            )
            raise HTTPException(
                status_code=500,
                detail=str(exc) or "Failed to execute query.",
            ) from exc

    @app.post("/api/rag/upload")
    async def rag_upload(file: UploadFile = File(...)) -> dict[str, Any]:
        raw_filename = (file.filename or "").strip()
        if not raw_filename or "\x00" in raw_filename:
            raise HTTPException(status_code=400, detail="Invalid filename.")

        normalized_raw = raw_filename.replace("\\", "/")
        if ".." in Path(normalized_raw).parts:
            raise HTTPException(status_code=400, detail="Path traversal is not allowed.")

        safe_name = Path(normalized_raw).name
        if not safe_name or safe_name in {".", ".."} or safe_name.startswith("."):
            raise HTTPException(status_code=400, detail="Invalid filename.")

        ext = Path(safe_name).suffix.lower()
        if ext not in _ALLOWED_RAG_EXTENSIONS:
            raise HTTPException(
                status_code=400,
                detail=f"Unsupported file extension '{ext}'.",
            )

        payload_bytes = await file.read()
        max_upload_bytes = int(container.settings.camera.max_upload_bytes)
        if len(payload_bytes) > max_upload_bytes:
            raise HTTPException(
                status_code=413,
                detail=f"Uploaded file exceeds {max_upload_bytes} byte limit.",
            )

        candidate_dest = vault_dir / safe_name
        try:
            validated_dest = container.path_guard.validate_path(
                candidate_dest, must_exist=False
            )
        except PathSecurityError as exc:
            raise HTTPException(status_code=400, detail=str(exc)) from exc

        validated_dest.write_bytes(payload_bytes)
        indexed_count = container.rag.refresh_index()
        return {"uploaded": safe_name, "indexed_count": indexed_count}

    @app.get("/api/captures")
    async def list_captures(device_id: str | None = None, limit: int = 30) -> dict[str, Any]:
        items = container.capture_service.list_recent(limit=limit, device_id=device_id)
        return {"items": [item.model_dump(mode="json") for item in items]}

    @app.get("/api/chat/sessions")
    async def list_chat_sessions(device_id: str = "default", limit: int = 20) -> dict[str, Any]:
        sessions = container.session_service.list_sessions(device_id=device_id, limit=limit)
        return {"items": [s.model_dump(mode="json") for s in sessions]}

    @app.get("/api/memory")
    async def list_memory() -> dict[str, Any]:
        items = container.memory.list_recent(limit=50)
        return {"items": [item.model_dump(mode="json") for item in items]}

    @app.post("/api/memory")
    async def save_memory(body: MemoryWriteRequest) -> JSONResponse:
        result = container.memory.save_explicit(
            utterance=body.utterance,
            explicit_content=body.explicit_content,
            tags=body.tags,
        )
        status_code = 200 if result.saved else 400
        return JSONResponse(status_code=status_code, content=result.model_dump(mode="json"))

    @app.delete("/api/memory/{item_id}")
    async def delete_memory(item_id: int) -> dict[str, bool]:
        deleted = bool(container.memory.delete_item(item_id))
        return {"deleted": deleted}

    ws_path = container.settings.server.ws_path or "/ws/live-hud"

    @app.websocket(ws_path)
    async def live_hud_ws(websocket: WebSocket) -> None:
        await ws_manager.handle_connection(websocket)

    if ws_path != "/ws/live-hud":
        @app.websocket("/ws/live-hud")
        async def live_hud_ws_default(websocket: WebSocket) -> None:
            await ws_manager.handle_connection(websocket)

    return app
