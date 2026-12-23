package com.spatialos.engine.scenegraph.tree

import com.spatialos.engine.core.math.Matrix4f

/**
 * High-efficiency affine matrix transformation stack.
 *
 * Accumulates spatial transformations down the scene node hierarchy:
 *   M_world = M_parent * M_local
 *
 * Pre-allocates a fixed pool of [Matrix4f] objects to eliminate heap allocations
 * during 60 FPS scene graph traversal on mobile GPUs.
 *
 * @param maxDepth Maximum hierarchy traversal depth (defaults to 32 levels).
 */
class TransformStack(
    private val maxDepth: Int = 32
) {
    private val stack: Array<Matrix4f> = Array(maxDepth) { Matrix4f.identity() }
    private var depthIndex: Int = 0

    init {
        reset()
    }

    /**
     * Current stack depth (0 is root).
     */
    val depth: Int
        get() = depthIndex

    /**
     * Resets the stack to depth 0 with an identity matrix.
     */
    fun reset() {
        depthIndex = 0
        setIdentityAt(0)
    }

    /**
     * Resets the stack to depth 0 and seeds it with a custom [rootMatrix].
     */
    fun resetWith(rootMatrix: Matrix4f) {
        depthIndex = 0
        System.arraycopy(rootMatrix.values, 0, stack[0].values, 0, 16)
    }

    /**
     * Returns the current accumulated world transformation matrix at the top of the stack.
     */
    fun current(): Matrix4f {
        return stack[depthIndex]
    }

    /**
     * Multiplies the current accumulated matrix with [localMatrix] and pushes the result.
     *
     *   stack[next] = stack[current] * localMatrix
     */
    fun push(localMatrix: Matrix4f) {
        check(depthIndex < maxDepth - 1) {
            "TransformStack overflow: maximum depth ($maxDepth) exceeded"
        }

        val parentMatrix = stack[depthIndex]
        depthIndex++
        parentMatrix.multiply(localMatrix, stack[depthIndex])
    }

    /**
     * Pops the current transform level, restoring the parent's accumulated matrix.
     */
    fun pop() {
        check(depthIndex > 0) {
            "TransformStack underflow: cannot pop beyond root level"
        }
        depthIndex--
    }

    private fun setIdentityAt(index: Int) {
        val v = stack[index].values
        for (i in 0..15) {
            v[i] = if (i == 0 || i == 5 || i == 10 || i == 15) 1.0f else 0.0f
        }
    }
}
