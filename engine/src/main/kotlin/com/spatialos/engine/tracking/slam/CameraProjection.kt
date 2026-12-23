package com.spatialos.engine.tracking.slam

import com.google.ar.core.Camera
import com.spatialos.engine.core.math.Matrix4f

/**
 * Encapsulates the 4x4 View and Projection matrices extracted from the ARCore camera.
 */
data class CameraProjection(
    val viewMatrix: Matrix4f,
    val projectionMatrix: Matrix4f,
    val nearClipPlane: Float,
    val farClipPlane: Float
) {
    companion object {
        /**
         * Extracts column-major View and Projection matrices directly from ARCore [camera].
         */
        fun fromCamera(
            camera: Camera,
            near: Float = 0.05f,
            far: Float = 100.0f
        ): CameraProjection {
            val viewElements = FloatArray(16)
            val projElements = FloatArray(16)

            camera.getViewMatrix(viewElements, 0)
            camera.getProjectionMatrix(projElements, 0, near, far)

            return CameraProjection(
                viewMatrix = Matrix4f(viewElements),
                projectionMatrix = Matrix4f(projElements),
                nearClipPlane = near,
                farClipPlane = far
            )
        }
    }
}
