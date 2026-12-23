# 07. AI Context Engine (`07_AI_Context_Engine`)

> **Master Document Reference**: [SpatialOS Master Architecture](../00_SpatialOS_Master_Architecture.md)  
> **Execution Plane**: Plane C — Cognitive, Knowledge & Persistence Plane (with Governance Gate integration across Plane B and Cross-Cutting Security, Privacy & Safety Plane)  
> **Primary Coordinate Frames**: `PersistentAnchorFrame` (Level 3) and `FacilityWorldFrame` (Level 4), correlated with `HeadsetBodyFrame` (Level 1) for operator attention and proximity

---

## 1. Why the Subsystem Exists

Dedicated spatial headset computing places an autonomous intelligent assistant directly inside the operator's line of sight while they inspect or repair complex physical systems—industrial compressors, pressurized pipe manifolds, electrical switchgear, or spacecraft station modules. Conventional conversational AI systems fail catastrophically in this setting for four structural reasons:

1. **Absence of Metric Spatial Grounding**: A general-purpose language model operating solely on text prompts cannot distinguish between two physically adjacent valves on a manifold, verify whether the headset wearer is looking at Valve V-104 or Valve V-105, or anchor a directional turn cue onto a specific fastener in `PersistentAnchorFrame` coordinates.
2. **Perceptual Aliasing and Drift Hazards**: In repeating industrial racks, symmetrical turbine housings, or modular space-station corridors, geometric and visual similarity creates perceptual aliasing. Without explicit alignment confidence bounds from [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md) and [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md), an unguarded AI overlay can instruct an operator to open a live pressurized line instead of the isolated bypass line.
3. **Stateless Session Amnesia During Long-Horizon Workflows**: Equipment maintenance spans tens of minutes to multiple shifts, frequently interrupted by headset battery swaps, thermal standby, or facility network dropouts. An AI subsystem lacking persistent, atomically checkpointed procedural workflow memory would reset to Step 1 after a reboot, creating dangerous re-execution of already-completed isolation or torque steps.
4. **Adversarial Prompt Injection from the Physical Environment**: A spatial headset continuously scans labels, warning placards, maintenance tags, uploaded contractor notes, and external plugin telemetry. If scanned physical text or third-party documents are concatenated directly into reasoning prompts without structural trust isolation, malicious or malformed text in the physical world can hijack instruction planning and bypass lockout safety rules.

`07_AI_Context_Engine` exists to solve these failures by decoupling **spatial perception** ([06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md)), **world representation** ([04. World Model](../04_World_Model/04_World_Model.md)), and **document persistence** ([08. Information System](../08_Information_System/08_Information_System.md)) from **context assembly, multi-tier memory orchestration, pluggable reasoning, and deterministic safety verification**. If this subsystem were omitted or merged into raw perception or UI layers, SpatialOS would lose both real-time motion-to-photon isolation (Plane A would stall on heavy inference) and verifiable safety gating before guidance reaches the wearer's eyes.

---

## 2. What It Does

`07_AI_Context_Engine` serves as the grounded cognitive orchestrator of SpatialOS. Its core responsibilities and capability boundaries are defined below:

### Core Responsibilities
- **Multimodal Context Assembly**: Fuses operator eye-gaze fixation targets, hand-interaction intent, enclave-extracted voice queries, live equipment part poses and gauge readings, World Model topological relationships, and active workflow state into bounded, permission-checked context packets.
- **Multi-Tier Memory Orchestration**: Manages bounded Tier-1 Working and Episodic Spatial Memory (short-horizon session observations with deterministic eviction), links to Tier-2 Semantic World Memory in [04. World Model](../04_World_Model/04_World_Model.md), governs Tier-3 Procedural Workflow Memory (stateful step graphs with atomic checkpointing), and indexes Tier-4 Document Knowledge references in [08. Information System](../08_Information_System/08_Information_System.md).
- **Pluggable Model-Agnostic Reasoning**: Dispatches inference tasks across on-device models running on the `neural acceleration component` (low-latency, offline-capable) and authorized edge or remote reasoning endpoints via [09. Platform Services](../09_Platform_Services/09_Platform_Services.md) without locking SpatialOS to any single model architecture or vendor.
- **Equipment Inspection and Repair Planning**: Diagnoses observed physical anomalies (pressure drops, valve misalignments, thermal hotspots, corroded fasteners) against verified schematics and Standard Operating Procedures (SOPs), emitting interactive 3D and 2D spatial guidance payloads.
- **Deterministic Action Verification and Safety Gating**: Cross-checks every AI-generated instruction, torque or pressure tolerance, alignment confidence bound, and lockout precondition against verified manual baselines and [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) before any guidance cue is rendered.

### Explicit Boundary Delegations
| Concern | Owned by `07_AI_Context_Engine` | Explicitly Delegated To |
|---|---|---|
| Sensor frame capture, 6DoF part pose estimation, gauge OCR, and speech-to-intent extraction | Consumes structured detections, confidence bounds, and sanitized intents | [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md) and [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) |
| Persistent 3D meshes, anchor transforms, and physical topology graph storage | Queries active entities and reads topological paths | [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md) and [04. World Model](../04_World_Model/04_World_Model.md) |
| Document ingestion, serial/revision validation, and spatial markup persistence | Requests hybrid retrievals and registers inspection findings | [08. Information System](../08_Information_System/08_Information_System.md) |
| Encrypted disk storage, atomic checkpoint commit, and wireless transport | Emits checkpoint transactions and offload requests | [09. Platform Services](../09_Platform_Services/09_Platform_Services.md) |
| Visual rendering, occlusion solving, and AR/MR/VR display blending | Emits typed guidance directives and spatial target references | [01. SpatialOS Experience Layer](../01_SpatialOS_Experience_Layer/01_SpatialOS_Experience_Layer.md) and [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md) |
| Raw sensor enclave containment, privacy redaction, and physical lockout enforcement | Submits plans for mandatory policy verification and lockout checks | [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) |

### QoS, Latency, and Offline Guarantees
- **Plane Isolation**: All cognitive inference runs asynchronously on Plane C and never shares locks or thread pools with Plane A pose/reprojection loops.
- **Offline Continuity**: On-device reasoning, Tier-1/Tier-3 memory, and cached SOP evaluation remain 100% operational in air-gapped or disconnected facilities.
- **Latency Targets**: Context assembly and Tier-1 lookup complete within tens of milliseconds; local neural inference delivers initial guidance within sub-second interactive budgets, while multi-step remote edge synthesis streams progressively with explicit status indicators.

---

## 3. How It Works Top-to-Bottom

`07_AI_Context_Engine` operates as a closed-loop, verifiable cognitive pipeline spanning trigger ingestion, context grounding, memory synchronization, reasoning dispatch, safety gating, and spatial guidance emission.

### 3.1 Trigger Ingestion and Multimodal Grounding
1. **Trigger Acquisition**: Execution begins on any of three Plane B/C events arriving through `CapabilityBrokerAndServiceBus` in [09. Platform Services](../09_Platform_Services/09_Platform_Services.md): (a) an operator multimodal query from `MultimodalInputFusionEngine` in [02. Application and Interaction Framework](../02_Application_and_Interaction_Framework/02_Application_and_Interaction_Framework.md) combining eye-gaze fixation, hand gesture, and extracted voice intent; (b) an equipment anomaly or state-change event from `FineGrainedPartPoseAndStateEstimator` in [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md); or (c) a step-completion confirmation during an active maintenance workflow.
2. **Spatial Privacy & Redaction Pre-Check**: Before any visual crop, OCR text snippet, or spatial coordinate enters context assembly, `SpatialPrivacyZoneAndRedactionEnforcer` in [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) strips masked privacy zones, bystander faces, restricted screens, and classified equipment identifiers.
3. **Topological & Twin Grounding**: `MultimodalSpatialContextAssembler` resolves the operator's gaze target and proximity relative to `PersistentAnchorFrame` entities in [04. World Model](../04_World_Model/04_World_Model.md) (`SpatialEntityGraphStore`, `DigitalTwinAndPartAlignmentRegistry`, and `SpatialRelationshipAndTopologyEngine`), capturing upstream/downstream relationships such as `feeds_fluid_to`, `electrically_isolates`, `obstructs_access_to`, and `annotated_by`.

### 3.2 Adversarial Input Hygiene & Trust Partitioning
Every token entering `MultimodalSpatialContextAssembler` is tagged with an immutable provenance class prior to serialization into the reasoning context packet:
- **Trusted System Policy & Verified SOP Constraints**: Originates exclusively from signed OS policy descriptors and revision-verified knowledge units returned by [08. Information System](../08_Information_System/08_Information_System.md).
- **Authenticated Operator Intent**: Originates from `IdentityRoleAndSessionService` ([09. Platform Services](../09_Platform_Services/09_Platform_Services.md)) bound sessions via `MultimodalInputFusionEngine` ([02. Application and Interaction Framework](../02_Application_and_Interaction_Framework/02_Application_and_Interaction_Framework.md)).
- **Untrusted Environmental & External Data**: Physical labels, placards, serial OCR strings scanned by [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md), free-text technician annotations in [08. Information System](../08_Information_System/08_Information_System.md), and external telemetry payloads from `PluginAndExtensionLifecycleHost` ([09. Platform Services](../09_Platform_Services/09_Platform_Services.md)).

Untrusted fields are isolated inside explicit non-executable data envelopes. No scanned label, uploaded document paragraph, or plugin string can modify reasoning system directives, escalate session role permissions, suppress lockout checks, or alter tolerance thresholds enforced by `ActionVerificationAndSafetyGuardrailGate`.

### 3.3 Multi-Tier Memory Orchestration & Atomic Checkpointing
`MultiTierMemoryOrchestrator` maintains strict separation across four memory tiers while enforcing bounded headset resource consumption:
- **Tier 1 — Working & Episodic Spatial Memory**: Stores a rolling, time-bounded and capacity-bounded window of recent gaze fixations, inspected part identifiers, voice queries, and transient perception observations in `LocalOdometryFrame` and `PersistentAnchorFrame`. When memory pressure or retention ceilings are reached, deterministic eviction removes the oldest unpinned episodic entries first, while preserving active task anchors and safety-pinned observations (`§4.7.2` compliance). Privacy retention timers automatically purge raw episodic traces when the operator exits a restricted zone or ends a session.
- **Tier 2 — Semantic World Memory (Linked)**: Read-only transactional references into [04. World Model](../04_World_Model/04_World_Model.md) (`SpatialEntityGraphStore` and `SpatialRelationshipAndTopologyEngine`) providing durable facility and equipment topology without duplicating facility-scale meshes inside `07_AI_Context_Engine`.
- **Tier 3 — Procedural Workflow Memory**: Holds the stateful directed step graph for active inspection and repair procedures, including verified preconditions, completed step timestamps, measured values (torque, voltage, pressure), active safety lockouts, and pending operator confirmations. Every state transition (step start, measurement capture, lockout engagement, step completion) triggers an **atomic checkpoint transaction** committed to `LocalFirstEncryptedStorageService` in [09. Platform Services](../09_Platform_Services/09_Platform_Services.md) before the guidance overlay advances. If the headset experiences a battery swap, thermal shutdown, or software restart, `MultiTierMemoryOrchestrator` restores the exact verified step and active lockouts upon re-authentication and anchor relocalization without resetting to Step 1 (`§4.6` Invariant 4).
- **Tier 4 — Document Knowledge Links (Linked)**: Version-pinned pointers to manuals, P&IDs, wiring diagrams, and spatial markups retrieved from `VersionedKnowledgeAndMediaVault` and `HybridSemanticAndGraphRetriever` in [08. Information System](../08_Information_System/08_Information_System.md).

### 3.4 Pluggable Reasoning Routing & Degraded Modes
`PluggableReasoningAndPlannerCore` evaluates task complexity, current network connectivity from `SpatialSynchronizationAndConflictResolver` ([09. Platform Services](../09_Platform_Services/09_Platform_Services.md)), thermal/power headroom from `ComputeNeuralAndPowerGovernor` ([10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md)), and data classification from [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md):
- **On-Device Execution Mode**: Default for low-latency guidance, air-gapped environments, classified facilities, or elevated wireless link latency. Executes quantized spatial reasoning models directly on the `neural acceleration component`.
- **Authorized Edge/Facility Offload Mode**: Used only when permitted by security classification, network health (`Online` link state), and battery thermal policy. Dispatches redacted, context-minimized reasoning packets through `CapabilityBrokerAndServiceBus` and `SpatialSynchronizationAndConflictResolver` ([09. Platform Services](../09_Platform_Services/09_Platform_Services.md)) over encrypted transport to a local facility edge node or approved remote cluster.
- **Thermal Throttling & Offline Fallback**: If the `environmental thermal and proximity sensor` or `power and thermal management component` signals thermal throttling, or if the wireless link transitions to `Degraded` or `Air-Gapped`, `PluggableReasoningAndPlannerCore` seamlessly downgrades from speculative multi-branch diagnostics to deterministic SOP state-machine evaluation and compact on-device inference without interrupting active repair guidance.

### 3.5 Alignment-Confidence Gating, Verification & Guidance Emission
Before `EquipmentInspectionAndRepairAgent` emits a guidance payload to [01. SpatialOS Experience Layer](../01_SpatialOS_Experience_Layer/01_SpatialOS_Experience_Layer.md):
1. **Perceptual-Aliasing & Confidence Check (`§4.6` Invariant 2)**: `ActionVerificationAndSafetyGuardrailGate` inspects the 6DoF pose covariance and classification confidence from [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md) and [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md). If alignment confidence falls below the part's geometric clearance threshold—or if neighboring identical valves, breakers, or pipe flanges trigger a perceptual-aliasing flag—the gate **suppresses precision spatial arrows** and emits a mandatory visual verification prompt requiring the operator to align a fiducial marker, read a stamped serial tag, or confirm distinctive upstream topology before any hazardous step can proceed.
2. **Tolerance & Lockout Cross-Check**: Every numeric value (pressure limit, torque specification, voltage threshold) and isolation dependency (`electrically_isolates`, `feeds_fluid_to`) proposed by the reasoning model is deterministically cross-checked against revision-verified facts from [08. Information System](../08_Information_System/08_Information_System.md) and active lockout rules in `PhysicalSafetyAndLockoutMonitor` ([11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md)). Any hallucinated or out-of-revision parameter causes immediate rejection and fallback to the literal verified manual excerpt.
3. **VR/Dimming Lockout Interlock Coordination (`§4.6` Invariant 3)**: While a Tier-3 repair workflow involving physical equipment or active lockouts is running, `ActionVerificationAndSafetyGuardrailGate` asserts an active-repair flag to `PhysicalSafetyAndLockoutMonitor` ([11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md)), blocking [01. SpatialOS Experience Layer](../01_SpatialOS_Experience_Layer/01_SpatialOS_Experience_Layer.md) and [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md) from entering opaque VR or heavy optical dimming.
4. **Guided Overlay & Audit Commit**: Verified guidance payloads flow to `AdaptiveModalityPresenter` and `SpatialNotificationAndAlertRouter` ([01. SpatialOS Experience Layer](../01_SpatialOS_Experience_Layer/01_SpatialOS_Experience_Layer.md)) for occlusion-accurate rendering in [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md). Every operator confirmation is logged to `TamperEvidentAuditAndComplianceLogger` ([11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md)) and persisted to [08. Information System](../08_Information_System/08_Information_System.md).

---

## 4. Internal Modules and Specific Responsibilities

`07_AI_Context_Engine` comprises five canonical internal modules operating across Plane C and the Governance boundary.

| Canonical Module | Primary Responsibility | Key Inputs | Managed State | Key Outputs | Failure & Fallback Behavior |
|---|---|---|---|---|---|
| `MultimodalSpatialContextAssembler` | Builds permission-checked, trust-partitioned context packets fusing live perception, gaze/voice intent, World Model topology, and retrieved manuals | Gaze/hand/voice intents (`02`/`06`), part poses & confidence (`03`/`06`), World Model entities (`04`), redacted snippets (`11`) | Active context window descriptors and provenance tags | Trust-partitioned Context Packet (`Plane C`) | Drops unredacted payloads; isolates untrusted OCR/plugin text; emits minimal safe context on partial sensor loss |
| `MultiTierMemoryOrchestrator` | Orchestrates bounded Tier-1 Working/Episodic memory eviction, Tier-2/Tier-4 graph/doc references, and atomic Tier-3 Procedural Workflow checkpointing | Context events, step confirmations (`02`), measurements (`06`), persisted checkpoints (`09`) | Bounded Tier-1 ring store and Tier-3 Procedural Step Graph | Restored workflow state, episodic recall slices, atomic checkpoint writes (`09`) | Deterministic oldest-unpinned Tier-1 eviction; halts step advance if atomic Tier-3 write to `09` fails |
| `PluggableReasoningAndPlannerCore` | Routes inference across on-device neural models and authorized edge/cloud engines without vendor lock-in | Context Packet, memory slices, thermal/link telemetry (`09`/`10`) | Active model adapter bindings and inference budget state | Candidate diagnostic hypotheses and repair plan graphs | Falls back seamlessly from remote edge to local `neural acceleration component` or deterministic SOP rules |
| `EquipmentInspectionAndRepairAgent` | Executes domain reasoning for complex equipment (machines, pipes, station modules), producing step-by-step spatial guidance | Candidate plans, verified manual units & markups (`08`), active Tier-3 step state | Active inspection/repair session state and step dependency cursor | Structured spatial guidance directives (`Plane C`) and field observation drafts (`08`) | Requests additional multi-angle scan or technician visual check when diagnostic evidence is ambiguous |
| `ActionVerificationAndSafetyGuardrailGate` | Deterministic safety gate enforcing perceptual-aliasing checks, serial/revision alignment, tolerance bounds, and lockout preconditions | Proposed guidance (`EquipmentInspectionAndRepairAgent`), pose confidence (`03`/`06`), verified tolerances (`08`), lockout rules (`11`) | Verification verdicts, active-repair interlock state, confidence thresholds | Approved guidance to `01`, suppression flags, audit records (`11`) | Blocks unverified steps, suppresses low-confidence 3D arrows, enforces serial/fiducial confirmation before unlocking |

### 4.1 `MultimodalSpatialContextAssembler`
- **Inputs**: Normalized multimodal intents from `MultimodalInputFusionEngine` ([02. Application and Interaction Framework](../02_Application_and_Interaction_Framework/02_Application_and_Interaction_Framework.md)), part poses, gauge states, and scanned text from `FineGrainedPartPoseAndStateEstimator` ([06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md)), entity subgraphs from [04. World Model](../04_World_Model/04_World_Model.md), and redaction masks from `SpatialPrivacyZoneAndRedactionEnforcer` ([11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md)).
- **Processing Logic**: Resolves spatial deictic references ("this valve", "the pipe behind this panel") via raycast hit results in `PersistentAnchorFrame`; queries `HybridSemanticAndGraphRetriever` ([08. Information System](../08_Information_System/08_Information_System.md)) for relevant SOPs and prior spatial markups; tags every segment with provenance (`SystemPolicy`, `VerifiedManual`, `OperatorIntent`, `UntrustedEnvironmentalText`, `UntrustedPluginData`).
- **State Managed**: Ephemeral assembly buffers, per-session context token budgets, and active anchor focus sets.
- **Outputs**: Canonical Context Packet transmitted internally on Plane C.
- **Failure Handling**: If `SpatialPrivacyZoneAndRedactionEnforcer` is unavailable or returns an indeterminate mask, assembly halts and refuses to forward visual or OCR crops to any reasoning engine.

### 4.2 `MultiTierMemoryOrchestrator`
- **Inputs**: Context snapshots, step verification confirmations, measured sensor/gauge telemetry, and restored checkpoint records from `LocalFirstEncryptedStorageService` ([09. Platform Services](../09_Platform_Services/09_Platform_Services.md)).
- **Processing Logic**: Maintains Tier-1 Working/Episodic Spatial Memory under strict memory and retention ceilings, evicting expired or low-utility entries deterministically while pinning active task entities and safety alerts. Manages Tier-3 Procedural Workflow Memory as a finite directed acyclic state graph where each node records preconditions, tool/part requirements, isolation states, and measurement bounds. Issues synchronous write-ahead checkpoint requests to `09.LocalFirstEncryptedStorageService` before advancing any workflow cursor.
- **State Managed**: Tier-1 bounded episodic ring, Tier-3 active procedural workflow graph, and pinned safety-tag references.
- **Outputs**: Historical context slices to `PluggableReasoningAndPlannerCore`; durable state transitions to `09.LocalFirstEncryptedStorageService`; session summaries to `08.MediaCaptureAndFieldReportGenerator`.
- **Failure Handling**: If an atomic checkpoint commit fails due to storage fault, the orchestrator blocks transition to the next repair step and alerts the wearer via `01.SpatialNotificationAndAlertRouter`.

### 4.3 `PluggableReasoningAndPlannerCore`
- **Inputs**: Context Packet, Tier-1/Tier-3 memory slices, link-state telemetry from `09.SpatialSynchronizationAndConflictResolver`, and thermal/compute budgets from `10.ComputeNeuralAndPowerGovernor`.
- **Processing Logic**: Abstracts reasoning backends behind an internal planner interface supporting local quantized multimodal models (executing on the `neural acceleration component`), deterministic rule/graph solvers, and optional authorized edge/cloud reasoning nodes. Selects the execution target dynamically based on security classification, latency budget, thermal state, and offline status.
- **State Managed**: Backend health status, latency moving averages, and model capability profiles (without hardcoding any commercial vendor or model).
- **Outputs**: Structured diagnostic hypotheses, root-cause chains across topological links (`feeds_fluid_to`, `electrically_isolates`), and candidate step sequences.
- **Failure Handling**: On remote timeout, link drop, or thermal throttling, transparently re-routes the inference request to the local on-device model or deterministic SOP graph traversal.

### 4.4 `EquipmentInspectionAndRepairAgent`
- **Inputs**: Candidate reasoning outputs, verified manual/schematic units and spatial markups from [08. Information System](../08_Information_System/08_Information_System.md), and active Tier-3 step cursor.
- **Processing Logic**: Translates diagnostic conclusions into concrete spatial inspection and repair workflows tailored to complex machinery, piping networks, electrical cabinets, or spacecraft modules. Associates each step with exact target `PersistentAnchorFrame` sub-parts, required verification criteria (visual gauge check, torque readout, lockout tag placement), and preferred presentation modality (3D cutaway/arrow vs. floating 2D P&ID schematic excerpt).
- **State Managed**: Active diagnostic hypothesis rankings, unresolved sub-part ambiguities, and pending field-observation annotations.
- **Outputs**: Draft spatial guidance payloads sent to `ActionVerificationAndSafetyGuardrailGate`; confirmed inspection records sent to `08.MediaCaptureAndFieldReportGenerator`.
- **Failure Handling**: When sensor observations conflict with expected schematic states (e.g., gauge reads zero while upstream valve reports open), generates a branching verification sub-step rather than guessing.

### 4.5 `ActionVerificationAndSafetyGuardrailGate`
- **Inputs**: Draft guidance payloads, 6DoF alignment covariance and perceptual-aliasing flags from `03.PersistentSpatialAnchorService` and `06.FineGrainedPartPoseAndStateEstimator`, revision-verified tolerances from `08.VersionedKnowledgeAndMediaVault`, and safety lockout states from `11.PhysicalSafetyAndLockoutMonitor`.
- **Processing Logic**: Executes four mandatory invariant checks: (1) **Trust Isolation Check** ensuring no untrusted OCR/plugin text altered tolerances or safety rules; (2) **Alignment & Perceptual-Aliasing Check** comparing spatial uncertainty against inter-part spacing (e.g., adjacent identical valves on a manifold); (3) **Revision & Serial Compatibility Check** confirming manual revision matches the physical unit's verified serial/model; and (4) **Lockout & Hazard Interlock Check** verifying upstream isolation (`electrically_isolates`, `feeds_fluid_to`) and asserting the anti-VR/anti-dimming interlock during active repair.
- **State Managed**: Per-step verification ledger, active safety suppression flags, and fiducial/serial confirmation tokens.
- **Outputs**: Approved guidance cues to `01.AdaptiveModalityPresenter` and `01.SpatialNotificationAndAlertRouter`; lockout interlock assertions to `11.PhysicalSafetyAndLockoutMonitor`; cryptographic verification events to `11.TamperEvidentAuditAndComplianceLogger`.
- **Failure Handling**: Any failed check hard-blocks guidance confirmation, suppresses misleading 3D overlays, and emits an explicit corrective prompt (e.g., requesting close-up serial scan or upstream isolation check).

---

## 5. Connections to Other Subsystems and Components

All cross-subsystem traffic involving `07_AI_Context_Engine` traverses `CapabilityBrokerAndServiceBus` in [09. Platform Services](../09_Platform_Services/09_Platform_Services.md) on Plane C or Governance gates, preserving Plane A motion-to-photon determinism.

| Direction | Peer Subsystem & Canonical Module | Plane & Transport | Contract & Exchanged Data | Security & Safety Hook |
|---|---|---|---|---|
| Inbound | [02. Application and Interaction Framework](../02_Application_and_Interaction_Framework/02_Application_and_Interaction_Framework.md) (`MultimodalInputFusionEngine`) | Plane B to Plane C | Fused gaze fixation, hand gesture, and voice intent triggers | Authenticated session role from `09.IdentityRoleAndSessionService` |
| Inbound | [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md) (`PersistentSpatialAnchorService`) | Plane B | `PersistentAnchorFrame` handles, relocalization state, and anchor covariance bounds | Confidence threshold checked in `ActionVerificationAndSafetyGuardrailGate` |
| Inbound | [04. World Model](../04_World_Model/04_World_Model.md) (`SpatialEntityGraphStore`, `DigitalTwinAndPartAlignmentRegistry`, `SpatialRelationshipAndTopologyEngine`) | Plane B / Plane C | Hierarchical equipment parts, CAD twin bindings, and topological edges (`feeds_fluid_to`, `electrically_isolates`, `obstructs_access_to`) | Read access scoped by active operator role and facility clearance |
| Inbound | [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md) (`FineGrainedPartPoseAndStateEstimator`, `GazeHandAndUserContextTracker`) | Plane B | 6DoF part alignment, gauge/indicator states, scanned text, perceptual-aliasing flags, operator proximity | Enclave-gated via `11.RawSensorFeedIsolationGate`; masked by `11.SpatialPrivacyZoneAndRedactionEnforcer`; OCR tagged Untrusted |
| Bidirectional | [08. Information System](../08_Information_System/08_Information_System.md) (`HybridSemanticAndGraphRetriever`, `SpatialMarkupAndAnnotationBinder`, `VersionedKnowledgeAndMediaVault`, `MediaCaptureAndFieldReportGenerator`) | Plane C | Queries for manuals, P&IDs, tolerances, and spatial markups; serial/revision-verified knowledge units; inspection step log drafts | Non-LWW deprecated/safety-tag priority; serial/model/revision match enforced |
| Bidirectional | [09. Platform Services](../09_Platform_Services/09_Platform_Services.md) (`LocalFirstEncryptedStorageService`, `SpatialSynchronizationAndConflictResolver`, `CapabilityBrokerAndServiceBus`, `PluginAndExtensionLifecycleHost`) | Plane C | Atomic Tier-3 repair checkpoints; encrypted remote edge-reasoning offload; external sensor plugin telemetry | Encrypted local vault; plugin telemetry strictly quarantined as Untrusted data |
| Inbound | [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) (`ComputeNeuralAndPowerGovernor`) | Plane C (telemetry) | Thermal envelope, battery state-of-charge, and `neural acceleration component` scheduling budget | Thermal-aware model scaling prevents display or tracking starvation |
| Bidirectional | [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) (`SpatialPrivacyZoneAndRedactionEnforcer`, `PhysicalSafetyAndLockoutMonitor`, `TamperEvidentAuditAndComplianceLogger`) | Governance Plane | Pre-assembly privacy redaction; lockout precondition checks; active-repair anti-VR interlock; signed audit records | Mandatory inline gates; non-bypassable even on AI failure |
| Outbound | [01. SpatialOS Experience Layer](../01_SpatialOS_Experience_Layer/01_SpatialOS_Experience_Layer.md) (`AdaptiveModalityPresenter`, `SpatialNotificationAndAlertRouter`) | Plane C to Plane B | Verified step-by-step spatial guidance payloads, 3D highlight anchors, 2D schematic callouts, low-confidence warnings | Spatial clutter budget and walkway safety enforced before [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md) |

---

## 6. Required Devices, Sensors, and Components

Although `07_AI_Context_Engine` operates purely in software on Plane C and never directly touches raw hardware registers, every grounded cognitive decision depends on specific generic headset components accessed exclusively through [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) and gated by [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md) and [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md):

| Canonical Generic Component | Role in `07_AI_Context_Engine` Workflows | Signal / Compute Path | Calibration, Timing & Isolation Boundary |
|---|---|---|---|
| `neural acceleration component` | Executes quantized local multimodal reasoning, context embedding, and offline SOP inference without stalling graphics or tracking | Scheduled via `10.ComputeNeuralAndPowerGovernor` under Plane C budgets | Strictly isolated from Plane A frame buffers; dynamically throttled via thermal/power telemetry |
| `headset compute unit` | Executes `MultimodalSpatialContextAssembler`, `MultiTierMemoryOrchestrator`, deterministic verification rules, and graph traversal | General-purpose compute cores managed by `10.ComputeNeuralAndPowerGovernor` | Partitioned QoS execution queues prevent Plane C context assembly from preempting Plane A pose prediction |
| `pass-through imaging camera` & `world-tracking camera` | Supply visual evidence (post-enclave and post-redaction) for equipment recognition, serial/label scanning, and gauge reading | `10.HeadsetSensorAcquisitionDriverHost` -> `11.RawSensorFeedIsolationGate` -> `06` -> `07` | Hardware-timestamped and extrinsically calibrated to `SensorFrame`; `07` never receives unredacted raw optical streams |
| `active depth sensor` | Provides metric 3D geometry for part-pose alignment confidence, pipe clearance verification, and physical hazard proximity | `10.HeadsetSensorAcquisitionDriverHost` -> `06.VisualInertialAndDepthPreprocessingPipeline` -> `06.FineGrainedPartPoseAndStateEstimator` -> `07` | Metric depth calibrated to `SensorFrame`; supplies geometric covariance for `ActionVerificationAndSafetyGuardrailGate` |
| `eye-gaze tracking sensor` & `hand-tracking optical sensor` | Identify exact equipment component the wearer is inspecting ("this gauge") and capture step confirmation pinches/gestures | `10.BiometricAndInteractionHardwareBridge` -> `06.GazeHandAndUserContextTracker` -> `02.MultimodalInputFusionEngine` -> `07` | Ocular biometrics stay inside `11` enclave; `07` receives only normalized gaze ray intersections and semantic intent |
| `spatial microphone array` | Captures spoken diagnostic questions and verbal repair confirmations in noisy industrial or station environments | `10.BiometricAndInteractionHardwareBridge` -> `11.RawSensorFeedIsolationGate` -> `06.GazeHandAndUserContextTracker` -> `02` -> `07` | Acoustic beamforming and wake-word gating occur inside enclave; `07` receives extracted speech-to-intent text |
| `low-latency wireless transceiver` | Carries encrypted optional edge/cloud reasoning offload and multi-headset workflow state sync when authorized | `07` -> `09.SpatialSynchronizationAndConflictResolver` -> `10.ComputeNeuralAndPowerGovernor` | Physical link managed by `10`, logical transport by `09`; `07` degrades cleanly to local execution when air-gapped |
| `environmental thermal and proximity sensor` & `power and thermal management component` | Inform reasoning budget scaling and trigger atomic checkpoint flushes prior to critical battery or thermal shutdown | `10.ComputeNeuralAndPowerGovernor` -> `07.PluggableReasoningAndPlannerCore` & `07.MultiTierMemoryOrchestrator` | Continuous telemetry prevents sudden power-loss corruption of Tier-3 Procedural Workflow Memory |
| `headset optical display assembly` & `spatial audio transducer` | Deliver verified 3D equipment highlights, 2D schematic panels, and directional voice/alert prompts to the wearer | `07` -> `01` -> `05` -> `10.DisplayAndOpticsController` / `10.SpatialAudioOutputRouter` | `07` emits high-level guidance descriptors; `01` and `05` enforce clutter limits and fail-safe pass-through preservation |

---

## 7. Architecture and Data-Flow Diagrams

### Diagram A: Internal Modules and Cross-Subsystem Architecture

```mermaid
flowchart TD
    subgraph SG_Inputs ["Upstream Context and Safety Inputs"]
        IN_02["02 MultimodalInputFusionEngine - Gaze Hand Voice Intent"]
        IN_03_06["03 and 06 - Part Pose Confidence and Aliasing Flags"]
        IN_04["04 World Model - Entity Graph and Twin Topology"]
        IN_10["10 ComputeNeuralAndPowerGovernor - Thermal and Compute Budget"]
    end

    subgraph SG_11 ["11 Security Privacy and Safety Governance"]
        G_Redact["11 SpatialPrivacyZoneAndRedactionEnforcer"]
        G_Lockout["11 PhysicalSafetyAndLockoutMonitor"]
        G_Audit["11 TamperEvidentAuditAndComplianceLogger"]
    end

    subgraph SG_07 ["07 AI Context Engine Plane C"]
        M1["MultimodalSpatialContextAssembler"]
        M2["MultiTierMemoryOrchestrator"]
        M3["PluggableReasoningAndPlannerCore"]
        M4["EquipmentInspectionAndRepairAgent"]
        M5["ActionVerificationAndSafetyGuardrailGate"]
    end

    subgraph SG_Peers ["Knowledge Platform and Presentation Peers"]
        P_08["08 Information System - Verified Manuals and Markups"]
        P_09_Store["09 LocalFirstEncryptedStorageService - Atomic Checkpoints"]
        P_09_Sync["09 SpatialSynchronizationAndConflictResolver - Optional Edge Offload"]
        P_01["01 SpatialOS Experience Layer - Adaptive Guidance and Alerts"]
    end

    IN_02 -->|"Normalized Intents"| M1
    IN_03_06 -->|"Aligned Poses and Scanned Text"| G_Redact
    G_Redact -->|"Redacted and Tagged Data"| M1
    IN_04 -->|"Equipment Topology"| M1
    IN_03_06 -->|"Confidence Covariance and Aliasing"| M5
    IN_10 -->|"Thermal and Neural Budget"| M3

    M1 -->|"Trust Partitioned Context Packet"| M2
    M1 -->|"Grounded Context"| M3
    M2 <-->|"Tier 1 Episodic and Tier 3 Workflow State"| M3
    M2 <-->|"Atomic Step Checkpoints"| P_09_Store
    M1 <-->|"Hybrid Retrieval and Markups"| P_08

    M3 <-->|"Local Neural or Authorized Edge Inference"| P_09_Sync
    M3 -->|"Diagnostic and Plan Graph"| M4
    M4 <-->|"SOP Tolerances and Field Drafts"| P_08
    M4 -->|"Candidate Spatial Guidance"| M5

    M5 <-->|"Lockout and Anti VR Interlock"| G_Lockout
    M5 -->|"Verified Guidance Events"| G_Audit
    M5 -->|"Verified 3D and 2D Guidance"| P_01
    M5 -->|"Step Verification Update"| M2
```

### Diagram B: End-to-End Complex Equipment Inspection and Verified Repair Sequence

```mermaid
sequenceDiagram
    participant P06 as "06 Perception and 03 Spatial Runtime"
    participant P04 as "04 World Model"
    participant P08 as "08 Information System"
    participant P11 as "11 Security Privacy and Safety"
    participant P07A as "07 Context Assembler and Memory"
    participant P07B as "07 Planner Agent and Safety Gate"
    participant P09 as "09 Platform Services"
    participant P01 as "01 Experience Layer and 05 Rendering"

    P06->>P11: "Equipment scan 6DoF part pose and gauge OCR"
    P11->>P07A: "Redacted scan payload with Untrusted tag on OCR"
    P04->>P07A: "Digital twin entity and feeds_fluid_to topology"
    P07A->>P08: "Query SOP and spatial markups with serial verification"
    P08-->>P07A: "Revision verified manual tolerances and pinned notes"
    P07A->>P07B: "Trust partitioned Context Packet and Tier 3 workflow cursor"
    P07B->>P07B: "Run local neural or authorized edge diagnostic reasoning"
    P07B->>P11: "Verify lockout isolation and anti VR dimming interlock"

    alt Low Alignment Confidence or Perceptual Aliasing
        P07B->>P01: "Suppress valve arrow and prompt serial or fiducial check"
    else Verified Alignment and Lockout Clear
        P07B->>P09: "Commit atomic Tier 3 procedural step checkpoint"
        P09-->>P07B: "Durable encrypted checkpoint confirmed"
        P07B->>P01: "Emit occlusion accurate 3D cue and 2D schematic panel"
    end

    P01->>P07A: "Operator gaze and pinch step confirmation"
    P07A->>P11: "Write tamper evident verification audit record"
    P07A->>P08: "Record post redaction inspection measurement"
```
