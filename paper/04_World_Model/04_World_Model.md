# 04. World Model

> **Parent Architecture:** [SpatialOS Master Architecture](../00_SpatialOS_Master_Architecture.md)  
> **Execution Planes:** Plane B (Near-Real-Time Perception & Interaction Plane), Plane C (Cognitive, Knowledge & Persistence Plane), Cross-Cutting Security, Privacy & Safety Governance Plane  
> **Coordinate Ownership:** `PersistentAnchorFrame` (Level 3, shared with [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md)), `FacilityWorldFrame` (Level 4)

---

## 1. Why the Subsystem Exists

In a dedicated spatial headset operating across physical buildings, industrial plants, pipe corridors, or complex aerospace stations, ephemeral per-frame perception is insufficient. As an operator walks from room to room or shifts gaze away from a machine assembly, transient depth maps and instantaneous object detections vanish from camera view. Furthermore, individual spatial applications—whether a maintenance checklist tool, a volumetric schematic viewer, or an AI inspection assistant—cannot each maintain private, divergent copies of room geometry, equipment hierarchies, and safety tags without creating severe inconsistencies, redundant memory consumption, and dangerous state drift.

Without a unified, application-independent `04_World_Model` subsystem, spatial computing breaks down along four structural dimensions:

1. **Loss of Persistent Environment-to-XR Continuity**: Without a persistent store reconciling scanned surfaces, rooms, and semantic structures across sessions, a headset cannot convert a physical space into an occlusion-accurate XR environment or preserve world-locked digital tools and repair markups after a restart or battery swap.
2. **Disconnected Geometry vs. Engineering Semantics**: Raw 3D triangle meshes cannot express that a particular cylinder is an isolation valve that `feeds_fluid_to` a downstream heat exchanger, or that a bulkhead panel `obstructs_access_to` a pressurized junction. AI reasoning and repair guidance require an explicit relational topology binding geometry to CAD and schematic hierarchies.
3. **Headset Memory Exhaustion on Facility-Scale Scans**: Dedicated spatial headsets operate within strict thermal, RAM, and storage envelopes. Retaining full-resolution reconstructed meshes across an entire multi-floor facility or station simultaneously would exhaust headset compute memory and degrade rendering cadence.
4. **Silent Overwrite Hazards in Multi-Headset & Offline Sync**: Field maintenance frequently occurs in RF-shielded compartments or air-gapped facilities where multiple technicians work asynchronously before reconnecting. Naive Last-Write-Wins (LWW) synchronization across world diffs would silently overwrite active hazard tags, electrical isolation lockouts, or superseded engineering revisions—posing severe safety risks.

`04_World_Model` exists to serve as SpatialOS's persistent, semantically structured, topologically linked, and safety-synchronized digital representation of the physical world and all anchored digital artifacts.

---

## 2. What It Does

`04_World_Model` maintains the canonical, application-independent geometric and semantic state of physical spaces, structural boundaries, machinery assemblies, sub-components, digital overlays, and their physical/logical relationships across AR, MR, VR, and XR experiences.

### Core Responsibilities

- **Hierarchical Spatial Entity Persistence (Tier-2 Semantic World Graph)**: Stores facilities, buildings, rooms, station modules, machinery assemblies, sub-parts, and anchored digital artifacts within a unified entity graph keyed to `PersistentAnchorFrame` and `FacilityWorldFrame`.
- **Environment-to-XR Multi-Resolution Mesh Storage**: Persists fused 3D surface meshes, volumetric occupancy grids, and semantic surface classifications generated from real-world scanning, serving static occlusion and collision geometry on Plane B.
- **Digital Twin & CAD Sub-Part Alignment Registry**: Binds scanned physical equipment, pipes, conduits, gauges, and panels to structured CAD/schematic part hierarchies, maintaining live 6DoF sub-part transforms, serial/revision identifiers, and alignment confidence bounds.
- **Spatial Relationship & Causal Topology Engine**: Tracks physical, fluid, electrical, access, and documentation relationships (`contains`, `connected_to`, `feeds_fluid_to`, `electrically_isolates`, `obstructs_access_to`, `annotated_by`) to support spatial reasoning, hazard propagation, and maintenance planning.
- **Bounded Working-Set LOD Paging**: Dynamically streams and evicts multi-LOD mesh tiles and entity sub-graphs centered on the wearer's `HeadsetBodyFrame` so facility-scale worlds fit safely inside headset memory.
- **Deterministic Diffing & Non-LWW Safety Synchronization**: Captures incremental physical changes and digital annotations, merging offline and multi-headset updates deterministically while enforcing non-LWW dominance rules for safety lockouts, hazard tags, and document/twin revisions.

### Explicit Ownership Boundaries

| Capability Area | Owned by `04_World_Model` | Explicitly Delegated to Peer Subsystems |
|---|---|---|
| Raw visual-inertial tracking & scanout pose | Consumes `PersistentAnchorFrame` bindings & supplies `FacilityWorldFrame` graph edges | 6DoF VIO, Plane A pose prediction, and raycast query execution owned by [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md) |
| Live frame-rate depth/object extraction | Consumes fused surface segments, object detections, and CAD alignment estimates | Sensor preprocessing, dynamic hand/moving-object occlusion ring buffer, and gauge state inference owned by [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md) |
| Pixel occlusion & virtual rendering | Supplies persistent static facility/equipment meshes and twin geometry on Plane B | Depth-buffer composition, ambient lighting match, and stereoscopic rendering owned by [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md) |
| Engineering manuals & raw media blobs | Stores spatial anchor bindings (`annotated_by`) and twin/part revision keys | Document ingestion, P&ID parsing, full-text/vector retrieval, and media vault owned by [08. Information System](../08_Information_System/08_Information_System.md) |
| Encrypted disk I/O & network transport | Generates deterministic world diffs and executes merge/conflict policy rules | Encrypted storage blocks, peer discovery, and wireless transport frames owned by [09. Platform Services](../09_Platform_Services/09_Platform_Services.md) |
| Privacy redaction & physical lockout checks | Invokes redaction filters before persistence and enforces safety-tag merge invariants | Privacy zone definitions, raw enclave isolation, and lockout enforcement owned by [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) |

### QoS, Latency & Offline Guarantees

- **Plane B Geometry Streaming**: Persistent static facility/equipment meshes and twin geometry are streamed to `05.OcclusionAndPhysicalLightingSolver` and `03.RealTimeHitTestAndPhysicsQueryService` via pre-allocated Plane B tile buffers so rendering never stalls waiting on disk paging.
- **Local-First Offline Authority**: Full spatial graph traversal, LOD paging, CAD twin lookup, and world-diff recording operate seamlessly offline via `09.LocalFirstEncryptedStorageService`, synchronizing seamlessly upon reconnection.
- **Strict Memory Ceiling**: Bounded `HeadsetBodyFrame`-centered working-set eviction enforces hard upper limits on active triangle counts, occupancy voxels, and resident graph nodes regardless of total facility size.

---

## 3. How It Works Top-to-Bottom

### 3.1 Environment-to-XR Reconstruction & Persistent Spatial Registration

When an operator enters a room, industrial bay, or station module, `04_World_Model` transforms transient perception observations into durable, multi-session world state:

1. **Ingestion from Perception & Spatial Runtime**: On Plane B, `06.RealTimeMeshAndPlaneExtractor` and `06.SemanticSegmentationAndObjectDetector` stream newly reconstructed surface patches, planar boundaries (walls, bulkheads, floors, walkways), and segmented equipment detections tagged in `LocalOdometryFrame`, alongside `PersistentAnchorFrame` bindings from `03.PersistentSpatialAnchorService`.
2. **Privacy-Zone Redaction Gate**: Before any mesh tile or entity attribute enters persistent storage, `11.SpatialPrivacyZoneAndRedactionEnforcer` masks restricted zones, confidential screens, personnel silhouettes, and sensitive signage.
3. **Multi-Resolution Mesh Fusion & Registration**: `EnvironmentReconstructionAndMeshStore` transforms incoming patches into `PersistentAnchorFrame` / `FacilityWorldFrame`, fuses overlapping scans into a watertight multi-resolution surface representation (fine metric surface mesh + volumetric occupancy grid), and records structural change deltas where physical objects were added or removed.
4. **Entity Graph Materialization**: `SpatialEntityGraphStore` instantiates or updates hierarchical spatial entities (`Facility` -> `Zone/Module` -> `EquipmentAssembly` -> `SubPart` and `AnchoredDigitalArtifact`), linking each entity to its hosting `PersistentAnchorFrame` and spatial bounding volume.
5. **Plane B Mesh Serving**: Once committed, persistent static facility and equipment meshes are immediately exposed over Plane B to `05.OcclusionAndPhysicalLightingSolver` (enabling virtual objects to hide accurately behind distant walls and pipes even outside the active `active depth sensor` range) and `03.RealTimeHitTestAndPhysicsQueryService` (for surface snapping and raycasts).

### 3.2 CAD/Schematic Part Alignment & Topological Reasoning

To support complex-equipment inspection and AI-guided repair, `04_World_Model` bridges physical scans with structured engineering models:

1. **Digital Twin Registration**: `08.DocumentAndSchematicIngestionPipeline` provides structured CAD assemblies and schematic part hierarchies (equipment tags, valve/breaker identifiers, nominal part geometries, and revision IDs).
2. **6DoF Sub-Part Binding**: When `06.FineGrainedPartPoseAndStateEstimator` identifies a physical machine, pipe manifold, or station panel and computes sub-component 6DoF poses (valves, gauges, fasteners, connectors), `DigitalTwinAndPartAlignmentRegistry` fuses those observations with `03.PersistentSpatialAnchorService` anchors in `PersistentAnchorFrame`. It persists the calibrated transform binding, serial/revision identifier, and **explicit alignment confidence bounds**. If `03` or `06` reports perceptual aliasing ambiguity (e.g., repeating pipe racks), the binding carries an `UnverifiedAlignment` flag so `07.ActionVerificationAndSafetyGuardrailGate` and `11.PhysicalSafetyAndLockoutMonitor` withhold hazardous step confirmation until secondary verification passes.
3. **Topology Graph Maintenance**: `SpatialRelationshipAndTopologyEngine` maintains directed typed edges connecting spatial entities across physical and logical domains:
   - `contains`: Structural containment (station module contains coolant rack; electrical cabinet contains breaker bank).
   - `connected_to`: Rigid mechanical or structural coupling (flange connected to manifold).
   - `feeds_fluid_to`: Directed fluid, gas, or hydraulic flow path (isolation valve feeds fluid to heat exchanger).
   - `electrically_isolates`: Upstream power/signal isolation dependency (breaker isolates motor controller).
   - `obstructs_access_to`: Geometric clearance/disassembly dependency (cowling panel obstructs access to sensor harness).
   - `annotated_by`: Binding from physical equipment entities to spatially pinned manual excerpts, caution notes, and field reports managed by `08.SpatialMarkupAndAnnotationBinder`.
4. **Context Serving to AI & UI**: On Plane C, `07.MultimodalSpatialContextAssembler` and `08.HybridSemanticAndGraphRetriever` traverse this topology to trace upstream isolation valves, downstream hazards, or access obstructions in milliseconds.

### 3.3 Bounded Spatial Working-Set & Multi-LOD Mesh Paging (§4.7)

Facility-scale environments can span thousands of cubic meters and tens of thousands of components. `EnvironmentReconstructionAndMeshStore`, coordinated with `09.LocalFirstEncryptedStorageService`, enforces deterministic spatial paging anchored to `03` `HeadsetBodyFrame`:

| Spatial Ring around `HeadsetBodyFrame` | Resident Mesh & Entity Fidelity | Purpose & Eviction Rule |
|---|---|---|
| **Near-Field Active Zone** (immediate reach & inspection radius) | Full-resolution geometry, fine CAD sub-part hierarchies, high-density occupancy grid | Supports sub-centimeter occlusion, hand/tool hit-testing, and fine repair overlays; highest eviction immunity |
| **Mid-Field Horizon Zone** (room / bay / corridor line-of-sight) | Decimated medium-LOD structural & equipment meshes, active topological neighbors | Supports macro occlusion behind walls/pipes and rapid relocalization without full sub-part detail |
| **Far-Field Coarse Proxy** (adjacent modules / connected rooms) | Coarse bounding proxies and topological graph stubs (`FacilityWorldFrame` skeleton) | Preserves upstream/downstream causal queries (`feeds_fluid_to`, `electrically_isolates`) at minimal memory cost |
| **Out-of-Bounds Cold Sectors** | Evicted from active headset RAM to `09.LocalFirstEncryptedStorageService` encrypted tiles | Evicted deterministically via spatial distance + hysteresis + active workflow pin check; never blocks Plane A |

Pinned procedural repair targets (active workflow entities locked by `07.MultiTierMemoryOrchestrator` and `11.PhysicalSafetyAndLockoutMonitor`) are protected from eviction during an ongoing procedure even if the operator momentarily steps away to retrieve a tool.

### 3.4 Incremental World Diffs & Non-LWW Safety-Tag Synchronization (§4.6 Invariant 4)

`WorldDiffAndSynchronizationEngine` logs all entity mutations, newly scanned structural modifications, updated CAD part alignments, and digital spatial markups as causal, cryptographically signed delta records in `FacilityWorldFrame`, persisted locally through `09.LocalFirstEncryptedStorageService` and exchanged across headsets/facility servers via `09.SpatialSynchronizationAndConflictResolver` on Plane C.

Critically, SpatialOS **forbids silent Last-Write-Wins (LWW) overwrites** on safety-critical world metadata:

- **Safety-Dominant Merge Lattice**: Hazard tags (`Pressurized`, `HighVoltage`, `HotSurface`, `ObstructedWalkway`), equipment lockout states (`LockedOut`, `TaggedOut`), and superseded engineering revision flags obey a join-semilattice merge rule rather than timestamp overwrite. If Headset A marks a valve `LockedOut` offline while Headset B (with stale state) records an inspection timestamp later in wall-clock time, the merged World Model preserves `LockedOut` / `HazardConflict`.
- **Authenticated Clearance Requirement**: Clearing a safety lockout or resolving a conflicting hazard state requires explicit multi-factor operator authorization verified by `09.IdentityRoleAndSessionService` and `11.PhysicalSafetyAndLockoutMonitor`, with immutable logging in `11.TamperEvidentAuditAndComplianceLogger`.
- **Revision Monotonicity**: Older engineering revisions or stale CAD alignments can never overwrite newer verified revisions through out-of-order offline sync.

---

## 4. Internal Modules and Specific Responsibilities

`04_World_Model` comprises five canonical internal modules that separate entity storage, mesh reconstruction, CAD twin alignment, topological reasoning, and conflict-safe synchronization.

| Canonical Module | Primary Plane | Core Responsibility | Key Inputs | Key Outputs |
|---|---|---|---|---|
| `SpatialEntityGraphStore` | Plane B & C | Hierarchical & relational persistence of facilities, rooms, equipment, sub-parts, and digital artifacts | Segmented detections (`06`), anchors (`03`), workspace artifacts (`01`/`02`), storage tiles (`09`) | Versioned entity records, bounding hierarchies, and Tier-2 Semantic World Graph queries (`07`, `08`) |
| `EnvironmentReconstructionAndMeshStore` | Plane B & C | Multi-resolution 3D mesh fusion, occupancy grids, surface labels, and `HeadsetBodyFrame`-centered LOD paging | Local surface meshes (`06`), `HeadsetBodyFrame` origin (`03`), privacy masks (`11`), encrypted tiles (`09`) | Persistent static facility/equipment meshes (`05`, `03`), structural change events |
| `DigitalTwinAndPartAlignmentRegistry` | Plane B & C | Binding scanned physical equipment/pipes/panels to CAD/schematic hierarchies and 6DoF sub-part transforms | Sub-part 6DoF poses & confidence (`06`), anchors (`03`), CAD hierarchies (`08`) | Calibrated twin-to-physical transforms, confidence bounds, revision tags (`07`, `05`, `01`) |
| `SpatialRelationshipAndTopologyEngine` | Plane B & C | Graph maintenance and traversal of physical, fluid, electrical, access, and markup relationships | Entity updates (`SpatialEntityGraphStore`), schematic/P&ID edges (`08`), spatial proximity (`06`) | Causal dependency paths, obstruction queries, and isolation chains (`07`, `08`, `11`) |
| `WorldDiffAndSynchronizationEngine` | Plane C | Causal delta capture, offline merge, and non-LWW safety-tag / revision conflict resolution | Local graph/mesh/twin mutations, remote deltas (`09`), safety invariants (`11`) | Signed encrypted deltas (`09`), deterministic merged world state, conflict alerts (`01`, `11`) |

### 4.1 `SpatialEntityGraphStore`
- **Inputs**: Classified object instances and spatial extents from `06.SemanticSegmentationAndObjectDetector`, `PersistentAnchorFrame` bindings from `03.PersistentSpatialAnchorService`, world-locked UI/markup entity requests from `01.VolumetricWorkspaceManager` and `08.SpatialMarkupAndAnnotationBinder`, and paged entity blocks from `09.LocalFirstEncryptedStorageService`.
- **Processing**: Maintains an indexed spatial scene graph partitioned by facility zones, supporting bounded spatial radius queries, semantic tag filtering, and lifecycle state transitions (`Discovered`, `Verified`, `Modified`, `Decommissioned`).
- **State Managed**: Canonical entity identifiers, parent-child containment hierarchy, `PersistentAnchorFrame` / `FacilityWorldFrame` coordinate bindings, bounding volumes, and semantic metadata.
- **Outputs**: Tier-2 Semantic World Graph query responses to `07.MultimodalSpatialContextAssembler`, `08.HybridSemanticAndGraphRetriever`, and `02.InterAppIntentAndCapabilityBroker`.
- **Failure Handling**: Isolates malformed or conflicting entity writes inside a quarantine branch until validated against schema and `11` capability permissions; falls back to locally cached entity snapshots if remote sync is unavailable.

### 4.2 `EnvironmentReconstructionAndMeshStore`
- **Inputs**: Incremental surface meshes, planes, and occupancy updates from `06.RealTimeMeshAndPlaneExtractor`, live `HeadsetBodyFrame` position from `03.CoordinateFrameHierarchyManager`, redaction polygons from `11.SpatialPrivacyZoneAndRedactionEnforcer`, and paged geometry blocks from `09.LocalFirstEncryptedStorageService`.
- **Processing**: Performs incremental multi-resolution volumetric/surface fusion in `PersistentAnchorFrame` coordinates, maintains semantic surface labels (wall, floor, bulkhead, pipe, walkway), detects persistent geometry differences (e.g., newly placed equipment obstructing a corridor), and executes continuous ring-based LOD streaming and memory-bounded eviction around `HeadsetBodyFrame`.
- **State Managed**: Active near-field high-LOD mesh cache, mid-field decimated mesh tiles, coarse proxies, volumetric occupancy grids, and LRU/distance eviction tables with workflow-pin locks.
- **Outputs**: Plane B persistent static facility/equipment meshes and twin geometry to `05.OcclusionAndPhysicalLightingSolver` and `03.RealTimeHitTestAndPhysicsQueryService`; free-space corridor updates to `11.PhysicalSafetyAndLockoutMonitor`.
- **Failure Handling**: On memory pressure, sheds far-field and non-pinned mid-field LODs deterministically while preserving near-field safety/occlusion geometry; rejects unredacted mesh patches before disk flush.

### 4.3 `DigitalTwinAndPartAlignmentRegistry`
- **Inputs**: Structured CAD/schematic part trees and revision IDs from `08.DocumentAndSchematicIngestionPipeline`, fine-grained 6DoF sub-part poses and confidence bounds from `06.FineGrainedPartPoseAndStateEstimator`, and `PersistentAnchorFrame` locks from `03.PersistentSpatialAnchorService`.
- **Processing**: Maps physical scanned sub-components (valves, gauges, fasteners, circuit breakers, station latches) to canonical twin node IDs, tracks per-part 6DoF transforms relative to parent assemblies, propagates alignment confidence and perceptual-aliasing flags, and verifies serial/revision parity against `08.VersionedKnowledgeAndMediaVault`.
- **State Managed**: Physical-to-CAD alignment records, articulated sub-part state history (open/closed, installed/removed), confidence metrics, and revision compatibility bindings.
- **Outputs**: Grounded twin transforms, cutaway registration frames, and alignment confidence states to `07.ActionVerificationAndSafetyGuardrailGate`, `05.VolumetricAndVectorPanelRenderer`, and `01.AdaptiveModalityPresenter`.
- **Failure Handling**: Marks alignments `LowConfidence` or `RevisionMismatch` whenever geometric residuals, aliasing flags, or serial plate mismatches occur, preventing downstream repair steps from binding to unverified hardware.

### 4.4 `SpatialRelationshipAndTopologyEngine`
- **Inputs**: Physical entity nodes from `SpatialEntityGraphStore`, schematic connectivity (`feeds_fluid_to`, `electrically_isolates`) extracted by `08.DocumentAndSchematicIngestionPipeline`, geometric clearance/occlusion geometry from `EnvironmentReconstructionAndMeshStore` and `06`, and spatial markups from `08.SpatialMarkupAndAnnotationBinder`.
- **Processing**: Constructs and indexes a typed directed multigraph over the six canonical SpatialOS predicates (`contains`, `connected_to`, `feeds_fluid_to`, `electrically_isolates`, `obstructs_access_to`, `annotated_by`), executing bounded graph traversals (e.g., upstream energy/pressure isolation tracing, access disassembly ordering).
- **State Managed**: Typed adjacency indices, edge provenance (CAD-derived vs. field-observed), and safety-critical isolation state annotations.
- **Outputs**: Causal dependency sub-graphs, access-obstruction lists, and lockout verification paths to `07.EquipmentInspectionAndRepairAgent`, `07.ActionVerificationAndSafetyGuardrailGate`, `08.HybridSemanticAndGraphRetriever`, and `11.PhysicalSafetyAndLockoutMonitor`.
- **Failure Handling**: Flags incomplete or conflicting schematic-vs-observed topology edges (e.g., an observed pipe bypass absent from the schematic) as `TopologyDiscrepancy` for operator/AI escalation rather than silently assuming isolation.

### 4.5 `WorldDiffAndSynchronizationEngine`
- **Inputs**: Local state mutations across the four sibling modules in `04`, active lockout/hazard tags from `11.PhysicalSafetyAndLockoutMonitor`, identity/role assertions from `09.IdentityRoleAndSessionService`, and incoming peer/server deltas from `09.SpatialSynchronizationAndConflictResolver`.
- **Processing**: Packages incremental diffs with causal vector clocks, applies `11.SpatialPrivacyZoneAndRedactionEnforcer` prior to egress, executes deterministic CRDT/lattice merges for spatial annotations and meshes, and strictly enforces **non-LWW safety-tag dominance and revision monotonicity** on lockouts, hazard tags, and twin/manual revisions.
- **State Managed**: Unsynchronized local diff log, causal clock state per facility zone, and unresolved conflict quarantine queue.
- **Outputs**: Encrypted world-diff payloads to `09.LocalFirstEncryptedStorageService` and `09.SpatialSynchronizationAndConflictResolver`; merge notifications to `01.SpatialNotificationAndAlertRouter`; audit events to `11.TamperEvidentAuditAndComplianceLogger`.
- **Failure Handling**: On safety-tag or revision conflict during sync, elevates the restrictive/hazard state immediately, notifies `01` and `11`, and blocks silent overwrite until authorized operator reconciliation.

---

## 5. Connections to Other Subsystems and Components

All cross-subsystem data exchanges flow over Plane B typed event streams, Plane C transactional buses (`09.CapabilityBrokerAndServiceBus`), or Governance gates (`11`).

| Direction | Peer Subsystem & Module | Transport Plane & Frame | Data Payload & Contract Semantics |
|---|---|---|---|
| Inbound | [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md) (`RealTimeMeshAndPlaneExtractor`, `SemanticSegmentationAndObjectDetector`, `FineGrainedPartPoseAndStateEstimator`) | Plane B (`LocalOdometryFrame` / `PersistentAnchorFrame`) | Reconstructed surface patches, semantic object classes, physical hazard tags, 6DoF CAD sub-part poses, and confidence bounds |
| Inbound | [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md) (`PersistentSpatialAnchorService`, `CoordinateFrameHierarchyManager`) | Plane B (`PersistentAnchorFrame` / `HeadsetBodyFrame`) | Locked anchor poses, confidence/aliasing bounds, `FacilityWorldFrame` calibration transforms, and `HeadsetBodyFrame` paging origin |
| Inbound | [08. Information System](../08_Information_System/08_Information_System.md) (`DocumentAndSchematicIngestionPipeline`, `SpatialMarkupAndAnnotationBinder`, `VersionedKnowledgeAndMediaVault`) | Plane C (`PersistentAnchorFrame` / `FacilityWorldFrame`) | CAD part hierarchies, schematic topology edges (`feeds_fluid_to`, `electrically_isolates`), revision baselines, and spatially pinned annotations (`annotated_by`) |
| Outbound | [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md) (`OcclusionAndPhysicalLightingSolver`, `VolumetricAndVectorPanelRenderer`) | Plane B (`PersistentAnchorFrame` / `FacilityWorldFrame`) | Persistent static facility/equipment meshes for occlusion/lighting and aligned digital twin cutaway transforms |
| Outbound | [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md) (`RealTimeHitTestAndPhysicsQueryService`, `CoordinateFrameHierarchyManager`) | Plane B (`PersistentAnchorFrame` / `FacilityWorldFrame`) | Static facility meshes for raycasting/snapping and `FacilityWorldFrame` anchor graph edges |
| Outbound | [07. AI Context Engine](../07_AI_Context_Engine/07_AI_Context_Engine.md) (`MultimodalSpatialContextAssembler`, `EquipmentInspectionAndRepairAgent`, `ActionVerificationAndSafetyGuardrailGate`) | Plane B & C (`PersistentAnchorFrame`) | Tier-2 Semantic World Graph entities, topological isolation/access paths, twin alignments, and alignment confidence bounds |
| Outbound / Inbound | [01. SpatialOS Experience Layer](../01_SpatialOS_Experience_Layer/01_SpatialOS_Experience_Layer.md) & [02. Application & Interaction Framework](../02_Application_and_Interaction_Framework/02_Application_and_Interaction_Framework.md) | Plane B & C | World-locked workspace anchor bindings, shared entity queries, and synchronization conflict alerts |
| Bidirectional | [09. Platform Services](../09_Platform_Services/09_Platform_Services.md) (`LocalFirstEncryptedStorageService`, `SpatialSynchronizationAndConflictResolver`, `CapabilityBrokerAndServiceBus`) | Plane C (`FacilityWorldFrame`) | Encrypted on-headset tile persistence, bounded-storage eviction coordination, and multi-headset/facility world-diff sync |
| Cross-Cutting | [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) (`SpatialPrivacyZoneAndRedactionEnforcer`, `PermissionBoundaryAndConsentManager`, `PhysicalSafetyAndLockoutMonitor`, `TamperEvidentAuditAndComplianceLogger`) | Governance Plane | Pre-persistence privacy masking, capability checks on entity access, non-LWW lockout merge priority, and compliance logging |

---

## 6. Required Devices, Sensors, and Components

`04_World_Model` has zero direct hardware driver dependencies; every physical input and hardware output traverses [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md), [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md), [09. Platform Services](../09_Platform_Services/09_Platform_Services.md), and [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md).

| Generic Hardware / Sensor Component | Indirect Path into / out of `04_World_Model` | Functional Role in World Modeling | Resource, Timing & Isolation Constraints |
|---|---|---|---|
| `active depth sensor` | Via `10` -> `06` -> `04.EnvironmentReconstructionAndMeshStore` | Supplies metric 3D geometry for watertight room, pipe, and machine mesh reconstruction | Redacted by `11` privacy zones before fusion into persistent multi-LOD tiles |
| `pass-through imaging camera` & `world-tracking camera` | Via `10` -> `06` & `03` -> `04` | Supplies visual texture/semantic cues for equipment classification, gauge/plate matching, and `PersistentAnchorFrame` binding | Raw pixels never stored in `04`; only redacted meshes, semantic descriptors, and anchor metadata persist |
| `inertial measurement unit` | Via `10` -> `03` -> `04` | Provides gravity vector alignment (`+Y` up) and continuous `HeadsetBodyFrame` motion driving spatial LOD paging | Paging origin updates throttled cleanly to Plane B cadence |
| `headset compute unit` | Host execution & local encrypted storage controller | Runs graph indexing, LOD mesh decimation, topology traversal, and deterministic CRDT/lattice diff merging | Enforces strict working-set RAM cap so `04` never contends with Plane A pose/render threads |
| `neural acceleration component` | Indirect via `06` -> `04` | Accelerates semantic segmentation and CAD part-pose inference feeding `SpatialEntityGraphStore` and `DigitalTwinAndPartAlignmentRegistry` | Asynchronous Plane B/C consumption |
| `headset optical display assembly` | Outbound via `04` -> `05` -> `10` | Renders static occlusion silhouettes, twin cutaway overlays, and repair highlights grounded by `04` geometry | Plane B tile streaming prevents frame-rate drops during rapid head turns |
| `low-latency wireless transceiver` | Bidirectional via `04` -> `09` -> `10` | Exchanges encrypted `WorldDiffAndSynchronizationEngine` deltas and shared `FacilityWorldFrame` anchors across headsets and facility servers | Operates strictly on Plane C with bandwidth-adaptive delta compression and offline queue resilience |
| `power and thermal management component` | Via `10` -> `09`/`04` | Signals thermal/battery constraints to throttle background mesh re-decimation and defer non-urgent Plane C sync | Safety-critical lockout deltas and near-field active paging remain prioritized |

---

## 7. Architecture and Data-Flow Diagrams

### Diagram A: Internal Module & Interface Architecture

```mermaid
flowchart TD
    subgraph SG_In ["Upstream Perception, Spatial Runtime and Information"]
        PE_In["06 Perception Engine - Meshes, Classes and Part Poses"]
        SR_In["03 Spatial Runtime - Anchors and HeadsetBodyFrame"]
        IS_In["08 Information System - CAD, Schematics and Markups"]
        Sec_Gate["11 Security Privacy and Safety - Redaction and Lockouts"]
    end

    subgraph SG_WM ["04 World Model"]
        WM_Graph["SpatialEntityGraphStore - Tier-2 Semantic Graph"]
        WM_Mesh["EnvironmentReconstructionAndMeshStore - Multi-LOD Paging"]
        WM_Twin["DigitalTwinAndPartAlignmentRegistry - CAD and Confidence"]
        WM_Topo["SpatialRelationshipAndTopologyEngine - Causal Edges"]
        WM_Sync["WorldDiffAndSynchronizationEngine - Non-LWW Safety Merge"]
    end

    subgraph SG_Out ["Downstream Rendering, AI and Persistence"]
        RE_Out["05 OcclusionAndPhysicalLightingSolver and Renderer"]
        SR_Query["03 RealTimeHitTestAndPhysicsQueryService"]
        AI_Out["07 MultimodalSpatialContextAssembler and GuardrailGate"]
        PS_Out["09 Encrypted Storage and Conflict Resolver"]
    end

    PE_In -->|"Redacted Surfaces and Objects"| Sec_Gate
    Sec_Gate -->|"Validated Plane B Updates"| WM_Mesh
    Sec_Gate -->|"Validated Entity Detections"| WM_Graph
    SR_In -->|"HeadsetBodyFrame Paging Origin"| WM_Mesh
    SR_In -->|"PersistentAnchorFrame and Confidence"| WM_Twin
    PE_In -->|"6DoF Sub-Part Pose and Aliasing Flag"| WM_Twin
    IS_In -->|"CAD Hierarchies and Revision IDs"| WM_Twin
    IS_In -->|"Schematic Edges and Markups"| WM_Topo

    WM_Mesh -->|"Structural Change Events"| WM_Graph
    WM_Graph -->|"Entity Nodes and Hierarchies"| WM_Topo
    WM_Twin -->|"Aligned Twin Parts and Confidence"| WM_Topo

    WM_Graph -->|"Entity Mutations"| WM_Sync
    WM_Mesh -->|"Mesh Tile Deltas"| WM_Sync
    WM_Twin -->|"Alignment Deltas"| WM_Sync
    WM_Topo -->|"Topology and Lockout Edges"| WM_Sync
    Sec_Gate -->|"Safety Lockout Priority Rules"| WM_Sync

    WM_Mesh -->|"Static Facility Meshes Plane B"| RE_Out
    WM_Mesh -->|"Static Collision Meshes Plane B"| SR_Query
    WM_Twin -->|"Twin Transforms and Confidence"| AI_Out
    WM_Topo -->|"Isolation and Access Paths"| AI_Out
    WM_Graph -->|"Semantic World Queries"| AI_Out
    WM_Sync <-->|"Encrypted Tiles and Peer Deltas"| PS_Out
```

### Diagram B: Bounded LOD Paging, CAD Alignment & Non-LWW Safety Synchronization Flow

```mermaid
sequenceDiagram
    participant SR as "03 Spatial Runtime"
    participant PE as "06 Perception Engine"
    participant WM_Mesh as "04 EnvironmentReconstructionAndMeshStore"
    participant WM_Twin as "04 DigitalTwinAndPartAlignmentRegistry"
    participant WM_Sync as "04 WorldDiffAndSynchronizationEngine"
    participant PS as "09 Platform Services"
    participant Sec as "11 Security Privacy and Safety"

    SR->>WM_Mesh: Update HeadsetBodyFrame Paging Origin
    WM_Mesh->>PS: Fetch Near-Field High-LOD Tiles and Evict Out-of-Bounds Sectors
    WM_Mesh->>Sec: Verify No Pinned Active Repair Targets Evicted

    PE->>WM_Twin: Sub-Part 6DoF Pose, Gauge State and Aliasing Confidence
    SR->>WM_Twin: PersistentAnchorFrame Transform and Covariance
    WM_Twin->>WM_Twin: Bind Physical Part to CAD Revision and Flag Confidence

    par Offline Multi-Headset Conflict Resolution
        PS->>WM_Sync: Deliver Peer Headset Delayed World Diff on Reconnect
        WM_Sync->>Sec: Check Safety-Tag and Lockout Merge Policy
        alt Peer Diff Attempts LWW Overwrite of Active Lockout
            WM_Sync->>Sec: Reject Overwrite and Preserve Dominant Lockout State
            WM_Sync->>Sec: Write Tamper-Evident Conflict Audit Entry
        else Compatible Mesh or Annotation Delta
            WM_Sync->>WM_Mesh: Apply Deterministic CRDT Tile Update
            WM_Sync->>PS: Persist Merged State to LocalFirstEncryptedStorageService
        end
    end
```
