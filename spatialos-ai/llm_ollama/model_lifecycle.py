from __future__ import annotations

import logging
import os

import httpx

logger = logging.getLogger(__name__)


class ModelLifecycleManager:
    """Ensures at most one Ollama model remains loaded in RAM at any time."""

    def __init__(
        self,
        base_url: str,
        models_dir: str = r"D:\OllamaModels",
        keep_alive: str = "2m",
        http_client: httpx.AsyncClient | None = None,
    ) -> None:
        self.base_url = base_url.rstrip("/")
        self.models_dir = models_dir
        self.keep_alive = keep_alive
        if models_dir:
            os.environ["OLLAMA_MODELS"] = models_dir
        self._owns_client = http_client is None
        self._client = (
            http_client
            if http_client is not None
            else httpx.AsyncClient(base_url=self.base_url, timeout=10.0)
        )

    async def list_loaded_models(self) -> list[str]:
        try:
            resp = await self._client.get(f"{self.base_url}/api/ps")
            resp.raise_for_status()
            payload = resp.json()
        except httpx.HTTPError as exc:
            logger.debug("Unable to query Ollama /api/ps: %s", exc)
            return []
        except ValueError as exc:
            logger.warning("Malformed JSON from Ollama /api/ps: %s", exc)
            return []

        models = payload.get("models", [])
        names: list[str] = []
        if isinstance(models, list):
            for entry in models:
                if isinstance(entry, dict):
                    name = entry.get("name") or entry.get("model")
                    if isinstance(name, str) and name.strip():
                        names.append(name.strip())
        return names

    async def unload_model(self, model_name: str) -> None:
        resp = await self._client.post(
            f"{self.base_url}/api/generate",
            json={"model": model_name, "prompt": "", "keep_alive": 0},
        )
        resp.raise_for_status()

    async def ensure_single_model(self, target_model: str) -> list[str]:
        loaded = await self.list_loaded_models()
        unloaded: list[str] = []
        seen: set[str] = set()
        for model_name in loaded:
            if model_name == target_model or model_name in seen:
                continue
            seen.add(model_name)
            try:
                await self.unload_model(model_name)
                unloaded.append(model_name)
            except httpx.HTTPError as exc:
                logger.warning("Failed to unload competing model '%s': %s", model_name, exc)
        return unloaded

    async def close(self) -> None:
        if self._owns_client:
            await self._client.aclose()
