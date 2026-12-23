# Master Implementation Plan: Subsystem 6 Sub-Part GPU Animation Sync

**Document ID**: `PLAN-SUBPART-GPU-ANIMATION-SYNC-001`  
**Status**: APPROVED ARCHITECTURAL SPECIFICATION FOR EXECUTION  
**Target Hardware**: Standard Android Phone (MediaTek Helio G96 / Mali-G57 GPU) in Handheld Landscape  
**Author**: Antigravity DeepMind Engineering Team (Staff 3D Graphics & Engine Architecture)  

---

## 1. Executive Problem Statement & Real-World Symptom

### The Symptom
When the application anchors a 3D mechanical model (such as `engine.glb`) onto a physical tabletop and the user triggers an **exploded view** or advances through a **guided disassembly workflow** (via gesture, UI tap, or voice):
1. The CPU state machine in `PartAnimator.kt` transitions from `IDLE` to `EXPLODING`.
2. Normalized progress $t$ smoothly interpolates from $0.0$ to $1.0$ at 60 FPS over 1.5 seconds.
3. Telemetry logs correctly report:
   `"Mechanical exploded-view reached maximum expansion (progress=1.0)"`.
4. In Kotlin memory, `SceneNode.disassemblyOffset` holds the computed physical offsets (e.g. Cylinder Head $Y = +0.32\text{ m}$, Head Bolts $Y = +0.45\text{ m}$).
5. **YET ON SCREEN, THE 3D MODEL REMAINS COMPLETELY FROZEN AS A SOLID RIGID BLOCK.** None of the sub-parts separate, move, or explode.

### The Real Root Cause
A critical architectural disconnect exists between the **CPU Scene Graph** (`SceneNodeTree` / `PartAnimator`) and the **GPU Native Render Graph** (Google Filament `TransformManager`):

```
┌─────────────────────────────────────────────────────────────────────────────────┐
│                           THE GPU DISCONNECT DILEMMA                             │
├─────────────────────────────────────────────────────────────────────────────────┤
│ 1. PartAnimator updates Kotlin memory: node.disassemblyOffset = target * t     │
│ 2. SpatialXrEngine calls: assetRegistry.updateAssetPose(modelId, rootPose)     │
│ 3. AssetRegistry only updates: tm.setTransform(asset.root, rootPose)           │
│ 4. Child entities (asset.entities) are NEVER updated in Filament!               │
│ 5. Filament renders the model strictly from native TransformManager state.      │
│ 6. Outcome: Child parts stay locked at their initial unexploded resting seats.  │
└─────────────────────────────────────────────────────────────────────────────────┘
```

The rendering engine never issues transform updates to Filament's native `TransformManager` for individual child entities. Hence, the animation loop operates exclusively in CPU RAM, leaving the GPU with zero instructions to move the sub-part vertices.

---

## 2. Deep Root Cause Analysis: The 4 Critical Traps

To solve this issue at a Senior/Staff Engineer level, we must avoid four treacherous traps that would otherwise cause crashes, 3D model geometry collapse, or battery-draining GC thrashing.

```
┌────────────────────────────────────────────────────────────────────────┐
│                   THE 4 SUB-PART ANIMATION TRAPS                       │
├────────────────────────────────────────────────────────────────────────┤
│ 1. Geometry Collapse Trap : Overwriting local transforms with (0,0,0)  │
│ 2. World-Squaring Trap    : Pushing World transforms into Local inputs │
│ 3. 60 FPS Heap GC Thrasher: Allocating Vector3f/DoubleArray per frame  │
│ 4. JNI Recompute Cascade  : Unbatched individual entity updates        │
└────────────────────────────────────────────────────────────────────────┘
```

### Trap 1: The Geometry Collapse Trap
* **Mechanism**: In a glTF 2.0 CAD assembly, each mechanical component is authored at a specific resting translation, rotation, and scale (e.g. spark plug angled at $15^\circ$, cylinder head positioned at $Y = 0.32\text{ m}$). When Filament loads the asset, it parses these resting local transforms directly into `TransformManager`.
* **The Pitfall**: In `SceneNode.kt`, nodes are initialized with dummy values (`localPosition = Vector3f.ZERO, localRotation = IDENTITY, localScale = ONE`). If an engineer naively writes `SceneNode.computeLocalMatrix()` to Filament without capturing the entity's initial local transform, **every single part collapses to the origin $(0, 0, 0)$ with unit scale**, destroying the model geometry into an unrecognizable heap!
* **Required Invariant**: The initial resting local transform matrix $\mathbf{M}_{\text{initial}}$ of each sub-part must be captured directly from Filament's `TransformManager.getTransform()` upon model load and preserved as the immutable reference origin.

### Trap 2: The World-Squaring Transform Trap
* **Mechanism**: In Filament, `TransformManager.setTransform(instance, matrix)` accepts a **LOCAL** transform relative to the entity's parent in the scene graph.
* **The Pitfall**: In glTF assets, sub-parts are parented to `asset.root` (or intermediate groups under `asset.root`). `asset.root` has its local transform bound to the ARCore 6-DoF world anchor pose. If an engineer pushes the child's computed **world** matrix to `setTransform()`, Filament multiplies:
  $$\mathbf{M}_{\text{gpu\_world}} = \mathbf{M}_{\text{world}}(\text{asset.root}) \times \mathbf{M}_{\text{world}}(\text{child})$$
  This effectively squares the anchor transformation, causing sub-parts to shoot off into outer space!
* **Required Invariant**: Sub-part offsets must be applied strictly in **model-local space** relative to the resting pose:
  $$\mathbf{M}_{\text{local}}(t) = \mathbf{T}(\vec{\Delta}(t)) \times \mathbf{M}_{\text{initial}}$$
  Filament's native DAG automatically evaluates the final world pose:
  $$\mathbf{M}_{\text{world}} = \mathbf{M}_{\text{world}}(\text{asset.root}) \times \mathbf{M}_{\text{local}}(t)$$

### Trap 3: The 60 FPS Heap Allocation & GC Stutter Trap
* **Mechanism**: An industrial motor or engine model contains 20 to 100 sub-parts.
* **The Pitfall**: If `PartAnimator` allocates a new `Vector3f` for each part every frame ($100 \times 60 = 6,000\text{ objects/sec}$), and `AssetRegistry` allocates a `DoubleArray(16)` per entity ($6,000\text{ arrays/sec}$), the Android ART Garbage Collector triggers frequent Concurrent Mark-Sweep (CMS) pauses. This causes visible frame drops, micro-stutters, and battery heating on the target MediaTek Helio G96.
* **Required Invariant**: Zero heap allocations in the 60 FPS animation loop. Reusable scratch buffers and in-place matrix manipulations must be utilized exclusively.

### Trap 4: The JNI Recomputation Cascade
* **Mechanism**: Every isolated invocation of `TransformManager.setTransform()` forces Filament to invalidate transform dirty flags and trigger internal DAG recalculations.
* **The Pitfall**: Updating 50 entities individually each frame results in 50 redundant JNI transitions and 50 DAG recalculation passes, consuming up to $4\text{ ms}$ of the $16.6\text{ ms}$ frame budget.
* **Required Invariant**: All entity updates must be wrapped in Filament's native batch transaction:
  `tm.openLocalTransformTransaction()` $\to$ update all entities $\to$ `tm.commitLocalTransformTransaction()`. This executes in a single native pass taking $<0.3\text{ ms}$.

---

## 3. Technical Architecture & Mathematical Dataflow

```mermaid
flowchart TD
    subgraph ARCore ["ARCore Physical Tracking"]
        A["6-DoF World Pose (Anchor)"]
    end

    subgraph CPU ["CPU Scene Graph (60 FPS Render Tick)"]
        B["SpatialXrEngine.onRenderTick()"]
        C["PartAnimator.update(deltaTimeSeconds)"]
        D["Progress t: 0.0 -> 1.0 (Cubic Ease)"]
        E["Per-Part Disassembly Offset: Δ = direction * distance * eased(t)"]
        B --> C --> D --> E
    end

    subgraph GPUBridge ["AssetRegistry Native GPU Sync Engine"]
        F["AssetRegistry.syncNodeTransforms()"]
        G["Reusable transformBuffer: DoubleArray(16)"]
        H["tm.openLocalTransformTransaction()"]
        I["For each child entity:
           Copy initialTransform
           buffer[12] += Δ.x
           buffer[13] += Δ.y
           buffer[14] += Δ.z
           tm.setTransform(instance, buffer)"]
        J["tm.commitLocalTransformTransaction()"]
        
        E --> F
        F --> H --> I --> J
        G -.->|Zero-Alloc Scratch| I
    end

    subgraph FilamentCore ["Google Filament Native Graphics Engine"]
        K["asset.root Transform = Anchor World Pose"]
        L["Sub-part Transform = M_local(t)"]
        M["Filament Native DAG:
           M_world = M_root * M_local(t)"]
        N["Mali-G57 GPU Rasterization (60 FPS PBR)"]
        
        A --> K
        J --> L
        K --> M
        L --> M
        M --> N
    end
```

---

## 4. Mathematical & Algorithmic Foundations

### A. Column-Major Matrix Structure in Filament
Google Filament uses standard OpenGL 16-element column-major $4 \times 4$ matrices stored as contiguous double/float arrays:

$$\mathbf{M} = \begin{bmatrix}
m_{0} & m_{4} & m_{8} & m_{12} \\
m_{1} & m_{5} & m_{9} & m_{13} \\
m_{2} & m_{6} & m_{10} & m_{14} \\
m_{3} & m_{7} & m_{11} & m_{15}
\end{bmatrix}$$

* Indices `0..2`, `4..6`, `8..10`: Sub-part rotation and scaling vectors.
* Indices `12, 13, 14`: Translation vector $(T_x, T_y, T_z)$ relative to parent.
* Indices `3, 7, 11`: Always $0.0$.
* Index `15`: Always $1.0$.

### B. In-Place Explosion Transformation Math
When a sub-part separates along its disassembly vector $\vec{\Delta} = (\Delta_x, \Delta_y, \Delta_z)$, the translation operator in parent model space is:

$$\mathbf{T}(\vec{\Delta}) = \begin{bmatrix}
1 & 0 & 0 & \Delta_x \\
0 & 1 & 0 & \Delta_y \\
0 & 0 & 1 & \Delta_z \\
0 & 0 & 0 & 1
\end{bmatrix}$$

Applying this translation to the resting transform $\mathbf{M}_{\text{initial}}$ yields:

$$\mathbf{M}_{\text{exploded}} = \mathbf{T}(\vec{\Delta}) \times \mathbf{M}_{\text{initial}} = \begin{bmatrix}
m_{0} & m_{4} & m_{8} & m_{12} + \Delta_x \\
m_{1} & m_{5} & m_{9} & m_{13} + \Delta_y \\
m_{2} & m_{6} & m_{10} & m_{14} + \Delta_z \\
0 & 0 & 0 & 1
\end{bmatrix}$$

**Mathematical Insight**:
1. Rotation and scale columns (`0..11`) are completely unaffected.
2. The transformation reduces to simple scalar additions at indices `12`, `13`, and `14`:
   $$\text{buffer}[12] = \text{initial}[12] + \Delta_x$$
   $$\text{buffer}[13] = \text{initial}[13] + \Delta_y$$
   $$\text{buffer}[14] = \text{initial}[14] + \Delta_z$$
3. When collapsed ($t = 0$), $\vec{\Delta} = \vec{0}$, yielding bit-exact identity with $\mathbf{M}_{\text{initial}}$, guaranteeing **$0.000\text{ mm}$ drift**.
4. Zero matrix multiplication loops, zero trigonometric evaluations, and zero heap allocations.

---

## 5. State Machine & GPU Sync Lifecycle

```mermaid
stateDiagram-v2
    [*] --> ASSEMBLED_IDLE: Model Placed & Initial Transforms Cached

    ASSEMBLED_IDLE --> EXPLODING: User Tap / Gesture / Workflow Step
    note right of ASSEMBLED_IDLE
        Only asset.root is synced to ARCore anchor.
        Child parts static. CPU overhead = 0.0%.
    end note

    state EXPLODING {
        direction TB
        AdvanceTime: dt * (1.0 / duration)
        EaseProgress: CubicEase(t)
        BatchPushGPU: tm.openLocalTransformTransaction() -> update children -> tm.commit()
    }

    EXPLODING --> EXPLODED: progress >= 1.0
    note right of EXPLODED
        Latching Frame: Final t=1.0 pushed once.
        Transforms settle. Active child sync suspends.
    end note

    EXPLODED --> COLLAPSING: User Reset / Collapse Command

    state COLLAPSING {
        direction TB
        ReverseTime: -dt * (1.0 / duration)
        EaseProgress: CubicEase(t)
        BatchPushGPU: tm.openLocalTransformTransaction() -> update children -> tm.commit()
    }

    COLLAPSING --> ASSEMBLED_IDLE: progress <= 0.0
    note left of ASSEMBLED_IDLE
        Restoring Frame: Bit-exact initial resting seats pushed.
        Zero positional drift verified.
    end note
```

---

## 6. Comprehensive Side-Effect & Failure Mode Analysis

| Failure Mode / Potential Risk | Real-World Impact | Senior Engineering Mitigation in This Plan |
|---|---|---|
| **Unknown Entity in Tree** | Native crash if entity has no TransformManager instance. | Guard with `tm.getInstance(entity) != 0` before any transform read or write. |
| **Model Destruction / Unload** | Memory leak holding dangling initial transform arrays. | Hook `AssetRegistry.unregisterAsset()` and `clear()` to purge cached initial transform tables. |
| **Out-of-Frame Offsets** | Part flies beyond camera view frustum or clips near plane. | Clamp max explosion distance in catalog and apply bounded cubic easing. |
| **Anchor Tracking Update During Explosion** | Anchor drift fighting with part animation. | Decoupled hierarchy: ARCore updates `asset.root` only; parts update relative to `asset.root`. Zero coupling or matrix race conditions. |
| **Thread Safety** | Filament JNI called off main thread causes `SIGSEGV`. | Transform sync is executed strictly on the main render thread inside `onRenderTick()`. |
| **Garbage Collector Jitter** | Micro-stutters during 60 FPS animation playback. | Pre-allocated `DoubleArray(16)` scratch buffer reused across all parts. In-place scalar additions. |

---

## 7. Exact Implementation Plan

### Component 1: Upgrade `AssetRegistry.kt`
* **File**: `engine/src/main/kotlin/com/spatialos/engine/renderer/assets/AssetRegistry.kt`
* **Changes**:
  1. Add `initialTransforms = ConcurrentHashMap<String, MutableMap<Int, DoubleArray>>()` to store resting local matrices indexed by `modelId` and `entity`.
  2. In `registerAsset(modelId, asset)`:
     Iterate all `asset.entities`, query `tm.getTransform(inst, initialBuffer)`, and record their pristine resting transforms.
  3. Add `syncNodeTransforms(modelId: String, nodeTree: SceneNodeTree)`:
     - Open Filament batch transaction: `tm.openLocalTransformTransaction()`.
     - Traverse all nodes in `nodeTree`.
     - For each node with `filamentEntity != 0` and `filamentEntity != asset.root`:
       - Lookup cached initial transform.
       - Copy initial transform into reusable `transformBuffer`.
       - Add `node.disassemblyOffset` to indices `12`, `13`, `14`.
       - Push via `tm.setTransform(inst, transformBuffer)`.
     - Commit Filament batch transaction: `tm.commitLocalTransformTransaction()`.
  4. In `unregisterAsset(modelId)` and `clear()`: Clean up cached initial transform maps.

### Component 2: Optimize `PartAnimator.kt`
* **File**: `engine/src/main/kotlin/com/spatialos/engine/scenegraph/animation/PartAnimator.kt`
* **Changes**:
  1. Maintain a latch flag `needsGpuSync: Boolean` so that when animation finishes (`progress == 1.0f` or `progress == 0.0f`), the final resting frame is guaranteed to be pushed to the GPU, but subsequent idle frames consume 0 CPU overhead.
  2. Optimize `applyOffsets()`:
     - When $t = 0.0$, reset `node.disassemblyOffset = Vector3f.ZERO`.
     - When $t > 0.0$, compute scaled offsets directly.
  3. Return `isDirty: Boolean` from `update()` indicating whether GPU synchronization is required on this frame.

### Component 3: Wire Render Tick in `SpatialXrEngine.kt`
* **File**: `engine/src/main/kotlin/com/spatialos/engine/bridge/engine/SpatialXrEngine.kt`
* **Changes**:
  In `onRenderTick()` Step 4:
  ```kotlin
  // 4. Update mechanical part animation for all active models
  val allModels = modelRegistry.getAllModels()
  for (i in allModels.indices) {
      val model = allModels[i]
      val needsSync = partAnimator.update(deltaTimeSeconds, model.nodeTree)

      // Sync anchor pose to Filament asset root
      val rootPose = model.getRootPose()
      filamentContext.assetRegistry?.updateAssetPose(model.modelId, rootPose)

      // Synchronize sub-part disassembly offsets to Filament GPU entities
      if (needsSync) {
          filamentContext.assetRegistry?.syncNodeTransforms(model.modelId, model.nodeTree)
      }
  }
  ```

---

## 8. Verification & Step-by-Step Test Strategy

### Test Step 1: Clean Compilation & ABI Validation
Execute full Gradle debug assembly to verify zero Kotlin compiler errors, correct method signatures, and no unresolved references:
```powershell
.\gradlew.bat :app:assembleDebug
```
*Pass Criteria*: `BUILD SUCCESSFUL` with exit code 0.

### Test Step 2: Resting Transform Cache Validation
Place `engine.glb` at tabletop anchor. Verify in Logcat that all sub-part entities (HeadBolts, CylinderHead, HeadGasket, SparkPlug, PistonAssembly) have their initial resting matrices recorded:
```
[AssetRegistry] Cached resting transforms for model '<UUID>': 6 sub-part entities
```

### Test Step 3: Visual & Telemetry Animation Verification
Trigger `disassemblyWorkflow.setStep(1)` or `partAnimator.startExplode()`:
1. Verify `PartAnimator` logs transition to `EXPLODING`.
2. Verify sub-parts smoothly glide outward along their predefined physical axes on screen.
3. Verify `HeadBolts` move $+0.45\text{ m}$ vertically along $Y$.
4. Verify `CylinderHead` moves $+0.32\text{ m}$ vertically along $Y$.
5. Verify `SparkPlug` translates along $(+0.12\text{ m}, +0.38\text{ m}, +0.05\text{ m})$.

### Test Step 4: Zero Positional Drift Verification (Reverse Assembly)
Trigger `partAnimator.startCollapse()`:
1. Verify sub-parts smoothly retract back to their initial resting seats.
2. Verify that at $t = 0.0$, the assembly is bit-exact with the original glTF model.
3. Repeat 20 explosion/collapse cycles: verify $0.000\text{ mm}$ accumulated drift.

### Test Step 5: Frame Budget & GC Profiling
Profile frame times using the engine's built-in telemetry:
* `tickDurationNs`: Ensure total frame processing remains under $12.0\text{ ms}$ ($>60\text{ FPS}$).
* Native transform batch duration: Ensure `syncNodeTransforms()` executes in $<0.4\text{ ms}$.
* Heap Allocations: Confirm 0 byte allocation in the per-frame transform loop.
