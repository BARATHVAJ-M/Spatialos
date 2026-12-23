package com.spatialos.engine.vision.landmarks

import com.spatialos.engine.core.math.Vector2f
import com.spatialos.engine.core.math.Vector3f

/**
 * Transforms normalized [0, 1] MediaPipe landmark coordinates into physical screen pixel
 * coordinates and Normalized Device Coordinates (NDC).
 *
 * Accounts for Android display rotation and camera sensor mounting orientation.
 *
 * @param viewportWidth Physical screen viewport width in pixels.
 * @param viewportHeight Physical screen viewport height in pixels.
 */
class LandmarkConverter(
    var viewportWidth: Int = 1080,
    var viewportHeight: Int = 2400
) {

    /**
     * Converts normalized [normalized] landmark coordinates (0..1) into screen pixel coordinates.
     *
     * @param normalized Landmark position with x in [0, 1] and y in [0, 1].
     * @param sensorRotationDegrees Camera sensor rotation relative to screen (typically 90 degrees in portrait).
     */
    fun toScreenCoordinates(normalized: Vector3f, sensorRotationDegrees: Int = 90): Vector2f {
        val w = viewportWidth.toFloat()
        val h = viewportHeight.toFloat()

        return when (sensorRotationDegrees) {
            90 -> {
                // Sensor landscape -> Display portrait (90 deg clockwise)
                Vector2f(
                    x = (1.0f - normalized.y) * w,
                    y = normalized.x * h
                )
            }
            180 -> {
                Vector2f(
                    x = (1.0f - normalized.x) * w,
                    y = (1.0f - normalized.y) * h
                )
            }
            270 -> {
                Vector2f(
                    x = normalized.y * w,
                    y = (1.0f - normalized.x) * h
                )
            }
            else -> {
                // 0 degrees / unrotated
                Vector2f(
                    x = normalized.x * w,
                    y = normalized.y * h
                )
            }
        }
    }

    /**
     * Converts a 2D screen coordinate in pixels to Normalized Device Coordinates (NDC) in [-1, 1].
     * +X is right, +Y is up (OpenGL standard).
     */
    fun toNdc(screenPoint: Vector2f): Vector2f {
        val w = viewportWidth.toFloat().coerceAtLeast(1f)
        val h = viewportHeight.toFloat().coerceAtLeast(1f)

        val ndcX = (2.0f * screenPoint.x / w) - 1.0f
        val ndcY = 1.0f - (2.0f * screenPoint.y / h)

        return Vector2f(ndcX, ndcY)
    }

    /**
     * Updates viewport dimensions on screen resize or orientation change.
     */
    fun updateDimensions(width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
    }
}
