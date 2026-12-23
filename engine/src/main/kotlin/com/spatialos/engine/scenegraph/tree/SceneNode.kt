package com.spatialos.engine.scenegraph.tree

import com.spatialos.engine.core.math.Matrix4f
import com.spatialos.engine.core.math.Quaternionf
import com.spatialos.engine.core.math.Vector3f

/**
 * Represents an individual mechanical sub-part (e.g. "cylinder_head", "piston_01")
 * in the scene node hierarchy.
 *
 * Holds local transformation parameters, real-time disassembly offsets, parent/child
 * tree links, and the native Filament renderable entity ID.
 *
 * @param name Unique part identifier matching the glTF node name.
 * @param filamentEntity Native Filament renderable entity ID (or 0 for non-renderable group nodes).
 */
class SceneNode(
    val name: String,
    val filamentEntity: Int = 0
) {
    /** Local translation relative to parent node space. */
    var localPosition: Vector3f = Vector3f.ZERO

    /** Local rotation relative to parent node space. */
    var localRotation: Quaternionf = Quaternionf.IDENTITY

    /** Local scale relative to parent node space. */
    var localScale: Vector3f = Vector3f.ONE

    /**
     * Mechanical disassembly offset applied during exploded-view animations.
     * When assembled, this is strictly [Vector3f.ZERO].
     */
    var disassemblyOffset: Vector3f = Vector3f.ZERO

    /** Local 3D centroid of this part relative to the model root origin. */
    var localCentroid: Vector3f = Vector3f.ZERO

    /** Half-extents of the part's axis-aligned bounding box. */
    var boundingExtents: Vector3f = Vector3f.ZERO

    /** Reference to the parent node, or null if this is the root. */
    var parent: SceneNode? = null
        internal set

    /** Immutable view or mutable list of child nodes attached to this part. */
    private val childNodes: MutableList<SceneNode> = ArrayList()
    val children: List<SceneNode>
        get() = childNodes

    /** Calculated world-space transformation matrix. */
    var worldMatrix: Matrix4f = Matrix4f.identity()
        internal set

    // Pre-allocated matrices for zero-allocation transform computation
    private val translationMatrix = Matrix4f.identity()
    private val rotationMatrix = Matrix4f.identity()
    private val scaleMatrix = Matrix4f.identity()
    private val localTransformScratch = Matrix4f.identity()
    private val trScratch = Matrix4f.identity()

    /**
     * Attaches [child] to this node and updates its parent reference.
     */
    fun addChild(child: SceneNode) {
        child.parent = this
        childNodes.add(child)
    }

    /**
     * Detaches [child] from this node if present.
     */
    fun removeChild(child: SceneNode): Boolean {
        val removed = childNodes.remove(child)
        if (removed) {
            child.parent = null
        }
        return removed
    }

    /**
     * Computes the combined local transformation matrix:
     *   M_local = Translation(localPosition + disassemblyOffset) * Rotation(localRotation) * Scale(localScale)
     *
     * Performs zero heap memory allocations.
     */
    fun computeLocalMatrix(): Matrix4f {
        // Direct scalar addition to eliminate Vector3f heap allocations in the animation loop
        val tx = localPosition.x + disassemblyOffset.x
        val ty = localPosition.y + disassemblyOffset.y
        val tz = localPosition.z + disassemblyOffset.z

        buildTranslationMatrix(tx, ty, tz, translationMatrix)
        buildRotationMatrix(localRotation, rotationMatrix)
        buildScaleMatrix(localScale, scaleMatrix)

        // localTransform = (T * R) * S
        translationMatrix.multiply(rotationMatrix, trScratch)
        trScratch.multiply(scaleMatrix, localTransformScratch)

        return localTransformScratch
    }

    /**
     * Recursively updates world transformation matrices down the node tree:
     *   worldMatrix = parentWorldMatrix * localMatrix
     */
    fun updateWorldTransforms(parentWorldMatrix: Matrix4f) {
        val localMatrix = computeLocalMatrix()
        parentWorldMatrix.multiply(localMatrix, worldMatrix)

        for (i in childNodes.indices) {
            childNodes[i].updateWorldTransforms(worldMatrix)
        }
    }

    /**
     * Recursively searches for a node by [targetName] within this subtree.
     */
    fun findNode(targetName: String): SceneNode? {
        if (name == targetName) return this
        for (i in childNodes.indices) {
            val found = childNodes[i].findNode(targetName)
            if (found != null) return found
        }
        return null
    }

    /**
     * Flattens the subtree into [accumulator].
     */
    fun collectAllNodes(accumulator: MutableList<SceneNode>) {
        accumulator.add(this)
        for (i in childNodes.indices) {
            childNodes[i].collectAllNodes(accumulator)
        }
    }

    private fun buildTranslationMatrix(tx: Float, ty: Float, tz: Float, target: Matrix4f) {
        val v = target.values
        v[0] = 1f; v[4] = 0f; v[8] = 0f;  v[12] = tx
        v[1] = 0f; v[5] = 1f; v[9] = 0f;  v[13] = ty
        v[2] = 0f; v[6] = 0f; v[10] = 1f; v[14] = tz
        v[3] = 0f; v[7] = 0f; v[11] = 0f; v[15] = 1f
    }

    private fun buildRotationMatrix(q: Quaternionf, target: Matrix4f) {
        val norm = q.normalized()
        val x = norm.x; val y = norm.y; val z = norm.z; val w = norm.w

        val xx = x * x; val yy = y * y; val zz = z * z
        val xy = x * y; val xz = x * z; val yz = y * z
        val wx = w * x; val wy = w * y; val wz = w * z

        val v = target.values
        v[0] = 1f - 2f * (yy + zz); v[4] = 2f * (xy - wz);      v[8] = 2f * (xz + wy);       v[12] = 0f
        v[1] = 2f * (xy + wz);      v[5] = 1f - 2f * (xx + zz); v[9] = 2f * (yz - wx);       v[13] = 0f
        v[2] = 2f * (xz - wy);      v[6] = 2f * (yz + wx);      v[10] = 1f - 2f * (xx + yy); v[14] = 0f
        v[3] = 0f;                  v[7] = 0f;                  v[11] = 0f;                  v[15] = 1f
    }

    private fun buildScaleMatrix(s: Vector3f, target: Matrix4f) {
        val v = target.values
        v[0] = s.x; v[4] = 0f;  v[8] = 0f;   v[12] = 0f
        v[1] = 0f;  v[5] = s.y; v[9] = 0f;   v[13] = 0f
        v[2] = 0f;  v[6] = 0f;  v[10] = s.z; v[14] = 0f
        v[3] = 0f;  v[7] = 0f;  v[11] = 0f;  v[15] = 1f
    }
}
