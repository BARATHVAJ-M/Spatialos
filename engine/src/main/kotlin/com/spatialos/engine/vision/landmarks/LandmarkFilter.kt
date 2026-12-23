package com.spatialos.engine.vision.landmarks

import com.spatialos.engine.core.math.Vector3f
import kotlin.math.abs

/**
 * Implements the 1€ (One Euro) Adaptive Low-Pass Filter for real-time 3D landmark smoothing.
 *
 * Designed to filter high-frequency jitter when fingers are resting or moving slowly,
 * while dynamically increasing the cutoff frequency during rapid gestures to maintain zero perceived lag.
 *
 * Reference: Casiez, G., Roussel, N. and Vogel, D. (2012). "1 € Filter: A Simple Speed-based
 * Low-pass Filter for Noisy Input in Interactive Systems". ACM CHI 2012.
 *
 * @param minCutoff Minimum cutoff frequency in Hz at zero velocity (lower = smoother when still).
 * @param beta Speed coefficient (higher = faster response to quick hand movements).
 * @param dCutoff Cutoff frequency for the velocity derivative low-pass filter.
 */
class LandmarkFilter(
    private val minCutoff: Float = 1.0f,
    private val beta: Float = 0.007f,
    private val dCutoff: Float = 1.0f
) {

    private class OneEuroAxis(
        private val minCutoff: Float,
        private val beta: Float,
        private val dCutoff: Float
    ) {
        private var xPrev = 0f
        private var dxPrev = 0f
        private var tPrev = -1f
        private var initialized = false

        fun filter(x: Float, t: Float): Float {
            if (!initialized) {
                xPrev = x
                dxPrev = 0f
                tPrev = t
                initialized = true
                return x
            }

            val dt = (t - tPrev).coerceAtLeast(0.0001f)
            tPrev = t

            // Filter velocity derivative
            val dx = (x - xPrev) / dt
            val alphaD = calculateAlpha(dCutoff, dt)
            val dxHat = alphaD * dx + (1.0f - alphaD) * dxPrev
            dxPrev = dxHat

            // Calculate adaptive cutoff frequency based on movement speed
            val cutoff = minCutoff + beta * abs(dxHat)
            val alpha = calculateAlpha(cutoff, dt)

            // Filter coordinate position
            val xHat = alpha * x + (1.0f - alpha) * xPrev
            xPrev = xHat

            return xHat
        }

        fun reset() {
            initialized = false
            xPrev = 0f
            dxPrev = 0f
            tPrev = -1f
        }

        private fun calculateAlpha(rate: Float, dt: Float): Float {
            val tau = 1.0f / (2.0f * Math.PI.toFloat() * rate)
            return 1.0f / (1.0f + tau / dt)
        }
    }

    private class OneEuroPoint3D(minCutoff: Float, beta: Float, dCutoff: Float) {
        val xFilter = OneEuroAxis(minCutoff, beta, dCutoff)
        val yFilter = OneEuroAxis(minCutoff, beta, dCutoff)
        val zFilter = OneEuroAxis(minCutoff, beta, dCutoff)

        fun filter(p: Vector3f, t: Float): Vector3f {
            return Vector3f(
                xFilter.filter(p.x, t),
                yFilter.filter(p.y, t),
                zFilter.filter(p.z, t)
            )
        }

        fun reset() {
            xFilter.reset()
            yFilter.reset()
            zFilter.reset()
        }
    }

    // State cache supporting up to 42 landmarks (2 hands x 21 landmarks)
    private val filters = Array(42) { OneEuroPoint3D(minCutoff, beta, dCutoff) }

    /**
     * Filters [rawPosition] for a specific landmark identified by [keypointId].
     *
     * @param keypointId Globally unique keypoint index (e.g. `handIndex * 21 + landmarkIndex`).
     * @param rawPosition Unfiltered 3D position vector.
     * @param timestampSeconds Monotonic timestamp in fractional seconds.
     * @return Jitter-free filtered 3D position vector.
     */
    fun filter(keypointId: Int, rawPosition: Vector3f, timestampSeconds: Float): Vector3f {
        if (keypointId < 0 || keypointId >= filters.size) {
            return rawPosition
        }
        return filters[keypointId].filter(rawPosition, timestampSeconds)
    }

    /**
     * Resets filter history for all landmarks.
     */
    fun reset() {
        for (i in filters.indices) {
            filters[i].reset()
        }
    }
}
