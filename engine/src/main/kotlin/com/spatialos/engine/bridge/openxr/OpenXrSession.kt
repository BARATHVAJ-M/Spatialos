package com.spatialos.engine.bridge.openxr

import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.diagnostics.logging.EngineLogger

/**
 * Phase B Hardware Abstraction Layer (HAL) for DIY Smart Glasses OpenXR / Monado runtime.
 *
 * Manages stereoscopic dual-viewport lifecycle, session transitions, and inter-pupillary distance (IPD)
 * spatial camera calculations.
 *
 * @param ipdMeters Inter-pupillary distance in meters (default 0.063m = 63mm).
 */
class OpenXrSession(
    var ipdMeters: Float = 0.063f
) {

    private val logTag = "OpenXrSession"

    enum class SessionState {
        IDLE,
        READY,
        RUNNING,
        PAUSED,
        STOPPED
    }

    var state: SessionState = SessionState.IDLE
        private set

    /** Instantaneous 6-DoF tracking pose of the head mounted display (HMD). */
    var headPose: Pose = Pose.IDENTITY
        private set

    /**
     * Initializes the OpenXR instance and binds to the underlying XR runtime (e.g. Monado).
     */
    fun createSession(): EngineResult<Unit> {
        EngineLogger.i(logTag, "Creating OpenXR stereoscopic session")
        state = SessionState.READY
        return EngineResult.success(Unit)
    }

    /**
     * Begins stereoscopic frame presentation loop.
     */
    fun beginSession(): EngineResult<Unit> {
        if (state != SessionState.READY && state != SessionState.PAUSED) {
            val error = EngineError.SessionInitializationFailed(IllegalStateException("OpenXR session not ready"))
            return EngineResult.failure(error)
        }
        state = SessionState.RUNNING
        EngineLogger.i(logTag, "OpenXR session begun (RUNNING)")
        return EngineResult.success(Unit)
    }

    /**
     * Pauses stereoscopic frame presentation.
     */
    fun endSession(): EngineResult<Unit> {
        state = SessionState.PAUSED
        EngineLogger.i(logTag, "OpenXR session ended (PAUSED)")
        return EngineResult.success(Unit)
    }

    /**
     * Terminates OpenXR session and releases hardware display channels.
     */
    fun destroySession() {
        EngineLogger.i(logTag, "Destroying OpenXR session")
        state = SessionState.STOPPED
        headPose = Pose.IDENTITY
    }

    /**
     * Synchronizes latest 6-DoF spatial tracking coordinates from glasses SLAM / IMU.
     */
    fun updateHeadPose(pose: Pose) {
        headPose = pose
    }

    /**
     * Calculates dual-eye metric world poses offset by inter-pupillary distance (IPD).
     *
     * @return Pair of (leftEyePose, rightEyePose) in world coordinates.
     */
    fun getStereoViews(): Pair<Pose, Pose> {
        val halfIpd = ipdMeters * 0.5f
        val rightDir = headPose.rotation.rotate(Vector3f.RIGHT).normalized()

        val leftTranslation = headPose.translation - (rightDir * halfIpd)
        val rightTranslation = headPose.translation + (rightDir * halfIpd)

        val leftEyePose = Pose(translation = leftTranslation, rotation = headPose.rotation)
        val rightEyePose = Pose(translation = rightTranslation, rotation = headPose.rotation)

        return Pair(leftEyePose, rightEyePose)
    }
}
