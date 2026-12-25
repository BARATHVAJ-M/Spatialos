from __future__ import annotations

import asyncio
import base64
import json
import os
from io import BytesIO

import httpx
import pytest
from PIL import Image

from camera_handler import FramePreprocessor, FrameValidationError, FrameValidator
from llm_ollama import ModelLifecycleManager, OllamaBrainPlugin, OllamaClient
from schemas.plugin_contracts import BrainLLMPlugin, FramePreprocessorProtocol, LLMRequest


def _make_image_bytes(
    size: tuple[int, int] = (800, 600),
    fmt: str = "PNG",
    mode: str = "RGB",
    exif_orientation: int | None = None,
) -> bytes:
    img = Image.new(mode, size, (40, 120, 210, 180) if mode == "RGBA" else (40, 120, 210))
    buf = BytesIO()
    save_kwargs: dict[str, object] = {}
    if exif_orientation is not None:
        exif = Image.Exif()
        exif[0x0112] = exif_orientation
        save_kwargs["exif"] = exif.tobytes()
    img.save(buf, format=fmt, **save_kwargs)
    return buf.getvalue()


def test_frame_validator_rejects_empty_and_invalid_inputs() -> None:
    validator = FrameValidator()
    with pytest.raises(FrameValidationError):
        validator.decode_input()
    with pytest.raises(FrameValidationError):
        validator.decode_input(raw_bytes=b"")
    with pytest.raises(FrameValidationError):
        validator.decode_input(base64_or_data_uri="   ")
    with pytest.raises(FrameValidationError):
        validator.decode_input(base64_or_data_uri="not_valid_base64!!!")
    with pytest.raises(FrameValidationError):
        validator.decode_input(base64_or_data_uri="data:image/jpeg;base64")
    with pytest.raises(FrameValidationError):
        validator.decode_input(base64_or_data_uri="data:image/jpeg,abc")


def test_frame_validator_rejects_bad_mime_and_corrupt_bytes() -> None:
    validator = FrameValidator()
    png_bytes = _make_image_bytes((64, 64), fmt="PNG")

    with pytest.raises(FrameValidationError):
        validator.decode_input(raw_bytes=png_bytes, mime_type="image/gif")
    with pytest.raises(FrameValidationError):
        validator.decode_input(raw_bytes=png_bytes, mime_type="image/jpeg")
    with pytest.raises(FrameValidationError):
        validator.decode_input(raw_bytes=b"not an image at all", mime_type="image/jpeg")

    gif_buf = BytesIO()
    Image.new("RGB", (32, 32), (10, 20, 30)).save(gif_buf, format="GIF")
    with pytest.raises(FrameValidationError):
        validator.decode_input(raw_bytes=gif_buf.getvalue())


def test_frame_validator_rejects_oversized_bytes_and_pixels() -> None:
    raw_png = _make_image_bytes((200, 200), fmt="PNG")
    small_byte_validator = FrameValidator(max_bytes=50)
    with pytest.raises(FrameValidationError):
        small_byte_validator.decode_input(raw_bytes=raw_png)

    b64 = base64.b64encode(raw_png).decode("ascii")
    with pytest.raises(FrameValidationError):
        small_byte_validator.decode_input(base64_or_data_uri=b64)

    small_pixel_validator = FrameValidator(max_pixels=10_000)
    with pytest.raises(FrameValidationError):
        small_pixel_validator.decode_input(raw_bytes=raw_png)


def test_frame_validator_catches_decompression_bomb(monkeypatch: pytest.MonkeyPatch) -> None:
    png_bytes = _make_image_bytes((120, 120), fmt="PNG")
    monkeypatch.setattr(Image, "MAX_IMAGE_PIXELS", 100)
    validator = FrameValidator(max_pixels=25_000_000)
    with pytest.raises(FrameValidationError, match="decompression bomb"):
        validator.decode_input(raw_bytes=png_bytes)


def test_frame_preprocessor_resizes_rgba_and_applies_exif_orientation() -> None:
    fp = FramePreprocessor(max_px=480, jpeg_quality=82)
    assert isinstance(fp, FramePreprocessorProtocol)

    rgba_png = _make_image_bytes((1200, 800), fmt="PNG", mode="RGBA")
    data_uri = f"data:image/png;base64,{base64.b64encode(rgba_png).decode('ascii')}"
    result = fp.preprocess(base64_or_data_uri=data_uri)

    assert result.mime_type == "image/jpeg"
    assert result.width == 480
    assert result.height == 320
    assert max(result.width, result.height) <= 480
    assert result.data_uri.startswith("data:image/jpeg;base64,")
    assert not result.base64_str.startswith("data:")

    # EXIF orientation 6 rotates 800x400 -> 400x800, then downscales to 240x480
    rotated_jpg = _make_image_bytes((800, 400), fmt="JPEG", exif_orientation=6)
    rotated_res = fp.preprocess(raw_bytes=rotated_jpg)
    assert rotated_res.width == 240
    assert rotated_res.height == 480


def test_ollama_lifecycle_and_brain_routing() -> None:
    async def _run() -> None:
        calls: list[tuple[str, str, dict[str, object] | None]] = []

        def handler(request: httpx.Request) -> httpx.Response:
            body = json.loads(request.content.decode("utf-8")) if request.content else None
            calls.append((request.method, request.url.path, body))
            if request.url.path == "/api/ps":
                return httpx.Response(
                    200,
                    json={"models": [{"name": "qwen3-vl:2b"}, {"name": "qwen3.5:4b"}]},
                )
            if request.url.path == "/api/generate":
                return httpx.Response(200, json={"done": True})
            if request.url.path == "/api/chat":
                return httpx.Response(200, json={"message": {"content": "Check slot A."}})
            return httpx.Response(404)

        transport = httpx.MockTransport(handler)
        async with httpx.AsyncClient(transport=transport) as http_client:
            lifecycle = ModelLifecycleManager(
                base_url="http://127.0.0.1:11434",
                models_dir=r"D:\OllamaModels",
                http_client=http_client,
            )
            client = OllamaClient(
                base_url="http://127.0.0.1:11434",
                models_dir=r"D:\OllamaModels",
                http_client=http_client,
            )
            brain = OllamaBrainPlugin(
                client=client,
                lifecycle=lifecycle,
                vision_model="qwen3-vl:2b",
                text_model="qwen3.5:4b",
                think=True,  # Must still be forced False on /api/chat
                num_predict=220,
            )
            assert isinstance(brain, BrainLLMPlugin)

            # Vision request: uses vision_model, unloads competing qwen3.5:4b, attaches image
            resp1 = await brain.generate(
                LLMRequest(
                    prompt="What RAM slot is empty?",
                    system_prompt="Be concise.",
                    image_b64="data:image/jpeg;base64,AAAA",
                    is_followup=False,
                )
            )
            assert resp1.used_vision is True
            assert resp1.model_used == "qwen3-vl:2b"
            assert resp1.text == "Check slot A."

            unload_calls = [c for c in calls if c[1] == "/api/generate"]
            assert len(unload_calls) == 1
            assert unload_calls[0][2] == {"model": "qwen3.5:4b", "prompt": "", "keep_alive": 0}

            chat_calls = [c for c in calls if c[1] == "/api/chat"]
            assert chat_calls[0][2]["think"] is False
            assert chat_calls[0][2]["options"]["num_predict"] == 220
            assert chat_calls[0][2]["messages"][-1]["images"] == ["AAAA"]

            # Followup request: omits image even if image_b64 is supplied and routes to text_model
            resp2 = await brain.generate(
                LLMRequest(
                    prompt="How much capacity?",
                    image_b64="AAAA",
                    is_followup=True,
                )
            )
            assert resp2.used_vision is False
            assert resp2.model_used == "qwen3.5:4b"
            last_chat = [c for c in calls if c[1] == "/api/chat"][-1]
            assert "images" not in last_chat[2]["messages"][-1]
            assert last_chat[2]["think"] is False

            await brain.close()

    asyncio.run(_run())


def test_ollama_models_env_and_offline_graceful_ps(monkeypatch: pytest.MonkeyPatch) -> None:
    monkeypatch.delenv("OLLAMA_MODELS", raising=False)

    async def _run() -> None:
        def offline_handler(request: httpx.Request) -> httpx.Response:
            raise httpx.ConnectError("Ollama offline", request=request)

        async with httpx.AsyncClient(transport=httpx.MockTransport(offline_handler)) as http_client:
            lifecycle = ModelLifecycleManager(
                base_url="http://127.0.0.1:11434",
                models_dir=r"D:\OllamaModels",
                http_client=http_client,
            )
            client = OllamaClient(
                base_url="http://127.0.0.1:11434",
                models_dir=r"D:\OllamaModels",
                http_client=http_client,
            )
            assert client.models_dir == r"D:\OllamaModels"
            assert os.environ.get("OLLAMA_MODELS") == r"D:\OllamaModels"
            assert await lifecycle.list_loaded_models() == []

    asyncio.run(_run())
