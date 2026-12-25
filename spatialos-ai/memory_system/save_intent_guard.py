from __future__ import annotations

import re

from pydantic import BaseModel

_INTERROGATIVE_PREFIX_RE = re.compile(
    r"^(?:should|what|how|can|could|would|do|did|is|are|why|when|where)\b",
    re.IGNORECASE,
)
_WAKE_PREFIX_RE = re.compile(r"^hey\s+spatial(?:\s*[,:\-—]\s*|\s+)", re.IGNORECASE)
_POLITE_PREFIX_RE = re.compile(r"^please(?:\s*[,:\-—]\s*|\s+)", re.IGNORECASE)
_TRIGGER_RE = re.compile(
    r"^(?P<trigger>save\s+(?:it|this)|remember\s+(?:this|that)|store\s+this\s+in\s+memory|note\s+this\s+down)\b",
    re.IGNORECASE,
)
_LEADING_SEP_RE = re.compile(r"^[\s:\-—,;]+")


class SaveIntentDecision(BaseModel):
    allowed: bool
    trigger_phrase: str | None = None
    extracted_content: str = ""
    reason: str = ""


class SaveIntentGuard:
    """Allows memory writes only on anchored explicit user save commands."""

    def evaluate(
        self,
        utterance: str,
        explicit_content: str | None = None,
    ) -> SaveIntentDecision:
        if not isinstance(utterance, str) or not utterance.strip():
            return SaveIntentDecision(
                allowed=False,
                trigger_phrase=None,
                extracted_content="",
                reason="Empty utterance.",
            )

        raw = utterance.strip()
        if raw.endswith("?") or _INTERROGATIVE_PREFIX_RE.match(raw):
            return SaveIntentDecision(
                allowed=False,
                trigger_phrase=None,
                extracted_content="",
                reason="Interrogative utterance is not an explicit save command.",
            )

        remaining = raw
        wake_match = _WAKE_PREFIX_RE.match(remaining)
        if wake_match:
            remaining = remaining[wake_match.end() :].strip()

        polite_match = _POLITE_PREFIX_RE.match(remaining)
        if polite_match:
            remaining = remaining[polite_match.end() :].strip()

        if not remaining:
            return SaveIntentDecision(
                allowed=False,
                trigger_phrase=None,
                extracted_content="",
                reason="No save command after prefix.",
            )

        if remaining.endswith("?") or _INTERROGATIVE_PREFIX_RE.match(remaining):
            return SaveIntentDecision(
                allowed=False,
                trigger_phrase=None,
                extracted_content="",
                reason="Interrogative utterance is not an explicit save command.",
            )

        trigger_match = _TRIGGER_RE.match(remaining)
        if not trigger_match:
            return SaveIntentDecision(
                allowed=False,
                trigger_phrase=None,
                extracted_content="",
                reason="No anchored explicit save trigger found.",
            )

        trigger_phrase = " ".join(trigger_match.group("trigger").lower().split())
        after_trigger = _LEADING_SEP_RE.sub("", remaining[trigger_match.end() :]).strip()

        if explicit_content is not None and explicit_content.strip():
            content = explicit_content.strip()
        else:
            content = after_trigger

        if not content:
            return SaveIntentDecision(
                allowed=False,
                trigger_phrase=trigger_phrase,
                extracted_content="",
                reason="Explicit save trigger matched, but no content to save was provided.",
            )

        return SaveIntentDecision(
            allowed=True,
            trigger_phrase=trigger_phrase,
            extracted_content=content,
            reason="Explicit save intent confirmed.",
        )
