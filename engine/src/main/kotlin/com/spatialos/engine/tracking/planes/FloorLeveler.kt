package com.spatialos.engine.tracking.planes

import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.types.PlaneType
import com.spatialos.engine.diagnostics.logging.EngineLogger
import kotlin.math.abs

/**
 * Discovers and tracks the primary physical room floor surface, smoothly eases world
 * ground height offset towards nominal standing ground ($Y = -1.6\text{ m}$), and signals
 * plane polygon throttling once settled.
 *
 * Operational Rules:
 * 1. Filter: Candidate planes must be [PlaneType.HORIZONTAL_UP], exceed [minFloorAreaM2] (0.5 m²),
 *    and sit at least [minFloorDepthBelowCameraM] (0.9 m) below the current optical camera height.
 * 2. Easing: Height updates slew at a maximum rate of [maxSlewRateMps] (0.5 m/s) to eliminate jarring jumps.
 * 3. Settling: Once within [lockToleranceM] (0.02 m) for [settleDurationSec] (1.5 s), transitions to [State.SETTLED],
 *    triggering downstream plane polygon throttling.
 *
 * @param minFloorAreaM2 Minimum planar surface area in m² to qualify as floor.
 * @param minFloorDepthBelowCameraM Minimum vertical distance below camera to eliminate tables and desks.
 * @param nominalFloorY Default ground elevation coordinate (meters).
 * @param maxSlewRateMps Maximum height adjustment rate in meters/second.
 * @param lockToleranceM Vertical convergence threshold for locking (meters).
 * @param settleDurationSec Required continuous stability duration to enter SETTLED state (seconds).
 */
class FloorLeveler(
    val minFloorAreaM2: Float = 0.5f,
    val minFloorDepthBelowCameraM: Float = 0.9f,
    val nominalFloorY: Float = -1.6f,
    val maxSlewRateMps: Float = 0.5f,
    val lockToleranceM: Float = 0.02f,
    val settleDurationSec: Float = 1.5f
) {
    private val logTag = "FloorLeveler"

    enum class State {
        SEARCHING,
        ACQUIRING,
        LOCKED,
        SETTLED
    }

    /** Current operational state of the floor leveler. */
    var state: State = State.SEARCHING
        private set

    /** Filtered, smoothed ground elevation coordinate in world space (meters). */
    var currentFloorY: Float = nominalFloorY
        private set

    /** Raw target elevation of the currently tracked floor candidate. */
    var targetFloorY: Float = nominalFloorY
        private set

    /** Unique identifier of the dominant floor plane trackable. */
    var primaryFloorPlaneId: String? = null
        private set

    private var lockTimerSec: Float = 0f

    /** True when the floor plane has converged and held stable, allowing polygon throttling. */
    val isSettled: Boolean
        get() = state == State.SETTLED

    /** True when a floor candidate is actively tracked (LOCKED or SETTLED). */
    val isFloorLocked: Boolean
        get() = state == State.LOCKED || state == State.SETTLED

    /**
     * Updates floor tracking and height easing against [planes] relative to [cameraPose].
     *
     * @param planes Current snapshot of detected physical surfaces.
     * @param cameraPose Current 6-DoF camera pose in world space.
     * @param deltaTimeSec Frame delta time in seconds.
     * @return True if a valid floor is tracked or locked, false if searching.
     */
    fun update(planes: List<DetectedPlane>, cameraPose: Pose, deltaTimeSec: Float): Boolean {
        val cameraY = cameraPose.translation.y
        val maxFloorY = cameraY - minFloorDepthBelowCameraM

        // Filter valid floor candidate planes:
        // Must be horizontal up, sufficiently large, and below eye/chest level
        var bestCandidate: DetectedPlane? = null
        var bestArea = 0.0f

        for (i in planes.indices) {
            val plane = planes[i]
            if (plane.type != PlaneType.HORIZONTAL_UP) continue
            if (plane.areaM2 < minFloorAreaM2) continue
            if (plane.centerPose.translation.y > maxFloorY) continue

            // Pick the largest candidate plane below the camera
            if (plane.areaM2 > bestArea) {
                bestArea = plane.areaM2
                bestCandidate = plane
            }
        }

        if (bestCandidate != null) {
            primaryFloorPlaneId = bestCandidate.id
            targetFloorY = bestCandidate.centerPose.translation.y

            // Smooth slew-rate-limited height easing
            val diff = targetFloorY - currentFloorY
            val maxStep = maxSlewRateMps * deltaTimeSec
            val step = diff.coerceIn(-maxStep, maxStep)
            currentFloorY += step

            val absError = abs(targetFloorY - currentFloorY)
            if (absError <= lockToleranceM) {
                lockTimerSec += deltaTimeSec
                if (lockTimerSec >= settleDurationSec) {
                    if (state != State.SETTLED) {
                        state = State.SETTLED
                        EngineLogger.i(logTag, "Floor SETTLED at Y=$currentFloorY m (area=$bestArea m²)")
                    }
                } else if (state != State.LOCKED) {
                    state = State.LOCKED
                    EngineLogger.d(logTag) { "Floor LOCKED at Y=$currentFloorY m" }
                }
            } else {
                lockTimerSec = 0f
                if (state != State.ACQUIRING) {
                    state = State.ACQUIRING
                    EngineLogger.d(logTag) { "Floor ACQUIRING target Y=$targetFloorY m" }
                }
            }
            return true
        } else {
            // No candidate visible in current frame
            if (state == State.SETTLED) {
                // Hold settled state with grace period
                lockTimerSec -= deltaTimeSec * 0.5f
                if (lockTimerSec <= 0f) {
                    state = State.SEARCHING
                    primaryFloorPlaneId = null
                    EngineLogger.d(logTag) { "Floor lost from view, returning to SEARCHING" }
                }
            } else {
                state = State.SEARCHING
                primaryFloorPlaneId = null
                lockTimerSec = 0f
            }
            return isFloorLocked
        }
    }

    /**
     * Resets floor leveler state and restores nominal ground level.
     */
    fun reset() {
        state = State.SEARCHING
        currentFloorY = nominalFloorY
        targetFloorY = nominalFloorY
        primaryFloorPlaneId = null
        lockTimerSec = 0f
    }
}
