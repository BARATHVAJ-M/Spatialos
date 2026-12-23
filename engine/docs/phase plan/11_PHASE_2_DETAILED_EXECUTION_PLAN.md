# 11 — SpatialOS XR Engine: Phase 2 Detailed Execution Plan
> **Standard Compliance**: PAANDA.GROUP Company Engineering Standard (v1.0)  
> **Target Scope**: OUTER PHASE 2 — Hardware Sensing & 6-DoF SLAM Spatial Engine  
> **Layers Covered**: L03 (Sensing) · L04 (Tracking)  
> **Total Files**: Exactly 19 Kotlin Files  
> **Rule**: No Git Commands · Zero Mock Implementations · Inward Dependency Flow Only · Zero Allocations in Frame Loop

---

## 1. EXECUTIVE ALIGNMENT & GOVERNANCE RULES

Per the **PAANDA.GROUP Company Engineering Standard** (`00_GOVERNANCE/engineering-principles.md` & `06_ARCHITECTURE/dependency-rules.md`), this execution plan enforces the following non-negotiable rules across all 19 files:

1. **Inward Dependency Flow**:
   * `sensing/` (Layer L03) depends **only** on L01 (`core/`) and native Android / ARCore hardware sensor APIs (`android.media.Image`, `android.hardware.Sensor`, `com.google.ar.core.Frame`). Zero imports from `tracking/`, `renderer/`, or `scenegraph/`.
   * `tracking/` (Layer L04) depends **only** on L01 (`core/`), L02 (`platform/`), L03 (`sensing/`), and ARCore tracking classes. Zero imports from `renderer/`, `vision/`, `interaction/`, or `bridge/`.
2. **One Responsibility Per Unit**:
   * Every file has exactly one class, interface, or data contract with a single reason to change.
3. **Explicit Over Implicit & Fail Fast**:
   * Zero unhandled exceptions. All recoverable errors are wrapped in `EngineResult<T>` and dispatched through `EngineCallbacks.onEngineError(EngineError)`.
4. **Hardware Adaptation (Realme Narzo 50 Profile)**:
   * **No ToF Sensor**: Depth acquisition in `sensing/depth/` must verify `session.isDepthModeSupported()` before calling `acquireDepthImage16Bits()`. If unsupported, return typed `EngineResult.failure(EngineError.CameraFrameUnavailable())` rather than crashing with `UnsupportedConfigurationException`.
   * **Optical Intrinsics Stability**: Intrinsics calculations must assume fixed-focus geometry to prevent mathematical projection distortion.
5. **Zero Memory Allocation in 60 FPS Frame Loops**:
   * Frame ingestors, matrix transforms, and plane boundary tessellations must reuse pre-allocated buffers (`ShortBuffer`, `FloatBuffer`, `ByteBuffer`) or circular pools (capacity = 2) to eliminate Garbage Collection (GC) pauses during active spatial tracking.
6. **Strict No-Git Directives**:
   * **NEVER** run `git add`, `git commit`, `git push`, or any git command under any circumstances.

---

## 2. FILE INVENTORY & EXECUTION STAGES

Phase 2 comprises **4 sequential sub-phases** covering **19 files**:

| Sub-Phase | Domain Layer | Module Directories | File Count | Dependency Pre-requisites |
| :--- | :--- | :--- | :---: | :--- |
| **Stage 2.1** | **L03 Sensing** | `sensing/camera/`, `sensing/depth/`, `sensing/imu/` | 8 | Phase 1 (Core & Platform) |
| **Stage 2.2** | **L04 Tracking** | `tracking/slam/` | 3 | Stage 2.1 + ARCore Session |
| **Stage 2.3** | **L04 Tracking** | `tracking/planes/` | 3 | Stage 2.1, 2.2 + Core Math |
| **Stage 2.4** | **L04 Tracking** | `tracking/anchors/`, `tracking/relocalization/` | 5 | Stage 2.2, 2.3 + Core Types |
| **TOTAL** | | | **19** | |

---

## 3. DETAILED TECHNICAL SPECIFICATIONS PER SUB-PHASE

---

### SUB-PHASE 2.1: CAMERA BUFFER INGESTION & HARDWARE SENSING (8 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/sensing/`

#### 1. `sensing/camera/FrameMetadata.kt`
* **Responsibility**: Immutable container for frame timing and hardware camera sensor exposure metadata.
* **Type**: `data class FrameMetadata`
* **Package**: `com.spatialos.engine.sensing.camera`
* **Properties**:
  * `val timestampNs: Long` — Nanosecond hardware timestamp synchronized with the monotonic clock.
  * `val displayRotationDegrees: Int` — Physical display rotation relative to natural orientation (0, 90, 180, 270).
  * `val exposureDurationNs: Long` — Optical exposure time in nanoseconds (for motion blur estimation).
  * `val sensorSensitivityIso: Int` — ISO sensor sensitivity (for low-light detection).
  * `val lensAperture: Float` — Optical lens aperture in f-stops (e.g. 1.8f).

#### 2. `sensing/camera/CameraIntrinsics.kt`
* **Responsibility**: Pinhole camera geometric model parameters extracted from the physical sensor optics.
* **Type**: `data class CameraIntrinsics`
* **Package**: `com.spatialos.engine.sensing.camera`
* **Properties**:
  * `val focalLengthX: Float` — Focal length in pixels ($f_x$).
  * `val focalLengthY: Float` — Focal length in pixels ($f_y$).
  * `val principalPointX: Float` — Optical center horizontal coordinate ($c_x$).
  * `val principalPointY: Float` — Optical center vertical coordinate ($c_y$).
  * `val imageWidth: Int` — Sensor frame horizontal resolution.
  * `val imageHeight: Int` — Sensor frame vertical resolution.
* **Methods**:
  * `fun toProjectionMatrix(nearPlane: Float = 0.1f, farPlane: Float = 100.0f): Matrix4f` — Generates a standard OpenGL column-major projection matrix from intrinsics.
  * `fun unproject(screenX: Float, screenY: Float, depthMeters: Float): Vector3f` — Converts a screen pixel coordinate into 3D metric camera space coordinates:
    $$X = \frac{(x - c_x) \cdot Z}{f_x}, \quad Y = \frac{(y - c_y) \cdot Z}{f_y}, \quad Z = \text{depthMeters}$$

#### 3. `sensing/camera/CameraFrameProvider.kt`
* **Responsibility**: Safely acquires the latest CPU `Image` buffer (`YUV_420_888`) from ARCore `Frame.acquireCameraImage()`. Manages a zero-copy circular buffer pool (capacity = 2) to eliminate GC pressure. Implements `ISensingModule`.
* **Type**: `class CameraFrameProvider`
* **Package**: `com.spatialos.engine.sensing.camera`
* **Interfaces**: `com.spatialos.engine.core.contracts.ISensingModule`
* **Key Mechanisms**:
  * Catches `NotYetAvailableException`, `ResourceExhaustedException`, `DeadlineExceededException`.
  * Maintains an atomic active frame reference to prevent native C++ memory leaks in `android.media.Image`.
  * Implements `acquireLatestCameraFrame(): Any?` and `releaseFrame(frame: Any)`.
* **Methods**:
  * `fun acquireCameraImage(frame: com.google.ar.core.Frame): EngineResult<android.media.Image>`
  * `fun extractMetadata(frame: com.google.ar.core.Frame): FrameMetadata`
  * `fun extractIntrinsics(frame: com.google.ar.core.Frame): CameraIntrinsics`
  * `override fun acquireLatestCameraFrame(): Any?`
  * `override fun releaseFrame(frame: Any)`
  * `fun release()`

#### 4. `sensing/depth/DepthConfig.kt`
* **Responsibility**: Configuration settings for ARCore hardware and raw depth stream ingestion.
* **Type**: `data class DepthConfig`
* **Package**: `com.spatialos.engine.sensing.depth`
* **Enums**:
  * `enum class DepthMode { DISABLED, RAW, SMOOTHED }`
* **Properties**:
  * `val mode: DepthMode = DepthMode.RAW`
  * `val maxRangeMeters: Float = 5.0f`
  * `val minConfidenceThreshold: Int = 30` (Confidence scale 0–255)

#### 5. `sensing/depth/DepthFrame.kt`
* **Responsibility**: Encapsulates 16-bit raw millimeter depth data and 8-bit confidence buffers from the depth sensor.
* **Type**: `data class DepthFrame`
* **Package**: `com.spatialos.engine.sensing.depth`
* **Properties**:
  * `val depthBuffer: java.nio.ShortBuffer` — 16-bit millimeter depth samples.
  * `val confidenceBuffer: java.nio.ByteBuffer?` — Optional 8-bit per-pixel confidence values.
  * `val width: Int` — Depth image width.
  * `val height: Int` — Depth image height.
  * `val timestampNs: Long` — Depth image timestamp.
* **Methods**:
  * `fun getMillimeters(x: Int, y: Int): Int` — Extracts millimeter depth with bounds check.
  * `fun getMeters(x: Int, y: Int): Float = getMillimeters(x, y) * 0.001f`
  * `fun getConfidence(x: Int, y: Int): Int` — Returns confidence score (0..255).

#### 6. `sensing/depth/DepthFrameProvider.kt`
* **Responsibility**: Ingests `Frame.acquireDepthImage16Bits()` and confidence images. Features a graceful fallback check for devices lacking hardware ToF (e.g., Realme Narzo 50) without throwing unhandled exceptions.
* **Type**: `class DepthFrameProvider(private val config: DepthConfig = DepthConfig())`
* **Package**: `com.spatialos.engine.sensing.depth`
* **Methods**:
  * `fun acquireDepthFrame(frame: com.google.ar.core.Frame, isDepthSupported: Boolean): EngineResult<DepthFrame>`
  * `fun release()`

#### 7. `sensing/imu/ImuReading.kt`
* **Responsibility**: High-frequency calibrated linear accelerometer and angular gyroscope data point.
* **Type**: `data class ImuReading`
* **Package**: `com.spatialos.engine.sensing.imu`
* **Properties**:
  * `val acceleration: Vector3f` — Linear acceleration in $m/s^2$ along $(X, Y, Z)$ axes.
  * `val angularVelocity: Vector3f` — Angular velocity in $rad/s$ around $(X, Y, Z)$ axes.
  * `val timestampNs: Long` — Hardware sensor timestamp.
  * `val accuracy: Int` — Android `SensorManager.SENSOR_STATUS_*` value.

#### 8. `sensing/imu/ImuDataProvider.kt`
* **Responsibility**: Connects to Android `SensorManager`, samples accelerometer (`TYPE_ACCELEROMETER`) and gyroscope (`TYPE_GYROSCOPE_UNCALIBRATED`) at 200 Hz, and computes a complementary-filtered gravity vector.
* **Type**: `class ImuDataProvider(private val context: android.content.Context)`
* **Package**: `com.spatialos.engine.sensing.imu`
* **Interfaces**: `android.hardware.SensorEventListener`
* **Methods**:
  * `fun start(sampleRateHz: Int = 200): EngineResult<Unit>`
  * `fun stop()`
  * `fun getLatestReading(): ImuReading?`
  * `fun getGravityVector(): Vector3f` — Normalized direction of gravity in device coordinates.

---

### SUB-PHASE 2.2: 6-DoF VIO POSE ESTIMATOR & CAMERA SLAM (3 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/tracking/slam/`

#### 9. `tracking/slam/CameraProjection.kt`
* **Responsibility**: Extracts and formats OpenGL-compatible $4 \times 4$ View and Projection matrices from ARCore's `Camera` component.
* **Type**: `data class CameraProjection`
* **Package**: `com.spatialos.engine.tracking.slam`
* **Properties**:
  * `val viewMatrix: Matrix4f` — 6-DoF inverted world-to-camera transform.
  * `val projectionMatrix: Matrix4f` — Geometric camera perspective projection.
  * `val nearClipPlane: Float`
  * `val farClipPlane: Float`
* **Companion Methods**:
  * `fun fromCamera(camera: com.google.ar.core.Camera, viewWidth: Int, viewHeight: Int, near: Float = 0.05f, far: Float = 100.0f): CameraProjection`

#### 10. `tracking/slam/TrackingState.kt`
* **Responsibility**: Complete instantaneous snapshot of the 6-DoF SLAM system for a single frame.
* **Type**: `data class TrackingState`
* **Package**: `com.spatialos.engine.tracking.slam`
* **Properties**:
  * `val cameraPose: Pose` — Metric world pose of the camera sensor.
  * `val quality: TrackingQuality` — `NONE`, `LIMITED`, `NORMAL`.
  * `val timestampNs: Long` — Frame capture timestamp.
  * `val ambientIntensity: Float` — Normalized environmental light intensity (0.0f to 1.0f).
  * `val lightColorCorrection: FloatArray?` — 4-element RGB color correction vector from ARCore light estimation.
  * `val isTracking: Boolean get() = quality == TrackingQuality.NORMAL`

#### 11. `tracking/slam/ArTrackingEngine.kt`
* **Responsibility**: Primary implementation of `ITrackingModule`. Updates the ARCore `Session`, handles coordinate conversion between ARCore and OpenGL conventions, extracts camera poses, performs surface hit testing, and detects tracking degradation.
* **Type**: `class ArTrackingEngine(private val sessionManager: com.spatialos.engine.platform.session.ArSessionManager)`
* **Package**: `com.spatialos.engine.tracking.slam`
* **Interfaces**: `com.spatialos.engine.core.contracts.ITrackingModule`
* **Methods**:
  * `override fun init(sessionContext: Any): EngineResult<Unit>`
  * `override fun update(): EngineResult<Pose>`
  * `fun updateFrame(): EngineResult<Pair<com.google.ar.core.Frame, TrackingState>>`
  * `override fun getTrackingQuality(): TrackingQuality`
  * `override fun createAnchor(pose: Pose): EngineResult<String>`
  * `override fun removeAnchor(anchorId: String): EngineResult<Unit>`
  * `fun hitTest(screenX: Float, screenY: Float): List<com.google.ar.core.HitResult>`
  * `fun hitTestInstantPlacement(screenX: Float, screenY: Float, approximateDistanceMeters: Float = 1.5f): List<com.google.ar.core.HitResult>`
  * `override fun destroy()`

---

### SUB-PHASE 2.3: PHYSICAL PLANE DETECTION & GEOMETRY MESHING (3 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/tracking/planes/`

#### 12. `tracking/planes/DetectedPlane.kt`
* **Responsibility**: Immutable representation of an identified real-world physical surface (table, floor, wall).
* **Type**: `data class DetectedPlane`
* **Package**: `com.spatialos.engine.tracking.planes`
* **Properties**:
  * `val id: String` — Unique plane identifier string.
  * `val type: PlaneType` — `HORIZONTAL_UP`, `HORIZONTAL_DOWN`, or `VERTICAL`.
  * `val centerPose: Pose` — Position and orientation of the plane center.
  * `val extentX: Float` — Physical width in meters along the local X axis.
  * `val extentZ: Float` — Physical length in meters along the local Z axis.
  * `val polygonVertices: List<Vector3f>` — 2D convex boundary polygon vertices expressed in 3D world space.
* **Methods**:
  * `fun isPoseInPolygon(worldPoint: Vector3f): Boolean` — Point-in-polygon ray-casting test.

#### 13. `tracking/planes/PlaneDetector.kt`
* **Responsibility**: Polls `Frame.getUpdatedTrackables(Plane::class.java)`, classifies surface normal vectors, filters micro-planes (e.g. area < 0.04 m²), and tracks persistent active surfaces across frames.
* **Type**: `class PlaneDetector`
* **Package**: `com.spatialos.engine.tracking.planes`
* **Methods**:
  * `fun updatePlanes(frame: com.google.ar.core.Frame): List<DetectedPlane>`
  * `fun getActivePlanes(): List<DetectedPlane>`
  * `fun findPlaneById(id: String): DetectedPlane?`
  * `fun clear()`

#### 14. `tracking/planes/PlaneVisualizer.kt`
* **Responsibility**: Tessellates physical plane boundary polygons into vertex buffers (`FloatBuffer`) and index buffers (`ShortBuffer`) for line loops (outer border) and triangle fans (plane surface fill).
* **Type**: `class PlaneVisualizer`
* **Package**: `com.spatialos.engine.tracking.planes`
* **Methods**:
  * `fun generateBoundaryMesh(plane: DetectedPlane): Pair<java.nio.FloatBuffer, java.nio.ShortBuffer>` — Outer contour line loop.
  * `fun generatePolygonTriangles(plane: DetectedPlane): Pair<java.nio.FloatBuffer, java.nio.ShortBuffer>` — Convex hull triangulation for translucent plane fill.

---

### SUB-PHASE 2.4: WORLD ANCHORS, HIT-TESTING & MAP RELOCALIZATION (5 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/tracking/anchors/` & `tracking/relocalization/`

#### 15. `tracking/anchors/AnchorState.kt`
* **Responsibility**: Lifecycle tracking state of an active Euclidean world anchor.
* **Type**: `enum class AnchorState`
* **Package**: `com.spatialos.engine.tracking.anchors`
* **Members**:
  * `TRACKING` — The underlying native anchor is actively tracked by SLAM.
  * `PAUSED` — Tracking is temporarily degraded or suspended.
  * `STOPPED` — Anchor has been explicitly detached or unrecoverably lost.

#### 16. `tracking/anchors/SpatialAnchor.kt`
* **Responsibility**: Concrete container binding a unique UUID, mathematical `Pose`, and the underlying native ARCore `Anchor` reference.
* **Type**: `data class SpatialAnchor`
* **Package**: `com.spatialos.engine.tracking.anchors`
* **Properties**:
  * `val id: String` — Unique anchor UUID.
  * `val worldPose: Pose` — Synchronized 6-DoF world coordinate pose.
  * `val state: AnchorState` — Current tracking state.
  * `val nativeAnchor: com.google.ar.core.Anchor?` — Reference to underlying ARCore anchor.
  * `val creationTimestampNs: Long` — Monotonic timestamp of anchor instantiation.

#### 17. `tracking/anchors/AnchorManager.kt`
* **Responsibility**: Manages the complete lifecycle of spatial anchors: creates native anchors from physical surface hit results, updates poses each frame, and safely detaches deleted anchors to prevent native C++ memory leaks.
* **Type**: `class AnchorManager`
* **Package**: `com.spatialos.engine.tracking.anchors`
* **Methods**:
  * `fun createAnchor(session: com.google.ar.core.Session, pose: Pose): EngineResult<SpatialAnchor>`
  * `fun createAnchorFromHit(hitResult: com.google.ar.core.HitResult): EngineResult<SpatialAnchor>`
  * `fun updateAnchors(): Map<String, SpatialAnchor>`
  * `fun detachAnchor(anchorId: String): EngineResult<Unit>`
  * `fun getAnchor(anchorId: String): SpatialAnchor?`
  * `fun getAllAnchors(): List<SpatialAnchor>`
  * `fun clearAll()`

#### 18. `tracking/relocalization/RelocalizationState.kt`
* **Responsibility**: State machine representation for spatial map loading and visual-inertial relocalization.
* **Type**: `enum class RelocalizationState`
* **Package**: `com.spatialos.engine.tracking.relocalization`
* **Members**:
  * `UNINITIALIZED` — No map loaded or relocalization not engaged.
  * `SEARCHING` — Analyzing optical features to match against saved map keyframes.
  * `LOCALIZING` — Pose convergence in progress; candidate matches found.
  * `LOCALIZED` — 6-DoF pose successfully relocalized to the stored map coordinates.
  * `FAILED` — Relocalization timed out or environmental features changed too drastically.

#### 19. `tracking/relocalization/MapPersistenceManager.kt`
* **Responsibility**: Serialization and deserialization of spatial anchor coordinates and topological graphs to local encrypted app storage. Provides the bridge for persistent coordinate alignment across app sessions and future Phase B smart glasses map reuse.
* **Type**: `class MapPersistenceManager(private val storageDir: java.io.File)`
* **Package**: `com.spatialos.engine.tracking.relocalization`
* **Methods**:
  * `fun saveAnchorGraph(fileName: String, anchors: List<SpatialAnchor>): EngineResult<Unit>`
  * `fun loadAnchorGraph(fileName: String): EngineResult<List<Pair<String, Pose>>>`
  * `fun deleteMap(fileName: String): Boolean`
  * `fun getRelocalizationState(): RelocalizationState`

---

## 4. STEP-BY-STEP IMPLEMENTATION & COMPILATION SEQUENCE

To guarantee complete architectural compliance and error-free builds, execution must strictly follow this numbered sequence:

```
Step 01: sensing/camera/FrameMetadata.kt
Step 02: sensing/camera/CameraIntrinsics.kt
Step 03: sensing/camera/CameraFrameProvider.kt
Step 04: sensing/depth/DepthConfig.kt
Step 05: sensing/depth/DepthFrame.kt
Step 06: sensing/depth/DepthFrameProvider.kt
Step 07: sensing/imu/ImuReading.kt
Step 08: sensing/imu/ImuDataProvider.kt
  [GATE 1]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Step 09: tracking/slam/CameraProjection.kt
Step 10: tracking/slam/TrackingState.kt
Step 11: tracking/slam/ArTrackingEngine.kt
  [GATE 2]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Step 12: tracking/planes/DetectedPlane.kt
Step 13: tracking/planes/PlaneDetector.kt
Step 14: tracking/planes/PlaneVisualizer.kt
  [GATE 3]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Step 15: tracking/anchors/AnchorState.kt
Step 16: tracking/anchors/SpatialAnchor.kt
Step 17: tracking/anchors/AnchorManager.kt
Step 18: tracking/relocalization/RelocalizationState.kt
Step 19: tracking/relocalization/MapPersistenceManager.kt
  [GATE 4]: Final Phase 2 Compile check -> ./gradlew.bat :engine:compileDebugKotlin
```

---

## 5. QUALITY GATES & VERIFICATION CRITERIA

Before Phase 2 is marked COMPLETE, the following quality criteria must be satisfied:

1. **Zero Warnings/Errors**:
   * `./gradlew.bat :engine:compileDebugKotlin` completes with `BUILD SUCCESSFUL` (code 0).
2. **Inward Dependency Check**:
   * Inspect all imports in `sensing/` — assert that zero `tracking.*`, `renderer.*`, or UI classes are imported.
   * Inspect all imports in `tracking/` — assert that zero `renderer.*` or UI classes are imported.
3. **Hardware Adaptation Check (Realme Narzo 50 Profile)**:
   * Verify `DepthFrameProvider` guards against unsupported depth mode and does not crash when `isDepthSupported == false`.
4. **Memory Leak & GC Safety Check**:
   * Every call to `Frame.acquireCameraImage()` in `CameraFrameProvider` must be paired with `image.close()` upon release.
   * Every `Anchor` managed by `AnchorManager` must call `anchor.detach()` upon removal.
5. **Strict No-Git Enforcement**:
   * No `git add`, `git commit`, or `git push` commands executed.

