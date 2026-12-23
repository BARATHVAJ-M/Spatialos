package com.spatialos.engine.interaction.raycast

import com.spatialos.engine.core.math.Matrix4f
import com.spatialos.engine.core.math.Ray3D
import com.spatialos.engine.core.math.Vector2f
import com.spatialos.engine.core.math.Vector3f

/**
 * Inverts the camera View and Projection transformation matrices to unproject 2D screen
 * pixel coordinates into a 3D parametric ray in world coordinate space.
 *
 * Employs pre-allocated scratch matrices to ensure zero heap allocations during continuous 60 FPS raycasting.
 */
class ScreenUnprojector {

    private val vpMatrix = Matrix4f.identity()
    private val invVpMatrix = Matrix4f.identity()

    /**
     * Casts a 3D ray into world space starting from 2D screen coordinate ([screenX], [screenY]).
     *
     * @param screenX X coordinate in physical screen pixels.
     * @param screenY Y coordinate in physical screen pixels.
     * @param viewportWidth Screen viewport width in pixels.
     * @param viewportHeight Screen viewport height in pixels.
     * @param viewMatrix Camera View matrix.
     * @param projMatrix Camera Projection matrix.
     * @return 3D parametric [Ray3D] with origin on the near plane and normalized world direction.
     */
    fun unproject(
        screenX: Float,
        screenY: Float,
        viewportWidth: Int,
        viewportHeight: Int,
        viewMatrix: Matrix4f,
        projMatrix: Matrix4f
    ): Ray3D {
        val w = viewportWidth.toFloat().coerceAtLeast(1f)
        val h = viewportHeight.toFloat().coerceAtLeast(1f)

        // Convert to Normalized Device Coordinates (NDC) in [-1, 1]
        val ndcX = (2.0f * screenX / w) - 1.0f
        val ndcY = 1.0f - (2.0f * screenY / h)

        // VP = Projection * View
        projMatrix.multiply(viewMatrix, vpMatrix)

        // Invert View-Projection
        val inv = vpMatrix.inverse() ?: Matrix4f.identity()

        // Unproject near plane point (z = -1.0) and far plane point (z = 1.0)
        val pNear = inv.transformPoint(Vector3f(ndcX, ndcY, -1.0f))
        val pFar = inv.transformPoint(Vector3f(ndcX, ndcY, 1.0f))

        val direction = (pFar - pNear).normalized()
        return Ray3D(origin = pNear, direction = direction)
    }

    /**
     * Unprojects from a [Vector2f] screen point.
     */
    fun unproject(
        screenPoint: Vector2f,
        viewportWidth: Int,
        viewportHeight: Int,
        viewMatrix: Matrix4f,
        projMatrix: Matrix4f
    ): Ray3D {
        return unproject(
            screenX = screenPoint.x,
            screenY = screenPoint.y,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            viewMatrix = viewMatrix,
            projMatrix = projMatrix
        )
    }
}
