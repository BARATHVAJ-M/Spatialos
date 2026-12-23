# 13 — SpatialOS XR Engine: Phase 4 Detailed Execution Plan
> **Standard Compliance**: PAANDA.GROUP Company Engineering Standard (v1.0)  
> **Target Scope**: OUTER PHASE 4 — Scene Graph & Mechanical Disassembly Engine  
> **Layers Covered**: L07 (Scenegraph)  
> **Total Files**: Exactly 11 Kotlin Files  
> **Core Objective**: Stable hierarchical part management, real-world anchor binding, and 60 FPS mechanical exploded view  
> **Rule**: No Git Commands · Only Necessary Functionality · Inward Dependency Flow · Zero Allocations in Animation Loop

---

## 1. EXECUTIVE ALIGNMENT & GOVERNANCE RULES

Per the **PAANDA.GROUP Company Engineering Standard** (`00_GOVERNANCE/engineering-principles.md` & `06_ARCHITECTURE/dependency-rules.md`), this execution plan enforces the following non-negotiable rules across all 11 files:

1. **Only Necessary Work for a Functional Spatial Engine**:
   * Prioritize the core functionality needed to make 3D spatial models work: hierarchical scene node tree, spatial anchor binding, bounding box calculation, smooth mechanical disassembly along explosion vectors, and part selection highlighting.
   * Avoid speculative physics engines, procedural mesh generation, or unneeded third-party animation libraries.
2. **Inward Dependency Flow**:
   * `scenegraph/` (Layer L07) depends **only** on:
     * L01 `core/` (Math, Types, Errors, Contracts like `ISceneModule`)
     * L04 `tracking/anchors/` (Only `SpatialAnchor` data reference)
     * L05 `renderer/` (Filament entity IDs and `PartHighlighter`)
   * Zero imports from L06 (`vision/`), L08 (`interaction/`), L09 (`audio/`), or L11 (`bridge/`).
3. **One Responsibility Per Unit (SRP)**:
   * Every file has exactly one class, interface, or data contract with a single reason to change.
   * `SceneNode` holds part transform data. `TransformStack` computes world matrices. `ModelInstance` anchors the model. `PartAnimator` calculates disassembly easing. `ModelRegistry` coordinates the scene.
4. **Zero Memory Allocation in Animation Loops**:
   * The exploded-view animator executes every frame (60 FPS). Disassembly offsets and matrix multiplications must use pre-allocated buffers and avoid allocating objects on the heap during animation ticks.
5. **Fail-Fast & Typed Contracts**:
   * Part lookups by name resolve in $\mathcal{O}(1)$ via hashed dictionary lookup. Invalid part names return graceful null or typed `EngineResult.Failure`.
6. **Strict No-Git Directives**:
   * **NEVER** run `git add`, `git commit`, `git push`, or any git command under any circumstances.

---

## 2. FILE INVENTORY & EXECUTION STAGES

Phase 4 comprises **4 sequential sub-phases** covering **11 files**:

| Sub-Phase | Module Directory | File Count | Core Deliverable |
| :--- | :--- | :---: | :--- |
| **Stage 4.1** | `scenegraph/tree/` | 3 | Hierarchical scene nodes, parent-child transforms, and affine matrix stack |
| **Stage 4.2** | `scenegraph/model/` | 3 | Spatial anchor binding, 3D metric bounding boxes, and model registry (`ISceneModule`) |
| **Stage 4.3** | `scenegraph/animation/` | 3 | Mechanical exploded view, disassembly vectors, and smooth easing curves |
| **Stage 4.4** | `scenegraph/state/` | 2 | Immutable scene event hierarchy and state snapshots |
| **TOTAL** | | **11** | |

---

## 3. DETAILED TECHNICAL SPECIFICATIONS PER SUB-PHASE

---

### SUB-PHASE 4.1: HIERARCHICAL SCENE GRAPH & TRANSFORM MATHEMATICS (3 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/scenegraph/tree/`

#### 1. `scenegraph/tree/TransformStack.kt`
* **Responsibility**: High-efficiency matrix transformation stack accumulating affine transformations down the node hierarchy:
  $$\mathbf{M}_{\text{world}} = \mathbf{M}_{\text{parent}} \times (\mathbf{T} \times \mathbf{R} \times \mathbf{S})$$
* **Type**: `class TransformStack(maxDepth: Int = 32)`
* **Package**: `com.spatialos.engine.scenegraph.tree`
* **Key Mechanism**:
  * Pre-allocates fixed pool of `Matrix4f` instances to eliminate runtime heap allocations during tree traversal.
* **Methods**:
  * `fun push(localMatrix: Matrix4f)` — Pushes and multiplies local matrix onto current stack top.
  * `fun pop()` — Restores previous matrix level.
  * `fun current(): Matrix4f` — Returns current accumulated world transform.
  * `fun reset()` — Clears stack back to identity.

#### 2. `scenegraph/tree/SceneNode.kt`
* **Responsibility**: Represents an individual mechanical sub-part (e.g. `cylinder_head`, `piston_01`, `spark_plug`) in the glTF node hierarchy. Holds local transform, disassembly offset, Filament entity ID, parent reference, and child nodes.
* **Type**: `class SceneNode`
* **Package**: `com.spatialos.engine.scenegraph.tree`
* **Properties**:
  * `val name: String` — Unique part identifier.
  * `val filamentEntity: Int` — Native Filament renderable entity ID (or 0 for structural grouping nodes).
  * `var localPosition: Vector3f = Vector3f.ZERO`
  * `var localRotation: Quaternionf = Quaternionf.IDENTITY`
  * `var localScale: Vector3f = Vector3f.ONE`
  * `var disassemblyOffset: Vector3f = Vector3f.ZERO` — Translation offset applied during exploded view.
  * `var parent: SceneNode? = null`
  * `val children: MutableList<SceneNode> = ArrayList()`
  * `var worldMatrix: Matrix4f = Matrix4f.identity()`
* **Methods**:
  * `fun addChild(child: SceneNode)`
  * `fun removeChild(child: SceneNode): Boolean`
  * `fun computeLocalMatrix(): Matrix4f` — Combines `(localPosition + disassemblyOffset)`, `localRotation`, `localScale`.
  * `fun updateWorldTransforms(parentWorldMatrix: Matrix4f)` — Recursively updates world matrices down child hierarchy.

#### 3. `scenegraph/tree/SceneNodeTree.kt`
* **Responsibility**: Manages the complete node hierarchy of a 3D model. Provides $\mathcal{O}(1)$ node lookups by part name via an internal hash map and iterative depth-first traversal.
* **Type**: `class SceneNodeTree(val rootNode: SceneNode)`
* **Package**: `com.spatialos.engine.scenegraph.tree`
* **Properties**:
  * `private val nodeIndex: MutableMap<String, SceneNode>`
* **Methods**:
  * `fun findNodeByName(name: String): SceneNode?`
  * `fun getAllNodes(): List<SceneNode>`
  * `fun updateTransforms(rootWorldMatrix: Matrix4f = Matrix4f.identity())`
  * `fun getPartNames(): List<String>`
  * `fun clear()`

---

### SUB-PHASE 4.2: MODEL PLACEMENT & WORLD-SPACE SPATIAL BINDING (3 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/scenegraph/model/`

#### 4. `scenegraph/model/ModelBounds.kt`
* **Responsibility**: Computes 3D Axis-Aligned Bounding Boxes (AABB) and Oriented Bounding Boxes (OBB) for the whole model and individual sub-parts to enable raycast hit detection and ground snapping.
* **Type**: `data class ModelBounds`
* **Package**: `com.spatialos.engine.scenegraph.model`
* **Properties**:
  * `val localAabb: BoundingBox` — Unscaled bounding box in model coordinate space.
  * `val worldAabb: BoundingBox` — Scaled and translated bounding box in world space.
* **Methods**:
  * `val center: Vector3f get() = worldAabb.center`
  * `val size: Vector3f get() = worldAabb.size`
  * `fun contains(point: Vector3f): Boolean = worldAabb.contains(point)`
* **Companion Object**:
  * `fun fromFilamentBox(box: com.google.android.filament.Box, worldTransform: Matrix4f): ModelBounds`

#### 5. `scenegraph/model/ModelInstance.kt`
* **Responsibility**: Represents a placed 3D model instance anchored in real-world space. Binds a `SceneNodeTree`, a `SpatialAnchor`, and physical metric scale.
* **Type**: `class ModelInstance`
* **Package**: `com.spatialos.engine.scenegraph.model`
* **Properties**:
  * `val modelId: String` — Unique instance UUID.
  * `val assetPath: String` — Source `.glb` path.
  * `val nodeTree: SceneNodeTree` — Mechanical part hierarchy.
  * `var anchor: SpatialAnchor? = null` — Bound real-world anchor.
  * `var metricScale: Float = 1.0f` — Scale factor (1.0 = 1 real meter).
  * `var bounds: ModelBounds? = null`
* **Methods**:
  * `fun getRootPose(): Pose` — Current world pose derived from anchor.
  * `fun updateTransforms(worldPose: Pose)` — Updates root world matrix and propagates down `nodeTree`.

#### 6. `scenegraph/model/ModelRegistry.kt`
* **Responsibility**: Central repository managing all active placed models in the room. Implements the architectural contract `ISceneModule`.
* **Type**: `class ModelRegistry : ISceneModule`
* **Package**: `com.spatialos.engine.scenegraph.model`
* **Interfaces**: `com.spatialos.engine.core.contracts.ISceneModule`
* **Properties**:
  * `private val activeModels: ConcurrentHashMap<String, ModelInstance>`
  * `var selectedModelId: String? = null`
  * `var selectedPartName: String? = null`
* **Methods**:
  * `fun registerModel(model: ModelInstance)`
  * `fun unregisterModel(modelId: String): ModelInstance?`
  * `fun getModel(modelId: String): ModelInstance?`
  * `fun getAllModels(): List<ModelInstance>`
  * `override fun attachModelToAnchor(modelId: String, anchorId: String)`
  * `override fun setPartDisassemblyOffset(partName: String, offset: Vector3f)`
  * `override fun highlightPart(partName: String, colorArgb: Int)`
  * `override fun clearHighlights()`
  * `fun clearAll()`

---

### SUB-PHASE 4.3: MECHANICAL DISASSEMBLY & EXPLODED VIEW (3 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/scenegraph/animation/`

#### 7. `scenegraph/animation/AnimationCurve.kt`
* **Responsibility**: High-efficiency mathematical easing functions driving smooth, natural mechanical disassembly transitions.
* **Type**: `object AnimationCurve`
* **Package**: `com.spatialos.engine.scenegraph.animation`
* **Functions**:
  * `fun linear(t: Float): Float = MathUtils.clamp(t, 0f, 1f)`
  * `fun easeInOutCubic(t: Float): Float` — Smooth acceleration and deceleration:
    $$f(t) = \begin{cases} 4t^3 & t < 0.5 \\ 1 - \frac{(-2t + 2)^3}{2} & t \ge 0.5 \end{cases}$$
  * `fun overshootSpring(t: Float, tension: Float = 2.0f): Float` — Slight mechanical spring snap at the end of travel.

#### 8. `scenegraph/animation/AnimationState.kt`
* **Responsibility**: Discrete states of the mechanical exploded view state machine.
* **Type**: `enum class AnimationState`
* **Package**: `com.spatialos.engine.scenegraph.animation`
* **Members**:
  * `IDLE` — Model is assembled in resting factory seat.
  * `EXPLODING` — Sub-parts are actively moving outward along disassembly vectors.
  * `EXPLODED` — Model is fully disassembled in maximum inspection view.
  * `COLLAPSING` — Sub-parts are actively moving inward back to seated positions.

#### 9. `scenegraph/animation/PartAnimator.kt`
* **Responsibility**: Drives 60 FPS frame-by-frame interpolation of sub-part positions along predefined mechanical disassembly vectors:
  $$\vec{P}(t) = \vec{P}_{\text{origin}} + f_{\text{ease}}(t) \cdot (\Delta \vec{D}_{\text{explode}})$$
* **Type**: `class PartAnimator`
* **Package**: `com.spatialos.engine.scenegraph.animation`
* **Properties**:
  * `var state: AnimationState = AnimationState.IDLE`
  * `var progress: Float = 0.0f` (0.0 = fully assembled, 1.0 = fully exploded)
  * `var durationSeconds: Float = 1.5f`
* **Methods**:
  * `fun startExplode()`
  * `fun startCollapse()`
  * `fun registerDisassemblyVector(partName: String, direction: Vector3f, distanceMeters: Float)`
  * `fun update(deltaTimeSeconds: Float, nodeTree: SceneNodeTree): Boolean` — Updates node offsets; returns true while animating.
  * `fun reset(nodeTree: SceneNodeTree)`

---

### SUB-PHASE 4.4: SCENE STATE & EVENT SNAPSHOTS (2 FILES)
**Location**: `engine/src/main/kotlin/com/spatialos/engine/scenegraph/state/`

#### 10. `scenegraph/state/SceneEvent.kt`
* **Responsibility**: Strongly-typed sealed event hierarchy broadcasted to observers (`EngineCallbacks`) whenever scene state changes.
* **Type**: `sealed class SceneEvent`
* **Package**: `com.spatialos.engine.scenegraph.state`
* **Variants**:
  * `class ModelPlaced(val modelId: String, val anchorId: String, val worldPose: Pose) : SceneEvent()`
  * `class ModelRemoved(val modelId: String) : SceneEvent()`
  * `class PartSelected(val modelId: String, val partName: String) : SceneEvent()`
  * `class DisassemblyProgress(val modelId: String, val progress: Float, val state: AnimationState) : SceneEvent()`
  * `class DisassemblyCompleted(val modelId: String, val state: AnimationState) : SceneEvent()`

#### 11. `scenegraph/state/SceneState.kt`
* **Responsibility**: Immutable snapshot of the current 3D world state for diagnostics, Flutter UI rendering, and inspection.
* **Type**: `data class SceneState`
* **Package**: `com.spatialos.engine.scenegraph.state`
* **Properties**:
  * `val activeModelCount: Int`
  * `val selectedModelId: String?`
  * `val selectedPartName: String?`
  * `val animationState: AnimationState`
  * `val animationProgress: Float`
  * `val timestampNs: Long = System.nanoTime()`

---

## 4. STEP-BY-STEP IMPLEMENTATION & COMPILATION SEQUENCE

```
Step 01: scenegraph/tree/TransformStack.kt
Step 02: scenegraph/tree/SceneNode.kt
Step 03: scenegraph/tree/SceneNodeTree.kt
  [GATE 1]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Step 04: scenegraph/model/ModelBounds.kt
Step 05: scenegraph/model/ModelInstance.kt
Step 06: scenegraph/model/ModelRegistry.kt (implements ISceneModule)
  [GATE 2]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Step 07: scenegraph/animation/AnimationCurve.kt
Step 08: scenegraph/animation/AnimationState.kt
Step 09: scenegraph/animation/PartAnimator.kt
  [GATE 3]: Compile check -> ./gradlew.bat :engine:compileDebugKotlin

Step 10: scenegraph/state/SceneEvent.kt
Step 11: scenegraph/state/SceneState.kt
  [GATE 4]: Final Phase 4 Compile check -> ./gradlew.bat :engine:compileDebugKotlin
```

---

## 5. QUALITY GATES & VERIFICATION CRITERIA

Before Phase 4 is marked COMPLETE, the following quality criteria must be satisfied:

1. **Zero Warnings/Errors**:
   * `./gradlew.bat :engine:compileDebugKotlin` completes with `BUILD SUCCESSFUL` (code 0).
2. **Inward Dependency Check**:
   * `scenegraph/` imports only `core/`, `platform/`, `tracking/anchors/` (for `SpatialAnchor`), and `renderer/` (Filament entity IDs). Zero upper-layer imports (`vision/`, `interaction/`, `bridge/`).
3. **Exploded-View Reversibility Check**:
   * Progress = 0.0 sets `disassemblyOffset` to exact `Vector3f.ZERO`, guaranteeing 0 mm drift upon re-assembly.
4. **No Allocations in PartAnimator**:
   * Vector math during 60 FPS animation tick reuses pre-allocated scratch vectors.
5. **Strict No-Git Enforcement**:
   * Zero git commands executed.

