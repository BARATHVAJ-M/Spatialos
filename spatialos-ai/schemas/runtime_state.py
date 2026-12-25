from __future__ import annotations

from enum import Enum


class AssistantState(str, Enum):
    SLEEPING = "SLEEPING"
    CAPTURING = "CAPTURING"
    THINKING = "THINKING"
    SPEAKING = "SPEAKING"
    FOLLOWUP = "FOLLOWUP"


class LocalCommand(str, Enum):
    NONE = "none"
    WAKE = "wake"
    SLEEP = "sleep"
    STOP_SPEAKING = "stop_speaking"
    CLOSE_BOX = "close_box"
    CANCEL = "cancel"
    NEW_CHAT = "new_chat"
    PREV_CHAT = "prev_chat"
    NEW_SCAN = "new_scan"
    CAPTURE_AND_SAVE = "capture_and_save"
    OPEN_CHAT = "open_chat"
    HIDE_CHAT = "hide_chat"
    OPEN_MEDIA = "open_media"
    HIDE_MEDIA = "hide_media"
    SHOW_MEDIA = "show_media"
    SHOW_TEXT = "show_text"
    NEXT_MEDIA = "next_media"
    PREV_MEDIA = "prev_media"
    SCROLL_DOWN = "scroll_down"
    SCROLL_UP = "scroll_up"
