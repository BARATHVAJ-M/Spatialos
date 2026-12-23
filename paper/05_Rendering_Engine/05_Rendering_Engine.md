# 05. Rendering Engine

**Parent Document:** [SpatialOS Master Architecture](../00_SpatialOS_Master_Architecture.md)  
**Execution Planes:** Plane A (Hard Real-Time Pose & Photon Plane), Plane A/B Ring Buffer (Dynamic Occlusion), Plane B -> Plane A Boundary (Scene & Blend Directives), Cross-Cutting Governance Plane  
**Primary Coordinate Frames:** `HeadsetBodyFrame` (Level 1), `LocalOdometryFrame` (Level 2), `PersistentAnchorFrame` (Level 3), `FacilityWorldFrame` (Level 4)

---

## 1. Why the Subsystem Exists

In dedicated spatial headset goggles, rendering is not an aesthetic graphics pass—it is a real-time physiological and safety-critical control loop. Every frame must synthesize binocular views aligned precisely to the wearer's moving eyes and optical lenses within a strict motion-to-photon deadline, blend digital elements believably into real-world lighting and physical geometry, and preserve crisp legibility for technical schematics without causing visual fatigue or obscuring physical hazards.

Relegating stereoscopic rendering to a conventional application-owned 3D engine or running it inside a non-deterministic Plane B/C scheduling tier introduces four severe headset failures:

1. **Motion-to-Photon Latency and Vestibular Discomfort**: Any frame-pacing stall caused by background AI inference, mesh streaming, or application logic breaks world-lock stability, producing swim, judder, and acute simulator sickness.
2. **Depth-Occlusion Contradictions**: Virtual pipe cutaways, repair arrows, or floating schematic panels rendered without real-time physical depth occlusion appear transparently "in front of" solid walls, valves, or the operator's own hands—creating perceptual depth conflicts that cause technicians to misreach or misidentify sub-components.
3. **Typography Blur vs. 3D Asset Tension**: Standard rasterized 3D rendering blurs fine schematic labels, torque tables, and electrical diagrams under perspective distortion, while naive 2D overlays break stereo depth cues and clutter machinery views.
4. **Thermal Runaway and Optical Blindness**: Unbounded GPU/compute shading on a head-worn battery enclosure triggers thermal throttling that can stall the compositor mid-VR or leave an optical shutter darkened, visually blinding the wearer near industrial hazards.

`05_Rendering_Engine` solves these failures by isolating deterministic stereoscopic scheduling, reality blending, real-time physical occlusion, hybrid vector/PBR rendering, and adaptive thermal scaling into a dedicated Plane A rendering pipeline engineered specifically for head-worn optics.

---

## 2. What It Does

`05_Rendering_Engine` transforms declarative scene graphs, adaptive 2D/3D workspace surfaces, real-world depth meshes, pass-through camera feeds, and predicted 6DoF poses into ultra-low-latency, stereoscopic, occlusion-accurate frames tailored to the headset's optical characteristics.

### Core Responsibilities vs. Explicit Delegations

| Domain | Owned by `05_Rendering_Engine` | Explicitly Delegated To |
|---|---|---|
| **Frame Pacing & Reprojection** | Deterministic scanline/frame scheduling, gaze-driven foveated shading budgets, late-stage 6DoF pose reprojection | High-frequency IMU/VIO pose prediction (`03_Spatial_Runtime`) and panel distortion/warp scanout (`10_Device_Abstraction_Layer`) |
| **AR/MR/VR/XR Compositing** | Compositing virtual layers with optical see-through or binocular video pass-through, executing dimmer transition curves, fail-safe pass-through bypass | Shell policy & mode decisions (`01_SpatialOS_Experience_Layer`) and physical shutter hardware driving (`10_Device_Abstraction_Layer`) |
| **Occlusion & Lighting Grounding** | Fusing static facility meshes with dynamic hand/equipment depth buffers for real-world occlusion; matching ambient irradiance and soft contact shadows | Dense surface mesh & plane extraction (`06_Perception_Engine`) and persistent facility mesh storage (`04_World_Model`) |
| **Hybrid Vector & 3D Rendering** | Crisp anisotropic/signed-distance vector typography for 2D panels alongside 3D PBR machinery twins, cutaways, and animated repair overlays | UI layout & ergonomic clamping (`02_Application_and_Interaction_Framework`) and schematic ingestion (`08_Information_System`) |
| **Adaptive Quality & Safety** | Dynamic resolution scaling, foveation aggressiveness, shadow/CAD LOD throttling within thermal/power envelopes; low-confidence overlay flagging/suppression | Thermal/power hardware telemetry (`10_Device_Abstraction_Layer`) and physical hazard/lockout authority (`11_Security_Privacy_and_Safety`) |

### Quality-of-Service, Latency, and Offline Guarantees

- **Hard Real-Time Plane A Isolation**: Frame scheduling, late-stage reprojection, and pass-through compositing execute exclusively in Plane A with pre-allocated memory pools; slow Plane B perception updates or Plane C AI/network bursts can never block frame submission.
- **Bounded Motion-to-Photon Budget**: Late-stage reprojection samples the newest predicted 6DoF head pose from `03_Spatial_Runtime` immediately prior to scanout handoff to `10_Device_Abstraction_Layer` (`DisplayAndOpticsController`), maintaining end-to-end visual stability even when complex 3D CAD assemblies drop below native panel refresh rate.
- **Zero-Dependency Local Operation**: All shaders, vector glyph caches, occlusion solvers, and fallback pass-through pipelines operate 100% locally on the `headset compute unit` without external cloud rendering dependency.

---

## 3. How It Works Top-to-Bottom

### 3.1 Plane B -> Plane A Snapshot Boundary and Scene Ingestion

Applications (`02_Application_and_Interaction_Framework`), the OS shell (`01_SpatialOS_Experience_Layer`), and the World Model (`04_World_Model`) never mutate active GPU/rendering state asynchronously mid-scanout. Instead, at each frame boundary across the **Plane B -> Plane A boundary**, `05_Rendering_Engine` consumes a double-buffered immutable **Render Frame Packet** containing:
1. Adaptive 2D/3D workspace surfaces, shell boundary grids, and AR/MR/VR/XR blend directives from `01.SpatialShellCompositor`, `01.AdaptiveModalityPresenter`, and `02.SpatialUIComponentToolkit`, expressed in `LocalOdometryFrame` (Level 2) or `PersistentAnchorFrame` (Level 3).
2. Persistent static facility meshes and registered digital twin geometries from `04.EnvironmentReconstructionAndMeshStore` in `PersistentAnchorFrame` / `FacilityWorldFrame` (Level 4), along with explicit pose-alignment confidence bounds from `03` and `06`.
3. Governance flags from `11_Security_Privacy_and_Safety` (`PhysicalSafetyAndLockoutMonitor` and `SpatialPrivacyZoneAndRedactionEnforcer`), including VR/dimming interlock locks and visual privacy mask regions.

### 3.2 Hard Real-Time Frame Loop & Gaze-Foveated Shading

`StereoscopicFrameScheduler` wakes on the deterministic vertical-sync / display-clock cadence supplied by `10.DisplayAndOpticsController`. At frame start:
1. It reads the latest predicted 6DoF head pose in `LocalOdometryFrame` from `03.SensorFusionOdometryEngine` and the live eye-gaze foveation vector in `HeadsetBodyFrame` from `10.BiometricAndInteractionHardwareBridge` (via `03.CoordinateFrameHierarchyManager`).
2. `ThermalAndPowerAdaptiveQualityScaler` evaluates current `headset compute unit` headroom and `power and thermal management component` telemetry to lock the frame's shading rate map: full native or supersampled resolution inside the active foveal cone (`~10 deg` centered on the gaze ray), reduced shading rate in mid-periphery, and aggressive coarse shading in far periphery—concentrating compute where human visual acuity is highest.
3. `VolumetricAndVectorPanelRenderer` executes two specialized sub-passes inside `LocalOdometryFrame`:
   - **3D PBR, Cutaway & Repair Overlay Pass**: Renders registered digital twin assemblies, translucent structural cutaways, animated fastener/valve vectors, and spatial annotations using stereo-instanced geometry. Under **Safety Invariant 2 (Alignment Confidence & Perceptual-Aliasing Safety Gate)**, if `03`/`06`/`07` report low alignment confidence on a target assembly, `VolumetricAndVectorPanelRenderer` suppresses precision 3D target arrows/highlights or switches them to desaturated dashed low-confidence warning silhouettes so the operator is never misled onto an adjacent valve or breaker.
   - **High-Contrast Vector & 2D-in-3D Panel Pass**: Renders engineering schematics, P&IDs, wiring tables, and safety checklists using resolution-independent vector curves and signed-distance glyph rendering, sampled directly to the final display warp grid rather than through a blurry intermediate low-res texture.

### 3.3 Real-World Occlusion & Physical Lighting Grounding

To anchor digital objects physically in real space, `OcclusionAndPhysicalLightingSolver` merges two geometric depth sources in `LocalOdometryFrame`:
1. **Static Facility & Equipment Depth**: Multi-LOD persistent environment meshes (`04.EnvironmentReconstructionAndMeshStore`) transformed cleanly from `PersistentAnchorFrame` via `03.CoordinateFrameHierarchyManager`.
2. **Dynamic Real-Time Depth (Plane A/B Ring Buffer)**: Live depth maps and dynamic local occlusion meshes (moving operator hands, tools, shifting hoses, or personnel) streamed directly from `06.VisualInertialAndDepthPreprocessingPipeline` and `06.RealTimeMeshAndPlaneExtractor`.

For every virtual pixel, the solver compares virtual depth against the fused real-world depth buffer with configurable silhouette feathering to suppress sensor noise aliasing along pipe edges. When a virtual repair arrow or cutaway lies behind a physical manifold or the technician's gloved hand, virtual pixels are occluded (or converted into an explicit subtle X-ray outline only when an authorized "cutaway inspection" flag is active). Simultaneously, ambient irradiance estimates derived from pass-through / scene lighting cues drive virtual directional highlights and soft grounded contact shadows onto real surfaces.

### 3.4 Reality Blending, Late-Stage Reprojection & Fail-Safe Preservation

`RealityBlendingAndPassThroughCompositor` fuses the rendered stereoscopic virtual layers with physical reality according to the mode directive from `01.SpatialShellCompositor` and the active interlock state from `11.PhysicalSafetyAndLockoutMonitor`:
- **AR Optical See-Through Mode**: Keeps `optical dimming and shutter component` transparent (or selectively attenuated only where allowed), outputting additive/alpha-modulated stereoscopic virtual layers aligned to optical combiner calibration curves.
- **MR Video Pass-Through Mode**: Warps binocular `pass-through imaging camera` streams from `SensorFrame` (Level 0) into `HeadsetBodyFrame` (Level 1) matched to the `interpupillary adjustment actuator` spacing, applying `11` privacy-zone redactions where required, and composites occlusion-resolved virtual objects atop the pass-through feed.
- **XR Continuum & VR Mode**: Smoothly modulates pass-through opacity or `optical dimming and shutter component` attenuation across spatial boundary transitions—subject strictly to **Safety Invariant 3 (VR & Optical Dimming Hazard-Proximity Interlock)** enforced by `11` (`PhysicalSafetyAndLockoutMonitor`). Any active hazard proximity or equipment-repair lockout hard-clamps VR opacity and dimming transitions immediately back to see-through/pass-through.

Immediately before display scanout, `StereoscopicFrameScheduler` fetches the newest micro-second-fresh IMU-predicted pose from `03.SensorFusionOdometryEngine` and computes a **late-stage pose reprojection matrix** (rotational plus depth-planar translational warp) to eliminate residual tracking latency accumulated during GPU rendering, then hands left/right stereoscopic frame buffers across Plane A to `10.DisplayAndOpticsController`.

Under **Safety Invariant 1 (Fail-Safe Optical & Pass-Through Preservation)**, a hardware watchdog monitors compositor frame completion. If `05` stalls past a critical frame deadline, if `10` signals an emergency thermal cutoff, or if `03` reports unrecoverable tracking loss during MR, VR, or dimmed-AR operation, `RealityBlendingAndPassThroughCompositor` and `10.DisplayAndOpticsController` immediately bypass virtual compositing, disengage the `optical dimming and shutter component`, and expose unoccluded optical see-through or raw hardware pass-through so the operator retains instantaneous situational vision.

---

## 4. Internal Modules and Specific Responsibilities

`05_Rendering_Engine` consists of exactly five canonical internal modules.

| Module Name | Primary Plane | Managed State | Key Inputs | Key Outputs |
|---|---|---|---|---|
| `StereoscopicFrameScheduler` | Plane A | Frame pacing clock, foveation map, reprojection pose delta, watchdog timer | Predicted 6DoF pose (`03`), eye-gaze foveation ray (`10`/`03`), quality budget (`ThermalAndPowerAdaptiveQualityScaler`), display sync (`10`) | Left/right reprojected stereoscopic frame buffers to `10`; compositor health telemetry to `01`/`11` |
| `RealityBlendingAndPassThroughCompositor` | Plane A / Governance | Active blend state, optical dimmer curve, pass-through warp mesh, fail-safe bypass latch | Mode/blend directives (`01`), binocular pass-through frames (`10`), privacy masks (`11`), hazard interlocks (`11`), virtual layers (`VolumetricAndVectorPanelRenderer`) | Final composited binocular frames and dimmer commands to `10.DisplayAndOpticsController` |
| `OcclusionAndPhysicalLightingSolver` | Plane A / Plane A-B Ring Buffer | Fused real-world depth pyramid, temporal silhouette filter, ambient irradiance probes | Dynamic depth/local mesh (`06`), static facility meshes (`04`), pass-through lighting cues (`10`/`06`), frame transforms (`03`) | Occlusion depth mask and physical lighting coefficients to `VolumetricAndVectorPanelRenderer` |
| `VolumetricAndVectorPanelRenderer` | Plane B -> Plane A Boundary | GPU asset/mesh cache, vector glyph atlas, cutaway shader state, confidence flag state | Adaptive 2D/3D surfaces (`01`, `02`), twin/CAD geometry (`04`), occlusion/lighting (`OcclusionAndPhysicalLightingSolver`), confidence bounds (`03`, `06`) | Depth-occluded stereoscopic virtual color, alpha, and depth layers to `RealityBlendingAndPassThroughCompositor` |
| `ThermalAndPowerAdaptiveQualityScaler` | Plane A / Plane C Telemetry | Current quality tier, dynamic resolution factor, foveation radius, CAD LOD bias | Thermal & power envelopes (`10` via `09`), frame render-time history (`StereoscopicFrameScheduler`), scene complexity (`VolumetricAndVectorPanelRenderer`) | Per-frame resolution, shadow, refresh, and LOD directives to `StereoscopicFrameScheduler` and `VolumetricAndVectorPanelRenderer` |

### 4.1 `StereoscopicFrameScheduler`
- **Inputs**: High-frequency predicted 6DoF poses (`LocalOdometryFrame`) from `03.SensorFusionOdometryEngine`, eye-gaze foveation rays (`HeadsetBodyFrame`) from `10.BiometricAndInteractionHardwareBridge` via `03`, display vertical-sync timing from `10.DisplayAndOpticsController`, and render-budget parameters from `ThermalAndPowerAdaptiveQualityScaler`.
- **Processing Logic**: Orchestrates deterministic Plane A frame start, GPU command submission, and late-stage pose reprojection just prior to display scanout; computes per-eye asymmetric frusta calibrated to live `interpupillary adjustment actuator` spacing; updates variable-rate shading masks centered on the operator's gaze vector; enforces strict frame-time deadlines with hardware-assisted watchdog supervision.
- **State Managed**: Ring-buffered pose-to-frame correlation descriptors, eye-tracked foveation region parameters, and running frame-jitter / reprojection-margin telemetry.
- **Outputs**: Synchronized left/right stereoscopic buffers handed off to `10.DisplayAndOpticsController`, plus timing diagnostics exported to `12.DiagnosticProfilerAndTelemetryInspector` and stall signals to `01`/`11`.
- **Failure Handling**: If virtual rendering misses its deadline, performs immediate pose-only reprojection of the previous valid frame (with world-locked UI stabilized in `LocalOdometryFrame`), and if consecutive misses exceed the safety threshold, triggers Safety Invariant 1 fail-safe pass-through bypass.

### 4.2 `RealityBlendingAndPassThroughCompositor`
- **Inputs**: Reality-mode and opacity directives from `01.SpatialShellCompositor`, stereoscopic virtual layers from `VolumetricAndVectorPanelRenderer`, rectified binocular imagery from `10.HeadsetSensorAcquisitionDriverHost` (`pass-through imaging camera`) when in MR/XR mode, optical dimmer interlocks from `11.PhysicalSafetyAndLockoutMonitor`, and spatial privacy redaction masks from `11.SpatialPrivacyZoneAndRedactionEnforcer`.
- **Processing Logic**: Projects binocular pass-through camera frames from `SensorFrame` to exact eye-perspective `HeadsetBodyFrame` viewpoints using depth-aware optical flow reprojection to minimize stereo disparity error on nearby hands and tools; composites privacy-masked physical regions with occlusion-resolved virtual layers; modulates `optical dimming and shutter component` attenuation curves smoothly across AR/MR/XR/VR transitions while obeying `11` hard interlocks.
- **State Managed**: Current optical dimmer transmittance target, pass-through camera warp calibration tables, active safety bypass latch.
- **Outputs**: Final composited binocular output buffers and shutter attenuation targets sent to `10.DisplayAndOpticsController`.
- **Failure Handling**: Enforces Safety Invariants 1 and 3 unconditionally—any `11` hazard interlock, `03` tracking loss, or compositor fault immediately forces full optical transparency / unoccluded pass-through within one frame.

### 4.3 `OcclusionAndPhysicalLightingSolver`
- **Inputs**: Live dynamic depth frames and local hand/equipment meshes from `06.VisualInertialAndDepthPreprocessingPipeline` and `06.RealTimeMeshAndPlaneExtractor` (via the Plane A/B ring buffer), persistent facility/equipment meshes from `04.EnvironmentReconstructionAndMeshStore` (`PersistentAnchorFrame`), live frame transforms from `03.CoordinateFrameHierarchyManager`, and ambient scene luminance/color temperature estimates from `06`/`10`.
- **Processing Logic**: Reprojects and fuses static twin/environment geometry with dynamic real-time depth maps in `LocalOdometryFrame`; applies temporal edge-preserving depth filtering to prevent flickering occlusion edges around narrow pipes, conduits, and gloved fingers; synthesizes spherical-harmonic ambient lighting probes and directional shadow-caster proxies so digital twins and repair overlays share consistent illumination and grounded shadows with physical machinery.
- **State Managed**: Multi-resolution fused real-world depth pyramid, temporal occlusion confidence history, and localized irradiance probe cache.
- **Outputs**: Per-eye physical occlusion depth buffers, soft-edge alpha masks, and real-world lighting uniforms consumed by `VolumetricAndVectorPanelRenderer`.
- **Failure Handling**: If dynamic depth temporarily drops or saturates under intense specular glare, falls back smoothly to static `04` facility meshes plus conservative foreground hand-mask priority so virtual overlays never occlude the operator's hands.

### 4.4 `VolumetricAndVectorPanelRenderer`
- **Inputs**: Adaptive 2D/3D workspace surfaces and repair cue descriptors from `01.AdaptiveModalityPresenter`, `01.VolumetricWorkspaceManager`, and `02.SpatialUIComponentToolkit`; 3D CAD cutaway and digital twin assets from `04.DigitalTwinAndPartAlignmentRegistry` / `08_Information_System`; occlusion and lighting buffers from `OcclusionAndPhysicalLightingSolver`; alignment confidence bounds from `03` and `06`; LOD/resolution settings from `ThermalAndPowerAdaptiveQualityScaler`.
- **Processing Logic**: Renders crisp, glare-resistant 2D-in-3D schematic panels and typography via direct vector curve evaluation (eliminating intermediate mip-blurring); renders 3D PBR machinery twins, animated disassembly paths, fluid-flow streamlines, and callout leader lines with hardware-depth testing against real-world occlusion buffers. Enforces Safety Invariant 2 visual cues by suppressing or visibly flagging low-confidence target pointers when perceptual aliasing or anchor drift is detected.
- **State Managed**: Bounded GPU geometry/texture working set (evicting distant `FacilityWorldFrame` assets first), vector glyph cache, and per-object occlusion/cutaway render states.
- **Outputs**: Depth-tested stereoscopic virtual color, alpha, and depth layers routed to `RealityBlendingAndPassThroughCompositor`.
- **Failure Handling**: Drops non-essential particle/ambient shader effects first on resource pressure, preserving crisp 2D safety checklists and wireframe boundary indicators above all decorative 3D shading.

### 4.5 `ThermalAndPowerAdaptiveQualityScaler`
- **Inputs**: Chassis/optic thermal telemetry (`environmental thermal and proximity sensor`) and battery/power rail budgets (`power and thermal management component`) from `10.ComputeNeuralAndPowerGovernor`, live GPU/CPU frame timings from `StereoscopicFrameScheduler`, and active task priority from `01.MultitaskingAndProfileCoordinator`.
- **Processing Logic**: Executes a predictive closed-loop thermal controller that smoothly scales dynamic render resolution, peripheral foveation compression, shadow-map resolution, and CAD polygon LODs to prevent abrupt thermal throttling cliffs. Coordinates with `10` to protect display panel longevity and skin-contact temperature limits without sacrificing `03` tracking cadence or Plane A reprojection stability.
- **State Managed**: Current thermal headroom tier (Nominal, Elevated, Constrained, Critical), smoothed frame-time moving average, and per-subsystem LOD budget allocations.
- **Outputs**: Quality-tier directives sent to `StereoscopicFrameScheduler` and `VolumetricAndVectorPanelRenderer`, plus thermal advisory signals to `01.SpatialNotificationAndAlertRouter`.
- **Failure Handling**: At Critical thermal state, forces minimal pass-through / vector-only HUD rendering and notifies `RealityBlendingAndPassThroughCompositor` to disengage energy-intensive pass-through/dimming overheads or trigger Safety Invariant 1 optical see-through fallback.

---

## 5. Connections to Other Subsystems and Components

| Peer Subsystem | Peer Canonical Modules | Direction | Execution Plane & Transport | Exchanged Data / Contract |
|---|---|---|---|---|
| [01. SpatialOS Experience Layer](../01_SpatialOS_Experience_Layer/01_SpatialOS_Experience_Layer.md) | `SpatialShellCompositor`, `VolumetricWorkspaceManager`, `AdaptiveModalityPresenter`, `SpatialNotificationAndAlertRouter` | Inbound (directives) / Outbound (health) | Plane B -> Plane A Boundary | Inbound AR/MR/VR/XR blend directives, boundary grids, 2D/3D workspace surfaces, confidence suppression flags; outbound compositor stall/thermal status |
| [02. Application & Interaction Framework](../02_Application_and_Interaction_Framework/02_Application_and_Interaction_Framework.md) | `SpatialUIComponentToolkit`, `AccessibilityAndErgonomicsAdapter` | Inbound | Plane B -> Plane A Boundary | Compiled 2D-in-3D glass panels, gaze-reactive widgets, volumetric handles, callouts, comfort contrast/scale settings |
| [03. Spatial Runtime](../03_Spatial_Runtime/03_Spatial_Runtime.md) | `SensorFusionOdometryEngine`, `CoordinateFrameHierarchyManager` | Inbound | Plane A (Shared-Memory Ring Buffer) | Predicted 6DoF head poses (`LocalOdometryFrame`), late-stage reprojection matrices, Level 0–4 transforms, tracking loss & alignment confidence |
| [04. World Model](../04_World_Model/04_World_Model.md) | `EnvironmentReconstructionAndMeshStore`, `DigitalTwinAndPartAlignmentRegistry` | Inbound | Plane B -> Plane A Boundary | Persistent static facility/equipment occlusion meshes and registered 3D twin/CAD geometries (`PersistentAnchorFrame` / `FacilityWorldFrame`) |
| [06. Perception Engine](../06_Perception_Engine/06_Perception_Engine.md) | `VisualInertialAndDepthPreprocessingPipeline`, `RealTimeMeshAndPlaneExtractor`, `FineGrainedPartPoseAndStateEstimator` | Inbound | Plane A/B Ring Buffer | Live dynamic depth maps, moving hand/equipment local occlusion meshes (`LocalOdometryFrame`), lighting estimates, part pose confidence |
| [07. AI Context Engine](../07_AI_Context_Engine/07_AI_Context_Engine.md) | `ActionVerificationAndSafetyGuardrailGate` | Indirect via `01` / Governance | Plane C -> Plane B -> Plane A | Verified repair overlays and low-confidence safety suppression state routed through `01.AdaptiveModalityPresenter` |
| [08. Information System](../08_Information_System/08_Information_System.md) | `VersionedKnowledgeAndMediaVault`, `SpatialMarkupAndAnnotationBinder` | Inbound (Assets via `01`/`04`) | Plane C -> Plane B Cache | High-contrast vector schematic sheets, pinned spatial annotations, and cutaway media assets pre-staged for render cache |
| [09. Platform Services](../09_Platform_Services/09_Platform_Services.md) | `CapabilityBrokerAndServiceBus` | Bidirectional (Control/Telemetry) | Plane C | Non-real-time thermal/power advisory routing and diagnostic telemetry forwarding |
| [10. Device Abstraction Layer](../10_Device_Abstraction_Layer/10_Device_Abstraction_Layer.md) | `DisplayAndOpticsController`, `HeadsetSensorAcquisitionDriverHost`, `BiometricAndInteractionHardwareBridge`, `ComputeNeuralAndPowerGovernor` | Bidirectional | Plane A (Shared-Memory Fast Path) | Outbound stereoscopic frame buffers & dimmer targets; inbound vsync clock, eye-gaze foveation ray, pass-through frames, IPD & thermal/power state |
| [11. Security, Privacy and Safety](../11_Security_Privacy_and_Safety/11_Security_Privacy_and_Safety.md) | `PhysicalSafetyAndLockoutMonitor`, `SpatialPrivacyZoneAndRedactionEnforcer`, `RawSensorFeedIsolationGate` | Governance Gate (Inbound) | Cross-Cutting Governance Plane | VR/dimming hazard interlocks, pass-through privacy-zone redaction masks, raw pass-through enclave containment |
| [12. Developer Ecosystem](../12_Developer_Ecosystem/12_Developer_Ecosystem.md) | `DiagnosticProfilerAndTelemetryInspector`, `HeadsetSimulatorAndSyntheticWorldHarness` | Outbound (Profiling) / Inbound (Sim) | Diagnostic / Simulation | Motion-to-photon latency, reprojection margins, thermal scaling curves, and synthetic frame-capture test hooks |

---

## 6. Required Devices, Sensors, and Components

`05_Rendering_Engine` sits directly atop `10_Device_Abstraction_Layer` on Plane A for display, optical shutter, and pass-through hardware interactions, while consuming calibrated sensor derivatives from `03` and `06`.

| Canonical Generic Hardware Term | Connection Path to `05` | Signal / Output Role in `05_Rendering_Engine` | Timing & Isolation Boundary |
|---|---|---|---|
| `headset optical display assembly` | `05.StereoscopicFrameScheduler` & `05.RealityBlendingAndPassThroughCompositor` -> `10.DisplayAndOpticsController` | Receives final stereoscopic left/right frame buffers and drives left/right micro-displays / optical combiners | Hard real-time Plane A shared-memory scanout synchronized to display refresh clock |
| `optical dimming and shutter component` | `05.RealityBlendingAndPassThroughCompositor` -> `10.DisplayAndOpticsController` (gated by `11`) | Modulates physical ambient light transmission across AR, MR, XR, and VR modes | Hardware fail-safe bypass resets dimmer to fully transparent on `05` stall, `03` fault, or `11` hazard interlock |
| `pass-through imaging camera` | `10.HeadsetSensorAcquisitionDriverHost` -> `11.RawSensorFeedIsolationGate` -> `05.RealityBlendingAndPassThroughCompositor` | Supplies low-latency binocular color streams for MR/XR pass-through compositing and fail-safe raw pass-through | Pixels stay strictly inside `10`/`11`/`05` enclave; `11` applies spatial redaction masks before compositing; apps never read pixels |
| `interpupillary adjustment actuator` | `10.DisplayAndOpticsController` -> `05.StereoscopicFrameScheduler` & `05.RealityBlendingAndPassThroughCompositor` | Supplies exact inter-ocular spacing and optical axis calibration for zero-eyestrain stereo frusta and pass-through reprojection | Updated asynchronously on mechanical adjustment; sampled lock-free on Plane A |
| `eye-gaze tracking sensor` | `10.BiometricAndInteractionHardwareBridge` -> `03` -> `05.StereoscopicFrameScheduler` | Supplies high-rate foveation ray in `HeadsetBodyFrame` to steer variable-rate foveated shading | Only gaze vector enters `05` on Plane A; raw ocular imagery remains confined inside `10`/`11`/`06` |
| `active depth sensor` | `10.HeadsetSensorAcquisitionDriverHost` -> `06` -> `05.OcclusionAndPhysicalLightingSolver` | Provides real-time metric depth for occluding virtual overlays behind moving hands, tools, and physical pipes | Consumed via Plane A/B ring buffer in `LocalOdometryFrame` |
| `world-tracking camera` & `inertial measurement unit` | `10.HeadsetSensorAcquisitionDriverHost` -> `03.SensorFusionOdometryEngine` -> `05.StereoscopicFrameScheduler` | Supplies predicted 6DoF head poses and microsecond-fresh late-stage reprojection matrices | Plane A zero-copy pose buffer; eliminates residual tracking lag before scanout |
| `headset compute unit` & `neural acceleration component` | Managed by `10.ComputeNeuralAndPowerGovernor` | Executes stereo PBR/vector shading, pass-through optical-flow warp, and neural depth denoising | Plane A GPU/compute preemption guarantees rendering slots cannot be starved by Plane B/C workloads |
| `environmental thermal and proximity sensor` & `power and thermal management component` | `10.ComputeNeuralAndPowerGovernor` -> `05.ThermalAndPowerAdaptiveQualityScaler` | Drives predictive resolution/foveation/LOD scaling and triggers critical thermal pass-through safety fallback | Asynchronous hardware telemetry sampled per frame without blocking scanout |

---

## 7. Architecture and Data-Flow Diagrams

### Diagram A: Internal Module & Plane A / Plane B Boundary Architecture

```mermaid
flowchart LR
    subgraph SG_Peers_In ["Upstream Scene Pose and Occlusion Inputs"]
        P01["01 SpatialShellCompositor and AdaptiveModalityPresenter"]
        P02["02 SpatialUIComponentToolkit"]
        P04["04 EnvironmentReconstructionAndMeshStore"]
        P03["03 SensorFusionOdometryEngine and CoordinateFrameHierarchyManager"]
        P06["06 VisualInertialAndDepthPreprocessingPipeline and RealTimeMeshAndPlaneExtractor"]
        P11["11 PhysicalSafetyAndLockoutMonitor and SpatialPrivacyZoneAndRedactionEnforcer"]
    end

    subgraph SG_05 ["05 Rendering Engine"]
        M3["OcclusionAndPhysicalLightingSolver"]
        M4["VolumetricAndVectorPanelRenderer"]
        M5["ThermalAndPowerAdaptiveQualityScaler"]
        M1["StereoscopicFrameScheduler"]
        M2["RealityBlendingAndPassThroughCompositor"]
    end

    subgraph SG_10 ["10 Device Abstraction Layer Plane A Hardware"]
        H10_Sensors["10 Pass-Through Camera Eye-Gaze and Thermal Telemetry"]
        H10_Optics["10 DisplayAndOpticsController"]
    end

    P04 -->|"Static Facility Meshes Plane B"| M3
    P06 -->|"Dynamic Depth and Lighting Plane A-B Ring"| M3
    P03 -->|"Frame Transforms and Confidence"| M3
    P03 -->|"Predicted 6DoF Pose and Reprojection Plane A"| M1
    P01 -->|"2D 3D Workspace and Blend Directives"| M4
    P01 -->|"AR MR VR XR Mode Directives"| M2
    P02 -->|"Compiled Spatial UI Primitives"| M4
    P11 -->|"Hazard Interlocks and Redaction Masks"| M2

    H10_Sensors -->|"Thermal and Power Envelopes"| M5
    H10_Sensors -->|"Gaze Foveation Ray"| M1
    H10_Sensors -->|"Binocular Pass-Through Frames"| M2

    M5 -->|"Resolution Foveation and LOD Budget"| M1
    M5 -->|"Shader and CAD LOD Limits"| M4
    M3 -->|"Occlusion Mask and Lighting Probes"| M4
    M1 -->|"Foveation Mask and Frame Sync"| M4
    M4 -->|"Depth-Occluded Stereoscopic Virtual Layers"| M2
    M2 -->|"Composited Frame and Dimmer State"| M1
    M1 -->|"Reprojected Left Right Frames"| H10_Optics
    M2 -->|"Optical Dimming Commands"| H10_Optics
```

### Diagram B: Real-Time Occlusion-Accurate Rendering & Fail-Safe Preservation Sequence

```mermaid
sequenceDiagram
    participant P10 as "10 DisplayAndOpticsController and Sensors"
    participant P03 as "03 Spatial Runtime"
    participant P06 as "06 Perception Engine"
    participant P11 as "11 Security Privacy Safety"
    participant M3 as "05 OcclusionAndPhysicalLightingSolver"
    participant M4 as "05 VolumetricAndVectorPanelRenderer"
    participant M2 as "05 RealityBlendingAndPassThroughCompositor"
    participant M1 as "05 StereoscopicFrameScheduler"

    P10->>M1: Trigger display vsync and deliver eye-gaze foveation ray
    P03->>M1: Read predicted 6DoF head pose in LocalOdometryFrame
    P06->>M3: Stream dynamic hand and pipe depth via Plane A-B ring buffer
    M3->>M4: Emit fused real-world occlusion depth mask and ambient lighting
    M4->>M2: Render occluded 3D repair overlay and vector 2D schematic panel
    P10->>M2: Deliver binocular pass-through imaging camera frame
    P11->>M2: Enforce privacy redaction mask and check hazard interlock
    M2->>M1: Output blended stereoscopic layers
    P03->>M1: Fetch latest IMU pose for late-stage pose reprojection
    alt Normal frame completion within motion-to-photon budget
        M1->>P10: Submit reprojected stereoscopic frames to headset optical display assembly
    else Compositor stall, critical thermal event, or tracking loss
        M1->>M2: Assert Safety Invariant 1 emergency bypass
        M2->>P10: Disengage optical dimming and drop to unoccluded raw pass-through
    end
```
