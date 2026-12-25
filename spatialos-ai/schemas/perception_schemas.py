from __future__ import annotations

from typing import Literal

from pydantic import BaseModel, Field


class FramePayload(BaseModel):
    image_bytes: bytes | None = None
    image_b64: str | None = None
    mime_type: str = "image/jpeg"
    width: int = 0
    height: int = 0


class PreprocessedFrame(BaseModel):
    jpeg_bytes: bytes
    base64_str: str
    data_uri: str
    width: int
    height: int
    mime_type: Literal["image/jpeg"] = "image/jpeg"


class AudioChunkEvent(BaseModel):
    pcm_bytes: bytes
    sample_rate: int = 16000
    channels: int = 1
    sample_width_bytes: int = 2


class AssistantQueryRequest(BaseModel):
    query_text: str
    image_b64: str | None = None
    is_followup: bool = False
    trigger: Literal["tap", "wake_word", "followup", "api"] = "api"
    chat_history: list[dict[str, str]] = Field(default_factory=list)
