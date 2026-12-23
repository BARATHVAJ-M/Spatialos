# SpatialOS: A Proposed Modular Operating System Architecture for Spatial Computing and Mixed-Reality Applications

**[Author Name(s) — Replace with Submitting Authors]**  
*[Department / Affiliation / Organization]*  
*Contact: [author@domain.edu] · Target Platform: Head-Worn XR Computing Goggles (Android/AOSP-Initial → Dedicated XR Host OS) · Revision 2.1 (Frozen Architecture)*

---

## Abstract

General-purpose mobile and desktop operating systems organize computation around isolated 2D windows, best-effort thread schedulers, and hardware-specific APIs that are poorly suited to sustained, safety-critical spatial computing on head-worn Extended Reality (XR) headsets. Meanwhile, current monolithic XR applications repeatedly re-implement camera pipelines, visual-inertial tracking, 3D scene rendering, and ad-hoc AI assistants without shared metric world persistence or deterministic physical safety guarantees. To address this gap, we present **SpatialOS**, a proposed modular operating system architecture unified across 12 functional subsystems, an explicit **System Core and Resource Management** layer, and a capability-driven **Device Abstraction Layer (DAL)** sitting above an inherited Linux/Android host foundation. SpatialOS decouples asynchronous AI reasoning and knowledge retrieval (`Plane C`) from near-real-time perception (`Plane B`) and deadline-targeted pose prediction and stereoscopic scanout (`Plane A`), while formalizing a five-level right-handed metric coordinate transformation chain and a four-tier memory hierarchy with strict provenance promotion rules. We validate the architecture through an industrial equipment inspection and guided repair workflow integrating read-only SCADA/PLC telemetry, authoritative procedure revision checks, non-overridable safety conflict blocking, and independent physical energy-isolation verification, alongside a transparent static audit of our preliminary Android/Kotlin and Unity prototypes.

**Index Terms—** *Spatial Computing, Extended Reality Operating System, Visual-Inertial Odometry, Hardware Abstraction Layer, Multi-Tier Spatial Memory, Contextual AI Safety, Industrial Mixed Reality.*

---

## I. Introduction, Related Work, Research Gap & Design Requirements

### A. Context & Motivation
Spatial computing merges real-world environmental sensing, physically grounded 3D graphics across the Reality-Virtuality Continuum [1], and contextual artificial intelligence within head-worn computing devices. Across industrial maintenance, pipe-manifold diagnostics, electrical switchgear servicing, aerospace assembly, and multi-user engineering design, operators require hands-free, metric-aligned spatial overlays anchored to real physical machinery rather than flat 2D documentation viewers. Rather than building isolated applications for each domain—one standalone AR viewer for industrial maintenance, another for training, and another for digital-twin inspection—SpatialOS proposes a common, extensible platform architecture upon which domain applications and enterprise connectors execute using shared spatial, rendering, memory, and safety primitives.

### B. Related Work & Comparative Prior Art
Contemporary spatial software ecosystems generally fall into three architectural categories:
1. **Standardized Low-Level XR & Scene Interchange Interfaces:** Specifications such as **Khronos OpenXR 1.1** [2] and **W3C WebXR** [3] standardize portable frame submission and tracking queries between applications and vendor runtimes, while **Alliance for OpenUSD (AOUSD) Core Specification 1.0** [4] standardizes layered 3D scene composition and interchange. However, OpenXR is a runtime interface—not an OS resource manager or contextual AI substrate—and OpenUSD is a scene interchange schema rather than a live security-governed facility world database.
2. **Visual-Inertial SLAM & On-Device Perception Libraries:** Academic and open-source frameworks such as **VINS-Mono** [5] and **ORB-SLAM3** [6] achieve tightly coupled visual-inertial odometry, multi-map atlas management, and loop closure, while neural pipelines like **MediaPipe Hands** [7] extract 21 3D hand landmarks on commodity mobile compute. Yet these algorithms remain isolated perception libraries unless embedded within an isolated execution-plane OS scheduler with formal drift slew compensation and hardware-enforced sensor enclaves.
3. **Proprietary Headset OSes & Monolithic Mobile AR Apps:** Proprietary spatial operating systems tightly bind display compositing and gesture shells to vendor-specific silicon, limiting open third-party safety verification or air-gapped industrial SCADA integration. Conversely, mobile toolkits built over Android ARCore and Filament (including our preliminary prototype repository) inherit general-purpose OS thread scheduling and lack hardware-independent optical safety watchdogs.

### C. Research Gap & Design Requirements
Synthesis of prior systems reveals four architectural gaps:
- **G1 (Unbounded AI vs. Scanout Interference):** Heavy retrieval-augmented generation (RAG) [8] or vision-language inference cannot run inside the same scheduling domain as head tracking without risking frame drops and simulator sickness.
- **G2 (Unformalized Coordinate & Data Ownership):** Mixing volatile camera detections with persistent CAD digital twins causes stale geometry, circular database dependencies, or abrupt visual overlay jumps on loop closure.
- **G3 (Unsafe AI & Indirect Prompt Injection in Physical Workspaces):** As demonstrated by Greshake et al. [9], external text ingested by LLM-integrated systems can hijack agent planners; in an XR maintenance headset, adversarial or misread nameplate strings, perceptual aliasing across identical valves, or conflicting maintenance procedures pose direct physical hazards [10].
- **G4 (Missing OS Resource Foundation & Hardware Portability):** Assuming identical sensors (depth cameras, eye trackers, optical shutters) across all XR headsets prevents portability.

Accordingly, SpatialOS establishes five non-negotiable architectural requirements: **(R1)** strict isolation between scanout paths and AI/storage queues; **(R2)** formally defined metric transforms with uncertainty tracking; **(R3)** explicit hardware capability discovery; **(R4)** non-bypassable hardware sensor enclaves and blocking safety gates; and **(R5)** honest incremental deployability starting above Android/AOSP (`app/` + `engine/`) while targeting dedicated XR silicon.

---

## II. Theoretical Foundations: Timing Model, Execution Planes & Coordinate Math

### A. Execution Planes & Six Independent Timing Metrics
A common pitfall in XR system specifications is conflating sensor sampling rates, display refresh intervals (e.g., 11.11 ms at 90 Hz), and total end-to-end Motion-to-Photon (MTP) latency, or promising hard real-time guarantees on general-purpose mobile OSes. SpatialOS **independently specifies six timing metrics**:
1. **IMU Sampling Rate (`400–1000 Hz`):** High-rate inertial hardware acquisition.
2. **Camera Frame Rate (`30–120 Hz`):** World-tracking and pass-through optical frame capture.
3. **Pose-Estimation Rate (`30–90 Hz`):** Visual-inertial state optimization updates fusing camera keyframes and integrated IMU deltas.
4. **Pose-Prediction Rate (`90–240 Hz`):** Short-horizon IMU state extrapolation supplying late-stage scanout poses.
5. **Rendering Rate (`72–120 Hz`):** Stereoscopic virtual + pass-through composition frame rate, dynamically scaled under thermal pressure.
6. **Display Refresh Rate (`72–120 Hz`):** Physical panel vsync emission cadence (`11.11 ms` period at `90 Hz`).

End-to-End MTP measures the total path from physical head motion through sensor sampling, monotonic hardware timestamping, pose estimation/prediction, stereo rendering/reprojection, display submission, and optical pixel response [12]. SpatialOS adopts **`< 11–16 ms`** strictly as a **target design budget for dedicated XR headset silicon—not a demonstrated runtime benchmark**—while explicitly classifying general-purpose mobile/Android platforms as best-effort latency environments.

| Plane | Operational Scope | Timing & Scheduling Semantics | Transport Mechanism | Forbidden Operations |
| :--- | :--- | :--- | :--- | :--- |
| **Plane A** | Pose integration/prediction (`03`), stereo reprojection/scanout (`05`), display & shutter watchdog (`10`) | **Deadline-Target** on dedicated XR cores; `< 11–16 ms` MTP design budget | Lock-free SPSC shared-memory ring buffers; pinned priority threads | Heap allocation, disk/flash I/O, sockets, LLM inference, GC |
| **Plane A/B** | Immutable occlusion masks (`06`→`05`), slew-filtered anchor deltas (`03`→`05`), UI layout matrices (`01`→`05`) | `1–5 ms` snapshot handoff window | Lock-free double/triple atomic buffer swap | Blocking mutexes or unbounded queues |
| **Plane B (Fast)** | Low-latency hand tracking (`06.4`), dynamic foreground depth (`06.1`), multimodal fusion (`02.2`) | **Soft-Deadline Reactive** (`≤ 16–33 ms` target) | Priority QoS broker bus (`09.4`) | Blocking network requests, unredacted raw export |
| **Plane B (Async)** | Dense scene reconstruction (`06.2`), 6DoF sub-part alignment (`06.3`), OCR/gauge reading (`06.5`), graph updates (`04`) | **Decoupled Async Best-Effort** (`2–30 Hz` bounded shedding) | Asynchronous priority lanes with frame dropping | Stalling Plane A or Fast Plane B |
| **Plane C** | AI context & planning (`07`), SOP/P&ID RAG (`08`), WAL & dual-slot storage (`09.1`), read-only SCADA (`09.5`) | `50 ms+` *(illustrative async category, not a bounded SLA)* | Cancellable worker pools with backpressure | Direct scanout blocking or hardware register access |
| **Governance** | Enclave feed isolation (`11.1`), privacy redaction (`11.2`), safety blocking (`11.4`), hash-chained audit (`11.5`) | Inline hardware/policy gates + durable async audit | Enclave DMA gates & deterministic interlocks | Any plugin or AI bypass |

*TABLE I. SpatialOS Execution Planes, Transport Mechanisms, and Target Latency Budgets.*

### B. Canonical Five-Level Spatial Coordinate Chain
All SpatialOS transforms follow a **Right-Handed Metric Coordinate Convention** (`+X` Right, `+Y` Up, `-Z` Forward, units in **meters**), parameterized as rigid transformations in $SE(3)$ with unit quaternion orientations ($SO(3)$) synchronized to monotonic nanosecond hardware timestamps from `10.1`. Using standard **column-vector convention**, where ${}^{A}\mathbf{T}_{B} \in SE(3)$ maps coordinates from right-hand frame $B$ into left-hand frame $A$ ($\mathbf{p}^{A} = {}^{A}\mathbf{T}_{B}\,\mathbf{p}^{B}$):

$${}^{W}\mathbf{T}_{S}(t) = {}^{W}\mathbf{T}_{A} \cdot {}^{A}\mathbf{T}_{L}(t) \cdot {}^{L}\mathbf{T}_{B}(t) \cdot {}^{B}\mathbf{T}_{S}$$

1. **Level 0 — Sensor Frame ($S$, `${}^{B}\mathbf{T}_{S}`):** Factory-calibrated rigid extrinsics from each physical sensor to the head body origin.
2. **Level 1 — Headset Body Frame ($B$, `${}^{L}\mathbf{T}_{B}(t)$`):** Midpoint between optical exit pupils; carries propagated `6×6` pose covariance $\Sigma(t)$ updated at Plane A VIO rates.
3. **Level 2 — Local Odometry Frame ($L$, `${}^{A}\mathbf{T}_{L}(t)$`):** Session-startup gravity-aligned origin. `05` executes stereo rendering exclusively inside $L$ so display scanout never exhibits discontinuous visual jumps.
4. **Level 3 — Persistent Anchor Frame ($A$, `${}^{W}\mathbf{T}_{A}`):** Durable equipment or room landmark datum persisted across sessions. Loop-closure corrections inject into ${}^{A}\mathbf{T}_{L}(t)$ via **slew-rate-limited filtering** (`03.5`).
5. **Level 4 — Facility World Frame ($W$):** Shared plant, building, or station coordinate frame for multi-headset agreement (`04.5`).

**Tracking Loss & Relocalization:** Upon entering `TrackingLost`, VIO marks ${}^{L}\mathbf{T}_{B}(t)$ invalid, `03.5` freezes anchored objects at last known transforms, **Safety Invariant 1** opens optical pass-through/dimming hardware, and **Safety Invariant 2** suppresses precision 3D repair vectors until relocalization reduces covariance $\Sigma(t)$ within calibrated statistical gating bounds. Multi-headset shared alignment resolves ${}^{W}\mathbf{T}_{A}$ by registering local visual-inertial anchor descriptors against the facility anchor index (`04.5`).

### C. Core Spatial Data Primitives
Every application and engine subsystem interacts through five immutable core primitives governed by single-owner boundaries (`TABLE II`):

| Primitive | Authoritative Owner | Schema Keys & Invariants |
| :--- | :--- | :--- |
| **World** | `04. World Model` | `world_id`, Facility World Frame $W$ origin, privacy geofence polygons, multi-LOD spatial tiles |
| **Spatial Entity** | `04. World Model` (Geometry/Topology) + `08` (Asset Metadata) | `entity_id`, `anchor_id` ref, CAD hierarchy ref, `asset_id` external key (never duplicates SOP text) |
| **Persistent Anchor** | `03. Spatial Runtime` | `anchor_id`, `${}^{W}\mathbf{T}_{A}`, `6×6` covariance $\Sigma$, relocalization feature descriptor |
| **Causal Relationship** | `04.4 Topology Engine` | Typed directed edges: `contains`, `connected_to`, `feeds_fluid_to`, `electrically_isolates`, `obstructs_access_to`, `annotated_by` |
| **Live Context** | `07.1 Context Assembler` | User role, active `entity_id`, `timestamp_ns`, trusted SOP baseline ID, redacted gaze target, `UntrustedEnvironmentalText` payload |

*TABLE II. Canonical SpatialOS Spatial Primitives and Authoritative Boundaries.*

---

## III. System Architecture, Resource Core & Hardware Abstraction

### A. Full-Stack OS Layering & Four-Layer Foundation Boundary
As shown in **Fig. 1**, SpatialOS preserves its canonical **12-subsystem architecture (`01`–`12`)** while resolving OS-foundation gaps by defining a clean four-layer foundation boundary at the base of the stack (`TABLE III`):

![Fig. 1. Layered Operating System Architecture of SpatialOS (Revision 2.1)](./diagrams/Fig_01_SpatialOS_Layered_OS_Architecture_IEEE_BW.svg)
*Fig. 1. Layered Operating System Architecture of SpatialOS (Revision 2.1), illustrating ecosystem applications and connectors above the 12 core subsystems, explicit System Core resource policies, DAL capability contracts, and the inherited Android/Linux host foundation.*

- **Deployment Strategy:** SpatialOS is initially implemented as an **Android/AOSP-compatible platform layer** (consistent with our audited Kotlin/ARCore/Filament `app/` + `engine/` and Unity `CardboardXR/` prototypes), allowing rapid iteration over commodity vendor kernels and GPU drivers while encapsulating OS resource policies inside **System Core** for future transition onto dedicated XR host firmware.

| Layer / Subsystem | Authoritative Scope & Ownership Boundary | Key Canonical Components |
| :--- | :--- | :--- |
| **Ecosystem Apps & Connectors** | Domain applications (`02` sandbox) and enterprise ERP/SCADA/PLM plugins (`09.5`) | Workspaces, Industrial Repair, CAD Training, Read-Only SCADA Bridges |
| **01. SpatialOS Experience Layer** | Spatial home, AR/MR/VR continuum arbitration, 2D/3D clutter budget, alerts | `01.1` ShellCompositor, `01.2` WorkspaceMgr, `01.3` AdaptiveModality, `01.4` AlertRouter, `01.5` ProfileCoord |
| **02. App & Interaction Framework** | Sandboxed app lifecycle, multimodal fusion, spatial UI toolkit, ergonomics | `02.1` AppLifecycle, `02.2` InputFusion, `02.3` SpatialUIKit, `02.4` Ergonomics, `02.5` IntentBroker |
| **03. Spatial Runtime** | Plane A VIO pose, 5-level transforms, persistent anchors, physics hit-tests, slew | `03.1` Odometry, `03.2` FrameHierarchy, `03.3` AnchorSvc, `03.4` HitTest, `03.5` DriftCompensator |
| **04. World Model** | **Authoritative owner** of spatial entity graph, LOD meshes, CAD twins, topology | `04.1` EntityGraph, `04.2` MeshStore, `04.3` TwinRegistry, `04.4` TopologyEngine, `04.5` WorldDiffSync |
| **05. Rendering Engine** | Stereoscopic scanout, pass-through/dimming blend, physical occlusion, thermal scale | `05.1` StereoScheduler, `05.2` PassThroughComp, `05.3` OcclusionSolver, `05.4` Vector3DRender, `05.5` QualityScaler |
| **06. Perception Engine** | **Split into 5 internal services**: depth, meshing, 6DoF part pose, hand/gaze, OCR | `06.1` DepthProc, `06.2` SceneMesh, `06.3` Object/PartPose, `06.4` Gaze/Hand, `06.5` OCR/GaugeReader |
| **07. AI Context Engine** | Trust-partitioned context, multi-tier memory, pluggable NPU/edge repair planner | `07.1` ContextAssembler, `07.2` MemoryOrch, `07.3` PlannerCore, `07.4` RepairAgent, `07.5` SafetyGate |
| **08. Information & Knowledge** | **Authoritative owner** of Asset Registry, SOPs, P&IDs, markups, field reports | `08.1` DocIngestion, `08.2` MarkupBinder, `08.3` HybridRetriever, `08.4` VersionedVault, `08.5` ReportGen |
| **09. Platform Services** | Encrypted persistence, synchronization, role identity, QoS bus, plugin sandbox | `09.1` EncryptedStore (WAL+DualSlot), `09.2` SyncResolver, `09.3` IdentitySvc, `09.4` QoS Bus, `09.5` PluginHost |
| **System Core & Resource Mgmt** | Scheduling policies, memory pressure eviction, CPU/GPU/NPU budgets, thermal, recovery, OTA | Foreground XR priority, Plane A core pinning, background app suspension, watchdog supervision |
| **10. Device Abstraction (DAL)** | Hardware capability discovery (`CapabilityProfile`) and standardized device contracts | `10.1` SensorHost, `10.2` BiometricBridge, `10.3` Display/Optics, `10.4` SpatialAudio, `10.5` ComputePowerGov |
| **Base OS Foundation** | **Inherited external OS/silicon layers** | Android/AOSP or Linux/RTOS kernel, MMU, vendor GPU/NPU/camera drivers, firmware, power rails |
| **11. Security, Privacy & Safety** | **Non-bypassable cross-cutting governance** | `11.1` EnclaveGate, `11.2` Redaction, `11.3` PrivacyLED Loop, `11.4` Conflict/SafetyMon, `11.5` AuditLog |
| **12. Developer Ecosystem** | SDK contracts, 6DoF fault simulator, CAD toolchain, enclave-safe profiler, certifier | `12.1` SDK, `12.2` Simulator, `12.3` AssetToolchain, `12.4` Profiler, `12.5` AppCertRegistry |

*TABLE III. Canonical 12-Subsystem, System Core, and Inherited Base OS Ownership Matrix.*

### B. Device Abstraction Layer (`10 DAL`) & Hardware Capability Profiles
Because SpatialOS targets heterogeneous XR hardware (from optical see-through glasses to multi-camera video-pass-through headsets), `10 DAL` never assumes every headset possesses active depth, eye tracking, an NPU, or controllable dimming optics. Instead, `10.1`–`10.5` expose a runtime **`CapabilityProfile`** (`TABLE IV`) queried during System Core boot:

| Generic Hardware Class | Requirement Tier | Standardized `10 DAL` Interface Contract | Architectural Fallback if Absent |
| :--- | :--- | :--- | :--- |
| Inertial Measurement Unit (IMU) | **Required** | Monotonic ns-stamped 3-axis accel/gyro + temperature bias | Mandatory for 3DoF/6DoF tracking |
| World-Tracking Camera(s) | **Required** | Synchronized image buffers, intrinsics/extrinsics, exposure ns | Mandatory for 6DoF VIO |
| Optical Display Assembly | **Required** | Refresh rate, vsync timestamps, stereo projection & submission | Mandatory for photon output |
| Compute, Power & Thermal Unit | **Required** | Core masks, thermal zone telemetry, brownout pre-warning | Coordinated by System Core |
| Pass-Through Imaging Camera | **Optional** | Rectified stereo RGB buffers + gain/exposure metadata | Optical see-through AR or opaque VR |
| Active Depth Sensor | **Optional** | Metric depth map + per-pixel validity/confidence mask | Monocular/stereo neural estimation (`06.1`) with elevated $\Sigma$ |
| Eye-Gaze & Hand Optical Sensors | **Optional** | 3D gaze vector (`B`), 26-joint skeleton, pinch confidence | Head-forward reticle + voice/haptic confirmation (`02.2`) |
| Optical Dimming Shutter & NPU | **Optional** | Attenuation alpha (`0.0–1.0`) + **hardwired fail-open watchdog**; NPU queue | Software vignette (`05.2`); CPU/GPU or authorized edge planner |

*TABLE IV. Generic Headset Hardware Lexicon, Required vs. Optional `CapabilityProfile`, and Degraded Fallbacks.*

---

## IV. Core Subsystem Design & Internal Mechanics (`01`–`12` + `System Core`)

1. **System Core & Resource Management:** Cooperates directly with the underlying Linux/Android kernel scheduler rather than bypassing it. Pins Plane A VIO and scanout threads to isolated high-priority CPU cores; allocates bounded GPU frame-time budgets to `05`; triggers controlled memory eviction across `04` distant LOD tiles and `07` episodic buffers under memory pressure; suspends background 2D apps without terminating critical `10`/`11` daemons; scales rendering foveation and `06` neural duty cycles ahead of thermal throttling; and oversees atomic A/B OTA updates and compositor crash watchdogs.
2. **Experience (`01`) & App/Interaction Framework (`02`):** `01.1`–`01.5` arbitrate continuum transitions between transparent AR, pass-through MR, and dimmed VR under clutter budgets and peripheral notification rules (`01.4`), visibly distinguishing authoritative SOP overlays from AI badges (`01.3`). `02.1`–`02.5` sandbox third-party processes, fuse gaze, pinch gestures, enclaved voice, and haptic confirmations over a temporal window (`02.2`), enforce vergence-accommodation ergonomic comfort (`0.6–3.0 m` panel bounds in `02.4`), and broker typed cross-app intents (`02.5`).
3. **Spatial Runtime (`03`) & World Model (`04`):** `03.1`–`03.5` own instantaneous pose estimation, coordinate chain composition, physics hit-testing, and slew-filtered relocalization. `04.1`–`04.5` exclusively own spatial geometry, multi-LOD reconstructed facility meshes, aligned CAD twin hierarchies (`04.3`), and causal physical relationships (`feeds_fluid_to`, `electrically_isolates`, `obstructs_access_to`). Neither stores duplicated manuals or live PLC values (`08` and external SCADA retain ownership).
4. **Rendering (`05`) & Perception Engine (`06` Split):** `05.1`–`05.5` guarantee deterministic stereo reprojection, real-world hand/pipe occlusion masks (`05.3`), crisp direct-evaluated vector panels (`05.4`), and thermal quality adaptation (`05.5`). To prevent scheduling contention and conflated responsibilities, `06` is explicitly split internally into **five independent services**: `06.1` Sensor & Depth Conditioning, `06.2` Scene Reconstruction & Plane Meshing, `06.3` Object Detection & 6DoF Sub-Part Pose Estimation, `06.4` Fast-Path Hand & Gaze Tracking, and `06.5` On-Demand OCR & Visual Gauge Extraction—with all untrusted string security quarantine isolated strictly in `11`.
5. **AI Context (`07`) & Information System (`08`):** `08.1`–`08.5` authoritatively own asset model/serial registries, versioned P&IDs/SOPs (`Active`, `Deprecated`, `SafetySuperseded`), spatial markups pinned via `anchor_id`, hybrid vector+graph retrieval, and post-redaction inspection reports. `07.1`–`07.5` assemble trust-partitioned multimodal packets (`VerifiedManual` segregated from `UntrustedEnvironmentalText`), orchestrate pluggable local NPU or authorized edge planners (`07.3`), and pass every candidate repair output through `07.5` and `11.4` gating.
6. **Platform (`09`), Governance (`11`) & Ecosystem (`12`):** `09.1`–`09.5` implement hardware-backed encrypted persistence (`WAL` + `Dual-Slot`), vector-clock offline sync (`Online` / `Degraded` / `Air-Gapped`), role session tokens, the priority QoS bus (`09.4`), and plugin sandboxing (`09.5`). `11.1`–`11.5` enforce hardware DMA enclaves, electrical privacy-LED parity cuts, fail-closed 3D redaction, safety-conflict blocking, and hash-chained compliance logs. `12.1`–`12.5` expose versioned SDKs, deterministic 6DoF fault injection simulation (`12.2`), metric CAD/P&ID normalization (`12.3`), enclave-safe telemetry (`12.4`), and automated certification (`12.5`).

---

## V. Runtime Pipelines, Acyclic Dependencies & Four-Tier Memory

### A. Hardware-to-Photon & Environment-to-XR Pipeline
**Fig. 2** details the cross-plane data flow isolating six independent frequencies (`IMU`, `Cam`, `Pose-Est`, `Pose-Predict`, `Render`, `Display`). `10.1` streams hardware-timestamped IMU and tracking camera buffers via lock-free SPSC rings through `11.1` enclaves directly to `03.1`/`03.2` and `05.1`/`05.2`, keeping Motion-to-Photon latency completely decoupled from `06.3`/`06.5` object/OCR processing and `07`/`08`/`09` Plane C cognition.

![Fig. 2. End-to-End Motion-to-Photon & Environment-to-XR Pipeline (Revision 2.1)](./diagrams/Fig_02_Hardware_to_Photon_Pipeline_IEEE_BW.svg)
*Fig. 2. Multi-plane Hardware-to-Photon and Environment-to-XR pipeline separating six timing frequencies, isolating Plane A scanout from split reactive/async Plane B tasks and illustrative best-effort Plane C AI processing.*

| Channel Path | Data Payload Contract | Transport Mechanism | Backpressure & Overload Policy |
| :--- | :--- | :--- | :--- |
| `10.1` → `03.1` → `05.1` | Timestamped IMU/Camera + Predicted ${}^{L}\mathbf{T}_{B}(t)$ + Stereo Frame | Lock-Free SPSC Ring (Plane A) | Overwrite oldest IMU/frame; zero blocking allocation |
| `06.1`/`06.2` → `05.3` | Metric foreground depth & hand/pipe occlusion buffer | Double-Buffered Atomic Snapshot (`Plane A/B`) | Reuse prior valid snapshot if Plane B misses frame |
| `06.4`/`02.2` → `01`/`07` | Fused `SpatialIntent` (`Select`, `Confirm`, `Abort`) | Priority Event Queue (`Plane B Fast`) | Never shed safety/abort events; throttle hover events |
| `06.5` → `11.2` → `07.1` | Redacted gauge values & `UntrustedEnvironmentalText` OCR | Bounded Policy Channel (`Plane C`) | Fail-closed drop if redaction unavailable |
| `09.5` SCADA → `07.1` | Read-only telemetry `(tag, value, timestamp_ns, Quality)` | Async Polled/Subscribed Bus (`Plane C`) | Mark `Stale`/`Unavailable` on timeout; prompt manual read |

*TABLE V. Cross-Subsystem Data Contracts, Transport Mechanisms, and Backpressure Policies.*

### B. Coordinate Math, Provenance Promotion & Four-Tier Memory
**Fig. 3** pairs the formal ${}^{W}\mathbf{T}_{S}(t)$ transformation chain with the **Four-Tier Memory Architecture** (`TABLE VI`). Crucially, SpatialOS enforces **controlled inter-tier provenance promotion**: volatile `Tier 1` detections (carrying `timestamp_ns`, `pose_covariance`, and `UntrustedEnvironmentalText` provenance) **cannot silently mutate permanent `Tier 2` facility world facts or `Tier 4` approved procedures** without statistical relocalization bounds and explicit `11`/supervisor verification.

![Fig. 3. Five-Level Coordinate Math, Data Ownership, Four-Tier Memory & Safety Blocking](./diagrams/Fig_03_Coordinate_Math_and_4Tier_Memory_IEEE_BW.svg)
*Fig. 3. Five-level right-handed metric coordinate transformation chain using column-vector notation ({}^{W}\mathbf{T}_{S}), paired with single-owner four-tier memory provenance rules, separated WAL and dual-slot atomic persistence, and deterministic safety conflict blocking.*

To survive sudden headset battery swaps and air-gapped field work without corrupting state (`TABLE VI`), `09.1` cleanly separates two persistence primitives: (1) an **Append-Only Transaction Write-Ahead Log (WAL)** recording an immutable audit sequence of verified steps, procedure IDs, and diagnostic readings, and (2) a **Dual-Slot Atomic Commit Buffer** alternating active checkpoint headers so partial flash writes roll back cleanly without restarting workflows at Step 1.

| Tier | Scope & Frame | Authoritative Owner | Provenance & Promotion Rule | Failure & Offline Recovery |
| :--- | :--- | :--- | :--- | :--- |
| **Tier 1** | Ephemeral gaze & observations ($L$) | `07.2` Bounded Buffer | Tagged w/ $\Sigma$, `timestamp_ns`, `UntrustedEnvText`; never auto-promoted | Purged immediately on restricted-zone exit |
| **Tier 2** | Semantic World Graph, CAD Twins & LOD ($A, W$) | `04` (`03` owns anchors) | `Candidate` detections require relocalization + approval before persistence | Local multi-LOD cache synced via vector-clock diffs |
| **Tier 3** | Active Inspection/Repair Step DAG | `07.2` + `09.1` + `11.4` | WAL logs sequence; Dual-Slot commits atomic cursor; **proves log integrity only** | Exact step resumption after power loss |
| **Tier 4** | Asset Registry, SOPs, P&IDs, Markups | `08.1`–`08.5` Vault | Cryptographic hash + baseline serial/revision match; conflicts **block execution** | Offline encrypted flash bundles |

*TABLE VI. Four-Tier Spatial Memory Provenance, Persistence, and Recovery Architecture.*

### C. Acyclic Dependency Architecture & Cycle Elimination
**Fig. 5** illustrates SpatialOS's strict acyclic dependency graph across layers. Potential circular dependencies—such as `04 World Model` digital twins referencing `08` repair manuals while `08` spatial annotations reference 3D coordinates—are broken cleanly by designating `03` as the sole owner of `anchor_id` transforms, `04` as the sole owner of geometry/topology, and `08` as the sole owner of documentation, linked exclusively via immutable IDs over `09.4`. Moreover, `06.5 OCR` has zero direct edge to `07` AI, routing through `11.2` sanitization.

![Fig. 5. Acyclic Dependency Architecture and Repository-Inspected Implementation Status](./diagrams/Fig_05_Dependency_DAG_and_Repo_Status_IEEE_BW.svg)
*Fig. 5. Acyclic module dependency graph isolating the real-time Plane A critical path from asynchronous AI reasoning, resolving World/Knowledge cycles via immutable identifiers, and annotating repository-inspected implementation status.*

---

## VI. Industrial Application Validation: Complex Equipment Inspection & Repair

To validate inter-subsystem cooperation under realistic physical constraints (machinery, fluid manifolds, switchgear, and orbital racks), **Fig. 4** traces a 13-step safety-gated maintenance workflow:

![Fig. 4. End-to-End Industrial Equipment Inspection and Guided Repair Sequence](./diagrams/Fig_04_Industrial_Inspection_Repair_Sequence_IEEE_BW.svg)
*Fig. 4. Cross-subsystem industrial equipment inspection and repair sequence enforcing read-only PLC/SCADA freshness checks, authoritative SOP revision blocking, visible separation of AI recommendations from approved procedures, and independent physical isolation verification.*

1. **Asset Identification & Quarantine (`Steps 1–3`):** Operator fixates on target manifold/engine; `06.3`/`06.5` extract 6DoF part pose, covariance $\Sigma$, and stamped serial text, wrapping scanned text in an `UntrustedEnvironmentalText` quarantine envelope inside `11.2`.
2. **Causal Topology & Authoritative SOP Verification (`Steps 4–5`):** `07.1` queries `04.4` (`feeds_fluid_to`, `electrically_isolates`) and `08.4` Asset Registry. If the manufacturer procedure is **outdated, `SafetySuperseded`, or unavailable**, SpatialOS refuses to present it as current/approved.
3. **Read-Only PLC/SCADA Telemetry & Freshness Fallback (`Step 6`):** Through `09.5`, prototype connectivity to plant PLC/SCADA/IIoT is strictly **read-only** (any machine actuation must originate from a separately engineered safety PLC compliant with IEC 61508 [10]). Each datum carries `timestamp_ns` and a `Good`/`Stale`/`Unavailable` flag; if missing or stale in air-gapped bays, `07.4` alerts the wearer and mandates manual gauge/instrument verification rather than guessing internal pressure or temperature from 3D visuals.
4. **AI Suggestion Separation & Blocking Safety Gate (`Steps 7–9`):** Pluggable reasoning (`07.3`) synthesizes explanations visibly tagged **`AI Suggestion — Verify Against Approved SOP`**. Before display, `11.4` verifies low pose covariance, absence of repeating-manifold perceptual aliasing (`Invariant 2`), and absence of conflicting SOP revisions; any failure executes the **`BLOCK`** branch, suppressing precision 3D valve arrows.
5. **Independent Physical Isolation & Audit (`Steps 10–13`):** Consistent with hazardous-energy control principles (OSHA 29 CFR 1910.147 LOTO [11]), **AI never certifies a machine as safe**; the operator and physical lockout devices independently confirm isolation before `11.5` signs the hash-chained audit record and `08.5` stores redacted inspection evidence.

---

## VII. Security, Privacy & Safety Governance Architecture

Hardware sensor feeds (`world-tracking`, `pass-through`, `eye-gaze`, `hand`, `mic`) represent severe biometric and facility confidentiality surfaces (`TABLE VII`). `11.1` isolates raw DMA buffers exclusively to signed `03`/`06` enclave consumers, while `11.3` monitors an electrical hardware parity loop on the physical `hardware sensor privacy indicator`, cutting sensor power rails immediately upon any tampering or consent revocation. Before frames reach `04` persistent storage, `07` AI prompts, or `09.2` wireless sync, `11.2` enforces fail-closed spatial privacy-zone and bystander/screen redaction. Simultaneously, `11.4` enforces deterministic blocking over optical pass-through preservation (`Invariant 1`: fail-open shutter watchdog), aliasing suppression (`Invariant 2`), VR/dimming proximity interlocks (`Invariant 3`), and conflicting safety-tag blocking (`Invariant 4`).

| Threat Vector / Hazard | Compromised Asset | Enforcing Governance Mechanism (`11`) |
| :--- | :--- | :--- |
| Unauthorized biometric/camera scraping | Eye-gaze, hand, bystander faces | `11.1` hardware DMA enclave lock + `11.3` electrical LED loopback parity shutoff |
| Indirect Prompt Injection via OCR [9] | AI planner (`07.3`) & actuation | `UntrustedEnvironmentalText` quarantine (`11.2`) segregated from `VerifiedManual` instructions |
| Repeating-valve perceptual aliasing | Misplaced 3D repair indicator | `Invariant 2`: Suppress 3D arrows when $\Sigma$ / aliasing triggers; require serial check |
| Conflicting / outdated SOP revisions | Technician safety during service | `Invariant 4`: Block execution immediately (never LWW auto-merge); require supervisor hold |
| Compositor stall or thermal trip in VR | Wearer physical collision | `Invariant 1` & `3`: Hardware watchdog disengages dimming shutter; hard-blocks opaque VR |

*TABLE VII. Security Threat Vectors, Industrial Safety Failure Modes, and Mitigations.*

---

## VIII. Prototype Evaluation, Limitations & Target Design Budgets

### A. Repository-Inspected Implementation Status
Strict static inspection of the current SpatialOS repository (`app/`, `engine/`, `CardboardXR/`, `paper/`) yields an explicit separation between working mobile/sandbox code, unimplemented prototype stubs, and designed headset-OS specifications (`SpatialOS_Architecture_Audit_Report.md`):
- **IMPLEMENTED / PARTIALLY IMPLEMENTED:** Android Kotlin prototype (`app/MainActivity.kt` + `engine/SpatialXrEngine.kt`) executing live Google ARCore VIO (`1.44.0`), Filament/SceneView PBR rendering (`2.2.1`), MediaPipe 21-landmark hand tracking (`HandTrackingPipeline.kt`), raycast/gesture floating menus (`engine/interaction/`), symmetric cross-sectioning, and `.glb` loading (`disassembled_v8_engine_block.glb`, `toyota_2jz_gte_engine_free.glb`, `turbine__turbofan_engine.glb`), plus modular C# assemblies and Editor MCP HTTP bridge (`port 8098`) in the Unity 6 `CardboardXR/` stereo sandbox.
- **PROTOTYPE STUBS (Non-Operational Logic):** `MonocularDepthEstimator.kt` returns constant `1.5f` depth arrays; `SelfieSegmentor.kt` emits constant `255` byte masks; `OpenXrSession.kt` models lifecycle states in Kotlin without native OpenXR JNI bindings; `PoseSyncClient.kt` toggles `CONNECTED` without network sockets; and `DisassemblyWorkflow.kt` serves a static 6-step mechanical checklist rather than live RAG/SCADA orchestration.
- **DESIGNED / PROPOSED:** `System Core & Resource Management`, `10 DAL CapabilityProfile` discovery across optional headset hardware, dual-slot WAL persistence, hardware sensor enclaves, read-only SCADA connectors, and multi-headset `FacilityWorldFrame` alignment.

| Metric / Budget Category | Target Budget (Dedicated XR Hardware) | Evaluation Status | Verification Method |
| :--- | :--- | :--- | :--- |
| End-to-End Motion-to-Photon Latency | `< 11–16 ms` target budget | `PENDING HARDWARE BENCHMARK` | High-speed photodiode + motion-rig instrumentation [12] |
| IMU Sampling / Pose Prediction Rate | `400–1000 Hz` / `90–240 Hz` target | `PARTIAL` (ARCore IMU) / `DESIGNED` | Monotonic hardware timestamp delta histograms (`12.4`) |
| Plane B Fast-Path (Hands / Occlusion) | `≤ 16–33 ms` soft target | `PARTIAL` (MediaPipe LIVE_STREAM live; depth stubbed) | Frame-drop rate & dynamic hand-mask IoU |
| Power-Loss Step Resume & Safety Block | `0` lost verified steps; `100%` conflict block | `PROPOSED` | Automated fault-injection harness (`12.2`) |

*TABLE VIII. Target Operational Budgets vs. Current Repository Verification Status.*

### B. Explicit Architectural Limitations
1. **No Demonstrated Kernel/OS Replacement Yet:** Current code operates over standard Android SDK 34 (`minSdk 24`); dedicated RTOS/AOSP kernel thread pinning and hardware privacy-LED parity circuits remain unbuilt hardware-integration targets.
2. **Unmeasured Real-World Thermal & Optical Latency:** Multi-hour concurrent NPU perception + VLM inference thermal dissipation budgets and hardware MTP instrumentation have not been empirically benchmarked.
3. **Line-of-Sight Optical Constraints:** XR perception cameras and active depth sensors observe exterior visible surfaces and gauges only; occluded internal mechanical failures require external SCADA/IIoT sensors or physical diagnostic instruments.

---

## IX. Seven-Phase Implementation Roadmap & Future Work

| Phase | Milestone Focus | Prerequisites | Key Deliverables & Dependencies | Measurable Acceptance Gate |
| :--- | :--- | :--- | :--- | :--- |
| **1** | **Platform Foundation** | Host OS + `10.1`/`10.5` | `System Core`, `10 DAL CapabilityProfile`, `09.4` QoS bus, `09.1` WAL+DualSlot | Cold boot < 5 s; WAL survives induced brownouts cleanly |
| **2** | **Runtime & Rendering** | Phase 1 | `03.1`/`03.2` transform chain, `05.1` stereo reprojection, `10.3` watchdog | MTP target < 16 ms on XR ref board; 0 loop-closure snaps |
| **3** | **Perception & UI** | Phase 2 | Split `06.1`–`06.5` (real depth + hands), `02.2` fusion, `01` spatial shell | Dynamic hand occlusion < 10 mm; zero Plane A frame drops |
| **4** | **World & Persistence** | Phases 2–3 | `04` persistent entity graph, multi-LOD paging, `03.3` anchors, `09.2` sync | Relocalization < 2 s; multi-headset agreement < 20 mm |
| **5** | **AI & Industrial Info** | Phase 4 | `08` SOP/Asset vault, `07` trust-partitioned planner, `09.5` read-only SCADA | 100% OCR prompt-injection quarantine; air-gapped NPU fallback |
| **6** | **Security & Thermal** | Phases 3–5 | `11` enclaves, LED parity cut, conflict blocking, `05.5` thermal scaler | LED disconnect cuts rails < 5 ms; conflicting SOPs block 100% |
| **7** | **SDK & Ecosystem** | Phase 6 | `12.1` SDK, `12.2` 6DoF fault sim, `12.5` certifier, multi-headset ports | Third-party certified app runs across ≥ 2 hardware profiles |

*TABLE IX. Phased SpatialOS Engineering Implementation Roadmap and Acceptance Gates.*

---

## X. Comparative Positioning & Conclusion

| Capability Dimension | Legacy Mobile / Desktop OS | Closed Vendor XR OS | Monolithic Android AR App | **SpatialOS (Proposed Rev. 2.1)** |
| :--- | :--- | :--- | :--- | :--- |
| Execution-Plane Isolation | Best-effort shared scheduler | Closed proprietary runtime | Shared UI/render/ML contention | **Explicit Plane A / Split Plane B / Plane C + System Core** |
| Hardware Portability | 2D screen/input drivers | Single vendor headset lock-in | Phone/ARCore coupled | **CapabilityProfile (`10 DAL`) for Required/Optional Sensors** |
| Spatial Memory & Math | App-local scene trees | Session/room meshes | Single-session anchors | **Column-vector ${}^{W}\mathbf{T}_{S}$ + 4-Tier Provenance Promotion** |
| Industrial & AI Safety | Unbounded chatbot plugins | Limited enterprise hooks | Static hardcoded steps | **Read-Only SCADA Freshness, OCR Quarantine, Conflict Blocking** |

*TABLE X. Architectural Positioning Against Legacy OSes, Proprietary Headsets, and Monolithic AR Applications.*

### Conclusion
SpatialOS establishes a coherent, hardware-agnostic, and safety-first operating system architecture for mixed-reality headsets and AI-assisted complex physical operations. By separating deterministic motion-to-photon scanout from cognitive AI pipelines, defining a formal System Core and capability-based DAL above existing host kernels, partitioning perception cleanly from security quarantine, and enforcing strict authoritative data ownership with deterministic safety-conflict blocking, Revision 2.1 provides both a rigorously bounded blueprint for academic research and an actionable seven-phase engineering foundation.

---

## References

[1] P. Milgram and F. Kishino, "A taxonomy of mixed reality visual displays," *IEICE Transactions on Information and Systems*, vol. E77-D, no. 12, pp. 1321–1329, Dec. 1994.  
[2] The Khronos Group, *The OpenXR 1.1 Specification*, Khronos OpenXR Working Group Standard, Apr. 2024.  
[3] B. Jones, R. Cabanier, M. Goregaokar, and N. Waliczek, Eds., *WebXR Device API Specification*, World Wide Web Consortium (W3C) Immersive Web Working Group.  
[4] Alliance for OpenUSD (AOUSD), *OpenUSD Core Specification 1.0*, Linux Foundation / AOUSD Core Specification Working Group, Dec. 2025.  
[5] T. Qin, P. Li, and S. Shen, "VINS-Mono: A robust and versatile monocular visual-inertial state estimator," *IEEE Transactions on Robotics*, vol. 34, no. 4, pp. 1004–1020, Aug. 2018.  
[6] C. Campos, R. Elvira, J. J. Gómez Rodríguez, J. M. M. Montiel, and J. D. Tardós, "ORB-SLAM3: An accurate open-source library for visual, visual–inertial, and multimap SLAM," *IEEE Transactions on Robotics*, vol. 37, no. 6, pp. 1874–1890, Dec. 2021.  
[7] F. Zhang, V. Bazarevsky, A. Vakunov, A. Tkachenka, G. Sung, C.-L. Chang, and M. Grundmann, "MediaPipe Hands: On-device real-time hand tracking," in *Proc. CVPR Workshop on Computer Vision for Augmented and Virtual Reality*, 2020 (arXiv:2006.10214).  
[8] P. Lewis et al., "Retrieval-augmented generation for knowledge-intensive NLP tasks," in *Advances in Neural Information Processing Systems (NeurIPS)*, vol. 33, pp. 9459–9474, 2020.  
[9] K. Greshake, S. Abdelnabi, S. Mishra, C. Endres, T. Holz, and M. Fritz, "Not what you've signed up for: Compromising real-world LLM-integrated applications with indirect prompt injection," in *Proc. ACM Workshop on Artificial Intelligence and Security (AISec)*, 2023 (arXiv:2302.12173).  
[10] International Electrotechnical Commission (IEC), *IEC 61508: Functional Safety of Electrical/Electronic/Programmable Electronic Safety-Related Systems*, Geneva, Switzerland.  
[11] U.S. Occupational Safety and Health Administration (OSHA), *29 CFR 1910.147: The Control of Hazardous Energy (Lockout/Tagout)*.  
[12] P. Lincoln, A. Blate, M. Singh, T. Whitted, A. State, A. Lastra, and H. Fuchs, "From motion to photons in 80 microseconds: Towards minimal latency for virtual and augmented reality," *IEEE Transactions on Visualization and Computer Graphics (TVCG)*, vol. 22, no. 4, pp. 1367–1376, Apr. 2016.  
[13] M. Shapiro, N. Preguiça, C. Baquero, and M. Zawirski, "Conflict-free replicated data types," in *Stabilization, Safety, and Security of Distributed Systems (SSS 2011)*, LNCS vol. 6976, Springer, pp. 386–400, 2011.
