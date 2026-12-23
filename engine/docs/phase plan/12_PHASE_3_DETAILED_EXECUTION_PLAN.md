# 12 — SpatialOS XR Engine: Phase 3 Detailed Execution Plan
> **Standard Compliance**: PAANDA.GROUP Company Engineering Standard (v1.0)  
> **Target Scope**: OUTER PHASE 3 — Photorealistic PBR 3D Rendering Engine (Google Filament)  
> **Layers Covered**: L05 (Renderer)  
> **Total Files**: Exactly 17 Kotlin Files  
> **Core Objective**: Stable, production-grade 60 FPS 3D PBR rendering anchored to real-world camera feed  
> **Rule**: No Git Commands · Zero Unnecessary Complexity · Inward Dependency Flow · Zero Allocations in Render Loop

---

## 1. EXECUTIVE ALIGNMENT & GOVERNANCE RULES

Per the **PAANDA.GROUP Company Engineering Standard** (`00_GOVERNANCE/engineering-principles.md` & `06_ARCHITECTURE/dependency-rules.md`), this execution plan enforces the following non-negotiable rules across all 17 files:

1. **Focus on Stability & Core Functionality First**:
   * Prioritize the essential rendering pipeline needed to make the engine functional: initializing Filament context, rendering real-world camera background, synchronizing 6-DoF camera matrices, lighting with real ambient estimates, drawing the placement reticle on detected planes, and loading/rendering glTF/GLB models.
   * Avoid over-engineered, experimental, or unstable shader features that risk crashing mid-tier GPUs (Mali-G57 / Realme Narzo 50).
2. **Inward Dependency Flow**:
   * `renderer/` (Layer L05) depends **only** on L01 (`core/`), L02 (`platform/`), and the Filament rendering libraries (`filament-android`, `gltfio-android`, `filament-utils-android`).
   * Zero dependencies on upper layers: `renderer/` never imports from `vision/`, `interaction/`, `scenegraph/`, or `bridge/`.
3. **One Responsibility Per Unit (SRP)**:
   * Every file has exactly one class, interface, or data contract with a single reason to change.
   * `FilamentContext` owns graphics context lifecycle. `RenderLoop` owns Choreographer frame pacing. `ModelLoader` owns asset decoding. `LightingSystem` owns light entities.
4. **Hardware Adaptation (Realme Narzo 50 Profile — Mali-G57 GPU)**:
   * **OpenGL ES 3.1 Fallback**: Filament engine initialization uses OpenGL ES backend by default (or safe Vulkan with automatic GLES fallback) to guarantee stability on Mali GPUs.
   * **Resource Teardown**: Every Filament entity (`Camera`, `View`, `Scene`, `Renderer`, `SwapChain`, `Engine`) must be destroyed in strict reverse-creation order to prevent native C++ segfaults or memory leaks.
5. **Zero Memory Allocation in 60 FPS Render Loops**:
   * Frame matrix updates (`viewMatrix`, `projectionMatrix`) must pass pre-allocated float arrays directly to Filament native pointers.
   * No object allocations inside Choreographer frame callbacks.
6. **Strict No-Git Directives**:
   * **NEVER** run `git add`, `git commit`, `git push`, or any git command under any circumstances.

---

## 2. FILE INVENTORY & EXECUTION STAGES

Phase 3 comprises **6 sequential sub-phases** covering **17 files**:

| Sub-Phase | Module Directory | File Count | Core Deliverable |
| :--- | :--- | :---: | :--- |
| **Stage 3.1** | `renderer/core/` | 3 | Filament Engine, Renderer, SwapChain, View, and Choreographer 60 FPS loop |
| **Stage 3.2** | `renderer/camera/` | 2 | Real-world camera texture binding and 6-DoF optical matrix sync |
| **Stage 3.3** | `renderer/reticle/` | 3 | Interactive placement reticle mesh and smooth animation on surfaces |
| **Stage 3.4** | `renderer/lighting/` | 3 | Real-world sunlight, ambient IBL, and contact shadows |
| **Stage 3.5** | `renderer/materials/` | 3 | PBR material library, default fallbacks, and part selection glow |
| **Stage 3.6** | `renderer/assets/` | 3 | glTF 2.0 / GLB model loader, LRU cache, and scene entity registry |
| **TOTAL** | | **17** | |

---

## 3. DETAILED TECHNICAL SPECIFICATIONS PER SUB-PHASE

---

### SUB-PHASE 3.1: GRAPHICS CONTEXT & CHOREOGRAPHER LOOP (3 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/renderer/core/`

#### 1. `renderer/core/SurfaceManager.kt`
* **Responsibility**: Manages Android `SurfaceView` and `SurfaceHolder.Callback` lifecycle, notifies context when the native window surface is created, resized, or destroyed, and recreates the Filament `SwapChain`.
* **Type**: `class SurfaceManager(private val context: FilamentContext) : SurfaceHolder.Callback`
* **Package**: `com.spatialos.engine.renderer.core`
* **Methods**:
  * `fun attach(surfaceView: android.view.SurfaceView)`
  * `fun detach()`
  * `override fun surfaceCreated(holder: SurfaceHolder)`
  * `override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int)`
  * `override fun surfaceDestroyed(holder: SurfaceHolder)`

#### 2. `renderer/core/FilamentContext.kt`
* **Responsibility**: Central graphics context managing Filament singletons: `Engine`, `Renderer`, `Scene`, `View`, `Camera`, and `SwapChain`. Implements `IRendererModule`.
* **Type**: `class FilamentContext(private val context: android.content.Context) : IRendererModule`
* **Package**: `com.spatialos.engine.renderer.core`
* **Key Properties**:
  * `lateinit var engine: com.google.android.filament.Engine`
  * `lateinit var renderer: com.google.android.filament.Renderer`
  * `lateinit var scene: com.google.android.filament.Scene`
  * `lateinit var view: com.google.android.filament.View`
  * `lateinit var camera: com.google.android.filament.Camera`
  * `var swapChain: com.google.android.filament.SwapChain? = null`
* **Methods**:
  * `override fun init(surface: Any, width: Int, height: Int): EngineResult<Unit>`
  * `override fun onSurfaceResized(width: Int, height: Int)`
  * `override fun renderFrame(cameraPose: Pose, viewMatrix: Matrix4f, projMatrix: Matrix4f)`
  * `override fun loadModel(modelId: String, assetPath: String): EngineResult<Unit>`
  * `override fun removeModel(modelId: String): EngineResult<Unit>`
  * `override fun destroy()`

#### 3. `renderer/core/RenderLoop.kt`
* **Responsibility**: Paced 60 Hz frame ticker driven by Android `Choreographer.FrameCallback`. Executes frame rendering, measures render latency, and coordinates with diagnostics.
* **Type**: `class RenderLoop(private val onRenderTick: (frameTimeNanos: Long) -> Unit) : Choreographer.FrameCallback`
* **Package**: `com.spatialos.engine.renderer.core`
* **Methods**:
  * `fun start()`
  * `fun stop()`
  * `val isRunning: Boolean`
  * `override fun doFrame(frameTimeNanos: Long)`

---

### SUB-PHASE 3.2: OPTICS SYNCHRONIZATION & BACKGROUND FEED (2 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/renderer/camera/`

#### 4. `renderer/camera/CameraStreamBinder.kt`
* **Responsibility**: Binds the ARCore camera external texture (`GL_TEXTURE_EXTERNAL_OES`) into Filament's `Stream` / `Texture` to render the physical camera video as the full-screen background.
* **Type**: `class CameraStreamBinder(private val engine: com.google.android.filament.Engine)`
* **Package**: `com.spatialos.engine.renderer.camera`
* **Methods**:
  * `fun createStream(): Int` — Generates and binds the external GL texture ID.
  * `fun attachToScene(scene: com.google.android.filament.Scene, material: com.google.android.filament.MaterialInstance)`
  * `fun release()`

#### 5. `renderer/camera/FilamentCameraSync.kt`
* **Responsibility**: Direct zero-copy transfer of 6-DoF optical View Matrix and Perspective Projection Matrix from Phase 2 SLAM into the Filament `Camera` component.
* **Type**: `class FilamentCameraSync(private val camera: com.google.android.filament.Camera)`
* **Package**: `com.spatialos.engine.renderer.camera`
* **Methods**:
  * `fun syncMatrices(viewMatrix: Matrix4f, projectionMatrix: Matrix4f)` — Passes column-major float arrays directly to `camera.setModelMatrix()` / `camera.setCustomProjection()`.

---

### SUB-PHASE 3.3: INTERACTIVE PLACEMENT RETICLE (3 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/renderer/reticle/`

#### 6. `renderer/reticle/ReticleConfig.kt`
* **Responsibility**: Geometric and visual styling parameters for the placement indicator.
* **Type**: `data class ReticleConfig`
* **Package**: `com.spatialos.engine.renderer.reticle`
* **Properties**:
  * `val outerRadiusMeters: Float = 0.15f`
  * `val innerRadiusMeters: Float = 0.03f`
  * `val ringSegments: Int = 36`
  * `val colorRgba: FloatArray = floatArrayOf(0.0f, 0.8f, 1.0f, 0.85f)` (Cyan glass accent)

#### 7. `renderer/reticle/ReticleAnimator.kt`
* **Responsibility**: Manages smooth opacity and pulse scale animations based on tracking quality and surface hit state.
* **Type**: `class ReticleAnimator(private val config: ReticleConfig = ReticleConfig())`
* **Package**: `com.spatialos.engine.renderer.reticle`
* **Properties & Methods**:
  * `var currentAlpha: Float = 0.0f`
  * `var currentScale: Float = 1.0f`
  * `fun update(deltaTimeSeconds: Float, isTrackingSurface: Boolean)`

#### 8. `renderer/reticle/ReticleRenderer.kt`
* **Responsibility**: Constructs a lightweight circular ring mesh entity in Filament, attaches it to the scene, and updates its world pose at the nearest physical surface hit location.
* **Type**: `class ReticleRenderer(private val engine: com.google.android.filament.Engine, private val scene: com.google.android.filament.Scene, private val config: ReticleConfig = ReticleConfig())`
* **Package**: `com.spatialos.engine.renderer.reticle`
* **Methods**:
  * `fun init(): EngineResult<Unit>`
  * `fun updatePose(pose: Pose, isVisible: Boolean)`
  * `fun destroy()`

---

### SUB-PHASE 3.4: ENVIRONMENTAL LIGHTING & DYNAMIC SUNLIGHT (3 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/renderer/lighting/`

#### 9. `renderer/lighting/EnvironmentLoader.kt`
* **Responsibility**: Loads KTX format Image-Based Lighting (IBL) environment maps from assets or constructs spherical harmonics indirect light defaults.
* **Type**: `class EnvironmentLoader(private val engine: com.google.android.filament.Engine, private val context: android.content.Context)`
* **Package**: `com.spatialos.engine.renderer.lighting`
* **Methods**:
  * `fun loadIndirectLight(assetPath: String = "environments/default_ibl.ktx"): EngineResult<com.google.android.filament.IndirectLight>`
  * `fun createDefaultIndirectLight(): com.google.android.filament.IndirectLight`

#### 10. `renderer/lighting/LightingSystem.kt`
* **Responsibility**: Creates and updates the directional sun light entity and indirect light to match real-time ARCore light estimation (ambient intensity and color correction).
* **Type**: `class LightingSystem(private val engine: com.google.android.filament.Engine, private val scene: com.google.android.filament.Scene)`
* **Package**: `com.spatialos.engine.renderer.lighting`
* **Methods**:
  * `fun init(): EngineResult<Unit>`
  * `fun updateLighting(intensity: Float, colorCorrection: FloatArray?)`
  * `fun destroy()`

#### 11. `renderer/lighting/ShadowSystem.kt`
* **Responsibility**: Configures directional light shadow cascades and contact shadows onto detected planes to ground virtual objects in physical reality.
* **Type**: `class ShadowSystem(private val engine: com.google.android.filament.Engine)`
* **Package**: `com.spatialos.engine.renderer.lighting`
* **Methods**:
  * `fun configureSunShadows(lightEntity: Int, shadowOptions: com.google.android.filament.LightManager.ShadowOptions)`
  * `fun setShadowsEnabled(enabled: Boolean)`

---

### SUB-PHASE 3.5: MATERIAL SYSTEM & PART HIGHLIGHTING (3 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/renderer/materials/`

#### 12. `renderer/materials/MaterialVariant.kt`
* **Responsibility**: Enum classifying material shading types.
* **Type**: `enum class MaterialVariant`
* **Package**: `com.spatialos.engine.renderer.materials`
* **Members**: `PBR_OPAQUE`, `PBR_TRANSPARENT`, `UNLIT`, `RETICLE`

#### 13. `renderer/materials/MaterialLibrary.kt`
* **Responsibility**: Loads precompiled Filament material packages (`.filamat`), caches `Material` instances, and provides fallback materials when assets are loading.
* **Type**: `class MaterialLibrary(private val engine: com.google.android.filament.Engine, private val context: android.content.Context)`
* **Package**: `com.spatialos.engine.renderer.materials`
* **Methods**:
  * `fun loadMaterial(variant: MaterialVariant): EngineResult<com.google.android.filament.Material>`
  * `fun createInstance(variant: MaterialVariant): com.google.android.filament.MaterialInstance?`
  * `fun destroy()`

#### 14. `renderer/materials/PartHighlighter.kt`
* **Responsibility**: Modifies material instance properties (emissive color, intensity pulse) on a selected model mesh to render a clean holographic glow for parts selection.
* **Type**: `class PartHighlighter`
* **Package**: `com.spatialos.engine.renderer.materials`
* **Methods**:
  * `fun highlightPart(materialInstance: com.google.android.filament.MaterialInstance, colorRgb: FloatArray, intensity: Float = 2.0f)`
  * `fun clearHighlight(materialInstance: com.google.android.filament.MaterialInstance)`

---

### SUB-PHASE 3.6: 3D ASSET INGESTION & REGISTRY (3 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/renderer/assets/`

#### 15. `renderer/assets/ModelLoader.kt`
* **Responsibility**: Asynchronously decodes and loads binary glTF 2.0 (`.glb`) and glTF files using Filament's native `gltfio` engine (`AssetLoader` and `ResourceLoader`).
* **Type**: `class ModelLoader(private val engine: com.google.android.filament.Engine, private val context: android.content.Context)`
* **Package**: `com.spatialos.engine.renderer.assets`
* **Methods**:
  * `fun loadModelFromAssets(assetPath: String): EngineResult<com.google.android.filament.gltfio.FilamentAsset>`
  * `fun loadModelFromBuffer(buffer: java.nio.ByteBuffer): EngineResult<com.google.android.filament.gltfio.FilamentAsset>`
  * `fun destroy()`

#### 16. `renderer/assets/ModelCache.kt`
* **Responsibility**: In-memory LRU cache of decoded glTF byte buffers to prevent disk I/O stalls during repeated placements.
* **Type**: `class ModelCache(private val maxByteSize: Long = 64 * 1024 * 1024)`
* **Package**: `com.spatialos.engine.renderer.assets`
* **Methods**:
  * `fun get(key: String): java.nio.ByteBuffer?`
  * `fun put(key: String, buffer: java.nio.ByteBuffer)`
  * `fun remove(key: String)`
  * `fun clear()`

#### 17. `renderer/assets/AssetRegistry.kt`
* **Responsibility**: Tracks all active 3D model entities instantiated in the Filament `Scene`, indexed by model ID. Handles transform updates and clean detachment.
* **Type**: `class AssetRegistry(private val engine: com.google.android.filament.Engine, private val scene: com.google.android.filament.Scene)`
* **Package**: `com.spatialos.engine.renderer.assets`
* **Methods**:
  * `fun registerModel(modelId: String, asset: com.google.android.filament.gltfio.FilamentAsset, rootEntity: Int)`
  * `fun updateModelPose(modelId: String, pose: Pose)`
  * `fun unregisterModel(modelId: String): Boolean`
  * `fun getModel(modelId: String): com.google.android.filament.gltfio.FilamentAsset?`
  * `fun clear()`

---

## 4. STEP-BY-STEP IMPLEMENTATION & COMPILATION SEQUENCE

```
Step 01: renderer/core/SurfaceManager.kt
Step 02: renderer/core/RenderLoop.kt
Step 03: renderer/core/FilamentContext.kt (implements IRendererModule)
  [GATE 1]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Step 04: renderer/camera/FilamentCameraSync.kt
Step 05: renderer/camera/CameraStreamBinder.kt
  [GATE 2]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Step 06: renderer/reticle/ReticleConfig.kt
Step 07: renderer/reticle/ReticleAnimator.kt
Step 08: renderer/reticle/ReticleRenderer.kt
  [GATE 3]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Step 09: renderer/lighting/EnvironmentLoader.kt
Step 10: renderer/lighting/ShadowSystem.kt
Step 11: renderer/lighting/LightingSystem.kt
  [GATE 4]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Step 12: renderer/materials/MaterialVariant.kt
Step 13: renderer/materials/PartHighlighter.kt
Step 14: renderer/materials/MaterialLibrary.kt
  [GATE 5]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Step 15: renderer/assets/ModelCache.kt
Step 16: renderer/assets/AssetRegistry.kt
Step 17: renderer/assets/ModelLoader.kt
  [GATE 6]: Final Phase 3 Compile check -> ./gradlew.bat :engine:compileDebugKotlin
```

---

## 5. QUALITY GATES & VERIFICATION CRITERIA

Before Phase 3 is marked COMPLETE, the following criteria must be satisfied:

1. **Zero Warnings/Errors**:
   * `./gradlew.bat :engine:compileDebugKotlin` passes with `BUILD SUCCESSFUL` (code 0).
2. **Reverse Destruction Order Verification**:
   * Inspect `FilamentContext.destroy()`: asserts entities are destroyed in strict reverse order (`SwapChain` -> `View` -> `Scene` -> `Renderer` -> `Engine`) to avoid native heap crashes.
3. **Optics Alignment Check**:
   * `FilamentCameraSync` takes engine `Matrix4f` values directly from Phase 2 `CameraProjection` and sets camera matrices without projection mismatch.
4. **No-Allocation Render Loop**:
   * Zero object instantiations inside `RenderLoop.doFrame()`.
5. **Strict No-Git Enforcement**:
   * Zero git commands executed.

