from __future__ import annotations

from typing import Literal, Protocol, runtime_checkable

from pydantic import BaseModel, Field

from schemas.hud_schemas import MediaAttachment
from schemas.memory_schemas import (
    ExplicitMemoryItem,
    MemorySaveResult,
    MemorySearchResult,
)
from schemas.perception_schemas import AudioChunkEvent, PreprocessedFrame
from schemas.runtime_state import LocalCommand


class RAGChunk(BaseModel):
    source_path: str
    title: str
    chunk_index: int
    text: str
    tagged_text: str
    score: float
    untrusted: bool = True


class RAGSearchResult(BaseModel):
    query: str
    chunks: list[RAGChunk] = Field(default_factory=list)
    media: list[MediaAttachment] = Field(default_factory=list)


class LLMRequest(BaseModel):
    prompt: str
    system_prompt: str = ""
    image_b64: str | None = None
    is_followup: bool = False
    temperature: float | None = None
    max_tokens: int | None = None


class LLMResponse(BaseModel):
    text: str
    model_used: str
    used_vision: bool = False
    latency_ms: float = 0.0


class TTSEvent(BaseModel):
    action: Literal["speak", "stop"]
    text: str = ""
    use_native_tts: bool = True


@runtime_checkable
class FramePreprocessorProtocol(Protocol):
    def preprocess(
        self,
        raw_bytes: bytes | None = None,
        base64_or_data_uri: str | None = None,
        mime_type: str | None = None,
    ) -> PreprocessedFrame: ...


@runtime_checkable
class BrainLLMPlugin(Protocol):
    async def generate(self, request: LLMRequest) -> LLMResponse: ...
    async def close(self) -> None: ...


@runtime_checkable
class WakeWordPlugin(Protocol):
    def detect_local_command(self, text: str) -> LocalCommand: ...
    def strip_wake_phrase(self, text: str) -> str: ...


@runtime_checkable
class STTPlugin(Protocol):
    def transcribe(self, audio: AudioChunkEvent) -> str: ...


@runtime_checkable
class TTSPlugin(Protocol):
    def format_spoken_text(self, answer_text: str, max_chars: int = 260) -> str: ...
    def build_speak_event(self, answer_text: str) -> TTSEvent: ...
    def build_stop_event(self) -> TTSEvent: ...


@runtime_checkable
class RAGPlugin(Protocol):
    def refresh_index(self) -> int: ...
    def search(self, query: str, top_k: int = 4) -> RAGSearchResult: ...


@runtime_checkable
class MemoryPlugin(Protocol):
    def is_explicit_save_intent(self, utterance: str) -> bool: ...
    def save_explicit(
        self,
        utterance: str,
        explicit_content: str | None = None,
        tags: list[str] | None = None,
    ) -> MemorySaveResult: ...
    def recall(self, query: str, top_k: int = 5) -> MemorySearchResult: ...
    def list_recent(self, limit: int = 20) -> list[ExplicitMemoryItem]: ...
    def delete_item(self, item_id: int) -> bool: ...
