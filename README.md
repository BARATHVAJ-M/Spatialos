<div align="center">

# SpatialOS

### *"Making the real world into user interface."*
### *"Pure Vision From Pure Mind."*

**A Device-Independent, Context-Aware Spatial AI Architecture**

</div>

---

## Vision & Wearable Intelligence

SpatialOS turns everyday physical surroundings into an interactive, context-aware interface. Designed to evolve seamlessly from **smartphones** to **lightweight display glasses** and **full spatial headsets**, the system observes what you see, understands your intent, and delivers concise visual and spoken guidance without forcing you to navigate complex menus.

### How the Smart-Glass Experience Works
1. **See & Capture:** Look at any object, circuit, document, or environment and trigger a frame capture via tap, button, or wake phrase (`"Hey Spatial"`).
2. **Ask Naturally:** Speak or type your question. On-device speech recognition transcribes your request locally, while zero-latency local commands (`open media`, `hide chat`, `scroll text`, `capture and save`, `new chat`, `previous chat`) execute instantaneously without waking the main AI model.
3. **Contextual Reasoning:** The multimodal AI inspects your visual frame alongside your **explicit long-term memory** and **local knowledge vault** (PDFs, manuals, diagrams, GIFs, and video clips).
4. **Glanceable & Spoken Feedback:** Answers appear in a compact, bounded dual-card HUD (**Media** on top, **Chat** below) and are read aloud cleanly sentence-by-sentence, automatically opening a hands-free follow-up listening window.

---

## Core Capabilities

- **4-Tier Clean Architecture (`spatialos-ai/`):**
  - **Domain & Contracts (`domain/`, `schemas/`):** Pure abstractions and vector math (`compute_hashed_embedding`) with zero framework coupling.
  - **Data & Repositories (`repositories/`):** PostgreSQL 18 + SQLAlchemy 2.0 persistence (`explicit_memories`, `chat_sessions`, `chat_messages`, `captured_frames`, `rag_documents`).
  - **Application Services (`services/`, `tools_and_agents/`, `safety_guard/`):** Single authoritative `CommandRouter`, `SessionService`, `CaptureService`, `MemoryService`, `PathGuard`, `NetworkGuard`, and `ActionPolicy`.
  - **Presentation & Unified HUD (`connection/`, `ui_hud/`, `laptop_ui/`, `device_clients/`):** FastAPI + full-duplex WebSocket `/ws/live-hud` serving a unified, responsive Space OLED Dark Mode interface across Laptop browsers and Android XR WebView shells.
- **Explicit-Only Long-Term Memory:** Facts are persisted to PostgreSQL **only** on explicit user intent (`"save it"`, `"remember this"`), keeping conversations private by default.
- **Multimodal Knowledge Vault (`rag_system/`):** Hybrid TF-IDF + local vector retrieval across `.pdf`, `.md`, `.txt`, `.png`, `.gif`, and `.mp4` assets.
- **Single Ordered Bootstrap (`bootstrap.py`):** Deterministic startup sequence from configuration and safety guards to database schema, repositories, plugins, and transport.

---

## Quick Start

```powershell
cd spatialos-ai
py -m pip install -r requirements.txt
copy config\.env.example config\.env   # Configure PostgreSQL & Ollama settings
py bootstrap.py --init-db             # Initialize PostgreSQL tables
py main.py                            # Start SpatialOS-AI at http://127.0.0.1:8000/laptop/
```

---

<div align="center">
<sub>SpatialOS &bull; Typography: <b>Nunito</b> &amp; Inter &bull; Deep Space OLED Dark Mode</sub>
</div>
