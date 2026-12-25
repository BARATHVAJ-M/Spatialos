from __future__ import annotations

import time
from typing import Any

from llm_ollama.model_lifecycle import ModelLifecycleManager
from llm_ollama.ollama_client import OllamaClient
from schemas.plugin_contracts import LLMRequest, LLMResponse


def _strip_data_uri_prefix(b64_or_uri: str) -> str:
    text = b64_or_uri.strip()
    if text.lower().startswith("data:") and "," in text:
        return text.split(",", 1)[1].strip()
    return text


class OllamaBrainPlugin:
    """BrainLLMPlugin routing vision vs text queries with single-model RAM discipline."""

    def __init__(
        self,
        client: OllamaClient,
        lifecycle: ModelLifecycleManager,
        vision_model: str = "qwen3.5:4b",
        text_model: str = "qwen3.5:4b",
        think: bool = False,
        num_predict: int = 220,
        temperature: float = 0.2,
        keep_alive: str = "2m",
    ) -> None:
        self.client = client
        self.lifecycle = lifecycle
        self.vision_model = vision_model
        self.text_model = text_model
        self.think = bool(think)
        self.num_predict = int(num_predict)
        self.temperature = float(temperature)
        self.keep_alive = keep_alive

    async def generate(self, request: LLMRequest) -> LLMResponse:
        use_vision = bool(request.image_b64 and request.image_b64.strip()) and not request.is_followup
        selected_model = self.vision_model if use_vision else self.text_model

        await self.lifecycle.ensure_single_model(selected_model)

        messages: list[dict[str, Any]] = []
        if request.system_prompt and request.system_prompt.strip():
            messages.append({"role": "system", "content": request.system_prompt.strip()})

        user_msg: dict[str, Any] = {"role": "user", "content": request.prompt}
        if use_vision and request.image_b64 is not None:
            user_msg["images"] = [_strip_data_uri_prefix(request.image_b64)]
        messages.append(user_msg)

        effective_temp = (
            float(request.temperature) if request.temperature is not None else self.temperature
        )
        effective_max_tokens = (
            int(request.max_tokens) if request.max_tokens is not None else self.num_predict
        )

        start = time.perf_counter()
        reply = await self.client.chat(
            model=selected_model,
            messages=messages,
            think=False,
            num_predict=effective_max_tokens,
            temperature=effective_temp,
            keep_alive=self.keep_alive,
        )
        latency_ms = (time.perf_counter() - start) * 1000.0

        return LLMResponse(
            text=reply.strip(),
            model_used=selected_model,
            used_vision=use_vision,
            latency_ms=latency_ms,
        )

    async def close(self) -> None:
        await self.client.close()
        await self.lifecycle.close()
