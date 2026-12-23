# 02. Application & Interaction Framework

**Parent Document:** [SpatialOS Master Architecture](../00_SpatialOS_Master_Architecture.md)  
**Execution Planes:** Plane B (Near-Real-Time Perception & Interaction Plane), Plane B -> Plane A Boundary (Adaptive UI Surfaces), Plane C (App Persistence & AI Context), Cross-Cutting Governance Plane  
**Primary Coordinate Frames:** `HeadsetBodyFrame` (Level 1), `LocalOdometryFrame` (Level 2), `PersistentAnchorFrame` (Level 3), `FacilityWorldFrame` (Level 4)

---

## 1. Why the Subsystem Exists

In a dedicated spatial headset operating system, applications do not own an exclusive flat viewport controlled by a pointer or touch surface. Instead, multiple domain applications—such as fluid-system diagnostics, CAD cutaway inspectors, procedural maintenance checklists, and collaborative telemetry boards—coexist simultaneously inside the wearer's 3D physical environment. Furthermore, the headset operator interacts hands-free or semi-hands-free while holding physical tools, wearing insulated gloves, or working inside confined machinery bays where vision, hand posture, speech, and optional wearable haptic peripherals must cooperate seamlessly.

Without a dedicated Application & Interaction Framework mediating between sandboxed applications, raw perception outputs, and the OS shell (`01_SpatialOS_Experience_Layer`), four structural breakdowns occur:

1. **Fragmented and Physically Unsafe App Execution**: Unsandboxed spatial apps could allocate unbounded world-anchored volumes, bypass sensor privacy enclaves, leak raw camera or ocular feeds, or crash the stereoscopic compositor during critical field repairs.
2. **Modality Silos and Ambiguous Intent**: Treating eye gaze, hand articulation, voice commands, and haptic peripheral signals as disconnected input streams creates false triggers (the classic "Midas touch" gaze problem), fails when gloved hands are partially occluded by pipes, and breaks down in noisy engine rooms.
3. **Ergonomic Injury and Visual Fatigue**: Applications authored without OS-enforced vergence-accommodation comfort bounds, neck-pitch limits, and angular text scaling induce rapid ocular strain, motion discomfort, and illegible micro-typography.
4. **Brittle Developer Abstractions**: Exposing internal driver protocols, raw sensor streams, or mutable OS internals directly to third-party or domain applications couples apps tightly to specific headset silicon and violates safety certification boundaries.

`02_Application_and_Interaction_Framework` eliminates these failure modes by providing the sandboxed application runtime, the unified multimodal fusion pipeline, an occlusion-aware spatial UI toolkit, hardware-agnostic ergonomics enforcement, and the live execution primitives that back `12_Developer_Ecosystem` (`SpatialOSSDKAndInterfaceContracts`).

---

## 2. What It Does

`02_Application_and_Interaction_Framework` governs how applications execute inside SpatialOS, how multimodal human intent is fused into deterministic spatial actions, how spatial UI controls are constructed and rendered, and how isolated apps exchange typed intents and shared spatial entity references.

### Core Responsibilities vs. Explicit Delegations

| Domain | Owned by `02_Application_and_Interaction_Framework` | Explicitly Delegated To |
|---|---|---|
| **Application Runtime & Isolation** | Manifest validation, sandboxed lifecycle states (launch, focus, background, world-locked persistence, fault containment), capability enforcement | Low-level OS scheduling/storage (`09_Platform_Services`), cryptographic signing & audit logs (`11_Security_Privacy_and_Safety`) |
| **Multimodal Input Fusion** | Temporal and spatial fusion of eye-gaze ray/dwell, 3D hand pinch/poke/grab gestures, extracted voice intents, head-pointer vectors, and `haptic feedback component` telemetry | Raw sensor capture (`10_Device_Abstraction_Layer`), ocular/hand skeleton extraction and acoustic speech-to-intent (`06_Perception_Engine`), raw stream isolation (`11_Security_Privacy_and_Safety`) |
| **Spatial UI & Ergonomics** | Gaze-reactive controls, volumetric bounding handles, occlusion-aware callout tags, legible 2D-in-3D glass panels, vergence-accommodation and contrast adaptation | Shell zone arbitration & clutter budgeting (`01_SpatialOS_Experience_Layer`), stereoscopic rasterization & depth occlusion (`05_Rendering_Engine`) |
| **Inter-App Intent Routing** | Typed spatial intent brokering and capability-checked entity handle sharing across isolated apps | System-wide cross-subsystem messaging (`09_Platform_Services`) and consent/permission policy decisions (`11_Security_Privacy_and_Safety`) |
| **SDK Runtime Backing** | Concrete OS execution primitives backing `SpatialOSSDKAndInterfaceContracts` | Authoring templates, synthetic simulation harness, profiler, and certification registry (`12_Developer_Ecosystem`) |

### Quality-of-Service, Latency, and Offline Guarantees

- **Interaction Fusion Determinism**: Multimodal fusion operates strictly on Plane B with bounded sub-frame event alignment (`< 20 ms` from perception packet arrival to normalized action dispatch), ensuring crisp pinch-select and direct-touch responsiveness.
- **Fault Containment**: Any application sandbox fault, memory overrun, or unresponsive UI loop terminates or suspends only that isolated application container; `01_SpatialOS_Experience_Layer`, `03_Spatial_Runtime`, and `05_Rendering_Engine` remain completely unaffected.
- **Offline Execution Parity**: All application manifests, locally cached spatial bundles, multimodal input fusion models, and inter-app intent routing execute identically offline without network dependence.

---

## 3. How It Works Top-to-Bottom

### 3.1 Sandboxed Application Lifecycle and Capability Surface Backing `12_Developer_Ecosystem`

Applications packaged and certified through `12_Developer_Ecosystem` (`AppPackagingCertificationAndPluginRegistry`) declare explicit capability manifests covering requested spatial frames (`LocalOdometryFrame` vs. `PersistentAnchorFrame`), UI surface archetypes, multimodal input subscriptions, World Model entity access, and AI context hooks. `02_Application_and_Interaction_Framework` serves as the sole runtime realization of `12.SpatialOSSDKAndInterfaceContracts`:

| SDK Capability Family (`12.SpatialOSSDKAndInterfaceContracts`) | Backing Runtime Primitive in `02` | Underlying OS Enforcement & Peer Binding |
|---|---|---|
| **Entity & Anchor Binding Contracts** | `SpatialApplicationLifecycleManager` & `InterAppIntentAndCapabilityBroker` | Resolves opaque entity/anchor tokens against `03_Spatial_Runtime` and `04_World_Model` without exposing global facility graphs unless permitted by `11` |
| **Adaptive Spatial UI Contracts** | `SpatialUIComponentToolkit` & `AccessibilityAndErgonomicsAdapter` | Compiles declarative 2D-in-3D panels, callouts, and volumetric handles into comfort-clamped scene descriptions emitted to `01` and `05` |
| **Multimodal Input Action Contracts** | `MultimodalInputFusionEngine` | Delivers high-level semantic actions (select, grab, rotate, confirm step, inspect part) instead of raw camera, ocular, or microphone data |
| **Haptic Feedback Contracts** | `MultimodalInputFusionEngine` & `SpatialUIComponentToolkit` | Translates UI contact and mechanical detent events into bounded vibrotactile waveform requests dispatched via `09` to `10.BiometricAndInteractionHardwareBridge` |
| **AI Context & Information Binding Contracts** | `InterAppIntentAndCapabilityBroker` | Routes verified task queries and spatial annotation triggers across `07_AI_Context_Engine` and `08_Information_System` subject to `11` consent gates |

During launch, `SpatialApplicationLifecycleManager` verifies manifest signatures and capability grants with `11_Security_Privacy_and_Safety` (`PermissionBoundaryAndConsentManager`), allocates an isolated execution container, and registers its surface budget with `01_SpatialOS_Experience_Layer` (`VolumetricWorkspaceManager`). Apps transition deterministically among **Initialized**, **Foreground Focused**, **Ambient World-Locked** (visible anchored content with suspended active polling), **Suspended** (state checkpointed to `09`), and **Fault-Isolated Terminated** states.

### 3.2 End-to-End Multimodal Input Fusion Pipeline

`MultimodalInputFusionEngine` eliminates single-sensor fragility by fusing four asynchronous Plane B streams anchored by monotonic nanosecond timestamps into a unified **Normalized Spatial Action**:

1. **Gaze & Head Pointer Stream (from `06.GazeHandAndUserContextTracker`)**: Provides binocular gaze ray, fixation stability metric, dwell duration, and head-forward fallback ray in `HeadsetBodyFrame` / `LocalOdometryFrame`, resolved against world/UI colliders via `03.RealTimeHitTestAndPhysicsQueryService`.
2. **Articulated Hand Kinematics Stream (from `06.GazeHandAndUserContextTracker`)**: Supplies 3D skeletal joint poses, pinch aperture, index-poke proximity, palm-open state, and grab vector confidence for left and right hands.
3. **Extracted Voice Intent Stream (from `06.GazeHandAndUserContextTracker`)**: Delivers enclave-extracted wake-word state, structured intent verb, slot parameters (e.g., "highlight", "confirm torque", "open schematic"), and acoustic confidence score derived strictly inside `06`/`11` enclaves from `10` beamformed microphone arrays.
4. **Haptic Feedback Component Telemetry (from `10.BiometricAndInteractionHardwareBridge` via `09` / Plane B peripheral channel)**: Reports optional hand-held or wearable `haptic feedback component` trigger state, grip-force pressure, contact pulse acknowledgment, actuator readiness, and mechanical-click confirmation when wearing heavy industrial gloves that partially occlude optical finger tracking.

The fusion pipeline correlates these streams across a sliding temporal alignment window (`150 ms` to `400 ms` depending on modality pairing):
- **Gaze + Pinch / Haptic Trigger ("Look-and-Act")**: Eye gaze selects a distant anchored panel or valve callout; a micro-pinch or `haptic feedback component` trigger press confirms selection without requiring arm extension.
- **Gaze + Voice Deictic Resolution ("Look-and-Command")**: When `06` emits a voice intent containing a deictic reference ("inspect that valve" or "pin schematic here"), `MultimodalInputFusionEngine` binds the spoken verb to the object currently held in the gaze fixation window (with fallback to recent 300 ms fixation memory to absorb saccadic jitter during speech onset).
- **Direct Hand Poke / Grab**: When articulated fingertips enter within `0.45 m` of a UI control or volumetric handle, direct proximity ray-free manipulation overrides distant gaze targeting, emitting micro-haptic detent pulses back to the `haptic feedback component` upon button crossing or snap alignment.
- **Gloved / Occluded Degraded Fallback**: If hand-tracking optical confidence drops in dark or smoke/steam environments, `AccessibilityAndErgonomicsAdapter` seamlessly promotes **Head-Pointer + Dwell**, **Voice Intent**, or **Haptic Peripheral Trigger** single-modality pathways without halting the operator's workflow.

### 3.3 Adaptive UI Compilation, Ergonomics, and Safety-Gated Confirmation

`SpatialUIComponentToolkit` constructs UI hierarchies from four spatial primitives—gaze-reactive controls, volumetric bounding handles, occlusion-aware callout tags, and high-contrast 2D-in-3D glass panels. Before any surface description crosses the Plane B -> Plane A boundary to `05_Rendering_Engine` (`VolumetricAndVectorPanelRenderer`), `AccessibilityAndErgonomicsAdapter` enforces physiological and safety constraints:

- **Vergence-Accommodation Comfort Clamping**: Prevents interactive panels from placing crisp focal detail closer than `0.50 m` or violating depth-disparity bounds relative to the surrounding physical equipment plane.
- **Neck-Rotation and Field-of-View Guards**: Constrains anchored controls within comfortable yaw (`+/- 35 deg`) and pitch (`+15 deg` to `-25 deg`) envelopes relative to the operator's neutral posture.
- **Dynamic Contrast & Legibility Scaling**: Adjusts background glass opacity and vector stroke weights dynamically against ambient luminance cues so schematic text remains readable against bright outdoor glare or dark interior bulkheads.
- **Safety Invariant 2 Enforcement (Alignment Confidence & Perceptual-Aliasing Gate)**: Whenever `03_Spatial_Runtime`, `06_Perception_Engine`, or `07_AI_Context_Engine` flags an equipment anchor as low-confidence, high-consequence confirmation controls inside `SpatialUIComponentToolkit` lock out one-tap voice/pinch completion and require explicit serial/fiducial verification before `InterAppIntentAndCapabilityBroker` forwards a step-completion event to `07` and `11`.

---

## 4. Internal Modules and Specific Responsibilities

`02_Application_and_Interaction_Framework` contains exactly five canonical internal modules.

| Module Name | Primary Plane | Managed State | Key Inputs | Key Outputs |
|---|---|---|---|---|
| `SpatialApplicationLifecycleManager` | Plane B / Plane C / Governance | App container registry, focus stack, world-locked suspension descriptors | Certified app manifests (`12`), permission tokens (`11`), workspace grants (`01`), storage handles (`09`) | Isolated app states, surface registration tokens to `01`, lifecycle checkpoints to `09` |
| `MultimodalInputFusionEngine` | Plane B | Temporal alignment window, active targeting mode, focus target lock, haptic actuator state | Gaze/hands/voice intents (`06`), haptic telemetry (`10` via `09`), hit-tests (`03`), comfort rules (`AccessibilityAndErgonomicsAdapter`) | Normalized spatial actions to apps, `01`, and `07`; haptic feedback waveforms to `10` |
| `SpatialUIComponentToolkit` | Plane B -> Plane A Boundary | Component scene trees, focus/hover states, occlusion-tag anchor bindings | App UI declarations, normalized actions (`MultimodalInputFusionEngine`), ergonomics clamps (`AccessibilityAndErgonomicsAdapter`) | Renderable 2D-in-3D glass panels, callout tags, and handles to `01` and `05` |
| `AccessibilityAndErgonomicsAdapter` | Plane B | Per-operator comfort profile, modality fallback state, active text/contrast multipliers | Operator preferences (`01`/`09`), gaze/posture fatigue cues (`06`), ambient luminance telemetry (`10` via `09`) | Comfort-clamped transforms/scales to `SpatialUIComponentToolkit` and `01`; fallback policies to `MultimodalInputFusionEngine` |
| `InterAppIntentAndCapabilityBroker` | Plane B / Plane C / Governance | Typed intent routing table, active shared-entity capability leases | App intent emissions, entity/anchor tokens (`03`/`04`), security policy checks (`11`), step-verify gates (`07`) | Policy-validated intent deliveries to target apps, `07`, and `08`; audit records to `11` |

### 4.1 `SpatialApplicationLifecycleManager`
- **Inputs**: Certified application bundles and capability manifests (authored via `12`), capability verification tokens from `11.PermissionBoundaryAndConsentManager`, workspace focus/suspend directives from `01.MultitaskingAndProfileCoordinator`, and persisted app state from `09.LocalFirstEncryptedStorageService`.
- **Processing Logic**: Validates manifest schema and requested hardware/data capabilities (rejecting any app requesting raw camera, depth, ocular, or microphone access); spawns isolated runtime sandboxes with strict memory and frame-submission quotas; manages transitions between foreground focus, background world-locked persistence (preserving anchored 3D artifacts while pausing background compute), and rapid task switching.
- **State Managed**: Running sandbox table, capability grants per app instance, foreground focus owner, and serialized world-locked restoration descriptors.
- **Outputs**: Surface registration requests to `01.VolumetricWorkspaceManager`, lifecycle telemetry to `12.DiagnosticProfilerAndTelemetryInspector` (in diagnostic builds), and encrypted state snapshots to `09`.
- **Failure Handling**: Enforces watchdog timers on app UI threads; if an app hangs, leaks memory, or breaches frame budgets, isolates and terminates the container cleanly while notifying `01.SpatialNotificationAndAlertRouter` and preserving OS shell stability.

### 4.2 `MultimodalInputFusionEngine`
- **Inputs**: Synchronized Plane B interaction packets from `06.GazeHandAndUserContextTracker` (3D hand articulation skeletons, ocular gaze ray and fixation target, enclave-extracted voice intent and confidence), `haptic feedback component` telemetry (grip/trigger actuation, contact state, hardware fault flags) from `10.BiometricAndInteractionHardwareBridge`, spatial raycast hits from `03.RealTimeHitTestAndPhysicsQueryService`, and modality fallback overrides from `AccessibilityAndErgonomicsAdapter`.
- **Processing Logic**: Executes timestamp-correlated multimodal fusion across gaze, hand kinematics, voice semantics, and haptic peripheral triggers; resolves deictic voice references against the current gaze fixation or recent fixation buffer; arbitrates between direct hand contact (`< 0.45 m`) and distant gaze-plus-pinch/trigger targeting; applies hysteresis and dwell stabilization to prevent accidental activations during head turns; generates synchronized tactile confirmation waveforms when UI boundaries or virtual detents are crossed.
- **State Managed**: Short-horizon (`400 ms`) multimodal correlation buffer, active interaction target lock, dwell accumulator, and connected `haptic feedback component` capability state.
- **Outputs**: Normalized semantic spatial actions (hover, select, drag, rotate, scale, confirm, cancel, deictic query) routed to focused apps, `01.VolumetricWorkspaceManager`, and `07.MultimodalSpatialContextAssembler`; bounded tactile actuation commands routed via `09.CapabilityBrokerAndServiceBus` to `10.BiometricAndInteractionHardwareBridge`.
- **Failure Handling**: Automatically degrades gracefully when any single input channel drops (e.g., hand occlusion or high ambient acoustic noise), shifting weight to remaining high-confidence channels and raising a subtle modality-shift hint via `01`.

### 4.3 `SpatialUIComponentToolkit`
- **Inputs**: Declarative app UI component trees (backed by `12.SpatialOSSDKAndInterfaceContracts`), normalized spatial actions from `MultimodalInputFusionEngine`, ergonomic transform/scale limits from `AccessibilityAndErgonomicsAdapter`, and equipment alignment/occlusion metadata from `03` and `04`.
- **Processing Logic**: Instantiates OS-standardized spatial controls—gaze-reactive buttons with subtle pre-selection highlight rings, 6DoF volumetric bounding handles with axis-locked manipulation constraints, occlusion-aware callout tags that smoothly transition to edge-pinned leader indicators when the underlying physical pipe or valve is occluded, and crisp vector-backed 2D-in-3D glass panels. Enforces high-consequence confirmation lockouts when alignment confidence is flagged low (Safety Invariant 2).
- **State Managed**: Retained spatial UI scene graph per app, per-widget hover/active/disabled states, leader-line anchor attachments.
- **Outputs**: Validated 2D panel descriptions and 3D UI widget primitives submitted to `01.VolumetricWorkspaceManager` and `01.AdaptiveModalityPresenter`, and onward across the Plane B -> Plane A boundary to `05.VolumetricAndVectorPanelRenderer`.
- **Failure Handling**: Replaces malformed or oversized app UI geometries with bounded placeholder frames and emits diagnostic warnings to `SpatialApplicationLifecycleManager`.

### 4.4 `AccessibilityAndErgonomicsAdapter`
- **Inputs**: Operator ergonomic profile and accessibility preferences from `09` and `01.MultitaskingAndProfileCoordinator`, sustained neck-pitch/vergence stress indicators from `06.GazeHandAndUserContextTracker`, ambient luminance and `interpupillary adjustment actuator` calibration telemetry from `10` (via `09`), and active clutter budgets from `01`/`11`.
- **Processing Logic**: Computes safe viewing distance envelopes (`0.50 m` minimum comfort bound), angular font/icon scaling floors, high-contrast glass backing overrides, and tremor/dwell smoothing filters; configures single-modality fallback controls (e.g., head-gaze + dwell, voice-only navigation, or haptic-peripheral-only stepping) for gloved, injured, or constrained-space operators.
- **State Managed**: Active comfort envelope bounds, contrast/scale multipliers, and enabled fallback modality flags.
- **Outputs**: Transform and visual constraints applied to `SpatialUIComponentToolkit` and shared with `01.VolumetricWorkspaceManager`; fusion weighting adjustments fed to `MultimodalInputFusionEngine`.
- **Failure Handling**: If operator profile data is unavailable, applies conservative industrial-safety ergonomic defaults (high contrast, larger hit targets, strict comfort-zone clamping).

### 4.5 `InterAppIntentAndCapabilityBroker`
- **Inputs**: Outbound typed spatial intents and entity-reference share requests from sandboxed applications, capability policy rules from `11.PermissionBoundaryAndConsentManager`, spatial entity/anchor lookups from `03` and `04`, and safety verification gates from `07.ActionVerificationAndSafetyGuardrailGate` / `11.PhysicalSafetyAndLockoutMonitor`.
- **Processing Logic**: Resolves declared spatial intents (such as "inspect equipment schematic", "capture spatial markup", or "verify repair step") across authorized target apps or system subsystems (`07`, `08`); mints time-bounded, least-privilege entity reference tokens so two apps can collaborate on the same physical machine without granting blanket World Model read/write access.
- **State Managed**: Active intent resolution table, short-lived capability-scoped entity leases, and pending user-consent prompts.
- **Outputs**: Policy-cleared intent payloads to receiving apps, `07.MultimodalSpatialContextAssembler`, and `08.SpatialMarkupAndAnnotationBinder`; immutable authorization and denial records to `11.TamperEvidentAuditAndComplianceLogger`.
- **Failure Handling**: Rejects unauthorized cross-app intent escalation deterministically with a typed permission-denied status and logs attempted policy violations in `11`.

---

## 5. Connections to Other Subsystems and Components

| Peer Subsystem | Peer Canonical Modules | Direction | Execution Plane & Transport | Exchanged Data / Contract |
|---|---|---|---|---|
| [01. SpatialOS Experience Layer](../01_SpatialOS_Experience_Layer/01_SpatialOS_Experience_Layer.md) | `VolumetricWorkspaceManager`, `AdaptiveModalityPresenter`, `MultitaskingAndProfileCoordinator`, `SpatialNotificationAndAlertRouter` | Bidirectional | Plane B (Typed Event Stream) | Outbound app surface declarations, workspace manipulation intents, comfort bounds; inbound focus grants, workspace transforms, profile switches |
| [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md) | `RealTimeHitTestAndPhysicsQueryService`, `CoordinateFrameHierarchyManager`, `PersistentSpatialAnchorService` | Bidirectional | Plane B | Outbound gaze/hand raycast queries; inbound hit-test intersections, frame transforms (`HeadsetBodyFrame` to `FacilityWorldFrame`), anchor confidence |
| [04. World Model](../04_World_Model/04_World_Model.md) | `SpatialEntityGraphStore`, `DigitalTwinAndPartAlignmentRegistry` | Bidirectional (Policy-Gated) | Plane B / Plane C | Capability-scoped entity reference tokens for selected physical machines/parts and app-anchored semantic tags |
| [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md) | `VolumetricAndVectorPanelRenderer`, `OcclusionAndPhysicalLightingSolver` | Outbound | Plane B -> Plane A Boundary | Compiled 2D-in-3D glass panels, gaze-reactive widgets, volumetric bounding handles, and occlusion-aware callouts |
| [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md) | `GazeHandAndUserContextTracker`, `FineGrainedPartPoseAndStateEstimator` | Inbound | Plane B | Articulated 3D hand skeletons, ocular gaze ray/fixation targets, enclave-extracted voice intents, user posture, and target confidence bounds |
| [07. AI Context Engine](../07_AI_Context_Engine/07_AI_Context_Engine.md) | `MultimodalSpatialContextAssembler`, `ActionVerificationAndSafetyGuardrailGate` | Bidirectional | Plane C + Governance | Outbound fused operator intents, gaze target context, and step confirmations; inbound AI-guided confirmation constraints |
| [08. Information System](../08_Information_System/08_Information_System.md) | `SpatialMarkupAndAnnotationBinder`, `MediaCaptureAndFieldReportGenerator` | Outbound (Intent-Routed) | Plane C | Authorized app requests to pin annotations onto equipment or attach inspection media (post-redaction) |
| [09. Platform Services](../09_Platform_Services/09_Platform_Services.md) | `CapabilityBrokerAndServiceBus`, `LocalFirstEncryptedStorageService`, `IdentityRoleAndSessionService` | Bidirectional | Plane B / Plane C | Typed message transport, encrypted app state persistence, session role tokens, and haptic actuation routing to `10` |
| [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) | `BiometricAndInteractionHardwareBridge`, `ComputeNeuralAndPowerGovernor` | Bidirectional (via `09` and `06`/`11`) | Plane B / Plane C | Inbound `haptic feedback component` telemetry, luminance, and IPD state; outbound bounded haptic feedback waveforms |
| [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) | `RawSensorFeedIsolationGate`, `PermissionBoundaryAndConsentManager`, `PhysicalSafetyAndLockoutMonitor`, `TamperEvidentAuditAndComplianceLogger` | Governance Gate (Bidirectional) | Cross-Cutting Governance Plane | Enforces zero raw-sensor access by apps, validates inter-app/entity capabilities, locks out unsafe step confirmations, logs auditable actions |
| [12. Developer Ecosystem](../12_Developer_Ecosystem/12_Developer_Ecosystem.md) | `SpatialOSSDKAndInterfaceContracts`, `HeadsetSimulatorAndSyntheticWorldHarness`, `DiagnosticProfilerAndTelemetryInspector` | Contract Backing | Design-Time / Runtime | `02` provides the concrete runtime execution surface backing `12.SpatialOSSDKAndInterfaceContracts` and accepts synthetic input/telemetry inspection hooks |

---

## 6. Required Devices, Sensors, and Components

`02_Application_and_Interaction_Framework` never accesses raw sensor hardware directly. Every hardware interaction passes through `10_Device_Abstraction_Layer`, `11_Security_Privacy_and_Safety` enclaves, and `06_Perception_Engine` / `09_Platform_Services`.

| Canonical Generic Hardware Term | Connection Path to `02` | Signal / Output Role in `02_Application_and_Interaction_Framework` | Timing & Isolation Boundary |
|---|---|---|---|
| `eye-gaze tracking sensor` | `10.BiometricAndInteractionHardwareBridge` -> `11.RawSensorFeedIsolationGate` -> `06.GazeHandAndUserContextTracker` -> `02.MultimodalInputFusionEngine` | Supplies normalized 3D gaze rays, fixation targets, and dwell durations for gaze-reactive UI and deictic voice binding | Raw ocular imagery strictly confined to `10`/`11`/`06` enclave; apps and `02` receive normalized vectors only after consent |
| `hand-tracking optical sensor` | `10.BiometricAndInteractionHardwareBridge` -> `06.GazeHandAndUserContextTracker` -> `02.MultimodalInputFusionEngine` | Supplies articulated 3D finger, palm, and wrist kinematics for pinch, poke, and volumetric grab manipulation | Raw optical frames isolated in `10`/`11`/`06`; `02` consumes skeletal poses at Plane B cadence |
| `spatial microphone array` | `10.BiometricAndInteractionHardwareBridge` -> `11.RawSensorFeedIsolationGate` -> `06.GazeHandAndUserContextTracker` -> `02.MultimodalInputFusionEngine` | Provides enclave-extracted wake-word and structured speech-to-intent payloads for hands-free commands | Raw beamformed audio never leaves the `11`/`06` acoustic enclave; `02` receives extracted semantic intents only |
| `haptic feedback component` | Bidirectional via `10.BiometricAndInteractionHardwareBridge` <-> `09.CapabilityBrokerAndServiceBus` <-> `02.MultimodalInputFusionEngine` & `02.SpatialUIComponentToolkit` | Inbound trigger/grip telemetry fuses with gaze and hand state for gloved confirmation; outbound tactile waveforms confirm UI detents and safety locks | Bounded waveform envelopes enforced by `10`; telemetry timestamp-aligned in `02` on Plane B |
| `inertial measurement unit` & `world-tracking camera` | `10.HeadsetSensorAcquisitionDriverHost` -> `03.SensorFusionOdometryEngine` -> `02.MultimodalInputFusionEngine` / `02.AccessibilityAndErgonomicsAdapter` | Provides `HeadsetBodyFrame` head-pointer fallback rays, neck-pitch posture tracking, and stable raycast frames | Fused in `10`/`03` on Plane A; `02` reads stabilized Plane B pose and raycast results |
| `headset optical display assembly` | `02.SpatialUIComponentToolkit` -> `01` / `05.VolumetricAndVectorPanelRenderer` -> `10.DisplayAndOpticsController` | Displays comfort-clamped 2D-in-3D panels, callout tags, and gaze-reactive controls | `02` never touches display buffers; `05` and `10` handle Plane A stereoscopic rendering |
| `environmental thermal and proximity sensor` & `interpupillary adjustment actuator` | `10.ComputeNeuralAndPowerGovernor` & `10.DisplayAndOpticsController` -> `09` -> `02.AccessibilityAndErgonomicsAdapter` | Ambient luminance and calibrated interpupillary state drive dynamic text/contrast scaling and vergence comfort clamping | Read-only calibration and telemetry via `09`; hardware actuation stays in `10` |
| `headset compute unit` & `neural acceleration component` | Managed by `10.ComputeNeuralAndPowerGovernor` hosting isolated `02` app sandboxes | Executes sandboxed app logic and real-time multimodal fusion within assigned QoS lanes | Plane B QoS isolation prevents app bursts from preempting Plane A tracking or rendering |
| `hardware sensor privacy indicator` | Coupled to `11.PermissionBoundaryAndConsentManager` when apps request gaze/voice/hand-driven capabilities | Guarantees operator visual confirmation whenever underlying interaction sensors are active | Hardwired in `10`/`11`; cannot be suppressed by `02` or any hosted application |

---

## 7. Architecture and Data-Flow Diagrams

### Diagram A: Internal Module Architecture & SDK / Sensor Boundary

```mermaid
flowchart TD
    subgraph SG_12 ["12 Developer Ecosystem"]
        SDK["12 SpatialOSSDKAndInterfaceContracts"]
    end

    subgraph SG_In ["Plane B Perception and Hardware Telemetry"]
        P06["06 GazeHandAndUserContextTracker"]
        P10H["10 BiometricAndInteractionHardwareBridge via 09"]
        P03["03 RealTimeHitTestAndPhysicsQueryService"]
        P11["11 PermissionBoundaryAndConsentManager and RawSensorFeedIsolationGate"]
    end

    subgraph SG_02 ["02 Application and Interaction Framework"]
        M1["SpatialApplicationLifecycleManager"]
        M2["MultimodalInputFusionEngine"]
        M3["SpatialUIComponentToolkit"]
        M4["AccessibilityAndErgonomicsAdapter"]
        M5["InterAppIntentAndCapabilityBroker"]
    end

    subgraph SG_Out ["Shell Rendering AI and Hardware Output"]
        P01["01 SpatialOS Experience Layer"]
        P05["05 VolumetricAndVectorPanelRenderer"]
        P07["07 MultimodalSpatialContextAssembler"]
        P08["08 SpatialMarkupAndAnnotationBinder"]
        P09["09 LocalFirstEncryptedStorageService and CapabilityBrokerAndServiceBus"]
    end

    SDK -.->|"Manifests and Capability Contracts"| M1
    SDK -.->|"UI and Action Primitives"| M3
    SDK -.->|"Intent Primitives"| M5

    P11 -->|"Capability Grants and Privacy Gates"| M1
    P11 -->|"Policy Enforcement"| M5
    P06 -->|"Gaze Hands and Enclave Voice Intents"| M2
    P10H -->|"Haptic Component Telemetry"| M2
    P03 -->|"Raycast Hits and Frame Transforms"| M2
    P03 -->|"Anchor Bounds"| M3

    M4 -->|"Comfort and Contrast Clamps"| M3
    M4 -->|"Single-Modality Fallback Rules"| M2
    M2 -->|"Normalized Spatial Actions"| M3
    M2 -->|"Workspace Manipulation Intents"| P01
    M2 -->|"Tactile Detent Commands"| P10H
    M2 -->|"Fused Operator Context"| P07

    M1 -->|"App Focus and Surface Grants"| P01
    M1 -->|"App Checkpoints"| P09
    M3 -->|"Adaptive 2D Panels and 3D Controls"| P01
    M3 -->|"Compiled Spatial UI Primitives"| P05
    M5 -->|"Verified Context Queries"| P07
    M5 -->|"Pinned Markup Intents"| P08
```

### Diagram B: Multimodal Fusion & Gloved Equipment Confirmation Flow

```mermaid
sequenceDiagram
    participant P10 as "10 Haptic and Biometric Bridge"
    participant P11 as "11 RawSensorFeedIsolationGate"
    participant P06 as "06 GazeHandAndUserContextTracker"
    participant P03 as "03 Spatial Runtime"
    participant M2 as "02 MultimodalInputFusionEngine"
    participant M4 as "02 AccessibilityAndErgonomicsAdapter"
    participant M3 as "02 SpatialUIComponentToolkit"
    participant P07 as "07 AI Context Engine"

    P10->>P11: Stream raw eye, hand, and beamformed audio into enclave
    P11->>P06: Deliver enclave-isolated streams
    P06->>M2: Emit gaze ray, partial gloved hand pose, and voice intent confirm valve
    P10->>M2: Emit haptic feedback component trigger press telemetry via 09
    M2->>P03: Execute hit-test along gaze ray in HeadsetBodyFrame
    P03-->>M2: Return target valve PersistentAnchorFrame and alignment confidence
    alt Hand tracking degraded by heavy gloves
        M4-->>M2: Promote Gaze plus Haptic Trigger and Voice correlation weights
    end
    M2->>M2: Fuse gaze target, voice intent, and haptic trigger within 250 ms window
    M2->>M3: Deliver normalized ConfirmAction on target callout
    M3->>P07: Forward action to ActionVerificationAndSafetyGuardrailGate via Broker
    P07-->>M3: Confirm alignment and lockout preconditions satisfied
    M2->>P10: Send crisp haptic detent pulse to haptic feedback component via 09
```
