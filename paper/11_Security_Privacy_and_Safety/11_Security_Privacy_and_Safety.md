# 11. Security, Privacy and Safety (`11_Security_Privacy_and_Safety`)

**Parent Document:** [SpatialOS Master Architecture](../00_SpatialOS_Master_Architecture.md)  
**Architectural Layer:** Layer 11 — Cross-Cutting Governance, Enclave Isolation & Physical Safety  
**Execution Planes:** Cross-Cutting Governance Plane (inline enforcement across Plane A, Plane B, and Plane C)

---

## 1. Why the Subsystem Exists

A dedicated spatial computing headset operates simultaneously as a high-bandwidth environmental scanner, a biometric sensing instrument strapped to the wearer's head, and an optical mediator between human vision and hazardous physical surroundings. Traditional operating system security models designed for handheld panels or stationary workstations fail catastrophically when applied to spatial headset goggles because they omit three physical-world realities:

1. **Continuous Unfiltered Environmental and Biometric Capture**: Unlike an occasional handheld photograph, a spatial headset continuously captures wide-field world imagery, metric depth geometry, ocular gaze vectors, pupil dynamics, articulated hand kinematics, and beamformed room acoustics. Without hardware-backed enclave containment and automated spatial redaction, any compromised application, plugin, or facility synchronization stream could exfiltrate bystanders' faces, confidential control screens, proprietary machinery designs, or the operator's involuntary biometric responses.
2. **Optical Blindness and Spatial Misregistration Hazards**: In industrial maintenance, pipe manifolds, aerospace assembly, or pressurized station modules, the headset wearer stands physically adjacent to live electrical panels, moving actuators, trip hazards, and confined walkways. A frozen pass-through compositor, excessive VR opacity or optical dimming, visual HUD clutter obscuring a walkway, or a misaligned AR overlay pointing at the wrong valve in a repeating rack can cause severe physical injury or equipment damage.
3. **Adversarial Physical Inputs and Unverified Procedures**: Because SpatialOS reasons over scanned signage, equipment labels, uploaded manuals, and third-party plugins, maliciously crafted text on physical tags or corrupted document revisions could attempt to manipulate AI repair guidance into bypassing lockout/tagout preconditions or skipping torque/pressure verifications.

`11_Security_Privacy_and_Safety` exists as a non-bypassable Cross-Cutting Governance Plane spanning Planes A, B, and C. It enforces sensor enclave boundaries, bystander and facility privacy redaction, cryptographic operator consent, physical safety interlocks, and tamper-evident compliance auditing across every SpatialOS subsystem.

---

## 2. What It Does

`11_Security_Privacy_and_Safety` governs data isolation, capability authorization, physical wearer protection, and forensic accountability without owning core tracking, rendering, or AI planning algorithms.

### Core Responsibilities

| Governance Domain | Owned by `11_Security_Privacy_and_Safety` | Coordinated Peer Responsibility |
|---|---|---|
| **Raw Sensor Enclave Containment** | Enforcing hardware-isolated memory boundaries around raw camera, depth, gaze, hand, and microphone buffers; blocking untrusted apps and network egress. | Driver buffer acquisition ([10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md)) and feature/intent extraction ([03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md), [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md)). |
| **Spatial Privacy Redaction** | Defining `FacilityWorldFrame` and `PersistentAnchorFrame` privacy zones; masking faces, screens, and classified assets prior to storage, sharing, or AI assembly. | Field report generation ([08. Information System](../08_Information_System/08_Information_System.md)), context assembly ([07. AI Context Engine](../07_AI_Context_Engine/07_AI_Context_Engine.md)), and sync deltas ([09. Platform Services](../09_Platform_Services/09_Platform_Services.md)). |
| **Capability & Consent Enforcement** | Authorizing granular spatial, document, and AI capabilities; managing explicit operator consent flows; verifying `hardware sensor privacy indicator` electrical integrity. | Identity authentication and service-bus routing ([09. Platform Services](../09_Platform_Services/09_Platform_Services.md)) and inter-app intent mediation ([02. Application and Interaction Framework](../02_Application_and_Interaction_Framework/02_Application_and_Interaction_Framework.md)). |
| **Physical Safety & Lockout Interlocks** | Enforcing AR visual-clutter ceilings, walkway visibility preservation, fail-safe optical bypass triggers, alignment-confidence suppression, VR/dimming hazard interlocks, and lockout/tagout precondition gates. | Optical dimming control ([10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md)), compositor blending ([05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md)), shell transitions ([01. SpatialOS Experience Layer](../01_SpatialOS_Experience_Layer/01_SpatialOS_Experience_Layer.md)), and AI procedural guardrails ([07. AI Context Engine](../07_AI_Context_Engine/07_AI_Context_Engine.md)). |
| **Tamper-Evident Audit Logging** | Maintaining cryptographic hash-chained logs of grants, overrides, AI guidance payloads, safety-tag state transitions, and technician confirmations. | Encrypted local-first storage and non-LWW safety replication ([09. Platform Services](../09_Platform_Services/09_Platform_Services.md)). |

### Governance Guarantees

- **Zero Raw Sensor Leakage**: Applications authored via [12. Developer Ecosystem](../12_Developer_Ecosystem/12_Developer_Ecosystem.md) and third-party plugins hosted in [09. Platform Services](../09_Platform_Services/09_Platform_Services.md) never receive raw pixel, depth, ocular, or microphone buffers. They receive only abstracted, capability-scoped semantic outputs, gaze intent rays, or post-redaction snapshots.
- **Safety-First Determinism**: Safety interlocks operate inline on Plane A/B fast paths with pre-allocated state registers so physical hazard protection never waits on Plane C cloud connectivity or AI reasoning queues.
- **Offline Enforcement Integrity**: Privacy redaction classifiers, lockout state machines, capability policy caches, and audit-chain signing keys operate fully on-device during air-gapped or disconnected field maintenance.

---

## 3. How It Works Top-to-Bottom

`11_Security_Privacy_and_Safety` enforces policy through five sequential and parallel governance gates embedded into SpatialOS runtime pipelines.

### 3.1 Enclave Sensor Containment and Privacy Indicator Verification

From power-on, `RawSensorFeedIsolationGate` configures memory-isolation pages within `headset compute unit` so buffers populated by `10_Device_Abstraction_Layer` (`HeadsetSensorAcquisitionDriverHost` and `BiometricAndInteractionHardwareBridge`) are mapped solely into trusted system enclaves hosting `03_Spatial_Runtime` (`SensorFusionOdometryEngine`) and `06_Perception_Engine` (`VisualInertialAndDepthPreprocessingPipeline` and `GazeHandAndUserContextTracker`).

1. **Audio and Biometric Narrowing**: `BiometricAndInteractionHardwareBridge` routes beamformed `spatial microphone array` streams through `RawSensorFeedIsolationGate` exclusively to `06.GazeHandAndUserContextTracker` for on-device wake-word and speech-to-intent extraction. Raw ambient audio and raw ocular images are discarded inside volatile enclave memory immediately after feature extraction unless an explicitly consented, post-redaction diagnostic session is active.
2. **Hardwired Indicator Loopback**: `PermissionBoundaryAndConsentManager` continuously polls the electrical loopback state of `hardware sensor privacy indicator` reported by `10_Device_Abstraction_Layer`. If optical capture, depth emission, or acoustic recording is active without corresponding indicator illumination—or if indicator state changes without an authorized capability grant—the manager commands `10_Device_Abstraction_Layer` to sever sensor bias rails and records a tamper fault.

### 3.2 Spatial Privacy Zone Enforcement and Pre-Persistence Redaction

Whenever an operator captures an inspection photo, saves a room scan, shares a spatial markup, or triggers `07_AI_Context_Engine` context assembly:

1. **Geofenced Privacy Boundaries**: `SpatialPrivacyZoneAndRedactionEnforcer` evaluates the headset's `PersistentAnchorFrame` and `FacilityWorldFrame` coordinates against policy-defined restricted zones (such as cleanrooms, classified vaults, or operator rest areas). Inside restricted zones, environmental mesh export, world-anchor sharing, and camera capture are suspended or masked to structural silhouettes only.
2. **Inline Semantic Redaction**: Before `08_Information_System` (`MediaCaptureAndFieldReportGenerator`) persists imagery, before `09_Platform_Services` (`SpatialSynchronizationAndConflictResolver`) replicates deltas, and before `07_AI_Context_Engine` (`MultimodalSpatialContextAssembler`) builds a remote or local reasoning packet, `SpatialPrivacyZoneAndRedactionEnforcer` masks detected human faces, live display monitors, badge credentials, and flagged confidential equipment regions.

### 3.3 Physical Safety, Optical Fail-Safes, and Hazard Interlocks

`PhysicalSafetyAndLockoutMonitor` operates continuously across Plane A and Plane B to enforce all four Safety-Critical Failure-Mode Invariants:

1. **Fail-Safe Optical & Pass-Through Preservation (Invariant 1)**: Jointly with `10.DisplayAndOpticsController` and `05.RealityBlendingAndPassThroughCompositor`, the monitor tracks compositor frame heartbeat, thermal state, and `03` tracking lock. Any compositor stall, critical thermal throttle, or unrecoverable tracking loss during MR, VR, or dimmed-AR operation immediately trips the hardware bypass, disengaging `optical dimming and shutter component` or dropping to unoccluded raw pass-through.
2. **Alignment Confidence & Perceptual-Aliasing Safety Gate (Invariant 2)**: In visually repetitive industrial pipe racks, breaker bays, or station bulkheads, `03.PersistentSpatialAnchorService` and `06.FineGrainedPartPoseAndStateEstimator` emit explicit 6DoF pose confidence intervals. When confidence falls below threshold or perceptual aliasing ambiguity is detected among adjacent identical components, `PhysicalSafetyAndLockoutMonitor` instructs `05.VolumetricAndVectorPanelRenderer` to suppress precision target arrows or render an explicit low-confidence caution state, and blocks `07.ActionVerificationAndSafetyGuardrailGate` from confirming hazardous repair steps until visual tag, serial number, or fiducial verification passes.
3. **VR & Optical Dimming Hazard-Proximity Interlock (Invariant 3)**: Whenever `06_Perception_Engine` detects proximate physical hazards, moving equipment, elevated edges, or active equipment-repair lockout workflows, `PhysicalSafetyAndLockoutMonitor` asserts a hard interlock blocking `01.SpatialShellCompositor` and `05.RealityBlendingAndPassThroughCompositor` from entering opaque VR or heavy optical dimming. Simultaneously, it enforces AR visual-clutter budgets with `01.AdaptiveModalityPresenter` so overlays never occlude walkways, ladders, or physical warning indicators.
4. **Lockout/Tagout Precondition & Atomic Checkpoint Enforcement (Invariant 4)**: Before an operator can advance to hazardous maintenance steps (such as opening pressurized valves or high-voltage cabinets), `PhysicalSafetyAndLockoutMonitor` verifies physical and procedural lockout/tagout preconditions alongside `07.ActionVerificationAndSafetyGuardrailGate`. Active lockout states are atomically checkpointed in `09.LocalFirstEncryptedStorageService`, and `09.SpatialSynchronizationAndConflictResolver` is constrained to reject Last-Write-Wins overwrites on safety lockouts, hazard tags, and superseded manual revisions.

### 3.4 Adversarial Input Hygiene and Tamper-Evident Auditing

To satisfy Adversarial Input Hygiene requirements, `PermissionBoundaryAndConsentManager` and `PhysicalSafetyAndLockoutMonitor` enforce strict trust-tier separation: OCR text, equipment labels, uploaded field notes, and third-party plugin outputs arriving via `06`, `08`, or `09` are tagged as untrusted data payloads. `07.MultimodalSpatialContextAssembler` isolates untrusted text from system policy prompts, ensuring external strings can never alter safety thresholds, capability scopes, or lockout states.

Every capability grant, operator biometric/PIN consent confirmation, redaction execution, AI-emitted repair instruction, safety interlock trip, and technician step sign-off is hashed into an append-only cryptographic chain by `TamperEvidentAuditAndComplianceLogger` and stored inside `09.LocalFirstEncryptedStorageService`.

---

## 4. Internal Modules and Specific Responsibilities

`11_Security_Privacy_and_Safety` comprises exactly five canonical internal modules forming a complete defense-in-depth governance plane.

### Module Summary Table

| Canonical Module | Enforcement Scope | Key Peer Consumers / Partners | Primary Responsibilities |
|---|---|---|---|
| `RawSensorFeedIsolationGate` | Plane A / B Enclave Boundary | `10`, `03`, `06`, `09` | Isolates raw camera, depth, gaze, hand, and microphone buffers inside trusted enclaves; blocks untrusted app and network access. |
| `SpatialPrivacyZoneAndRedactionEnforcer` | Plane B / C Data Hygiene | `04`, `06`, `07`, `08`, `09` | Enforces spatial geofenced privacy zones and masks faces, screens, and sensitive assets prior to persistence, sync, or AI assembly. |
| `PermissionBoundaryAndConsentManager` | Cross-Plane Access Control | `02`, `07`, `08`, `09`, `10` | Enforces least-privilege spatial/document/AI capability policies, operator consent dialogs, and `hardware sensor privacy indicator` integrity. |
| `PhysicalSafetyAndLockoutMonitor` | Plane A / B / C Physical Safety | `01`, `03`, `05`, `06`, `07`, `09`, `10` | Enforces AR visual-clutter ceilings, walkway visibility, fail-safe optical bypass, aliasing confidence gates, VR/dimming interlocks, and lockout preconditions. |
| `TamperEvidentAuditAndComplianceLogger` | Cross-Plane Forensics | `01`, `02`, `07`, `08`, `09`, `10` | Generates cryptographically chained, signed audit records of capabilities, AI guidance, step confirmations, and safety overrides. |

### 4.1 `RawSensorFeedIsolationGate`

- **Inputs**: Physical ring-buffer memory descriptors from `10.HeadsetSensorAcquisitionDriverHost` and `10.BiometricAndInteractionHardwareBridge`, plus memory-mapping requests from `03_Spatial_Runtime`, `06_Perception_Engine`, and `09_Platform_Services`.
- **Processing Logic**: Programs hardware memory-protection tables to bind raw `world-tracking camera`, `pass-through imaging camera`, `active depth sensor`, `eye-gaze tracking sensor`, `hand-tracking optical sensor`, and `spatial microphone array` pages solely to signed `03` and `06` enclave contexts; gates beamformed audio delivery to `06.GazeHandAndUserContextTracker`; drops all raw buffer references once derived features are extracted.
- **State Managed**: Active enclave page tables, sensor stream lease tokens, and zero-egress network filter flags.
- **Outputs**: Enclave-authorized stream handles for `03` and `06`, plus violation traps routed to `TamperEvidentAuditAndComplianceLogger`.
- **Failure Handling**: On any unauthorized memory-read attempt or enclave boundary fault, revokes the offending app/plugin token immediately via `09.CapabilityBrokerAndServiceBus` and `02.SpatialApplicationLifecycleManager`.

### 4.2 `SpatialPrivacyZoneAndRedactionEnforcer`

- **Inputs**: Current `PersistentAnchorFrame` / `FacilityWorldFrame` pose from `03_Spatial_Runtime`, semantic detection masks (faces, displays, badges, restricted equipment) from `06_Perception_Engine`, privacy-zone boundary definitions from `04_World_Model` / `09_Platform_Services`, and outbound payloads from `07`, `08`, and `09`.
- **Processing Logic**: Evaluates spatial containment inside privacy zones; applies irreversible pixel/mesh masking or attribute stripping on inspection imagery, point clouds, and context packets before they exit the local volatile enclave.
- **State Managed**: Cached facility privacy-zone polygons in `FacilityWorldFrame`, active redaction policy profiles (standard industrial, cleanroom, classified), and redaction verification checksums.
- **Outputs**: Redacted media artifacts to `08.MediaCaptureAndFieldReportGenerator`, sanitized context inputs to `07.MultimodalSpatialContextAssembler`, and privacy-cleared world deltas to `09.SpatialSynchronizationAndConflictResolver`.
- **Failure Handling**: Fails closed—if the redaction classifier is throttled or unavailable inside an active privacy zone, outbound media capture, sync delta emission, and remote AI offload are blocked until classification resumes.

### 4.3 `PermissionBoundaryAndConsentManager`

- **Inputs**: Operator identity/role assertions from `09.IdentityRoleAndSessionService`, capability requests from `02.InterAppIntentAndCapabilityBroker` and `09.CapabilityBrokerAndServiceBus`, plugin manifests from `09.PluginAndExtensionLifecycleHost`, and `hardware sensor privacy indicator` electrical loopback telemetry from `10.BiometricAndInteractionHardwareBridge`.
- **Processing Logic**: Evaluates role-based access rules (operator, inspector, supervisor, certifier) and spatial scope bounds (e.g., granting read access to a single machine's schematics without exposing facility-wide maps); triggers explicit spatial consent prompts via `01.SpatialNotificationAndAlertRouter` for elevated actions (external AI offload, persistent recording, remote expert view); continuously validates indicator electrical parity.
- **State Managed**: Signed capability lease table, session consent ledger, and privacy-indicator parity watchdog state.
- **Outputs**: Cryptographic capability tokens consumed by `09.CapabilityBrokerAndServiceBus`, `07`, `08`, and `02`; hardware rail shutdown signals to `10` on indicator mismatch.
- **Failure Handling**: Defaults to deny on expired tokens, ambiguous role identity, or unverified plugin signatures; indicator mismatch triggers immediate capture rail cut and high-priority operator alert.

### 4.4 `PhysicalSafetyAndLockoutMonitor`

- **Inputs**: Compositor heartbeat and thermal state from `05` and `10`; pose/anchor alignment confidence bounds from `03.PersistentSpatialAnchorService` and `06.FineGrainedPartPoseAndStateEstimator`; proximity hazard and walkway detections from `06.GazeHandAndUserContextTracker` and `06.SemanticSegmentationAndObjectDetector`; AR overlay density metrics from `01.AdaptiveModalityPresenter`; proposed repair actions from `07.ActionVerificationAndSafetyGuardrailGate`; persisted safety tags from `09.LocalFirstEncryptedStorageService`.
- **Processing Logic**: Runs deterministic safety state machines enforcing all four invariants:
  - **Optical Fail-Safe**: Commands `10.DisplayAndOpticsController` to disengage dimming or switch to raw pass-through on stall, thermal fault, or tracking loss.
  - **Aliasing & Confidence Gate**: Suppresses high-precision part callouts and blocks hazardous step sign-off when `03`/`06` confidence falls below threshold until fiducial/serial confirmation passes.
  - **Hazard-Proximity & Clutter Gate**: Blocks `01`/`05` transitions to opaque VR or deep dimming near physical hazards or during active repair lockouts; caps HUD fill-factor and preserves clear central/lower walkway corridors.
  - **Lockout/Tagout & Adversarial Gate**: Verifies isolation preconditions and non-LWW safety-tag integrity; prevents untrusted physical OCR text or third-party plugin data from altering safety rules.
- **State Managed**: Active lockout/tagout state machine (synchronized atomically with `07` Procedural Workflow Memory and `09` encrypted storage), real-time hazard proximity flags, and optical-mode ceiling.
- **Outputs**: Hard interlock overrides to `01.SpatialShellCompositor`, `05.RealityBlendingAndPassThroughCompositor`, `07.ActionVerificationAndSafetyGuardrailGate`, and `10.DisplayAndOpticsController`; non-LWW safety-tag conflict constraints to `09.SpatialSynchronizationAndConflictResolver`.
- **Failure Handling**: Any internal monitor fault or ambiguous sensor confidence automatically drops the headset to maximum environmental visibility (AR transparent or raw pass-through) and places hazardous repair steps into safe-hold.

### 4.5 `TamperEvidentAuditAndComplianceLogger`

- **Inputs**: Security, privacy, AI-guidance, and safety state events from all four sibling modules in `11`, `07.ActionVerificationAndSafetyGuardrailGate`, `08.MediaCaptureAndFieldReportGenerator`, `09.IdentityRoleAndSessionService`, and `02.InterAppIntentAndCapabilityBroker`.
- **Processing Logic**: Canonicalizes event records with monotonic timestamps, operator role identifiers, `PersistentAnchorFrame` target IDs, and equipment revision hashes; chains each entry using cryptographic digests and signs blocks with headset hardware-protected keys.
- **State Managed**: Current cryptographic chain head, monotonic sequence counter, and un-synced audit segment queue.
- **Outputs**: Signed, append-only audit segments persisted in `09.LocalFirstEncryptedStorageService` and replicated via `09.SpatialSynchronizationAndConflictResolver` to facility compliance vaults when connectivity permits.
- **Failure Handling**: Reserves protected non-volatile ring capacity so normal operational logs cannot evict critical safety lockout overrides, privacy-indicator tamper faults, or hazardous repair confirmations.

---

## 5. Connections to Other Subsystems and Components

`11_Security_Privacy_and_Safety` hooks inline into every execution plane through `09.CapabilityBrokerAndServiceBus` and dedicated Plane A/B safety interlock paths.

| Interacting Subsystem & Module | Plane & Frame | Governance Interaction |
|---|---|---|
| [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) (`HeadsetSensorAcquisitionDriverHost`, `BiometricAndInteractionHardwareBridge`, `DisplayAndOpticsController`) | Governance + Plane A (`SensorFrame` / `HeadsetBodyFrame`) | Enforces raw buffer enclave isolation; verifies `hardware sensor privacy indicator` electrical loopback; executes instant fail-safe optical dimming disengage / raw pass-through bypass. |
| [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md) (`VisualInertialAndDepthPreprocessingPipeline`, `FineGrainedPartPoseAndStateEstimator`, `GazeHandAndUserContextTracker`) | Governance + Plane B (`HeadsetBodyFrame` / `PersistentAnchorFrame`) | Supplies enclave-gated sensor and beamformed audio feeds; consumes hazard-proximity, face/screen redaction masks, and alignment confidence bounds; tags OCR/scanned labels as untrusted data. |
| [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md) (`SensorFusionOdometryEngine`, `PersistentSpatialAnchorService`) | Plane A / B (`LocalOdometryFrame` / `PersistentAnchorFrame`) | Grants enclave access to `world-tracking camera` + IMU streams; consumes tracking-loss alerts and anchor relocalization confidence bounds to trigger safety gates. |
| [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md) (`RealityBlendingAndPassThroughCompositor`, `VolumetricAndVectorPanelRenderer`) | Plane A / B (`LocalOdometryFrame` / `PersistentAnchorFrame`) | Enforces VR/dimming hazard interlocks, compositor stall fail-safes, and low-confidence overlay suppression/caution rendering. |
| [01. SpatialOS Experience Layer](../01_SpatialOS_Experience_Layer/01_SpatialOS_Experience_Layer.md) (`SpatialShellCompositor`, `AdaptiveModalityPresenter`, `SpatialNotificationAndAlertRouter`) | Plane B / C | Enforces AR visual-clutter budgets, preserves real-world walkway visibility, blocks opaque VR shell modes near hazards, and routes consent/safety alerts. |
| [02. Application and Interaction Framework](../02_Application_and_Interaction_Framework/02_Application_and_Interaction_Framework.md) (`SpatialApplicationLifecycleManager`, `InterAppIntentAndCapabilityBroker`) | Plane B | Enforces app manifest capability scopes, isolates untrusted apps from raw sensors, and revokes misbehaving apps. |
| [07. AI Context Engine](../07_AI_Context_Engine/07_AI_Context_Engine.md) (`MultimodalSpatialContextAssembler`, `ActionVerificationAndSafetyGuardrailGate`, `MultiTierMemoryOrchestrator`) | Plane C + Governance (`PersistentAnchorFrame`) | Enforces redaction and untrusted-input hygiene on context packets; co-verifies lockout preconditions and aliasing confidence prior to guidance emission; audits AI outputs. |
| [08. Information System](../08_Information_System/08_Information_System.md) (`MediaCaptureAndFieldReportGenerator`, `VersionedKnowledgeAndMediaVault`) | Plane C (`PersistentAnchorFrame`) | Enforces pre-persistence redaction on field reports and revision-mismatch/untrusted-plugin hygiene on uploaded manuals. |
| [09. Platform Services](../09_Platform_Services/09_Platform_Services.md) (`CapabilityBrokerAndServiceBus`, `LocalFirstEncryptedStorageService`, `SpatialSynchronizationAndConflictResolver`, `IdentityRoleAndSessionService`, `PluginAndExtensionLifecycleHost`) | Plane C + Governance (`FacilityWorldFrame`) | Binds role-based capability enforcement across the service bus; atomically checkpoints lockout states; enforces non-LWW safety-tag conflict priority; sandboxes plugins; stores signed audit chains. |
| [04. World Model](../04_World_Model/04_World_Model.md) (`SpatialEntityGraphStore`, `WorldDiffAndSynchronizationEngine`) | Plane B / C (`FacilityWorldFrame`) | Defines spatial privacy zones in the world graph and enforces non-LWW safety/hazard tag preservation during world synchronization. |
| [12. Developer Ecosystem](../12_Developer_Ecosystem/12_Developer_Ecosystem.md) (`AppPackagingCertificationAndPluginRegistry`) | Build / Certification Gate | Supplies privacy, clutter, optical-safety, and lockout compliance rules enforced during automated app and plugin certification. |

---

## 6. Required Devices, Sensors, and Components

Although `11_Security_Privacy_and_Safety` is a pure software and firmware governance subsystem, every invariant it enforces binds directly to physical hardware components accessed through `10_Device_Abstraction_Layer`.

| Canonical Generic Hardware Component | Governance Role in `11_Security_Privacy_and_Safety` | Timing & Isolation Boundary |
|---|---|---|
| `hardware sensor privacy indicator` | Physical, non-spoofable optical cue coupled to camera, depth, and microphone power rails; polled continuously by `PermissionBoundaryAndConsentManager`. | Hardwired rail feedback; any software/hardware state mismatch immediately cuts sensor bias power. |
| `world-tracking camera` & `pass-through imaging camera` | Raw high-bandwidth optical buffers confined inside `RawSensorFeedIsolationGate`; pass-through feed also serves as unoccluded hardware fail-safe route. | Zero app/network memory mapping; raw frames destroyed after `03`/`06` enclave processing or redaction. |
| `active depth sensor` | Raw metric depth confined inside `RawSensorFeedIsolationGate`; supplies real-time proximity obstacles to `PhysicalSafetyAndLockoutMonitor` via `06`. | Enclave-locked; hardware eye-safe emitter limits verified against thermal telemetry. |
| `eye-gaze tracking sensor` & `hand-tracking optical sensor` | Sensitive biometric imagery confined inside `RawSensorFeedIsolationGate`; only normalized gaze vectors and skeletal gestures exit to `06`/`02`. | Strict volatile-only raw frame retention; explicit consent required for diagnostic capture. |
| `spatial microphone array` | Raw multi-capsule acoustics contained in `RawSensorFeedIsolationGate`; only noise-suppressed beamformed stream reaches `06` wake-word/intent tracker. | Hardwired indicator active whenever microphone bias is powered; ambient audio never stored unconsented. |
| `optical dimming and shutter component` | Controlled via `PhysicalSafetyAndLockoutMonitor` interlocks: blocked from heavy dimming near physical hazards (Invariant 3) and forced transparent on fail-safe trip (Invariant 1). | Sub-frame hardware release path bypassing stalled Plane B/C software queues. |
| `headset optical display assembly` | Displays mandatory safety caution banners, low-confidence suppression indicators, and fail-safe unoccluded pass-through when rendering faults occur. | Guaranteed unoccluded walkway corridor enforced by visual-clutter budget checks. |
| `headset compute unit` | Provides hardware memory-isolation enclaves, protected key storage for `TamperEvidentAuditAndComplianceLogger`, and dedicated watchdog timers. | Hardware MMU/enclave separation between untrusted apps (`02`/`09` plugins) and trusted `03`/`06`/`11` kernels. |
| `environmental thermal and proximity sensor` & `power and thermal management component` | Triggers thermal fail-safe optical bypass before optic/skin limits are breached and reserves brownout power to flush atomic lockout checkpoints and audit logs. | Dedicated telemetry interrupt path independent of Plane C workload queues. |
| `low-latency wireless transceiver` | Strictly isolated from raw sensor enclaves; `SpatialPrivacyZoneAndRedactionEnforcer` and `PermissionBoundaryAndConsentManager` gate all outbound sync frames via `09`. | Supports facility air-gap enforcement and cryptographic transport verification. |

---

## 7. Architecture and Data-Flow Diagrams

### Diagram A — Cross-Cutting Governance Plane & Internal Module Architecture

```mermaid
flowchart TD
    subgraph SG_Hardware ["Headset Hardware and Enclave Boundary"]
        HW_Sensors["world-tracking, pass-through, depth, gaze, hand, spatial microphone array"]
        HW_Indicator["hardware sensor privacy indicator"]
        HW_Dimmer["optical dimming and shutter component and headset optical display assembly"]
    end

    subgraph SG_Sec ["11 Security Privacy and Safety - Cross-Cutting Governance Plane"]
        SEC_Iso["RawSensorFeedIsolationGate - Enclave Memory Containment"]
        SEC_Redact["SpatialPrivacyZoneAndRedactionEnforcer - Zone and Semantic Masking"]
        SEC_Perm["PermissionBoundaryAndConsentManager - Capability and Indicator Verification"]
        SEC_Safe["PhysicalSafetyAndLockoutMonitor - Clutter, Aliasing, Hazard, and Lockout Gate"]
        SEC_Audit["TamperEvidentAuditAndComplianceLogger - Hash-Chained Signed Logs"]
    end

    subgraph SG_Planes ["SpatialOS Subsystems Across Planes A B C"]
        S10_DAL["10 Device Abstraction Layer"]
        S03_06["03 Spatial Runtime and 06 Perception Engine"]
        S01_05["01 Experience Layer and 05 Rendering Engine"]
        S07_08["07 AI Context Engine and 08 Information System"]
        S02_09["02 App Framework and 09 Platform Services"]
    end

    HW_Sensors -->|"Raw Buffers via 10"| S10_DAL
    S10_DAL -->|"Enclave Page Registration"| SEC_Iso
    HW_Indicator <-->|"Rail Loopback Parity"| SEC_Perm
    SEC_Iso -->|"Enclave-Only Access"| S03_06
    SEC_Iso -->|"Gated Beamformed Audio"| S03_06

    S03_06 -->|"Confidence Bounds and Hazard Proximity"| SEC_Safe
    S03_06 -->|"Face Screen and Zone Detections"| SEC_Redact
    SEC_Redact -->|"Sanitized Payloads"| S07_08
    SEC_Redact -->|"Privacy-Cleared Deltas"| S02_09

    S02_09 -->|"Capability and Plugin Requests"| SEC_Perm
    SEC_Perm -->|"Verified Tokens"| S07_08
    SEC_Perm -->|"Rail Cut on Mismatch"| S10_DAL

    SEC_Safe -->|"VR Dimming and Clutter Interlocks"| S01_05
    SEC_Safe -->|"Lockout and Confidence Gates"| S07_08
    SEC_Safe -->|"Fail-Safe Optical Bypass"| S10_DAL
    S10_DAL -->|"Unoccluded Display or Transparent Optics"| HW_Dimmer

    SEC_Iso -->|"Enclave Faults"| SEC_Audit
    SEC_Redact -->|"Redaction Proofs"| SEC_Audit
    SEC_Perm -->|"Grants and Consents"| SEC_Audit
    SEC_Safe -->|"Lockout and Override Events"| SEC_Audit
    SEC_Audit -->|"Signed Chain Segments"| S02_09
```

### Diagram B — Perceptual-Aliasing, Hazard Interlock & Privacy-Gated Repair Flow

```mermaid
sequenceDiagram
    participant PE06 as "06 Perception Engine"
    participant SR03 as "03 Spatial Runtime"
    participant SEC11 as "11 Security Privacy and Safety"
    participant AI07 as "07 AI Context Engine"
    participant RE05 as "05 Rendering and 01 Experience"
    participant PS09 as "09 Platform Services"

    PE06->>SEC11: "Report part alignment confidence proximity hazard and OCR text"
    SR03->>SEC11: "Report PersistentAnchorFrame confidence and tracking state"
    SEC11->>AI07: "Mark scanned OCR text as untrusted data and enforce redaction"

    alt "Low Alignment Confidence or Repeating-Pipe Aliasing Detected"
        SEC11->>RE05: "Suppress precision target arrow and show caution state"
        SEC11->>AI07: "Block hazardous repair step until fiducial or serial check passes"
    else "Verified Alignment and Proximate Physical Hazard Active"
        SEC11->>RE05: "Enforce VR and optical dimming interlock plus walkway clutter budget"
        SEC11->>AI07: "Verify lockout preconditions against non-LWW safety tags"
        AI07->>RE05: "Present verified step panel and occluded highlight"
        SEC11->>PS09: "Atomically checkpoint lockout state and signed audit log"
    end
```
