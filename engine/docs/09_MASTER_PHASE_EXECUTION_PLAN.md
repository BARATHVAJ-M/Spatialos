t # 09 — SpatialOS XR Engine: Master Phase Execution Plan

> **Scope**: Definitive end-to-end execution roadmap for building the production Spatial XR Engine.
> **Architecture**: 12 Layers · 37 Modules · 124 Files
> **Rule**: Strict Layer Boundaries. No shortcuts, no fake/mock implementations, no git usage. Each phase builds on solid, tested code.

---

## 🗺️ MASTER ROADMAP OVERVIEW

```
┌────────────────────────────────────────────────────────────────────────────────────────┐
│                        OUTER PHASE 1: CORE RUNTIME & DIAGNOSTICS                       │
│    Layers: L01 (Core) · L02 (Platform) · L12 (Diagnostics)                             │
└───────────────────────────────────────────┬────────────────────────────────────────────┘
                                            │
┌───────────────────────────────────────────▼────────────────────────────────────────────┐
│                    OUTER PHASE 2: SENSING & 6-DoF SLAM SPATIAL ENGINE                  │
│    Layers: L03 (Sensing) · L04 (Tracking)                                              │
└───────────────────────────────────────────┬────────────────────────────────────────────┘
                                            │
┌───────────────────────────────────────────▼────────────────────────────────────────────┐
│                     OUTER PHASE 3: PHOTOREALISTIC PBR 3D RENDERER                      │
│    Layers: L05 (Renderer)                                                              │
└───────────────────────────────────────────┬────────────────────────────────────────────┘
                                            │
┌───────────────────────────────────────────▼────────────────────────────────────────────┐
│                  OUTER PHASE 4: SCENE GRAPH & MECHANICAL DISASSEMBLY                   │
│    Layers: L07 (Scene Graph) · L05.materials (Highlighter)                             │
└───────────────────────────────────────────┬────────────────────────────────────────────┘
                                            │
┌───────────────────────────────────────────▼────────────────────────────────────────────┐
│              OUTER PHASE 5: COMPUTER VISION HAND TRACKING & INTERACTION                │
│    Layers: L06 (Vision) · L08 (Interaction)                                            │
└───────────────────────────────────────────┬────────────────────────────────────────────┘
                                            │
┌───────────────────────────────────────────▼────────────────────────────────────────────┐
│                    OUTER PHASE 6: HOST FACADE & FLUTTER BRIDGE                         │
│    Layers: L11 (Bridge: engine + flutter)                                              │
└───────────────────────────────────────────┬────────────────────────────────────────────┘
                                            │
┌───────────────────────────────────────────▼────────────────────────────────────────────┐
│                    OUTER PHASE 7: EXTENDED XR (AUDIO, NETWORK, OPENXR)                 │
│    Layers: L09 (Audio) · L10 (Network) · L11.openxr                                    │
└────────────────────────────────────────────────────────────────────────────────────────┘
```

---

## 📦 PHASE BREAKDOWN (OUTER > INNER)

---

### OUTER PHASE 1: CORE RUNTIME, PLATFORM & DIAGNOSTICS
**Primary Objective**: Construct the rock-solid mathematical bedrock, error reporting pipeline, Android lifecycle management, and diagnostic telemetry. Everything here has zero hardware render dependencies and guarantees system stability.

#### Inner Phase 1.1: Mathematical Foundation & Domain Types (`core/math`, `core/types`)
* **Modules & Files**:
  * `core/math/Matrix4f.kt` — 4×4 column-major matrix arithmetic (multiplication, inversion, transpose, decomposition).
  * `core/math/Vector3f.kt` — 3D metric vector operations (dot, cross, normalization, Euclidean distance, LERP).
  * `core/math/Vector2f.kt` — 2D viewport coordinates and UV mapping.
  * `core/math/Quaternionf.kt` — Gimbal-lock-free 3D rotations, SLERP spherical interpolation, Euler conversions.
  * `core/math/Ray3D.kt` — 3D ray parameterized as $\vec{R}(t) = \vec{O} + t \cdot \vec{D}$.
  * `core/math/Pose.kt` — Immutable spatial 6-DoF container ($\vec{T}$ translation + $\mathbf{Q}$ rotation).
  * `core/math/BoundingBox.kt` — Axis-Aligned Bounding Box (AABB) and Oriented Bounding Box (OBB).
  * `core/math/MathUtils.kt` — Radians/degrees conversion, numeric clamping, smoothstep.
  * `core/types/` — `EngineState`, `TrackingQuality`, `PlaneType`, `ModelFormat`.
* **Definition of Done (DoD)**:
  * Full matrix multiplication verified ($A \times A^{-1} = I$).
  * Quaternion SLERP verified smoothly from 0.0 to 1.0 without inversion flips.
  * Zero memory allocations inside tight vector addition loops.

#### Inner Phase 1.2: Error Handling & Event Contracts (`core/error`, `core/contracts`)
* **Modules & Files**:
  * `core/error/EngineError.kt` — Sealed class hierarchy: `ArCoreNotInstalled`, `CameraPermissionDenied`, `SessionCreateFailed`, `TrackingLost`, `ModelLoadFailed`, `MediaPipeInitFailed`.
  * `core/error/EngineResult.kt` — Functional type-safe wrapper (`EngineResult<T>`) eliminating uncaught runtime exceptions.
  * `core/error/EngineCallbacks.kt` — Central observer interface for tracking updates, model placement, gestures, and errors.
  * `core/contracts/` — Clean module interfaces: `ITrackingModule`, `IRendererModule`, `IVisionModule`, `IInteractionModule`, `ISceneModule`, `ISensingModule`, `IAudioModule`.
* **Definition of Done (DoD)**:
  * Any failure across the engine returns a typed `EngineError` through `EngineCallbacks.onEngineError`.
  * No external module is coupled to an implementation class; all communication adheres to interfaces.

#### Inner Phase 1.3: Platform Lifecycle & Capability Verification (`platform/session`, `platform/permissions`, `platform/capability`)
* **Modules & Files**:
  * `platform/capability/DeviceCapabilityChecker.kt` — Probes ARCore availability (`ArCoreApk.checkAvailability`), Vulkan 1.1 support, and hardware camera capabilities.
  * `platform/capability/FallbackMode.kt` — State classification: `FULL_AR` vs `NO_AR_COMPASS`.
  * `platform/permissions/PermissionManager.kt` — Clean wrapper for Android `Manifest.permission.CAMERA` requests without leaking Activity code.
  * `platform/permissions/PermissionState.kt` — `Granted`, `Denied`, `PermanentlyDenied`.
  * `platform/session/SessionConfig.kt` — Configures ARCore: Focus mode, PlaneFindingMode, LightEstimationMode, DepthMode.
  * `platform/session/ArInstallFlow.kt` — State machine handling `ArCoreApk.requestInstall` prompts.
  * `platform/session/ArSessionManager.kt` — Owns creation, resume, pause, and disposal of the ARCore `Session`.
* **Definition of Done (DoD)**:
  * App checks camera permission cleanly and requests ARCore installation if missing.
  * ARCore session initializes, pauses on background, resumes cleanly on foreground without memory leaks or crash.

#### Inner Phase 1.4: Observability, Profiling & Diagnostics (`diagnostics/`)
* **Modules & Files**:
  * `diagnostics/logging/LogLevel.kt` & `EngineLogger.kt` — Subsystem-tagged structured logging.
  * `diagnostics/metrics/MetricsSnapshot.kt` & `PerformanceSampler.kt` — Rolling 60-frame statistical sampler.
  * `diagnostics/metrics/EngineMetricsCollector.kt` — Tracks real-time FPS, frame latency, tracking state, hand confidence.
  * `diagnostics/overlay/DiagnosticsConfig.kt` & `OverlayDiagnosticsRenderer.kt` — Debug HUD Canvas overlay.
* **Definition of Done (DoD)**:
  * In debug mode, FPS and tracking quality overlay render over the screen.
  * Release mode strips debug overlays completely with zero overhead.

---

### OUTER PHASE 2: HARDWARE SENSING & 6-DoF SLAM SPATIAL ENGINE
**Primary Objective**: Stream raw camera frames to memory with zero-copy buffer pooling, compute 6-DoF metric camera poses, detect physical floors/tables, and maintain persistent Euclidean world anchors.

#### Inner Phase 2.1: Camera Buffer Ingestion (`sensing/camera`, `sensing/depth`)
* **Modules & Files**:
  * `sensing/camera/FrameMetadata.kt` — Timestamp nanoseconds, display orientation, sensor sensitivity.
  * `sensing/camera/CameraIntrinsics.kt` — Focal lengths ($f_x, f_y$), principal points ($c_x, c_y$), image dimensions.
  * `sensing/camera/CameraFrameProvider.kt` — Ingests `Frame.acquireCameraImage()` in `YUV_420_888` format, manages a recyclable zero-copy buffer pool (capacity = 2) for MediaPipe.
  * `sensing/depth/DepthConfig.kt`, `DepthFrame.kt`, `DepthFrameProvider.kt` — Ingests 16-bit raw hardware depth images (`acquireDepthImage16Bits`).
* **Definition of Done (DoD)**:
  * Camera images acquired at 30–60 Hz without throwing `NotYetAvailableException` or leaking Android `Image` native buffers.
  * Buffer pool reuses allocations; zero GC pauses during camera streaming.

#### Inner Phase 2.2: 6-DoF Camera Tracking & Pose Synchronization (`tracking/slam`)
* **Modules & Files**:
  * `tracking/slam/CameraProjection.kt` — ARCore camera View Matrix ($4 \times 4$) and Projection Matrix ($4 \times 4$) with near/far clipping planes.
  * `tracking/slam/TrackingState.kt` — Snapshot containing: `cameraPose`, `quality` (`NORMAL`, `LIMITED`, `NONE`), timestamp, ambient light intensity.
  * `tracking/slam/ArTrackingEngine.kt` — Implements `ITrackingModule`. Updates ARCore `Frame`, extracts camera transform, computes metric translation $\Delta \vec{T}$.
* **Definition of Done (DoD)**:
  * Camera pose coordinates change smoothly as the phone physically moves in 3D space.
  * Tracking quality changes trigger appropriate events via `EngineCallbacks`.

#### Inner Phase 2.3: Physical Plane Detection & Geometry Meshing (`tracking/planes`)
* **Modules & Files**:
  * `tracking/planes/DetectedPlane.kt` — Plane ID, center pose, bounding rectangle extents ($X, Z$), 2D convex hull polygon vertices.
  * `tracking/planes/PlaneDetector.kt` — Polls `frame.getUpdatedTrackables(Plane::class.java)`, filters planes by size and orientation (Horizontal Up, Horizontal Down, Vertical).
  * `tracking/planes/PlaneVisualizer.kt` — Constructs vertex buffers representing the physical boundary polygon for rendering plane visual guides.
* **Definition of Done (DoD)**:
  * Real-world tables and floors detected within 1.5 seconds of camera scan.
  * Convex hull polygon accurately outlines physical surface boundaries.

#### Inner Phase 2.4: World Anchors & Spatial Locking (`tracking/anchors`, `tracking/relocalization`)
* **Modules & Files**:
  * `tracking/anchors/AnchorState.kt` & `SpatialAnchor.kt` — Container linking anchor UUID, real-world `Pose`, and the underlying ARCore `Anchor`.
  * `tracking/anchors/AnchorManager.kt` — Creates anchors from surface hit tests (`hitResult.createAnchor()`), updates anchor poses each frame, safely detaches deleted anchors.
  * `tracking/relocalization/RelocalizationState.kt` & `MapPersistenceManager.kt` — Serialization of spatial anchor coordinates for cross-session restoration.
* **Definition of Done (DoD)**:
  * Anchored point remains completely motionless in physical space when walking 360° around it (drift < 1 cm).
  * Anchors cleanly detached when models are deleted, freeing internal native ARCore memory.

---

### OUTER PHASE 3: PHOTOREALISTIC PBR 3D RENDERING
**Primary Objective**: Initialize Google Filament, synchronize virtual camera optics to the physical phone camera, stream rear-camera video as a background texture, render realistic metallic/rough materials with contact shadows, and project an interactive placement reticle onto detected surfaces.

#### Inner Phase 3.1: Filament Graphics Context & Render Loop (`renderer/core`)
* **Modules & Files**:
  * `renderer/core/SurfaceManager.kt` — Manages Android `SurfaceView` / `SurfaceHolder.Callback`, creates and resizes Filament `SwapChain`.
  * `renderer/core/FilamentContext.kt` — Encapsulates Filament `Engine`, `Renderer`, `Scene`, `View`, and camera entities as a clean singleton engine instance.
  * `renderer/core/RenderLoop.kt` — Driven by Android `Choreographer` (16.6 ms tick). Orchestrates frame updates and executes `renderer.render(view)`.
* **Definition of Done (DoD)**:
  * Filament initializes with Vulkan (or OpenGL ES 3.1 fallback) without memory leaks.
  * Sustained 60 FPS frame loop executing cleanly on the render thread.

#### Inner Phase 3.2: Real-World Camera Stream & Optics Synchronization (`renderer/camera`)
* **Modules & Files**:
  * `renderer/camera/CameraStreamBinder.kt` — Binds the ARCore camera external texture (GL_TEXTURE_EXTERNAL_OES) into Filament's `Stream` / `CameraStream`.
  * `renderer/camera/FilamentCameraSync.kt` — Synchronizes ARCore camera projection and view matrices directly into the Filament `Camera` component every frame:
    $$\mathbf{V}_{\text{filament}} = \mathbf{V}_{\text{arcore}}, \quad \mathbf{P}_{\text{filament}} = \mathbf{P}_{\text{arcore}}$$
* **Definition of Done (DoD)**:
  * The physical camera feed displays seamlessly as the full-screen background behind virtual 3D content.
  * Virtual 3D objects maintain zero perspective shear or optical misalignment with real-world objects.

#### Inner Phase 3.3: Interactive Placement Reticle (`renderer/reticle`)
* **Modules & Files**:
  * `renderer/reticle/ReticleConfig.kt` — Outer ring radius (0.15 m), inner dot radius, color ARGB, opacity parameters.
  * `renderer/reticle/ReticleAnimator.kt` — Easing animation for scale pulses and smooth fade-in/fade-out based on tracking quality.
  * `renderer/reticle/ReticleRenderer.kt` — Constructs a circular Filament mesh, positions it at the intersection of the screen center ray and the nearest detected physical plane.
* **Definition of Done (DoD)**:
  * Reticle glides smoothly along real physical floors and tables as the user points their phone.
  * Reticle changes state/hides immediately if tracking is lost or points away from a valid surface.

#### Inner Phase 3.4: Environmental Lighting & Real-World Shadows (`renderer/lighting`)
* **Modules & Files**:
  * `renderer/lighting/EnvironmentLoader.kt` — Ingests KTX-format Image-Based Lighting (IBL) environment maps.
  * `renderer/lighting/ShadowSystem.kt` — Creates an invisible, shadow-receptive floor plane beneath the model to cast real contact shadows onto physical tables.
  * `renderer/lighting/LightingSystem.kt` — Blends ARCore real-time spherical harmonics / ambient light estimation with Filament directional sun lighting.
* **Definition of Done (DoD)**:
  * Models cast realistic soft contact shadows onto physical floors.
  * Model reflectivity and brightness dynamically adapt to room lighting conditions.

#### Inner Phase 3.5: 3D Model Loading & GPU Asset Ingestion (`renderer/assets`, `renderer/materials`)
* **Modules & Files**:
  * `renderer/assets/AssetRegistry.kt` — Tracks Filament entities, renderables, and transform components indexed by Model UUID.
  * `renderer/assets/ModelCache.kt` — In-memory LRU cache storing loaded 3D asset buffers.
  * `renderer/assets/ModelLoader.kt` — Reads `.glb` / `.gltf` binary streams using `gltfio` `AssetLoader` & `ResourceLoader`, populates Filament vertex/index buffers.
  * `renderer/materials/MaterialVariant.kt` & `MaterialLibrary.kt` — Loads compiled `.filamat` materials and creates per-model `MaterialInstance` objects.
* **Definition of Done (DoD)**:
  * Complex mechanical GLB models load from storage in < 500 ms without freezing the UI thread.
  * Materials render with photorealistic PBR metallic-roughness qualities.

---

### OUTER PHASE 4: SCENE GRAPH & MECHANICAL DISASSEMBLY
**Primary Objective**: Manage the 3D scene hierarchy, bind placed models to real-world anchors, compute dynamic bounding volumes, execute smooth exploded-view disassembly animations on sub-parts, and illuminate selected parts with an emissive selection glow.

#### Inner Phase 4.1: Hierarchical Scene Graph & Transform Mathematics (`scenegraph/tree`)
* **Modules & Files**:
  * `scenegraph/tree/TransformStack.kt` — Accumulates affine transformations down the node hierarchy:
    $$\mathbf{M}_{\text{world}} = \mathbf{M}_{\text{parent}} \times (\mathbf{T} \times \mathbf{R} \times \mathbf{S})$$
  * `scenegraph/tree/SceneNode.kt` — Represents an individual part (e.g. `piston_01`, `spark_plug`) holding local translation, rotation, scale, child nodes, and Filament entity handles.
  * `scenegraph/tree/SceneNodeTree.kt` — Ingests the glTF node tree, provides indexed node lookups by name, and supports dynamic reparenting.
* **Definition of Done (DoD)**:
  * Manipulating a parent node moves all sub-parts accurately in lockstep.
  * Node search by name resolves in $\mathcal{O}(1)$ via hashed dictionary lookup.

#### Inner Phase 4.2: Model Placement & World-Space Spatial Binding (`scenegraph/model`, `scenegraph/state`)
* **Modules & Files**:
  * `scenegraph/model/ModelBounds.kt` — Computes 3D Axis-Aligned and Oriented Bounding Boxes (OBB) in world coordinates.
  * `scenegraph/model/ModelInstance.kt` — Binds a complete 3D scene hierarchy to a `SpatialAnchor`, maintaining real-world position and metric scale.
  * `scenegraph/model/ModelRegistry.kt` — Central repository of all active models in the room.
  * `scenegraph/state/SceneEvent.kt` & `SceneState.kt` — Immutable snapshot of the current scene state (active models, selected part, camera distance).
* **Definition of Done (DoD)**:
  * Placed models lock securely to their designated anchor.
  * Metric scale represents real-world size accurately (1.0 Filament unit = 1.0 real meter).

#### Inner Phase 4.3: Exploded View & Disassembly Engine (`scenegraph/animation`)
* **Modules & Files**:
  * `scenegraph/animation/AnimationCurve.kt` — Mathematical easing functions: `easeInOutCubic`, `overshootSpring`, `linear`.
  * `scenegraph/animation/AnimationState.kt` — `IDLE`, `EXPLODING`, `EXPLODED`, `COLLAPSING`, `CUSTOM_PATH`.
  * `scenegraph/animation/PartAnimator.kt` — Interpolates sub-part translations along designated explosion vectors:
    $$\vec{P}(t) = \vec{P}_{\text{origin}} + f_{\text{ease}}(t) \cdot (\Delta \vec{D}_{\text{explode}})$$
* **Definition of Done (DoD)**:
  * Triggering "Disassemble" smoothly drives every engine part outward along its mechanical disassembly vector.
  * Triggering "Assemble" returns every part to its exact factory seat with zero millimeter drift.

#### Inner Phase 4.4: Dynamic Part Selection & Emissive Highlighting (`renderer/materials/PartHighlighter`)
* **Modules & Files**:
  * `renderer/materials/PartHighlighter.kt` — Clones or modifies `MaterialInstance` properties on selected parts, animating an emissive neon pulse while dimming unselected parts.
* **Definition of Done (DoD)**:
  * Selecting a sub-part immediately highlights it visually without causing shader re-compilation or frame stutter.

---

### OUTER PHASE 5: COMPUTER VISION HAND TRACKING & SPATIAL INTERACTION
**Primary Objective**: Detect hands and 21 anatomical landmarks asynchronously from the rear camera feed, filter coordinate jitter with a 1€ filter, project finger touches into 3D world space, perform Ray-OBB hit detection, and interpret spatial gestures (pinch-rotate, two-hand metric scaling, part grabbing).

#### Inner Phase 5.1: Asynchronous MediaPipe Vision Pipeline (`vision/hands`)
* **Modules & Files**:
  * `vision/hands/HandTrackingConfig.kt` — Max hands (2), detection confidence threshold (0.65), tracking confidence threshold (0.65), model asset path (`mediapipe/hand_landmarker.task`).
  * `vision/hands/HandLandmarkResult.kt` — Container storing 21 landmarks $(x, y, z)$, handedness (`Left`/`Right`), and detection confidence.
  * `vision/hands/HandTrackingPipeline.kt` — Implements `IVisionModule`. Initializes MediaPipe `HandLandmarker` on a dedicated background `HandlerThread` in `RunningMode.LIVE_STREAM`. Employs a bounded queue (capacity = 2, dropping oldest) to guarantee zero impact on 3D rendering.
* **Definition of Done (DoD)**:
  * MediaPipe processes frames in 15–25 ms without dropping rendering below 60 FPS.
  * 21 landmarks per hand extracted accurately when a hand enters the rear camera view.

#### Inner Phase 5.2: Landmark Coordinate Transformation & Jitter Filtering (`vision/landmarks`)
* **Modules & Files**:
  * `vision/landmarks/HandLandmark.kt` — Enum indexing all 21 keypoints (`WRIST`, `THUMB_TIP`, `INDEX_FINGER_TIP`, etc.).
  * `vision/landmarks/LandmarkFilter.kt` — 1€ Adaptive Low-Pass Filter ($f_c = f_{c,\min} + \beta |\dot{x}|$) eliminating hand trembling at low speed while keeping high-speed moves lag-free.
  * `vision/landmarks/LandmarkConverter.kt` — Converts normalized $[0, 1]$ MediaPipe landmark coordinates into viewport pixel coordinates, accounting for device orientation and aspect ratios.
* **Definition of Done (DoD)**:
  * Hand landmark jitter reduced by > 80% without introducing perceptible latency.
  * Screen pixel coordinates match real fingertip positions in the camera feed.

#### Inner Phase 5.3: 3D Raycasting & Ray-OBB Hit Detection (`interaction/raycast`, `interaction/bounds`)
* **Modules & Files**:
  * `interaction/raycast/ScreenUnprojector.kt` — Inverts the camera View-Projection matrix to cast a ray from 2D screen coordinates into 3D world space:
    $$\vec{R}_{\text{world}} = (\mathbf{P} \times \mathbf{V})^{-1} \begin{bmatrix} x_{\text{ndc}} \\ y_{\text{ndc}} \\ -1 \\ 1 \end{bmatrix}$$
  * `interaction/bounds/CollisionTester.kt` — Fast Slab-Method Ray-OBB intersection test returning exact distance and intersection point.
  * `interaction/bounds/BoundingBoxTracker.kt` — Dynamically updates Oriented Bounding Boxes for all models and sub-parts every frame.
  * `interaction/raycast/RaycastResult.kt` & `RaycastEngine.kt` — Implements `IInteractionModule.hitTest()`. Identifies the exact model or sub-part targeted by a fingertip or screen tap.
* **Definition of Done (DoD)**:
  * Fingertip ray accurately hits small sub-parts (e.g. spark plugs, bolts) at distances up to 3 meters.
  * Raycast test executes in < 0.2 ms per model on mobile CPU.

#### Inner Phase 5.4: Spatial Gesture State Machine (`interaction/gestures`, `interaction/events`)
* **Modules & Files**:
  * `interaction/gestures/GestureConfig.kt` — Pinch distance threshold ($< 40 \text{ mm}$ anatomical distance), hold time (250 ms), hysteresis margins.
  * `interaction/gestures/GestureDetector.kt` — Computes thumb-to-index distance normalized by hand palm width to detect stable pinches regardless of hand distance from camera.
  * `interaction/gestures/GestureStateMachine.kt` — Finite State Machine:
    $$\text{IDLE} \longleftrightarrow \text{HOVERING} \longleftrightarrow \text{PINCHED} \longleftrightarrow \text{DRAGGING} \longleftrightarrow \text{TWO\_HAND\_SCALING}$$
  * `interaction/events/InteractionEvent.kt` & `InteractionDispatcher.kt` — Sealed events (`PinchStart`, `OrbitRotate`, `UniformScale`, `PartSelected`) dispatched to the scene graph and engine listeners.
* **Definition of Done (DoD)**:
  * Pinching index and thumb firmly grabs the model; moving the hand rotates/orbits the model smoothly.
  * Two-hand pinch smoothly scales the model up/down with zero sudden jumping.
  * Releasing fingers smoothly transitions the engine back to `IDLE` state.

---

### OUTER PHASE 6: HOST FACADE & FLUTTER BRIDGE
**Primary Objective**: Assemble all subsystems behind a single pure-Kotlin `SpatialXrEngine` facade, embed the engine into Flutter using an Android `PlatformView`, and establish bidirectional communication via `MethodChannel` and `EventChannel`.

#### Inner Phase 6.1: Unified Engine Coordinator Facade (`bridge/engine`)
* **Modules & Files**:
  * `bridge/engine/EngineConfig.kt` — Configuration container: camera resolution, initial tracking quality, hand tracking toggle, debug overlay toggle.
  * `bridge/engine/EngineLifecycle.kt` — Standard lifecycle hooks: `init()`, `resume()`, `pause()`, `destroy()`, `onSurfaceAvailable()`.
  * `bridge/engine/SpatialXrEngine.kt` — Pure Kotlin facade (zero Flutter SDK dependencies). Coordinates `ArSessionManager`, `ArTrackingEngine`, `FilamentSceneRenderer`, `HandTrackingPipeline`, `SceneNodeTree`, and `GestureStateMachine` into a unified API:
    * `placeModel(glbPath: String, hitResult: HitResult)`
    * `disassembleModel(modelId: String, explosionFactor: Float)`
    * `selectPart(modelId: String, partName: String)`
    * `setHandTrackingEnabled(enabled: Boolean)`
* **Definition of Done (DoD)**:
  * A single call to `SpatialXrEngine.init()` starts all subsystems in correct dependency order.
  * Destroying the engine frees 100% of native C++/GPU allocations.

#### Inner Phase 6.2: Android PlatformView & Native Surface Embedding (`bridge/flutter`)
* **Modules & Files**:
  * `bridge/flutter/SpatialXrPlatformView.kt` — Implements Flutter `PlatformView`. Owns the native Android `SurfaceView` and forwards Flutter lifecycle events to `SpatialXrEngine`.
  * `bridge/flutter/SpatialXrPlugin.kt` — Implements `FlutterPlugin`. Registers the `PlatformViewFactory` under view identifier `"com.spatialos.engine/spatial_view"`.
* **Definition of Done (DoD)**:
  * Flutter app renders the native camera feed and 3D graphics inside an `AndroidView` widget seamlessly.

#### Inner Phase 6.3: Method & Event Channels (`bridge/flutter`)
* **Modules & Files**:
  * `bridge/flutter/MethodChannelHandler.kt` — Routes incoming Dart method calls (`"loadModel"`, `"explode"`, `"toggleHands"`, `"reset"`) to `SpatialXrEngine`.
  * `bridge/flutter/EventChannelEmitter.kt` — Streams engine callbacks (`TrackingStateChanged`, `ModelPlaced`, `PartSelected`, `GestureDetected`, `EngineError`) to Dart listeners.
* **Definition of Done (DoD)**:
  * Flutter UI buttons trigger instant model explosion and assembly.
  * Real-time metrics and tracking states stream to Flutter at 60 Hz without UI thread jank.

---

### OUTER PHASE 7: EXTENDED XR (SPATIAL AUDIO, MULTI-USER, OPENXR)
**Primary Objective**: Deliver binaural spatial audio positioned in 3D world coordinates, multi-user real-time pose synchronization, and the OpenXR hardware abstraction layer for custom DIY smart glasses.

#### Inner Phase 7.1: Binaural 3D Spatial Audio (`audio/spatial`, `audio/player`)
* **Modules & Files**:
  * `audio/spatial/AudioListener.kt` — Updates virtual listener head position from camera pose every frame.
  * `audio/spatial/SpatialAudioSource.kt` — Binds an audio emitter to a 3D model/part coordinate.
  * `audio/spatial/SpatialAudioEngine.kt` — Initializes Google Resonance Audio with HRTF room acoustic models.
  * `audio/player/AudioAssetLoader.kt`, `AudioPlayer.kt`, `AudioState.kt` — Audio buffer playback.
* **Definition of Done (DoD)**:
  * Sounds emitted by a virtual engine grow louder as the user physically walks closer, and pan realistically between ears as the user rotates their head.

#### Inner Phase 7.2: Real-Time Multi-User Pose Synchronization (`network/sync`, `network/protocol`)
* **Modules & Files**:
  * `network/protocol/SpatialProtocol.kt` & `MessageSerializer.kt` — Compact 24-byte binary serialization of 6-DoF poses.
  * `network/sync/PoseSyncMessage.kt`, `SyncState.kt`, `PoseSyncClient.kt` — Low-latency WebSocket client streaming spatial state updates.
* **Definition of Done (DoD)**:
  * Two separate devices in the same room view and interact with the same 3D model with latency < 30 ms.

#### Inner Phase 7.3: OpenXR Hardware Abstraction for DIY Smart Glasses (`bridge/openxr`)
* **Modules & Files**:
  * `bridge/openxr/OpenXrSession.kt` — Khronos OpenXR 1.1 session initialization (`xrCreateSession`, `xrBeginSession`).
  * `bridge/openxr/OpenXrSwapchain.kt` — Dual-eye stereoscopic rendering swapchains for micro-OLED displays.
  * `bridge/openxr/OpenXrInputMapper.kt` — Maps Monado / OpenXR actions directly to the engine's `InteractionEvent` types.
* **Definition of Done (DoD)**:
  * The engine core compiles against OpenXR headers, proving hardware portability from mobile screens to DIY smart glasses.

---

## 🎯 EXECUTION MATRIX & STEP-BY-STEP SEQUENCE

| Step | Phase Target | Primary Focus | Output Files |
| :---: | :--- | :--- | :--- |
| **01** | **Phase 1.1** | Vector & Matrix Math | `core/math/*`, `core/types/*` |
| **02** | **Phase 1.2** | Errors & Contracts | `core/error/*`, `core/contracts/*` |
| **03** | **Phase 1.3** | Platform Lifecycle | `platform/session/*`, `platform/permissions/*`, `platform/capability/*` |
| **04** | **Phase 1.4** | Diagnostics & HUD | `diagnostics/metrics/*`, `diagnostics/overlay/*`, `diagnostics/logging/*` |
| **05** | **Phase 2.1** | Camera Buffers | `sensing/camera/*`, `sensing/depth/*` |
| **06** | **Phase 2.2** | SLAM Tracking | `tracking/slam/*` |
| **07** | **Phase 2.3** | Plane Detection | `tracking/planes/*` |
| **08** | **Phase 2.4** | World Anchors | `tracking/anchors/*`, `tracking/relocalization/*` |
| **09** | **Phase 3.1** | Filament Setup | `renderer/core/*` |
| **10** | **Phase 3.2** | Camera Stream | `renderer/camera/*` |
| **11** | **Phase 3.3** | Floor Reticle | `renderer/reticle/*` |
| **12** | **Phase 3.4** | Lighting & Shadows | `renderer/lighting/*` |
| **13** | **Phase 3.5** | Model Loading | `renderer/assets/*`, `renderer/materials/*` |
| **14** | **Phase 4.1** | Node Transforms | `scenegraph/tree/*` |
| **15** | **Phase 4.2** | Model Instances | `scenegraph/model/*`, `scenegraph/state/*` |
| **16** | **Phase 4.3** | Disassembly Engine| `scenegraph/animation/*` |
| **17** | **Phase 4.4** | Part Highlights | `renderer/materials/PartHighlighter.kt` |
| **18** | **Phase 5.1** | MediaPipe Worker | `vision/hands/*` |
| **19** | **Phase 5.2** | 1€ Jitter Filter | `vision/landmarks/*` |
| **20** | **Phase 5.3** | Ray-OBB Testing | `interaction/raycast/*`, `interaction/bounds/*` |
| **21** | **Phase 5.4** | Gesture FSM | `interaction/gestures/*`, `interaction/events/*` |
| **22** | **Phase 6.1** | Engine Facade | `bridge/engine/*` |
| **23** | **Phase 6.2** | PlatformView | `bridge/flutter/SpatialXrPlatformView.kt`, `SpatialXrPlugin.kt` |
| **24** | **Phase 6.3** | Channels Bridge | `bridge/flutter/MethodChannelHandler.kt`, `EventChannelEmitter.kt` |
| **25** | **Phase 7.1** | 3D Spatial Audio | `audio/spatial/*`, `audio/player/*` |
| **26** | **Phase 7.2** | Multi-User Sync | `network/sync/*`, `network/protocol/*` |
| **27** | **Phase 7.3** | OpenXR HAL | `bridge/openxr/*` |

---

### Core Operational Principles During Coding
1. **Zero Mock Implementations**: Real algorithms, real ARCore APIs, real Filament ECS calls, and real MediaPipe processing.
2. **Deterministic Step Verification**: Each inner phase compiles with `./gradlew.bat :engine:compileDebugKotlin` before progressing to the next.
3. **No Git Commands**: All work remains local on disk without git invocations.

