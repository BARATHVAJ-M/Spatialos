from __future__ import annotations

import base64
import io
import time
from pathlib import Path
from typing import Any

import pytest
from fastapi.testclient import TestClient
from PIL import Image

from config.settings_loader import AppSettings
from connection.api_server import create_app
from connection.live_websocket import MAX_PCM_BUFFER_BYTES
from plugin_registry.loader import PluginContainer, PluginRegistry
from schemas.perception_schemas import AudioChunkEvent
from schemas.plugin_contracts import LLMRequest, LLMResponse
from schemas.runtime_state import AssistantState


class FakeBrainLLM:
    def __init__(self, reply_text: str = "Use DDR4 SO-DIMM modules.") -> None:
        self.reply_text = reply_text
        self.requests: list[LLMRequest] = []
        self.closed = False
        self.fail_next = False

    async def generate(self, request: LLMRequest) -> LLMResponse:
        self.requests.append(request)
        if self.fail_next:
            self.fail_next = False
            raise RuntimeError("Simulated LLM outage")
        return LLMResponse(
            text=self.reply_text,
            model_used="fake-qwen",
            used_vision=bool(request.image_b64 and not request.is_followup),
            latency_ms=1.0,
        )

    async def close(self) -> None:
        self.closed = True


class FakeSTT:
    def __init__(self, transcripts: list[str] | None = None) -> None:
        self._transcripts = list(transcripts or [])
        self.received_byte_lengths: list[int] = []

    def queue(self, *texts: str) -> None:
        self._transcripts.extend(texts)

    def transcribe(self, audio: AudioChunkEvent) -> str:
        self.received_byte_lengths.append(len(audio.pcm_bytes))
        if self._transcripts:
            return self._transcripts.pop(0)
        return ""


def _make_png_bytes(width: int = 16, height: int = 16) -> bytes:
    buf = io.BytesIO()
    Image.new("RGB", (width, height), color=(20, 120, 220)).save(buf, format="PNG")
    return buf.getvalue()


def _build_test_container(
    test_settings: AppSettings,
    *,
    brain: FakeBrainLLM | None = None,
    stt: FakeSTT | None = None,
    active_listen_sec: float = 10.0,
    max_upload_bytes: int | None = None,
) -> PluginContainer:
    updated_voice = test_settings.voice.model_copy(
        update={"active_listen_sec": active_listen_sec}
    )
    updated_camera = test_settings.camera.model_copy(
        update={
            "max_upload_bytes": (
                max_upload_bytes
                if max_upload_bytes is not None
                else test_settings.camera.max_upload_bytes
            )
        }
    )
    settings = test_settings.model_copy(
        update={"voice": updated_voice, "camera": updated_camera}
    )

    fake_brain = brain or FakeBrainLLM()
    fake_stt = stt or FakeSTT()
    return PluginRegistry().build_container(
        settings,
        overrides={
            "brain_llm": fake_brain,
            "stt": fake_stt,
        },
    )


def test_plugin_registry_swaps_plugins_via_config(test_settings: AppSettings) -> None:
    registry = PluginRegistry()
    custom_brain = FakeBrainLLM("Swapped brain response")
    registry.register("brain_llm", "custom_fake", lambda _s, _ctx: custom_brain)

    swapped_settings = test_settings.model_copy(
        update={
            "plugins": test_settings.plugins.model_copy(
                update={"brain_llm": "custom_fake"}
            )
        }
    )
    container = registry.build_container(
        swapped_settings,
        overrides={"stt": FakeSTT()},
    )
    assert container.brain_llm is custom_brain

    bad_settings = test_settings.model_copy(
        update={
            "plugins": test_settings.plugins.model_copy(
                update={"brain_llm": "does_not_exist"}
            )
        }
    )
    with pytest.raises(ValueError, match="Unknown plugin"):
        registry.build_container(bad_settings)


def test_http_hud_routes_health_and_media(test_settings: AppSettings) -> None:
    vault_dir = test_settings.resolve_vault_dir()
    (vault_dir / "diagram.png").write_bytes(_make_png_bytes())

    container = _build_test_container(test_settings)
    app = create_app(container=container)

    with TestClient(app) as client:
        for path in ("/", "/spatialos/"):
            resp = client.get(path)
            assert resp.status_code == 200
            assert '/hud/hud_styles.css' in resp.text
            assert '/hud/core/ws_client.js' in resp.text
            assert '/hud/core/camera_bridge.js' in resp.text
            assert '/hud/core/audio_bridge.js' in resp.text
            assert '/hud/core/hud_app.js' in resp.text

        hud_js = client.get("/hud/core/hud_app.js")
        assert hud_js.status_code == 200
        assert "isQuickLocalCmd" not in hud_js.text

        audio_js = client.get("/hud/core/audio_bridge.js")
        assert audio_js.status_code == 200
        assert "_splitSpeechChunks" in audio_js.text

        media_resp = client.get("/media/diagram.png")
        assert media_resp.status_code == 200
        assert media_resp.content.startswith(b"\x89PNG")

        health = client.get("/health")
        assert health.status_code == 200
        data = health.json()
        assert data["status"] == "ok"
        assert data["state"] == AssistantState.SLEEPING.value
        assert data["plugins"]["brain_llm"] == "ollama"

    assert container.brain_llm.closed is True  # type: ignore[attr-defined]


def test_spatial_ask_json_multipart_oversize_and_error_recovery(
    test_settings: AppSettings,
) -> None:
    fake_brain = FakeBrainLLM("Look at the SO-DIMM latches.")
    container = _build_test_container(
        test_settings,
        brain=fake_brain,
        max_upload_bytes=4096,
    )
    app = create_app(container=container)
    png_bytes = _make_png_bytes()

    with TestClient(app) as client:
        # 1. JSON ask
        resp_json = client.post(
            "/api/spatial/ask",
            json={"query_text": "What slot is this?", "is_followup": False},
        )
        assert resp_json.status_code == 200
        body = resp_json.json()
        assert "SO-DIMM" in body["answer_text"]
        assert body["state"] == AssistantState.SPEAKING.value
        assert len(fake_brain.requests) == 1

        # 2. Multipart ask with valid image
        resp_mp = client.post(
            "/api/spatial/ask",
            data={"query_text": "Inspect this board", "is_followup": "false"},
            files={"image": ("frame.png", png_bytes, "image/png")},
        )
        assert resp_mp.status_code == 200
        assert len(fake_brain.requests) == 2
        assert fake_brain.requests[-1].image_b64 is not None

        # 3. Multipart ask exceeding max_upload_bytes -> HTTP 413
        oversize = b"X" * 5000
        resp_413 = client.post(
            "/api/spatial/ask",
            data={"query_text": "Inspect huge frame"},
            files={"image": ("huge.png", oversize, "image/png")},
        )
        assert resp_413.status_code == 413

        # 4. Local command fast-path bypasses brain_llm
        calls_before = len(fake_brain.requests)
        resp_local = client.post(
            "/api/spatial/ask",
            json={"query_text": "close box"},
        )
        assert resp_local.status_code == 200
        assert resp_local.json()["state"] == AssistantState.SLEEPING.value
        assert len(fake_brain.requests) == calls_before

        # 5. Error recovery: state machine does not stay stuck in THINKING
        fake_brain.fail_next = True
        resp_err = client.post(
            "/api/spatial/ask",
            json={"query_text": "Trigger failure"},
        )
        assert resp_err.status_code == 500
        assert container.state_machine.state == AssistantState.FOLLOWUP


def test_rag_upload_valid_and_rejected_cases(test_settings: AppSettings) -> None:
    container = _build_test_container(test_settings, max_upload_bytes=1024)
    app = create_app(container=container)

    with TestClient(app) as client:
        ok = client.post(
            "/api/rag/upload",
            files={"file": ("router_notes.md", b"# Router\nReset pin is on the back.", "text/markdown")},
        )
        assert ok.status_code == 200
        assert ok.json()["uploaded"] == "router_notes.md"
        assert ok.json()["indexed_count"] >= 1
        assert (test_settings.resolve_vault_dir() / "router_notes.md").exists()

        bad_ext = client.post(
            "/api/rag/upload",
            files={"file": ("payload.exe", b"MZ...", "application/octet-stream")},
        )
        assert bad_ext.status_code == 400

        traversal = client.post(
            "/api/rag/upload",
            files={"file": ("../../escape.txt", b"bad", "text/plain")},
        )
        assert traversal.status_code == 400

        dot_name = client.post(
            "/api/rag/upload",
            files={"file": ("..", b"bad", "text/plain")},
        )
        assert dot_name.status_code == 400

        too_big = client.post(
            "/api/rag/upload",
            files={"file": ("large.txt", b"A" * 2048, "text/plain")},
        )
        assert too_big.status_code == 413


def test_memory_rest_explicit_only_crud(test_settings: AppSettings) -> None:
    container = _build_test_container(test_settings)
    app = create_app(container=container)

    with TestClient(app) as client:
        # Normal/implicit query -> HTTP 400 and 0 rows written
        rejected = client.post(
            "/api/memory",
            json={"utterance": "What RAM does my laptop use?"},
        )
        assert rejected.status_code == 400
        assert rejected.json()["saved"] is False
        assert client.get("/api/memory").json()["items"] == []

        # Explicit save -> HTTP 200
        saved = client.post(
            "/api/memory",
            json={
                "utterance": "Remember this: desk power supply is 12V 3A",
                "tags": ["hardware"],
            },
        )
        assert saved.status_code == 200
        saved_body = saved.json()
        assert saved_body["saved"] is True
        item_id = saved_body["item"]["id"]
        assert "12V 3A" in saved_body["item"]["content"]

        listed = client.get("/api/memory").json()["items"]
        assert len(listed) == 1
        assert listed[0]["id"] == item_id

        deleted = client.delete(f"/api/memory/{item_id}")
        assert deleted.status_code == 200
        assert deleted.json()["deleted"] is True
        assert client.get("/api/memory").json()["items"] == []


def test_websocket_live_hud_full_duplex_wake_barge_in_and_buffer_cap(
    test_settings: AppSettings,
) -> None:
    fake_brain = FakeBrainLLM("Memory slots are below the fan.")
    fake_stt = FakeSTT()
    container = _build_test_container(
        test_settings,
        brain=fake_brain,
        stt=fake_stt,
        active_listen_sec=0.15,
    )
    app = create_app(container=container)
    frame_b64 = base64.b64encode(_make_png_bytes()).decode("ascii")

    with TestClient(app) as client:
        with client.websocket_connect("/ws/live-hud") as ws:
            init_evt = ws.receive_json()
            assert init_evt["type"] == "state_update"
            assert init_evt["state"] == "SLEEPING"
            assert init_evt["show_box"] is False

            # ping -> pong
            ws.send_json({"type": "ping"})
            pong = ws.receive_json()
            assert pong["type"] == "pong"

            # Ambient speech while SLEEPING (no wake phrase) -> silently discarded
            fake_stt.queue("the room is quiet today")
            ws.send_bytes(b"\x01\x00" * 100)
            ws.send_json({"type": "audio_commit"})
            ws.send_json({"type": "ping"})
            assert ws.receive_json()["type"] == "pong"
            assert len(fake_brain.requests) == 0
            assert container.state_machine.state == AssistantState.SLEEPING

            # Hands-free wake phrase only ("Hey Spatial") from SLEEPING -> CAPTURING
            fake_stt.queue("Hey Spatial")
            ws.send_bytes(b"\x02\x00" * 100)
            ws.send_json({"type": "audio_commit", "image_b64": frame_b64})
            wake_evt = ws.receive_json()
            assert wake_evt["type"] == "state_update"
            assert wake_evt["state"] == "CAPTURING"
            assert wake_evt["show_box"] is True
            assert len(fake_brain.requests) == 0

            # Local command "close box" returns to SLEEPING
            ws.send_json({"type": "local_command", "command": "close_box"})
            close_evt = ws.receive_json()
            assert close_evt["type"] == "state_update"
            assert close_evt["state"] == "SLEEPING"
            assert close_evt["show_box"] is False

            # Hands-free wake + remainder from SLEEPING -> CAPTURING -> THINKING -> SPEAKING
            fake_stt.queue("Hey Spatial, where are the RAM slots?")
            ws.send_json(
                {
                    "type": "audio_chunk",
                    "pcm_b64": base64.b64encode(b"\x03\x00" * 120).decode("ascii"),
                }
            )
            ws.send_json({"type": "audio_commit", "image_b64": frame_b64})

            events = [ws.receive_json() for _ in range(6)]
            types_and_states = [(e["type"], e["state"]) for e in events]
            assert ("state_update", "CAPTURING") in types_and_states
            assert ("transcript", "CAPTURING") in types_and_states
            assert ("state_update", "THINKING") in types_and_states
            assert ("hud_response", "SPEAKING") in types_and_states
            assert ("tts_command", "SPEAKING") in types_and_states
            assert len(fake_brain.requests) == 1
            assert fake_brain.requests[0].image_b64 is not None

            # Barge-in tap while SPEAKING -> emits tts_command(stop) + CAPTURING
            ws.send_json({"type": "tap"})
            barge_stop = ws.receive_json()
            barge_cap = ws.receive_json()
            assert barge_stop["type"] == "tts_command"
            assert barge_stop["payload"]["action"] == "stop"
            assert barge_cap["type"] == "state_update"
            assert barge_cap["state"] == "CAPTURING"

            # text_query -> THINKING -> SPEAKING -> tts_done -> FOLLOWUP -> auto-sleep
            ws.send_json({"type": "text_query", "query_text": "What voltage?", "is_followup": True})
            q_events = [ws.receive_json() for _ in range(4)]
            assert [e["type"] for e in q_events] == [
                "state_update",
                "state_update",
                "hud_response",
                "tts_command",
            ]
            assert fake_brain.requests[-1].image_b64 is None

            ws.send_json({"type": "tts_done"})
            followup_evt = ws.receive_json()
            assert followup_evt["type"] == "state_update"
            assert followup_evt["state"] == "FOLLOWUP"

            # Idempotent tts_done while already FOLLOWUP does not crash
            ws.send_json({"type": "tts_done"})

            # Wait for auto-sleep broadcast from background timer
            time.sleep(0.25)
            sleep_evt = ws.receive_json()
            assert sleep_evt["type"] == "state_update"
            assert sleep_evt["state"] == "SLEEPING"
            assert sleep_evt["show_box"] is False

            # Bounded PCM buffer: oversized single binary chunk emits error and caps buffer
            oversize_chunk = b"\x05" * (MAX_PCM_BUFFER_BYTES + 2048)
            ws.send_bytes(oversize_chunk)
            err_evt = ws.receive_json()
            assert err_evt["type"] == "error"

            ws.send_json({"type": "tap"})
            _ = ws.receive_json()  # CAPTURING
            fake_stt.queue("test bounded buffer")
            ws.send_json({"type": "audio_commit"})
            _ = [ws.receive_json() for _ in range(5)]
            assert fake_stt.received_byte_lengths[-1] == MAX_PCM_BUFFER_BYTES


def test_laptop_ui_routes_and_anchor_session_continuity(test_settings: AppSettings) -> None:
    fake_brain = FakeBrainLLM("This is a DDR5 RAM module.")
    container = _build_test_container(test_settings, brain=fake_brain)
    app = create_app(container=container)
    frame_b64 = base64.b64encode(_make_png_bytes()).decode("ascii")

    with TestClient(app) as client:
        page = client.get("/laptop/")
        assert page.status_code == 200
        assert "SpatialOS" in page.text
        assert "laptop_controller.js" in page.text
        assert client.get("/laptop-assets/laptop_styles.css").status_code == 200

        with client.websocket_connect("/ws/live-hud") as ws:
            _ = ws.receive_json()  # init

            # Lock anchor frame via capture_anchor
            ws.send_json({"type": "capture_anchor", "image_b64": frame_b64})
            anchor_evt = ws.receive_json()
            assert anchor_evt["type"] == "ui_action"
            assert anchor_evt["payload"]["action"] == "anchor_locked"
            _ = ws.receive_json()  # CAPTURING

            # Ask first question (THINKING, SPEAKING, hud_response, tts_command)
            ws.send_json({"type": "text_query", "query_text": "What is this?", "is_followup": False})
            _ = [ws.receive_json() for _ in range(4)]
            ws.send_json({"type": "tts_done"})
            _ = ws.receive_json()  # FOLLOWUP

            # Minimize (close_box) preserves active session history!
            ws.send_json({"type": "local_command", "command": "close_box"})
            _ = ws.receive_json()  # SLEEPING

            # Re-open and ask follow-up -> prior turn is STILL in chat_history!
            ws.send_json({"type": "tap"})
            _ = ws.receive_json()  # CAPTURING
            ws.send_json({"type": "text_query", "query_text": "How do I install it?", "is_followup": True})
            _ = [ws.receive_json() for _ in range(4)]
            assert "Recent active session conversation:" in fake_brain.requests[-1].prompt
            assert "What is this?" in fake_brain.requests[-1].prompt

            # Voice/text "start new chat" clears history cleanly!
            ws.send_json({"type": "text_query", "query_text": "start new chat"})
            new_chat_evt = ws.receive_json()
            assert new_chat_evt["type"] == "ui_action"
            assert new_chat_evt["payload"]["action"] == "new_chat"


def test_manual_mic_transcribe_only_emits_transcript_preview_without_calling_llm(
    test_settings: AppSettings,
) -> None:
    fake_brain = FakeBrainLLM("Should not run until confirmed")
    fake_stt = FakeSTT()
    container = _build_test_container(test_settings, brain=fake_brain, stt=fake_stt)
    app = create_app(container=container)

    with TestClient(app) as client:
        with client.websocket_connect("/ws/live-hud") as ws:
            _ = ws.receive_json()  # init

            ws.send_bytes(b"\x01\x02" * 640)
            fake_stt.queue("what is on my desk")
            ws.send_json(
                {
                    "type": "audio_commit",
                    "transcribe_only": True,
                    "manual_trigger": True,
                }
            )
            preview_evt = ws.receive_json()
            assert preview_evt["type"] == "ui_action"
            assert preview_evt["payload"]["action"] == "transcript_preview"
            assert preview_evt["payload"]["text"] == "what is on my desk"
            assert len(fake_brain.requests) == 0


def test_websocket_prev_chat_and_capture_and_save_and_ui_toggles(
    test_settings: AppSettings,
) -> None:
    fake_brain = FakeBrainLLM("This is your keyboard.")
    fake_stt = FakeSTT()
    container = _build_test_container(test_settings, brain=fake_brain, stt=fake_stt)
    app = create_app(container=container)
    frame_b64 = base64.b64encode(_make_png_bytes()).decode("ascii")

    with TestClient(app) as client:
        html_resp = client.get("/laptop/")
        assert html_resp.status_code == 200
        assert 'id="media-card"' in html_resp.text
        assert 'id="chat-card"' in html_resp.text
        assert 'id="btn-toggle-media"' in html_resp.text
        assert 'id="btn-toggle-chat"' in html_resp.text
        assert 'id="voice-confirm-card"' not in html_resp.text

        with client.websocket_connect("/ws/live-hud") as ws:
            _ = ws.receive_json()  # init

            # Ask one question with a captured frame
            ws.send_json(
                {
                    "type": "text_query",
                    "query_text": "what is this",
                    "image_b64": frame_b64,
                }
            )
            # Drain until tts_command (or hud_response)
            got_resp = False
            for _ in range(10):
                evt = ws.receive_json()
                if evt.get("type") == "hud_response":
                    got_resp = True
                if evt.get("type") == "tts_command" and got_resp:
                    break
            assert got_resp is True

            # New chat archives previous thread
            ws.send_json({"type": "text_query", "query_text": "new chat"})
            new_evt = ws.receive_json()
            assert new_evt["type"] == "ui_action"
            assert new_evt["payload"]["action"] == "new_chat"

            # Previous chat restores archived messages
            ws.send_json({"type": "text_query", "query_text": "previous chat"})
            prev_evt = ws.receive_json()
            assert prev_evt["type"] == "ui_action"
            assert prev_evt["payload"]["action"] == "restore_chat"
            assert len(prev_evt["payload"]["messages"]) == 2

            # Zero-LLM toggle commands
            for text_cmd, expected_action in (
                ("open chat", "open_chat"),
                ("hide chat", "hide_chat"),
                ("open media", "open_media"),
                ("hide media", "hide_media"),
                ("scroll text", "scroll_down"),
                ("next media", "next_media"),
                ("previous media", "prev_media"),
            ):
                ws.send_json({"type": "text_query", "query_text": text_cmd})
                act_evt = ws.receive_json()
                assert act_evt["type"] == "ui_action"
                assert act_evt["payload"]["action"] == expected_action

            # Capture and save writes file to data/captures without calling LLM
            brain_calls_before = len(fake_brain.requests)
            ws.send_json(
                {
                    "type": "text_query",
                    "query_text": "capture and save",
                    "image_b64": frame_b64,
                }
            )
            save_evt = ws.receive_json()
            assert save_evt["type"] == "ui_action"
            assert save_evt["payload"]["action"] == "capture_saved"
            saved_files = list(test_settings.resolve_captures_dir().glob("capture_*.jpg"))
            assert len(saved_files) == 1
            assert len(fake_brain.requests) == brain_calls_before
            assert "/captures/" in save_evt["payload"]["url"]

        cap_list = client.get("/api/captures").json()["items"]
        assert len(cap_list) == 1
        assert client.get(cap_list[0]["url"]).status_code == 200

        sess_list = client.get("/api/chat/sessions").json()["items"]
        assert len(sess_list) >= 1

        health_data = client.get("/health").json()
        assert health_data["db_online"] is True


def test_bootstrap_ordered_container_and_five_tables(test_settings: AppSettings) -> None:
    from bootstrap import SpatialOSBootstrap
    from sqlalchemy import inspect

    container = SpatialOSBootstrap.build_container(settings=test_settings)
    inspector = inspect(container.db_manager.engine)
    table_names = set(inspector.get_table_names())
    assert {
        "explicit_memories",
        "chat_sessions",
        "chat_messages",
        "captured_frames",
        "rag_documents",
    }.issubset(table_names)
    assert container.command_router.route("open media").ui_action == "open_media"
    container.db_manager.dispose()
