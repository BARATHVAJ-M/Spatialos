# SpatialOS-AI

SpatialOS-AI is a modular, plugin-driven XR Assistant platform that splits lightweight real-time edge I/O (fullscreen live camera, translucent glass HUD, microphone streaming, and native speaker voice) from heavy local intelligence (wake word detection, offline speech-to-text, explicit-only memory, multimodal RAG, local vision-language reasoning via Ollama, and bounded web search).

---

## Architecture Overview

- **Edge Client (`device_clients/android_xr_shell/` + `ui_hud/`)**: Fullscreen live camera (`CameraX`) with a translucent glassmorphic Mini HUD Box, microphone PCM streaming, and native Android `TextToSpeech` (`SpatialAudio` bridge). In `SLEEPING` mode, the HUD box hides so the live camera remains 100% unobscured.
- **Transport (`connection/`)**: FastAPI REST endpoints (`/api/spatial/ask`, `/api/rag/upload`, `/api/memory`, `/media/*`) and full-duplex WebSocket `/ws/live-hud`, plus USB `adb reverse` setup scripts.
- **Pluggable Intelligence (`plugin_registry/` + `schemas/`)**:
  - `BrainLLMPlugin` (`llm_ollama/`): Local Ollama vision + text routing, keeping at most 1 model loaded in RAM at any time.
  - `WakeWordPlugin` (`voice_audio/`): `"Hey Spatial"` wake detection + instant zero-LLM local commands (`"sleep"`, `"stop speaking"`, `"close box"`, `"cancel"`).
  - `STTPlugin` (`voice_audio/`): Offline `faster-whisper` transcription.
  - `TTSPlugin` (`voice_audio/`): Clean spoken summary formatting & native edge TTS dispatch.
  - `RAGPlugin` (`rag_system/`): Document (`.pdf`, `.md`, `.txt`) + Media (`.png`, `.jpg`, `.svg`, `.gif`, `.mp4`) vault retrieval.
  - `MemoryPlugin` (`memory_system/`): Strictly explicit-only persistence (`"save it"`, `"remember this"`).
  - `Tools & Agents` (`tools_and_agents/`): Bounded ReAct/tool loop (`max_tool_hops = 3`) with DuckDuckGo search (`ddgs`).
  - `Safety Guard` (`safety_guard/`): Path traversal/symlink/junction protection (`PathGuard`), SSRF protection (`NetworkGuard`), and tool bounds (`ActionPolicy`).

---

## Prerequisites & Environment Setup

1. **Python 3.14+** and **Ollama** installed locally.
2. **Configure Ollama Models Directory**:
   Set `OLLAMA_MODELS=D:\OllamaModels` in your environment (or copy `config/.env.example` to `.env`).
   Ensure your local models are pulled (e.g. `qwen3.5:4b`).
3. **Install Python Dependencies**:
   ```powershell
   py -m pip install -r "d:\AR app\APP-1\spatialos-ai\requirements.txt"
   ```
4. **Start the SpatialOS-AI Backend**:
   ```powershell
   cd "d:\AR app\APP-1\spatialos-ai"
   py main.py
   ```
   The server starts on `http://127.0.0.1:8000` by default.

---

## Swapping Plugins via Configuration

Every core capability is wired through `plugin_registry/loader.py` using `@runtime_checkable` protocols in `schemas/plugin_contracts.py`.

To swap an implementation (for example, moving from laptop Ollama to an on-device runtime or a different STT engine):
1. Implement the matching protocol from `schemas/plugin_contracts.py` (e.g., `BrainLLMPlugin`, `STTPlugin`, `RAGPlugin`, `MemoryPlugin`, `WakeWordPlugin`, `TTSPlugin`).
2. Register your factory in `plugin_registry/loader.py` under the category name and new plugin ID:
   ```python
   registry.register("brain_llm", "my_custom_llm", my_factory)
   ```
3. Update the single plugin ID line in `config/settings.yaml`:
   ```yaml
   plugins:
     brain_llm: "my_custom_llm"
   ```
No changes to the HUD, WebSocket protocol, or Android XR shell are required.

---

## USB Tunnel & Android XR Shell Setup

### 1. Forward Port 8000 Over USB (`adb reverse`)
Connect your Android device with USB debugging enabled and run:
```powershell
adb reverse tcp:8000 tcp:8000
```
Or use the helper script in `connection/usb_bridge.ps1`. This lets the Android shell load `http://127.0.0.1:8000/` directly over USB without exposing the server to external networks.

### 2. Build the Standalone Android XR Shell APK
```powershell
Push-Location "d:\AR app\APP-1\spatialos-ai\device_clients\android_xr_shell"
.\gradlew.bat assembleDebug
Pop-Location
```
The compiled APK is output to:
`d:\AR app\APP-1\spatialos-ai\device_clients\android_xr_shell\app\build\outputs\apk\debug\app-debug.apk`

### 3. Install & Run on Device
```powershell
adb install -r "d:\AR app\APP-1\spatialos-ai\device_clients\android_xr_shell\app\build\outputs\apk\debug\app-debug.apk"
```
Grant Camera and Microphone permissions when prompted. Tap the screen or say **"Hey Spatial"** to ask a question about what is in view.

---

## Running Automated Tests

```powershell
py -m pytest "d:\AR app\APP-1\spatialos-ai\tests" -v
```
