from __future__ import annotations

from domain.contracts import CommandDecision
from schemas.plugin_contracts import WakeWordPlugin
from schemas.runtime_state import LocalCommand


def infer_media_filter(text: str) -> str:
    low = (text or "").lower()
    if any(k in low for k in ("video", "clip", "mp4")):
        return "video"
    if any(k in low for k in ("gif", "animation")):
        return "gif"
    if any(k in low for k in ("image", "diagram", "photo", "picture", "png")):
        return "image"
    return "all"


_UI_COMMAND_SET = frozenset({
    LocalCommand.NEW_CHAT,
    LocalCommand.PREV_CHAT,
    LocalCommand.NEW_SCAN,
    LocalCommand.CAPTURE_AND_SAVE,
    LocalCommand.OPEN_CHAT,
    LocalCommand.HIDE_CHAT,
    LocalCommand.OPEN_MEDIA,
    LocalCommand.HIDE_MEDIA,
    LocalCommand.SHOW_MEDIA,
    LocalCommand.SHOW_TEXT,
    LocalCommand.NEXT_MEDIA,
    LocalCommand.PREV_MEDIA,
    LocalCommand.SCROLL_DOWN,
    LocalCommand.SCROLL_UP,
})

_STATE_COMMAND_SET = frozenset({
    LocalCommand.SLEEP,
    LocalCommand.STOP_SPEAKING,
    LocalCommand.CLOSE_BOX,
    LocalCommand.CANCEL,
})


class CommandRouter:
    """Tier-3 single authoritative local/UI command router (zero LLM calls)."""

    def __init__(self, wake_word: WakeWordPlugin) -> None:
        self._wake_word = wake_word

    @staticmethod
    def is_ui_command(cmd: LocalCommand) -> bool:
        return cmd in _UI_COMMAND_SET

    @staticmethod
    def is_state_command(cmd: LocalCommand) -> bool:
        return cmd in _STATE_COMMAND_SET

    def route(self, text: str) -> CommandDecision:
        clean = (text or "").strip()
        if not clean:
            return CommandDecision(handled=False, command=LocalCommand.NONE)

        cmd = self._wake_word.detect_local_command(clean)
        if cmd == LocalCommand.WAKE:
            stripped = self._wake_word.strip_wake_phrase(clean).strip()
            return CommandDecision(
                handled=not bool(stripped),
                command=LocalCommand.WAKE,
                stripped_text=stripped,
            )

        if cmd in _STATE_COMMAND_SET:
            return CommandDecision(
                handled=True,
                command=cmd,
                ui_action=cmd.value,
                stripped_text=clean,
            )

        if cmd in _UI_COMMAND_SET:
            payload = {"filter": infer_media_filter(clean)} if cmd == LocalCommand.SHOW_MEDIA else {}
            return CommandDecision(
                handled=True,
                command=cmd,
                ui_action=cmd.value,
                payload=payload,
                stripped_text=clean,
            )

        return CommandDecision(handled=False, command=LocalCommand.NONE, stripped_text=clean)
