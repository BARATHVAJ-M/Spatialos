# 01. SpatialOS Experience Layer

**Parent Document:** [SpatialOS Master Architecture](../00_SpatialOS_Master_Architecture.md)  
**Execution Planes:** Plane C (Cognitive, Knowledge & Persistence Plane), Plane B -> Plane A Boundary (Workspace & Blend Directives), Cross-Cutting Governance Plane  
**Primary Coordinate Frames:** `HeadsetBodyFrame` (Level 1), `LocalOdometryFrame` (Level 2), `PersistentAnchorFrame` (Level 3), `FacilityWorldFrame` (Level 4)

---

## 1. Why the Subsystem Exists

Dedicated spatial headset goggles place digital interfaces directly inside the wearer's stereoscopic field of view, sharing optical real estate with physical machinery, structural hazards, walkways, and moving equipment. Unlike legacy flat-screen operating systems that isolate software inside a bounded rectangular viewport, a spatial headset operating system has no screen border separating digital content from physical reality. Without a dedicated OS-level Experience Layer governing spatial placement, visual density, mode transitions, and alert routing, individual applications and AI assistants would compete destructively for the wearer's central vision, occlude critical real-world hazards, induce vergence-accommodation discomfort, and cause disorientation across AR, MR, VR, and XR transitions.

Specifically, omitting or conflating the Experience Layer with either the underlying application runtime (`02_Application_and_Interaction_Framework`) or the low-level graphics pipeline (`05_Rendering_Engine`) introduces four critical failure modes in industrial, aerospace, and field-maintenance headset deployments:

1. **Unregulated Visual Clutter and Physical Hazard Blindness**: Independent apps and AI guidance agents projecting uncoordinated 3D overlays or opaque floating panels directly over industrial pipe manifolds, electrical cabinets, or walkways can obscure pinch points, hot surfaces, trip hazards, and warning placards.
2. **Unsafe Reality-Virtuality Transitions**: Allowing uncoordinated transitions from optical see-through AR or video pass-through MR into opaque VR immersion while the operator is walking or standing near active machinery risks severe physical injury.
3. **Cognitive Overload and Modality Mismatch**: Presenting dense engineering schematics, torque tables, or multi-step lockout checklists as cluttered 3D world-space mesh fragments degrades legibility, whereas forcing every spatial repair cue into a flat detached panel breaks direct spatial grounding on physical sub-parts.
4. **Session Fragmentation Across Tasks and Locations**: Operators moving across facility zones or switching between inspection, repair, training, and supervisory command roles require deterministic persistence of anchored tools, rapid task-context switching, and clean recovery when the headset is doffed, re-donned, or subjected to tracking recovery.

`01_SpatialOS_Experience_Layer` solves these challenges by acting as the authoritative spatial shell arbiter of SpatialOS—owning the spatial home environment, ergonomic workspace geometry, modality selection between 2D panels and 3D overlays, clutter-budgeted alert spatialization, and role-based multitasking across the entire AR/MR/VR/XR continuum.

---

## 2. What It Does

`01_SpatialOS_Experience_Layer` governs what the headset wearer perceives and navigates at the operating system shell level. It translates application surfaces, grounded AI repair cues, world topology, and safety constraints into a coherent, ergonomically bounded, hazard-aware spatial workspace.

### Core Responsibilities vs. Explicit Delegations

| Domain | Owned by `01_SpatialOS_Experience_Layer` | Explicitly Delegated To |
|---|---|---|
| **Spatial Shell & Continuum** | Spatial home environment, physical boundary safety grid, AR/MR/VR/XR blend mode state machine, graceful fallback shell layouts | Stereoscopic rasterization, optical warp, and shutter actuation (`05_Rendering_Engine` and `10_Device_Abstraction_Layer`) |
| **Workspace Placement** | Head-locked, body-locked, and world-locked zone arbitration; window/volume sizing, collision avoidance against physical walkways, layout persistence | Sandboxed app process lifecycle, UI widget trees, and multimodal input fusion (`02_Application_and_Interaction_Framework`) |
| **Modality Presentation** | Selecting flat high-contrast 2D schematic panels vs. anchored 3D directional overlays based on task type, alignment confidence, and clutter budget | Raw CAD/P&ID parsing (`08_Information_System`), AI reasoning (`07_AI_Context_Engine`), and PBR/vector drawing (`05_Rendering_Engine`) |
| **Alerts & Notifications** | Spatializing system notifications, safety warnings, and step alerts in peripheral or target-linked non-obstructive zones | Hardware acoustic mixing (`10_Device_Abstraction_Layer`) and physical lockout verification (`11_Security_Privacy_and_Safety`) |
| **Operator Profiles & Multitasking** | Role-based shell profiles (inspection, maintenance, training, command), workspace snapshots, rapid task switching | Biometric/badge authentication and cryptographic role binding (`09_Platform_Services`) |

### Quality-of-Service, Latency, and Offline Guarantees

- **Shell Arbitration Latency**: Mode-transition directives and urgent safety-alert spatialization dispatch across the Plane B to Plane A boundary within one display frame interval (`< 16 ms` at nominal cadence), ensuring safety-driven AR fallback or alert cues never queue behind background Plane C cognitive workloads.
- **Clutter-Budget Determinism**: Enforces a hard central-fovea transparency and surface-density ceiling so unobstructed physical line-of-sight is preserved along active travel vectors and around inspected machinery.
- **Offline-First Continuity**: Workspace snapshots, role profiles, boundary safety grids, and anchored panel bindings persist locally through `09_Platform_Services` (`LocalFirstEncryptedStorageService`), enabling full shell operation in air-gapped facilities, subterranean tunnels, or orbital modules without network connectivity.

---

## 3. How It Works Top-to-Bottom

`01_SpatialOS_Experience_Layer` operates as a continuous closed-loop spatial arbitration pipeline spanning Plane C (session/AI context), Plane B (workspace geometry and world topology), the Cross-Cutting Governance Plane (`11_Security_Privacy_and_Safety`), and the Plane B -> Plane A boundary feeding `05_Rendering_Engine`.

### 3.1 Startup, Donning, and Profile Initialization

When the operator dons the headset, `10_Device_Abstraction_Layer` (`ComputeNeuralAndPowerGovernor`) detects skin/proximity contact via the `environmental thermal and proximity sensor` and signals session readiness through `09_Platform_Services`. `09_Platform_Services` (`IdentityRoleAndSessionService`) authenticates the wearer and supplies an active role credential to `MultitaskingAndProfileCoordinator`. Simultaneously, `03_Spatial_Runtime` (`SensorFusionOdometryEngine` and `CoordinateFrameHierarchyManager`) establishes `HeadsetBodyFrame` (Level 1) and `LocalOdometryFrame` (Level 2).

`SpatialShellCompositor` initializes in a safety-first **Unoccluded See-Through / Pass-Through Safe State** (`optical dimming and shutter component` disengaged) while `03_Spatial_Runtime` and `06_Perception_Engine` scan immediate surroundings and relocalize against `PersistentAnchorFrame` (Level 3) or `FacilityWorldFrame` (Level 4) if present. Once local structural planes and free-space corridors are available from `04_World_Model` and `06_Perception_Engine`, `MultitaskingAndProfileCoordinator` restores the operator's role-appropriate spatial workspace—for example, a low-clutter diagnostic HUD and schematic dock for maintenance technicians, or a multi-panel situational board for mission command.

### 3.2 AR / MR / VR / XR Continuum State Machine & Safety Interlocks

`SpatialShellCompositor` governs transitions across four canonical visual reality states:

| State | Physical Light & Pass-Through Behavior | Allowed Operating Contexts | Mandatory Exit / Interlock Conditions |
|---|---|---|---|
| **AR Optical / Minimal Overlay** | Direct optical see-through (`optical dimming and shutter component` transparent) or zero-latency raw pass-through with sparse world-anchored vectors | Walking, active machinery inspection, hazardous industrial zones, active lockout/tagout repair | Default fallback state on any safety or tracking fault |
| **MR Blended Workspace** | Real-world pass-through combined with occlusion-aware 3D twins, cutaway overlays, and anchored 2D schematic panels; subtle selective dimming only if permitted | Stationary equipment diagnostics, collaborative twin inspection, guided maintenance | Instantaneous reversion to **AR Minimal Overlay** if hazard proximity or tracking degradation occurs |
| **XR Adaptive Continuum** | Variable real-to-virtual backdrop blending controlled smoothly around physical safety boundaries and persistent anchor zones | Hybrid facility simulation, remote expert spatial walkthroughs in cleared bays | Hard-clamped backdrop opacity near walls, walkways, or moving objects |
| **VR Full Immersion** | Opaque virtual environment with full `optical dimming and shutter component` engagement and virtual boundary safety grid | Stationary cleared training bay or offline simulation room with verified safe perimeter | **Blocked by `11_Security_Privacy_and_Safety`** (`PhysicalSafetyAndLockoutMonitor`) whenever `06` detects proximate hazards, active locomotion, or an open equipment-repair lockout workflow |

Under **Safety Invariant 1 (Fail-Safe Optical & Pass-Through Preservation)**, if `05_Rendering_Engine` reports a compositor stall, `10_Device_Abstraction_Layer` signals a critical thermal throttle, or `03_Spatial_Runtime` enters unrecoverable tracking loss, `SpatialShellCompositor` immediately emits an emergency clear directive across the Plane B -> Plane A boundary. `05` (`RealityBlendingAndPassThroughCompositor`) and `10` (`DisplayAndOpticsController`) disengage the `optical dimming and shutter component` or drop directly to unoccluded raw pass-through so the wearer is never visually blinded.

Under **Safety Invariant 3 (VR & Optical Dimming Hazard-Proximity Interlock)**, `SpatialShellCompositor` queries `11_Security_Privacy_and_Safety` (`PhysicalSafetyAndLockoutMonitor`) before any increase in optical dimming or transition toward VR. If `06_Perception_Engine` (`GazeHandAndUserContextTracker` or `SemanticSegmentationAndObjectDetector`) flags proximate moving machinery, elevated thermal zones, or walkway encroachment, or if `07_AI_Context_Engine` holds an active maintenance lockout workflow, the interlock rejects the dimming/VR transition and triggers a peripheral boundary alert via `SpatialNotificationAndAlertRouter`.

### 3.3 Workspace Frame Binding, Clutter Budgeting, and Adaptive Modality Selection

Every digital surface managed by `VolumetricWorkspaceManager` is explicitly bound to one of three ergonomic attachment classes aligned to the Coordinate Frame Hierarchy:

1. **Head-Locked Critical Strip (`HeadsetBodyFrame`, Level 1)**: Strictly reserved for minimal peripheral indicators—sensor privacy state, critical safety alarms, and low-confidence tracking warnings—positioned outside the central 15-degree foveal cone with damped angular follow to prevent motion sickness.
2. **Body-Locked Companion Belt (`LocalOdometryFrame`, Level 2 with torso-yaw follow)**: Holds portable toolbars, step-progress cards, and active schematic viewers at comfortable arm-reach distance (`0.55 m` to `0.85 m`) during mobile inspection, automatically yielding when the operator leans into a physical equipment bay.
3. **World-Locked Persistent Volumes (`PersistentAnchorFrame`, Level 3 / `FacilityWorldFrame`, Level 4)**: Anchors machine digital twins, cutaway animations, pinned maintenance notes, and large multi-panel diagnostic boards directly to physical rooms, bulkheads, pipes, or workstations.

Before placing or updating any surface, `VolumetricWorkspaceManager` queries `03_Spatial_Runtime` (`RealTimeHitTestAndPhysicsQueryService`) and `04_World_Model` (`EnvironmentReconstructionAndMeshStore`) to ensure panels neither intersect physical walls/equipment nor block walkways.

When `07_AI_Context_Engine` (`ActionVerificationAndSafetyGuardrailGate`) delivers a grounded context packet or verified repair step cue on Plane C + Governance, `AdaptiveModalityPresenter` evaluates three inputs: task modality semantics (dense tabular/schematic data vs. spatial target localization), `03`/`06` pose-alignment confidence bounds, and the remaining visual clutter budget.
- **High-Confidence Spatial Guidance**: `AdaptiveModalityPresenter` projects an occlusion-accurate 3D volumetric highlight or directional vector onto the exact `PersistentAnchorFrame` sub-part (e.g., an isolation valve) while placing a flat, high-contrast 2D panel containing torque tolerances or P&ID excerpts cleanly beside—never over—the component.
- **Safety Invariant 2 (Alignment Confidence & Perceptual-Aliasing Safety Gate)**: In repeating industrial pipe racks, manifold arrays, or spacecraft rack bays where visual aliasing or anchor drift lowers confidence below threshold, `AdaptiveModalityPresenter` immediately suppresses precision 3D target arrows/highlights and switches to an explicit warning state ("Verify Tag / Serial Before Actuation") rendered as a high-contrast 2D verification card until `06` (`FineGrainedPartPoseAndStateEstimator`) confirms fiducial or serial match.

### 3.4 Edge Cases and Degraded Operation

- **Tracking Loss & Relocalization**: On temporary VIO degradation, world-locked panels freeze smoothly in `LocalOdometryFrame` with a subtle desaturation cue and low-confidence badge rather than jumping erratically across the view; once `03_Spatial_Runtime` (`TrackingRecoveryAndDriftCompensator`) completes drift compensation, `VolumetricWorkspaceManager` interpolates panel anchors smoothly back to `PersistentAnchorFrame`.
- **Thermal Throttling**: On advisory thermal pressure from `10` via `09`, `AdaptiveModalityPresenter` sheds decorative ambient shell shaders and non-essential 3D twin animations while preserving legible 2D procedural checklists and essential safety boundaries.
- **Offline / Air-Gapped Operation**: All workspace layouts, boundary grids, and cached schematic panel geometries run seamlessly from encrypted local persistence in `09_Platform_Services` without remote connectivity.

---

## 4. Internal Modules and Specific Responsibilities

`01_SpatialOS_Experience_Layer` comprises exactly five canonical internal modules.

| Module Name | Primary Plane | Managed State | Key Inputs | Key Outputs |
|---|---|---|---|---|
| `SpatialShellCompositor` | Plane B -> Plane A / Governance | Reality-mode state (`AR`, `MR`, `XR`, `VR`), safety boundary grid geometry, optical dimmer target state | Boundary/hazard gates (`11`), tracking health (`03`), mode requests (`02`, `07`), thermal/donning state (`10` via `09`) | AR/MR/VR/XR blend directives and shell boundary primitives to `05` |
| `VolumetricWorkspaceManager` | Plane B / Plane C | Spatial window/volume scene list, frame bindings (Levels 1–4), collision clearance envelopes | App surface descriptors (`02`), hit-tests (`03`), facility meshes (`04`), persisted layouts (`09`) | Positioned, sized 2D/3D surface transforms to `05` and persisted workspace deltas to `09` |
| `AdaptiveModalityPresenter` | Plane C / Plane B -> Plane A | Per-task modality state, visual clutter budget ledger, alignment-confidence suppression flags | Verified repair/context cues (`07`), alignment confidence (`03`, `06`), comfort bounds (`02`) | Selected 2D schematic panel vs. 3D spatial overlay descriptors to `05` |
| `SpatialNotificationAndAlertRouter` | Governance / Plane B | Active alert queue, priority tiers, peripheral anchor slots, acknowledgment states | Safety/lockout alerts (`11`), system/battery/thermal alerts (`09`, `10`), app notifications (`02`), AI cautions (`07`) | Non-obstructive visual alert badges to `05` and spatialized audio cue requests to `09` -> `10` |
| `MultitaskingAndProfileCoordinator` | Plane C / Plane B | Active operator role profile, suspended/active workspace stacks, task-switch snapshots | Authenticated role session (`09`), app lifecycle state (`02`), operator voice/gesture switch intents (`02`) | Role-configured workspace activation directives to `VolumetricWorkspaceManager` and `02` |

### 4.1 `SpatialShellCompositor`
- **Inputs**: Reality-mode transition requests from `MultitaskingAndProfileCoordinator` or `02`, real-time physical safety interlocks from `11_Security_Privacy_and_Safety` (`PhysicalSafetyAndLockoutMonitor`), tracking health and boundary geometry from `03_Spatial_Runtime`, and thermal/compositor stall telemetry from `05_Rendering_Engine` and `10_Device_Abstraction_Layer` (via `09`).
- **Processing Logic**: Executes the deterministic AR/MR/XR/VR continuum state machine; computes physical boundary safety grid activation (fading in protective wireframe grids when the wearer approaches scanned walls, drop-offs, or equipment envelopes); enforces Safety Invariants 1 and 3 by overriding any opaque VR or dimming request whenever hazard proximity, tracking loss, or active lockout repair is asserted.
- **State Managed**: Current shell presentation mode, target `optical dimming and shutter component` attenuation curve, active safety boundary mesh, and emergency pass-through override latch.
- **Outputs**: Blend directives, backdrop opacity curves, and boundary grid primitives sent across the Plane B -> Plane A boundary to `05_Rendering_Engine` (`RealityBlendingAndPassThroughCompositor`).
- **Failure Handling**: On compositor stall, tracking loss, or safety interlock trip, latches immediately to unoccluded pass-through / clear optical state and emits an urgent notification through `SpatialNotificationAndAlertRouter`.

### 4.2 `VolumetricWorkspaceManager`
- **Inputs**: Registered application surface capabilities from `02_Application_and_Interaction_Framework` (`SpatialUIComponentToolkit` and `SpatialApplicationLifecycleManager`), normalized workspace grab/move/resize/pin intents (`02.MultimodalInputFusionEngine`), raycast/containment query results (`03.RealTimeHitTestAndPhysicsQueryService`), physical free-space/walkway geometry (`04.EnvironmentReconstructionAndMeshStore`), and saved layouts (`09.LocalFirstEncryptedStorageService`).
- **Processing Logic**: Resolves surface placement across `HeadsetBodyFrame`, `LocalOdometryFrame`, `PersistentAnchorFrame`, and `FacilityWorldFrame`; prevents floating panels from clipping into physical equipment or obstructing walkways; scales surface angular dimensions automatically with distance to preserve Angular Legibility within ergonomics limits supplied by `02.AccessibilityAndErgonomicsAdapter`.
- **State Managed**: Live spatial workspace graph (panel poses, anchor IDs, z-order/depth priorities, pinning mode, collapse/dock state).
- **Outputs**: Validated surface transforms and bounding regions sent to `05.VolumetricAndVectorPanelRenderer`, plus encrypted layout checkpoints written to `09.LocalFirstEncryptedStorageService`.
- **Failure Handling**: If a `PersistentAnchorFrame` fails to relocalize, falls back to a body-locked companion dock (`LocalOdometryFrame`) with a pending-relocalization marker rather than discarding active inspection panels.

### 4.3 `AdaptiveModalityPresenter`
- **Inputs**: Grounded context packets and verified repair step payloads from `07_AI_Context_Engine` (`ActionVerificationAndSafetyGuardrailGate`), alignment confidence bounds from `03_Spatial_Runtime` and `06_Perception_Engine`, visual clutter budget constraints from `11_Security_Privacy_and_Safety`, and comfort thresholds from `02.AccessibilityAndErgonomicsAdapter`.
- **Processing Logic**: Classifies incoming task payloads into presentation archetypes: (a) **Direct Spatial Guidance** (3D animated tool vectors, fastener sequence highlights, fluid-flow arrows bound to equipment sub-parts), (b) **Auxiliary High-Contrast 2D Reference** (P&IDs, wiring tables, torque tolerances rendered as crisp vector panels offset beside the equipment), or (c) **Hybrid Split Presentation**. Continuously tallies active central-fovea pixel coverage against the clutter budget, collapsing secondary overlays when visual density peaks. Enforces **Safety Invariant 2** by suppressing precision 3D pointers whenever alignment confidence drops below safety thresholds.
- **State Managed**: Active modality allocation map, per-zone clutter utilization score, and confidence-suppression latch per anchored equipment node.
- **Outputs**: Structured presentation descriptors (2D panel vector sheets, 3D spatial cue bindings, suppression banners) routed to `VolumetricWorkspaceManager` and `05_Rendering_Engine` (`VolumetricAndVectorPanelRenderer`).
- **Failure Handling**: On missing CAD/3D alignment or low confidence, degrades cleanly to a non-ambiguous 2D reference card with explicit manual verification instructions.

### 4.4 `SpatialNotificationAndAlertRouter`
- **Inputs**: Lockout/hazard/privacy alerts from `11_Security_Privacy_and_Safety`, step verification prompts from `07_AI_Context_Engine`, system power/thermal/connectivity alerts from `09_Platform_Services` and `10_Device_Abstraction_Layer`, and sandboxed application notifications from `02_Application_and_Interaction_Framework`.
- **Processing Logic**: Assigns every alert to a strict priority tier (P0 Safety/Hazard Interlock, P1 Repair/Lockout Gate, P2 System Health, P3 Ambient App Notice). Places P0/P1 alerts in peripheral ergonomic brackets with directional spatial audio cues pointing toward the physical hazard or equipment node while guaranteeing zero occlusion of central walkway or machinery line-of-sight. Suppresses P3 notifications automatically during active P0/P1 events or hazardous repair steps.
- **State Managed**: Priority alert queue, suppression policies, acknowledgment timers, and spatial anchor bindings for target-linked alerts.
- **Outputs**: Renderable notification badges to `05.VolumetricAndVectorPanelRenderer`, directional audio cue requests via `09.CapabilityBrokerAndServiceBus` to `10.SpatialAudioOutputRouter`, and acknowledgment events back to `07` and `11`.
- **Failure Handling**: If spatial anchor resolution fails for a target-linked P0/P1 alert, promotes the alert to a fixed peripheral `HeadsetBodyFrame` safety banner with non-spatialized redundant audio chime.

### 4.5 `MultitaskingAndProfileCoordinator`
- **Inputs**: Authenticated operator identity and role claims from `09.IdentityRoleAndSessionService`, application lifecycle capabilities from `02.SpatialApplicationLifecycleManager`, task-switch voice/gesture commands from `02.MultimodalInputFusionEngine`, and physical context switches (e.g., entering a new facility zone) from `04_World_Model`.
- **Processing Logic**: Loads role-tailored shell profiles—**Inspection** (wide field-of-view clarity, quick defect-tagging dock), **Maintenance/Repair** (locked step-by-step procedural rail, schematic dock, strict clutter/VR interlocks), **Training** (sandboxed twin overlays, XR continuum enabled in cleared bays), and **Command** (multi-asset world overview, team status board). Preserves suspended task contexts as serialized workspace snapshots so technicians can switch seamlessly between equipment manuals, remote diagnostics, and active repair checklists without losing anchor bindings.
- **State Managed**: Active operator profile schema, task-stack history, per-role default clutter and modality preferences.
- **Outputs**: Profile policy parameters to `SpatialShellCompositor`, `AdaptiveModalityPresenter`, and `SpatialNotificationAndAlertRouter`; workspace snapshot restore/suspend commands to `VolumetricWorkspaceManager` and `02.SpatialApplicationLifecycleManager`.
- **Failure Handling**: If a role profile fails integrity verification or session authorization lapses, reverts immediately to a minimal read-only safety shell pending re-authentication in `09`.

---

## 5. Connections to Other Subsystems and Components

All cross-subsystem interactions adhere strictly to the Plane A/B/C isolation model and the Cross-Subsystem Data-Contract & Plane Matrix.

| Peer Subsystem | Peer Canonical Modules | Direction | Execution Plane & Transport | Exchanged Data / Contract |
|---|---|---|---|---|
| [02. Application & Interaction Framework](../02_Application_and_Interaction_Framework/02_Application_and_Interaction_Framework.md) | `SpatialApplicationLifecycleManager`, `SpatialUIComponentToolkit`, `MultimodalInputFusionEngine`, `AccessibilityAndErgonomicsAdapter` | Bidirectional | Plane B (Typed Event Stream via `09.CapabilityBrokerAndServiceBus`) | Inbound surface requests, comfort constraints, fused workspace grab/pin/switch intents; outbound focus grants, workspace bounds, profile policies |
| [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md) | `CoordinateFrameHierarchyManager`, `PersistentSpatialAnchorService`, `RealTimeHitTestAndPhysicsQueryService`, `SensorFusionOdometryEngine` | Inbound | Plane B (High-Priority Event Stream) | Live frame transforms (Levels 1–4), anchor relocalization status, raycast placement hits, tracking quality & confidence bounds |
| [04. World Model](../04_World_Model/04_World_Model.md) | `EnvironmentReconstructionAndMeshStore`, `SpatialEntityGraphStore` | Inbound | Plane B / Plane C | Scanned structural meshes, walkway free-space corridors, equipment bounding envelopes, facility zone transitions |
| [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md) | `RealityBlendingAndPassThroughCompositor`, `VolumetricAndVectorPanelRenderer`, `StereoscopicFrameScheduler` | Outbound (commands) / Inbound (stall status) | Plane B -> Plane A Boundary | Adaptive 2D/3D workspace surfaces, shell boundary grid, AR/MR/VR/XR blend directives, suppression flags; inbound compositor health |
| [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md) | `SemanticSegmentationAndObjectDetector`, `FineGrainedPartPoseAndStateEstimator`, `GazeHandAndUserContextTracker` | Inbound | Plane B | Physical hazard proximity, equipment part alignment confidence bounds, operator gaze fixation zones |
| [07. AI Context Engine](../07_AI_Context_Engine/07_AI_Context_Engine.md) | `ActionVerificationAndSafetyGuardrailGate`, `MultimodalSpatialContextAssembler` | Inbound (cues) / Outbound (ack) | Plane C + Governance | Grounded context packets, verified repair step cues, caution overlays in `PersistentAnchorFrame`; outbound step/alert acknowledgments |
| [08. Information System](../08_Information_System/08_Information_System.md) | `SpatialMarkupAndAnnotationBinder`, `VersionedKnowledgeAndMediaVault` | Indirect via `07` / Plane C | Plane C | Verified schematic/manual excerpts and pinned annotation descriptors packaged for 2D/3D modality presentation |
| [09. Platform Services](../09_Platform_Services/09_Platform_Services.md) | `IdentityRoleAndSessionService`, `LocalFirstEncryptedStorageService`, `CapabilityBrokerAndServiceBus` | Bidirectional | Plane C (Transactional Bus) | Authenticated role profiles, encrypted workspace persistence, typed bus routing, audio alert forwarding to `10` |
| [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) | `ComputeNeuralAndPowerGovernor`, `SpatialAudioOutputRouter`, `DisplayAndOpticsController` | Indirect via `05` and `09` | Plane C (telemetry) / Plane A via `05` | Inbound battery/thermal/donning advisory via `09`; outbound audio alert cues via `09`; optical dimmer actuation via `05` |
| [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) | `PhysicalSafetyAndLockoutMonitor`, `SpatialPrivacyZoneAndRedactionEnforcer`, `PermissionBoundaryAndConsentManager`, `TamperEvidentAuditAndComplianceLogger` | Governance Gate (Bidirectional) | Cross-Cutting Governance Plane | VR/dimming hazard interlocks, visual clutter ceiling, privacy indicator state, lockout status, safety override audit events |
| [12. Developer Ecosystem](../12_Developer_Ecosystem/12_Developer_Ecosystem.md) | `SpatialOSSDKAndInterfaceContracts`, `HeadsetSimulatorAndSyntheticWorldHarness` | Indirect via `02` | Design-Time / Simulation | App workspace placement capabilities and comfort rules exposed via `02` runtime primitives |

---

## 6. Required Devices, Sensors, and Components

Although `01_SpatialOS_Experience_Layer` executes above the hardware layer, its shell decisions, ergonomic placement, and safety interlocks depend directly on physical headset hardware accessed strictly through `10_Device_Abstraction_Layer` and upstream Plane A/B services—never via direct driver calls.

| Canonical Generic Hardware Term | Connection Path to `01` | Signal / Output Role in `01_SpatialOS_Experience_Layer` | Timing & Isolation Boundary |
|---|---|---|---|
| `headset optical display assembly` | `01` -> `05.VolumetricAndVectorPanelRenderer` / `05.RealityBlendingAndPassThroughCompositor` -> `10.DisplayAndOpticsController` | Presents final stereoscopic 2D schematic panels, 3D guidance overlays, shell boundary grids, and alerts to left/right eyes | Driven strictly on Plane A by `05`/`10` at display refresh rate; `01` submits declarative surfaces across Plane B -> Plane A boundary |
| `optical dimming and shutter component` | `01.SpatialShellCompositor` -> `05.RealityBlendingAndPassThroughCompositor` -> `10.DisplayAndOpticsController` (gated by `11`) | Modulates physical ambient light transmission across AR, MR, XR, and VR states | Hardware interlock enforced by `11` and `10`; forced clear within one frame on fault or hazard proximity |
| `pass-through imaging camera` | `10.HeadsetSensorAcquisitionDriverHost` -> `05.RealityBlendingAndPassThroughCompositor` (gated by `01` blend directives and `11`) | Supplies real-world binocular color imagery for MR/XR shell backdrops and fail-safe raw pass-through | Raw pixels remain inside `10`/`05`/`11` enclave; `01` receives zero raw camera frames |
| `world-tracking camera` & `inertial measurement unit` | `10.HeadsetSensorAcquisitionDriverHost` -> `03.SensorFusionOdometryEngine` -> `01.VolumetricWorkspaceManager` | Establishes `HeadsetBodyFrame`, `LocalOdometryFrame`, and `PersistentAnchorFrame` stability for workspace anchoring | High-rate IMU/camera fusion stays on Plane A in `10`/`03`; `01` consumes pose/confidence at Plane B cadence |
| `active depth sensor` | `10.HeadsetSensorAcquisitionDriverHost` -> `06.RealTimeMeshAndPlaneExtractor` -> `04` / `03` -> `01.VolumetricWorkspaceManager` | Provides metric structural surfaces and walkway geometry so shell panels avoid physical collisions and occlusion errors | Isolated inside `10`/`06`; `01` consumes abstracted mesh bounds and hit-test distances |
| `eye-gaze tracking sensor` | `10.BiometricAndInteractionHardwareBridge` -> `06.GazeHandAndUserContextTracker` -> `02` & `01.AdaptiveModalityPresenter` | Identifies central foveal region for clutter-budget gating and gaze-assisted workspace focus | Raw ocular images remain in `11` enclave; `01` receives normalized gaze fixation targets only |
| `hand-tracking optical sensor` & `spatial microphone array` | `10.BiometricAndInteractionHardwareBridge` -> `06` -> `02.MultimodalInputFusionEngine` -> `01.VolumetricWorkspaceManager` / `01.MultitaskingAndProfileCoordinator` | Drives natural workspace grab, pin, resize, and voice profile/task-switch intents | Enclave-gated in `11`/`06`; `01` receives typed normalized intents from `02` |
| `spatial audio transducer` | `01.SpatialNotificationAndAlertRouter` -> `09.CapabilityBrokerAndServiceBus` -> `10.SpatialAudioOutputRouter` | Emits directional head-tracked P0/P1 safety chimes and peripheral alert localization cues | Audio synthesis and HRTF mixing execute in `10` using `HeadsetBodyFrame` |
| `environmental thermal and proximity sensor` & `power and thermal management component` | `10.ComputeNeuralAndPowerGovernor` -> `09.CapabilityBrokerAndServiceBus` -> `01.SpatialShellCompositor` / `01.SpatialNotificationAndAlertRouter` | Signals headset donning/doffing for session start/lock and thermal/battery budgets for clutter shedding and safety warnings | Asynchronous telemetry via `09` on Plane C; critical thermal triggers immediate fail-safe dimming clear |
| `hardware sensor privacy indicator` | `11.PermissionBoundaryAndConsentManager` -> `01.SpatialNotificationAndAlertRouter` (redundant shell badge) | Mirrors hardwired capture status into the peripheral `HeadsetBodyFrame` shell strip for wearer awareness | Physical indicator is hardwired in `10`/`11`; `01` displays an informational mirror badge only |

---

## 7. Architecture and Data-Flow Diagrams

### Diagram A: Internal Module & Peer Interface Architecture

```mermaid
flowchart TD
    subgraph SG_Peers_In ["Inbound Peer Subsystems and Governance"]
        P09["09 IdentityRoleAndSessionService and LocalFirstEncryptedStorageService"]
        P07["07 ActionVerificationAndSafetyGuardrailGate"]
        P02["02 SpatialUIComponentToolkit and MultimodalInputFusionEngine"]
        P03["03 CoordinateFrameHierarchyManager and RealTimeHitTestAndPhysicsQueryService"]
        P04["04 EnvironmentReconstructionAndMeshStore"]
        P06["06 GazeHandAndUserContextTracker and SemanticSegmentationAndObjectDetector"]
        P11["11 PhysicalSafetyAndLockoutMonitor and SpatialPrivacyZoneAndRedactionEnforcer"]
    end

    subgraph SG_01 ["01 SpatialOS Experience Layer"]
        M1["SpatialShellCompositor"]
        M2["VolumetricWorkspaceManager"]
        M3["AdaptiveModalityPresenter"]
        M4["SpatialNotificationAndAlertRouter"]
        M5["MultitaskingAndProfileCoordinator"]
    end

    subgraph SG_Out ["Plane B to Plane A Target and Audio Path"]
        P05A["05 RealityBlendingAndPassThroughCompositor"]
        P05B["05 VolumetricAndVectorPanelRenderer"]
        P10A["10 SpatialAudioOutputRouter via 09 CapabilityBrokerAndServiceBus"]
        P10B["10 DisplayAndOpticsController"]
    end

    P09 -->|"Authenticated Role and Saved Layouts"| M5
    P09 -->|"Persisted Anchor Layouts"| M2
    P02 -->|"App Surfaces and Workspace Intents"| M2
    P02 -->|"Task Switch Intents"| M5
    P03 -->|"Frames Levels 1 to 4 and Hit Tests"| M2
    P03 -->|"Tracking Quality and Boundary State"| M1
    P04 -->|"Walkways and Equipment Envelopes"| M2
    P06 -->|"Hazard Proximity and Alignment Confidence"| M1
    P06 -->|"Gaze Fixation and Confidence Bounds"| M3
    P07 -->|"Verified Repair Cues and Context"| M3
    P07 -->|"Caution Alerts"| M4
    P11 -->|"VR and Dimming Hazard Interlocks"| M1
    P11 -->|"Clutter Budget and Lockout Alerts"| M4

    M5 -->|"Role Shell Policy"| M1
    M5 -->|"Workspace Stack Activation"| M2
    M5 -->|"Modality Preferences"| M3
    M3 -->|"Selected 2D Panels and 3D Overlays"| M2
    M1 -->|"AR MR VR XR Blend Directives"| P05A
    M2 -->|"Positioned 2D and 3D Surfaces"| P05B
    M4 -->|"Non-Obstructive Alert Badges"| P05B
    M4 -->|"Directional Alert Audio Cue"| P10A
    P05A -->|"Dimmer and Pass-Through Commands"| P10B
    P05B -->|"Stereoscopic Frame Layers"| P10B
```

### Diagram B: Safety-Interlocked Mode Transition & Adaptive Repair Presentation Flow

```mermaid
sequenceDiagram
    participant P06 as "06 Perception Engine"
    participant P07 as "07 AI Context Engine"
    participant P11 as "11 Security Privacy Safety"
    participant M3 as "01 AdaptiveModalityPresenter"
    participant M1 as "01 SpatialShellCompositor"
    participant M2 as "01 VolumetricWorkspaceManager"
    participant M4 as "01 SpatialNotificationAndAlertRouter"
    participant P05 as "05 Rendering Engine"
    participant P10 as "10 Device Abstraction Layer"

    P07->>M3: Deliver verified repair step cue and target PersistentAnchorFrame
    P06->>M3: Report 6DoF part pose alignment confidence
    alt Alignment confidence below threshold
        M3->>M2: Suppress 3D target arrow and emit 2D serial verification card
        M4->>P05: Place peripheral low-confidence verification banner
    else Alignment confidence verified
        M3->>M2: Select 3D valve highlight plus non-obstructive 2D torque panel
        M2->>P05: Submit collision-checked transforms on Plane B to Plane A boundary
    end

    Note over M1,P11: Operator or app requests opaque VR or heavy optical dimming
    M1->>P11: Query PhysicalSafetyAndLockoutMonitor hazard and lockout state
    P06->>P11: Report proximate moving machinery and active repair zone
    P11-->>M1: Deny VR and optical dimming via Hazard-Proximity Interlock
    M1->>P05: Enforce AR minimal overlay and clear optical dimmer directive
    M4->>P05: Display peripheral P0 safety interlock notice without central occlusion
    M4->>P10: Trigger directional safety chime via 09 CapabilityBrokerAndServiceBus
    P05->>P10: Command DisplayAndOpticsController to keep optical dimming disengaged
```
