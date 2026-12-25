from __future__ import annotations

import os
from typing import Any

import httpx


class OllamaClient:
    """Async Ollama /api/chat client enforcing think=False and token caps."""

    def __init__(
        self,
        base_url: str,
        models_dir: str,
        timeout_sec: float = 45.0,
        http_client: httpx.AsyncClient | None = None,
    ) -> None:
        self.base_url = base_url.rstrip("/")
        self.models_dir = models_dir
        self.timeout_sec = float(timeout_sec)
        if models_dir:
            os.environ["OLLAMA_MODELS"] = models_dir
        self._owns_client = http_client is None
        self._client = (
            http_client
            if http_client is not None
            else httpx.AsyncClient(base_url=self.base_url, timeout=self.timeout_sec)
        )

    async def chat(
        self,
        model: str,
        messages: list[dict[str, Any]],
        *,
        think: bool = False,
        num_predict: int = 220,
        temperature: float = 0.2,
        keep_alive: str = "2m",
    ) -> str:
        del think  # Enforced False for low-latency HUD inference
        payload: dict[str, Any] = {
            "model": model,
            "messages": messages,
            "stream": False,
            "think": False,
            "keep_alive": keep_alive,
            "options": {
                "num_predict": int(num_predict),
                "temperature": float(temperature),
            },
        }
        try:
            resp = await self._client.post(f"{self.base_url}/api/chat", json=payload)
            resp.raise_for_status()
        except httpx.ConnectError as exc:
            raise ConnectionError(
                f"Local AI (Ollama) is not running at {self.base_url}. Start Ollama and try again."
            ) from exc
        except httpx.TimeoutException as exc:
            raise TimeoutError(
                f"Local AI (Ollama) timed out after {self.timeout_sec:.0f}s."
            ) from exc
        data = resp.json()
        if isinstance(data, dict):
            message = data.get("message")
            if isinstance(message, dict) and isinstance(message.get("content"), str):
                return message["content"]
            if isinstance(data.get("response"), str):
                return data["response"]
        return ""

    async def close(self) -> None:
        if self._owns_client:
            await self._client.aclose()
