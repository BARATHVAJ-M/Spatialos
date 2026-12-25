from __future__ import annotations

import re

from schemas.runtime_state import LocalCommand

_DEFAULT_LOCAL_COMMANDS: dict[str, list[str]] = {
    "sleep": ["sleep", "go to sleep"],
    "stop_speaking": ["stop speaking", "stop talking", "be quiet", "mute"],
    "close_box": ["close box", "hide box", "dismiss", "hide"],
    "cancel": ["cancel", "abort"],
    "new_chat": ["start new chat", "new chat", "clear chat", "reset chat", "fresh chat"],
    "prev_chat": ["previous chat", "prev chat", "last chat"],
    "capture_and_save": ["capture and save", "save capture", "save frame", "capture & save"],
    "new_scan": ["capture", "new scan", "scan again", "capture new frame", "rescan", "look at this now"],
    "open_chat": ["open chat", "show chat"],
    "hide_chat": ["close chat", "hide chat"],
    "open_media": ["open media"],
    "hide_media": ["close media", "hide media"],
    "show_media": [
        "show media",
        "show video",
        "play video",
        "play the video",
        "show gif",
        "show image",
        "show image only",
        "show diagram",
        "media view",
    ],
    "show_text": ["text only", "show text only", "back to chat", "chat view"],
    "next_media": ["next media"],
    "prev_media": ["previous media", "prev media"],
    "scroll_down": ["scroll text", "scroll down", "page down"],
    "scroll_up": ["scroll up", "page up"],
}

_COMMAND_MAP: dict[str, LocalCommand] = {
    "sleep": LocalCommand.SLEEP,
    "stop_speaking": LocalCommand.STOP_SPEAKING,
    "close_box": LocalCommand.CLOSE_BOX,
    "cancel": LocalCommand.CANCEL,
    "new_chat": LocalCommand.NEW_CHAT,
    "prev_chat": LocalCommand.PREV_CHAT,
    "capture_and_save": LocalCommand.CAPTURE_AND_SAVE,
    "new_scan": LocalCommand.NEW_SCAN,
    "open_chat": LocalCommand.OPEN_CHAT,
    "hide_chat": LocalCommand.HIDE_CHAT,
    "open_media": LocalCommand.OPEN_MEDIA,
    "hide_media": LocalCommand.HIDE_MEDIA,
    "show_media": LocalCommand.SHOW_MEDIA,
    "show_text": LocalCommand.SHOW_TEXT,
    "next_media": LocalCommand.NEXT_MEDIA,
    "prev_media": LocalCommand.PREV_MEDIA,
    "scroll_down": LocalCommand.SCROLL_DOWN,
    "scroll_up": LocalCommand.SCROLL_UP,
}

_DEFAULT_WAKE_VARIANTS: tuple[str, ...] = (
    "hey spatial",
    "hey special",
    "hey spacial",
    "ok spatial",
    "okay spatial",
)

_POLITE_TRAILERS = frozenset({"please", "now", "thanks", "thank you"})


def _normalize_text(text: str) -> str:
    lowered = (text or "").lower().strip()
    cleaned = re.sub(r"[^\w\s]", " ", lowered)
    return re.sub(r"\s+", " ", cleaned).strip()


class LocalWakeWordPlugin:
    def __init__(
        self,
        wake_phrase: str = "hey spatial",
        local_commands: dict[str, list[str]] | None = None,
    ) -> None:
        self._wake_phrase_raw = (wake_phrase or "hey spatial").strip()
        self._wake_phrase = _normalize_text(self._wake_phrase_raw) or "hey spatial"
        self._wake_variants: list[str] = [self._wake_phrase]
        if self._wake_phrase == "hey spatial":
            for variant in _DEFAULT_WAKE_VARIANTS:
                if variant not in self._wake_variants:
                    self._wake_variants.append(variant)

        merged_commands = dict(_DEFAULT_LOCAL_COMMANDS)
        if local_commands is not None:
            merged_commands.update(local_commands)
        self._commands: list[tuple[LocalCommand, list[str]]] = []
        for key, phrases in merged_commands.items():
            cmd = _COMMAND_MAP.get(key)
            if cmd is None:
                continue
            normalized_phrases = [
                _normalize_text(p) for p in phrases if _normalize_text(p)
            ]
            if normalized_phrases:
                self._commands.append((cmd, normalized_phrases))

    def detect_local_command(self, text: str) -> LocalCommand:
        norm = _normalize_text(text)
        if not norm:
            return LocalCommand.NONE

        candidates = [norm]
        stripped_wake = _normalize_text(self.strip_wake_phrase(text))
        if stripped_wake and stripped_wake != norm:
            candidates.append(stripped_wake)

        for candidate in list(candidates):
            if candidate.startswith("please "):
                candidates.append(candidate[len("please ") :].strip())

        for candidate in candidates:
            for cmd, phrases in self._commands:
                for phrase in phrases:
                    if candidate == phrase:
                        return cmd
                    if candidate.startswith(phrase + " "):
                        trailer = candidate[len(phrase) :].strip()
                        if trailer in _POLITE_TRAILERS:
                            return cmd

        for wake_variant in self._wake_variants:
            if re.search(rf"(?<!\w){re.escape(wake_variant)}(?!\w)", norm):
                return LocalCommand.WAKE

        return LocalCommand.NONE

    def strip_wake_phrase(self, text: str) -> str:
        raw = (text or "").strip()
        if not raw:
            return ""
        for wake_variant in self._wake_variants:
            tokens = [re.escape(tok) for tok in wake_variant.split()]
            if not tokens:
                continue
            pattern = (
                r"^\s*[,.\-:;!?\s]*"
                + r"[\s,.\-:;!?]+".join(tokens)
                + r"(?=[\s,.\-:;!?]|$)[\s,.\-:;!?]*"
            )
            stripped = re.sub(pattern, "", raw, count=1, flags=re.IGNORECASE)
            if stripped != raw:
                return stripped.strip()
        return raw
