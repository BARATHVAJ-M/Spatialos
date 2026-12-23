# 10. Device Abstraction Layer (`10_Device_Abstraction_Layer`)

**Parent Document:** [SpatialOS Master Architecture](../00_SpatialOS_Master_Architecture.md)  
**Architectural Layer:** Layer 10 — Hardware Abstraction & Deterministic Real-Time Device Interface  
**Execution Planes:** Plane A (Hard Real-Time Pose & Photon Plane), Plane B Bridge (Enclave-Gated Biometric & Acoustic Feeds), Plane C Control (Compute, Power, Thermal & Physical Link Layer)

---

## 1. Why the Subsystem Exists

Dedicated spatial headset goggles impose physical timing, optical, thermal, and safety constraints that fundamentally differ from flat-screen handheld or workstation devices. In a spatial headset, every millimeter of inter-sensor mounting offset, every microsecond of exposure-to-timestamp skew, and every millisecond of display scanout delay directly translates into perceptual swimming, vergence-accommodation fatigue, spatial anchor misregistration, or physical disorientation. If higher-level subsystems such as [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md), [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md), or [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md) coupled directly to raw silicon registers, optical panel calibration tables, or vendor-specific peripheral firmware, SpatialOS would suffer three fatal architectural failures:

1. **Non-Deterministic Motion-to-Photon Timing**: Without a dedicated hardware abstraction boundary enforcing lock-free shared-memory ring buffers and unified monotonic nanosecond clock synchronization across inertial, optical, and display components, asynchronous background OS workloads (such as AI inference or facility network synchronization) would induce jitter in head tracking and stereoscopic scanout.
2. **Hardware Fragmentation and Calibration Fragility**: Spatial headsets vary across optical combiner topologies (optical see-through versus video pass-through versus hybrid electrochromic dimming), camera baselines, depth emitter duty cycles, and neural co-processor topologies. Embedding panel-specific warp meshes, extrinsic calibration matrices, or thermal throttling curves inside rendering or perception algorithms would prevent SpatialOS from operating across evolving headset generations.
3. **Uncontrolled Physical Safety and Privacy Exposure**: In a wearable optical system, an uncontained raw camera or ocular feed compromises wearer and bystander privacy, while a software compositor hang during dimmed-AR or opaque-VR operation can visually blind an operator standing beside moving machinery, pressurized piping, or elevated walkways. Hardware-coupled fail-safes and hardwired privacy signaling must sit immediately above the physical rails.

`10_Device_Abstraction_Layer` exists to isolate SpatialOS completely from underlying headset silicon and hardware variance. Engineered from scratch for dedicated spatial goggles, it normalizes all eighteen canonical headset hardware components behind deterministic, hardware-timestamped, enclave-aware, and fail-safe interfaces.

---

## 2. What It Does

`10_Device_Abstraction_Layer` serves as the sole authoritative software boundary between physical headset electronics and the upper SpatialOS architecture. Its responsibilities are strictly scoped to physical acquisition, hardware actuation, calibration normalization, clock alignment, power/thermal governance, and physical link framing.

### Core Responsibilities

| Responsibility Domain | Owned by `10_Device_Abstraction_Layer` | Explicitly Delegated to Peer Subsystems |
|---|---|---|
| **Sensor Acquisition & Clocking** | Hardware-clock synchronization, exposure trigger alignment, factory/runtime extrinsic transforms in `SensorFrame`, and Plane A lock-free ring-buffer publication. | Visual-inertial odometry fusion ([03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md)) and scene reconstruction/semantics ([06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md)). |
| **Biometric, Acoustic & Haptic I/O** | Eye-gaze and hand-tracking frame normalization, directional acoustic beamforming and noise suppression on `spatial microphone array`, hardwired `hardware sensor privacy indicator` coupling, and `haptic feedback component` waveform actuation. | Wake-word detection and speech-to-intent extraction ([06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md)), multimodal gesture/gaze/voice fusion ([02. Application and Interaction Framework](../02_Application_and_Interaction_Framework/02_Application_and_Interaction_Framework.md)), and enclave isolation rules ([11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md)). |
| **Optics & Display Presentation** | Panel-specific distortion warp, chromatic aberration compensation, `interpupillary adjustment actuator` control, `optical dimming and shutter component` modulation, late-stage hardware scanout, and fail-safe optical disengage / raw pass-through fallback. | Stereoscopic scene rendering, occlusion lighting, and AR/MR/VR blend policy ([05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md) and [01. SpatialOS Experience Layer](../01_SpatialOS_Experience_Layer/01_SpatialOS_Experience_Layer.md)). |
| **Spatial Audio Output** | Low-latency acoustic mixing and physical drive of `spatial audio transducer` elements with head-tracked delay/gain curves. | Application alert prioritization and voice guidance synthesis ([01. SpatialOS Experience Layer](../01_SpatialOS_Experience_Layer/01_SpatialOS_Experience_Layer.md) and [07. AI Context Engine](../07_AI_Context_Engine/07_AI_Context_Engine.md)). |
| **Compute, Power, Thermal & Physical Link** | Workload scheduling across `headset compute unit` and `neural acceleration component`, telemetry from `environmental thermal and proximity sensor` and `power and thermal management component`, and physical-layer framing over `low-latency wireless transceiver`. | Encrypted transport sessions, peer discovery, offline/degraded sync state machine, and conflict resolution ([09. Platform Services](../09_Platform_Services/09_Platform_Services.md)). |

### Quality-of-Service and Operational Guarantees

- **Plane A Determinism**: Inertial samples and pose-critical optical frames are published to pre-allocated, non-blocking ring buffers with monotonic nanosecond timestamps anchored to a single hardware counter, eliminating dynamic heap allocation and lock contention on the motion-to-photon critical path.
- **Offline Self-Sufficiency**: All calibration tables, intrinsic/extrinsic descriptors, optical warp LUTs, thermal governor profiles, and fail-safe watchdogs reside locally in protected non-volatile headset firmware/storage, requiring zero external network connectivity to track, render, or protect the wearer.
- **Fail-Safe Hardware Watchdog**: Independent hardware-assisted heartbeat timers monitor Plane A display scanout and `05_Rendering_Engine` submission; missed deadlines trigger deterministic optical-dimmer disengagement or unoccluded raw pass-through routing within a single refresh interval.

---

## 3. How It Works Top-to-Bottom

The operation of `10_Device_Abstraction_Layer` spans three tightly coordinated operational flows: deterministic real-time capture-to-display execution (Plane A), enclave-gated interaction and audio bridging (Plane B + Governance), and adaptive compute/thermal/link control (Plane C).

### 3.1 Synchronized Sensor Acquisition and `SensorFrame` Normalization (Plane A)

At boot and continuously during operation, `HeadsetSensorAcquisitionDriverHost` programs the master hardware timing generator so that `world-tracking camera`, `pass-through imaging camera`, `active depth sensor`, and `inertial measurement unit` share a unified monotonic nanosecond clock domain.

1. **Exposure and Sampling Alignment**: Camera mid-exposure strobes and `active depth sensor` illumination pulses are hardware-timestamped against the same counter used to latch `inertial measurement unit` packets. This removes software interrupt jitter between inertial integration and visual feature observation.
2. **Coordinate Normalization**: Each physical sensor operates in its own Level 0 `SensorFrame` (right-handed, metric units, `+X` right, `+Y` up, `-Z` forward). `HeadsetSensorAcquisitionDriverHost` attaches factory-calibrated and thermally compensated extrinsic transform matrices mapping each `SensorFrame` to the Level 1 `HeadsetBodyFrame` origin at the inter-ocular midpoint, alongside lens intrinsics and distortion parameters.
3. **Zero-Copy Ring-Buffer Publication**: Captured frames are written into fixed-size Plane A shared-memory ring buffers. `03_Spatial_Runtime` (`SensorFusionOdometryEngine`) and `06_Perception_Engine` (`VisualInertialAndDepthPreprocessingPipeline`) consume descriptors referencing physical memory pages without copying multi-megabyte pixel buffers across address spaces.

### 3.2 Enclave-Gated Biometric and Acoustic Pipeline (Governance + Plane B)

Biometric and ambient audio signals carry high privacy sensitivity and require deterministic pre-conditioning before leaving hardware drivers:

1. **Hardware Privacy Rail Coupling**: Whenever any optical camera, depth emitter, eye camera, or microphone capsule is powered, physical rail current activates the hardwired `hardware sensor privacy indicator`. `BiometricAndInteractionHardwareBridge` cross-verifies indicator telemetry with `11_Security_Privacy_and_Safety` (`PermissionBoundaryAndConsentManager`) so software cannot mask or spoof active capture state.
2. **Enclave Containment**: Raw pixel buffers from `eye-gaze tracking sensor`, `hand-tracking optical sensor`, and raw acoustic channels from `spatial microphone array` are routed exclusively through `11_Security_Privacy_and_Safety` (`RawSensorFeedIsolationGate`). Untrusted applications and external network interfaces have zero physical or virtual address mapping to these buffers.
3. **Acoustic Beamforming and Hardware-Clock Sync**: `BiometricAndInteractionHardwareBridge` performs deterministic multi-capsule acoustic beamforming, echo cancellation (referencing `SpatialAudioOutputRouter` playback states), and directional noise suppression on `spatial microphone array` streams. The cleaned, hardware-timestamped beamformed audio stream—aligned to `HeadsetBodyFrame`—is delivered across the `RawSensorFeedIsolationGate` enclave boundary exclusively to `06_Perception_Engine` (`GazeHandAndUserContextTracker`) for on-device wake-word and speech-to-intent extraction.
4. **Gaze Foveation Fast Path**: Computed left/right eye-gaze vectors and fixation confidence bounds are simultaneously mirrored onto a Plane A fast-path register for `05_Rendering_Engine` (`StereoscopicFrameScheduler`) to drive foveated shading and onto Plane B for `06_Perception_Engine` (`GazeHandAndUserContextTracker`).

### 3.3 Optical Presentation, Mode Transitions, and Fail-Safe Preservation (Plane A)

`DisplayAndOpticsController` manages the physical presentation loop across AR, MR, VR, and XR modes:

1. **Binocular Calibration and IPD Coupling**: Upon headset donning (signaled by `environmental thermal and proximity sensor`), `DisplayAndOpticsController` queries the user's ocular profile or drives the `interpupillary adjustment actuator` to match measured pupillary spacing, dynamically updating per-eye projection offsets and optical warp meshes in `HeadsetBodyFrame`.
2. **Late-Stage Scanout and Dimming Control**: `05_Rendering_Engine` (`StereoscopicFrameScheduler` and `RealityBlendingAndPassThroughCompositor`) delivers left/right stereoscopic frame buffers and a target opacity/blend directive. `DisplayAndOpticsController` applies final panel-specific distortion correction, sub-pixel color uniformity calibration, and synchronized modulation of `optical dimming and shutter component` to transition smoothly between optical see-through AR, video pass-through MR, opaque VR, and spatially blended XR.
3. **Fail-Safe Optical & Pass-Through Preservation (Safety Invariant 1)**: `DisplayAndOpticsController` runs an autonomous hardware-backed frame watchdog jointly monitored with `11_Security_Privacy_and_Safety` (`PhysicalSafetyAndLockoutMonitor`). If `05_Rendering_Engine` stalls beyond a strict scanout deadline, if `ComputeNeuralAndPowerGovernor` signals a critical thermal trip, or if `03_Spatial_Runtime` reports unrecoverable tracking loss during MR, VR, or heavily dimmed AR operation, `DisplayAndOpticsController` immediately bypasses the stalled compositor:
   - In optical see-through topologies, it cuts drive voltage to `optical dimming and shutter component` so optical combiners return instantly to maximum physical transparency.
   - In video pass-through topologies, it switches the display mux directly to a hardware-rectified, unoccluded raw feed from `pass-through imaging camera` with zero virtual overlay obstruction, preserving immediate situational awareness near physical hazards.

### 3.4 Compute, Thermal Governance, and Wireless Physical Link (Plane C)

`ComputeNeuralAndPowerGovernor` continuously balances heterogeneous silicon performance against wearable battery and skin-contact thermal limits:

- **Partitioned Compute Scheduling**: Plane A tracking and scanout tasks receive pinned real-time execution slots on deterministic co-processor and graphics queues within `headset compute unit`. Perception and local AI workloads are dispatched to `neural acceleration component` under energy and latency budgets negotiated with `06_Perception_Engine` and `07_AI_Context_Engine`.
- **Thermal and Proximity Envelope**: Readings from `environmental thermal and proximity sensor` (face-contact temperature, chassis thermistors, ambient lux, don/doff state) and `power and thermal management component` (battery state-of-charge, rail current headroom) trigger graceful degradation signals upward to `05_Rendering_Engine` (`ThermalAndPowerAdaptiveQualityScaler`) and `07_AI_Context_Engine` (`PluggableReasoningAndPlannerCore`) before critical hardware limits are reached.
- **Physical Wireless Link Layer**: `ComputeNeuralAndPowerGovernor` owns the physical radio scheduling, antenna diversity, link-quality telemetry, and packet framing of `low-latency wireless transceiver`. It exposes a clean physical-link interface upward to `09_Platform_Services` (`SpatialSynchronizationAndConflictResolver`), which exclusively governs logical networking (encrypted transport channels, peer discovery, online/degraded/air-gapped state transitions, and bandwidth-adaptive offloading).

---

## 4. Internal Modules and Specific Responsibilities

`10_Device_Abstraction_Layer` comprises exactly five canonical internal modules. Every hardware capability is owned cleanly by one module without overlapping driver authority.

### Module Summary Table

| Canonical Module | Execution Plane | Hardware Components Managed | Primary Responsibilities |
|---|---|---|---|
| `HeadsetSensorAcquisitionDriverHost` | Plane A | `world-tracking camera`, `pass-through imaging camera`, `active depth sensor`, `inertial measurement unit` | Master clock generation, synchronized frame capture, `SensorFrame` extrinsic packaging, Plane A zero-copy ring buffers. |
| `BiometricAndInteractionHardwareBridge` | Governance + Plane A/B | `eye-gaze tracking sensor`, `hand-tracking optical sensor`, `spatial microphone array`, `haptic feedback component`, `hardware sensor privacy indicator` | Ocular/hand normalization, acoustic beamforming and noise suppression, haptic drive, privacy indicator hardware verification. |
| `DisplayAndOpticsController` | Plane A | `headset optical display assembly`, `optical dimming and shutter component`, `interpupillary adjustment actuator` | Stereoscopic scanout, optical warp/calibration, IPD actuation, dimming modulation, fail-safe pass-through/transparency bypass. |
| `SpatialAudioOutputRouter` | Plane A/B | `spatial audio transducer` | Low-latency multi-stream acoustic mixing, head-tracked directional rendering, echo-cancellation reference feed. |
| `ComputeNeuralAndPowerGovernor` | Plane C (+ Plane A QoS) | `headset compute unit`, `neural acceleration component`, `environmental thermal and proximity sensor`, `power and thermal management component`, `low-latency wireless transceiver` | Heterogeneous compute QoS partitioning, thermal/battery telemetry and throttling signals, physical wireless link layer for Subsystem 09. |

### 4.1 `HeadsetSensorAcquisitionDriverHost`

- **Inputs**: Raw electrical frame interrupts, pixel/depth DMA transfers, inertial FIFO bursts, factory calibration blobs, and runtime thermal deformation coefficients.
- **Processing Logic**: Maintains the central hardware timestamping counter; coordinates staggered exposure and active illumination triggers so `active depth sensor` infrared pulses do not blind `world-tracking camera` or `eye-gaze tracking sensor` shutters; packs calibrated `SensorFrame` descriptors with `HeadsetBodyFrame` extrinsics and exposure metadata.
- **State Managed**: Ring-buffer producer indices, per-sensor health status, dropped-frame counters, and active exposure/gain control loops.
- **Outputs**: Plane A synchronized IMU, camera, and depth frame streams consumed by `03_Spatial_Runtime` (`SensorFusionOdometryEngine`) and `06_Perception_Engine` (`VisualInertialAndDepthPreprocessingPipeline`), plus raw sensor enclave references registered with `11_Security_Privacy_and_Safety` (`RawSensorFeedIsolationGate`).
- **Failure Handling**: On single-camera occlusion or transient depth timeout, marks affected frames invalid while maintaining uninterrupted high-rate `inertial measurement unit` publication so `03_Spatial_Runtime` can dead-reckon safely without pipeline deadlock.

### 4.2 `BiometricAndInteractionHardwareBridge`

- **Inputs**: Raw near-infrared ocular frames (`eye-gaze tracking sensor`), downward/forward hand imagery (`hand-tracking optical sensor`), raw multi-capsule acoustic channels (`spatial microphone array`), `hardware sensor privacy indicator` electrical loopback state, and haptic actuation commands from `02_Application_and_Interaction_Framework`.
- **Processing Logic**: Executes low-level gaze pupil/corneal reflection extraction or enclave-contained feature prep; runs hardware-clock-synchronized spatial beamforming, ambient noise suppression, and acoustic echo cancellation (using reference taps from `SpatialAudioOutputRouter`); translates normalized tactile cue envelopes into drive waveforms for `haptic feedback component`.
- **State Managed**: Ocular calibration profiles, acoustic beamformer steering coefficients aligned to `HeadsetBodyFrame`, active capture rail permissions, and peripheral haptic pairing state.
- **Outputs**: Plane A eye-gaze foveation ray (to `05_Rendering_Engine` `StereoscopicFrameScheduler` and `03_Spatial_Runtime`), enclave-gated beamformed audio stream (via `11.RawSensorFeedIsolationGate` to `06.GazeHandAndUserContextTracker`), and normalized hand optical frames (via `11.RawSensorFeedIsolationGate` to `06.GazeHandAndUserContextTracker`).
- **Failure Handling**: If `hardware sensor privacy indicator` electrical feedback disagrees with software capture enablement, immediately cuts sensor bias power and raises a critical tamper alert to `11_Security_Privacy_and_Safety` (`PermissionBoundaryAndConsentManager` and `TamperEvidentAuditAndComplianceLogger`).

### 4.3 `DisplayAndOpticsController`

- **Inputs**: Left/right rendered stereoscopic frame buffers and late-stage reprojection matrices from `05_Rendering_Engine` (`StereoscopicFrameScheduler`), AR/MR/VR blend and dimmer directives from `05_Rendering_Engine` (`RealityBlendingAndPassThroughCompositor`), safety lockout and fail-safe override signals from `11_Security_Privacy_and_Safety` (`PhysicalSafetyAndLockoutMonitor`), and IPD setpoint requests.
- **Processing Logic**: Applies optical polynomial distortion pre-warping, chromatic dispersion compensation, and display persistence timing; controls `interpupillary adjustment actuator` stepper/encoder loops; drives `optical dimming and shutter component` transmission levels; enforces the autonomous scanout watchdog.
- **State Managed**: Active optical mode (AR optical see-through, MR pass-through, VR opaque, XR hybrid), calibrated IPD distance in meters, per-eye warp LUTs, and watchdog timer health.
- **Outputs**: Synchronized photon emission on `headset optical display assembly`, physical light attenuation on `optical dimming and shutter component`, and scanout completion timestamps back to `05_Rendering_Engine` for closed-loop pacing.
- **Failure Handling**: Implements Safety-Critical Failure-Mode Invariant 1. Any compositor stall, critical thermal event, or unrecoverable tracking loss instantaneously disengages optical dimming or switches to unoccluded raw pass-through, overriding all software blend directives until recovery is verified.

### 4.4 `SpatialAudioOutputRouter`

- **Inputs**: Spatialized 3D audio stems, voice guidance streams, and urgent safety alert tones from `01_SpatialOS_Experience_Layer` (`SpatialNotificationAndAlertRouter`), `07_AI_Context_Engine`, and `02_Application_and_Interaction_Framework`, together with live `HeadsetBodyFrame` orientation deltas from `03_Spatial_Runtime`.
- **Processing Logic**: Applies head-related transfer function (HRTF) filtering, near-field transducer equalization, dynamic range limiting (protecting operator hearing in high-noise industrial settings), and priority ducking so critical hazard alerts override ambient media. Supplies deterministic playback reference signals to `BiometricAndInteractionHardwareBridge` for acoustic echo cancellation.
- **State Managed**: Active audio mixing graph, transducer protection thermal model, and per-stream spatial priority weights.
- **Outputs**: Synchronized analog/digital drive signals to `spatial audio transducer` hardware and echo-cancellation reference buffers.
- **Failure Handling**: On transducer thermal saturation or overload, smoothly limits peak output while preserving legible mid-band frequencies for urgent safety and lockout warnings.

### 4.5 `ComputeNeuralAndPowerGovernor`

- **Inputs**: Workload scheduling requests and inference priority classes from `06_Perception_Engine`, `07_AI_Context_Engine`, and `05_Rendering_Engine`; physical telemetry from `environmental thermal and proximity sensor` and `power and thermal management component`; outbound transport frames from `09_Platform_Services` (`SpatialSynchronizationAndConflictResolver`).
- **Processing Logic**: Enforces strict hardware resource partitioning so Plane A real-time cores and graphics preemption queues are never starved by Plane B perception or Plane C neural workloads; monitors skin-touch and optic thermistors alongside battery discharge slopes to emit multi-stage thermal/power advisories; manages physical radio modulation, packet framing, and link-quality metrics for `low-latency wireless transceiver`.
- **State Managed**: DVFS operating points across `headset compute unit` and `neural acceleration component`, thermal envelope state machine (Nominal, Warm, Throttled, Critical Bypass), donning/proximity state, and physical radio link metrics.
- **Outputs**: Thermal/power budget directives to `05_Rendering_Engine` (`ThermalAndPowerAdaptiveQualityScaler`) and `07_AI_Context_Engine` (`PluggableReasoningAndPlannerCore`), donning sleep/wake events to `01_SpatialOS_Experience_Layer`, and raw physical-link Rx/Tx frames exclusively to `09_Platform_Services` (`SpatialSynchronizationAndConflictResolver`).
- **Failure Handling**: On approaching critical thermal or battery brownout thresholds, sheds non-essential background neural and wireless offload traffic first, preserves Plane A tracking and `LocalFirstEncryptedStorageService` atomic checkpoint flush in `09_Platform_Services`, and triggers `DisplayAndOpticsController` fail-safe pass-through before thermal shutdown.

---

## 5. Connections to Other Subsystems and Components

`10_Device_Abstraction_Layer` adheres strictly to the Cross-Subsystem Data-Contract & Plane Matrix and enforces clean upward-only abstraction boundaries.

| Direction | Peer Subsystem & Canonical Module | Execution Plane & Frame | Exchanged Payload / Contract | Governance & Safety Hook (`11`) |
|---|---|---|---|---|
| **Outbound (Plane A)** | [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md) (`SensorFusionOdometryEngine`) | Plane A (`SensorFrame`) | Hardware-timestamped IMU bursts and `world-tracking camera` frames with extrinsic calibrations. | Registered under `RawSensorFeedIsolationGate` enclave memory map. |
| **Outbound (Plane A)** | [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md) (`VisualInertialAndDepthPreprocessingPipeline`) | Plane A (`SensorFrame`) | Synchronized `pass-through imaging camera`, `world-tracking camera`, and `active depth sensor` ring-buffer handles. | Enclave-contained by `RawSensorFeedIsolationGate`; zero app access. |
| **Outbound (Plane A)** | [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md) (`StereoscopicFrameScheduler`) | Plane A (`HeadsetBodyFrame`) | Low-latency eye-gaze foveation vector, display VSync/scanout timestamps, and IPD optical projection offsets. | Monitored by `PhysicalSafetyAndLockoutMonitor` watchdog. |
| **Outbound (Plane B)** | [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md) (`GazeHandAndUserContextTracker`) | Governance + Plane B (`HeadsetBodyFrame`) | Beamformed, noise-suppressed `spatial microphone array` audio stream and normalized ocular/hand sensor feeds. | Mandatory inline transit through `RawSensorFeedIsolationGate` and `PermissionBoundaryAndConsentManager` (`hardware sensor privacy indicator` verified). |
| **Inbound (Plane A)** | [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md) (`StereoscopicFrameScheduler` & `RealityBlendingAndPassThroughCompositor`) | Plane A (`LocalOdometryFrame` -> Display) | Stereoscopic eye buffers, late-stage reprojection matrices, and AR/MR/VR optical dimming blend directives. | Overridden instantaneously by `PhysicalSafetyAndLockoutMonitor` on VR/dimming hazard interlock or compositor stall (Invariants 1 & 3). |
| **Inbound (Plane B)** | [02. Application and Interaction Framework](../02_Application_and_Interaction_Framework/02_Application_and_Interaction_Framework.md) (`MultimodalInputFusionEngine`) | Plane B (`HeadsetBodyFrame`) | Normalized tactile feedback requests for `haptic feedback component`. | Capability-checked via `09.CapabilityBrokerAndServiceBus` and `11.PermissionBoundaryAndConsentManager`. |
| **Inbound (Plane A/B)** | [01. SpatialOS Experience Layer](../01_SpatialOS_Experience_Layer/01_SpatialOS_Experience_Layer.md) (`SpatialNotificationAndAlertRouter` & `SpatialShellCompositor`) | Plane B -> Plane A | Spatialized audio alert streams (`SpatialAudioOutputRouter`), don/doff wake triggers, and shell mode transitions. | Alert audio priority and VR dimming blocked if `PhysicalSafetyAndLockoutMonitor` holds active hazard interlock. |
| **Bidirectional (Plane C)** | [09. Platform Services](../09_Platform_Services/09_Platform_Services.md) (`SpatialSynchronizationAndConflictResolver` & `LocalFirstEncryptedStorageService`) | Plane C (`FacilityWorldFrame`) | Physical link layer Rx/Tx framing over `low-latency wireless transceiver` (consumed by `09` logical networking) and low-battery atomic checkpoint flush alerts. | Link telemetry audited by `TamperEvidentAuditAndComplianceLogger`; raw sensor streams strictly blocked from network egress. |
| **Bidirectional (Plane C)** | [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md) & [07. AI Context Engine](../07_AI_Context_Engine/07_AI_Context_Engine.md) | Plane C | Thermal/power envelope budgets and `neural acceleration component` execution slots. | Safety-critical guidance tasks retain guaranteed minimum compute allocation. |
| **Inline Governance** | [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) (All 5 modules) | Cross-Cutting Governance Plane | Enclave memory boundaries, `hardware sensor privacy indicator` hardware feedback verification, fail-safe optical bypass commands, and audit events. | Non-bypassable hardware/firmware enforcement. |

---

## 6. Required Devices, Sensors, and Components

`10_Device_Abstraction_Layer` directly encapsulates all eighteen canonical hardware components defined for dedicated SpatialOS headsets. Every physical element maps to a single owning module, strict calibration/timing regime, and hardware isolation rule.

| Canonical Generic Hardware Component | Owning Module in `10` | Signal Flow & Calibration / Timing Requirement | Isolation & Safety Boundary |
|---|---|---|---|
| `headset optical display assembly` | `DisplayAndOpticsController` | Outbound stereoscopic pixel scanout; sub-millisecond VSync lock; per-unit polynomial distortion and color LUTs. | Watchdog fallback guarantees unoccluded view on compositor stall. |
| `pass-through imaging camera` | `HeadsetSensorAcquisitionDriverHost` | Inbound binocular color frames in `SensorFrame`; genlocked to display scanout and IMU clock; photometric exposure balance. | Raw frames confined to `11.RawSensorFeedIsolationGate` and hardware pass-through bypass path. |
| `world-tracking camera` | `HeadsetSensorAcquisitionDriverHost` | Inbound wide-field monochrome global-shutter frames; nanosecond mid-exposure sync to `inertial measurement unit`. | Enclave-locked (`03`/`06` only); powers `hardware sensor privacy indicator`. |
| `active depth sensor` | `HeadsetSensorAcquisitionDriverHost` | Inbound metric depth maps; staggered active illumination timing to prevent cross-talk with tracking/eye cameras. | Enclave-locked (`06` only); eye-safety laser/IR duty-cycle hardware limiter. |
| `inertial measurement unit` | `HeadsetSensorAcquisitionDriverHost` | High-frequency 6-axis/9-axis inertial bursts; rigid factory extrinsic calibration to `world-tracking camera` and `HeadsetBodyFrame`. | Dedicated real-time bus; never blocked by Plane B/C workloads. |
| `eye-gaze tracking sensor` | `BiometricAndInteractionHardwareBridge` | Inbound inward ocular frames; per-user gaze calibration matrix in `HeadsetBodyFrame`; low-latency foveation tap. | Raw eye images confined inside `11.RawSensorFeedIsolationGate`; only normalized gaze rays exit. |
| `hand-tracking optical sensor` | `BiometricAndInteractionHardwareBridge` | Inbound wide-angle downward/forward optical frames; synchronized to `LocalOdometryFrame` extrapolation. | Raw frames enclave-locked; only skeletal kinematics exit via `06`. |
| `spatial microphone array` | `BiometricAndInteractionHardwareBridge` | Inbound multi-capsule audio; hardware-clock synced, acoustically beamformed, and echo-cancelled before leaving driver host. | Raw ambient audio enclave-contained; only gated beamformed stream reaches `06` wake-word/intent engine. |
| `spatial audio transducer` | `SpatialAudioOutputRouter` | Outbound head-tracked directional audio; real-time HRTF update from `03` pose; echo-cancellation tap to microphone bridge. | Acoustic limiter prevents hearing damage; hazard alerts retain priority. |
| `headset compute unit` | `ComputeNeuralAndPowerGovernor` | Heterogeneous general-purpose, graphics, and sensor-hub cores; hardware QoS partitions separating Plane A from Planes B/C. | Memory-management unit enforces enclave page isolation for `11`. |
| `neural acceleration component` | `ComputeNeuralAndPowerGovernor` | Tensor inference execution queues shared by `06` perception and `07` local AI under strict latency deadlines. | Execution bounded by thermal envelope; safety verification checks prioritized. |
| `haptic feedback component` | `BiometricAndInteractionHardwareBridge` | Outbound headset frame and wireless peripheral tactile waveforms; deterministic sub-10 ms trigger latency. | Amplitude/duty-cycle clamped for comfort and battery preservation. |
| `environmental thermal and proximity sensor` | `ComputeNeuralAndPowerGovernor` | Inbound skin-contact temperature, chassis thermistors, ambient lux, and don/doff proximity state. | Drives immediate thermal protection and automatic optical wake/sleep. |
| `optical dimming and shutter component` | `DisplayAndOpticsController` | Outbound attenuation control across AR/MR/VR continuum; synchronized to scene blend directives. | Fail-safe open-circuit / zero-voltage transparency on safety interlock or fault. |
| `interpupillary adjustment actuator` | `DisplayAndOpticsController` | Bidirectional motorized/encoded lens spacing aligned to wearer ocular geometry (`HeadsetBodyFrame` origin). | Mechanical travel limit switches and smooth motion profiling. |
| `low-latency wireless transceiver` | `ComputeNeuralAndPowerGovernor` | Bidirectional physical radio layer (framing, modulation, link telemetry) serving `09.SpatialSynchronizationAndConflictResolver`. | Air-gap kill-switch support; zero direct raw sensor egress permitted. |
| `power and thermal management component` | `ComputeNeuralAndPowerGovernor` | Inbound battery state-of-charge, voltage/current telemetry; outbound power-rail gating and brownout alerts. | Reserves emergency energy floor to flush `09` checkpoints and disengage optics safely. |
| `hardware sensor privacy indicator` | `BiometricAndInteractionHardwareBridge` | Hardwired electrical rail state coupled directly to camera, depth, and microphone power rails; digital telemetry loopback to `11`. | Tamper-resistant physical indicator; mismatch halts sensor rails immediately. |

---

## 7. Architecture and Data-Flow Diagrams

### Diagram A — Internal Module & Hardware Interface Architecture

```mermaid
flowchart TD
    subgraph SG_Hardware ["Physical Headset Hardware Components"]
        HW_TrackCam["world-tracking camera, pass-through imaging camera, active depth sensor, inertial measurement unit"]
        HW_Bio["eye-gaze tracking sensor, hand-tracking optical sensor, spatial microphone array, haptic feedback component"]
        HW_Privacy["hardware sensor privacy indicator"]
        HW_Optics["headset optical display assembly, optical dimming and shutter component, interpupillary adjustment actuator"]
        HW_AudioOut["spatial audio transducer"]
        HW_Compute["headset compute unit, neural acceleration component, power and thermal management component, environmental thermal and proximity sensor"]
        HW_Radio["low-latency wireless transceiver"]
    end

    subgraph SG_DAL ["10 Device Abstraction Layer"]
        DAL_Acquire["HeadsetSensorAcquisitionDriverHost - Plane A Ring Buffers"]
        DAL_Bio["BiometricAndInteractionHardwareBridge - Beamforming and Gaze"]
        DAL_Display["DisplayAndOpticsController - Scanout and Fail-Safe Bypass"]
        DAL_Audio["SpatialAudioOutputRouter - HRTF Mixing and AEC Tap"]
        DAL_Gov["ComputeNeuralAndPowerGovernor - QoS Thermal and Link Layer"]
    end

    subgraph SG_Peers ["Upper SpatialOS Subsystems and Governance"]
        S11_Gov["11 Security Privacy and Safety - Isolation Gate and Lockout Monitor"]
        S03_SR["03 Spatial Runtime - SensorFusionOdometryEngine"]
        S06_PE["06 Perception Engine - Preprocessing and Context Tracker"]
        S05_RE["05 Rendering Engine - FrameScheduler and Compositor"]
        S02_AF["02 Application Framework - MultimodalInputFusionEngine"]
        S09_PS["09 Platform Services - Sync and Encrypted Storage"]
    end

    HW_TrackCam -->|"Clock-Synced Raw Frames"| DAL_Acquire
    HW_Bio -->|"Ocular Hand Mic Signals"| DAL_Bio
    HW_Bio ---|"Hardwired Power Rail"| HW_Privacy
    HW_Privacy -->|"Indicator Telemetry Loopback"| DAL_Bio
    DAL_Bio -->|"Tactile Drive Waveforms"| HW_Bio

    DAL_Display -->|"Warped Frames and Dimming Control"| HW_Optics
    DAL_Audio -->|"Head-Tracked Spatial Audio"| HW_AudioOut
    DAL_Audio -->|"Echo Cancel Reference"| DAL_Bio
    HW_Compute <-->|"Telemetry and Compute Queues"| DAL_Gov
    HW_Radio <-->|"Physical Wireless Frames"| DAL_Gov

    DAL_Acquire -->|"Plane A IMU and Camera Buffers"| S03_SR
    DAL_Acquire -->|"Plane A Depth and Color Buffers"| S06_PE
    DAL_Acquire -->|"Enclave Page Registration"| S11_Gov

    DAL_Bio -->|"Plane A Gaze Foveation Ray"| S05_RE
    DAL_Bio -->|"Enclave-Gated Audio and Biometrics"| S11_Gov
    S11_Gov -->|"Gated Beamformed Audio and Gaze"| S06_PE
    S02_AF -->|"Haptic Cue Requests"| DAL_Bio

    S05_RE -->|"Plane A Stereoscopic Frames"| DAL_Display
    S11_Gov -->|"Fail-Safe Bypass and Lockout Override"| DAL_Display
    S03_SR -->|"HeadsetBodyFrame Orientation"| DAL_Audio
    S05_RE <-->|"Thermal Quality Scaling"| DAL_Gov
    S09_PS <-->|"Logical Sync Transport"| DAL_Gov
```

### Diagram B — Fail-Safe Perception-to-Photon & Mode-Transition Data Flow

```mermaid
sequenceDiagram
    participant HW as "Headset Sensors and Optics"
    participant DAL10 as "10 Device Abstraction Layer"
    participant SEC11 as "11 Security Privacy and Safety"
    participant SR03 as "03 Spatial Runtime"
    participant PE06 as "06 Perception Engine"
    participant RE05 as "05 Rendering Engine"

    HW->>DAL10: "Synchronized IMU camera depth and eye-gaze samples"
    DAL10->>SEC11: "Verify hardware sensor privacy indicator rail state"
    DAL10->>SR03: "Publish Plane A SensorFrame ring-buffer descriptor"
    DAL10->>PE06: "Deliver enclave-gated depth and beamformed audio via 11"
    SR03->>RE05: "Predicted 6DoF LocalOdometryFrame head pose"
    DAL10->>RE05: "Plane A eye-gaze foveation vector"
    RE05->>DAL10: "Stereoscopic frames and AR-MR-VR dimming directive"

    alt "Normal Deterministic Scanout Within Watchdog Budget"
        SEC11-->>DAL10: "Approve dimming within hazard-proximity rules"
        DAL10->>HW: "Apply warp LUT update optical dimming and scanout photons"
    else "Compositor Stall Critical Thermal Trip or Tracking Loss"
        SEC11->>DAL10: "Trigger Fail-Safe Optical and Pass-Through Preservation"
        DAL10->>HW: "Disengage optical dimming or mux raw pass-through feed"
    end
```
