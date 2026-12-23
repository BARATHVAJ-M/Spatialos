# 06. Perception Engine

> **Parent Architecture:** [SpatialOS Master Architecture](../00_SpatialOS_Master_Architecture.md)  
> **Execution Planes:** Plane A/B Boundary (Dynamic Occlusion Ring Buffer), Plane B (Near-Real-Time Perception & Interaction Plane), Cross-Cutting Security, Privacy & Safety Governance Plane  
> **Coordinate Consumers / Producers:** Consumes `SensorFrame` (`10`) & `LocalOdometryFrame` / `PersistentAnchorFrame` (`03`); emits in `HeadsetBodyFrame`, `LocalOdometryFrame`, and `PersistentAnchorFrame`

---

## 1. Why the Subsystem Exists

Raw optical, depth, acoustic, and ocular signals arriving from headset hardware are noisy, asynchronous across sensing modalities, distorted by wide-angle optics, and devoid of physical or semantic meaning. A pass-through pixel array does not know whether a curved metallic silhouette is a pressurized coolant pipe, an operator's gloved hand reaching for a tool, or an open floor hatch; likewise, raw acoustic waveforms from a `spatial microphone array` contain ambient machinery noise rather than structured operator intent.

Attempting to scatter vision, depth meshing, audio intent, and object recognition ad hoc across individual applications or inside the real-time rendering loop creates severe architectural failures:

1. **Broken Occlusion and Spatial Disbelief**: If virtual repair arrows or cutaway schematics are rendered without continuous live depth and dynamic surface geometry, virtual overlays appear floating *in front of* the wearer's own hands or physical pipes—destroying depth cues and causing operators to misjudge reach distances near hazardous machinery.
2. **Untrusted Sensor Exposure and Privacy Leakage**: Granting third-party apps or external services direct access to `pass-through imaging camera`, `eye-gaze tracking sensor`, or `spatial microphone array` streams exposes bystander faces, proprietary control screens, ocular biometrics, and ambient conversations. All raw interpretation must be confined inside trusted OS enclaves that emit only sanitized semantic tokens, geometries, and interaction primitives.
3. **Blindness to Fine-Grained Equipment State and Perceptual Aliasing**: Generic room meshing cannot read an analog pressure needle, verify whether a breaker toggle is open or locked, or disambiguate one valve from five identical neighboring valves in an industrial pipe rack.
4. **Hazard Blindness and Adversarial Physical Inputs**: Without real-time hazard-proximity perception, an operator wearing an opaque VR or heavily dimmed AR workspace could step into a moving mechanism or open drop-off. Conversely, without strict provenance isolation on scanned physical text (labels, stickers, screens), malicious or corrupted text in the environment could inject deceptive instructions into downstream AI reasoning.

`06_Perception_Engine` exists as SpatialOS's enclave-governed sensory interpretation core—transforming raw multimodal hardware streams into metric dynamic geometry, semantic scene understanding, sub-millimeter equipment part poses, physical hazard alerts, and fused user interaction primitives.

---

## 2. What It Does

`06_Perception_Engine` converts calibrated optical, depth, inertial, ocular, hand, and acoustic hardware streams into structured geometric, semantic, and kinematic understanding of both the physical environment and the headset wearer.

### Core Responsibilities

- **Hardware-Clocked Multimodal Preprocessing**: Synchronizes, rectifies, undistorts, and depth-aligns `world-tracking camera`, `pass-through imaging camera`, `active depth sensor`, and `inertial measurement unit` frames inside `11`-enforced sensor enclaves.
- **Dynamic Occlusion & Environment-to-XR Reconstruction**: Streams a low-latency dynamic depth and local occlusion mesh ring buffer across the Plane A/B boundary to `05.OcclusionAndPhysicalLightingSolver` (covering moving hands, tools, and dynamic machinery), while extracting persistent planar surfaces, structural edges, and free-space corridors for `04.EnvironmentReconstructionAndMeshStore`.
- **Semantic Scene & Physical Hazard Detection**: Classifies architectural structures (walls, bulkheads, floors, walkways) and technical equipment (pumps, valves, manifolds, gauges, panels, conduits), while detecting proximate physical hazards (moving mechanisms, open hatches, floor obstructions, thermal/fluid anomalies) for `11.PhysicalSafetyAndLockoutMonitor`.
- **Fine-Grained Sub-Part Pose, Gauge & Defect Estimation**: Computes 6DoF alignment of machine, pipe, and station-module sub-components against registered CAD/reference templates, reads analog/digital gauge states, indicator lights, and valve positions, detects physical defects, and emits explicit **alignment confidence bounds and perceptual-aliasing flags**.
- **Enclave-Contained Gaze, Hand & Acoustic Intent Extraction**: Extracts articulated 3D hand skeletons, ocular gaze vectors/fixation targets, operator proximity to hazards/equipment, and enclave-contained wake-word and speech-to-intent tokens from beamformed `spatial microphone array` audio.
- **Untrusted Scanned-Text Provenance Isolation**: Tags all OCR, serial-plate, barcode, and signage text extracted from physical surfaces as untrusted environmental data prior to leaving `06`, preventing prompt-injection or control hijacking in `07` and `11`.

### Explicit Ownership Boundaries

| Capability Area | Owned by `06_Perception_Engine` | Explicitly Delegated to Peer Subsystems |
|---|---|---|
| Raw sensor driver control & clock stamping | Consumes enclave-gated calibrated streams in `SensorFrame` | Hardware register access, exposure control, and acoustic beamforming owned by [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) |
| 6DoF head odometry & global anchor graphs | Supplies auxiliary local geometry & sub-part alignment cues | Plane A VIO pose synthesis, 5-level frame tree, and `PersistentAnchorFrame` management owned by [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md) |
| Long-term facility mesh & CAD twin storage | Streams transient meshes, detections, and sub-part 6DoF estimates | Multi-LOD mesh paging, entity graph persistence, and twin/topology storage owned by [04. World Model](../04_World_Model/04_World_Model.md) |
| Multimodal command fusion & app routing | Emits normalized 3D hand skeletons, gaze targets, and speech intents | Temporal pinch/gaze/voice fusion and app action dispatch owned by [02. Application & Interaction Framework](../02_Application_and_Interaction_Framework/02_Application_and_Interaction_Framework.md) |
| Repair diagnosis & safety verification | Supplies live part states, gauge readings, confidence bounds, and untrusted text | Procedural reasoning, SOP verification, and repair step authoring owned by [07. AI Context Engine](../07_AI_Context_Engine/07_AI_Context_Engine.md) |
| Enclave boundaries & hazard interlock actuation | Executes within raw sensor enclaves & emits hazard detections | Policy enforcement, privacy-zone masks, and VR/dimmer lockout triggers owned by [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) |

### QoS, Latency & Offline Guarantees

- **Plane A/B Occlusion Ring Buffer**: Dynamic depth maps and local hand/tool/pipe occlusion meshes update continuously in `LocalOdometryFrame` via lock-free Plane A/B ring buffers so `05.OcclusionAndPhysicalLightingSolver` never drops frames waiting on semantic inference.
- **Thermal-Aware Neural Scheduling**: Heavy semantic and fine-grained CAD pose estimators run asynchronously on the `neural acceleration component` under `10.ComputeNeuralAndPowerGovernor` thermal budgets, automatically degrading semantic refresh cadence before impacting Plane A tracking or rendering.
- **Full Offline Capability**: All perception pipelines—surface meshing, equipment segmentation, sub-part pose fitting, gauge reading, wake-word spotting, and local speech-to-intent extraction—run autonomously on-headset without external connectivity.

---

## 3. How It Works Top-to-Bottom

### 3.1 Enclave-Gated Preprocessing & Dynamic Occlusion Fast Path

1. **Synchronized Sensor Ingestion**: `10.HeadsetSensorAcquisitionDriverHost` delivers hardware-clock-aligned `world-tracking camera`, `pass-through imaging camera`, `active depth sensor`, and `inertial measurement unit` frames into `11.RawSensorFeedIsolationGate`.
2. **Rectification & Cross-Sensor Registration**: `VisualInertialAndDepthPreprocessingPipeline` queries `03.CoordinateFrameHierarchyManager` for `SensorFrame`-to-`LocalOdometryFrame` transforms, performs lens distortion correction, stereo depth/active-depth temporal filtering, and photometric normalization inside the trusted enclave.
3. **Plane A/B Dynamic Occlusion Ring Buffer**: `VisualInertialAndDepthPreprocessingPipeline` and `RealTimeMeshAndPlaneExtractor` compute a near-field dense depth map and fast incremental surface mesh of moving objects (operator hands, handheld tools, moving valves/pistons, passing personnel) in `LocalOdometryFrame`. These frames are pushed into a bounded Plane A/B shared-memory ring buffer consumed directly by `05.OcclusionAndPhysicalLightingSolver`, ensuring accurate per-pixel real-over-virtual occlusion without waiting for slower Plane B semantic passes.
4. **Environment-to-XR Structural Extraction**: Concurrently on Plane B, `RealTimeMeshAndPlaneExtractor` clusters planar primitives (floors, walls, bulkheads, workbenches), extracts sharp structural edges, and maps traversable free-space corridors, emitting privacy-filtered surface tiles to `04.EnvironmentReconstructionAndMeshStore`.

### 3.2 Semantic Scene Understanding & Hazard-Proximity Detection

`SemanticSegmentationAndObjectDetector` executes quantized neural inference on the `neural acceleration component` over rectified pass-through/depth tensors:

1. **Architectural & Equipment Labeling**: Assigns semantic class masks and 3D oriented bounding boxes across architectural elements (`Wall`, `Bulkhead`, `Floor`, `Walkway`, `Hatch`) and technical assets (`Pump`, `Valve`, `PipeManifold`, `PressureGauge`, `ElectricalPanel`, `Conduit`).
2. **Physical Hazard Detection (Safety Invariant 3)**: Continuously scans the operator's near-field trajectory (`HeadsetBodyFrame` velocity + forward depth corridor) for active physical hazards—moving rotating machinery, unguarded floor openings, protruding pipes at head height, walkway obstacles, or visible fluid leaks/sparks. Detections emit high-priority hazard-proximity events to `11.PhysicalSafetyAndLockoutMonitor`, triggering the hard interlock that prevents `01.SpatialShellCompositor` and `05.RealityBlendingAndPassThroughCompositor` from entering opaque VR or heavy optical dimming whenever proximate physical hazards are present.

### 3.3 Fine-Grained Sub-Part Pose, Gauge Reading & Perceptual-Aliasing Gate

When the operator inspects complex equipment (an industrial pipe rack, hydraulic pump assembly, or spacecraft station rack), `FineGrainedPartPoseAndStateEstimator` activates focused high-resolution analysis around the operator's gaze fixation target:

1. **CAD/Reference Sub-Part Alignment**: Queries `04.DigitalTwinAndPartAlignmentRegistry` for candidate assembly geometry and sub-part hierarchies (valves, fasteners, connectors, breaker toggles, module latches). Performs multi-view geometric feature matching and depth-ICP refinement to estimate 6DoF sub-part poses in `PersistentAnchorFrame`.
2. **Confidence Bounds & Perceptual-Aliasing Check (Safety Invariant 2)**: Computes explicit translational/rotational uncertainty bounds and tests geometric distinctiveness against visually similar neighboring units (common in repeating valve manifolds or modular bays). When visual distinctiveness is insufficient or alignment residuals exceed tolerance, `FineGrainedPartPoseAndStateEstimator` flags the pose as `AmbiguousAliasing` or `LowConfidence`. Downstream `04.DigitalTwinAndPartAlignmentRegistry`, `05.VolumetricAndVectorPanelRenderer`, and `07.ActionVerificationAndSafetyGuardrailGate` suppress or visibly warn on uncertain overlays and block hazardous step confirmation until fiducial, barcode, or serial-tag verification succeeds.
3. **Gauge, Indicator & Defect Reading**: Extracts sub-region state semantics—analog dial needle angles, multi-segment digital readouts, indicator LED colors/blink patterns, physical valve handle angles (open/throttled/closed), fastener seating, and surface defects (corrosion, fractures, fluid sheen)—emitting structured state observations with calibrated confidence intervals to `04` and `07`.

### 3.4 Untrusted Scanned-Text Isolation (§4.7)

Physical environments routinely contain printed labels, warning placards, serial plates, display screens, and handwritten notes. Any text decoded by `SemanticSegmentationAndObjectDetector` or `FineGrainedPartPoseAndStateEstimator` is wrapped in a strict `UntrustedEnvironmentalText` provenance envelope inside `06` before exiting the subsystem:

- Scanned text strings are stripped of executable or directive privilege, tagged with source 3D coordinates, confidence, and physical surface origin, and routed strictly as passive data fields to `04` / `07.MultimodalSpatialContextAssembler`.
- Neither `06` nor any downstream module permits scanned environmental text to mutate system rules, bypass `07.ActionVerificationAndSafetyGuardrailGate`, or override `11.PhysicalSafetyAndLockoutMonitor` lockout states—neutralizing physical prompt-injection attacks (e.g., adversarial instructions printed on equipment stickers).

### 3.5 Enclave-Contained Gaze, Hand & Acoustic Intent Tracking

`GazeHandAndUserContextTracker` unifies operator-centric signals in `HeadsetBodyFrame` / `LocalOdometryFrame`:

- **Ocular Gaze & Fixation**: Consumes `eye-gaze tracking sensor` vectors from `10.BiometricAndInteractionHardwareBridge` inside the `11` enclave, resolving 3D ray intersections against `04` / `03` entities to identify the active fixation target without leaking raw iris/biometric imagery.
- **Articulated 3D Hand Kinematics**: Estimates 21-joint left/right 3D hand skeletons, wrist frames, and tool-in-hand poses from `hand-tracking optical sensor` streams, supplying both interaction skeletons to `02.MultimodalInputFusionEngine` and hand proximity to energized/hot equipment for `11.PhysicalSafetyAndLockoutMonitor`.
- **Enclave-Gated Wake-Word & Speech-to-Intent Extraction**: Consumes beamformed acoustic streams from `10.BiometricAndInteractionHardwareBridge` (`spatial microphone array`) strictly gated through `11.RawSensorFeedIsolationGate` (Governance + Plane B, `HeadsetBodyFrame`). Executes low-power on-device wake-word spotting followed by speech-to-intent extraction (emitting structured intent frames and sanitized command tokens rather than raw audio buffers) to `02.MultimodalInputFusionEngine`. Raw acoustic buffers never exit the enclave unless explicit operator consent and `11` redaction apply for field-report voice annotations (`08.MediaCaptureAndFieldReportGenerator`).

---

## 4. Internal Modules and Specific Responsibilities

`06_Perception_Engine` is partitioned into five canonical internal modules separating sensor preprocessing, geometric meshing, semantic/hazard detection, sub-part metrology, and user-context tracking.

| Canonical Module | Primary Plane | Core Responsibility | Key Inputs | Key Outputs |
|---|---|---|---|---|
| `VisualInertialAndDepthPreprocessingPipeline` | Plane A/B | Clock sync, rectification, undistortion, depth filtering, and enclave stream conditioning | Raw camera, depth, IMU (`10` via `11`), frame transforms (`03`) | Rectified/aligned multimodal tensors and live depth buffers (`RealTimeMeshAndPlaneExtractor`, `05`) |
| `RealTimeMeshAndPlaneExtractor` | Plane A/B & B | Real-time local occlusion meshing, planar surface clustering, and free-space corridor extraction | Aligned depth & camera frames, `LocalOdometryFrame` poses (`03`) | Plane A/B dynamic occlusion ring buffer (`05`), local collision meshes (`03`), surface tiles (`04`) |
| `SemanticSegmentationAndObjectDetector` | Plane B | Architectural and equipment classification, physical hazard detection, and untrusted text isolation | Rectified color/depth tensors, local surface segments | Semantic object labels, oriented 3D boxes, hazard proximity alerts (`11`), untrusted OCR payloads (`07`) |
| `FineGrainedPartPoseAndStateEstimator` | Plane B | 6DoF CAD sub-part alignment, gauge/valve/LED state reading, defect detection, and aliasing checks | Gaze-focused high-res crops/depth, CAD templates (`04`), anchors (`03`) | Sub-part 6DoF poses, confidence/aliasing bounds, gauge/defect states (`04`, `07`) |
| `GazeHandAndUserContextTracker` | Governance + Plane B | 3D hand skeleton extraction, gaze fixation targeting, enclave wake-word/speech-to-intent, and hazard proximity | `eye-gaze`, `hand-tracking`, and enclave-gated `spatial microphone array` (`10`/`11`) | Articulated hands, gaze target, extracted voice intent (`02`), user-equipment proximity (`11`, `07`) |

### 4.1 `VisualInertialAndDepthPreprocessingPipeline`
- **Inputs**: Synchronized `world-tracking camera`, `pass-through imaging camera`, `active depth sensor`, and `inertial measurement unit` streams from `10.HeadsetSensorAcquisitionDriverHost` inside `11.RawSensorFeedIsolationGate` (`SensorFrame`), plus `03.CoordinateFrameHierarchyManager` frame transforms.
- **Processing**: Executes hardware-clock cross-stream pairing, optical undistortion, temporal depth denoising, depth-to-color reprojection, and motion-compensated de-skewing using IMU rotation rates.
- **State Managed**: Active optical calibration tables, temporal depth filter history, and pre-allocated enclave tensor buffers.
- **Outputs**: Calibrated, time-aligned RGB-D and grayscale pyramids for sibling `06` modules; high-frequency live depth maps directly into the Plane A/B occlusion ring buffer consumed by `05.OcclusionAndPhysicalLightingSolver`.
- **Failure Handling**: Drops stale or clock-desynchronized sensor packets cleanly; switches depth synthesis to stereo pass-through disparity fallback if the `active depth sensor` experiences sunlight washout or thermal throttling.

### 4.2 `RealTimeMeshAndPlaneExtractor`
- **Inputs**: Aligned depth maps and camera keyframes from `VisualInertialAndDepthPreprocessingPipeline`, plus continuous `LocalOdometryFrame` poses from `03.CoordinateFrameHierarchyManager`.
- **Processing**: Runs incremental volumetric TSDF/surfel integration over a sliding local volume around `HeadsetBodyFrame`, extracts watertight triangle patches for dynamic occluders (hands, tools, moving pipes), detects dominant architectural planes, and computes traversable corridor clearance masks.
- **State Managed**: Sliding local volumetric grid (`LocalOdometryFrame`), dynamic triangle patch double-buffer, and incremental mesh diff queue.
- **Outputs**: Plane A/B dynamic local occlusion mesh ring buffer to `05.OcclusionAndPhysicalLightingSolver`; dynamic hit-test meshes to `03.RealTimeHitTestAndPhysicsQueryService`; static-candidate surface patches and corridor maps to `04.EnvironmentReconstructionAndMeshStore`.
- **Failure Handling**: Resets corrupted local volumetric chunks on `03` `TrackingLost` transitions to prevent smeared ghost geometry from polluting `04` or `05`.

### 4.3 `SemanticSegmentationAndObjectDetector`
- **Inputs**: Rectified RGB-D tensors from `VisualInertialAndDepthPreprocessingPipeline`, local planar/structural context from `RealTimeMeshAndPlaneExtractor`, and privacy-zone masks from `11.SpatialPrivacyZoneAndRedactionEnforcer`.
- **Processing**: Executes neural object detection and panoptic segmentation on the `neural acceleration component`, classifying structural boundaries and industrial/station equipment, detecting physical hazards (moving parts, open drops, corridor obstructions, leaks), and wrapping any recognized text strings in `UntrustedEnvironmentalText` provenance envelopes.
- **State Managed**: Short-term multi-frame 3D tracklets (suppressing per-frame flicker), active hazard candidate list, and dynamic thermal-scaled model tier state.
- **Outputs**: Semantic entity detections to `04.SpatialEntityGraphStore`; physical hazard proximity alerts to `11.PhysicalSafetyAndLockoutMonitor` and `01.SpatialNotificationAndAlertRouter`; isolated `UntrustedEnvironmentalText` records to `07.MultimodalSpatialContextAssembler`.
- **Failure Handling**: Falls back to lightweight geometric obstacle/drop-off detection if neural inference throttles under thermal load, preserving physical hazard alerting even at reduced semantic granularity.

### 4.4 `FineGrainedPartPoseAndStateEstimator`
- **Inputs**: High-resolution pass-through/depth regions of interest guided by `GazeHandAndUserContextTracker` fixation, CAD/reference part geometries from `04.DigitalTwinAndPartAlignmentRegistry`, and `PersistentAnchorFrame` priors from `03.PersistentSpatialAnchorService`.
- **Processing**: Executes coarse-to-fine 6DoF sub-part pose estimation (keypoint + dense depth ICP), checks geometric uniqueness across repeating neighboring structures to detect perceptual aliasing, reads dial/digital gauge states, indicator LEDs, and valve positions, and evaluates surface anomaly/defect classifiers.
- **State Managed**: Active target assembly hypotheses, per-sub-part Kalman-smoothed pose/state estimates, and confidence/aliasing history.
- **Outputs**: 6DoF sub-part transforms, explicit alignment confidence bounds, aliasing flags, and live gauge/valve/defect states to `04.DigitalTwinAndPartAlignmentRegistry` and `07.ActionVerificationAndSafetyGuardrailGate` (Plane B, `PersistentAnchorFrame`).
- **Failure Handling**: Never forces a high-confidence output under ambiguity; emits explicit `AmbiguousAliasing` or `OccludedPart` states triggering fiducial/serial verification gates in `07` and `11`.

### 4.5 `GazeHandAndUserContextTracker`
- **Inputs**: Calibrated `eye-gaze tracking sensor` vectors, `hand-tracking optical sensor` frames, and beamformed `spatial microphone array` audio from `10.BiometricAndInteractionHardwareBridge` strictly via `11.RawSensorFeedIsolationGate` (`HeadsetBodyFrame`); equipment/hazard bounds from `04` and `SemanticSegmentationAndObjectDetector`.
- **Processing**: Tracks binocular gaze rays, fixation dwell/saccade state, and vergence depth; reconstructs 3D articulated hand joints and grasp/tool-contact states; executes enclave-contained wake-word detection and speech-to-intent extraction; and computes operator hand/body clearance relative to nearby hazards.
- **State Managed**: Gaze fixation target buffer, left/right kinematic hand filter states, wake-word armed state machine, and active user-proximity warning flags.
- **Outputs**: Articulated 3D hands, gaze fixation target, and extracted voice intent tokens to `02.MultimodalInputFusionEngine` (Plane B); active gaze target to `FineGrainedPartPoseAndStateEstimator` and `07.MultimodalSpatialContextAssembler`; operator proximity hazard alerts to `11.PhysicalSafetyAndLockoutMonitor`.
- **Failure Handling**: Suppresses voice intent emission on low acoustic SNR or missing wake-word authentication; flags `HandTrackingOccluded` cleanly (e.g., inside deep equipment bays) so `02.AccessibilityAndErgonomicsAdapter` shifts seamlessly to gaze+voice interaction.

---

## 5. Connections to Other Subsystems and Components

`06_Perception_Engine` bridges low-level enclave sensor streams (`10`/`11`) with real-time occlusion (`05`), spatial anchoring (`03`), world persistence (`04`), multimodal interaction (`02`), and AI context (`07`).

| Direction | Peer Subsystem & Module | Transport Plane & Frame | Data Payload & Contract Semantics |
|---|---|---|---|
| Inbound | [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) (`HeadsetSensorAcquisitionDriverHost`) via [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) (`RawSensorFeedIsolationGate`) | Plane A + Governance (`SensorFrame`) | Synchronized `inertial measurement unit`, `world-tracking camera`, `pass-through imaging camera`, and `active depth sensor` streams |
| Inbound | [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) (`BiometricAndInteractionHardwareBridge`) via [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) (`RawSensorFeedIsolationGate`) | Governance + Plane B (`HeadsetBodyFrame`) | Enclave-gated beamformed `spatial microphone array` audio, `eye-gaze tracking sensor` vectors, and `hand-tracking optical sensor` frames |
| Inbound | [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md) (`CoordinateFrameHierarchyManager`, `PersistentSpatialAnchorService`) | Plane A & B (`LocalOdometryFrame` / `PersistentAnchorFrame`) | Time-indexed extrinsic/odometry transforms and anchor priors for world-consistent meshing and part pose |
| Inbound | [04. World Model](../04_World_Model/04_World_Model.md) (`DigitalTwinAndPartAlignmentRegistry`) | Plane B (`PersistentAnchorFrame`) | Registered CAD/reference part geometries and nominal states for fine-grained sub-part alignment |
| Outbound | [05. Rendering Engine](../05_Rendering_Engine/05_Rendering_Engine.md) (`OcclusionAndPhysicalLightingSolver`) | Plane A/B Ring Buffer (`LocalOdometryFrame`) | Live dynamic depth maps and local occlusion meshes (moving hands, tools, pipes) |
| Outbound | [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md) (`RealTimeHitTestAndPhysicsQueryService`) | Plane B (`LocalOdometryFrame`) | Dynamic local surface meshes for immediate raycast and snapping |
| Outbound | [04. World Model](../04_World_Model/04_World_Model.md) (`EnvironmentReconstructionAndMeshStore`, `SpatialEntityGraphStore`, `DigitalTwinAndPartAlignmentRegistry`) | Plane B (`LocalOdometryFrame` / `PersistentAnchorFrame`) | Reconstructed room/equipment patches, semantic entity detections, 6DoF sub-part poses, and explicit confidence/aliasing bounds |
| Outbound | [02. Application & Interaction Framework](../02_Application_and_Interaction_Framework/02_Application_and_Interaction_Framework.md) (`MultimodalInputFusionEngine`) | Plane B (`HeadsetBodyFrame` / `LocalOdometryFrame`) | Articulated 3D hand skeletons, gaze fixation target, and extracted speech-to-intent tokens |
| Outbound | [07. AI Context Engine](../07_AI_Context_Engine/07_AI_Context_Engine.md) (`MultimodalSpatialContextAssembler`, `ActionVerificationAndSafetyGuardrailGate`) | Plane B (`PersistentAnchorFrame`) | Live gauge/valve/defect observations, part alignment confidence bounds, and provenance-isolated `UntrustedEnvironmentalText` |
| Cross-Cutting | [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) (`RawSensorFeedIsolationGate`, `SpatialPrivacyZoneAndRedactionEnforcer`, `PhysicalSafetyAndLockoutMonitor`) | Governance Plane | Enclave sensor containment, privacy-zone masking, and real-time physical hazard / moving-equipment alerts enforcing VR & dimming interlocks |

---

## 6. Required Devices, Sensors, and Components

`06_Perception_Engine` relies on calibrated headset sensory and neural compute hardware accessed strictly through `10_Device_Abstraction_Layer` and `11.RawSensorFeedIsolationGate`.

| Generic Hardware / Sensor Component | Signal Direction | Role in `06_Perception_Engine` | Calibration, Timing & Isolation Requirements |
|---|---|---|---|
| `active depth sensor` | Inbound (via `10`/`11`) | Captures dense metric 3D geometry for live hand/tool occlusion, surface meshing, and fine-grained CAD ICP fitting | Factory depth-to-color extrinsic calibration; synchronized hardware trigger; thermal drift correction |
| `pass-through imaging camera` | Inbound (via `10`/`11`) | Supplies binocular color imagery for semantic equipment detection, gauge/LED reading, defect inspection, and OCR extraction | Global/synchronized shutter exposure alignment with `active depth sensor`; raw frames confined inside `11` enclave |
| `world-tracking camera` | Inbound (via `10`/`11`) | Provides wide-field monochrome context for structural edge extraction and wide-angle obstacle/corridor awareness | Shared hardware timestamp clock with IMU and pass-through sensors |
| `inertial measurement unit` | Inbound (via `10`/`11`) | Supplies angular velocity for image motion de-skewing and temporal depth integration stability | Sub-millisecond timestamp alignment via `VisualInertialAndDepthPreprocessingPipeline` |
| `eye-gaze tracking sensor` | Inbound (via `10`/`11`) | Delivers ocular gaze vectors, pupil/blink state, and vergence cues to resolve operator fixation targets | Raw ocular imagery strictly isolated inside `11` enclave; per-user gaze calibration bound to `09.IdentityRoleAndSessionService` |
| `hand-tracking optical sensor` | Inbound (via `10`/`11`) | Wide downward/forward optical views reconstructing articulated 3D finger/palm kinematics and tool holds | Synchronized to `HeadsetBodyFrame`; low-latency Plane B delivery to `GazeHandAndUserContextTracker` |
| `spatial microphone array` | Inbound (via `10`/`11`) | Beamformed, noise-suppressed directional audio for enclave-contained wake-word spotting and speech-to-intent extraction | `hardware sensor privacy indicator` hardwired to power rail; raw audio confined to `11` enclave unless explicit recording consent granted |
| `neural acceleration component` | Compute Accelerator | Executes quantized segmentation, object detection, hand pose, gauge reading, and wake-word/ASR neural graphs | Dynamically budget-capped by `10.ComputeNeuralAndPowerGovernor` so thermal load never stalls Plane A |
| `headset compute unit` | Compute Host | Executes depth filtering, TSDF meshing, ICP sub-part refinement, and Plane A/B ring-buffer scheduling | Enforces memory enclave boundaries isolating raw sensor buffers from untrusted app address spaces |
| `hardware sensor privacy indicator` | Hardware Safety Cue | Visually signals active capture whenever camera, depth, or microphone rails are energized for `06` | Hardware-enforced coupling managed by `10` and audited by `11` |

---

## 7. Architecture and Data-Flow Diagrams

### Diagram A: Internal Module & Interface Architecture

```mermaid
flowchart TD
    subgraph SG_In ["10 Device Abstraction Layer and 11 Enclave Gate"]
        DAL_Vis["HeadsetSensorAcquisitionDriverHost - Camera Depth IMU"]
        DAL_Bio["BiometricAndInteractionHardwareBridge - Gaze Hand Mic"]
        Sec_Enclave["11 RawSensorFeedIsolationGate and Privacy Enforcer"]
    end

    subgraph SG_PE ["06 Perception Engine"]
        PE_Pre["VisualInertialAndDepthPreprocessingPipeline - Sync and Rectify"]
        PE_Mesh["RealTimeMeshAndPlaneExtractor - Dynamic Occlusion Mesh"]
        PE_Sem["SemanticSegmentationAndObjectDetector - Objects Hazards OCR"]
        PE_Part["FineGrainedPartPoseAndStateEstimator - CAD Pose and Gauges"]
        PE_User["GazeHandAndUserContextTracker - Gaze Hand Voice Intent"]
    end

    subgraph SG_Out ["Downstream Consumers"]
        RE_Occ["05 OcclusionAndPhysicalLightingSolver - Plane A-B Buffer"]
        WM_Out["04 World Model - MeshStore EntityGraph TwinRegistry"]
        SR_Out["03 Spatial Runtime - Anchors and HitTest"]
        UI_Fuse["02 MultimodalInputFusionEngine - Plane B Actions"]
        AI_Asm["07 AI Context Engine - State Confidence Untrusted Text"]
        Sec_Haz["11 PhysicalSafetyAndLockoutMonitor - Hazard Interlock"]
    end

    DAL_Vis -->|"Raw SensorFrame Streams"| Sec_Enclave
    DAL_Bio -->|"Gaze Hand and Beamformed Mic"| Sec_Enclave
    Sec_Enclave -->|"Enclave RGB-D and IMU"| PE_Pre
    Sec_Enclave -->|"Enclave Gaze Hand and Audio"| PE_User

    SR_Out -->|"LocalOdometryFrame Transforms"| PE_Pre
    PE_Pre -->|"Aligned Depth and Keyframes"| PE_Mesh
    PE_Pre -->|"Rectified Multimodal Tensors"| PE_Sem
    PE_Pre -->|"High-Res Target ROI and Depth"| PE_Part
    PE_Pre -->|"Live Depth Plane A-B"| RE_Occ

    PE_Mesh -->|"Dynamic Occlusion Mesh Ring Buffer"| RE_Occ
    PE_Mesh -->|"Local Collision Mesh"| SR_Out
    PE_Mesh -->|"Persistent Surface Patches"| WM_Out

    PE_Sem -->|"Semantic Object Entities"| WM_Out
    PE_Sem -->|"Physical Hazard Proximity Alerts"| Sec_Haz
    PE_Sem -->|"UntrustedEnvironmentalText Envelope"| AI_Asm

    PE_User -->|"Gaze Fixation Target"| PE_Part
    PE_User -->|"Hands Gaze and Voice Intent"| UI_Fuse
    PE_User -->|"Operator Hazard Proximity"| Sec_Haz

    WM_Out -->|"CAD Part Hierarchies"| PE_Part
    PE_Part -->|"6DoF Sub-Part Pose and Aliasing Bounds"| WM_Out
    PE_Part -->|"Gauge State and Confidence Bounds"| AI_Asm
```

### Diagram B: Equipment Sub-Part Inspection, Enclave Audio Intent & Hazard-Gated Occlusion Flow

```mermaid
sequenceDiagram
    participant DAL as "10 Sensor and Bio Bridge"
    participant Encl as "11 Enclave and Safety Monitor"
    participant PE_Pre as "06 Preprocessing and Mesh"
    participant PE_Part as "06 PartPose and Semantic"
    participant PE_User as "06 GazeHandAndUserContextTracker"
    participant RE as "05 OcclusionAndPhysicalLightingSolver"
    participant WM as "04 DigitalTwinRegistry"
    participant AI as "07 AI Context Engine"

    DAL->>Encl: Synchronized RGB-D, Hands, Gaze and Beamformed Audio
    Encl->>PE_Pre: Release Enclave Sensor Buffers
    PE_Pre->>RE: Push Live Hand and Pipe Depth Mesh via Plane A-B Ring Buffer

    par Enclave User Intent and Hazard Check
        Encl->>PE_User: Enclave Audio and Gaze Stream in HeadsetBodyFrame
        PE_User->>PE_User: Detect Wake-Word and Extract Speech Intent
        PE_User->>PE_Part: Provide Fixation Target on Valve Manifold
        PE_Part->>Encl: Emit Moving Machinery Hazard Proximity Alert
        Encl->>RE: Assert VR and Dimming Hazard Interlock
    end

    PE_Part->>WM: Query Registered Pipe Manifold CAD Hierarchy
    PE_Part->>PE_Part: Fit Sub-Part 6DoF Pose, Read Gauge and Isolate Label Text
    alt High Alignment Confidence and Unique Match
        PE_Part->>WM: Commit Calibrated Sub-Part Pose and Gauge Reading
        PE_Part->>AI: Send Verified State plus UntrustedEnvironmentalText Tag
    else Repeating Rack Perceptual Aliasing Detected
        PE_Part->>AI: Emit AmbiguousAliasing Flag to Block Hazardous Step
    end
```
