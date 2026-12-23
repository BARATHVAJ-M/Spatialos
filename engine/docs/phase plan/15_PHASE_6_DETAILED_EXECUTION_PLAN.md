# 15 — SpatialOS XR Engine: Phase 6 Detailed Execution Plan
> **Standard Compliance**: PAANDA.GROUP Company Engineering Standard (v1.0)  
> **Target Scope**: OUTER PHASE 6 — Host Facade & Flutter Bridge  
> **Layers Covered**: L11 (Bridge: `bridge/engine` and `bridge/flutter`)  
> **Total Files**: Exactly 7 Kotlin Files  
> **Core Objective**: Assemble all subsystems behind a single pure-Kotlin `SpatialXrEngine` coordinator facade and embed it seamlessly into Flutter via `PlatformView`, `MethodChannel`, and `EventChannel`  
> **Rules**: No Git Commands · Only Necessary Works · Inward Dependency Flow · Thread Safety

---

## 1. EXECUTIVE ALIGNMENT & GOVERNANCE RULES

Per the **PAANDA.GROUP Company Engineering Standard**, this execution plan enforces the following non-negotiable rules across all 7 files:

1. **Pure Kotlin Facade Decoupled from Flutter**:
   * `bridge/engine/SpatialXrEngine.kt` is 100% pure Kotlin with **zero Flutter imports**. It can be instantiated in a pure Android Activity, a Unity Native Plugin, an Android Service, or a Flutter App.
   * Only `bridge/flutter/` imports Flutter embedding classes (`io.flutter.*`).
2. **Deterministic Lifecycle Orchestration**:
   * Subsystem initialization order:
     `Diagnostics` $\rightarrow$ `ArSessionManager` $\rightarrow$ `ArTrackingEngine` $\rightarrow$ `FilamentContext` $\rightarrow$ `HandTrackingPipeline` $\rightarrow$ `ModelRegistry` $\rightarrow$ `RaycastEngine` $\rightarrow$ `RenderLoop`.
   * Subsystem teardown is strictly reverse:
     `RenderLoop` $\rightarrow$ `RaycastEngine` $\rightarrow$ `ModelRegistry` $\rightarrow$ `HandTrackingPipeline` $\rightarrow$ `FilamentContext` $\rightarrow$ `ArTrackingEngine` $\rightarrow$ `ArSessionManager`.
3. **Thread Safety & 60 FPS Asynchronous Bridging**:
   * UI method calls from Dart arrive on the main thread and execute cleanly.
   * Real-time metrics and event streams dispatch via `EventChannel.EventSink` using a main Looper handler.
4. **Strict No-Git Directives**:
   * **NEVER** run `git add`, `git commit`, `git push`, or any git command under any circumstances.

---

## 2. FILE INVENTORY & EXECUTION SUB-PHASES

Phase 6 comprises **3 sequential sub-phases** covering **7 files**:

| Sub-Phase | Module Directory | File Count | Core Deliverable |
| :--- | :--- | :---: | :--- |
| **Stage 6.1** | `bridge/engine/` | 3 | Pure-Kotlin `SpatialXrEngine` facade, configuration container, and lifecycle contract |
| **Stage 6.2** | `bridge/flutter/` | 2 | Flutter `PlatformView` owning native `SurfaceView` and `SpatialXrPlugin` |
| **Stage 6.3** | `bridge/flutter/` | 2 | `MethodChannelHandler` (Dart $\rightarrow$ Engine) and `EventChannelEmitter` (Engine $\rightarrow$ Dart) |
| **TOTAL** | | **7** | |

---

## 3. DETAILED TECHNICAL SPECIFICATIONS PER SUB-PHASE

---

### SUB-PHASE 6.1: UNIFIED ENGINE COORDINATOR FACADE (3 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/bridge/engine/`

#### 1. `bridge/engine/EngineConfig.kt`
* **Responsibility**: Top-level configuration container for boot settings.
* **Type**: `data class EngineConfig`
* **Package**: `com.spatialos.engine.bridge.engine`
* **Properties**:
  * `val enableHandTracking: Boolean = true`
  * `val enableDepthSensing: Boolean = false`
  * `val enableDebugOverlay: Boolean = false`
  * `val defaultModelAssetPath: String? = null`
  * `val handTrackingConfidence: Float = 0.65f`

#### 2. `bridge/engine/EngineLifecycle.kt`
* **Responsibility**: Standard lifecycle interface for engine startup, pause, resume, and disposal.
* **Type**: `interface EngineLifecycle`
* **Package**: `com.spatialos.engine.bridge.engine`
* **Methods**:
  * `fun init(surface: Any, width: Int, height: Int): EngineResult<Unit>`
  * `fun resume(): EngineResult<Unit>`
  * `fun pause(): EngineResult<Unit>`
  * `fun destroy()`
  * `fun onSurfaceResized(width: Int, height: Int)`

#### 3. `bridge/engine/SpatialXrEngine.kt`
* **Responsibility**: Central coordinator facade tying together `ArSessionManager`, `ArTrackingEngine`, `FilamentContext`, `HandTrackingPipeline`, `ModelRegistry`, `PartAnimator`, `RaycastEngine`, and `RenderLoop`.
* **Type**: `class SpatialXrEngine(context: Context, config: EngineConfig) : EngineLifecycle`
* **Package**: `com.spatialos.engine.bridge.engine`
* **Key Methods**:
  * `fun placeModel(glbAssetPath: String, screenX: Float, screenY: Float): EngineResult<String>`
  * `fun placeModelAtPose(glbAssetPath: String, pose: Pose): EngineResult<String>`
  * `fun removeModel(modelId: String): EngineResult<Unit>`
  * `fun explodeAssembly()`
  * `fun collapseAssembly()`
  * `fun toggleDisassembly()`
  * `fun selectPart(partName: String)`
  * `fun clearSelection()`
  * `fun setHandTrackingEnabled(enabled: Boolean)`
  * `fun onScreenTap(screenX: Float, screenY: Float)`

---

### SUB-PHASE 6.2: ANDROID PLATFORMVIEW & NATIVE SURFACE EMBEDDING (2 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/bridge/flutter/`

#### 4. `bridge/flutter/SpatialXrPlatformView.kt`
* **Responsibility**: Implements Flutter `PlatformView`. Owns the native Android `SurfaceView`, binds `SurfaceHolder.Callback` to the engine graphics context, and intercepts touch events.
* **Type**: `class SpatialXrPlatformView(context: Context, viewId: Int, args: Any?, engine: SpatialXrEngine) : PlatformView, SurfaceHolder.Callback`
* **Package**: `com.spatialos.engine.bridge.flutter`
* **Methods**:
  * `override fun getView(): View = surfaceView`
  * `override fun dispose()`
  * `override fun surfaceCreated(holder: SurfaceHolder)`
  * `override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int)`
  * `override fun surfaceDestroyed(holder: SurfaceHolder)`

#### 5. `bridge/flutter/SpatialXrPlugin.kt`
* **Responsibility**: Implements `FlutterPlugin`. Registers the `SpatialXrPlatformViewFactory` under view identifier `"com.spatialos.engine/spatial_view"`.
* **Type**: `class SpatialXrPlugin : FlutterPlugin`
* **Package**: `com.spatialos.engine.bridge.flutter`
* **Methods**:
  * `override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding)`
  * `override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding)`

---

### SUB-PHASE 6.3: METHOD & EVENT CHANNELS (2 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/bridge/flutter/`

#### 6. `bridge/flutter/MethodChannelHandler.kt`
* **Responsibility**: Dispatches incoming Dart `MethodCall` requests (`"loadModel"`, `"explode"`, `"collapse"`, `"toggleHands"`, `"selectPart"`) to `SpatialXrEngine`.
* **Type**: `class MethodChannelHandler(private val engine: SpatialXrEngine) : MethodChannel.MethodCallHandler`
* **Package**: `com.spatialos.engine.bridge.flutter`

#### 7. `bridge/flutter/EventChannelEmitter.kt`
* **Responsibility**: Streams asynchronous engine events (`TrackingStateChanged`, `ModelPlaced`, `PartSelected`, `DisassemblyProgress`, `MetricsUpdate`, `EngineError`) to Dart listeners via `EventChannel.EventSink`.
* **Type**: `class EventChannelEmitter : EventChannel.StreamHandler, EngineCallbacks`
* **Package**: `com.spatialos.engine.bridge.flutter`

---

## 4. STEP-BY-STEP IMPLEMENTATION & COMPILATION SEQUENCE

```
Stage 6.1: Unified Engine Coordinator Facade (3 files)
  ├── Step 01: bridge/engine/EngineConfig.kt
  ├── Step 02: bridge/engine/EngineLifecycle.kt
  └── Step 03: bridge/engine/SpatialXrEngine.kt
  └── [GATE 1]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Stage 6.2: Android PlatformView & Native Surface Embedding (2 files)
  ├── Step 04: bridge/flutter/SpatialXrPlatformView.kt
  └── Step 05: bridge/flutter/SpatialXrPlugin.kt
  └── [GATE 2]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Stage 6.3: Method & Event Channels (2 files)
  ├── Step 06: bridge/flutter/MethodChannelHandler.kt
  └── Step 07: bridge/flutter/EventChannelEmitter.kt
  └── [GATE 3]: Final Phase 6 Compile check -> ./gradlew.bat :engine:compileDebugKotlin
```

