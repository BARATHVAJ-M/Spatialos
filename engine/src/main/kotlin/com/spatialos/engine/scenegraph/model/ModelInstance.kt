package com.spatialos.engine.scenegraph.model

import com.spatialos.engine.core.math.Matrix4f
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.scenegraph.tree.SceneNodeTree
import com.spatialos.engine.tracking.anchors.SpatialAnchor

/**
 * Represents a placed 3D model instance anchored in real-world coordinate space.
 *
 * Binds together the mechanical part hierarchy ([SceneNodeTree]), the real-world
 * spatial anchor ([SpatialAnchor]), initial metric normalization scale, dynamic
 * user pinch scale, ground-flush elevation offset, and spatial bounding boxes ([ModelBounds]).
 *
 * @param modelId Unique instance identifier (UUID).
 * @param assetPath File or asset path to the source 3D model (.glb).
 * @param nodeTree Hierarchical scene tree of all mechanical sub-parts.
 */
class ModelInstance(
    val modelId: String,
    val assetPath: String,
    val nodeTree: SceneNodeTree
) {
    private val logTag = "ModelInstance"

    /** Bound real-world anchor keeping this model anchored in the room. */
    var anchor: SpatialAnchor? = null
        private set

    /** Initial metric normalization scale factor derived from bounding box dimensions. */
    var initialScale: Float = 1.0f
        set(value) {
            field = value.coerceAtLeast(0.0001f)
            refreshCurrentTransforms()
        }

    /** Interactive metric scale factor multiplier adjusted by two-hand pinch gestures. */
    var metricScale: Float = 1.0f
        set(value) {
            field = value.coerceIn(0.01f, 50.0f)
            refreshCurrentTransforms()
        }

    /** Ground-flush elevation offset in local unscaled space to seat base on table plane. */
    var groundOffset: Vector3f = Vector3f.ZERO
        set(value) {
            field = value
            refreshCurrentTransforms()
        }

    /** User-controlled horizontal orbit rotation around the vertical Y-axis in radians. */
    var userRotationYaw: Float = 0f
        set(value) {
            field = value
            refreshCurrentTransforms()
        }

    /** Total effective scale factor applied to the model. */
    val effectiveScale: Float
        get() = initialScale * metricScale

    /** World and local bounding boxes for gesture intersection and physics. */
    var bounds: ModelBounds? = null

    // Pre-allocated root transform matrices
    private val localTransformMatrix = Matrix4f.identity()
    private val rootWorldMatrix = Matrix4f.identity()
    private var lastPose: Pose = Pose.IDENTITY

    /**
     * Binds a real-world [spatialAnchor] to this model instance.
     */
    fun attachAnchor(spatialAnchor: SpatialAnchor) {
        anchor = spatialAnchor
        EngineLogger.i(logTag, "Attached model '$modelId' to anchor '${spatialAnchor.id}'")
        updateTransforms(spatialAnchor.worldPose)
    }

    /**
     * Detaches any currently bound anchor.
     */
    fun detachAnchor() {
        val oldId = anchor?.id
        anchor = null
        EngineLogger.i(logTag, "Detached model '$modelId' from anchor '$oldId'")
    }

    /**
     * Returns the current world pose from the bound anchor (dynamically updated via Option A),
     * or fallback to the last known pose.
     */
    fun getRootPose(): Pose {
        return anchor?.currentPose ?: lastPose
    }

    /**
     * Returns the pre-computed combined 4x4 root world transformation matrix.
     */
    fun getCombinedRootMatrix(): Matrix4f = rootWorldMatrix

    /**
     * Recalculates root world transform and propagates updates down the [nodeTree]
     * based on [worldPose], [initialScale], [metricScale], and [groundOffset].
     *
     * Matrix formulation:
     *   M_root = M_pose * M_local
     *   where M_local scales by effectiveScale and offsets by groundOffset in unscaled model space.
     */
    fun updateTransforms(worldPose: Pose) {
        lastPose = worldPose

        // Build M_local matrix: scales, rotates by user yaw, and offsets local vertices
        val s = effectiveScale
        val ox = groundOffset.x
        val oy = groundOffset.y
        val oz = groundOffset.z

        val cosY = kotlin.math.cos(userRotationYaw)
        val sinY = kotlin.math.sin(userRotationYaw)

        val lv = localTransformMatrix.values
        // Column 0
        lv[0] = s * cosY
        lv[1] = 0f
        lv[2] = -s * sinY
        lv[3] = 0f

        // Column 1
        lv[4] = 0f
        lv[5] = s
        lv[6] = 0f
        lv[7] = 0f

        // Column 2
        lv[8] = s * sinY
        lv[9] = 0f
        lv[10] = s * cosY
        lv[11] = 0f

        // Column 3 (Translation with ground offset rotated around Y)
        lv[12] = s * (ox * cosY + oz * sinY)
        lv[13] = s * oy
        lv[14] = s * (-ox * sinY + oz * cosY)
        lv[15] = 1f

        // rootWorldMatrix = PoseMatrix * LocalMatrix
        val poseMatrix = worldPose.toMatrix()
        poseMatrix.multiply(localTransformMatrix, rootWorldMatrix)

        // Propagate down the entire node hierarchy
        nodeTree.updateTransforms(rootWorldMatrix)

        // Update world-space bounding box if local box is known
        bounds?.let { currentBounds ->
            bounds = ModelBounds.fromAabb(currentBounds.localAabb, rootWorldMatrix)
        }
    }

    private fun refreshCurrentTransforms() {
        updateTransforms(getRootPose())
    }
}
