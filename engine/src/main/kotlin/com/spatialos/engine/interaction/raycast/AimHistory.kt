package com.spatialos.engine.interaction.raycast

import com.spatialos.engine.core.math.MathUtils
import com.spatialos.engine.core.math.Ray3D
import com.spatialos.engine.core.math.Vector3f
import kotlin.math.acos
import kotlin.math.sin

/**
 * High-performance circular ring buffer storing timestamped 3D aiming rays (gaze or hand reticle).
 *
 * Implements the 200 ms Pinch Lookback Buffer:
 * During physical finger closure to initiate a pinch gesture, hand micro-movements induce
 * a natural ~5.6° angular deflection in ray trajectory. Evaluating the ray at the instant of
 * contact often causes missed clicks.
 *
 * By querying [getPinchAim] at `lookbackMs = 200ms`, the engine evaluates the user's stable,
 * deliberate target point right before physical finger compression began.
 *
 * @param capacity Number of ring buffer slots (default 32, covering >500 ms @ 60 FPS).
 */
class AimHistory(val capacity: Int = 32) {

    private class Entry(
        var timestampNs: Long = 0L,
        var origin: Vector3f = Vector3f.ZERO,
        var direction: Vector3f = Vector3f.FORWARD
    )

    private val buffer = Array(capacity) { Entry() }
    private var writeIndex = 0
    private var count = 0

    /**
     * Records a new aiming [ray] at [timestampNs].
     */
    fun recordAim(ray: Ray3D, timestampNs: Long) {
        val entry = buffer[writeIndex]
        entry.timestampNs = timestampNs
        entry.origin = ray.origin
        entry.direction = ray.normalizedDirection

        writeIndex = (writeIndex + 1) % capacity
        if (count < capacity) count++
    }

    /**
     * Retrieves the aiming ray from [lookbackMs] before [currentTimestampNs].
     * Interpolates smoothly between the two closest recorded samples using vector SLERP.
     */
    fun getPinchAim(currentTimestampNs: Long, lookbackMs: Long = 200L): Ray3D {
        if (count == 0) {
            return Ray3D(Vector3f.ZERO, Vector3f.FORWARD)
        }

        val targetTimestampNs = currentTimestampNs - (lookbackMs * 1_000_000L)

        // Find the most recent entry
        val newestIndex = (writeIndex - 1 + capacity) % capacity
        val newestEntry = buffer[newestIndex]

        // If only 1 entry or target is newer than newest, return newest
        if (count == 1 || targetTimestampNs >= newestEntry.timestampNs) {
            return Ray3D(newestEntry.origin, newestEntry.direction)
        }

        // Find the oldest entry in buffer
        val oldestIndex = if (count < capacity) 0 else writeIndex
        val oldestEntry = buffer[oldestIndex]

        // If target is older than oldest available history, clamp to oldest
        if (targetTimestampNs <= oldestEntry.timestampNs) {
            return Ray3D(oldestEntry.origin, oldestEntry.direction)
        }

        // Search backward from newest to find bracket: entryA <= targetTimestampNs <= entryB
        var entryB = newestEntry

        for (step in 1 until count) {
            val idxA = (newestIndex - step + capacity) % capacity
            val entryA = buffer[idxA]

            if (entryA.timestampNs <= targetTimestampNs) {
                // Found bracket [entryA, entryB]
                val dtTotal = (entryB.timestampNs - entryA.timestampNs).toFloat().coerceAtLeast(1f)
                val alpha = ((targetTimestampNs - entryA.timestampNs).toFloat() / dtTotal).coerceIn(0f, 1f)

                val interpolatedOrigin = entryA.origin * (1.0f - alpha) + entryB.origin * alpha
                val interpolatedDirection = slerpDirection(entryA.direction, entryB.direction, alpha)

                return Ray3D(interpolatedOrigin, interpolatedDirection)
            }

            entryB = entryA
        }

        return Ray3D(newestEntry.origin, newestEntry.direction)
    }

    /**
     * Spherical Linear Interpolation between two normalized direction vectors.
     */
    private fun slerpDirection(vA: Vector3f, vB: Vector3f, alpha: Float): Vector3f {
        val dot = MathUtils.clamp(vA.dot(vB), -1.0f, 1.0f)
        if (dot > 0.9995f) {
            // Vectors are nearly parallel: fallback to normalized linear interpolation
            return (vA * (1.0f - alpha) + vB * alpha).normalized()
        }

        val omega = acos(dot)
        val sinOmega = sin(omega)
        if (sinOmega <= MathUtils.EPSILON) {
            return vA
        }

        val scaleA = sin((1.0f - alpha) * omega) / sinOmega
        val scaleB = sin(alpha * omega) / sinOmega
        return (vA * scaleA + vB * scaleB).normalized()
    }

    /**
     * Clears all recorded aim samples.
     */
    fun clear() {
        writeIndex = 0
        count = 0
    }
}
