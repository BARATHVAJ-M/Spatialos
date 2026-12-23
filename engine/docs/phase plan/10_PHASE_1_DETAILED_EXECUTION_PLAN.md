# 10 — SpatialOS XR Engine: Phase 1 Detailed Execution Plan
> **Standard Compliance**: PAANDA.GROUP Company Engineering Standard (v1.0)  
> **Target Scope**: OUTER PHASE 1 — Core Runtime, Platform Lifecycle & Diagnostics  
> **Layers Covered**: L01 (Core) · L02 (Platform) · L12 (Diagnostics)  
> **Total Files**: Exactly 36 Kotlin Files  
> **Rule**: No Git Commands · Zero Mock Implementations · Inward Dependency Flow Only

---

## 1. EXECUTIVE ALIGNMENT & GOVERNANCE RULES

Per the **PAANDA.GROUP Company Engineering Standard** (`00_GOVERNANCE/engineering-principles.md` & `06_ARCHITECTURE/dependency-rules.md`), this execution plan enforces the following non-negotiable rules across all 36 files:

1. **Inward Dependency Flow**:
   * `core/` imports **nothing** outside the Kotlin Standard Library. Zero Android framework classes (`android.*`), zero ARCore, zero Filament.
   * `platform/` imports only `core/` and the Android/ARCore SDKs.
   * `diagnostics/` imports `core/` and Android Canvas/Logcat utilities.
2. **One Responsibility Per Unit**:
   * Every file has exactly one class, interface, or sealed hierarchy with a single reason to change.
3. **Explicit Over Implicit & Fail Fast**:
   * Zero unhandled exceptions. All recoverable errors are wrapped in `EngineResult<T>` and dispatched through `EngineCallbacks.onEngineError(EngineError)`.
4. **Immutability by Default**:
   * All state objects (`Pose`, `MetricsSnapshot`, `SessionConfig`) are immutable `data class` types with `val` properties. Mutation is only permitted inside optimized math accumulators.
5. **Zero Memory Allocation in Frame Loops**:
   * Vector and matrix operators must support pre-allocated target buffers to prevent Garbage Collection (GC) pressure during 60 FPS execution.

---

## 2. FILE INVENTORY & EXECUTION STAGES

Phase 1 comprises **4 sequential sub-phases** covering **36 files**:

| Sub-Phase | Domain Layer | Module Directories | File Count | Dependency Pre-requisites |
| :--- | :--- | :--- | :---: | :--- |
| **Stage 1.1** | **L01 Core** | `core/math/`, `core/types/` | 12 | Kotlin Stdlib only |
| **Stage 1.2** | **L01 Core** | `core/error/`, `core/contracts/` | 10 | Stage 1.1 |
| **Stage 1.3** | **L02 Platform** | `platform/capability/`, `platform/permissions/`, `platform/session/` | 7 | Stage 1.1, 1.2 + ARCore SDK |
| **Stage 1.4** | **L12 Diagnostics** | `diagnostics/logging/`, `diagnostics/metrics/`, `diagnostics/overlay/` | 7 | Stage 1.1, 1.2 + Android Graphics |
| **TOTAL** | | | **36** | |

---

## 3. DETAILED TECHNICAL SPECIFICATIONS PER SUB-PHASE

---

### SUB-PHASE 1.1: MATHEMATICAL FOUNDATION & DOMAIN TYPES (12 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/core/`

#### 1. `core/types/EngineState.kt`
* **Responsibility**: System-wide lifecycle states of the spatial engine.
* **Type**: `enum class EngineState`
* **Members**:
  * `UNINITIALIZED` — Fresh instance; hardware and resources untouched.
  * `INITIALIZING` — Performing capability checks, acquiring camera, creating session.
  * `RUNNING` — Active 60 FPS tracking and rendering loop.
  * `PAUSED` — Application backgrounded; camera paused, GPU swapchain released.
  * `STOPPED` — Session terminated, native resources destroyed.
  * `ERROR` — Unrecoverable hardware or lifecycle failure.

#### 2. `core/types/TrackingQuality.kt`
* **Responsibility**: Discrete spatial tracking confidence reported by SLAM.
* **Type**: `enum class TrackingQuality`
* **Members**:
  * `NONE` — No motion tracking available (camera covered, excessive motion, initializing).
  * `LIMITED` — Tracking active but degraded (feature-poor walls, poor lighting, fast panning).
  * `NORMAL` — Full 6-DoF metric VIO tracking with high geometric stability.

#### 3. `core/types/PlaneType.kt`
* **Responsibility**: Classification of detected physical surfaces.
* **Type**: `enum class PlaneType`
* **Members**:
  * `HORIZONTAL_UP` — Floors, desks, table surfaces facing upward ($+Y$).
  * `HORIZONTAL_DOWN` — Ceilings, undersides facing downward ($-Y$).
  * `VERTICAL` — Walls, doors, vertical room dividers.

#### 4. `core/types/ModelFormat.kt`
* **Responsibility**: Supported 3D model formats.
* **Type**: `enum class ModelFormat`
* **Members**:
  * `GLB` — Self-contained binary glTF 2.0 (preferred format).
  * `GLTF` — Text glTF 2.0 with separate `.bin` / image buffers.

#### 5. `core/math/MathUtils.kt`
* **Responsibility**: High-efficiency scalar and trigonometric utility functions.
* **Type**: `object MathUtils`
* **Signatures**:
  * `const val PI: Float = 3.1415927f`
  * `const val DEG_TO_RAD: Float = PI / 180.0f`
  * `const val RAD_TO_DEG: Float = 180.0f / PI`
  * `fun clamp(value: Float, min: Float, max: Float): Float`
  * `fun lerp(start: Float, stop: Float, amount: Float): Float`
  * `fun smoothstep(edge0: Float, edge1: Float, x: Float): Float`
  * `fun toRadians(degrees: Float): Float = degrees * DEG_TO_RAD`
  * `fun toDegrees(radians: Float): Float = radians * RAD_TO_DEG`

#### 6. `core/math/Vector2f.kt`
* **Responsibility**: 2D coordinate container for screen pixels and UV texture coordinates.
* **Type**: `data class Vector2f(val x: Float = 0f, val y: Float = 0f)`
* **Signatures**:
  * `operator fun plus(other: Vector2f): Vector2f`
  * `operator fun minus(other: Vector2f): Vector2f`
  * `operator fun times(scalar: Float): Vector2f`
  * `fun length(): Float = kotlin.math.sqrt(x * x + y * y)`
  * `fun normalized(): Vector2f`

#### 7. `core/math/Vector3f.kt`
* **Responsibility**: 3D metric Euclidean vector in OpenGL/ARCore right-handed coordinates ($+X$ right, $+Y$ up, $-Z$ forward).
* **Type**: `data class Vector3f(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f)`
* **Signatures**:
  * `operator fun plus(other: Vector3f): Vector3f`
  * `operator fun minus(other: Vector3f): Vector3f`
  * `operator fun times(scalar: Float): Vector3f`
  * `operator fun unaryMinus(): Vector3f = Vector3f(-x, -y, -z)`
  * `fun dot(other: Vector3f): Float = x * other.x + y * other.y + z * other.z`
  * `fun cross(other: Vector3f): Vector3f`
  * `fun lengthSquared(): Float = x * x + y * y + z * z`
  * `fun length(): Float = kotlin.math.sqrt(lengthSquared())`
  * `fun normalized(): Vector3f`
  * `fun distanceTo(other: Vector3f): Float = (this - other).length()`
  * `fun lerp(target: Vector3f, alpha: Float): Vector3f`
  * `companion object`: `ZERO`, `ONE`, `FORWARD (0,0,-1)`, `BACK (0,0,1)`, `UP (0,1,0)`, `DOWN (0,-1,0)`, `RIGHT (1,0,0)`, `LEFT (-1,0,0)`

#### 8. `core/math/Quaternionf.kt`
* **Responsibility**: Unit quaternion representing non-gimbal-locking 3D spatial rotations.
* **Type**: `data class Quaternionf(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f, val w: Float = 1f)`
* **Signatures**:
  * `operator fun times(other: Quaternionf): Quaternionf` (Hamilton product)
  * `fun rotate(point: Vector3f): Vector3f`
  * `fun normalized(): Quaternionf`
  * `fun inverted(): Quaternionf = Quaternionf(-x, -y, -z, w)`
  * `fun slerp(target: Quaternionf, t: Float): Quaternionf` (Spherical Linear Interpolation with shortest-path cosine clamp)
  * `fun toEulerAngles(): Vector3f` (Yaw, Pitch, Roll in degrees)
  * `companion object`: `IDENTITY`, `fromAxisAngle(axis: Vector3f, angleRad: Float): Quaternionf`, `fromEuler(yawDeg: Float, pitchDeg: Float, rollDeg: Float): Quaternionf`

#### 9. `core/math/Matrix4f.kt`
* **Responsibility**: $4 \times 4$ column-major affine transformation matrix compatible with OpenGL, Filament, and ARCore camera matrices.
* **Type**: `class Matrix4f(val values: FloatArray = FloatArray(16))`
* **Signatures**:
  * Invariant: Internal array size must be exactly 16.
  * `operator fun get(row: Int, col: Int): Float = values[col * 4 + row]`
  * `operator fun set(row: Int, col: Int, v: Float) { values[col * 4 + row] = v }`
  * `operator fun times(other: Matrix4f): Matrix4f`
  * `fun multiply(rhs: Matrix4f, result: Matrix4f)` (Zero-allocation target multiplication)
  * `fun transformPoint(p: Vector3f): Vector3f` (Performs perspective divide: $x'/w, y'/w, z'/w$)
  * `fun transformDirection(d: Vector3f): Vector3f` (Ignores translation column)
  * `fun transpose(): Matrix4f`
  * `fun inverse(): Matrix4f?` (Analytical cofactor matrix inversion with determinant test $|A| > 10^{-6}$)
  * `companion object`: `identity(): Matrix4f`, `translation(t: Vector3f): Matrix4f`, `rotation(q: Quaternionf): Matrix4f`, `scaling(s: Vector3f): Matrix4f`, `perspective(fovYRad: Float, aspect: Float, near: Float, far: Float): Matrix4f`

#### 10. `core/math/Ray3D.kt`
* **Responsibility**: 3D geometric ray used for unprojection, screen touch selection, and hand raycasting.
* **Type**: `data class Ray3D(val origin: Vector3f, val direction: Vector3f)`
* **Signatures**:
  * Invariant: `direction` must be normalized during construction.
  * `fun getPoint(distance: Float): Vector3f = origin + direction * distance`

#### 11. `core/math/BoundingBox.kt`
* **Responsibility**: Axis-Aligned Bounding Box (AABB) and Oriented Bounding Box (OBB) for hit testing and collision detection.
* **Type**: `data class BoundingBox(val min: Vector3f, val max: Vector3f)`
* **Signatures**:
  * `val center: Vector3f get() = (min + max) * 0.5f`
  * `val extents: Vector3f get() = (max - min) * 0.5f`
  * `fun contains(point: Vector3f): Boolean`
  * `fun intersects(ray: Ray3D): Float?` (Slab method; returns minimum positive ray distance $t$ or `null`)
  * `fun transform(matrix: Matrix4f): BoundingBox`

#### 12. `core/math/Pose.kt`
* **Responsibility**: Rigid body 6-DoF metric pose container ($\mathbf{T} \in \mathbb{R}^3, \mathbf{Q} \in \mathbb{H}$).
* **Type**: `data class Pose(val translation: Vector3f = Vector3f.ZERO, val rotation: Quaternionf = Quaternionf.IDENTITY)`
* **Signatures**:
  * `fun toMatrix(): Matrix4f` ($\mathbf{M} = \mathbf{T} \times \mathbf{R}$)
  * `fun compose(relativePose: Pose): Pose`
  * `fun inverse(): Pose`
  * `companion object`: `IDENTITY = Pose()`, `fromMatrix(m: Matrix4f): Pose`

---

### SUB-PHASE 1.2: ERROR HANDLING & ENGINE CONTRACTS (10 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/core/`

#### 13. `core/error/EngineError.kt`
* **Responsibility**: Exhaustive, strongly typed sealed error hierarchy for the entire engine.
* **Type**: `sealed class EngineError(val code: String, val message: String, val cause: Throwable? = null)`
* **Subclasses**:
  * `class ArCoreNotInstalled(cause: Throwable? = null) : EngineError("AR_ERR_01", ...)`
  * `class ArCoreUnsupported(val device: String) : EngineError("AR_ERR_02", ...)`
  * `class CameraPermissionDenied : EngineError("CAM_ERR_01", ...)`
  * `class SessionInitializationFailed(cause: Throwable) : EngineError("SES_ERR_01", ...)`
  * `class TrackingLost(val reason: String) : EngineError("TRK_ERR_01", ...)`
  * `class AnchorCreationFailed(val reason: String, cause: Throwable? = null) : EngineError("ANC_ERR_01", ...)`
  * `class RendererInitializationFailed(cause: Throwable) : EngineError("RND_ERR_01", ...)`
  * `class ModelLoadFailed(val assetPath: String, cause: Throwable) : EngineError("MOD_ERR_01", ...)`
  * `class MediaPipeInitializationFailed(cause: Throwable) : EngineError("VIS_ERR_01", ...)`
  * `class OutOfMemory(val subsystem: String) : EngineError("SYS_ERR_OOM", ...)`

#### 14. `core/error/EngineResult.kt`
* **Responsibility**: Functional result monad preventing unchecked exceptions.
* **Type**: `sealed class EngineResult<out T>`
* **Subclasses**:
  * `data class Success<out T>(val data: T) : EngineResult<T>()`
  * `data class Failure(val error: EngineError) : EngineResult<Nothing>()`
* **Extensions**:
  * `fun <T> EngineResult<T>.getOrNull(): T?`
  * `inline fun <T> EngineResult<T>.onSuccess(action: (T) -> Unit): EngineResult<T>`
  * `inline fun <T> EngineResult<T>.onFailure(action: (EngineError) -> Unit): EngineResult<T>`

#### 15. `core/error/EngineCallbacks.kt`
* **Responsibility**: Observer interface delivering engine lifecycle and asynchronous events.
* **Type**: `interface EngineCallbacks`
* **Methods**:
  * `fun onStateChanged(state: EngineState)`
  * `fun onTrackingQualityChanged(quality: TrackingQuality)`
  * `fun onPlaneDetected(planeId: String, centerPose: Pose, type: PlaneType)`
  * `fun onModelPlaced(instanceId: String, worldPose: Pose)`
  * `fun onModelRemoved(instanceId: String)`
  * `fun onPartSelected(instanceId: String, partName: String)`
  * `fun onEngineError(error: EngineError)`
  * `fun onMetricsUpdate(fps: Float, frameTimeMs: Float, trackingQuality: TrackingQuality)`

#### 16–22. `core/contracts/` (7 Pure Module Contracts)
* **`ITrackingModule.kt`**:
  * `fun init(context: Any): EngineResult<Unit>`
  * `fun update(): EngineResult<Pose>`
  * `fun getTrackingQuality(): TrackingQuality`
  * `fun createAnchor(pose: Pose): EngineResult<String>`
  * `fun removeAnchor(anchorId: String): EngineResult<Unit>`
* **`IRendererModule.kt`**:
  * `fun init(surface: Any, width: Int, height: Int): EngineResult<Unit>`
  * `fun onSurfaceResized(width: Int, height: Int)`
  * `fun renderFrame(cameraPose: Pose, viewMatrix: Matrix4f, projMatrix: Matrix4f)`
  * `fun loadModel(modelId: String, assetPath: String): EngineResult<Unit>`
  * `fun destroy()`
* **`IVisionModule.kt`**:
  * `fun init(config: Any): EngineResult<Unit>`
  * `fun processFrame(frameBuffer: Any, timestampNs: Long)`
  * `fun setTrackingEnabled(enabled: Boolean)`
  * `fun destroy()`
* **`IInteractionModule.kt`**:
  * `fun castRay(screenPoint: Vector2f): Ray3D`
  * `fun testHit(ray: Ray3D): String?` (Returns part/model ID)
* **`ISceneModule.kt`**:
  * `fun attachModelToAnchor(modelId: String, anchorId: String)`
  * `fun setPartDisassemblyOffset(partName: String, offset: Vector3f)`
  * `fun highlightPart(partName: String, colorArgb: Int)`
* **`ISensingModule.kt`**:
  * `fun acquireLatestCameraFrame(): Any?`
  * `fun releaseFrame(frame: Any)`
* **`IAudioModule.kt`**:
  * `fun updateListenerPose(headPose: Pose)`
  * `fun playSpatialSound(soundAsset: String, worldPosition: Vector3f)`

---

### SUB-PHASE 1.3: PLATFORM LIFECYCLE & CAPABILITY MANAGEMENT (7 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/platform/`

#### 23. `platform/capability/FallbackMode.kt`
* **Responsibility**: System execution degradation strategy based on device hardware.
* **Type**: `enum class FallbackMode`
* **Members**:
  * `FULL_AR` — Hardware-accelerated 6-DoF VIO, surface planes, depth sensing, and Filament Vulkan.
  * `LIMITED_AR` — 6-DoF tracking with OpenGL ES fallback (depth API disabled).
  * `NO_AR_ROTATION_ONLY` — Device lacks ARCore support; relies on accelerometer/compass for 3-DoF model orientation.

#### 24. `platform/capability/DeviceCapabilityChecker.kt`
* **Responsibility**: Inspects Android device compatibility prior to session instantiation.
* **Type**: `class DeviceCapabilityChecker(private val context: android.content.Context)`
* **Signatures**:
  * `fun checkArCoreSupport(): EngineResult<Boolean>` (Wraps `ArCoreApk.getInstance().checkAvailability(context)`)
  * `fun isVulkanSupported(): Boolean` (Queries `PackageManager.FEATURE_VULKAN_HARDWARE_VERSION`)
  * `fun determineFallbackMode(): FallbackMode`

#### 25. `platform/permissions/PermissionState.kt`
* **Responsibility**: Represents camera permission status.
* **Type**: `sealed class PermissionState`
* **Members**:
  * `object Granted : PermissionState()`
  * `object Denied : PermissionState()`
  * `object NeedsRationale : PermissionState()`

#### 26. `platform/permissions/PermissionManager.kt`
* **Responsibility**: Encapsulates camera permission checks without leaking Activity dependencies.
* **Type**: `class PermissionManager(private val context: android.content.Context)`
* **Signatures**:
  * `fun hasCameraPermission(): Boolean = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED`
  * `fun getPermissionState(activity: android.app.Activity): PermissionState`

#### 27. `platform/session/SessionConfig.kt`
* **Responsibility**: Configuration properties applied to the native ARCore `Config`.
* **Type**: `data class SessionConfig(val planeFindingMode: PlaneFindingMode = PlaneFindingMode.HORIZONTAL_AND_VERTICAL, val depthMode: DepthMode = DepthMode.AUTOMATIC, val lightEstimationMode: LightEstimationMode = LightEstimationMode.ENVIRONMENTAL_HDR, val focusMode: FocusMode = FocusMode.AUTO)`

#### 28. `platform/session/ArInstallFlow.kt`
* **Responsibility**: State machine handling ARCore APK prompt and installation.
* **Type**: `class ArInstallFlow`
* **Signatures**:
  * `private var userRequestedInstall = true`
  * `fun requestInstallIfNeeded(activity: android.app.Activity): EngineResult<Boolean>` (Invokes `ArCoreApk.getInstance().requestInstall(activity, userRequestedInstall)`)

#### 29. `platform/session/ArSessionManager.kt`
* **Responsibility**: Owns creation, lifecycle (resume/pause/close), and configuration of the ARCore `Session`.
* **Type**: `class ArSessionManager(private val context: android.content.Context)`
* **Signatures**:
  * `var session: com.google.ar.core.Session? = null; private set`
  * `fun createSession(): EngineResult<com.google.ar.core.Session>`
  * `fun configure(config: SessionConfig): EngineResult<Unit>`
  * `fun resume(): EngineResult<Unit>`
  * `fun pause(): EngineResult<Unit>`
  * `fun destroy()`

---

### SUB-PHASE 1.4: OBSERVABILITY & DIAGNOSTICS SUBSYSTEM (7 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/diagnostics/`

#### 30. `diagnostics/logging/LogLevel.kt`
* **Type**: `enum class LogLevel { VERBOSE, DEBUG, INFO, WARN, ERROR, NONE }`

#### 31. `diagnostics/logging/EngineLogger.kt`
* **Responsibility**: Centralized tagged logger wrapping Android Logcat.
* **Type**: `object EngineLogger`
* **Signatures**:
  * `var minimumLevel: LogLevel = LogLevel.DEBUG`
  * `fun v(tag: String, message: String)`
  * `fun d(tag: String, message: String)`
  * `fun i(tag: String, message: String)`
  * `fun w(tag: String, message: String, cause: Throwable? = null)`
  * `fun e(tag: String, message: String, cause: Throwable? = null)`

#### 32. `diagnostics/metrics/MetricsSnapshot.kt`
* **Responsibility**: Instantaneous snapshot of engine telemetry.
* **Type**: `data class MetricsSnapshot(val fps: Float, val frameTimeMs: Float, val trackingQuality: TrackingQuality, val activePlaneCount: Int, val activeAnchorCount: Int, val handTrackingConfidence: Float)`

#### 33. `diagnostics/metrics/PerformanceSampler.kt`
* **Responsibility**: Rolling statistical window calculating smoothed FPS and frame latency.
* **Type**: `class PerformanceSampler(private val windowSize: Int = 60)`
* **Signatures**:
  * `fun recordFrame(frameDurationNs: Long)`
  * `fun getAverageFps(): Float`
  * `fun getAverageFrameTimeMs(): Float`
  * `fun reset()`

#### 34. `diagnostics/metrics/EngineMetricsCollector.kt`
* **Responsibility**: Aggregates metrics from tracking, rendering, and vision subsystems.
* **Type**: `class EngineMetricsCollector`
* **Signatures**:
  * `fun onFrameRendered(frameDurationNs: Long)`
  * `fun updateTracking(quality: TrackingQuality, planes: Int, anchors: Int)`
  * `fun updateHandConfidence(confidence: Float)`
  * `fun takeSnapshot(): MetricsSnapshot`

#### 35. `diagnostics/overlay/DiagnosticsConfig.kt`
* **Responsibility**: Customization flags for the on-screen debug HUD.
* **Type**: `data class DiagnosticsConfig(val enabled: Boolean = true, val showFps: Boolean = true, val showTrackingQuality: Boolean = true, val showSurfaceCounts: Boolean = true, val showHandTracking: Boolean = true, val textColor: Int = 0xFF00FF00.toInt(), val textSizePx: Float = 36f)`

#### 36. `diagnostics/overlay/OverlayDiagnosticsRenderer.kt`
* **Responsibility**: Draws lightweight Canvas debug text directly over the video view.
* **Type**: `class OverlayDiagnosticsRenderer(private val config: DiagnosticsConfig = DiagnosticsConfig())`
* **Signatures**:
  * `fun draw(canvas: android.graphics.Canvas, metrics: MetricsSnapshot)`

---

## 4. STEP-BY-STEP IMPLEMENTATION & COMPILATION SEQUENCE

To guarantee complete architectural compliance and error-free builds, execution must strictly follow this numbered sequence:

```
Step 01: core/types/EngineState.kt
Step 02: core/types/TrackingQuality.kt
Step 03: core/types/PlaneType.kt
Step 04: core/types/ModelFormat.kt
Step 05: core/math/MathUtils.kt
Step 06: core/math/Vector2f.kt
Step 07: core/math/Vector3f.kt
Step 08: core/math/Quaternionf.kt
Step 09: core/math/Matrix4f.kt
Step 10: core/math/Ray3D.kt
Step 11: core/math/BoundingBox.kt
Step 12: core/math/Pose.kt
  [GATE 1]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Step 13: core/error/EngineError.kt
Step 14: core/error/EngineResult.kt
Step 15: core/error/EngineCallbacks.kt
Step 16: core/contracts/ITrackingModule.kt
Step 17: core/contracts/IRendererModule.kt
Step 18: core/contracts/IVisionModule.kt
Step 19: core/contracts/IInteractionModule.kt
Step 20: core/contracts/ISceneModule.kt
Step 21: core/contracts/ISensingModule.kt
Step 22: core/contracts/IAudioModule.kt
  [GATE 2]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Step 23: platform/capability/FallbackMode.kt
Step 24: platform/capability/DeviceCapabilityChecker.kt
Step 25: platform/permissions/PermissionState.kt
Step 26: platform/permissions/PermissionManager.kt
Step 27: platform/session/SessionConfig.kt
Step 28: platform/session/ArInstallFlow.kt
Step 29: platform/session/ArSessionManager.kt
  [GATE 3]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Step 30: diagnostics/logging/LogLevel.kt
Step 31: diagnostics/logging/EngineLogger.kt
Step 32: diagnostics/metrics/MetricsSnapshot.kt
Step 33: diagnostics/metrics/PerformanceSampler.kt
Step 34: diagnostics/metrics/EngineMetricsCollector.kt
Step 35: diagnostics/overlay/DiagnosticsConfig.kt
Step 36: diagnostics/overlay/OverlayDiagnosticsRenderer.kt
  [GATE 4]: Final Phase 1 Compile check -> ./gradlew.bat :engine:compileDebugKotlin
```

---

## 5. QUALITY GATES & VERIFICATION CRITERIA

Before Phase 1 is marked COMPLETE, the following quality criteria must be satisfied:

1. **Zero Warnings/Errors**:
   * `./gradlew.bat :engine:compileDebugKotlin` completes with `BUILD SUCCESSFUL`.
2. **Inward Dependency Check**:
   * Inspect all imports in `core/` — assert that zero `android.*`, `com.google.ar.*`, or external libraries are imported.
3. **Mathematical Precision Check**:
   * `Matrix4f.identity() * Matrix4f.identity()` yields an identity matrix.
   * `Quaternionf` SLERP at $t = 0.5$ interpolates half-angles symmetrically without inversion flips.
   * Ray-OBB intersection returns correct distances along all 3 primary coordinate axes.
4. **Lifecycle Robustness Check**:
   * Calling `ArSessionManager.createSession()` on a non-ARCore device cleanly returns `EngineResult.Failure(ArCoreUnsupported)`.
   * Calling `pause()` and `resume()` leaves the session in an active, non-leaking state.
5. **Strict No-Git Enforcement**:
   * No `git add`, `git commit`, or `git push` commands executed.

