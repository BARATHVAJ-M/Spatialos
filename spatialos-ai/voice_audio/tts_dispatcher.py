from __future__ import annotations

import re

from schemas.plugin_contracts import TTSEvent

_URL_RE = re.compile(r"https?://\S+", re.IGNORECASE)
_MD_LINK_RE = re.compile(r"\[([^\]]+)\]\([^)]+\)")
_CODE_FENCE_RE = re.compile(r"```[\s\S]*?```")
_MD_SYMBOLS_RE = re.compile(r"[`*_~#>]+")
_BULLET_LINE_RE = re.compile(r"^\s*(?:[-*•]+|\d+[.)])\s*", re.MULTILINE)


class EdgeTTSDispatcher:
    def __init__(self, default_max_chars: int = 1500) -> None:
        self.default_max_chars = int(default_max_chars)

    def format_spoken_text(self, answer_text: str, max_chars: int | None = None) -> str:
        text = answer_text or ""
        text = _CODE_FENCE_RE.sub(" ", text)
        text = _MD_LINK_RE.sub(r"\1", text)
        text = _URL_RE.sub("", text)
        text = _MD_SYMBOLS_RE.sub("", text)
        text = _BULLET_LINE_RE.sub("", text)

        lines = [ln.strip() for ln in re.split(r"[\r\n]+", text) if ln.strip()]
        paused_parts: list[str] = []
        for ln in lines:
            if ln[-1] not in ".!?:;":
                paused_parts.append(f"{ln}.")
            else:
                paused_parts.append(ln)
        text = re.sub(r"\s+", " ", " ".join(paused_parts)).strip()

        limit = self.default_max_chars if max_chars is None else int(max_chars)
        if limit <= 0 or len(text) <= limit:
            return text

        candidate = text[:limit].rstrip()
        sentence_end = max(
            candidate.rfind(". "),
            candidate.rfind("! "),
            candidate.rfind("? "),
        )
        if sentence_end >= limit // 2:
            return candidate[: sentence_end + 1].strip()

        if candidate.endswith((".", "!", "?")):
            return candidate

        word_end = candidate.rfind(" ")
        if word_end >= limit // 2:
            return candidate[:word_end].rstrip(" ,;:-") + "..."

        return candidate.rstrip(" ,;:-") + "..."

    def build_speak_event(self, answer_text: str) -> TTSEvent:
        return TTSEvent(
            action="speak",
            text=self.format_spoken_text(answer_text),
            use_native_tts=True,
        )

    def build_stop_event(self) -> TTSEvent:
        return TTSEvent(
            action="stop",
            text="",
            use_native_tts=True,
        )
