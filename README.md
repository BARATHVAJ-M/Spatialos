<div align="center">
  <h1>SpatialOS</h1>
  <p><em>A Modular Spatial Computing Platform &amp; Android AR Engine</em></p>
</div>

---

## Overview

**SpatialOS** (`SpatialOS-Engine`) is a modular spatial computing architecture and Android AR runtime built around a decoupled 12-subsystem design. It provides spatial tracking, scene-graph management, Filament-based 3D rendering, hand-gesture interaction, and a clean application layer for mixed-reality experiences.

---

## Repository Structure

| Path | Description |
| :--- | :--- |
| `engine/` (`:engine`) | Core Kotlin spatial engine (`com.spatialos.engine.*`): rendering, Filament materials, tracking/SLAM, plane detection, scene graph, raycasting, and MediaPipe hand tracking. |
| `app/` (`:app`) | Android application module (`com.spatialos.app`) consuming `:engine` with bundled `.glb` 3D assets (`minSdk 24`, `targetSdk 34`). |
| `docs/` | Engineering architecture plans, UI/UX specifications, and phased execution documentation. |
| `paper/` | SpatialOS Revision 2.1 architecture whitepaper (Markdown, HTML, IEEE two-column PDF) and black-and-white vector/PNG system diagrams. |
| `model/` | Source 3D `.glb` assets used by the engine and sample scenes. |

---

## Technology Stack

* **Language & Runtime:** Kotlin, Android SDK 34 (`minSdk 24`, `targetSdk 34`), Java 17
* **Build System:** Gradle `8.14.5` (`settings.gradle.kts`, `build.gradle.kts`)
* **3D & Spatial Pipeline:** Filament rendering materials (`.filamat`), ARCore tracking & planes, MediaPipe Hand Landmarker (`hand_landmarker.task`), glTF/GLB 3D models

---

## Getting Started

### Prerequisites
* Android Studio / Android SDK (Compile & Target SDK 34)
* JDK 17
* Android device with ARCore support (for on-device AR testing)

### Configure & Build
1. Create a `local.properties` file in the project root pointing to your Android SDK:
   ```properties
   sdk.dir=D:\\Android
   ```
2. Build the engine and Android application:
   ```bash
   ./gradlew :engine:assembleDebug :app:assembleDebug
   ```
3. Install the debug APK to a connected device:
   ```bash
   ./gradlew :app:installDebug
   ```

---

## Documentation & Whitepaper

* Technical paper & figures: [`paper/`](paper/)
* Engineering specifications & plans: [`docs/`](docs/)
