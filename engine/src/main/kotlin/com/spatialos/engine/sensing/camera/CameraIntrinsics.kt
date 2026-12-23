package com.spatialos.engine.sensing.camera

import com.spatialos.engine.core.math.Matrix4f
import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.diagnostics.logging.EngineLogger

/**
 * Pinhole camera geometric model parameters extracted from the physical sensor optics.
 *
 * All coordinates adhere to standard pinhole camera equations:
 * - fx, fy: Focal lengths in pixels along X and Y axes
 * - cx, cy: Principal point (optical center offset) in pixels
 * - imageWidth, imageHeight: Raw sensor image resolution
 */
data class CameraIntrinsics(
    val focalLengthX: Float,
    val focalLengthY: Float,
    val principalPointX: Float,
    val principalPointY: Float,
    val imageWidth: Int,
    val imageHeight: Int
) {
    /**
     * Generates a standard OpenGL column-major perspective projection matrix from pinhole camera intrinsics.
     * Guards defensively against degenerate dimensions or zero focal length.
     */
    fun toProjectionMatrix(nearPlane: Float = 0.1f, farPlane: Float = 100.0f): Matrix4f {
        val w = imageWidth.toFloat()
        val h = imageHeight.toFloat()

        if (w <= 0f || h <= 0f || farPlane <= nearPlane || focalLengthX <= 0f || focalLengthY <= 0f) {
            EngineLogger.w("CameraIntrinsics", "Invalid camera intrinsics or clip planes; returning identity matrix")
            return Matrix4f.identity()
        }

        val elements = FloatArray(16)
        elements[0] = (2.0f * focalLengthX) / w
        elements[5] = (2.0f * focalLengthY) / h
        elements[8] = 1.0f - (2.0f * principalPointX) / w
        elements[9] = (2.0f * principalPointY) / h - 1.0f
        elements[10] = -(farPlane + nearPlane) / (farPlane - nearPlane)
        elements[11] = -1.0f
        elements[14] = -(2.0f * farPlane * nearPlane) / (farPlane - nearPlane)

        return Matrix4f(elements)
    }

    /**
     * Converts a 2D screen coordinate at distance [depthMeters] into 3D metric camera space coordinates.
     * Guards against division by zero if focal lengths are non-positive.
     */
    fun unproject(screenX: Float, screenY: Float, depthMeters: Float): Vector3f {
        if (focalLengthX <= 0f || focalLengthY <= 0f) {
            EngineLogger.w("CameraIntrinsics", "Cannot unproject with non-positive focal length")
            return Vector3f.ZERO
        }
        val x = ((screenX - principalPointX) * depthMeters) / focalLengthX
        val y = ((screenY - principalPointY) * depthMeters) / focalLengthY
        return Vector3f(x, y, -depthMeters)
    }
}
