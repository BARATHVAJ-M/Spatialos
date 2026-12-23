# SpatialOS Inside EUNICE — Master Implementation Plan

## Goal Description

Build **SpatialOS Guide Mode** inside **`EUNICE`** (`D:\AR app\FALLEN ANGEL\eunice`) as a **completely isolated, toggleable, module-based feature** that turns your laptop + rooted Redmi 9 (over USB + `scrcpy`) into a **Meta Ray-Ban-style on-the-spot 1-frame spatial assistant**:

1. **Normal `EUNICE` stays 100% untouched** when **SpatialOS Mode is OFF**.
2. Clicking **SpatialOS Mode ON** switches cleanly to the dedicated **SpatialOS Dark HUD UI**, **cuts off all non-essential `EUNICE` background jobs & idle chat models**, and gives 100% of CPU & RAM to SpatialOS.
3. **100% Stateless On-the-Spot Response (Zero Chat / Zero History):** Every scan is independent. No chat sidebar, no conversation database writes, and no memory-recall latency. You point the phone camera at an object, ask 1 question / tap **Scan**, capture **1 sharp frame**, send `[This 1 Frame + This Question + Pre-Loaded Object Guide]` straight to the local Ollama Vision model, and immediately render the **2D Annotated Plane**:
   - The sharp captured frame with a **locked Arrow + Target Ring at `(x, y)`**
   - A **pre-loaded Reference Image / diagram** of that part
   - Clear **On-the-Spot Guide text + Safety Warning badge**
4. **Zero Code Duplication:** Reuses `EUNICE`'s existing `OllamaClient`, `LifecycleManager`, `SchedulerWorker`, `Settings`, `OS` telemetry, and FastAPI server (while skipping `ChatService`, `conversations` history, and vector memory entirely during SpatialOS scans for maximum speed).
5. **Beginner-Friendly Module Architecture:** Every SpatialOS capability lives in its own single-responsibility folder inside `eunice/spatialos/` with crystal-clear file, class, function, and variable names.

---

## 1. Laptop Hardware, Ollama & Vision Model Analysis (Zero-Lag Plan)

### Verified System Audit
| Component | Observed Reality on This Laptop | Impact on SpatialOS |
| :--- | :--- | :--- |
| **CPU** | AMD Ryzen 5 7520U (4 cores, 8 logical threads) | Capable of 1-frame CPU inference with 2B–4B quantized models; slow for continuous video. |
| **RAM** | **15.24 GB** total physical memory | Plenty for **one** 2B–4B model (`~2–4.5 GB`), **NOT** for two models + background Chrome/Unity. |
| **GPU** | Integrated AMD Radeon(TM) Graphics | Runs Ollama locally (primarily system RAM / iGPU offload depending on Ollama runtime). |
| **Disk Space** | **`C:` = 11.14 GB free**, **`D:` = 79.51 GB free** | **CRITICAL:** Pulling models onto `C:` risks filling `C:` and causing severe Windows swap lag! |
| **Ollama (`0.40.21`)** | Installed: **`qwen3.5:4b` (3.3 GB)** & **`nomic-embed-text:latest` (274 MB)** | Live `/api/show` confirmed **`qwen3.5:4b` ALREADY supports `completion`, `vision`, `tools`, and `thinking`**. |
| **Python (`3.14`)** | `fastapi 0.141.1`, `uvicorn 0.49.0`, `pydantic 2.13.4`, `httpx 0.28.1`, `pillow 12.2.0`, `psutil 7.2.2` | **All required Python libraries are already installed** (no heavy pip bloat needed). |

### Which Vision Model Gives the Fastest, Best Results Without Lagging Your Laptop?

1. **Primary Immediate Choice (0 GB extra download): Existing `qwen3.5:4b` with `think: false` + Resized `512×512` Frames**
   - Your already-installed `qwen3.5:4b` supports **native vision**!
   - **Why it lagged before if slow:** `qwen3.5:4b` has `thinking` capability. Passing `"think": false` disables long hidden chain-of-thought reasoning tokens so answers come straight out cleanly.
   - Resizing camera frames to max `512px–640px` before sending cuts vision-encoder tokens drastically.

2. **Fastest Dedicated Vision Upgrade (Recommended after moving `OLLAMA_MODELS` to `D:`): `qwen3-vl:2b` (~1.1–1.9 GB)**
   - **Why `qwen3-vl:2b` beats `moondream` for SpatialOS:**
     - Small ~2B parameter footprint (fast vision prefill ~1–3s on modern multi-core CPUs, leaving ~10+ GB RAM free so your laptop stays responsive).
     - Unlike `moondream` (which is faster for plain captions but weak at structured coordinate JSON), **`qwen3-vl:2b` is natively trained for 2D grounding (`(x, y)` coordinates / bounding boxes + OCR + structured JSON output)**.
   - **Strict Disk Protection Rule:** Because `C:` only has `11.14 GB free`, we will test `qwen3.5:4b` (`think=false`) **first** (`0` extra disk used), and if you want faster inference with `qwen3-vl:2b`, move Ollama's storage directory (`OLLAMA_MODELS=D:\OllamaModels`) onto your `79.51 GB free` `D:` drive before running `ollama pull qwen3-vl:2b`.

3. **3 Laptop Anti-Lag Rules Built into Code:**
   - **Rule A (Single Active Model):** Never keep `nomic-embed-text`, chat `qwen3.5:4b`, and SpatialOS Vision loaded together. Entering SpatialOS Mode calls `LifecycleManager.flush_model(...)` on non-Spatial models.
   - **Rule B (RAM Guard Before Inference):** Check RAM via `EUNICE`'s existing `OSConnector` telemetry before analyzing heavy frames; resize images to max `640px` via `Pillow`.
   - **Rule C (Bounded Context & Non-Thinking Mode):** Always use `num_ctx: 2048` (smaller than 4096 for faster Vision KV cache), `think: false`, and explicit `keep_alive: "3m"` while active (flushed immediately on exit).

---

## 2. Use-Case Analysis: "Stateless On-the-Spot 1-Frame Spatial Guide"

Instead of burning CPU/battery with continuous video OR slowing down prompts with chat history, SpatialOS Mode executes an **instant, stateless 1-Frame Spatial Inspection**:

1. **Aim & Ask (Zero History Overhead):** Operator points Redmi 9 at an object (e.g., laptop side ports / internal board / router), optionally picks a pre-loaded object profile (or lets AI auto-match from catalog), types or taps a quick question (e.g., *"Where do I plug USB-C power?"*). **No prior chat messages or history are attached.**
2. **Capture 1 Sharp Frame:** One clean snapshot (`<= 640px`) is sent to `EUNICE`'s `camera_feed/` module.
3. **Pre-Loaded Context + Instant Vision Grounding:** `guide_catalog/` injects ONLY the selected object's compact pre-loaded parts list & safety note (no conversation history, no embedding queries). `vision_brain/` calls Ollama Vision (`json_mode=True`, `think=False`) to locate the exact target part coordinates `(x, y)` in `[0..1]` and answer that single shot on the spot.
4. **2D Annotated Plane Output:** `overlay_renderer/` replaces the previous frame in memory with the new result and renders:
   - The **frozen crisp snapshot** with a **glowing vector Arrow + Target Ring locked to exact `(x, y)`** (0 drift!)
   - A **Pre-Loaded Reference Diagram Image** (close-up showing correct cable/bolt/orientation)
   - **Direct Answer Card + Safety Badge + Spoken Audio (optional TTS)** — zero chat bubbles, zero history drawer.

---

## 3. Rooted Redmi 9 (`armeabi-v7a`) Over USB: Termux vs. Phone Browser + `scrcpy`

Because you have **root + unlocked bootloader + Termux** on `Redmi 9`, a broken phone screen, and `scrcpy 5.0.1` on this laptop:

| Method on Redmi 9 | How It Works | Latency & Reliability | Verdict |
| :--- | :--- | :--- | :--- |
| **A. USB `adb reverse` + Phone Chrome HUD (`http://127.0.0.1:8000/spatialos/`) mirrored in `scrcpy`** | `adb reverse tcp:8000 tcp:8000` makes phone Chrome treat `127.0.0.1:8000` as a **Secure Context**, unlocking live camera `getUserMedia()` + 2D Arrow HUD directly inside `scrcpy`! | **~50–100 ms shutter**, **zero Android background blocks**, full clickable UI in `scrcpy` | **PRIMARY (Best UI & Speed before APK)** |
| **B. Rooted Termux Python Script (`phone_bridge/termux_phone_client.py`)** | Termux runs `termux-wake-lock` + `termux-camera-photo` (with `su` exemption) and `POST`s the captured JPEG to `http://127.0.0.1:8000/api/spatial/frame/analyze` over USB (`adb reverse`), while `scrcpy` / laptop displays the 2D Arrow result UI. | **1–3s cold shutter delay per shot**; Android 10–12 blocks `termux-camera-photo` if Termux/screen sleeps (produces 0-byte files). | **INCLUDED AS MODULAR DRIVER** (for CLI/Termux-triggered headless capture) |
| **C. `scrcpy --video-source=camera` (v5.0.1)** | Streams phone camera straight into laptop. | Requires **Android 12+** on Redmi 9 (blocked on Android 10/11 MIUI). | **OPTIONAL** if Redmi 9 runs Android 12+ custom ROM |
| **D. Laptop Webcam / Local Test Photo Fallback** | Built right into `/spatialos/` UI so you can test every single code change in 2 seconds even without plugging in the phone. | Instant | **ALWAYS INCLUDED** |

**Why Modular Design Wins Here:** `camera_feed/` and `phone_bridge/` expose **one uniform HTTP endpoint** (`POST /api/spatial/frame/analyze`). Whether the photo comes from **Phone Chrome Camera (`scrcpy`)**, **Rooted Termux `termux_phone_client.py`**, **Laptop Webcam/File Drop**, or a **future Kotlin CameraX APK**, every module downstream (`guide_catalog`, `vision_brain`, `overlay_renderer`, `web_ui`) runs **100% identically**.

---

## 4. `EUNICE` Codebase Analysis & Zero-Duplication Reuse Map

Inspected directly inside `D:\AR app\FALLEN ANGEL\eunice\`:

| Existing `EUNICE` Module / Class | Verified File Path | How `spatialos/` Reuses It (NO Duplication) |
| :--- | :--- | :--- |
| **`OllamaClient`** (`_build_payload`, `generate_json`, `list_chat_models`, `is_healthy`) | `models/ollama_client.py` | Already forwards `messages` verbatim to Ollama `/api/chat`! Updating type hint `List[Dict[str, str]]` → `List[Dict[str, Any]]` lets `vision_brain/` call `app_runtime.ollama_client.generate_json(..., think_and_flush=False)` with `"images": [b64]` directly! |
| **`LifecycleManager.flush_model`** | `models/lifecycle_manager.py` | Reused directly by `mode_control/` to purge idle chat/embed models on SpatialOS enter, and purge vision model on SpatialOS exit. |
| **`AppRuntime`** (`app_runtime`) | `foundation/bootstrap/runtime.py` | Holds optional `spatialos_active: bool = False` + exposes shared `ollama_client`, `scheduler_worker`, `study_vault_service`. |
| **`SchedulerWorker`** (`start()`, `stop()`) | `core/scheduler/worker.py` | Reused verbatim! Entering SpatialOS Mode calls `await app_runtime.scheduler_worker.stop()`; exiting restarts it cleanly if `settings.scheduler.enabled`. |
| **`Settings` / `FeatureSettings`** | `foundation/config/manager.py` & `settings.yaml` | Add `enable_spatialos: bool = True` under `FeatureSettings` + `SpatialOSSettings` config block with safe defaults (old YAML files continue working cleanly). |
| **`OSConnector` telemetry (`get_telemetry`)** | `driver/container.py` | `mode_control/` calls `driver_container.execution_driver.execute_action(StepAction(tool_name="os", action="get_telemetry", ...))` instead of rewriting `psutil` code! |
| **`StudyVaultService` / `IAuditRepository`** | `core/documents/service.py`, `storage/factory.py` | Optional link: `guide_catalog/` can search approved `StudyVault` excerpts alongside local `catalog.json` manuals if needed. |
| **`FastAPI app` + Static UI mount** | `foundation/api/server.py`, `ui/index.html`, `ui/components/header.js` | Mounts `spatial_router` at `/api/spatial` and `spatialos/web_ui/` at `/spatialos` **before** `"/"`, guarded by `try/except ImportError` + `settings.features.enable_spatialos`. |

---

## 5. Independence & "Cut-Off" Isolation Guarantee

How we guarantee **each system runs independently without ever spoiling `EUNICE`**:

```mermaid
stateDiagram-v2
    [*] --> NormalEunice : Boot EUNICE (spatial_mode_active = False)
    
    state NormalEunice {
        [*] --> ActiveServices
        ActiveServices : Chat + Tasks + Study Vaults Active
        ActiveServices : SchedulerWorker Polling (5s)
        ActiveServices : qwen3.5:4b / nomic-embed-text Available
        ActiveServices : SpatialOS Frame Analysis Locked (409)
    }

    NormalEunice --> SwitchingOn : User clicks "SpatialOS" Toggle
    state SwitchingOn {
        [*] --> PauseBg : Stop SchedulerWorker + Reject New Chat/Tasks
        PauseBg --> FlushNormal : LifecycleManager.flush_model(chat + embed)
        FlushNormal --> VerifyDiskRam : Check RAM via OS get_telemetry
    }
    SwitchingOn --> SpatialOSActive : spatial_mode_active = True

    state SpatialOSActive {
        [*] --> ExclusiveVision
        ExclusiveVision : Chat / Tasks / Scheduler CUT OFF (503 Mode Active)
        ExclusiveVision : 100% Free RAM & CPU Dedicated to SpatialOS
        ExclusiveVision : 1-Frame Capture -> Catalog -> Vision -> 2D Arrow HUD (Stateless)
    }

    SpatialOSActive --> SwitchingOff : User clicks "Exit SpatialOS"
    state SwitchingOff {
        [*] --> FlushVision : LifecycleManager.flush_model(vision_model)
        FlushVision --> ResumeBg : Restart SchedulerWorker (if enabled)
    }
    SwitchingOff --> NormalEunice : spatial_mode_active = False
```

### Independent Fail-Safe Guarantees
1. **Plug-and-Play Removal:** If you set `features.enable_spatialos: false` in `settings.yaml`—or even delete the `spatialos/` folder—`EUNICE` catches `ImportError` safely, hides/disables SpatialOS, and boots 100% cleanly.
2. **Non-Invasive Route Blocking (`BackgroundCutOffMiddleware` inside `spatialos/mode_control/`):** Instead of hacking `routes_chat.py`, `ChatService`, or `TaskManagerService`, our middleware sits inside `spatialos/` and returns HTTP `503` ONLY for `/api/chat`, `/api/tasks/run`, `/api/schedules`, and `/api/vaults/*/query` while `spatial_mode_active == True`. `/api/spatial/*`, `/api/models`, `/api/health`, and static `/spatialos/*` stay open! Result: **existing chat/task tests and business logic remain untouched**.

---

## 6. Clean System & Sequence Architecture Diagrams

### Diagram A: Modular Integration Inside EUNICE
```mermaid
flowchart TB
    subgraph PhoneSide["Phone Device (Rooted Redmi 9 via USB + scrcpy)"]
        P_Browser["Phone Browser HUD (/spatialos/) via adb reverse :8000"]
        P_Termux["Optional: Rooted Termux Capture (phone_bridge/termux_phone_client.py)"]
    end

    subgraph EuniceHost["EUNICE FastAPI Kernel (Ryzen 5 7520U · 15.24 GB RAM)"]
        UI_Header["EUNICE Header: 'SpatialOS' Toggle Button"]
        
        subgraph SpatialFolder["eunice/spatialos/ (Single Isolated Feature Folder)"]
            MC["1. mode_control/\nSpatialModeCoordinator + BackgroundCutOffMiddleware"]
            CF["2. camera_feed/\nCameraFrameReceiver (Validate & Resize <= 640px)"]
            GC["3. guide_catalog/\nGuideCatalogLoader + catalog.json + reference_images/"]
            VB["4. vision_brain/\nSpatialPromptFormatter + SpatialVisionAnalyzer + SpatialResponseParser"]
            OR["5. overlay_renderer/\nOverlayPlanComposer (Arrow + Box + Ref Image + Guide Card)"]
            WUI["6. web_ui/\n/spatialos/ Dark Glass 2D Spatial HUD (Zero History)"]
        end

        subgraph ExistingEunice["Reused Existing EUNICE Modules (No Duplication)"]
            OL["models/ollama_client.py\nOllamaClient + LifecycleManager.flush_model()"]
            SW["core/scheduler/worker.py\nSchedulerWorker (stop / start)"]
            OS["driver/ OSConnector\nget_telemetry (RAM Guard)"]
            SV["core/documents/\nStudyVaultService (Optional Manuals)"]
        end
    end

    Ollama[("Local Ollama Server\n127.0.0.1:11434\nqwen3.5:4b (think=false) / qwen3-vl:2b")]

    UI_Header -->|"Enable / Disable"| MC
    MC -->|"stop() / start()"| SW
    MC -->|"flush_model()"| OL
    MC -->|"Check RAM"| OS

    P_Browser & P_Termux -->|"1 JPEG Frame + Question (USB :8000)"| CF
    CF --> VB
    GC --> VB
    SV -.->|"Optional Vault Lookup"| GC
    VB -->|"generate_json(images=[b64], think=False)"| OL
    OL <--> Ollama
    VB --> OR
    OR -->|"2D JSON: Arrow(x,y) + RefImg + Text"| P_Browser & WUI
```

### Diagram B: On-the-Spot 1-Frame Capture → AI → 2D Annotated Plane Sequence
```mermaid
sequenceDiagram
    actor User as Operator (viewing scrcpy / Laptop)
    participant HUD as web_ui / Phone HUD
    participant CF as camera_feed/
    participant GC as guide_catalog/
    participant VB as vision_brain/
    participant OL as EUNICE OllamaClient
    participant OR as overlay_renderer/

    User->>HUD: Enable SpatialOS Mode
    HUD->>CF: Point camera, pick Object (optional) & ask 1 question
    User->>HUD: Tap "Capture & Guide" (1 Snapshot)
    HUD->>CF: POST /api/spatial/frame/analyze (image + question)
    CF->>CF: Validate JPEG, resize max 640px
    CF->>GC: Load pre-loaded parts & safety rules (NO chat history)
    GC-->>VB: Compact object context + allowed part names
    VB->>OL: generate_json(prompt + [base64_image], think=False)
    OL-->>VB: Raw JSON {detected, part_id, x, y, box, answer, warning}
    VB->>VB: Parse, clamp coords [0.0..1.0], apply confidence & safety checks
    VB->>OR: Build 2D HUD response package
    OR->>GC: Attach pre-loaded Reference Image URL
    OR-->>HUD: JSON OverlayCardResponse
    HUD->>User: Draw Locked Arrow(x,y) + Bounding Box + Reference Image + Guide Card + Voice
```

---

## 7. Problems We Will Face & Strict DOs and DON'Ts

### Potential Engineering Problems & Solutions
1. **Model Stops or Returns `0` / Pixel-Space vs Normalized `[0..1]` Coordinates:**
   - *Fix:* Qwen-VL models frequently output `[0..1000]` normalized box integers (`bbox_2d: [x1, y1, x2, y2]`) OR `[0..1]` floats! `SpatialResponseParser` will **explicitly instruct `0..1000` integer coordinates** in the prompt (where Qwen-VL is most accurate!) and cleanly divide by `1000.0` (while auto-clamping floats if `<= 1.0`) to produce rock-solid `[0.0 .. 1.0]` screen ratios.
2. **Low `C:` Drive Space (`11.14 GB free`) Causing Windows Lag During Pulls:**
   - *Fix:* Never blindly `ollama pull` huge models onto `C:`. Test existing `qwen3.5:4b` first; if downloading `qwen3-vl:2b`, move `OLLAMA_MODELS` to `D:\OllamaModels` (`79.51 GB free`) first.
3. **`qwen3.5:4b` Hidden Thinking Delay:**
   - *Fix:* Passing `think_and_flush=False` + `thinking=False` (`"think": false` in Ollama payload) prevents slow multi-paragraph `<thought>` blocks on single snapshots.
4. **`termux-camera-photo` Blocked/Slow When Screen Off:**
   - *Fix:* Provide Termux client **with** `termux-wake-lock`, AND provide Chrome USB HUD (`http://127.0.0.1:8000/spatialos/`) via `adb reverse` + `scrcpy` so you have instant sub-100ms shutter speed without fighting Android Camera2 background kills.
5. **In-Flight Task Collision When Turning SpatialOS ON:**
   - *Fix:* `SpatialModeCoordinator.enable_spatialos()` checks if an active `EUNICE` task is currently mid-execution or awaiting human approval; if so, it refuses or lets you finish cleanly before cutting background services, preventing SQLite half-written tasks.
6. **AI Wrong Arrow / Confidence Gate Failure:**
   - *Fix:* Include `confidence` (`0.0–1.0`) + `safety_warning` + fallback `"Part not clearly visible — hold steady and re-capture"` banner instead of pointing an arrow at a hallucinated random corner!
7. **Sync vs Async `pytest` Environment on Python 3.14:**
   - *Observation:* During audit, `py -m pytest` showed `56 passed`, while `55` async tests failed ONLY because `pytest-asyncio` isn't installed in global Python 3.14. Write our new SpatialOS unit tests cleanly with sync `TestClient` / `asyncio.run(...)` so they run **100% cleanly** on Python 3.14 right away without altering `EUNICE`'s test suite!

### Strict DOs and DON'Ts

| **DO** (Follow Strictly) | **DON'T** (Avoid Completely) |
| :--- | :--- |
| **DO** put all new SpatialOS code inside `eunice/spatialos/`. | **DON'T** scatter SpatialOS files across `core/`, `driver/`, or `execution/`. |
| **DO** keep SpatialOS 100% stateless (on-the-spot answer for the current image only). | **DON'T** store chat history, build conversation threads, or run memory recall during SpatialOS scans. |
| **DO** reuse `app_runtime.ollama_client`, `LifecycleManager`, `SchedulerWorker`, `Settings`, and `OS` telemetry. | **DON'T** create a second `Ollama` HTTP client, duplicate DB engine, or duplicate `psutil` monitor. |
| **DO** keep 1 single responsibility per module folder (e.g., `camera_feed/` only validates/resizes frames). | **DON'T** mix camera capture, prompt text, Ollama calls, and UI HTML in one giant Python file. |
| **DO** name every file, class, function, and variable plainly so a beginner reads it like English (e.g., `CameraFrameReceiver`, `build_guide_prompt()`). | **DON'T** use cryptic abbreviations (`cfg_mgr_px_proc`) or deep abstract metaprogramming. |
| **DO** keep `EUNICE` working 100% identically when SpatialOS Mode is OFF. | **DON'T** break `/api/chat`, `/api/tasks`, or existing `EUNICE` UI flows. |
| **DO** resize snapshots to `<= 640px` and set `think=False` before sending to Ollama. | **DON'T** stream 30 FPS raw 12MP phone photos to a local CPU VLM. |
| **DO** move `OLLAMA_MODELS` to `D:\OllamaModels` before downloading any extra model. | **DON'T** fill up your `11.14 GB free` `C:` drive. |

---

## 8. Beginner-Friendly, Module-Based File Structure

Every folder has **one clear job**, and every filename/class explains what it does:

```text
D:\AR app\FALLEN ANGEL\eunice\
├── spatialos\                                 <-- [NEW] Single isolated SpatialOS feature package
│   ├── __init__.py                            # Safe setup entrypoint: register_spatialos_feature(app)
│   ├── spatial_settings.py                    # Simple settings model (vision_model, max_image_px, host hints)
│   ├── spatial_router.py                      # Clean FastAPI routes linking the modules (/api/spatial/*)
│   │
│   ├── mode_control\                          <-- MODULE 1: Turn SpatialOS ON/OFF & Cut Off Other Eunice Work
│   │   ├── __init__.py
│   │   ├── mode_coordinator.py                # SpatialModeCoordinator: stop scheduler, flush models, toggle state
│   │   └── background_cutoff_middleware.py    # Pauses /api/chat, /api/tasks, /api/schedules while SpatialOS is ON
│   │
│   ├── camera_feed\                           <-- MODULE 2: Camera Photo Input & Cleanup Only
│   │   ├── __init__.py
│   │   ├── frame_schemas.py                   # CameraFrameRequest, PreparedFrame
│   │   └── frame_receiver.py                  # CameraFrameReceiver: validate base64/upload, resize to <= 640px
│   │
│   ├── guide_catalog\                         <-- MODULE 3: Pre-Loaded Objects, Repair Steps & Reference Photos
│   │   ├── __init__.py
│   │   ├── catalog_schemas.py                 # ObjectGuideProfile, GuideStepItem, PartReference
│   │   ├── catalog_loader.py                  # GuideCatalogLoader: load catalog.json + optional StudyVault search
│   │   └── assets\
│   │       ├── catalog.json                   # Pre-loaded Laptop + Router sample object details & step guides
│   │       └── reference_images\              # Clean PNG/SVG reference diagrams linked to each step
│   │
│   ├── vision_brain\                          <-- MODULE 4: Vision Prompting, Local AI Call & Coordinate Parsing
│   │   ├── __init__.py
│   │   ├── prompt_formatter.py                # SpatialPromptFormatter: builds clean prompt with [0..1000] grid rules
│   │   ├── response_parser.py                 # SpatialResponseParser: safe JSON repair & clamps (x,y) to [0.0..1.0]
│   │   └── vision_analyzer.py                 # SpatialVisionAnalyzer: calls reused Eunice OllamaClient
│   │
│   ├── overlay_renderer\                      <-- MODULE 5: Builds the 2D HUD Response Package (Arrow + Image + Text)
│   │   ├── __init__.py
│   │   ├── overlay_schemas.py                 # ArrowMarker, BoundingBox, GuideCardResponse
│   │   └── overlay_composer.py                # OverlayPlanComposer: merges AI target + GuideStep + Reference Image
│   │
│   ├── phone_bridge\                          <-- MODULE 6: Rooted Redmi 9 USB + Termux Capture Scripts
│   │   ├── __init__.py
│   │   ├── termux_phone_client.py             # Clean Termux capture script: camera snapshot -> POST via USB
│   │   └── start_usb_bridge.ps1               # 1-click PC script: adb reverse tcp:8000 tcp:8000 + scrcpy check
│   │
│   └── web_ui\                                <-- MODULE 7: Dedicated Dark SpatialOS HUD (/spatialos/)
│       ├── index.html                         # Fullscreen SpatialOS View (Camera + Frozen 2D Canvas + Guide Box + RefImg)
│       ├── spatial_ui.css                     # Deep-space dark glass styling (#0F172A / #1E293B)
│       └── spatial_ui.js                      # Clean modular UI controller (CameraFeed, ArrowOverlay, GuideCard, ModeSwitch)
│
└── tests\
    └── test_spatialos.py                      <-- [NEW] Isolated automated tests proving independence & behavior
```

---

## 9. User Review Required

> [!IMPORTANT]
> **Decision 1 — Ollama Model & `C:` vs `D:` Storage (Before Any `ollama pull`):**
> Your laptop currently has `11.14 GB free` on `C:` and **`79.51 GB free` on `D:`**, and **`qwen3.5:4b` (which ALREADY supports `vision`) is installed**.
> - **Recommended Order:** First, we benchmark `qwen3.5:4b` (`think=false`) — zero extra storage used. Second, if you want even faster 2D pointing, we move `OLLAMA_MODELS` to `D:\OllamaModels` first, and then run `ollama pull qwen3-vl:2b`.

> [!WARNING]
> **Decision 2 — EUNICE Core Edits Are Kept Tiny & Strictly Guarded (Only 4 Small Hooks):**
> To let you toggle SpatialOS inside EUNICE while keeping EUNICE 100% safe when disabled, we need **4 minimal edits** to existing EUNICE files (everything else stays cleanly inside `eunice/spatialos/`):
> 1. `models/ollama_client.py`: Allow `messages: List[Dict[str, Any]]` (so `"images"` lists aren't rejected by typing) + add optional `thinking: Optional[bool] = None` parameter on `generate_json()`.
> 2. `foundation/config/manager.py` & `settings.yaml`: Add `features.enable_spatialos: true` + `spatialos:` defaults.
> 3. `foundation/bootstrap/runtime.py` & `foundation/api/server.py`: Add `spatialos_active: bool = False` on `AppRuntime`, plus a guarded `try/except ImportError` mount of `spatialos` router & UI before `"/"`.
> 4. `ui/index.html` & `ui/components/header.js`: Add **one "SpatialOS" launch button** in the top header.

---

## 10. Proposed Changes

### Component A — Existing EUNICE Minimal Hooks (4 Backward-Compatible Edits)

#### [MODIFY] [ollama_client.py](file:///D:/AR%20app/FALLEN%20ANGEL/eunice/models/ollama_client.py)
- Change message type hint from `List[Dict[str, str]]` to `List[Dict[str, Any]]` in `_build_payload`, `chat_stream`, `generate_json`, `chat_once` so Ollama's native `"images": [base64_str]` passes cleanly.
- Add `thinking: Optional[bool] = None` argument to `generate_json(...)` and forward it to `_build_payload(..., thinking=thinking)` so SpatialOS can pass `thinking=False` cleanly.

#### [MODIFY] [manager.py](file:///D:/AR%20app/FALLEN%20ANGEL/eunice/foundation/config/manager.py) & [settings.yaml](file:///D:/AR%20app/FALLEN%20ANGEL/eunice/foundation/config/settings.yaml)
- Add `enable_spatialos: bool = True` to `FeatureSettings`.
- Add `SpatialOSSettings(BaseModel)` with safe defaults (`vision_model: Optional[str] = None`, `max_image_dimension: int = 640`, `vision_context_window: int = 2048`, `min_confidence: float = 0.35`, `keep_alive: str = "3m"`, `pause_scheduler_when_active: bool = True`).

#### [MODIFY] [runtime.py](file:///D:/AR%20app/FALLEN%20ANGEL/eunice/foundation/bootstrap/runtime.py) & [server.py](file:///D:/AR%20app/FALLEN%20ANGEL/eunice/foundation/api/server.py)
- Add `self.spatialos_active: bool = False` and `self.spatialos_coordinator: Optional[Any] = None` inside `AppRuntime.reset()`.
- In `server.py` (above `app.mount("/", ...)`), add:
  ```python
  if getattr(settings.features, "enable_spatialos", True):
      try:
          from eunice.spatialos import register_spatialos_feature
          register_spatialos_feature(app)
      except Exception as exc:
          logger.warning(f"SpatialOS feature skipped during boot: {exc}")
  ```

#### [MODIFY] [index.html](file:///D:/AR%20app/FALLEN%20ANGEL/eunice/ui/index.html) & [header.js](file:///D:/AR%20app/FALLEN%20ANGEL/eunice/ui/components/header.js)
- Add one button `#open-spatialos-btn` (`SpatialOS`) in the top-right header bar before `#save-chat-btn`. Clicking it calls `POST /api/spatial/mode/enable` and navigates/opens `/spatialos/` cleanly.

---

### Component B — Isolated Modular SpatialOS Package (`eunice/spatialos/`)

#### [NEW] `spatialos/__init__.py`, `spatialos/spatial_settings.py`, `spatialos/spatial_router.py`
- Wires all modules via FastAPI `APIRouter(prefix="/api/spatial")`, registers `BackgroundCutOffMiddleware` on `app`, mounts `/spatialos` static files (`web_ui/`) and `/api/spatial/assets` (`guide_catalog/assets/reference_images/`).

#### [NEW] Module 1: `spatialos/mode_control/` (`mode_coordinator.py`, `background_cutoff_middleware.py`)
- **`SpatialModeCoordinator`:**
  - `enable()`: Checks `app_runtime.task_service` for running/pending tasks (safe guard or clear busy error), sets `app_runtime.spatialos_active = True`, calls `await app_runtime.scheduler_worker.stop()`, calls `await LifecycleManager.flush_model(...)` on EUNICE's default/embedding models, queries `driver_container.execution_driver` `os.get_telemetry` for RAM headroom, returns clean `SpatialModeStatus`.
  - `disable()`: Calls `await LifecycleManager.flush_model(vision_model)`, sets `app_runtime.spatialos_active = False`, and restarts `app_runtime.scheduler_worker.start()` if `settings.scheduler.enabled`.
- **`BackgroundCutOffMiddleware`:** HTTP middleware intercepting `/api/chat`, `/api/tasks`, `/api/schedules`, `/api/vaults` **only when `app_runtime.spatialos_active is True`**, returning HTTP `503` with clear message (`"Paused while SpatialOS Mode is active. Exit SpatialOS to resume."`).

#### [NEW] Module 2: `spatialos/camera_feed/` (`frame_schemas.py`, `frame_receiver.py`)
- **`CameraFrameReceiver`:** Accepts base64 image string or uploaded multipart image bytes, decodes via `Pillow`, strips EXIF rotation safely (`ImageOps.exif_transpose`), resizes largest edge to `<= max_image_dimension` (`640px`), re-encodes crisp RGB JPEG (~30–80 KB), and outputs clean `PreparedFrame(base64_jpeg, width, height, source_device)`.

#### [NEW] Module 3: `spatialos/guide_catalog/` (`catalog_schemas.py`, `catalog_loader.py`, `assets/catalog.json`, `assets/reference_images/*`)
- **`GuideCatalogLoader`:** Loads beginner-readable `catalog.json` containing pre-loaded sample objects (e.g., `"laptop_basic"` with parts `usbc_power_port`, `hdmi_port`, `power_button`, step instructions, safety alerts, and matching PNG/SVG diagrams generated in `assets/reference_images/`).
- Includes an optional `lookup_vault_notes(object_name)` helper reusing `app_runtime.study_vault_service` so if you upload repair PDFs into a `EUNICE Study Vault`, SpatialOS can pull matching hints without duplicating RAG code!

#### [NEW] Module 4: `spatialos/vision_brain/` (`prompt_formatter.py`, `response_parser.py`, `vision_analyzer.py`)
- **`SpatialPromptFormatter`:** Generates a strict, concise prompt including `[Pre-Loaded Object Profile + Active Step + User Question]` and instructs Ollama to output exact JSON using a **`0–1000` coordinate grid** (`point_x`, `point_y`, `box_xmin`, `box_ymin`, `box_xmax`, `box_ymax`, `confidence`, `step_completed`, `instruction`, `safety_warning`).
- **`SpatialResponseParser`:** Safely repairs noisy model JSON, auto-converts `0–1000` integers or `0.0–1.0` floats into strictly clamped `[0.0, 1.0]` normalized ratios, and blocks low-confidence points (`< min_confidence`) with a safe re-scan message.
- **`SpatialVisionAnalyzer`:** Calls `(app_runtime.ollama_client or OllamaClient()).generate_json(..., model=resolved_vision_model, thinking=False, think_and_flush=False)`.

#### [NEW] Module 5: `spatialos/overlay_renderer/` (`overlay_schemas.py`, `overlay_composer.py`)
- **`OverlayPlanComposer`:** Combines `VisionAnalysisResult` + `GuideStepItem` + matched `reference_image_url` + safety state into one crisp JSON object ready for 2D rendering on either desktop or phone HUD.

#### [NEW] Module 6: `spatialos/phone_bridge/` (`termux_phone_client.py`, `start_usb_bridge.ps1`)
- **`termux_phone_client.py`:** Simple, well-commented Termux Python script that acquires `termux-wake-lock`, triggers `termux-camera-photo` on keypress/loop, compresses/posts the snapshot to `http://127.0.0.1:8000/api/spatial/frame/analyze`, and prints/speaks (`termux-tts-speak` optional) the returned step + `(x, y)` target.
- **`start_usb_bridge.ps1`:** Runs `adb devices`, `adb reverse tcp:8000 tcp:8000`, prints the exact phone URL (`http://127.0.0.1:8000/spatialos/`), and optionally launches `scrcpy`.

#### [NEW] Module 7: `spatialos/web_ui/` (`index.html`, `spatial_ui.css`, `spatial_ui.js`)
- Dark Glass HUD (`#0F172A` / `#1E293B`) — **No chat thread, no history sidebar**:
  - **Live Camera / Upload Panel:** Works in Phone Chrome (`getUserMedia` rear camera via USB `adb reverse`), Laptop Webcam, or Image File Drop.
  - **Frozen 2D Annotated Canvas:** Shows exact captured photo + high-contrast Cyan Arrow & Target Ring at `(x * width, y * height)` + bounding box.
  - **On-the-Spot Detail Card:** Shows Part Name, Direct Visual Answer / Guide Text, Pre-Loaded Reference Diagram Image, Confidence badge, Optional Safety Warning banner, Voice Readout toggle, **"New Scan"** & **"Exit SpatialOS Mode"** buttons.

---

## 11. Verification Plan

### Step 1 — Pre-Execution Benchmark Check (Before & After Implementation)
- **Ollama Vision Test (`py` script / pytest):** Time `qwen3.5:4b` (`think=False`) on a `640×480` test laptop photo to measure actual end-to-end latency and `(x, y)` bounding accuracy on this Ryzen 5 7520U laptop.
- *(If user approves moving `OLLAMA_MODELS` to `D:` & pulling `qwen3-vl:2b`, compare both side-by-side.)*

### Step 2 — Automated Tests (`tests/test_spatialos.py`)
Run via:
```powershell
$env:PYTHONPATH = "D:\AR app\FALLEN ANGEL"; py -m pytest "D:\AR app\FALLEN ANGEL\eunice\tests\test_spatialos.py" -v
```
Tests to verify:
1. **Zero Breakage When Disabled:** With `enable_spatialos=False`, `EUNICE` `/api/health`, `/api/models`, `/api/chat` behave normally and `/api/spatial/*` isn't exposed.
2. **Exclusive Cut-Off Mode:** Enabling SpatialOS stops `SchedulerWorker`, calls `flush_model` on idle models, sets `app_runtime.spatialos_active=True`, and causes `/api/chat` & `/api/tasks/run` to return HTTP `503` until disabled—then exiting restores `SchedulerWorker` and allows `/api/chat` again.
3. **Camera Frame Cleanup:** `CameraFrameReceiver` validates invalid bytes cleanly (`400`) and downscales oversized test images to `<= 640px`.
4. **Prompt, Parser & Overlay Composition:** `SpatialResponseParser` converts both `0..1000` grid coordinates and `0..1` floats cleanly, rejects low-confidence targets safely, and `OverlayPlanComposer` attaches the matching pre-loaded `reference_image_url`.
5. **Regression Check on Existing Sync `EUNICE` Tests:** Re-run existing `tests/` suite to verify zero new regressions in `EUNICE`.

### Step 3 — Manual End-to-End Hardware Verification
1. Boot `EUNICE` (`py "D:\AR app\FALLEN ANGEL\eunice\main.py"`).
2. Verify normal `EUNICE` chat works cleanly.
3. Click **SpatialOS** button in `EUNICE` header -> verify `/spatialos/` opens and normal `EUNICE` background work pauses.
4. Plug in rooted Redmi 9 over USB, run `phone_bridge\start_usb_bridge.ps1`, open Chrome on phone (via `scrcpy`) to `http://127.0.0.1:8000/spatialos/` (and test `termux_phone_client.py` inside Termux).
5. Point at a real laptop, ask *"Where is the USB-C charging port?"*, tap **Scan**, and verify:
   - Sharp snapshot renders with the **Arrow pointing accurately at the port**,
   - Pre-loaded **Reference Image** + **Step Card** appear cleanly,
   - Laptop stays responsive with zero freeze/lag, and
   - Clicking **Exit SpatialOS** cleanly restores `EUNICE` Chat & Tasks.
