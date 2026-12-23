# 14 — SpatialOS XR Engine: Phase 5 Detailed Execution Plan
> **Standard Compliance**: PAANDA.GROUP Company Engineering Standard (v1.0)  
> **Target Scope**: OUTER PHASE 5 — Computer Vision Hand Tracking & Spatial Interaction  
> **Layers Covered**: L06 (Vision) · L08 (Interaction)  
> **Total Files**: Exactly 16 Essential Kotlin Files (Phase A)  
> **Deferred to Phase B**: `vision/depth_ml` (2 files) & `vision/segmentation` (2 files)  
> **Core Objective**: Real-time 21-landmark hand tracking (MediaPipe), 1€ jitter filtering, 3D Ray-OBB collision testing, and spatial gesture manipulation (pinch-rotate, two-hand scaling, part selection)  
> **Rules**: No Git Commands · Only Necessary Works · Inward Dependency Flow · Zero Allocations in Render Loop

---

## 1. EXECUTIVE ALIGNMENT & GOVERNANCE RULES

Per the **PAANDA.GROUP Company Engineering Standard** (`00_GOVERNANCE/engineering-principles.md` & `06_ARCHITECTURE/dependency-rules.md`), this execution plan enforces the following non-negotiable rules across all 16 files:

1. **Only Necessary Works for a Functional Spatial Engine (Phase A Focus)**:
   * **IN SCOPE**: MediaPipe Hand Landmarker (`hand_landmarker.task`), 21 3D anatomical landmarks, 1€ adaptive jitter filtering, 2D-to-3D screen ray unprojection, Ray-OBB part hit-testing, and spatial gesture recognition (pinch, grab, two-hand metric scale).
   * **EXCLUDED (Phase B Deferred)**: `vision/depth_ml` (ONNX Runtime monocular depth) and `vision/segmentation` (ML Kit selfie segmentation). These are speculative extended features for standalone DIY glasses and background removal, not required for the core mobile AR engine.
2. **Inward Dependency Flow**:
   * `vision/` (L06) depends **only** on:
     * L01 `core/` (Math, Types, Errors, Contracts like `IVisionModule`)
     * L03 `sensing/` (Camera frames / `Image` buffers)
   * `interaction/` (L08) depends **only** on:
     * L01 `core/` (Math, Types, Errors, Contracts like `IInteractionModule`)
     * L04 `tracking/` (Camera pose, Projection matrices, Raycast hit results)
     * L06 `vision/` (Hand landmarks and pinch positions)
     * L07 `scenegraph/` (Model bounds, part names, `ISceneModule`)
   * Zero imports from higher layers (`bridge/`, `audio/`, `network/`).
3. **One Responsibility Per Unit (SRP)**:
   * Every file has exactly one class, interface, or data contract with a single reason to change:
     * `HandTrackingPipeline`: Owns MediaPipe lifecycle and background processing thread.
     * `LandmarkFilter`: Pure mathematical 1€ low-pass filtering.
     * `ScreenUnprojector`: Mathematical matrix inversion for 2D screen to 3D world ray.
     * `CollisionTester`: Pure geometric Ray-OBB / Ray-AABB intersection math.
     * `GestureStateMachine`: Finite State Machine managing gesture transitions.
     * `RaycastEngine`: Coordinates raycasting and implements `IInteractionModule`.
4. **Zero Memory Allocation in 60 FPS Render Loops**:
   * 3D Ray-OBB testing and landmark conversions run frame-by-frame. Pre-allocated scratch matrices, double buffers, and ray containers must be reused without heap allocation.
5. **Decoupled Asynchronous Processing**:
   * MediaPipe neural inference runs on a dedicated background `HandlerThread` (`VisionWorkerThread`) with a bounded queue (capacity = 2, dropping oldest). Camera frames are processed asynchronously without ever stalling the 60 FPS Filament render loop.
6. **Strict No-Git Directives**:
   * **NEVER** run `git add`, `git commit`, `git push`, or any git command under any circumstances.

---

## 2. FILE INVENTORY & EXECUTION SUB-PHASES

Phase 5 comprises **4 sequential sub-phases** covering **16 files**:

| Sub-Phase | Module Directory | File Count | Core Deliverable |
| :--- | :--- | :---: | :--- |
| **Stage 5.1** | `vision/hands/` | 3 | Asynchronous MediaPipe pipeline, bounded queue worker, and landmark result |
| **Stage 5.2** | `vision/landmarks/` | 3 | 21-landmark anatomical enumeration, 1€ adaptive jitter filter, and viewport coordinate converter |
| **Stage 5.3** | `interaction/raycast/` & `interaction/bounds/` | 5 | 2D-to-3D screen unprojector, Ray-OBB collision tester, dynamic bounding box tracker, and raycast engine (`IInteractionModule`) |
| **Stage 5.4** | `interaction/gestures/` & `interaction/events/` | 5 | Normalized pinch gesture detector, finite state machine, interaction events, and scene dispatcher |
| **TOTAL** | | **16** | |

---

## 3. DETAILED TECHNICAL SPECIFICATIONS PER SUB-PHASE

---

### SUB-PHASE 5.1: ASYNCHRONOUS MEDIAPIPE VISION PIPELINE (3 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/vision/hands/`

#### 1. `vision/hands/HandTrackingConfig.kt`
* **Responsibility**: Configuration container for MediaPipe Tasks Vision Hand Landmarker.
* **Type**: `data class HandTrackingConfig`
* **Package**: `com.spatialos.engine.vision.hands`
* **Properties**:
  * `val maxHands: Int = 2` — Supports one or both hands for two-handed scaling.
  * `val minHandDetectionConfidence: Float = 0.65f`
  * `val minHandPresenceConfidence: Float = 0.65f`
  * `val minTrackingConfidence: Float = 0.65f`
  * `val modelAssetPath: String = "mediapipe/hand_landmarker.task"`
  * `val enableAsyncProcessing: Boolean = true`

#### 2. `vision/hands/HandLandmarkResult.kt`
* **Responsibility**: Data container storing the 21 3D anatomical keypoints, handedness, and confidence score for a detected hand.
* **Type**: `data class HandLandmarkResult`
* **Package**: `com.spatialos.engine.vision.hands`
* **Properties**:
  * `val handIndex: Int` (0 or 1)
  * `val isRightHand: Boolean`
  * `val confidence: Float`
  * `val landmarks: List<Vector3f>` — 21 normalized coordinates $(x, y \in [0, 1], z \text{ depth})$.
  * `val worldLandmarks: List<Vector3f>? = null` — 3D metric coordinates in camera space.
  * `val timestampNs: Long = System.nanoTime()`
* **Methods**:
  * `fun getLandmark(landmark: HandLandmark): Vector3f = landmarks[landmark.index]`
  * `fun getThumbTip(): Vector3f = landmarks[4]`
  * `fun getIndexTip(): Vector3f = landmarks[8]`
  * `fun getWrist(): Vector3f = landmarks[0]`

#### 3. `vision/hands/HandTrackingPipeline.kt`
* **Responsibility**: Implements `IVisionModule`. Initializes MediaPipe `HandLandmarker` on a dedicated background `HandlerThread`, ingests CPU camera frames asynchronously via a bounded queue (capacity = 2, dropping stale frames), and delivers filtered hand landmarks to interaction listeners.
* **Type**: `class HandTrackingPipeline(context: Context, config: HandTrackingConfig) : IVisionModule`
* **Package**: `com.spatialos.engine.vision.hands`
* **Interfaces**: `com.spatialos.engine.core.contracts.IVisionModule`
* **Properties**:
  * `private var handLandmarker: HandLandmarker? = null`
  * `private var backgroundThread: HandlerThread? = null`
  * `private var backgroundHandler: Handler? = null`
  * `var isTrackingEnabled: Boolean = true`
  * `var onHandDetected: ((List<HandLandmarkResult>) -> Unit)? = null`
* **Methods**:
  * `override fun init(config: Any): EngineResult<Unit>` — Sets up `HandLandmarker` with `RunningMode.LIVE_STREAM`.
  * `override fun processFrame(frameBuffer: Any, timestampNs: Long)` — Ingests camera `Image` or `Bitmap`, converts to `MPImage`, and submits to background thread.
  * `override fun setTrackingEnabled(enabled: Boolean)`
  * `override fun destroy()` — Quits background thread, releases MediaPipe native graph.

---

### SUB-PHASE 5.2: LANDMARK TRANSFORMATION & JITTER FILTERING (3 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/vision/landmarks/`

#### 4. `vision/landmarks/HandLandmark.kt`
* **Responsibility**: Strongly-typed enum mapping the standard 21 anatomical landmarks of the human hand defined by MediaPipe.
* **Type**: `enum class HandLandmark(val index: Int)`
* **Package**: `com.spatialos.engine.vision.landmarks`
* **Members**:
  * `WRIST(0)`, `THUMB_CMC(1)`, `THUMB_MCP(2)`, `THUMB_IP(3)`, `THUMB_TIP(4)`
  * `INDEX_FINGER_MCP(5)`, `INDEX_FINGER_PIP(6)`, `INDEX_FINGER_DIP(7)`, `INDEX_FINGER_TIP(8)`
  * `MIDDLE_FINGER_MCP(9)`, `MIDDLE_FINGER_PIP(10)`, `MIDDLE_FINGER_DIP(11)`, `MIDDLE_FINGER_TIP(12)`
  * `RING_FINGER_MCP(13)`, `RING_FINGER_PIP(14)`, `RING_FINGER_DIP(15)`, `RING_FINGER_TIP(16)`
  * `PINKY_MCP(17)`, `PINKY_PIP(18)`, `PINKY_DIP(19)`, `PINKY_TIP(20)`

#### 5. `vision/landmarks/LandmarkFilter.kt`
* **Responsibility**: Implements the **1€ (One Euro) Adaptive Low-Pass Filter** for 3D coordinates. Dynamically balances jitter reduction at low speeds against responsiveness at high speeds:
  $$f_c = f_{c,\min} + \beta \cdot |\dot{x}|$$
  $$\alpha = \frac{1}{1 + \frac{1}{2\pi \cdot f_c \cdot \Delta t}}$$
  $$\hat{x}_k = \alpha x_k + (1 - \alpha) \hat{x}_{k-1}$$
* **Type**: `class LandmarkFilter(minCutoff: Float = 1.0f, beta: Float = 0.007f, dCutoff: Float = 1.0f)`
* **Package**: `com.spatialos.engine.vision.landmarks`
* **Methods**:
  * `fun filter(landmarkIndex: Int, rawPos: Vector3f, timestampSeconds: Float): Vector3f`
  * `fun reset()`

#### 6. `vision/landmarks/LandmarkConverter.kt`
* **Responsibility**: Converts normalized $[0, 1]$ MediaPipe landmark coordinates into viewport pixel coordinates $[x_{\text{px}}, y_{\text{px}}]$, accounting for screen rotation and camera aspect ratio.
* **Type**: `class LandmarkConverter(viewportWidth: Int, viewportHeight: Int)`
* **Package**: `com.spatialos.engine.vision.landmarks`
* **Methods**:
  * `fun toScreenSpace(normalized: Vector3f, rotationDegrees: Int = 0): Vector2f`
  * `fun updateDimensions(width: Int, height: Int)`

---

### SUB-PHASE 5.3: 3D RAYCASTING & RAY-OBB HIT DETECTION (5 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/interaction/raycast/` & `engine/src/main/kotlin/com/spatialos/engine/interaction/bounds/`

#### 7. `interaction/raycast/ScreenUnprojector.kt`
* **Responsibility**: Inverts camera View and Projection matrices to cast a 3D parametric ray $\vec{R}(t) = \vec{O} + t \cdot \vec{D}$ from a 2D screen coordinate $[x_{\text{px}}, y_{\text{px}}]$ into 3D world space:
  $$\vec{R}_{\text{world}} = (\mathbf{P} \times \mathbf{V})^{-1} \begin{bmatrix} x_{\text{ndc}} \\ y_{\text{ndc}} \\ -1 \\ 1 \end{bmatrix}$$
* **Type**: `class ScreenUnprojector`
* **Package**: `com.spatialos.engine.interaction.raycast`
* **Methods**:
  * `fun unproject(screenX: Float, screenY: Float, viewWidth: Int, viewHeight: Int, viewMatrix: Matrix4f, projMatrix: Matrix4f): Ray3D`

#### 8. `interaction/bounds/CollisionTester.kt`
* **Responsibility**: Pure geometric intersection routines using the Kay-Kajiya Slab method for Ray-AABB and Ray-OBB (Oriented Bounding Box) testing.
* **Type**: `object CollisionTester`
* **Package**: `com.spatialos.engine.interaction.bounds`
* **Methods**:
  * `fun testRayAabb(ray: Ray3D, aabb: BoundingBox): Float?`
  * `fun testRayObb(ray: Ray3D, localAabb: BoundingBox, worldTransform: Matrix4f): Float?`

#### 9. `interaction/bounds/BoundingBoxTracker.kt`
* **Responsibility**: Tracks and caches world-space Oriented Bounding Boxes for all active placed `ModelInstance`s and individual mechanical sub-parts.
* **Type**: `class BoundingBoxTracker(private val modelRegistry: ModelRegistry)`
* **Package**: `com.spatialos.engine.interaction.bounds`
* **Methods**:
  * `fun updateBounds()`
  * `fun getModelBounds(modelId: String): ModelBounds?`
  * `fun getPartBounds(modelId: String, partName: String): ModelBounds?`

#### 10. `interaction/raycast/RaycastResult.kt`
* **Responsibility**: Data class holding the results of a spatial raycast test.
* **Type**: `data class RaycastResult`
* **Package**: `com.spatialos.engine.interaction.raycast`
* **Properties**:
  * `val hitModelId: String?`
  * `val hitPartName: String?`
  * `val distanceMeters: Float`
  * `val hitWorldPoint: Vector3f`
  * `val ray: Ray3D`

#### 11. `interaction/raycast/RaycastEngine.kt`
* **Responsibility**: Implements `IInteractionModule`. Coordinates 2D-to-3D screen unprojection and Ray-OBB intersection testing against the `BoundingBoxTracker`.
* **Type**: `class RaycastEngine(private val modelRegistry: ModelRegistry, private val boxTracker: BoundingBoxTracker) : IInteractionModule`
* **Package**: `com.spatialos.engine.interaction.raycast`
* **Interfaces**: `com.spatialos.engine.core.contracts.IInteractionModule`
* **Methods**:
  * `override fun castRay(screenPoint: Vector2f): Ray3D`
  * `override fun testHit(ray: Ray3D): String?` — Returns hit model ID or null.
  * `fun testHitDetailed(ray: Ray3D): RaycastResult?` — Returns detailed model + part hit.

---

### SUB-PHASE 5.4: SPATIAL GESTURE STATE MACHINE & EVENT DISPATCHING (5 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/interaction/gestures/` & `engine/src/main/kotlin/com/spatialos/engine/interaction/events/`

#### 12. `interaction/gestures/GestureConfig.kt`
* **Responsibility**: Tuning parameters for pinch detection and gesture thresholds.
* **Type**: `data class GestureConfig`
* **Package**: `com.spatialos.engine.interaction.gestures`
* **Properties**:
  * `val pinchDistanceThresholdMeters: Float = 0.045f` (45 mm thumb-to-index distance)
  * `val pinchReleaseThresholdMeters: Float = 0.065f` (65 mm with hysteresis to prevent flutter)
  * `val pinchHoldTimeMs: Long = 200L`
  * `val minScaleDistanceMeters: Float = 0.10f` (Two-hand separation)

#### 13. `interaction/gestures/GestureDetector.kt`
* **Responsibility**: Analyzes hand landmarks, normalizes pinch distance against palm width (distance between wrist and middle MCP) to handle varying camera distances, and detects single-hand pinch vs. two-hand span.
* **Type**: `class GestureDetector(config: GestureConfig)`
* **Package**: `com.spatialos.engine.interaction.gestures`
* **Methods**:
  * `fun isPinching(hand: HandLandmarkResult): Boolean`
  * `fun getPinchCenter(hand: HandLandmarkResult): Vector3f`
  * `fun getTwoHandDistance(handA: HandLandmarkResult, handB: HandLandmarkResult): Float`

#### 14. `interaction/gestures/GestureStateMachine.kt`
* **Responsibility**: Finite State Machine managing gesture state transitions:
  $$\text{IDLE} \longleftrightarrow \text{HOVERING} \longleftrightarrow \text{PINCHED} \longleftrightarrow \text{DRAGGING} \longleftrightarrow \text{TWO\_HAND\_SCALING}$$
* **Type**: `class GestureStateMachine(private val detector: GestureDetector)`
* **Package**: `com.spatialos.engine.interaction.gestures`
* **Methods**:
  * `fun update(hands: List<HandLandmarkResult>, deltaTimeSeconds: Float): GestureState`
  * `fun reset()`

#### 15. `interaction/events/InteractionEvent.kt`
* **Responsibility**: Sealed hierarchy of interaction domain events.
* **Type**: `sealed class InteractionEvent`
* **Package**: `com.spatialos.engine.interaction.events`
* **Variants**:
  * `class PinchStart(val handIndex: Int, val worldPoint: Vector3f) : InteractionEvent()`
  * `class PinchUpdate(val handIndex: Int, val delta: Vector3f) : InteractionEvent()`
  * `class PinchEnd(val handIndex: Int) : InteractionEvent()`
  * `class TwoHandScale(val scaleFactor: Float, val center: Vector3f) : InteractionEvent()`
  * `class PartTapped(val modelId: String, val partName: String) : InteractionEvent()`
  * `class PartHovered(val modelId: String, val partName: String) : InteractionEvent()`

#### 16. `interaction/events/InteractionDispatcher.kt`
* **Responsibility**: Dispatches `InteractionEvent`s to the `ModelRegistry`, `PartAnimator`, and `EngineCallbacks`.
* **Type**: `class InteractionDispatcher(private val modelRegistry: ModelRegistry, private val callbacks: EngineCallbacks?)`
* **Package**: `com.spatialos.engine.interaction.events`
* **Methods**:
  * `fun dispatch(event: InteractionEvent)`
  * `fun addListener(listener: (InteractionEvent) -> Unit)`

---

## 4. STEP-BY-STEP IMPLEMENTATION & COMPILATION SEQUENCE

```
Stage 5.1: MediaPipe Hand Tracking Pipeline (3 files)
  ├── Step 01: vision/hands/HandTrackingConfig.kt
  ├── Step 02: vision/hands/HandLandmarkResult.kt
  └── Step 03: vision/hands/HandTrackingPipeline.kt (implements IVisionModule)
  └── [GATE 1]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Stage 5.2: Landmark Transformation & Jitter Filtering (3 files)
  ├── Step 04: vision/landmarks/HandLandmark.kt
  ├── Step 05: vision/landmarks/LandmarkFilter.kt (1€ adaptive filter)
  └── Step 06: vision/landmarks/LandmarkConverter.kt
  └── [GATE 2]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Stage 5.3: 3D Raycasting & Ray-OBB Hit Detection (5 files)
  ├── Step 07: interaction/raycast/ScreenUnprojector.kt
  ├── Step 08: interaction/bounds/CollisionTester.kt
  ├── Step 09: interaction/bounds/BoundingBoxTracker.kt
  ├── Step 10: interaction/raycast/RaycastResult.kt
  └── Step 11: interaction/raycast/RaycastEngine.kt (implements IInteractionModule)
  └── [GATE 3]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Stage 5.4: Spatial Gesture State Machine & Event Dispatching (5 files)
  ├── Step 12: interaction/gestures/GestureConfig.kt
  ├── Step 13: interaction/gestures/GestureDetector.kt
  ├── Step 14: interaction/gestures/GestureStateMachine.kt
  ├── Step 15: interaction/events/InteractionEvent.kt
  └── Step 16: interaction/events/InteractionDispatcher.kt
  └── [GATE 4]: Final Phase 5 Compile check -> ./gradlew.bat :engine:compileDebugKotlin
```

---

## 5. QUALITY GATES & VERIFICATION CRITERIA

Before Phase 5 is marked COMPLETE, the following criteria must be satisfied:

1. **Compilation Check**:
   * `./gradlew.bat :engine:compileDebugKotlin` completes with `BUILD SUCCESSFUL` (code 0) and 0 errors.
2. **Inward Dependency Compliance**:
   * `vision/` imports only `core/` and `sensing/`. Zero imports from `renderer/` or `bridge/`.
   * `interaction/` imports only `core/`, `tracking/`, `vision/`, and `scenegraph/`. Zero imports from `bridge/` or `audio/`.
3. **Threading Isolation**:
   * MediaPipe `HandLandmarker` runs strictly on its dedicated `HandlerThread` without blocking the main Looper or Filament rendering.
4. **Zero Allocations in Raycast & Filter Loops**:
   * Pre-allocated matrix and vector buffers used for continuous screen unprojection and filtering ticks.
5. **Strict No-Git Enforcement**:
   * Zero git commands executed.

