from __future__ import annotations

import asyncio
import base64
import binascii
import inspect
import json
import logging
import re
from typing import Any

from fastapi import WebSocket, WebSocketDisconnect
from starlette.websockets import WebSocketState

from domain.contracts import CommandDecision
from plugin_registry.loader import PluginContainer
from schemas.hud_schemas import HudStateEvent
from schemas.perception_schemas import AssistantQueryRequest, AudioChunkEvent
from schemas.runtime_state import AssistantState, LocalCommand

logger = logging.getLogger(__name__)

MAX_PCM_BUFFER_BYTES = 960_000

_VISUAL_FOLLOWUP_RE = re.compile(
    r"\b(look|looking|see|seeing|read|reading|clear|clearer|closer|zoom|focus|image|photo|picture|pic|screen|code|text|front|again|show)\b",
    re.IGNORECASE,
)


class LiveHudWebSocketManager:
    """Thin full-duplex WebSocket transport delegating all logic to Tier-3 services."""

    def __init__(self, container: PluginContainer) -> None:
        self._container = container
        self._connections: set[WebSocket] = set()
        self._connections_lock = asyncio.Lock()
        self._install_state_hook()

    def _install_state_hook(self) -> None:
        sm = self._container.state_machine
        previous_cb = getattr(sm, "_on_state_change", None)
        if getattr(previous_cb, "_is_live_hud_hook", False):
            return

        async def _hooked_state_change(event: HudStateEvent) -> None:
            if previous_cb is not None:
                res = previous_cb(event)
                if inspect.isawaitable(res):
                    await res
            await self.broadcast_event(event)

        setattr(_hooked_state_change, "_is_live_hud_hook", True)
        setattr(sm, "_on_state_change", _hooked_state_change)

    async def broadcast_event(self, event: HudStateEvent) -> None:
        async with self._connections_lock:
            targets = list(self._connections)
        if not targets:
            return

        payload = event.model_dump(mode="json")
        stale: list[WebSocket] = []
        for ws in targets:
            try:
                await ws.send_json(payload)
            except Exception:
                stale.append(ws)

        if stale:
            async with self._connections_lock:
                for ws in stale:
                    self._connections.discard(ws)

    @staticmethod
    async def _send_event(websocket: WebSocket, event: HudStateEvent) -> None:
        if websocket.application_state != WebSocketState.CONNECTED:
            return
        await websocket.send_json(event.model_dump(mode="json"))

    def _server_config_payload(self) -> dict[str, Any]:
        s = self._container.settings
        return {
            "config": {
                "max_image_px": int(s.camera.max_image_px),
                "active_listen_sec": float(s.voice.active_listen_sec),
                "voice_auto_send_sec": float(s.voice.voice_auto_send_sec),
                "vision_model": s.ollama.vision_model,
            }
        }

    async def handle_connection(self, websocket: WebSocket) -> None:
        await websocket.accept()
        async with self._connections_lock:
            self._connections.add(websocket)

        sm = self._container.state_machine
        pcm_buffer = bytearray()
        device_id = (websocket.query_params.get("device_id") or "default").strip() or "default"
        session_state: dict[str, Any] = {
            "device_id": device_id,
            "cached_image_b64": None,
            "archived_anchors": [],
        }

        try:
            await self._send_event(
                websocket,
                HudStateEvent(
                    type="state_update",
                    state=sm.state,
                    show_box=sm.show_box,
                    remaining_sec=sm.remaining_sec,
                    total_sec=(
                        self._container.settings.voice.active_listen_sec
                        if sm.state == AssistantState.FOLLOWUP
                        else 0.0
                    ),
                    status_text="Connected",
                    payload=self._server_config_payload(),
                ),
            )

            while True:
                message = await websocket.receive()
                msg_type = message.get("type")
                if msg_type == "websocket.disconnect":
                    break

                raw_bytes = message.get("bytes")
                if raw_bytes is not None:
                    await self._append_pcm(websocket, pcm_buffer, bytes(raw_bytes))
                    continue

                raw_text = message.get("text")
                if raw_text is None:
                    continue

                try:
                    data = json.loads(raw_text)
                except json.JSONDecodeError:
                    await self._send_event(
                        websocket,
                        HudStateEvent(
                            type="error",
                            state=sm.state,
                            show_box=sm.show_box,
                            status_text="Invalid JSON message",
                            payload={"error": "Malformed JSON frame."},
                        ),
                    )
                    continue

                if isinstance(data, dict):
                    await self._dispatch_json(
                        websocket=websocket,
                        data=data,
                        pcm_buffer=pcm_buffer,
                        session_state=session_state,
                    )

        except WebSocketDisconnect:
            pass
        except Exception as exc:
            logger.exception("WebSocket session error: %s", exc)
        finally:
            async with self._connections_lock:
                self._connections.discard(websocket)

    async def _append_pcm(
        self,
        websocket: WebSocket,
        pcm_buffer: bytearray,
        chunk: bytes,
    ) -> None:
        if not chunk:
            return

        if len(chunk) > MAX_PCM_BUFFER_BYTES:
            pcm_buffer[:] = chunk[-MAX_PCM_BUFFER_BYTES:]
            sm = self._container.state_machine
            await self._send_event(
                websocket,
                HudStateEvent(
                    type="error",
                    state=sm.state,
                    show_box=sm.show_box,
                    status_text="Audio chunk truncated",
                    payload={"error": "PCM audio buffer exceeded 30-second cap and was trimmed."},
                ),
            )
            return

        pcm_buffer.extend(chunk)
        if len(pcm_buffer) > MAX_PCM_BUFFER_BYTES:
            excess = len(pcm_buffer) - MAX_PCM_BUFFER_BYTES
            del pcm_buffer[:excess]

    async def _dispatch_json(
        self,
        *,
        websocket: WebSocket,
        data: dict[str, Any],
        pcm_buffer: bytearray,
        session_state: dict[str, Any],
    ) -> None:
        sm = self._container.state_machine
        msg_kind = str(data.get("type") or "").strip().lower()

        if msg_kind == "ping":
            await self._send_event(
                websocket,
                HudStateEvent(
                    type="pong",
                    state=sm.state,
                    show_box=sm.show_box,
                    remaining_sec=sm.remaining_sec,
                    status_text="pong",
                ),
            )
            return

        if msg_kind == "session_config":
            raw_dev = str(data.get("device_id") or "").strip()
            if raw_dev:
                session_state["device_id"] = raw_dev
            return

        if msg_kind == "capture_anchor":
            raw_img = data.get("image_b64")
            if isinstance(raw_img, str) and raw_img.strip():
                session_state["cached_image_b64"] = raw_img.strip()
            await sm.on_ui_command(
                "anchor_locked",
                payload={"has_anchor": bool(session_state["cached_image_b64"])},
                status_text="View captured",
                show_box=True,
            )
            if sm.state == AssistantState.SLEEPING:
                await sm.on_tap_or_wake()
            return

        if msg_kind == "new_chat":
            await self._execute_ui_command(
                websocket=websocket,
                decision=CommandDecision(handled=True, command=LocalCommand.NEW_CHAT, ui_action="new_chat"),
                save_image_b64=None,
                session_state=session_state,
            )
            await sm.on_tap_or_wake()
            return

        if msg_kind == "tap":
            raw_img = data.get("image_b64")
            if (not session_state["cached_image_b64"] or bool(data.get("force_capture"))) and isinstance(raw_img, str) and raw_img.strip():
                session_state["cached_image_b64"] = raw_img.strip()
            await sm.on_tap_or_wake()
            return

        if msg_kind == "audio_chunk":
            pcm_b64 = data.get("pcm_b64")
            if isinstance(pcm_b64, str) and pcm_b64:
                try:
                    decoded = base64.b64decode(pcm_b64, validate=False)
                except (binascii.Error, ValueError):
                    await self._send_event(
                        websocket,
                        HudStateEvent(
                            type="error",
                            state=sm.state,
                            show_box=sm.show_box,
                            status_text="Invalid audio chunk",
                            payload={"error": "Malformed base64 PCM audio_chunk."},
                        ),
                    )
                    return
                await self._append_pcm(websocket, pcm_buffer, decoded)
            return

        if msg_kind == "audio_commit":
            pcm_bytes = bytes(pcm_buffer)
            pcm_buffer.clear()
            raw_img = data.get("image_b64")
            frame_b64 = raw_img.strip() if isinstance(raw_img, str) and raw_img.strip() else None
            if frame_b64:
                session_state["cached_image_b64"] = frame_b64
            await self._handle_audio_commit(
                websocket=websocket,
                pcm_bytes=pcm_bytes,
                raw_frame_b64=frame_b64,
                is_followup=bool(data.get("is_followup", False)),
                transcribe_only=bool(data.get("transcribe_only", False)),
                manual_trigger=bool(data.get("manual_trigger", False)),
                session_state=session_state,
            )
            return

        if msg_kind == "text_query":
            query_text = str(data.get("query_text") or "").strip()
            is_followup = bool(data.get("is_followup", False))
            raw_img = data.get("image_b64")
            save_frame_b64 = raw_img.strip() if isinstance(raw_img, str) and raw_img.strip() else None
            await self._handle_text_query(
                websocket=websocket,
                query_text=query_text,
                save_frame_b64=save_frame_b64,
                is_followup=is_followup,
                session_state=session_state,
            )
            return

        if msg_kind == "tts_done":
            await sm.on_tts_finished()
            return

        if msg_kind == "local_command":
            raw_cmd = str(data.get("command") or "").strip().lower()
            decision = self._container.command_router.route(raw_cmd.replace("_", " "))
            if not decision.handled:
                await self._send_event(
                    websocket,
                    HudStateEvent(
                        type="error",
                        state=sm.state,
                        show_box=sm.show_box,
                        status_text="Unknown command",
                        payload={"error": f"Unknown local_command '{raw_cmd}'."},
                    ),
                )
                return

            raw_img = data.get("image_b64")
            save_img = raw_img.strip() if isinstance(raw_img, str) and raw_img.strip() else None
            if self._container.command_router.is_state_command(decision.command):
                await sm.on_local_command(decision.command)
                return
            await self._execute_ui_command(
                websocket=websocket,
                decision=decision,
                save_image_b64=save_img or session_state["cached_image_b64"],
                session_state=session_state,
            )

    async def _execute_ui_command(
        self,
        *,
        websocket: WebSocket,
        decision: CommandDecision,
        save_image_b64: str | None,
        session_state: dict[str, Any],
    ) -> None:
        sm = self._container.state_machine
        device_id = str(session_state["device_id"])
        cmd = decision.command

        if cmd == LocalCommand.NEW_CHAT:
            self._container.session_service.start_new_chat(device_id=device_id)
            session_state["archived_anchors"].append(session_state["cached_image_b64"])
            if len(session_state["archived_anchors"]) > 10:
                del session_state["archived_anchors"][:-10]
            session_state["cached_image_b64"] = None
            await sm.on_ui_command("new_chat", status_text="New chat ready", show_box=True)
            return

        if cmd == LocalCommand.PREV_CHAT:
            restored = self._container.session_service.restore_previous_chat(device_id=device_id)
            if restored is None:
                await sm.on_ui_command(
                    "restore_chat",
                    payload={"messages": [], "empty": True},
                    status_text="No previous chat",
                    show_box=True,
                )
                return
            _sess, msg_rows = restored
            restored_anchor = (
                session_state["archived_anchors"].pop()
                if session_state["archived_anchors"]
                else None
            )
            session_state["cached_image_b64"] = restored_anchor
            await sm.on_ui_command(
                "restore_chat",
                payload={
                    "messages": [{"role": m.role, "text": m.content} for m in msg_rows],
                    "image_b64": restored_anchor or "",
                },
                status_text="Previous chat restored",
                show_box=True,
            )
            return

        if cmd == LocalCommand.CAPTURE_AND_SAVE:
            frame = save_image_b64 or session_state["cached_image_b64"]
            if not frame:
                await self._send_event(
                    websocket,
                    HudStateEvent(
                        type="error",
                        state=sm.state,
                        show_box=sm.show_box,
                        status_text="No frame to save",
                        payload={"error": "No camera frame available to capture and save."},
                    ),
                )
                return
            try:
                active_sess = self._container.session_service.get_active_session(device_id=device_id)
                record = self._container.capture_service.save_capture(
                    image_b64=frame,
                    device_id=device_id,
                    session_id=active_sess.id,
                )
                await sm.on_ui_command(
                    "capture_saved",
                    payload={
                        "filename": record.filename,
                        "url": record.url,
                        "path": record.storage_path,
                        "width": record.width,
                        "height": record.height,
                    },
                    status_text=f"Saved {record.filename}",
                    show_box=True,
                )
            except Exception as exc:
                await self._send_event(
                    websocket,
                    HudStateEvent(
                        type="error",
                        state=sm.state,
                        show_box=sm.show_box,
                        status_text="Save failed",
                        payload={"error": str(exc)},
                    ),
                )
            return

        show_box = cmd not in {LocalCommand.HIDE_CHAT, LocalCommand.HIDE_MEDIA}
        await sm.on_ui_command(
            decision.ui_action or cmd.value,
            payload=dict(decision.payload),
            status_text="Done" if cmd in {LocalCommand.OPEN_CHAT, LocalCommand.OPEN_MEDIA} else "",
            show_box=show_box,
        )

    async def _handle_audio_commit(
        self,
        *,
        websocket: WebSocket,
        pcm_bytes: bytes,
        raw_frame_b64: str | None,
        is_followup: bool,
        transcribe_only: bool,
        manual_trigger: bool,
        session_state: dict[str, Any],
    ) -> None:
        sm = self._container.state_machine
        was_sleeping = sm.state == AssistantState.SLEEPING
        if not pcm_bytes:
            return

        audio_event = AudioChunkEvent(
            pcm_bytes=pcm_bytes,
            sample_rate=self._container.settings.voice.sample_rate,
        )
        try:
            transcript = (
                await asyncio.to_thread(self._container.stt.transcribe, audio_event) or ""
            ).strip()
        except Exception as exc:
            if not was_sleeping:
                await sm.on_error(str(exc) or "Speech transcription failed.")
            return

        if not transcript:
            return

        decision = self._container.command_router.route(transcript)

        if was_sleeping and not manual_trigger:
            if decision.command == LocalCommand.WAKE:
                await sm.on_tap_or_wake()
                if not decision.stripped_text:
                    return
                if transcribe_only:
                    await self._send_transcript_preview(websocket, decision.stripped_text, False)
                    return
                await self._emit_transcript(websocket, decision.stripped_text)
                await self._execute_query(
                    websocket=websocket,
                    query_text=decision.stripped_text,
                    image_b64=session_state["cached_image_b64"],
                    is_followup=False,
                    trigger="wake_word",
                    session_state=session_state,
                )
                return

            if self._container.command_router.is_state_command(decision.command):
                await sm.on_local_command(decision.command)
            return

        if self._container.command_router.is_state_command(decision.command):
            await sm.on_local_command(decision.command)
            return

        if decision.handled and self._container.command_router.is_ui_command(decision.command):
            await self._execute_ui_command(
                websocket=websocket,
                decision=decision,
                save_image_b64=raw_frame_b64 or session_state["cached_image_b64"],
                session_state=session_state,
            )
            return

        if transcribe_only:
            preview = decision.stripped_text or transcript
            if not preview:
                await sm.on_tap_or_wake()
                return
            await self._send_transcript_preview(websocket, preview, is_followup)
            return

        if decision.command == LocalCommand.WAKE:
            if not decision.stripped_text:
                await sm.on_tap_or_wake()
                return
            query_text = decision.stripped_text
            effective_followup = False
            trigger = "wake_word"
        else:
            query_text = transcript
            wants_visual = bool(is_followup and _VISUAL_FOLLOWUP_RE.search(query_text))
            effective_followup = bool(is_followup and not wants_visual)
            trigger = "followup" if is_followup else "tap"

        await self._emit_transcript(websocket, query_text)
        await self._execute_query(
            websocket=websocket,
            query_text=query_text,
            image_b64=None if effective_followup else session_state["cached_image_b64"],
            is_followup=effective_followup,
            trigger=trigger,
            session_state=session_state,
        )

    async def _send_transcript_preview(
        self,
        websocket: WebSocket,
        text: str,
        is_followup: bool,
    ) -> None:
        sm = self._container.state_machine
        await self._send_event(
            websocket,
            HudStateEvent(
                type="ui_action",
                state=sm.state,
                show_box=True,
                status_text="Confirm voice input",
                payload={
                    "action": "transcript_preview",
                    "text": text,
                    "is_followup": is_followup,
                },
            ),
        )

    async def _emit_transcript(self, websocket: WebSocket, text: str) -> None:
        sm = self._container.state_machine
        await self._send_event(
            websocket,
            HudStateEvent(
                type="transcript",
                state=sm.state,
                show_box=True,
                status_text="Heard you",
                payload={"text": text},
            ),
        )

    async def _handle_text_query(
        self,
        *,
        websocket: WebSocket,
        query_text: str,
        save_frame_b64: str | None,
        is_followup: bool,
        session_state: dict[str, Any],
    ) -> None:
        sm = self._container.state_machine
        if not query_text:
            await self._send_event(
                websocket,
                HudStateEvent(
                    type="error",
                    state=sm.state,
                    show_box=sm.show_box,
                    status_text="Empty query",
                    payload={"error": "Please enter or say a question."},
                ),
            )
            return

        decision = self._container.command_router.route(query_text)
        if self._container.command_router.is_state_command(decision.command):
            await sm.on_local_command(decision.command)
            return

        if decision.handled and self._container.command_router.is_ui_command(decision.command):
            await self._execute_ui_command(
                websocket=websocket,
                decision=decision,
                save_image_b64=save_frame_b64 or session_state["cached_image_b64"],
                session_state=session_state,
            )
            return

        if save_frame_b64:
            session_state["cached_image_b64"] = save_frame_b64

        if decision.command == LocalCommand.WAKE:
            if not decision.stripped_text:
                await sm.on_tap_or_wake()
                return
            await self._execute_query(
                websocket=websocket,
                query_text=decision.stripped_text,
                image_b64=None if is_followup else session_state["cached_image_b64"],
                is_followup=is_followup,
                trigger="wake_word",
                session_state=session_state,
            )
            return

        await self._execute_query(
            websocket=websocket,
            query_text=query_text,
            image_b64=None if is_followup else session_state["cached_image_b64"],
            is_followup=is_followup,
            trigger="followup" if is_followup else "tap",
            session_state=session_state,
        )

    async def _execute_query(
        self,
        *,
        websocket: WebSocket,
        query_text: str,
        image_b64: str | None,
        is_followup: bool,
        trigger: str,
        session_state: dict[str, Any],
    ) -> None:
        sm = self._container.state_machine
        active_listen_sec = self._container.settings.voice.active_listen_sec
        device_id = str(session_state["device_id"])
        await sm.on_query_submitted()
        expected_gen = sm.query_gen

        try:
            history = self._container.session_service.get_prompt_history(
                device_id=device_id, limit=8
            )
            req = AssistantQueryRequest(
                query_text=query_text,
                image_b64=image_b64,
                is_followup=is_followup,
                trigger=trigger,  # type: ignore[arg-type]
                chat_history=history,
            )
            hud_resp = await self._container.agent_runner.run(req)
            has_tts = bool((hud_resp.spoken_text or "").strip())
            next_state = await sm.on_response_ready(
                has_tts=has_tts,
                expected_query_gen=expected_gen,
            )
            if sm.query_gen != expected_gen or next_state == AssistantState.SLEEPING:
                return

            resp_out = hud_resp.model_copy(
                update={
                    "state": next_state,
                    "active_listen_sec": active_listen_sec,
                }
            )
            self._container.session_service.record_turn(
                user_text=query_text,
                assistant_text=resp_out.answer_text or "",
                device_id=device_id,
            )
            await self.broadcast_event(
                HudStateEvent(
                    type="hud_response",
                    state=next_state,
                    show_box=resp_out.show_box,
                    remaining_sec=sm.remaining_sec,
                    total_sec=(
                        active_listen_sec if next_state == AssistantState.FOLLOWUP else 0.0
                    ),
                    status_text="Speaking..." if has_tts else "Listening for follow-up...",
                    payload=resp_out.model_dump(mode="json"),
                )
            )
            if has_tts:
                tts_evt = self._container.tts.build_speak_event(resp_out.spoken_text)
                await self.broadcast_event(
                    HudStateEvent(
                        type="tts_command",
                        state=next_state,
                        show_box=True,
                        remaining_sec=0.0,
                        total_sec=0.0,
                        status_text="Speaking...",
                        payload=tts_evt.model_dump(mode="json"),
                    )
                )
        except Exception as exc:
            logger.exception("WebSocket query execution failed: %s", exc)
            await sm.on_error(
                str(exc) or "Unable to process request.",
                expected_query_gen=expected_gen,
            )
