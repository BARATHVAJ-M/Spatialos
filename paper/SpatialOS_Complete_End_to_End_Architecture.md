# SpatialOS — Complete End-to-End Technical Architecture Specification (Revision 2.1 — Frozen)

> **Document Role:** Master Inch-by-Inch Top-to-End Engineering Architecture Reference (Revision 2.1 — Frozen Architecture for Research Paper & Long-Term Engineering)  
> **Companion Visual Studio:** [`SpatialOS_Master_Architecture_Visuals.html`](./SpatialOS_Master_Architecture_Visuals.html) *(No standalone images exported during active iteration)*  
> **Target Platform:** Dedicated Head-Worn Spatial Computing Goggles (AR / MR / VR / XR Continuum), initially hosted on an Android/AOSP-compatible platform layer (`app/` + `engine/`)  
> **Scope Rules:** Pure Architectural Design (Zero Implementation Code) · Headset-First · Generic Hardware/Sensor Terms Only · Coordinate Convention: Right-Handed Metric (`+X` Right, `+Y` Up, `-Z` Forward, Meters)

---

## 1. Execution Planes, Latency Targets, Safety Invariants & OS Foundation

SpatialOS is a **headset-first, AI-enabled spatial computing platform** engineered as an OS-grade software stack above a host kernel/base OS. To ensure AI reasoning, storage synchronization, or third-party apps never stall head tracking or compromise physical safety, SpatialOS enforces **five canonical execution planes**, **four non-bypassable safety invariants**, and an explicit **System Core & Resource Management** foundation.

### 1.1 Canonical Execution Planes & Six Independent Timing Metrics *(Revision 2.1)*

SpatialOS **independently specifies six timing measurements** rather than treating sensor acquisition, frame intervals (e.g., `11.11 ms` at `90 Hz`), and end-to-end latency as interchangeable, and never promises hard real-time guarantees on general-purpose mobile OSes:
1. **IMU Sampling Rate:** Inertial sensor hardware cadence (design range: `400–1000 Hz`).
2. **Camera Frame Rate:** World-tracking and pass-through exposure cadence (`30–120 Hz`).
3. **Pose-Estimation Rate:** VIO state filter updates fusing camera keyframes + IMU (`30–90 Hz`).
4. **Pose-Prediction Rate:** Short-horizon IMU extrapolation feeding late-stage reprojection (`90–240 Hz`).
5. **Rendering Rate:** Scene + stereo frame synthesis (`72–120 Hz`, thermally scaled).
6. **Display Refresh Rate:** Physical panel vsync scanout (`72–120 Hz`; e.g., `11.11 ms` frame period at `90 Hz`).

- **End-to-End Motion-to-Photon (MTP) Latency Target:** `< 11–16 ms` is a **design target budget for dedicated XR silicon (not yet a demonstrated runtime result)** measuring: *physical head motion → sensor sampling → monotonic hardware timestamping → pose estimation/prediction → stereo rendering & reprojection → display submission → optical pixel response*.

| Plane | Name | Cadence / Target Budget | Scheduling & Transport Class | Allowed Operations | Forbidden Operations |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Plane A** | **Critical Pose & Photon Scanout** | Pose predict `90–240 Hz`; Display `72–120 Hz`; `< 11–16 ms` MTP *design target* | **Deadline-Target**; pinned RT/high-priority threads; lock-free SPSC shared-memory ring buffers | IMU + tracking VIO (`03`), stereo late-stage reprojection & scanout (`05`), display & shutter watchdog (`10`, `System Core`) | Dynamic heap allocation, flash/disk I/O, network sockets, LLM inference, GC |
| **Plane A/B** | **Cross-Plane Snapshot Boundary** | `1–5 ms` double-buffered transfer window | **Lock-Free Snapshot**; immutable frames | Fast-path depth/hand occlusion masks (`06`→`05`), slew-filtered drift deltas (`03`→`05`), UI layout matrices (`01`→`05`) | Blocking mutexes, unbounded queues |
| **Plane B (Fast)** | **Reactive Perception & Interaction** | Depth/hand fast paths (`≤ 16–33 ms` soft target) | **Soft-Deadline**; typed QoS bus (`09.4`) | Live hand-skeleton/gaze (`06.4`), dynamic occlusion depth (`06.1`), multimodal fusion (`02.2`), shell alerts (`01`) | Blocking network calls, raw unredacted export |
| **Plane B (Async)** | **Decoupled Scene & Object Mapping** | Scene reconstruction, heavy object detection, OCR (`2–30 Hz` decoupled) | **Async Best-Effort**; bounded frame shedding | Surface meshing (`06.2`), CAD sub-part fitting (`06.3`), gauge/serial OCR (`06.5`), graph updates (`04`) | Stalling Plane A or Fast Plane B |
| **Plane C** | **Cognitive, Knowledge & Persistence** | `50 ms+` *(illustrative processing category, not a bounded AI SLA)* | **Best-Effort Async**; cancellable queues with backpressure | Context assembly (`07`), local NPU/edge planning (`07`), SOP/P&ID retrieval (`08`), WAL/dual-slot flash (`09`), read-only SCADA fetch | Direct scanout blocking, hardware register access |
| **Governance** | **Security, Privacy & Safety** | Inline hardware/policy gates + async audit | **Non-Bypassable Enclave & Interlocks** (`11`) | Raw feed isolation, 3D privacy-zone redaction, VR/dimming interlocks, conflict/revision blocking, hash-chained audit | Any bypass by `01`, `02`, `07`, `08`, or `09` plugins |

---

### 1.2 Four Non-Bypassable Safety Invariants *(Fixes Problem 6)*

1. **Invariant 1 — Fail-Safe Optical & Pass-Through Preservation (`01`, `05`, `10`, `11`, `System Core`)**: On `05` compositor stall, critical thermal fault, or unrecoverable `03` `TrackingLost`, the hardware/system watchdog immediately disengages the `optical dimming and shutter component` or switches to unoccluded optical/raw pass-through.
2. **Invariant 2 — Alignment Confidence & Perceptual-Aliasing Gate (`03`, `05`, `06`, `07`, `11`)**: Elevated 6DoF pose covariance or repeating-structure aliasing (identical valves/breakers/racks) suppresses precision 3D target arrows in `05` and blocks hazardous step confirmation until fiducial, barcode, or stamped serial verification succeeds.
3. **Invariant 3 — VR & Optical Dimming Hazard-Proximity Interlock (`01`, `05`, `06`, `11`)**: Proximate physical hazards or active equipment-repair lockouts hard-block transitions into opaque VR or heavy optical dimming and enforce peripheral walkway visibility caps.
4. **Invariant 4 — Deterministic Safety Blocking, Authoritative Verification & Atomic Persistence (`04`, `07`, `08`, `09`, `11`)**:
   - **Safety Conflicts Block Operation (Never Auto-Merge):** Safety-critical decisions **never** depend on LWW conflict resolution or AI confidence alone. If two procedure revisions or lockout states conflict, or if an approved SOP is outdated/unavailable, SpatialOS **immediately blocks presenting the step as approved** and escalates to an authorized supervisor hold.
   - **Authoritative Revision & Independent Physical Verification:** Document identity and revision must be verified against an authoritative baseline (`08.4`). Physical energy/fluid isolation must be **independently verified by the operator and industrial safety controls**—software persistence protects record integrity only and **never claims a machine is physically isolated merely because a confirmation was logged**.
   - **Separated Transaction WAL vs. Dual-Slot Atomic Commit:** Tier-3 transitions separate (a) the **Write-Ahead Log (WAL)**—an ordered, checksummed append-only transaction journal preserving repair steps, version IDs, and measurements—from (b) the **Dual-Slot Commit Buffer**—alternating ping-pong active state slots that guarantee torn-write immunity and exact step recovery after sudden battery loss/reboot, with conflict resolution blocking safety downgrades on sync.

---

### 1.3 Platform Services, System Core, DAL & Host OS Strategy *(Revision 2.1)*

**Deployment Strategy:** SpatialOS is initially implemented as an **Android/AOSP-compatible platform layer** (matching the current Kotlin/ARCore/Filament `app/` + `engine/` prototype and Unity sandbox) that cleanly separates OS resource policies and vendor drivers so the architecture can evolve onto a dedicated XR host OS without rewriting subsystems `01`–`09`.

| Layer | Owned By | Exact Responsibility Boundary |
| :--- | :--- | :--- |
| **09. Platform Services** | **SpatialOS** | Persistent storage (`09.1`), networking/synchronization (`09.2`), role identity (`09.3`), typed QoS bus (`09.4`), plugin/SCADA sandbox (`09.5`). |
| **System Core & Resource Management** | **SpatialOS** *(Coordinates with Base OS)* | Boot/init orchestration, CPU/GPU/NPU scheduling policies, memory pressure & cache eviction, background suspension, thermal & power policies, app crash recovery, watchdog supervision, atomic A/B OTA updates. |
| **10. Device Abstraction Layer (DAL)** | **SpatialOS** | Hardware capability discovery (`CapabilityProfile` for required vs. optional sensors) and standardized hardware interfaces. |
| **Base OS, Kernel & Vendor Drivers** | **Inherited Host OS / Silicon Vendor** | Linux/Android/RTOS kernel, virtual memory MMU, vendor GPU/NPU/camera drivers, vendor firmware, physical power rails. |

---

## 2. Hardware Abstraction (`10 DAL`): Device Contracts & Capability Profiles *(Fixes Problem 7)*

Not every SpatialOS headset has an active depth sensor, eye tracker, NPU, or optical shutter. `10 DAL` publishes a runtime **`CapabilityProfile`** at boot so upper subsystems and apps query capabilities rather than assuming every sensor exists.

| Hardware Component | Requirement Tier | Standardized `10 DAL` Interface Contract | Fallback When Optional Hardware Is Absent |
| :--- | :--- | :--- | :--- |
| `inertial measurement unit` | **Required** | Monotonic ns-timestamped 3-axis accel + gyro + bias/temp | N/A (Mandatory for 3DoF/6DoF) |
| `world-tracking camera` | **Required** | Frame buffers, factory intrinsics/extrinsics, exposure, ns timestamp | N/A (Mandatory for 6DoF VIO) |
| `headset optical display assembly` | **Required** | Refresh rate, vsync phase, stereo pose submission, panel latency | N/A (Mandatory for visual output) |
| `headset compute unit` + `power/thermal` | **Required** | Thermal zone temps, battery SoC, brownout pre-warning, core masks | Coordinated by `System Core` |
| `pass-through imaging camera` | **Optional** (MR/AR) | Rectified stereo color frames + exposure metadata | Pure optical see-through AR or VR-only mode |
| `active depth sensor` | **Optional** | Metric depth map + per-pixel confidence/validity mask | Stereo-visual depth estimation (`06.1`) with higher covariance |
| `eye-gaze tracking sensor` | **Optional** | 3D gaze ray (`HeadsetBodyFrame`), pupil/blink, calibration confidence | Head-forward reticle fallback in `02.2` |
| `hand-tracking optical sensor` | **Optional** | 26-joint hand skeleton, pinch confidence, handedness | Controller / head-gaze + voice / haptic trigger (`02.2`) |
| `neural acceleration component` | **Optional** | Quantized model execution queue, thermal/power budget token | CPU/GPU fallback or authorized edge offload (`07.3`) |
| `optical dimming and shutter component` | **Optional** | Transmission alpha (`0.0–1.0`) + **hardware fail-open watchdog** | Software vignette/blending only (`05.2`) |
| `spatial microphone array` / `audio` / `haptics` | **Optional** | Enclaved PCM/beamforming; HRTF spatial audio; calibrated haptic pulse | Visual/badge cues (`01.4`) |

---

## 3. Canonical 5-Level Coordinate Mathematics & Authoritative Data Ownership *(Fixes Problems 3 & 4)*

### 3.1 Formal Coordinate Transform Chain & Drift/Relocalization Rules *(Revision 2.1)*

All spatial math uses **Right-Handed Metric Coordinates** (`+X` Right, `+Y` Up, `-Z` Forward, units in **meters**), rotations parameterized as **unit quaternions in $SO(3)$ / rigid transforms in $SE(3)$**, synchronized to monotonic nanosecond hardware timestamps from `10.1`.

Using **column-vector convention**, where each homogeneous matrix ${}^{A}T_{B} \in SE(3)$ maps point coordinates from right-hand frame $B$ into left-hand frame $A$ ($\mathbf{p}^{A} = {}^{A}T_{B}\,\mathbf{p}^{B}$):

$${}^{W}T_{S}(t) = {}^{W}T_{A} \cdot {}^{A}T_{L}(t) \cdot {}^{L}T_{B}(t) \cdot {}^{B}T_{S}$$

- **Level 0 — Sensor Frame ($S$, `${}^{B}T_{S}`):** Fixed factory-calibrated rigid extrinsic from each physical sensor to `HeadsetBodyFrame`.
- **Level 1 — Headset Body Frame ($B$, `${}^{L}T_{B}(t)$`):** Midpoint between optical exit pupils; updated at Plane A pose rate with propagated `6×6` covariance $\Sigma(t)$.
- **Level 2 — Local Odometry Frame ($L$, `${}^{A}T_{L}(t)$`):** Session startup gravity-aligned origin (`+Y` up). `05` renders strictly in $L$ so optical scanout **never jumps**.
- **Level 3 — Persistent Anchor Frame ($A$, `${}^{W}T_{A}`):** Durable physical landmark/equipment datum. Loop-closure updates apply **slew-rate-limited filtering** (`03.5`) into ${}^{A}T_{L}(t)$ to absorb drift smoothly without snapping UI.
- **Level 4 — Facility World Frame ($W$):** Shared plant/building/station origin for multi-headset agreement (`04.5`).
- **Tracking-Loss (`TrackingLost`), Relocalization & Multi-Device Agreement:** On `TrackingLost`, VIO marks ${}^{L}T_{B}(t)$ invalid, `03.5` freezes world-locked anchors relative to last valid pose, triggers `Invariant 1` (fail-open pass-through in MR/VR), and suppresses precision 3D target overlays (`Invariant 2`) until visual-inertial relocalization reduces pose covariance $\Sigma$ within calibrated statistical bounds and fiducial/landmark verification passes. Multi-headset alignment resolves ${}^{W}T_{A}$ by matching local anchor descriptors against the shared `FacilityWorldFrame` registry (`04.5`).

### 3.2 Authoritative Data Ownership & Four-Tier Provenance Promotion *(Revision 2.1)*

No subsystem stores conflicting copies of another owner's truth; cross-references use immutable IDs (`entity_id`, `asset_id`, `anchor_id`, `manual_rev_id`), and **memory tiers enforce strict promotion rules** so volatile observations never silently become permanent facility truth:

| Data Domain / Memory Tier | Authoritative Owner | Promotion, Provenance & Conflict Policy |
| :--- | :--- | :--- |
| **Tier 1: Working & Episodic Context** | `07.2` (`LocalOdometryFrame`) | Volatile gaze/observation traces tagged with `timestamp_ns`, `pose_covariance`, and `UntrustedEnvironmentalText` provenance. **Never silently promoted to Tier 2/4.** |
| **Tier 2: Semantic World Graph, Anchors & LOD Geometry** | `03` (Pose/Anchors) & `04` (Geometry/Topology) | Observed Plane-B detections enter `Candidate` state and require relocalized covariance bounds + operator/supervisor approval (`11`) before promoting to persistent `FacilityWorldFrame` truth. |
| **Tier 3: Procedural Workflow State** | `07.2` + `09.1` WAL + Dual-Slot Commit | Append-only WAL logs every step/measurement with timestamps; Dual-Slot Commit guarantees power-loss atomicity; WAL records audit integrity only and **never proves physical isolation**. |
| **Tier 4: Asset Registry, Approved SOPs, P&IDs & Markups** | `08. Information & Knowledge System` | Authoritative manufacturer/site revisions verified by hash + serial/model check (`08.4`). Superseded/outdated manuals are **blocked from active presentation**. |
| **Live Machine Telemetry (Read-Only Prototype)** | **External PLC / SCADA / IIoT** (via `09.5`) | Ingested **read-only** with `timestamp_ns` and `Good`/`Stale`/`Unavailable` quality flags; control actuation requires an external hardware safety PLC. |

---

## 4. Canonical 12-Subsystem & 60-Module Engineering Matrix *(Fixes Problems 5 & 9)*

Every subsystem retains its canonical 5 modules (`01.1`–`12.5`), with `06 Perception Engine` cleanly partitioned into **5 independent internal services** (security quarantine remains strictly in `11`).

- **Standard Module Contract Fields**: `[Plane | Update Rate | Max Latency Target | Deadline Class | Compute | Failure Mode]`

### `01` — SpatialOS Experience Layer
- `01.1 SpatialShellCompositor` `[Plane B→A/B | 90 Hz | ≤11 ms | Soft-Deadline | GPU | Fallback: raw pass-through (Inv. 1)]`
- `01.2 VolumetricWorkspaceManager` `[Plane B | 30–60 Hz | ≤33 ms | Best-Effort | CPU | Fallback: freeze last valid layout]`
- `01.3 AdaptiveModalityPresenter` `[Plane B | 30 Hz | ≤33 ms | Soft-Deadline | CPU | Suppresses 3D arrows on Inv. 2]`
- `01.4 SpatialNotificationAndAlertRouter` `[Plane B | Event/30 Hz | ≤33 ms | Soft-Deadline | CPU+Audio | Escalates safety alerts to audio+edge]`
- `01.5 MultitaskingAndProfileCoordinator` `[Plane B/C | Event | ≤100 ms | Best-Effort | CPU | Restores default role workspace]`

### `02` — Application & Interaction Framework
- `02.1 SpatialApplicationLifecycleManager` `[Plane B/C + System Core | Event | ≤100 ms | Best-Effort | CPU | Suspends/restarts crashed app sandbox]`
- `02.2 MultimodalInputFusionEngine` `[Plane B | 60–120 Hz | ≤16 ms | Soft-Deadline | CPU | Falls back to head-gaze + haptic/voice]`
- `02.3 SpatialUIComponentToolkit` `[Plane B | 60–90 Hz | ≤16 ms | Soft-Deadline | CPU/GPU | Renders simplified 2D fallback cards]`
- `02.4 AccessibilityAndErgonomicsAdapter` `[Plane B | 30 Hz | ≤33 ms | Best-Effort | CPU | Locks panels to safe 0.8–2.5 m zone]`
- `02.5 InterAppIntentAndCapabilityBroker` `[Plane B/C | Event | ≤50 ms | Best-Effort | CPU | Denies unpermitted IPC (fail-closed)]`

### `03` — Spatial Runtime
- `03.1 SensorFusionOdometryEngine` `[Plane A | 90–240 Hz pose (400–1000 Hz IMU) | ≤1 ms stage | Deadline-Target | CPU/DSP | Triggers TrackingLost → Inv. 1]`
- `03.2 CoordinateFrameHierarchyManager` `[Plane A/B | 90–240 Hz | ≤1 ms | Deadline-Target | CPU | Publishes last valid transform + high Σ]`
- `03.3 PersistentSpatialAnchorService` `[Plane B/C | 5–30 Hz | ≤100 ms | Best-Effort | CPU/NPU | Marks anchors Unlocalized until relocalized]`
- `03.4 RealTimeHitTestAndPhysicsQueryService` `[Plane B | 60–90 Hz | ≤16 ms | Soft-Deadline | CPU | Uses coarse LOD mesh if live depth absent]`
- `03.5 TrackingRecoveryAndDriftCompensator` `[Plane A/B | 30–90 Hz | ≤5 ms | Soft-Deadline | CPU | Clamps slew rate; never snaps visuals]`

### `04` — World Model *(Owns Spatial Geometry, Anchors & Causal Topology)*
- `04.1 SpatialEntityGraphStore` `[Plane B/C | 10–30 Hz | ≤50 ms | Best-Effort | CPU | Serves cached local graph tile]`
- `04.2 EnvironmentReconstructionAndMeshStore` `[Plane B/C | 5–15 Hz | ≤100 ms | Best-Effort | CPU/GPU | Evicts distant LODs under memory pressure]`
- `04.3 DigitalTwinAndPartAlignmentRegistry` `[Plane B/C | Event/10 Hz | ≤100 ms | Best-Effort | CPU | Prompts manual asset ID selection]`
- `04.4 SpatialRelationshipAndTopologyEngine` `[Plane B/C | Event | ≤50 ms | Best-Effort | CPU | Blocks isolation inference if graph incomplete]`
- `04.5 WorldDiffAndSynchronizationEngine` `[Plane C | Async | ≤2 s | Best-Effort | CPU | Queues causal diffs offline]`

### `05` — Rendering Engine
- `05.1 StereoscopicFrameScheduler` `[Plane A | 90–120 Hz | <11–16 ms MTP target | Deadline-Target | GPU | Late-stage reprojection; watchdog fail-open]`
- `05.2 RealityBlendingAndPassThroughCompositor` `[Plane A/B | 90–120 Hz | ≤3 ms | Deadline-Target | GPU | Hard-blocks VR/dimming on Inv. 1/3]`
- `05.3 OcclusionAndPhysicalLightingSolver` `[Plane A/B | 60–90 Hz | ≤5 ms | Soft-Deadline | GPU | Falls back to static LOD occlusion]`
- `05.4 VolumetricAndVectorPanelRenderer` `[Plane B→A/B | 60–90 Hz | ≤11 ms | Soft-Deadline | GPU | Sheds 3D cutaways before 2D UI]`
- `05.5 ThermalAndPowerAdaptiveQualityScaler` `[Plane B + System Core | 10 Hz | ≤50 ms | Soft-Deadline | CPU/GPU | Reduces foveation/LOD before thermal trip]`

### `06` — Perception Engine *(Split Into 5 Independent Services; Security Quarantine in `11`)* *(Fixes Problem 5)*
- `06.1 SensorAndDepthProcessingService` *(was VisualInertialAndDepthPreproc)* `[Plane B (Enclave) | 30–60 Hz | ≤20 ms | Soft-Deadline | DSP/GPU | Emits stereo-depth fallback if depth absent]`
- `06.2 SceneUnderstandingAndMeshingService` *(was RealTimeMeshAndPlaneExtractor)* `[Plane B→A/B | 15–30 Hz | ≤33 ms | Soft-Deadline | GPU/NPU | Publishes coarse bounding planes]`
- `06.3 ObjectDetectionAndPartPoseService` *(combines 06.3/06.4 spatial registration)* `[Plane B/C | 5–15 Hz | ≤150 ms | Best-Effort | NPU | Emits high covariance + aliasing flag (Inv. 2)]`
- `06.4 GazeAndHandTrackingService` *(continuous user tracking)* `[Plane B (Enclave) | 60–120 Hz | ≤16 ms | Soft-Deadline | NPU/DSP | Degrades to head-gaze if hand/eye lost]`
- `06.5 OCRExtractionAndGaugeReaderService` *(document/gauge image understanding)* `[Plane C | On-Demand/2 Hz | ≤500 ms | Best-Effort | NPU | Emits raw OCR strictly to 11.2/11.1 quarantine]`

### `07` — AI Context Engine *(Suggestions Strictly Separated from Approved SOPs)*
- `07.1 MultimodalSpatialContextAssembler` `[Plane C | Event | ≤150 ms | Best-Effort | CPU | Tags telemetry quality & UntrustedEnvText]`
- `07.2 MultiTierMemoryOrchestrator` `[Plane C | Event | ≤50 ms | Soft-Deadline | CPU | Commits Tier-3 WAL before advancing]`
- `07.3 PluggableReasoningAndPlannerCore` `[Plane C | Event | 0.5–3 s target | Best-Effort | NPU/Edge | Falls back to on-device NPU when offline]`
- `07.4 EquipmentInspectionAndRepairAgent` `[Plane C | Event | 0.5–3 s target | Best-Effort | NPU/CPU | Labels output AI-Suggestion vs. Approved-SOP]`
- `07.5 ActionVerificationAndSafetyGuardrailGate` `[Plane B/C | Event | ≤30 ms | Deadline-Target | CPU | Blocks step on conflict, aliasing, or lockout]`

### `08` — Information & Knowledge System *(Owns Manuals, SOPs, Asset Records & Markups)*
- `08.1 DocumentAndSchematicIngestionPipeline` `[Plane C | Batch/Async | Async | Best-Effort | CPU | Rejects unstamped/unhashed documents]`
- `08.2 SpatialMarkupAndAnnotationBinder` `[Plane B/C | Event | ≤50 ms | Best-Effort | CPU | Stores anchor_id ref (pose owned by 03/04)]`
- `08.3 HybridSemanticAndGraphRetriever` `[Plane C | Event | ≤250 ms | Best-Effort | CPU/NPU | Falls back to exact asset_id/tag index]`
- `08.4 VersionedKnowledgeAndMediaVault` `[Plane C | Event | ≤50 ms | Deadline-Target | CPU | Blocks tolerances on serial/rev mismatch]`
- `08.5 MediaCaptureAndFieldReportGenerator` `[Plane C | Event | ≤500 ms | Best-Effort | CPU | Queues redacted report in 09.1 offline]`

### `09` — Platform Services
- `09.1 LocalFirstEncryptedStorageService` `[Plane C | Event | ≤20 ms WAL | Deadline-Target | CPU/Flash | Dual-slot checksummed rollback on power loss]`
- `09.2 SpatialSynchronizationAndConflictResolver` `[Plane C | Async | Async | Best-Effort | CPU/Net | Blocks safety conflicts (never auto-merges)]`
- `09.3 IdentityRoleAndSessionService` `[Plane B/C | Event | ≤50 ms | Best-Effort | CPU | Locks privileged actions if token expired]`
- `09.4 CapabilityBrokerAndServiceBus` `[Plane B/C | Continuous | ≤5 ms | Soft-Deadline | CPU | Drops lowest-priority Plane C telemetry first]`
- `09.5 PluginAndExtensionLifecycleHost` `[Plane C | Async | ≤500 ms | Best-Effort | CPU | Isolates SCADA/ERP connectors; tags UntrustedPlugin]`

### `10` — Device Abstraction Layer *(Above Base OS / Kernel; Below System Core)*
- `10.1 HeadsetSensorAcquisitionDriverHost` `[Plane A/B | 30–1000 Hz sampling | ≤1 ms | Deadline-Target | DMA/CPU | Reports sensor fault to System Core]`
- `10.2 BiometricAndInteractionHardwareBridge` `[Plane B | 60–120 Hz | ≤10 ms | Soft-Deadline | CPU | Publishes CapabilityProfile missing flags]`
- `10.3 DisplayAndOpticsController` `[Plane A | 90–120 Hz | ≤1 ms | Deadline-Target | Display/MCU | Hardware watchdog opens shutter (Inv. 1)]`
- `10.4 SpatialAudioOutputRouter` `[Plane B | 48 kHz | ≤15 ms | Soft-Deadline | DSP | Mutes spatial cues; keeps visual alerts]`
- `10.5 ComputeNeuralAndPowerGovernor` `[Plane A/B/C + System Core | 10 Hz | ≤20 ms | Soft-Deadline | PMU/CPU | Triggers brownout WAL flush & quality scale]`

### `11` — Security, Privacy & Safety *(Non-Bypassable Cross-Cutting Governance)*
- `11.1 RawSensorFeedIsolationGate` `[Governance | Inline | <0.5 ms | Hard Gate | Enclave | Severs DMA if unsigned reader requests]`
- `11.2 SpatialPrivacyZoneAndRedactionEnforcer` `[Governance | 30 Hz | ≤15 ms | Fail-Closed | NPU/Enclave | Drops frame if redactor unavailable]`
- `11.3 PermissionBoundaryAndConsentManager` `[Governance | Continuous | <1 ms | Hard Gate | Hardware | Cuts sensor rail on privacy LED parity fault]`
- `11.4 PhysicalSafetyAndLockoutMonitor` `[Governance | Inline | <1 ms | Hard Gate | CPU | Blocks step on conflict, aliasing, or lockout]`
- `11.5 TamperEvidentAuditAndComplianceLogger` `[Governance | Event | ≤30 ms | Durable | CPU/Flash | Reserves ring buffer; never drops audit]`

### `12` — Developer Ecosystem
- `12.1 SpatialOSSDKAndInterfaceContracts` · `12.2 HeadsetSimulatorAndSyntheticWorldHarness` · `12.3 SpatialAssetAndSchematicAuthoringToolchain` · `12.4 DiagnosticProfilerAndTelemetryInspector` · `12.5 AppPackagingCertificationAndPluginRegistry`

---

## 5. Industrial Equipment Inspection & Guided Repair Integration *(Revision 2.1)*

To support real-world industrial machinery, pipe manifolds, and orbital station racks safely, Revision 2.1 enforces four mandatory industrial controls:
1. **Asset Registry & Procedure Revision Gating (`08.4` + `06.5`)**: Operator identifies the physical asset via stamped serial/tag verification against `08` Asset Registry (`asset_id`, `model`, `revision`). If the approved SOP is **outdated, superseded, or unavailable**, SpatialOS **blocks presenting it as current and approved**.
2. **Read-Only PLC / SCADA Telemetry & Freshness Fallback (`09.5` → `07.1`)**: Initial prototype access to PLC/SCADA/IIoT is strictly **read-only** (any machine actuation requires an external, independently engineered industrial safety PLC). Every ingested value carries `timestamp_ns` and `Quality` (`Good`, `Stale`, `Unavailable`). When telemetry is stale, missing, or air-gapped, `07.4` explicitly flags the gap and requests **manual gauge/instrument measurement**—never inferring internal temperature or pressure from 3D geometry.
3. **Approved SOP vs. AI Suggestion Separation (`07.4` + `01.3`)**: Manufacturer-approved SOP steps (`08.4` `VerifiedManual`) display with authoritative badges, whereas `07.3` AI recommendations/explanations render visibly distinct as **`AI Suggestion — Cannot Certify Safety; Verify Against Approved SOP`**.
4. **Independent Physical Isolation & Diagnostic Evidence (`11.4` + `08.5`)**: Operator and industrial lockout/tagout controls independently verify energy/fluid isolation (WAL confirms digital log integrity only, never physical isolation). Verified measurements and post-redaction visual evidence archive into `08.5` and `11.5`.

---

## 6. Module Dependency Architecture & Circular Dependency Elimination (Output 4)

SpatialOS enforces a **strict acyclic dependency DAG** across execution planes:
- **Critical Non-AI Path (Plane A)**: `10.1` → `11.1` → `03.1`/`03.2` → `05.1`/`05.2` → `10.3`. **Zero dependencies on `07` AI, `08` Info, or `09.2` Sync.**
- **Shared Services**: `System Core`, `09.4 CapabilityBrokerAndServiceBus`, `03.2 CoordinateFrameHierarchyManager`, and `11` Governance serve multiple subsystems without upward back-edges.
- **Circular Dependency Elimination**: Previously, `04` World Model and `08` Information System risked cyclic references (twins referencing manuals while manuals referenced anchors). SpatialOS eliminates this cycle by making `03` the sole owner of `anchor_id` poses, `04` the sole owner of spatial geometry/topology, and `08` the sole owner of manuals/assets, communicating strictly via immutable IDs over `09.4`. Similarly, `06.5 OCR` never calls `07` directly; it emits `UntrustedEnvironmentalText` through `11.2` quarantine.

```mermaid
flowchart BT
    HW["Headset Hardware + Inherited Base OS / Kernel"] --> DAL["10. DAL (CapabilityProfile & Device Contracts)"]
    DAL --> SC["System Core & Resource Management"]
    SC --> P09["09. Platform Services (WAL, Bus, Identity, Plugins)"]

    DAL -->|"Plane A SPSC Ring"| R03["03. Spatial Runtime (VIO, 5-Level Frames, Anchors)"]
    R03 -->|"Predicted Pose (Plane A)"| R05["05. Rendering Engine (Stereo Scanout & Reprojection)"]
    R05 -->|"Frames + Watchdog"| DAL

    DAL -->|"Plane B Enclave"| P06["06. Perception Engine (5 Split Services)"]
    P06 -->|"Plane A/B Occlusion Snapshot"| R05
    P06 -->|"Scene/Part Poses"| W04["04. World Model (Spatial Truth & Topology)"]
    R03 -->|"anchor_id"| W04

    W04 -->|"Entity & Topology Refs"| AI07["07. AI Context Engine (Async Plane C)"]
    I08["08. Information Vault & Asset Registry"] -->|"Approved SOPs & Revisions"| AI07
    P09 -->|"09.5 SCADA/PLC Telemetry"| AI07
    AI07 -->|"Gated Guidance & AI Suggestions"| A02["02. App & Interaction Framework"]
    A02 --> E01["01. SpatialOS Experience Layer"]
    E01 -->|"Plane A/B Layout"| R05

    G11["11. Security, Privacy & Safety (Cross-Cutting)"] -.->|"Enclave & Blocking Gates"| DAL
    G11 -.->|"OCR Quarantine & Redaction"| P06
    G11 -.->|"Conflict & Lockout Block"| AI07
    G11 -.->|"VR/Dimming Interlock"| R05
```

---

## 7. Repository-Inspected Implementation Status (Runtime Benchmarking Pending Where Noted)

> *Note: Status classifications below are established from static source-code and build inspection in [`SpatialOS_Architecture_Audit_Report.md`](./SpatialOS_Architecture_Audit_Report.md). End-to-end dedicated-headset runtime benchmarking remains pending.*

| Subsystem | Repository-Inspected Status | Inspected Basis & Verification Gap |
| :--- | :--- | :--- |
| **01. Experience Layer** | `PARTIALLY IMPLEMENTED` / `DESIGNED` | Android landscape dock in `app/MainActivity.kt`; 3D shell `DESIGNED`. |
| **02. App & Interaction** | `IMPLEMENTED` (Input/Menu) / `PROPOSED` (Sandbox) | `engine/interaction/` raycast & gestures work; multi-app sandbox `PROPOSED`. |
| **03. Spatial Runtime** | `PARTIALLY IMPLEMENTED` / `DESIGNED` | `ArTrackingEngine.kt` (ARCore `EXTERNAL DEPENDENCY`); 5-level math `DESIGNED`. |
| **04. World Model** | `PARTIALLY IMPLEMENTED` / `PROPOSED` | `engine/scenegraph/` in-memory tree; persistent spatial DB `PROPOSED`. |
| **05. Rendering Engine** | `IMPLEMENTED` (Mobile PBR) / `PROTOTYPE` (Stereo) | `engine/renderer/` (SceneView/Filament); `CardboardXR.Stereo` prototype. |
| **06. Perception Engine** | `PARTIALLY IMPLEMENTED` / `PROTOTYPE` | MediaPipe `HandTrackingPipeline.kt` live; `MonocularDepthEstimator` & `SelfieSegmentor` are stubs. |
| **07. AI Context Engine** | `PROTOTYPE` / `PROPOSED` | Static 6-step `DisassemblyWorkflow.kt`; live LLM/VLM & safety gate `PROPOSED`. |
| **08. Information System** | `PARTIALLY IMPLEMENTED` / `PROPOSED` | Local `.glb` SAF picker; SOP/P&ID vault & asset registry `PROPOSED`. |
| **09. Platform Services** | `PROTOTYPE` / `PROPOSED` | `EngineLogger` works; `PoseSyncClient.kt` is a socket stub; WAL & non-LWW sync `PROPOSED`. |
| **10. DAL** | `PARTIALLY IMPLEMENTED` / `PROTOTYPE` | `DeviceCapabilityChecker.kt` works; `OpenXrSession.kt` lacks JNI; `CapabilityProfile` `DESIGNED`. |
| **11. Security & Safety** | `PARTIALLY IMPLEMENTED` / `DESIGNED` | Android camera permission only; enclaves, redaction, conflict blocking `DESIGNED`. |
| **12. Developer Ecosystem** | `PARTIALLY IMPLEMENTED` / `PROPOSED` | `engine/core/contracts/` & `SpatialOsBridge.cs`; SDK, 6DoF sim & cert `PROPOSED`. |

---

## 8. Seven-Phase Implementation Roadmap (Output 8)

| Phase | Title | Prerequisites | Key Deliverables | Dependencies | Measurable Acceptance Tests |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Phase 1** | **Working Platform Foundation** | Host OS (`Android/Linux`) + `10.1`/`10.5` | `System Core` resource budgets, `10 DAL` `CapabilityProfile`, `09.4` QoS bus, `09.1` dual-slot WAL | Base OS Kernel, Vendor Drivers | Cold boot < 5 s; `CapabilityProfile` enumerates missing optional sensors cleanly; WAL survives forced power-loss without corruption. |
| **Phase 2** | **Spatial Runtime & Rendering** | Phase 1 | `03.1` VIO + `03.2` 5-level transforms, `05.1` stereo scanout & reprojection, `10.3` fail-open watchdog | `10.1`, `10.3`, `System Core` | End-to-end MTP latency target < 16 ms on target XR hardware; zero visual snap on loop closure; watchdog opens shutter < 1 frame on stall. |
| **Phase 3** | **Perception & Interaction** | Phase 2 | Split `06.1`–`06.5` services (real depth/occlusion + hand/gaze), `02.2` multimodal fusion, `01` spatial shell | `03`, `05`, `11.1` enclave | Dynamic hand occlusion error < 10 mm; gaze+pinch selection accuracy > 95%; Plane A MTP unaffected during `06` load. |
| **Phase 4** | **World Model & Persistence** | Phase 2 & 3 | `04` persistent entity graph, multi-LOD world mesh paging, `03.3` persistent anchors, `09.2` offline sync | `03`, `06`, `09.1` | Anchor relocalization < 2 s with < 15 mm drift; two headsets align to shared `FacilityWorldFrame` within 20 mm. |
| **Phase 5** | **AI & Knowledge Integration** | Phase 4 | `08` SOP/P&ID vault + Asset Registry, `07` trust-partitioned planner, `09.5` optional SCADA/PLC connector | `04`, `08`, `09`, `11.2` | 100% separation of `Approved SOP` vs. `AI Suggestion` badges; OCR prompt-injection quarantined (`0%` planner hijack); offline NPU fallback works air-gapped. |
| **Phase 6** | **Security, Safety & Optimization** | Phase 3–5 | `11.1`–`11.5` hardware enclaves, privacy-LED loopback, safety conflict blocking, `05.5` thermal scaling | `System Core`, `10`, `01`–`09` | Privacy LED disconnect cuts sensor rail < 5 ms; conflicting SOP revisions block step 100% of runs; 60-min thermal soak without Plane A frame drops. |
| **Phase 7** | **Developer Ecosystem & Expansion** | Phase 6 | `12.1` public SDK, `12.2` 6DoF synthetic simulator, `12.5` app certification, multi-headset DAL ports | All subsystems (`01`–`11`) | Third-party sample app & SCADA connector pass automated `12.5` certification and run unmodified across 2+ headset profiles. |
