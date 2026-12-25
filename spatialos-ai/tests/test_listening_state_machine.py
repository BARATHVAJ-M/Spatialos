from __future__ import annotations

import asyncio
from types import SimpleNamespace
from typing import Any

import numpy as np

from schemas.hud_schemas import HudStateEvent
from schemas.perception_schemas import AudioChunkEvent
from schemas.plugin_contracts import STTPlugin, TTSPlugin, WakeWordPlugin
from schemas.runtime_state import AssistantState, LocalCommand
from voice_audio import (
    EdgeTTSDispatcher,
    FasterWhisperSTTPlugin,
    ListeningStateMachine,
    LocalWakeWordPlugin,
)


def test_wake_word_and_local_commands_deterministic() -> None:
    plugin = LocalWakeWordPlugin()
    assert isinstance(plugin, WakeWordPlugin)

    assert plugin.detect_local_command("sleep") == LocalCommand.SLEEP
    assert plugin.detect_local_command("Go to sleep!") == LocalCommand.SLEEP
    assert plugin.detect_local_command("stop speaking") == LocalCommand.STOP_SPEAKING
    assert plugin.detect_local_command("Hey Spatial, stop speaking please") == LocalCommand.STOP_SPEAKING
    assert plugin.detect_local_command("close box") == LocalCommand.CLOSE_BOX
    assert plugin.detect_local_command("dismiss") == LocalCommand.CLOSE_BOX
    assert plugin.detect_local_command("cancel") == LocalCommand.CANCEL
    assert plugin.detect_local_command("Hey Spatial, what RAM slot is this?") == LocalCommand.WAKE
    assert plugin.strip_wake_phrase("Hey Spatial, what RAM slot is this?") == "what RAM slot is this?"
    assert plugin.detect_local_command("How do laptops go to sleep?") == LocalCommand.NONE


def test_listening_state_machine_lifecycle_and_auto_sleep() -> None:
    async def _run() -> None:
        events: list[HudStateEvent] = []

        async def on_change(evt: HudStateEvent) -> None:
            events.append(evt)

        sm = ListeningStateMachine(active_listen_sec=0.12, on_state_change=on_change)
        try:
            assert sm.state == AssistantState.SLEEPING
            assert sm.show_box is False

            assert await sm.on_tap_or_wake() == AssistantState.CAPTURING
            assert sm.show_box is True

            assert await sm.on_query_submitted() == AssistantState.THINKING
            assert await sm.on_response_ready(has_tts=True) == AssistantState.SPEAKING

            # Follow-up starts countdown after TTS finishes
            assert await sm.on_tts_finished() == AssistantState.FOLLOWUP
            assert sm.remaining_sec > 0.0

            # Idempotent when called again while not SPEAKING
            assert await sm.on_tts_finished() == AssistantState.FOLLOWUP

            # Wait past active_listen_sec -> auto-sleeps
            await asyncio.sleep(0.22)
            assert sm.state == AssistantState.SLEEPING
            assert sm.show_box is False
            assert sm.remaining_sec == 0.0
            assert events[-1].state == AssistantState.SLEEPING
            assert events[-1].show_box is False
        finally:
            await sm.shutdown()

    asyncio.run(_run())


def test_tap_or_query_cancels_auto_sleep_and_handles_barge_in() -> None:
    async def _run() -> None:
        events: list[HudStateEvent] = []
        sm = ListeningStateMachine(active_listen_sec=0.12, on_state_change=events.append)
        try:
            # Enter FOLLOWUP
            await sm.on_tap_or_wake()
            await sm.on_query_submitted()
            await sm.on_response_ready(has_tts=False)
            assert sm.state == AssistantState.FOLLOWUP

            # User taps before countdown expires -> cancels sleep timer
            await asyncio.sleep(0.05)
            assert await sm.on_tap_or_wake() == AssistantState.CAPTURING
            await asyncio.sleep(0.15)
            assert sm.state == AssistantState.CAPTURING

            # Barge-in during SPEAKING emits tts_command(stop)
            await sm.on_query_submitted()
            await sm.on_response_ready(has_tts=True)
            assert sm.state == AssistantState.SPEAKING

            events.clear()
            assert await sm.on_tap_or_wake() == AssistantState.CAPTURING
            assert any(
                evt.type == "tts_command" and evt.payload.get("action") == "stop"
                for evt in events
            )
        finally:
            await sm.shutdown()

    asyncio.run(_run())


def test_local_commands_and_error_recovery() -> None:
    async def _run() -> None:
        events: list[HudStateEvent] = []
        sm = ListeningStateMachine(active_listen_sec=0.15, on_state_change=events.append)
        try:
            await sm.on_tap_or_wake()
            await sm.on_query_submitted()
            await sm.on_response_ready(has_tts=True)

            # STOP_SPEAKING transitions SPEAKING -> FOLLOWUP
            assert await sm.on_local_command(LocalCommand.STOP_SPEAKING) == AssistantState.FOLLOWUP
            assert sm.show_box is True

            # CLOSE_BOX transitions immediately to SLEEPING
            assert await sm.on_local_command(LocalCommand.CLOSE_BOX) == AssistantState.SLEEPING
            assert sm.show_box is False

            # Error recovery prevents sticking on THINKING
            await sm.on_tap_or_wake()
            await sm.on_query_submitted()
            assert await sm.on_error("Network timeout") == AssistantState.FOLLOWUP
            assert events[-1].type == "error"
            assert events[-1].payload["error"] == "Network timeout"

            assert await sm.on_error("Fatal", return_to_sleep=True) == AssistantState.SLEEPING
            assert sm.show_box is False
        finally:
            await sm.shutdown()

    asyncio.run(_run())


def test_faster_whisper_stt_and_tts_dispatcher() -> None:
    class FakeWhisperModel:
        def __init__(self) -> None:
            self.last_audio: Any = None

        def transcribe(self, audio: np.ndarray, **kwargs: Any) -> tuple[list[Any], dict[str, Any]]:
            self.last_audio = audio
            return [SimpleNamespace(text=" Hey Spatial "), SimpleNamespace(text="what is this")], {}

    fake_model = FakeWhisperModel()
    stt = FasterWhisperSTTPlugin(model=fake_model)
    assert isinstance(stt, STTPlugin)

    assert stt.transcribe(AudioChunkEvent(pcm_bytes=b"")) == ""
    pcm = np.array([0, 16384, -16384, 32767], dtype="<i2").tobytes()
    transcript = stt.transcribe(AudioChunkEvent(pcm_bytes=pcm))
    assert transcript == "Hey Spatial what is this"
    assert isinstance(fake_model.last_audio, np.ndarray)
    assert fake_model.last_audio.dtype == np.float32
    assert -1.0 <= float(fake_model.last_audio.min()) <= float(fake_model.last_audio.max()) <= 1.0

    tts = EdgeTTSDispatcher()
    assert isinstance(tts, TTSPlugin)
    spoken = tts.format_spoken_text(
        "### Guide\n**Use DDR4** from [Manual](https://example.com/manual) at https://example.com/a",
        max_chars=120,
    )
    assert "**" not in spoken
    assert "#" not in spoken
    assert "https://" not in spoken
    assert "Use DDR4" in spoken

    paused_steps = tts.format_spoken_text("1. Power off laptop\n2. Insert RAM gently")
    assert paused_steps == "Power off laptop. Insert RAM gently."

    speak_evt = tts.build_speak_event("Check the **RAM** slot.")
    assert speak_evt.action == "speak"
    assert speak_evt.text == "Check the RAM slot."
    stop_evt = tts.build_stop_event()
    assert stop_evt.action == "stop"


def test_stale_query_gen_cannot_hijack_new_turn() -> None:
    async def _run() -> None:
        sm = ListeningStateMachine(active_listen_sec=0.2)
        try:
            await sm.on_tap_or_wake()
            await sm.on_query_submitted()
            stale_gen = sm.query_gen

            await sm.on_local_command(LocalCommand.CANCEL)
            await sm.on_tap_or_wake()
            await sm.on_query_submitted()
            active_gen = sm.query_gen
            assert active_gen > stale_gen

            # Late completion/error from Query #1 must not alter Query #2 THINKING state
            assert await sm.on_response_ready(has_tts=True, expected_query_gen=stale_gen) == AssistantState.THINKING
            assert await sm.on_error("stale error", expected_query_gen=stale_gen) == AssistantState.THINKING

            # Active Query #2 completes normally
            assert await sm.on_response_ready(has_tts=True, expected_query_gen=active_gen) == AssistantState.SPEAKING
        finally:
            await sm.shutdown()

    asyncio.run(_run())


def test_phonetic_wake_variants_and_hands_free_ui_commands() -> None:
    plugin = LocalWakeWordPlugin()
    assert plugin.detect_local_command("Hey special, what is this?") == LocalCommand.WAKE
    assert plugin.strip_wake_phrase("Hey special, what is this?") == "what is this?"
    assert plugin.detect_local_command("ok spatial read this") == LocalCommand.WAKE
    assert plugin.strip_wake_phrase("ok spatial read this") == "read this"

    assert plugin.detect_local_command("start new chat") == LocalCommand.NEW_CHAT
    assert plugin.detect_local_command("new scan") == LocalCommand.NEW_SCAN
    assert plugin.detect_local_command("show video please") == LocalCommand.SHOW_MEDIA
    assert plugin.detect_local_command("text only") == LocalCommand.SHOW_TEXT
    assert plugin.detect_local_command("scroll down") == LocalCommand.SCROLL_DOWN
    assert plugin.detect_local_command("scroll up") == LocalCommand.SCROLL_UP


def test_wake_word_detects_all_new_zero_llm_commands() -> None:
    plugin = LocalWakeWordPlugin()
    assert plugin.detect_local_command("open chat") == LocalCommand.OPEN_CHAT
    assert plugin.detect_local_command("show chat") == LocalCommand.OPEN_CHAT
    assert plugin.detect_local_command("hide chat") == LocalCommand.HIDE_CHAT
    assert plugin.detect_local_command("close chat") == LocalCommand.HIDE_CHAT
    assert plugin.detect_local_command("open media") == LocalCommand.OPEN_MEDIA
    assert plugin.detect_local_command("hide media") == LocalCommand.HIDE_MEDIA
    assert plugin.detect_local_command("close media") == LocalCommand.HIDE_MEDIA
    assert plugin.detect_local_command("previous chat") == LocalCommand.PREV_CHAT
    assert plugin.detect_local_command("next media") == LocalCommand.NEXT_MEDIA
    assert plugin.detect_local_command("previous media") == LocalCommand.PREV_MEDIA
    assert plugin.detect_local_command("scroll text") == LocalCommand.SCROLL_DOWN
    assert plugin.detect_local_command("capture") == LocalCommand.NEW_SCAN
    assert plugin.detect_local_command("capture and save") == LocalCommand.CAPTURE_AND_SAVE


def test_faster_whisper_stt_enforces_english_language() -> None:
    from types import SimpleNamespace
    from schemas.perception_schemas import AudioChunkEvent
    from voice_audio.faster_whisper_stt_plugin import FasterWhisperSTTPlugin

    captured_kwargs: dict[str, object] = {}

    class DummyModel:
        def transcribe(self, samples, **kwargs):
            captured_kwargs.update(kwargs)
            return [SimpleNamespace(text="open media")], None

    stt = FasterWhisperSTTPlugin(language="en", model=DummyModel())
    out = stt.transcribe(AudioChunkEvent(pcm_bytes=b"\x00\x01" * 160, sample_rate=16000))
    assert out == "open media"
    assert captured_kwargs.get("language") == "en"
    assert captured_kwargs.get("task") == "transcribe"
    assert captured_kwargs.get("condition_on_previous_text") is False


def test_edge_tts_dispatcher_speaks_full_paragraph_up_to_default_max_chars() -> None:
    from voice_audio.tts_dispatcher import EdgeTTSDispatcher

    tts = EdgeTTSDispatcher()
    long_answer = (
        "Section 1 explains how to isolate motherboard power safely before opening the chassis. "
        "First unplug the AC adapter completely and press the power button for five seconds. "
        "Next disconnect the internal battery connector gently using a plastic spudger. "
        "Section 2 covers thermal calibration and fan RPM verification after reassembly."
    )
    evt = tts.build_speak_event(long_answer)
    assert len(evt.text) > 250
    assert "fan RPM verification after reassembly." in evt.text
    # Explicit max_chars still truncates when requested
    short = tts.format_spoken_text(long_answer, max_chars=120)
    assert len(short) <= 120
