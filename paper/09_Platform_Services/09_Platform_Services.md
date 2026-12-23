# 09. Platform Services (`09_Platform_Services`)

> **Master Document Reference**: [SpatialOS Master Architecture](../00_SpatialOS_Master_Architecture.md)  
> **Execution Plane**: Plane C — Cognitive, Knowledge & Persistence Plane, plus Inter-Plane Messaging Governance (`CapabilityBrokerAndServiceBus` QoS lanes spanning Planes A, B, and C without blocking Plane A real-time rings)  
> **Primary Coordinate Frames**: `FacilityWorldFrame` (Level 4) for multi-headset anchor synchronization and `HeadsetBodyFrame` (Level 1) for bounded spatial LOD paging

---

## 1. Why the Subsystem Exists

A standalone spatial headset cannot operate reliably in industrial, aerospace, or field environments if storage, networking, identity, inter-process communication, and third-party extensions are treated as ad-hoc utilities borrowed from mobile or desktop operating systems. Built from scratch for dedicated spatial goggles, `09_Platform_Services` resolves five systemic failure modes:

1. **Plane A Starvation Under Cognitive and Network Load**: If heavy document indexing, encrypted storage compaction, or peer-headset synchronization share thread pools, memory buses, or message queues with 6DoF odometry and stereoscopic reprojection, tracking stutters and display judder induce immediate operator motion sickness and safety risk. Strict architectural QoS lane isolation is mandatory.
2. **Catastrophic Data Loss in Disconnected and Battery-Swapped Operations**: Field headsets regularly operate inside RF-shielded engine rooms, subterranean tunnels, or orbital modules, and undergo mid-shift battery swaps. Without local-first encrypted persistence and atomic workflow checkpointing, losing wireless connectivity or power resets active repair progress and compromises facility intellectual property.
3. **Silent Safety-State Corruption During Multi-Headset Sync**: When two technicians synchronize offline World Model edits or manual revisions after working in disconnected zones, naive Last-Write-Wins (LWW) conflict resolution can silently erase an active hazard tag, clear a lockout precondition, or revert a superseded manual warning.
4. **Unbounded Facility Scan Exhaustion**: Continuous scanning of large plants or multi-module stations generates gigabytes of meshes and anchor descriptors. Without bounded working-set paging and multi-Level-of-Detail (LOD) storage eviction centered around `HeadsetBodyFrame`, headset storage and memory exhaust rapidly.
5. **Unclean Hardware-to-Network Coupling and Unsandboxed Extensions**: Conflating physical wireless radio power/timing control with logical encrypted transport and discovery creates brittle network stacks, while unsandboxed domain plugins can leak sensor data or inject unverified payloads into AI planning.

`09_Platform_Services` exists as the foundational execution substrate of SpatialOS—owning local-first encrypted persistence, logical networking and deterministic conflict resolution, operator identity and session binding, QoS-enforced inter-subsystem messaging, and sandboxed extension hosting.

---

## 2. What It Does

`09_Platform_Services` unifies five core platform capabilities beneath SpatialOS's spatial, perception, cognitive, and knowledge subsystems:

### Core Responsibilities
- **Local-First Encrypted Storage & Atomic Checkpointing**: Provides hardware-backed encrypted on-headset persistence for spatial entity graphs, anchor descriptors, bounded multi-LOD mesh caches, offline engineering vaults, workspace states, and atomic mid-repair checkpoints.
- **Logical Networking & Deterministic Synchronization**: Owns logical external networking—encrypted transport channels, peer-headset and facility-server discovery, an explicit `Online` / `Degraded` / `Air-Gapped` link state machine, and bandwidth-adaptive offload scheduling—and merges World Model diffs, shared anchors, manual revisions, and field reports with strict non-LWW safety-tag priority.
- **Operator Identity, Role & Session Governance**: Authenticates headset wearers via enclave-contained ocular/biometric verification or badge/PIN fallback, binds active role permissions, and manages secure multi-shift headset handoffs.
- **QoS-Isolated Capability Bus**: Routes typed messages, event streams, and authorized remote-offload requests across subsystems through `CapabilityBrokerAndServiceBus`, enforcing strict QoS lane separation across Planes A, B, and C and inline `11` policy enforcement.
- **Sandboxed Plugin & Extension Hosting**: Runs signed vertical domain extensions (industrial sensor telemetry bridges, aerospace bus adapters, maintenance work-order connectors) inside resource-bounded, capability-restricted sandboxes.

### Explicit Boundary Delegations
| Concern | Owned by `09_Platform_Services` | Explicitly Delegated To |
|---|---|---|
| Physical radio scheduling, RF link modulation, power rails, and thermal budgets of `low-latency wireless transceiver` | Controls logical encrypted sessions, discovery, retry policy, and bandwidth adaptation | [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) (`ComputeNeuralAndPowerGovernor`) |
| 6DoF sensor ring buffers and hard real-time frame submission | Enforces Plane A QoS lane reservation; never inserts blocking locks on Plane A shared memory | [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md), [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md), and [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) |
| Semantic mesh semantics, digital twin hierarchies, and procedural workflow state logic | Stores encrypted backing pages, atomic checkpoint records, and resolves transport conflicts | [04. World Model](../04_World_Model/04_World_Model.md), [07. AI Context Engine](../07_AI_Context_Engine/07_AI_Context_Engine.md), and [08. Information System](../08_Information_System/08_Information_System.md) |
| Enclave isolation of raw eye-gaze/camera frames, permission rules, and audit signature roots | Invokes `11` policy checks on every bus route, identity claim, and plugin capability | [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) |
| SDK developer contracts, packaging tools, and certification checks | Validates deployment signatures and hosts certified plugins at runtime | [12. Developer Ecosystem](../12_Developer_Ecosystem/12_Developer_Ecosystem.md) |

### QoS, Latency, and Offline Guarantees
- **Non-Blocking Plane A Guarantee**: Plane A ring buffers operate over pre-allocated shared memory governed by `CapabilityBrokerAndServiceBus` lane contracts; Plane C disk compaction or network bursts cannot preempt Plane A deadlines.
- **Crash-Safe Atomic Durability**: Mid-repair Tier-3 checkpoints (`07`) and lockout preconditions (`11`) commit via write-ahead atomic transactions before acknowledgment.
- **Air-Gapped Autonomy**: All storage, identity unlock, local bus routing, and plugin execution function with zero external network dependency.

---

## 3. How It Works Top-to-Bottom

`09_Platform_Services` operates continuously from headset boot and operator donning through active multi-headset collaboration, disconnected repair execution, and post-shift synchronization.

### 3.1 Boot, Identity Binding, and QoS Bus Initialization
1. **Storage Unlock & Bus Bring-Up**: At boot, `CapabilityBrokerAndServiceBus` initializes isolated QoS channels across Planes A, B, and C, wiring inline policy hooks into [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md). `LocalFirstEncryptedStorageService` mounts system partitions using hardware-bound keys while keeping user and facility vaults locked until operator authentication completes.
2. **Operator Authentication (`IdentityRoleAndSessionService`)**: When the wearer dons the headset (detected by the `environmental thermal and proximity sensor`), authentication occurs either via enclave-contained ocular biometric matching from `eye-gaze tracking sensor` signals routed strictly inside `11.RawSensorFeedIsolationGate`, or via physical badge/PIN entry via `02.MultimodalInputFusionEngine`.
3. **Role Binding & Checkpoint Resume**: Upon authentication, `IdentityRoleAndSessionService` binds an immutable session token carrying the wearer's active role (Inspector, Technician, Supervisor, Commander) and facility clearance. If an interrupted maintenance session exists on disk, `LocalFirstEncryptedStorageService` immediately surfaces the verified Tier-3 Procedural Workflow checkpoint (`07`) and active lockout state (`11`) so work resumes at the exact prior step rather than Step 1 (`§4.6` Invariant 4).

### 3.2 Local-First Storage, Atomic Checkpointing & Bounded Spatial LOD Paging
1. **Atomic Repair Checkpointing (`§4.6` Invariant 4)**: Whenever `07.MultiTierMemoryOrchestrator` advances a repair step or `11.PhysicalSafetyAndLockoutMonitor` modifies a lockout precondition, `LocalFirstEncryptedStorageService` executes an atomic write-ahead commit (checksummed dual-slot journal) before returning success. Sudden battery removal or thermal reset leaves either the complete prior committed step or the complete new step—never a torn or reset workflow state.
2. **Bounded Spatial Working-Set & Multi-LOD Backing Store (`§4.7.2`)**: As `04.EnvironmentReconstructionAndMeshStore` generates facility meshes and `03.PersistentSpatialAnchorService` registers visual descriptors, `LocalFirstEncryptedStorageService` organizes spatial pages in a hierarchical spatial index keyed by distance from `HeadsetBodyFrame` within `FacilityWorldFrame`. Active immediate-vicinity geometry remains pinned at full metric resolution, mid-range corridors downgrade to coarse LOD proxies, and distant or stale non-pinned mesh tiles are deterministically evicted when storage ceilings are reached—never evicting safety-pinned anchors, active lockout zones, or Tier-3 workflow checkpoints.
3. **Offline Vault Backing**: `08.VersionedKnowledgeAndMediaVault` stores encrypted pre-staged manuals, P&ID vector tiles, and redacted field reports inside quota-managed vault containers.

### 3.3 Logical Networking State Machine & Non-LWW Conflict Resolution
`SpatialSynchronizationAndConflictResolver` owns all logical networking above the physical `low-latency wireless transceiver` interface exposed by `10.ComputeNeuralAndPowerGovernor`:
1. **Link State Machine (`Online` / `Degraded` / `Air-Gapped`)**:
   - **Online**: Encrypted mutually-authenticated transport channels active with facility servers and peer headsets discovered via local beacon or facility directory; full delta replication, remote vault refresh, and authorized edge-reasoning offload permitted.
   - **Degraded**: High packet loss, elevated latency, or low power telemetry from `10.ComputeNeuralAndPowerGovernor`. `SpatialSynchronizationAndConflictResolver` suspends bulk LOD mesh transfers and edge AI offload, prioritizing compact safety-tag alerts, lockout updates, and critical `FacilityWorldFrame` anchor deltas.
   - **Air-Gapped**: Zero radio transmission or no reachable facility/peer endpoints. All sync deltas queue deterministically in encrypted outbound journals; local peer-less operation continues without degradation.
2. **Non-LWW Conflict Resolution (`§4.6` Invariant 4)**: During reconnection merge across `04.WorldDiffAndSynchronizationEngine`, `08.VersionedKnowledgeAndMediaVault`, and `11.PhysicalSafetyAndLockoutMonitor`, `SpatialSynchronizationAndConflictResolver` classifies deltas by safety semantics:
   - **Geometric / Non-Safety Edits**: Merged via deterministic causal version vectors and CRDT-like set rules.
   - **Safety Lockouts, Hazard Tags & Manual Deprecations**: **Last-Write-Wins is strictly forbidden**. Active lockouts, hazard warnings, and `Deprecated` / `SafetySuperseded` manual states follow monotonic escalation precedence: an offline stale clear or old timestamp can never overwrite an active lockout, safety tag, or manual deprecation. Conflicting claims escalate into a mandatory dual-verification supervisor hold surfaced via `01.SpatialNotificationAndAlertRouter`.

### 3.4 Capability Bus QoS Isolation & Sandboxed Plugin Hosting
1. **Cross-Plane QoS Lanes (`CapabilityBrokerAndServiceBus`)**:
   - **Plane A Lane**: Reserved zero-copy shared-memory ring descriptors connecting `10`, `03`, and `05`; `09` enforces registration and capability bounds at setup time and never sits in the per-frame critical path.
   - **Plane B Lane**: High-priority bounded event queues for perception meshes, semantic tags, and fused user intents (`06`, `03`, `04`, `02`, `01`).
   - **Plane C Lane**: Fair-scheduled transactional and streaming queues for `07`, `08`, storage, sync, and authorized remote offload. Backpressure in Plane C drops or defers speculative AI/sync tasks rather than leaking into Plane B or Plane A.
2. **Sandboxed Plugin Execution (`PluginAndExtensionLifecycleHost`)**: Signed vertical extensions (e.g., plant telemetry monitors or spacecraft diagnostic bridges) execute inside strict memory, compute, and network sandboxes gated by `11.PermissionBoundaryAndConsentManager`. All external telemetry produced by plugins is tagged as `UntrustedPluginData` when routed over the bus to `07.MultimodalSpatialContextAssembler` (`§4.7.1`).

---

## 4. Internal Modules and Specific Responsibilities

`09_Platform_Services` comprises five canonical internal modules operating across Plane C and cross-plane QoS boundaries.

| Canonical Module | Primary Responsibility | Key Inputs | Managed State | Key Outputs | Failure & Fallback Behavior |
|---|---|---|---|---|---|
| `LocalFirstEncryptedStorageService` | Hardware-encrypted local persistence, atomic Tier-3 repair checkpoints, bounded spatial LOD mesh backing, and offline vault storage | Checkpoint writes (`07`/`11`), LOD mesh pages (`04`), manuals/reports (`08`), identity unlock (`IdentityRoleAndSessionService`) | Encrypted storage partitions, atomic journal slots, spatial LOD eviction index | Restored workflow state (`07`), cached manuals (`08`), paged meshes (`04`) | Halts step transition on atomic write error; evicts distant low-priority mesh LODs while protecting safety-pinned data |
| `SpatialSynchronizationAndConflictResolver` | Owns logical networking (encrypted channels, peer/server discovery, link state machine, adaptive offload) and deterministic non-LWW sync resolution | World diffs (`04`), manual deltas & reports (`08`), edge offload packets (`07`), physical link telemetry (`10`) | Link state (`Online`/`Degraded`/`Air-Gapped`), peer directory, outbound delta journals | Encrypted network frames to `10`, merged non-LWW state (`04`/`08`/`11`), offload responses (`07`) | Degrades cleanly to `Air-Gapped` queuing; blocks silent LWW overwrites on safety tags, lockouts, and deprecations |
| `IdentityRoleAndSessionService` | Authenticates headset wearers (enclave biometric or badge/PIN) and binds role capabilities and session lifecycle | Enclave biometric match (`11`), badge/PIN input (`02`), facility role policy (`11`) | Active operator identity, bound role permissions, session lock state | Signed session capability tokens (`CapabilityBrokerAndServiceBus`, `01`, `07`, `08`) | Locks facility vaults on unverified wear-off (`10` proximity); forces re-auth before hazardous step resume |
| `CapabilityBrokerAndServiceBus` | Routes typed subsystem messages and offload requests with strict QoS isolation across Planes A, B, and C | Subsystem requests (`01`–`12`), session tokens (`IdentityRoleAndSessionService`), policy rules (`11`) | Lane routing tables, per-Plane queue budgets, capability bindings | Delivered Plane B/C messages, Plane A ring allocations, policy rejection events (`11`) | Applies Plane C backpressure without stalling Planes A/B; drops unauthorized routes and logs to `11` |
| `PluginAndExtensionLifecycleHost` | Hosts signed domain plugins (telemetry bridges, external connectors) in resource-bounded sandboxes | Signed plugin packages (`12`), external telemetry (`SpatialSynchronizationAndConflictResolver`), permission grants (`11`) | Active sandbox instances, CPU/memory/network quotas, health watchdogs | Isolated plugin events tagged `UntrustedPluginData` (`07`/`04`) | Terminates runaway or quota-violating plugins without affecting OS stability; quarantines unverified outputs |

### 4.1 `LocalFirstEncryptedStorageService`
- **Inputs**: Atomic workflow checkpoint commits from `07.MultiTierMemoryOrchestrator` and `11.PhysicalSafetyAndLockoutMonitor`, multi-LOD mesh tiles from `04.EnvironmentReconstructionAndMeshStore`, offline document vaults and field reports from `08`, and cryptographic unlock keys bound to `IdentityRoleAndSessionService`.
- **Processing Logic**: Encrypts every block at rest with hardware-protected keys; implements dual-slot atomic commit protocols for Tier-3 repair checkpoints so battery swaps never corrupt step state; runs distance- and priority-weighted spatial LRU eviction around `HeadsetBodyFrame` (`§4.7.2`) to keep facility mesh storage bounded while pinning active anchors, lockout boundaries, and active work-order manuals.
- **State Managed**: Encrypted volume headers, write-ahead checkpoint journals, spatial tile residency tables, and storage quota ledgers.
- **Outputs**: Verified restored checkpoints on startup/resume; requested mesh LOD tiles and cached document blocks; storage pressure warnings to `01.SpatialNotificationAndAlertRouter`.
- **Failure Handling**: Checksum mismatch on a primary journal slot triggers automatic rollback to the intact prior atomic slot and flags an integrity alert to `11.TamperEvidentAuditAndComplianceLogger`.

### 4.2 `SpatialSynchronizationAndConflictResolver`
- **Inputs**: Incremental World Model diffs (`04.WorldDiffAndSynchronizationEngine`), knowledge revisions and field reports (`08`), optional remote reasoning requests (`07.PluggableReasoningAndPlannerCore`), safety lockout updates (`11`), and radio/thermal link health from `10.ComputeNeuralAndPowerGovernor`.
- **Processing Logic**: Manages mutual TLS/encrypted session establishment, peer headset discovery for shared `FacilityWorldFrame` sessions, and facility server synchronization. Drives the `Online` / `Degraded` / `Air-Gapped` state machine and enforces bandwidth-adaptive scheduling (prioritizing safety tags > lockouts > active anchor corrections > manual revisions > background LOD meshes). Executes deterministic non-LWW merge policies (`§4.6` Invariant 4) so safety tags, active lockouts, and `SafetySuperseded` manual states can never be overwritten by older or lower-privilege sync deltas.
- **State Managed**: Transport session keys, peer/server topology tables, link state machine, and persistent encrypted sync outboxes.
- **Outputs**: Encapsulated transport frames handed to `10.ComputeNeuralAndPowerGovernor` for transmission over the `low-latency wireless transceiver`; conflict-resolved state updates delivered to `04`, `08`, `07`, and `11`.
- **Failure Handling**: On link drop or `Degraded` RF transition, checkpoints partial sync cursors, aborts non-essential edge AI offload with immediate notification to `07` (triggering local neural fallback), and preserves local consistency indefinitely.

### 4.3 `IdentityRoleAndSessionService`
- **Inputs**: Biometric verification verdicts from `11.RawSensorFeedIsolationGate` (derived from `eye-gaze tracking sensor` inside hardware enclave), fallback badge/PIN credentials from `02.MultimodalInputFusionEngine`, and headset donning/doffing signals from `10.ComputeNeuralAndPowerGovernor` (`environmental thermal and proximity sensor`).
- **Processing Logic**: Issues short-lived, role-scoped capability tokens binding the authenticated operator to facility permissions (e.g., permitting inspection viewing vs. authorizing hazardous lockout clearance). Detects headset removal via proximity telemetry and transitions the session into a locked state while preserving Tier-3 atomic checkpoints for rapid re-authentication.
- **State Managed**: Active operator principal, role/clearance claims, session lease timers, and handoff state.
- **Outputs**: Session identity assertions consumed by `CapabilityBrokerAndServiceBus`, `01.MultitaskingAndProfileCoordinator`, `07`, `08`, and `11.TamperEvidentAuditAndComplianceLogger`.
- **Failure Handling**: Expired or revoked facility certificates restrict the session to offline read-only inspection mode and block safety-critical overrides.

### 4.4 `CapabilityBrokerAndServiceBus`
- **Inputs**: Typed service registrations, Plane B/C messages, capability tokens, and `11.PermissionBoundaryAndConsentManager` access policies.
- **Processing Logic**: Enforces contract-typed schema validation and capability authorization on every inter-subsystem message; partitions queuing, thread pools, and memory pools across **Plane A** (setup-time shared-memory ring binding only), **Plane B** (low-jitter perception/interaction priority queues), and **Plane C** (bounded asynchronous cognitive/storage/network pools). Mediates authorized remote-offload dispatch from `07` to `SpatialSynchronizationAndConflictResolver` only when classification and link policies pass.
- **State Managed**: Service registry, active Plane B/C channel backpressure metrics, and capability routing matrices.
- **Outputs**: Policy-verified typed messages across all 12 subsystems; security denial events forwarded to `11.TamperEvidentAuditAndComplianceLogger`.
- **Failure Handling**: Sheds low-priority Plane C telemetry or speculative AI prefetch queues under congestion without ever delaying Plane A or Plane B delivery.

### 4.5 `PluginAndExtensionLifecycleHost`
- **Inputs**: Cryptographically signed plugin bundles certified by `12.AppPackagingCertificationAndPluginRegistry`, runtime capability grants from `11.PermissionBoundaryAndConsentManager`, and external network endpoints routed via `SpatialSynchronizationAndConflictResolver`.
- **Processing Logic**: Instantiates each domain plugin inside an isolated process/memory sandbox with strict CPU, RAM, and network-egress ceilings; prohibits direct access to `10` sensor streams or Plane A/B real-time channels; tags every telemetry message or entity annotation emitted by a plugin with `UntrustedPluginData` provenance prior to bus delivery (`§4.7.1`).
- **State Managed**: Sandbox lifecycle states (`Loaded`, `Active`, `Throttled`, `Quarantined`), resource counters, and crash-restart budgets.
- **Outputs**: Sanitized telemetry bridges feeding `04` or `07` context packets; diagnostic health events to `12.DiagnosticProfilerAndTelemetryInspector`.
- **Failure Handling**: Any sandbox exceeding memory/CPU limits, attempting unauthorized bus calls, or crashing repeatedly is immediately terminated and quarantined without disrupting core SpatialOS spatial tracking or active repair guidance.

---

## 5. Connections to Other Subsystems and Components

`09_Platform_Services` acts as the nervous system and persistence backbone connecting all peer subsystems across Plane C and QoS lane boundaries.

| Direction | Peer Subsystem & Canonical Module | Plane & Transport | Contract & Exchanged Data | Security & Safety Hook |
|---|---|---|---|---|
| Bidirectional | [01. SpatialOS Experience Layer](../01_SpatialOS_Experience_Layer/01_SpatialOS_Experience_Layer.md) (`MultitaskingAndProfileCoordinator`, `SpatialNotificationAndAlertRouter`) | Plane C | Persisted workspace layouts; operator role/profile switches; storage, sync-conflict, and offline status alerts | Session role validation before revealing restricted workspaces |
| Bidirectional | [02. Application and Interaction Framework](../02_Application_and_Interaction_Framework/02_Application_and_Interaction_Framework.md) (`SpatialApplicationLifecycleManager`, `InterAppIntentAndCapabilityBroker`) | Plane B / Plane C | App manifest capability checks, badge/PIN auth inputs, and inter-app capability routing | Inline `11.PermissionBoundaryAndConsentManager` enforcement on every app intent |
| Bidirectional | [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md) (`PersistentSpatialAnchorService`, `CoordinateFrameHierarchyManager`) | Plane A/B setup + Plane C sync | Encrypted local persistence and multi-headset `PersistentAnchorFrame` / `FacilityWorldFrame` synchronization | Plane A ring buffers remain isolated from Plane C bus contention |
| Bidirectional | [04. World Model](../04_World_Model/04_World_Model.md) (`EnvironmentReconstructionAndMeshStore`, `WorldDiffAndSynchronizationEngine`) | Plane C | Bounded spatial LOD mesh paging and eviction around `HeadsetBodyFrame`; deterministic World Model diff replication | Non-LWW safety precedence on hazard zones and facility anchors |
| Bidirectional | [07. AI Context Engine](../07_AI_Context_Engine/07_AI_Context_Engine.md) (`MultiTierMemoryOrchestrator`, `PluggableReasoningAndPlannerCore`, `MultimodalSpatialContextAssembler`) | Plane C | Atomic Tier-3 procedural workflow checkpoints; encrypted remote edge-reasoning offload; untrusted plugin telemetry inputs | Atomic dual-slot durability; plugin outputs strictly quarantined as Untrusted data |
| Bidirectional | [08. Information System](../08_Information_System/08_Information_System.md) (`VersionedKnowledgeAndMediaVault`, `MediaCaptureAndFieldReportGenerator`, `DocumentAndSchematicIngestionPipeline`) | Plane C | Encrypted offline manual vault caching; non-LWW manual deprecation and safety-tag sync; outbound redacted field reports | Rejects stale LWW overwrites of `SafetySuperseded` manuals or safety tags |
| Bidirectional | [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) (`ComputeNeuralAndPowerGovernor`) | Plane C / Hardware Interface | Exposes physical `low-latency wireless transceiver` link layer, thermal/battery state, and `environmental thermal and proximity sensor` wear-off signals | Coordinates graceful checkpoint flush before low-battery shutdown; zero direct Plane A interference |
| Bidirectional | [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) (`RawSensorFeedIsolationGate`, `PermissionBoundaryAndConsentManager`, `PhysicalSafetyAndLockoutMonitor`, `TamperEvidentAuditAndComplianceLogger`) | Governance Plane | Enclave biometric verification; policy hooks on every bus route; atomic lockout persistence and non-LWW sync priority; audit log archival | Non-bypassable governance; fail-closed on missing policy clearance |
| Bidirectional | [12. Developer Ecosystem](../12_Developer_Ecosystem/12_Developer_Ecosystem.md) (`AppPackagingCertificationAndPluginRegistry`, `DiagnosticProfilerAndTelemetryInspector`) | Plane C | Signed plugin deployment bundles and QoS bus/storage/sync diagnostic telemetry | Rejects unsigned or uncertified plugins at lifecycle host load time |

---

## 6. Required Devices, Sensors, and Components

`09_Platform_Services` relies on specific generic headset hardware components accessed through [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) and protected by [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md):

| Canonical Generic Component | Role in `09_Platform_Services` Workflows | Signal / Compute Path | Calibration, Timing & Isolation Boundary |
|---|---|---|---|
| `low-latency wireless transceiver` | Physical RF link carrying encrypted facility sync deltas, shared `FacilityWorldFrame` anchors, and authorized edge AI offload | `09.SpatialSynchronizationAndConflictResolver` <-> `10.ComputeNeuralAndPowerGovernor` <-> transceiver | `10` owns physical radio scheduling, power rails, and RF telemetry; `09` owns logical encrypted channels, discovery, and link state machine |
| `headset compute unit` | Executes encrypted storage cryptography, atomic checkpoint journals, spatial LOD index paging, QoS message brokering, and plugin sandboxes | Scheduled under Plane C / Plane B governance via `10.ComputeNeuralAndPowerGovernor` | Strict CPU/memory QoS partitions guarantee Plane C storage/sync tasks cannot preempt Plane A odometry or rendering |
| `eye-gaze tracking sensor` | Supplies ocular biometric features for hands-free operator authentication at headset donning | `10.BiometricAndInteractionHardwareBridge` -> `11.RawSensorFeedIsolationGate` -> `09.IdentityRoleAndSessionService` | Raw ocular imagery never leaves `11` enclave; `09` receives only cryptographically signed match verdicts |
| `environmental thermal and proximity sensor` | Detects headset donning/doffing for automatic session lock and reports thermal envelope changes affecting network/storage throughput | `10.ComputeNeuralAndPowerGovernor` -> `09.IdentityRoleAndSessionService` & `09.SpatialSynchronizationAndConflictResolver` | Immediate session lock on doffing protects cached facility vaults and prevents unauthorized step confirmation |
| `power and thermal management component` | Signals critical battery depletion or thermal limits so `09` flushes atomic repair checkpoints and throttles background sync | `10.ComputeNeuralAndPowerGovernor` -> `09.LocalFirstEncryptedStorageService` & `09.SpatialSynchronizationAndConflictResolver` | Guarantees clean Tier-3 checkpoint persistence prior to battery swap or emergency power-off |
| `hand-tracking optical sensor` & `spatial microphone array` | Provide fallback PIN/badge interaction or voice session unlock triggers routed via `02` | `10` -> `11` -> `06` -> `02` -> `09.IdentityRoleAndSessionService` | Isolated behind `11.RawSensorFeedIsolationGate`; `09` consumes only authenticated interaction events |
| `headset optical display assembly` | Displays sync conflict warnings, offline status badges, and re-authentication prompts routed through `01` and `05` | `09` -> `01.SpatialNotificationAndAlertRouter` -> `05` -> `10.DisplayAndOpticsController` | Non-intrusive peripheral alerts preserve real-world hazard visibility |

---

## 7. Architecture and Data-Flow Diagrams

### Diagram A: Internal Modules, QoS Lanes, and Hardware/Governance Boundaries

```mermaid
flowchart TD
    subgraph SG_Planes ["QoS Isolated Cross Subsystem Traffic"]
        PL_A["Plane A Shared Memory Rings - 10 03 05 Setup Only"]
        PL_B["Plane B Event Streams - 06 03 04 02 01"]
        PL_C["Plane C Requests - 07 08 04 12"]
    end

    subgraph SG_11 ["11 Security Privacy and Safety Governance"]
        G_Pol["11 PermissionBoundaryAndConsentManager"]
        G_Encl["11 RawSensorFeedIsolationGate - Ocular Biometrics"]
        G_Lock["11 PhysicalSafetyAndLockoutMonitor"]
    end

    subgraph SG_09 ["09 Platform Services"]
        M4["CapabilityBrokerAndServiceBus - QoS Lanes A B C"]
        M3["IdentityRoleAndSessionService"]
        M1["LocalFirstEncryptedStorageService"]
        M2["SpatialSynchronizationAndConflictResolver"]
        M5["PluginAndExtensionLifecycleHost - Sandboxed"]
    end

    subgraph SG_10 ["10 Device Abstraction Layer"]
        HW_Gov["10 ComputeNeuralAndPowerGovernor - Wireless Power Thermal"]
    end

    PL_A -.->|"Setup Time Ring Binding"| M4
    PL_B <-->|"Priority Bounded Events"| M4
    PL_C <-->|"Transactional and Offload Streams"| M4

    M4 <-->|"Inline Capability Checks"| G_Pol
    G_Encl -->|"Enclave Biometric Verdict"| M3
    M3 -->|"Role Capability Tokens"| M4
    M3 -->|"Vault Unlock Keys"| M1

    M4 <-->|"Atomic Checkpoints and LOD Mesh Paging"| M1
    G_Lock <-->|"Atomic Lockout Persistence and Non LWW Rules"| M1
    M4 <-->|"Sync Deltas and Authorized Edge Offload"| M2
    M1 <-->|"Encrypted Sync Outbox and Vault Cache"| M2

    M2 <-->|"Encrypted Transport over Wireless Transceiver"| HW_Gov
    HW_Gov -->|"Link Thermal and Battery Telemetry"| M1
    HW_Gov -->|"Link State Signals"| M2
    HW_Gov -->|"Proximity Wear Off"| M3

    M5 <-->|"Untrusted Plugin Data and Sandboxed Calls"| M4
    M5 <-->|"Authorized External Feeds"| M2
```

### Diagram B: Offline-to-Online Sync, Non-LWW Safety Resolution, and Checkpoint Resume Sequence

```mermaid
sequenceDiagram
    participant P07 as "07 AI Context Engine"
    participant P11 as "11 Security Privacy and Safety"
    participant P09S as "09 LocalFirstEncryptedStorageService"
    participant P09N as "09 SpatialSynchronizationAndConflictResolver"
    participant P10 as "10 ComputeNeuralAndPowerGovernor"
    participant P08 as "08 Information System"
    participant P04 as "04 World Model"

    Note over P07,P09N: Phase 1 Air Gapped Repair and Battery Swap Resume
    P07->>P09S: "Commit Tier 3 Step 4 checkpoint and lockout state"
    P09S->>P09S: "Write checksummed dual slot atomic journal"
    P09S-->>P07: "Atomic commit confirmed"
    P10->>P09S: "Low battery power off and subsequent reboot"
    P09S-->>P07: "Restore exact Step 4 cursor and active lockout on auth"

    Note over P09N,P08: Phase 2 Link Recovery and Non LWW Conflict Resolution
    P10->>P09N: "Wireless transceiver link restored transition to Online"
    P09N->>P09S: "Read queued encrypted outbound deltas and safety tags"
    P09N->>P09N: "Receive facility delta attempting LWW clear on Safety Tag ST19"
    P09N->>P11: "Check non LWW safety precedence rule"
    P11-->>P09N: "Reject stale clear and preserve active Safety Tag ST19"
    P09N->>P08: "Apply monotonic SafetySuperseded manual revision update"
    P09N->>P04: "Merge FacilityWorldFrame anchor and mesh LOD updates"
    P09N->>P07: "Notify Supervisor review required for safety tag conflict"
```
