# 03. Spatial Runtime

> **Parent Architecture:** [SpatialOS Master Architecture](../00_SpatialOS_Master_Architecture.md)  
> **Execution Planes:** Plane A (Hard Real-Time Pose & Photon Plane), Plane B (Near-Real-Time Perception & Interaction Plane), Cross-Cutting Security, Privacy & Safety Governance Plane  
> **Coordinate Ownership:** `HeadsetBodyFrame` (Level 1), `LocalOdometryFrame` (Level 2), `PersistentAnchorFrame` (Level 3, shared with [04. World Model](../04_World_Model/04_World_Model.md))

---

## 1. Why the Subsystem Exists

A dedicated spatial computing headset operates under physical and perceptual constraints that fundamentally invalidate conventional mobile, desktop, or tethered-display software architectures. In a head-worn optical or pass-through system, the display surface is rigidly coupled to the operator's cranium: every rotational or translational head movement shifts the projection of the physical world across the retina within milliseconds. If virtual annotations, schematic overlays, or occluded safety cues lag behind head motion by more than a few milliseconds, or suffer sudden discontinuous coordinate jumps when a visual localization update arrives, the wearer immediately experiences severe spatial swimming, breakdown of depth constancy, misregistration against physical machinery, and vestibular discomfort.

In industrial, aerospace, and field-maintenance environments—such as inspecting densely packed pipe manifolds, pressurized valves, electrical switchgear, or orbital station modules—tracking errors are not merely an ergonomic nuisance; they constitute a direct operational hazard. Without a dedicated, deterministic spatial runtime layer, several critical failure modes emerge:

1. **Conflation of Tracking with Heavy Semantic Perception or AI**: If 6DoF head pose estimation shares scheduling queues, locks, or memory allocators with neural scene segmentation ([06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md)), world graph persistence ([04. World Model](../04_World_Model/04_World_Model.md)), or multi-modal reasoning ([07. AI Context Engine](../07_AI_Context_Engine/07_AI_Context_Engine.md)), variable inference latency directly injects jitter into stereoscopic frame scanout, breaking motion-to-photon determinism.
2. **Coordinate Frame Fragmentation and Teleportation**: Raw sensor frames arrive in disparate physical sensor coordinate centers (`SensorFrame`), while visual-inertial drift accumulates continuously over large facility traverses. Without explicit separation between a jump-free local rendering frame (`LocalOdometryFrame`) and a globally corrected physical anchor frame (`PersistentAnchorFrame`), loop closures and relocalization updates would abruptly snap virtual overlays across physical equipment.
3. **Perceptual Aliasing Without Confidence Quantification**: Repeating structural bays, identical pipe racks, and symmetric station bulkheads frequently cause visual localization engines to produce high-similarity false matches. Omitting explicit pose covariance and alignment confidence bounds prevents downstream rendering and safety gates from distinguishing locked alignment from hazardous misregistration.
4. **Silent Visual Occlusion on Tracking Failure**: When rapid head motion, optical glare, steam, or sensor occlusion breaks visual tracking in mixed-reality pass-through or dimmed optical see-through modes, a spatial OS lacking deterministic fail-safe signaling risks leaving frozen or misaligned graphics over real-world hazards.

`03_Spatial_Runtime` exists as the hard real-time geometric and localization bedrock of SpatialOS. It isolates high-frequency 6DoF pose prediction and coordinate governance from heavy cognitive and persistence workloads while giving every higher-level subsystem a unified, metric, confidence-annotated spatial truth.

---

## 2. What It Does

`03_Spatial_Runtime` establishes where the spatial headset, the operator's body-referenced interaction frames, and all anchored digital entities exist in physical three-dimensional space across AR, MR, VR, and XR operating modes.

### Core Responsibilities

- **High-Frequency Visual-Inertial Odometry & Predictive Pose Synthesis**: Fuses inertial telemetry and wide-field optical tracking frames to compute continuous 6DoF head poses, linear/angular velocities, and display-scanout-aligned pose predictions on Plane A.
- **Canonical 5-Level Coordinate Frame Governance**: Maintains the live, time-indexed rigid transformation tree across `SensorFrame`, `HeadsetBodyFrame`, `LocalOdometryFrame`, `PersistentAnchorFrame`, and `FacilityWorldFrame` in SpatialOS's single right-handed metric coordinate system (meters, `+X` right, `+Y` up, `-Z` forward, monotonic nanosecond hardware timestamps).
- **Persistent Spatial Anchor Lifecycle**: Creates, persists, relocalizes, loop-closes, and shares visual-geometric anchors locked to physical structures, rooms, and equipment assemblies across sessions and co-located headsets.
- **Real-Time Geometric & Physics Queries**: Executes low-latency raycasts, surface snapping, bounding-volume intersections, and spatial containment checks over live local surfaces and persistent facility meshes.
- **Tracking-Loss Recovery, Drift Absorption & Safety Signaling**: Maintains dead-reckoning continuity during transient sensor dropouts, smoothly interpolates drift corrections into `LocalOdometryFrame` without visual snaps, emits explicit pose/alignment confidence bounds, and triggers fail-safe optical/pass-through fallback upon unrecoverable tracking loss.

### Explicit Ownership Boundaries

| Capability Area | Owned by `03_Spatial_Runtime` | Explicitly Delegated to Peer Subsystems |
|---|---|---|
| Raw sensor clock synchronization & calibration | Extrinsic frame consumption in `SensorFrame` | Hardware acquisition, lens calibration tables, and raw buffer timestamps owned by [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) |
| Stereoscopic warping & late-stage reprojection | Predicted 6DoF pose & velocity delivery on Plane A | Pixel warping, foveated shading, and optical compositor timing owned by [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md) |
| Semantic labeling & CAD sub-part fitting | Host `PersistentAnchorFrame` and spatial query primitives | Dense mesh reconstruction, semantic segmentation, and CAD sub-part pose fitting owned by [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md) |
| Facility-scale entity graph & mesh storage | Live anchor transform cache and relocalization descriptors | Long-term entity graphs, multi-LOD mesh paging, and CAD hierarchies owned by [04. World Model](../04_World_Model/04_World_Model.md) |
| Network transport & multi-headset replication | Compact anchor descriptor serialization & alignment deltas | Encrypted transport, peer discovery, and conflict resolution owned by [09. Platform Services](../09_Platform_Services/09_Platform_Services.md) |
| Enclave isolation & optical safety interlocks | Confidence emission & tracking-loss fault signaling | Sensor enclave gates, privacy redaction, and lockout interlocks owned by [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) |

### QoS, Latency & Offline Guarantees

- **Plane A Pose Fast Path**: End-to-end inertial propagation and ring-buffer publication to `05.StereoscopicFrameScheduler` operates with bounded wait-free determinism at inertial/display cadence, completely isolated from Plane B and Plane C scheduling jitter.
- **Zero Abrupt Frame Discontinuities**: Updates to `PersistentAnchorFrame` resulting from background loop closure or multi-headset alignment are absorbed via bounded-rate SE(3) error-distribution filters in `LocalOdometryFrame`, guaranteeing smooth motion in rendered space.
- **100% Offline Localization**: All visual-inertial odometry, local anchor creation, and cached descriptor relocalization execute autonomously on the `headset compute unit` without facility network connectivity.

---

## 3. How It Works Top-to-Bottom

### 3.1 Plane A Pose Fast Path (Sensor-to-Scheduler Determinism)

The primary real-time path of `03_Spatial_Runtime` operates exclusively on **Plane A (Hard Real-Time Pose & Photon Plane)** using lock-free, pre-allocated shared-memory ring buffers:

1. **Synchronized Sensor Ingestion**: `10.HeadsetSensorAcquisitionDriverHost` writes hardware-timestamped packets from the `inertial measurement unit` (high-rate angular velocity and linear acceleration) and global-shutter frames from the `world-tracking camera` (plus auxiliary `active depth sensor` keyframes when active) into Plane A enclave-protected buffers in `SensorFrame`.
2. **Visual-Inertial State Estimation**: `SensorFusionOdometryEngine` maintains a sliding-window visual-inertial state vector (position, orientation, linear velocity, IMU accelerometer/gyroscope biases, and recent visual landmark states). IMU samples advance the state continuously via strapdown inertial integration, while monochrome `world-tracking camera` keyframes provide geometric feature constraints that bound velocity and bias drift.
3. **Extrinsic Transform to `HeadsetBodyFrame`**: `CoordinateFrameHierarchyManager` applies factory-calibrated and thermally compensated rigid extrinsics from each `SensorFrame` to `HeadsetBodyFrame` (centered at the inter-ocular midpoint, dynamically accounting for `interpupillary adjustment actuator` spacing telemetry).
4. **Predictive Scanout Extrapolation**: Prior to each stereoscopic frame deadline, `SensorFusionOdometryEngine` integrates the freshest IMU samples forward to the exact predicted mid-exposure/scanout nanosecond timestamp provided by `05.StereoscopicFrameScheduler`. The resulting pose, angular/linear velocity twist, covariance matrix, and tracking-health state are published atomically to the Plane A pose ring buffer in `LocalOdometryFrame` and `HeadsetBodyFrame`.
5. **Concurrent Eye-Gaze Pairing**: Simultaneously on Plane A, `10.BiometricAndInteractionHardwareBridge` publishes `eye-gaze tracking sensor` vectors in `HeadsetBodyFrame` to `05.StereoscopicFrameScheduler` for gaze-driven foveation and vergence estimation, while `03` maintains the rigid transform tying ocular vectors into `LocalOdometryFrame`.

### 3.2 Canonical 5-Level Coordinate Frame Hierarchy

Every transform served by `CoordinateFrameHierarchyManager` adheres strictly to SpatialOS's five-level hierarchy, ensuring clear separation between sensor physics, smooth rendering, physical anchoring, and multi-headset facility unification:

| Level | Canonical Frame Name | Primary Owner | Update Cadence & Semantics |
|---|---|---|---|
| Level 0 | `SensorFrame` | `10_Device_Abstraction_Layer` | Individual optical/inertial sensor origin. Static or thermally modeled rigid extrinsic relative to `HeadsetBodyFrame`. |
| Level 1 | `HeadsetBodyFrame` | `03_Spatial_Runtime` | Rigid headset chassis frame centered at the inter-ocular midpoint. Drives head-locked HUD alerts, spatial audio HRTF orientation, and working-set LOD paging origin (`04`). |
| Level 2 | `LocalOdometryFrame` | `03_Spatial_Runtime` | Continuous, drift-smooth local 6DoF metric frame (`+Y` aligned with local gravity). Updated at IMU/display rate; never undergoes discontinuous jumps, protecting rendering stability. |
| Level 3 | `PersistentAnchorFrame` | `03_Spatial_Runtime` & `04_World_Model` | Feature-locked local coordinate frame anchored to physical rooms, bulkheads, or specific equipment/pipes. Absorbs relocalization and loop-closure corrections asynchronously. |
| Level 4 | `FacilityWorldFrame` | `04_World_Model` | Site-, plant-, or station-wide unified coordinate root connecting multiple `PersistentAnchorFrame` nodes for multi-headset collaboration and CAD twin registration. |

Transform resolution is always time-indexed: consumers query the transform between any two frames at a specific monotonic nanosecond timestamp, receiving both the rigid 6DoF pose and its propagated uncertainty covariance.

### 3.3 Persistent Anchor Creation, Relocalization & Drift Compensation

When an operator scans a workspace, machine, or pipe manifold, `PersistentSpatialAnchorService` and `TrackingRecoveryAndDriftCompensator` operate on **Plane B** without interfering with Plane A pose delivery:

1. **Anchor Binding**: Upon request from `02`, `04`, or `06` (e.g., locking a `PersistentAnchorFrame` onto a valve manifold), `PersistentSpatialAnchorService` extracts gravity-aligned multi-view geometric landmarks and compact non-reconstructible visual descriptors within a local neighborhood.
2. **Privacy Gate Check**: Before any anchor descriptor is persisted to `09.LocalFirstEncryptedStorageService` or synced to peer headsets via `09.SpatialSynchronizationAndConflictResolver`, `11.SpatialPrivacyZoneAndRedactionEnforcer` strips descriptors falling inside masked privacy zones (e.g., operator badges, sensitive displays, personnel faces).
3. **Background Relocalization & Loop Closure**: As the wearer moves through a facility, `PersistentSpatialAnchorService` continuously matches live keyframes against cached `PersistentAnchorFrame` descriptors retrieved from `09` and `04`. When a match satisfies geometric consensus (epipolar/PnP verification plus gravity-vector consistency), it emits a pose correction delta between `LocalOdometryFrame` and `PersistentAnchorFrame`.
4. **Smooth Drift Absorption**: Rather than snapping `LocalOdometryFrame` to the corrected `PersistentAnchorFrame`, `TrackingRecoveryAndDriftCompensator` computes the residual SE(3) offset and applies a velocity- and angular-rate-bounded slew filter. Small drift corrections (< 2 cm) converge imperceptibly during normal head motion; larger loop-closure residuals are absorbed across `PersistentAnchorFrame`-to-`LocalOdometryFrame` transform edges so head-tracked rendering never tears or jumps.

### 3.4 Tracking Degradation, Aliasing Gates & Fail-Safe Signaling

`03_Spatial_Runtime` enforces two cross-system safety invariants directly at the runtime boundary:

- **Alignment Confidence & Perceptual-Aliasing Safety Gate (Invariant 2)**: In visually repetitive environments (identical industrial pipe racks, corridor bays, or modular station racks), `PersistentSpatialAnchorService` checks descriptor uniqueness margins (ratio between best and second-best geometric match hypotheses) and spatial consistency against neighbor anchors in `04`. If geometric covariance exceeds safety thresholds or perceptual aliasing ambiguity is detected, `03` explicitly marks the emitted `PersistentAnchorFrame` confidence as `Degraded` or `Ambiguous`. Downstream `05.VolumetricAndVectorPanelRenderer`, `07.ActionVerificationAndSafetyGuardrailGate`, and `11.PhysicalSafetyAndLockoutMonitor` immediately flag or suppress low-confidence overlays and block hazardous repair confirmation until secondary verification (serial/fiducial confirmation via `06`) passes.
- **Fail-Safe Tracking-Loss Signaling (Invariant 1)**: If visual features vanish (darkness, steam, camera occlusion, blinding glare) and IMU dead-reckoning covariance exceeds the divergence limit (unrecoverable tracking loss), `TrackingRecoveryAndDriftCompensator` transitions the runtime state from `Nominal` -> `InertialCoasting` -> `TrackingLost`. On transition to `TrackingLost`, `03` asserts a deterministic Plane A/Governance fault signal to `05.RealityBlendingAndPassThroughCompositor`, `10.DisplayAndOpticsController`, and `11.PhysicalSafetyAndLockoutMonitor`, forcing immediate disengagement of the `optical dimming and shutter component` (in AR) or instantaneous drop to unoccluded raw pass-through (in MR/VR) so the wearer is never visually blinded near physical hazards.

---

## 4. Internal Modules and Specific Responsibilities

`03_Spatial_Runtime` comprises five canonical internal modules whose contracts isolate real-time odometry, coordinate trees, durable anchors, spatial queries, and recovery logic.

| Canonical Module | Primary Plane | Core Responsibility | Key Inputs | Key Outputs |
|---|---|---|---|---|
| `SensorFusionOdometryEngine` | Plane A | Tightly coupled VIO and predictive 6DoF head pose synthesis with IMU dead-reckoning | Synchronized IMU, `world-tracking camera`, `active depth sensor` frames (`10`) | Predicted 6DoF pose, twist, covariance, and tracking state (`05`, `CoordinateFrameHierarchyManager`) |
| `CoordinateFrameHierarchyManager` | Plane A & B | Time-indexed 5-level frame graph and extrinsic/intrinsic transform resolution | Level 0 extrinsics (`10`), Level 1–2 odometry, Level 3–4 anchors (`04`) | Interpolated/extrapolated transforms and uncertainty bounds (`01`, `02`, `04`, `05`, `06`) |
| `PersistentSpatialAnchorService` | Plane B | Anchor creation, visual-geometric descriptor extraction, relocalization, loop closure, and sharing | Local keyframes (`SensorFusionOdometryEngine`), cached descriptors (`09`), `06` part detections | `PersistentAnchorFrame` transforms, explicit confidence & aliasing flags (`04`, `07`, `11`) |
| `RealTimeHitTestAndPhysicsQueryService` | Plane B | Low-latency gaze/hand raycasts, surface snapping, bounding-volume checks, and containment queries | Live local meshes (`06`), static facility meshes (`04`), gaze/hand rays (`02`, `06`) | Ordered surface hit points, surface normals, entity IDs, collision alerts (`01`, `02`, `05`) |
| `TrackingRecoveryAndDriftCompensator` | Plane A & B | Tracking-loss state machine, relocalization re-lock, smooth drift interpolation, and fail-safe signaling | Odometry health (`SensorFusionOdometryEngine`), loop-closure deltas, thermal/exposure telemetry (`10`) | Bounded SE(3) drift compensations, `TrackingLost` fail-safe signals (`05`, `10`, `11`) |

### 4.1 `SensorFusionOdometryEngine`
- **Inputs**: Enclave-gated hardware-timestamped IMU packets and global-shutter `world-tracking camera` frames (plus optional `active depth sensor` keyframes) from `10.HeadsetSensorAcquisitionDriverHost` over Plane A in `SensorFrame`.
- **Processing**: Runs asynchronous high-rate IMU pre-integration paired with sliding-window visual-inertial optimization (feature tracking, outlier rejection, online IMU bias/scale estimation, and gravity alignment). Uses deterministic forward integration to predict pose at exact display scanout timestamps.
- **State Managed**: Ring buffer of recent inertial states, active visual landmark map, online IMU bias estimates, and real-time pose covariance matrix.
- **Outputs**: Lock-free Plane A stream of `LocalOdometryFrame` and `HeadsetBodyFrame` poses, velocities, and covariance metrics to `05.StereoscopicFrameScheduler` and `CoordinateFrameHierarchyManager`.
- **Failure Handling**: Detects corrupted IMU packets, frame drops, or extreme motion blur; automatically falls back to pure IMU coasting with monotonically growing uncertainty bounds and notifies `TrackingRecoveryAndDriftCompensator`.

### 4.2 `CoordinateFrameHierarchyManager`
- **Inputs**: Factory/thermal sensor extrinsics and `interpupillary adjustment actuator` offsets from `10`; live `LocalOdometryFrame` poses from `SensorFusionOdometryEngine`; `PersistentAnchorFrame` transforms from `PersistentSpatialAnchorService`; and `FacilityWorldFrame` graph edges from `04.SpatialEntityGraphStore`.
- **Processing**: Maintains a lock-free temporal transform cache supporting SLERP/SE(3) interpolation and short-horizon extrapolation across all 5 canonical frame levels (`SensorFrame` through `FacilityWorldFrame`), propagating pose covariance along transform chains.
- **State Managed**: Time-indexed directed tree of frame transforms, sensor extrinsic tables, and active root reference bindings.
- **Outputs**: Exact metric transforms and confidence bounds for `05.StereoscopicFrameScheduler`, `01.VolumetricWorkspaceManager`, `02.MultimodalInputFusionEngine`, `04.DigitalTwinAndPartAlignmentRegistry`, and `06.VisualInertialAndDepthPreprocessingPipeline`.
- **Failure Handling**: Rejects cyclic graph updates or stale timestamps; returns explicit `FrameUnresolved` status with fallback to `LocalOdometryFrame` rather than synthesizing unverified global coordinates.

### 4.3 `PersistentSpatialAnchorService`
- **Inputs**: Visual-inertial keyframes from `SensorFusionOdometryEngine`, local dense depth/mesh patches from `06.RealTimeMeshAndPlaneExtractor`, privacy-zone masks from `11.SpatialPrivacyZoneAndRedactionEnforcer`, and persisted anchor graphs from `09.LocalFirstEncryptedStorageService` / `04.SpatialEntityGraphStore`.
- **Processing**: Generates compact, invariant spatial anchor descriptors; executes background place-recognition and geometric PnP verification to relocalize against prior sessions or peer headset anchors; computes descriptor uniqueness margins to flag perceptual aliasing in repeating industrial structures.
- **State Managed**: Active `PersistentAnchorFrame` registry, local descriptor index, anchor-to-anchor covisibility graph, and per-anchor confidence/aliasing scores.
- **Outputs**: `PersistentAnchorFrame` poses, confidence bounds, and perceptual-aliasing flags to `04.DigitalTwinAndPartAlignmentRegistry`, `07.ActionVerificationAndSafetyGuardrailGate`, and `CoordinateFrameHierarchyManager`; redacted anchor deltas to `09.SpatialSynchronizationAndConflictResolver`.
- **Failure Handling**: Quarantines anchors whose physical neighborhood has structurally changed (detected via `06` depth mismatch) or whose uniqueness margin indicates aliasing risk, marking them `Unverified` until visual/fiducial re-confirmation.

### 4.4 `RealTimeHitTestAndPhysicsQueryService`
- **Inputs**: Live dynamic depth/mesh tiles from `06.RealTimeMeshAndPlaneExtractor`, persistent static facility/equipment meshes from `04.EnvironmentReconstructionAndMeshStore`, and ray/volume queries (gaze rays, hand pinch rays, panel placement volumes) from `02.MultimodalInputFusionEngine`, `02.SpatialUIComponentToolkit`, and `01.VolumetricWorkspaceManager`.
- **Processing**: Builds a two-tier spatial acceleration hierarchy (fast dynamic local BVH over `LocalOdometryFrame` + paged static BVH over `PersistentAnchorFrame`), executing ray-triangle intersections, oriented bounding-box clearances, and snap-to-surface projections within millisecond budgets.
- **State Managed**: Double-buffered local raycast acceleration structures synchronized with `04` LOD mesh paging boundaries.
- **Outputs**: Hit coordinates, surface normals, semantic/entity identifiers, surface-snap transforms, and physical penetration/clearance flags.
- **Failure Handling**: If persistent facility meshes are temporarily unavailable during initial room scan, degrades gracefully to live `06` depth/plane hits while tagging results as `DynamicSurfaceOnly`.

### 4.5 `TrackingRecoveryAndDriftCompensator`
- **Inputs**: Odometry health and innovation residuals from `SensorFusionOdometryEngine`, relocalization/loop-closure deltas from `PersistentSpatialAnchorService`, and ambient luminance/exposure state from `10.HeadsetSensorAcquisitionDriverHost`.
- **Processing**: Governs the tracking state machine (`Nominal`, `DegradedVisual`, `InertialCoasting`, `Relocalizing`, `TrackingLost`), coordinates coarse visual relocalization upon tracking restoration, and drives bounded-rate SE(3) error filtering so drift corrections enter `LocalOdometryFrame` smoothly.
- **State Managed**: Tracking state machine state, accumulated drift residual vector, slew-rate budget parameters, and recovery history telemetry.
- **Outputs**: Smoothed frame correction deltas to `CoordinateFrameHierarchyManager`, tracking-health UI cues to `01.SpatialNotificationAndAlertRouter`, and hard fail-safe `TrackingLost` alerts to `05`, `10`, and `11`.
- **Failure Handling**: Enforces deterministic dead-reckoning timeout limits; immediately asserts `TrackingLost` fail-safe mode rather than permitting unbounded inertial drift to misplace virtual overlays in MR/VR/dimmed-AR.

---

## 5. Connections to Other Subsystems and Components

All cross-subsystem interactions respect SpatialOS's Execution Planes (A, B, C) and Cross-Cutting Governance Plane (`11`), mediated through Plane A shared-memory ring buffers or `09.CapabilityBrokerAndServiceBus`.

| Direction | Peer Subsystem & Module | Transport Plane & Frame | Data Payload & Contract Semantics |
|---|---|---|---|
| Inbound | [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) (`HeadsetSensorAcquisitionDriverHost`) | Plane A (`SensorFrame`) | Synchronized `inertial measurement unit`, `world-tracking camera`, and `active depth sensor` streams with monotonic nanosecond timestamps |
| Inbound | [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) (`DisplayAndOpticsController`) | Plane A (`HeadsetBodyFrame`) | Dynamic `interpupillary adjustment actuator` spacing and exact scanout target timestamps for pose prediction |
| Inbound | [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md) (`RealTimeMeshAndPlaneExtractor`, `FineGrainedPartPoseAndStateEstimator`) | Plane B (`LocalOdometryFrame` / `PersistentAnchorFrame`) | Live local collision meshes for hit-testing and visual-geometric feature cues confirming equipment anchor locks |
| Inbound | [04. World Model](../04_World_Model/04_World_Model.md) (`EnvironmentReconstructionAndMeshStore`, `SpatialEntityGraphStore`) | Plane B (`PersistentAnchorFrame` / `FacilityWorldFrame`) | Static facility/equipment meshes for raycasting and `FacilityWorldFrame`-to-`PersistentAnchorFrame` graph bindings |
| Inbound | [02. Application & Interaction Framework](../02_Application_and_Interaction_Framework/02_Application_and_Interaction_Framework.md) & [01. SpatialOS Experience Layer](../01_SpatialOS_Experience_Layer/01_SpatialOS_Experience_Layer.md) | Plane B (`HeadsetBodyFrame` / `LocalOdometryFrame`) | Real-time raycast, surface-snapping, and bounding-volume placement queries |
| Outbound | [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md) (`StereoscopicFrameScheduler`) | Plane A (`LocalOdometryFrame` / `HeadsetBodyFrame`) | Predicted 6DoF head pose, linear/angular velocity twist, covariance, and tracking state for stereoscopic rendering and late-stage reprojection |
| Outbound | [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md) (`RealityBlendingAndPassThroughCompositor`) & `10` (`DisplayAndOpticsController`) | Plane A + Governance | Deterministic `TrackingLost` fail-safe signal triggering optical dimmer disengagement or raw pass-through fallback |
| Outbound | [04. World Model](../04_World_Model/04_World_Model.md) (`DigitalTwinAndPartAlignmentRegistry`) & [07. AI Context Engine](../07_AI_Context_Engine/07_AI_Context_Engine.md) (`ActionVerificationAndSafetyGuardrailGate`) | Plane B (`PersistentAnchorFrame`) | Locked `PersistentAnchorFrame` poses, explicit alignment confidence bounds, and perceptual-aliasing flags |
| Outbound / Inbound | [09. Platform Services](../09_Platform_Services/09_Platform_Services.md) (`LocalFirstEncryptedStorageService`, `SpatialSynchronizationAndConflictResolver`, `CapabilityBrokerAndServiceBus`) | Plane C (`FacilityWorldFrame`) | Encrypted offline persistence of anchor descriptors and multi-headset anchor synchronization deltas |
| Cross-Cutting | [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) (`RawSensorFeedIsolationGate`, `SpatialPrivacyZoneAndRedactionEnforcer`, `PhysicalSafetyAndLockoutMonitor`) | Governance Plane | Enclave containment of raw `world-tracking camera` frames, privacy redaction of persisted anchor descriptors, and hazard-gating of low-confidence/lost-tracking states |

---

## 6. Required Devices, Sensors, and Components

`03_Spatial_Runtime` consumes calibrated hardware telemetry exclusively through `10_Device_Abstraction_Layer` and `11.RawSensorFeedIsolationGate` without direct driver coupling.

| Generic Hardware / Sensor Component | Signal Direction | Role in `03_Spatial_Runtime` | Calibration, Timing & Isolation Requirements |
|---|---|---|---|
| `world-tracking camera` | Inbound (via `10`) | Wide-field global-shutter monochrome frames for visual-inertial feature tracking, anchor descriptor extraction, and relocalization | Sub-millisecond hardware exposure sync to IMU clock; factory intrinsic/extrinsic calibration to `HeadsetBodyFrame`; raw pixels confined inside `11` enclave |
| `inertial measurement unit` | Inbound (via `10`) | High-frequency angular velocity and linear acceleration for continuous strapdown integration, scanout prediction, and transient dead-reckoning | Rigidly coupled to `world-tracking camera` assembly; monotonic nanosecond timestamping; online thermal bias estimation |
| `active depth sensor` | Inbound (via `10`) | Auxiliary metric depth constraints for scale stabilization, low-texture wall anchoring, and rapid near-field relocalization | Time-aligned to `world-tracking camera` keyframes; thermally compensated extrinsics in `SensorFrame` |
| `interpupillary adjustment actuator` | Inbound (via `10`) | Supplies live optical spacing offset to keep `HeadsetBodyFrame` centered accurately at the operator's inter-ocular midpoint | Event-driven + periodic telemetry update to `CoordinateFrameHierarchyManager` |
| `headset compute unit` | Compute Host | Executes real-time VIO state optimization, SE(3) frame graph queries, and BVH raycasting across dedicated real-time cores | Plane A threads pinned with deterministic scheduling priority isolated from Plane B/C workloads |
| `neural acceleration component` | Compute Accelerator | Optional hardware acceleration for learned invariant anchor descriptors during relocalization in challenging lighting | Invoked asynchronously on Plane B so Plane A odometry never stalls |
| `environmental thermal and proximity sensor` | Inbound (via `10`) | Chassis thermal telemetry for extrinsic thermal-drift compensation and headset don/doff state detection (`Relocalizing` trigger on donning) | Low-rate Plane B/C telemetry feed |
| `optical dimming and shutter component` & `headset optical display assembly` | Outbound (via `05`/`10`) | Consumes Plane A predicted pose for distortion/reprojection and receives fail-safe disengage signal on `TrackingLost` | Hardware-enforced fail-open behavior ensuring clear optical/pass-through view during runtime fault |
| `low-latency wireless transceiver` | Bidirectional (via `09`/`10`) | Transports redacted anchor descriptors and `FacilityWorldFrame` alignment packets between co-located headsets | Strictly Plane C; never on the critical pose path |

---

## 7. Architecture and Data-Flow Diagrams

### Diagram A: Internal Module & Interface Architecture

```mermaid
flowchart TD
    subgraph SG_HW ["10 Device Abstraction Layer and 11 Governance"]
        DAL_Sens["HeadsetSensorAcquisitionDriverHost - IMU and World Camera"]
        DAL_Bio["BiometricAndInteractionHardwareBridge - Gaze and IPD"]
        Sec_Gate["11 RawSensorFeedIsolationGate and Privacy Enforcer"]
    end

    subgraph SG_SR ["03 Spatial Runtime"]
        SR_VIO["SensorFusionOdometryEngine - Plane A VIO and Prediction"]
        SR_CFH["CoordinateFrameHierarchyManager - 5-Level Frame Graph"]
        SR_Anchor["PersistentSpatialAnchorService - Anchors and Relocalization"]
        SR_Query["RealTimeHitTestAndPhysicsQueryService - Raycast and Snap"]
        SR_Rec["TrackingRecoveryAndDriftCompensator - Drift and Fail-Safe"]
    end

    subgraph SG_Peers ["Peer Subsystems"]
        RE_Sched["05 StereoscopicFrameScheduler - Plane A Pose Consumer"]
        RE_Comp["05 RealityBlendingAndPassThroughCompositor - Fail-Safe Target"]
        WM_Graph["04 World Model - Meshes and DigitalTwinRegistry"]
        PE_Mesh["06 Perception Engine - Local Mesh and Part Pose"]
        AI_Gate["07 ActionVerificationAndSafetyGuardrailGate"]
        UI_App["01 Shell and 02 MultimodalInputFusionEngine"]
        PS_Sync["09 Platform Services - Encrypted Storage and Sync"]
    end

    DAL_Sens -->|"Enclave SensorFrame Streams"| Sec_Gate
    Sec_Gate -->|"Plane A Raw VIO Input"| SR_VIO
    DAL_Bio -->|"Plane A IPD and Scanout Clock"| SR_CFH

    SR_VIO -->|"Predicted 6DoF Pose and Twist"| SR_CFH
    SR_VIO -->|"Plane A Ring Buffer Pose"| RE_Sched
    SR_VIO -->|"Odometry Health and Residuals"| SR_Rec
    SR_VIO -->|"Visual-Inertial Keyframes"| SR_Anchor

    SR_Anchor -->|"PersistentAnchorFrame Deltas"| SR_Rec
    SR_Rec -->|"Smoothed Drift Corrections"| SR_CFH
    SR_Rec -->|"TrackingLost Fault Signal"| RE_Comp
    SR_Rec -->|"Tracking State Alerts"| UI_App

    SR_CFH -->|"Level 1-4 Metric Transforms"| RE_Sched
    SR_CFH -->|"Calibrated Frame Context"| PE_Mesh
    SR_CFH -->|"World-Locked Pose Queries"| WM_Graph

    SR_Anchor -->|"Anchor Pose and Aliasing Confidence"| WM_Graph
    SR_Anchor -->|"Confidence Bounds Plane B"| AI_Gate
    SR_Anchor -->|"Redacted Anchor Descriptors"| PS_Sync
    PS_Sync -->|"Cached Facility Anchors"| SR_Anchor

    PE_Mesh -->|"Dynamic Local Occlusion Mesh"| SR_Query
    WM_Graph -->|"Static Facility Mesh Tiles"| SR_Query
    UI_App -->|"Gaze and Hand Raycast Queries"| SR_Query
    SR_Query -->|"Surface Hits and Clearance"| UI_App
```

### Diagram B: Plane A Pose Fast Path, Drift Absorption & Tracking-Loss Fail-Safe Flow

```mermaid
sequenceDiagram
    participant DAL as "10 Sensor Acquisition"
    participant SR_VIO as "03 SensorFusionOdometryEngine"
    participant SR_Rec as "03 TrackingRecoveryAndDriftCompensator"
    participant SR_Anc as "03 PersistentSpatialAnchorService"
    participant SR_CFH as "03 CoordinateFrameHierarchyManager"
    participant RE as "05 Rendering Engine"
    participant Sec as "11 PhysicalSafetyAndLockoutMonitor"

    loop Plane A Hard Real-Time Cycle
        DAL->>SR_VIO: Synchronized IMU and World Camera in SensorFrame
        SR_VIO->>SR_CFH: Update LocalOdometryFrame and HeadsetBodyFrame
        SR_VIO->>RE: Publish Predicted Scanout Pose via Ring Buffer
    end

    par Plane B Background Relocalization
        SR_VIO->>SR_Anc: Keyframe and Feature Observations
        SR_Anc->>SR_Anc: Match Cached Facility Descriptors and Check Aliasing
        alt Unique Geometric Match
            SR_Anc->>SR_Rec: Loop Closure Delta and High Confidence
            SR_Rec->>SR_CFH: Slew-Bounded SE3 Drift Interpolation
            SR_Anc->>Sec: Emit Locked PersistentAnchorFrame Confidence
        else Repeating Rack Aliasing Detected
            SR_Anc->>Sec: Emit Ambiguous Confidence Flag to Gate Overlays
        end
    end

    alt Camera Occlusion and IMU Divergence Exceeds Limit
        SR_VIO->>SR_Rec: Visual Loss and Covariance Spike
        SR_Rec->>RE: Assert TrackingLost Fail-Safe Signal
        SR_Rec->>Sec: Trigger Optical Safety Interlock
        RE->>DAL: Disengage Dimmer or Drop to Raw Pass-Through
    end
```

