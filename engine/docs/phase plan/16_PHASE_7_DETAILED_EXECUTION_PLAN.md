# 16 — SpatialOS XR Engine: Phase 7 Detailed Execution Plan
> **Standard Compliance**: PAANDA.GROUP Company Engineering Standard (v1.0)  
> **Target Scope**: OUTER PHASE 7 — Extended XR: Spatial Audio, Multi-User Network Sync & OpenXR HAL  
> **Layers Covered**: L10 (Audio), L12 (Network Sync), and L11 (OpenXR Bridge)  
> **Total Files**: Exactly 14 Kotlin Files  
> **Core Objective**: Implement 3D binaural spatial audio, low-latency multi-user pose synchronization, and the DIY smart glasses OpenXR Hardware Abstraction Layer (HAL)  
> **Rules**: No Git Commands · Only Necessary Works · Clean Layering · High-Performance Math · Thread Safety

---

## 1. EXECUTIVE ALIGNMENT & GOVERNANCE RULES

Per the **PAANDA.GROUP Company Engineering Standard**, this execution plan enforces the following non-negotiable rules across all 14 files:

1. **Strict Inward Dependency Flow**:
   * `audio/` depends strictly on `core/` (math, types, contracts like `IAudioModule`) and `diagnostics/logging/`. It has zero dependencies on rendering or Flutter.
   * `network/` depends strictly on `core/` (`Pose`, `Vector3f`, `Quaternionf`) and `diagnostics/logging/`.
   * `bridge/openxr/` defines clean HAL data structures and interfaces for Phase B smart glasses (Monado / OpenXR) without coupling to ARCore.
2. **Deterministic Real-Time Performance**:
   * Spatial audio panning and distance attenuation calculate in $< 0.1\text{ ms}$ with zero heap allocation.
   * Network message serialization uses a compact binary buffer (40 bytes per pose packet) to prevent GC pauses on low-spec hardware (Realme Narzo 50 / Mali-G57).
   * Dead-reckoning pose interpolation uses spherical linear interpolation (SLERP) to absorb network jitter.
3. **Strict No-Git Directives**:
   * **NEVER** run `git add`, `git commit`, `git push`, `git status`, or any git command under any circumstances.

---

## 2. FILE INVENTORY & EXECUTION SUB-PHASES

Phase 7 comprises **3 sequential sub-phases** covering **14 files**:

| Sub-Phase | Module Directory | File Count | Core Deliverable |
| :--- | :--- | :---: | :--- |
| **Stage 7.1** | `audio/` | 6 | Low-latency 3D binaural audio player, spatial source falloff, and `IAudioModule` |
| **Stage 7.2** | `network/` | 5 | 60 Hz 6-DoF pose sync, compact binary serialization, and dead-reckoning client |
| **Stage 7.3** | `bridge/openxr/` | 3 | OpenXR HAL session lifecycle, stereoscopic swapchain, and input action mapper |
| **TOTAL** | | **14** | |

---

## 3. DETAILED TECHNICAL SPECIFICATIONS PER SUB-PHASE

---

### SUB-PHASE 7.1: 3D SPATIAL AUDIO & ACOUSTIC FEEDBACK (6 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/audio/`

#### 1. `audio/player/AudioState.kt`
* **Responsibility**: Operational states of an audio player/source.
* **Type**: `enum class AudioState`
* **Values**: `IDLE`, `PLAYING`, `PAUSED`, `STOPPED`

#### 2. `audio/player/AudioAssetLoader.kt`
* **Responsibility**: Ingests audio files (`.wav`, `.ogg`) from Android `assets/` and caches native asset file descriptors.
* **Type**: `class AudioAssetLoader(private val context: Context)`
* **Methods**:
  * `fun loadAsset(assetPath: String): Int`: Decodes asset into a `SoundPool` sound ID.
  * `fun release()`: Frees cached audio descriptors.

#### 3. `audio/player/AudioPlayer.kt`
* **Responsibility**: Manages low-latency multi-stream audio playback via Android `SoundPool`.
* **Type**: `class AudioPlayer(context: Context, maxStreams: Int = 8)`
* **Methods**:
  * `fun play(soundId: Int, leftVolume: Float, rightVolume: Float, loop: Boolean = false): Int`
  * `fun setVolume(streamId: Int, leftVolume: Float, rightVolume: Float)`
  * `fun pause(streamId: Int)`
  * `fun resume(streamId: Int)`
  * `fun stop(streamId: Int)`
  * `fun stopAll()`
  * `fun release()`

#### 4. `audio/spatial/AudioListener.kt`
* **Responsibility**: Represents the virtual listener / user's ears in 3D world space.
* **Type**: `class AudioListener`
* **Properties**:
  * `var headPose: Pose`: Updated frame-by-frame from camera pose.
  * `val forwardVector: Vector3f`: Forward listening direction.
  * `val rightVector: Vector3f`: Inter-aural right axis for stereo panning.

#### 5. `audio/spatial/SpatialAudioSource.kt`
* **Responsibility**: 3D spatial sound emitter anchored at a real-world metric position.
* **Type**: `class SpatialAudioSource(var position: Vector3f = Vector3f.ZERO, var rolloffFactor: Float = 1.0f, var maxDistanceMeters: Float = 20.0f)`
* **Methods**:
  * `fun calculateSpatialGain(listener: AudioListener): Pair<Float, Float>`: Computes left and right channel volume based on inverse distance falloff and azimuth angle relative to the listener's head.

#### 6. `audio/spatial/SpatialAudioEngine.kt`
* **Responsibility**: Central coordinator implementing architectural contract `IAudioModule`.
* **Type**: `class SpatialAudioEngine(private val context: Context) : IAudioModule`
* **Methods**:
  * `override fun updateListenerPose(headPose: Pose)`
  * `override fun playSpatialSound(soundAsset: String, worldPosition: Vector3f)`
  * `override fun stopAll()`
  * `fun destroy()`

---

### SUB-PHASE 7.2: MULTI-USER COLLABORATIVE NETWORK SYNC (5 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/network/`

#### 7. `network/sync/SyncState.kt`
* **Responsibility**: Operational states of the multi-user synchronization client.
* **Type**: `enum class SyncState`
* **Values**: `DISCONNECTED`, `CONNECTING`, `CONNECTED`, `SYNCING`, `ERROR`

#### 8. `network/sync/PoseSyncMessage.kt`
* **Responsibility**: Domain packet representing a 6-DoF spatial pose broadcast across users.
* **Type**: `data class PoseSyncMessage`
* **Properties**:
  * `val userId: String`: Unique user/device identifier.
  * `val modelId: String`: Target anchored model UUID.
  * `val pose: Pose`: 6-DoF world pose (metric translation + quaternion rotation).
  * `val timestampMs: Long`: Time of capture for latency compensation.
  * `val sequenceNumber: Long`: Monotonically increasing counter.

#### 9. `network/protocol/SpatialProtocol.kt`
* **Responsibility**: Protocol layout, magic numbers, and packet type identifiers.
* **Type**: `object SpatialProtocol`
* **Constants**:
  * `MAGIC: Short = 0x5350` ("SP")
  * `VERSION: Byte = 1`
  * `TYPE_POSE_UPDATE: Byte = 0x01`
  * `TYPE_HEARTBEAT: Byte = 0x02`
  * `PACKET_SIZE_BYTES: Int = 40`

#### 10. `network/protocol/MessageSerializer.kt`
* **Responsibility**: Fast, zero-allocation binary serialization and deserialization of pose sync messages.
* **Type**: `object MessageSerializer`
* **Methods**:
  * `fun serialize(message: PoseSyncMessage): ByteArray`: Encodes header, timestamp, 3D translation floats, and 4D quaternion floats into a 40-byte binary packet.
  * `fun deserialize(bytes: ByteArray): PoseSyncMessage?`: Decodes binary packet back into strongly-typed domain message.

#### 11. `network/sync/PoseSyncClient.kt`
* **Responsibility**: Network client managing real-time peer communication and dead-reckoning pose interpolation.
* **Type**: `class PoseSyncClient(val localUserId: String)`
* **Methods**:
  * `fun connect(endpoint: String): EngineResult<Unit>`
  * `fun broadcastPose(modelId: String, pose: Pose)`
  * `fun interpolateRemotePose(userId: String, targetTimestampMs: Long): Pose?`: Uses spherical linear interpolation (SLERP) to smooth jitter between incoming packets.
  * `fun disconnect()`

---

### SUB-PHASE 7.3: DIY SMART GLASSES OPENXR HAL ABSTRACTION (3 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/bridge/openxr/`

#### 12. `bridge/openxr/OpenXrSession.kt`
* **Responsibility**: Hardware Abstraction Layer for Phase B smart glasses OpenXR / Monado runtime session lifecycle.
* **Type**: `class OpenXrSession`
* **Methods**:
  * `fun createSession(): EngineResult<Unit>`
  * `fun beginSession(): EngineResult<Unit>`
  * `fun endSession(): EngineResult<Unit>`
  * `fun destroySession()`
  * `fun getStereoViews(): Pair<Pose, Pose>`: Returns left-eye and right-eye metric head poses based on inter-pupillary distance (IPD).

#### 13. `bridge/openxr/OpenXrSwapchain.kt`
* **Responsibility**: Manages dual-viewport stereoscopic swapchains for smart glasses optical engines.
* **Type**: `class OpenXrSwapchain(val eyeWidth: Int, val eyeHeight: Int)`
* **Methods**:
  * `fun createSwapchains(): EngineResult<Unit>`
  * `fun acquireImage(eyeIndex: Int): Int`
  * `fun releaseImage(eyeIndex: Int)`
  * `fun destroy()`

#### 14. `bridge/openxr/OpenXrInputMapper.kt`
* **Responsibility**: Maps OpenXR action sets (`xrSyncActions`) into engine domain `InteractionEvent` instances.
* **Type**: `class OpenXrInputMapper`
* **Methods**:
  * `fun syncActions(): List<InteractionEvent>`: Polls OpenXR controllers or optical hand trackers and emits `Tap`, `PinchStart`, `PinchUpdate`, or `PinchEnd`.

---

## 4. STEP-BY-STEP IMPLEMENTATION & COMPILATION SEQUENCE

```
Stage 7.1: 3D Spatial Audio & Acoustic Feedback (6 files)
  ├── Step 01: audio/player/AudioState.kt
  ├── Step 02: audio/player/AudioAssetLoader.kt
  ├── Step 03: audio/player/AudioPlayer.kt
  ├── Step 04: audio/spatial/AudioListener.kt
  ├── Step 05: audio/spatial/SpatialAudioSource.kt
  └── Step 06: audio/spatial/SpatialAudioEngine.kt
  └── [GATE 1]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Stage 7.2: Multi-User Collaborative Network Sync (5 files)
  ├── Step 07: network/sync/SyncState.kt
  ├── Step 08: network/sync/PoseSyncMessage.kt
  ├── Step 09: network/protocol/SpatialProtocol.kt
  ├── Step 10: network/protocol/MessageSerializer.kt
  └── Step 11: network/sync/PoseSyncClient.kt
  └── [GATE 2]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Stage 7.3: DIY Smart Glasses OpenXR HAL Abstraction (3 files)
  ├── Step 12: bridge/openxr/OpenXrSession.kt
  ├── Step 13: bridge/openxr/OpenXrSwapchain.kt
  └── Step 14: bridge/openxr/OpenXrInputMapper.kt
  └── [GATE 3]: Final Engine Compilation Check -> ./gradlew.bat :engine:compileDebugKotlin
```

---

## 5. POST-COMPILATION VERIFICATION & DELIVERABLES

1. **Compilation Guarantee**:
   * `./gradlew.bat :engine:compileDebugKotlin` will be executed after each stage to guarantee 0 errors and 0 warnings.
2. **Master Review**:
   * Comprehensive line-by-line senior review of all 14 files verifying simplicity, plain naming, zero memory leaks, and strict architectural layering.
3. **Engine Completion**:
   * Upon completing Phase 7, the entire engine codebase will stand at **120 production Kotlin files**, fulfilling the complete Spatial XR Engine specification for both Phase A (Android / Mali-G57) and Phase B (DIY Smart Glasses HAL).

