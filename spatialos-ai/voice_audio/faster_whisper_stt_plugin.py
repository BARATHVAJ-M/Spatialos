from __future__ import annotations

from typing import Any

import numpy as np

from schemas.perception_schemas import AudioChunkEvent


class FasterWhisperSTTPlugin:
    def __init__(
        self,
        model_size: str = "tiny",
        device: str = "cpu",
        compute_type: str = "int8",
        language: str = "en",
        model: Any = None,
    ) -> None:
        self._model_size = model_size
        self._device = device
        self._compute_type = compute_type
        self._language = (language or "").strip()
        self._model = model

    def _get_model(self) -> Any:
        if self._model is None:
            from faster_whisper import WhisperModel

            try:
                self._model = WhisperModel(
                    self._model_size,
                    device=self._device,
                    compute_type=self._compute_type,
                    local_files_only=True,
                )
            except Exception:
                self._model = WhisperModel(
                    self._model_size,
                    device=self._device,
                    compute_type=self._compute_type,
                )
        return self._model

    def transcribe(self, audio: AudioChunkEvent) -> str:
        pcm_bytes = audio.pcm_bytes
        if not pcm_bytes or len(pcm_bytes) < 2:
            return ""

        usable_len = len(pcm_bytes) - (len(pcm_bytes) % 2)
        if usable_len <= 0:
            return ""

        samples_int16 = np.frombuffer(pcm_bytes[:usable_len], dtype="<i2")
        if audio.channels > 1 and len(samples_int16) >= audio.channels:
            trimmed = len(samples_int16) - (len(samples_int16) % audio.channels)
            samples_int16 = (
                samples_int16[:trimmed]
                .reshape(-1, audio.channels)
                .mean(axis=1)
            )

        samples_f32 = (samples_int16.astype(np.float32) / 32768.0).clip(-1.0, 1.0)
        if samples_f32.size == 0:
            return ""

        model = self._get_model()
        transcribe_kwargs: dict[str, Any] = {
            "beam_size": 1,
            "task": "transcribe",
            "condition_on_previous_text": False,
        }
        if self._language:
            transcribe_kwargs["language"] = self._language
        try:
            segments, _info = model.transcribe(samples_f32, **transcribe_kwargs)
        except TypeError:
            segments, _info = model.transcribe(samples_f32, beam_size=1)
        parts = [str(getattr(seg, "text", "")).strip() for seg in segments]
        return " ".join(part for part in parts if part).strip()
