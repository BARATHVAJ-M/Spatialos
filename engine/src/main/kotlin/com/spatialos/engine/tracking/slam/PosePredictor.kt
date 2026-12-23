package com.spatialos.engine.tracking.slam

import com.spatialos.engine.core.math.MathUtils
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.math.Quaternionf
import com.spatialos.engine.core.math.Vector3f
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 6-DoF predictive extrapolation filter for Visual-Inertial Odometry camera poses.
 *
 * Estimates instantaneous linear and angular velocities using finite-difference differentiation
 * with low-pass filtering, and projects the camera pose forward along its current motion trajectory
 * (nominal 30 ms horizon).
 *
 * Cancels perceived display and rendering pipeline latency on mobile GPUs (e.g., Mali-G57),
 * preventing virtual AR objects from lagging or visually swimming relative to the real environment.
 *
 * @param defaultPredictionHorizonMs Default forward extrapolation duration in milliseconds.
 * @param maxLinearSpeedMps Maximum plausible translation speed before clamping (meters/second).
 * @param maxAngularSpeedRps Maximum plausible rotational velocity before clamping (radians/second).
 * @param velocitySmoothingAlpha Exponential moving average factor (0.0 = no update, 1.0 = raw diff).
 */
class PosePredictor(
    val defaultPredictionHorizonMs: Float = 30.0f,
    val maxLinearSpeedMps: Float = 4.0f,
    val maxAngularSpeedRps: Float = 8.0f,
    val velocitySmoothingAlpha: Float = 0.7f
) {
    private var lastPose: Pose? = null
    private var lastTimestampNs: Long = 0L

    /** Instantaneous smoothed linear velocity vector in world coordinates (m/s). */
    var linearVelocity: Vector3f = Vector3f.ZERO
        private set

    /** Instantaneous smoothed angular velocity vector in world coordinates (rad/s). */
    var angularVelocity: Vector3f = Vector3f.ZERO
        private set

    /**
     * Updates motion dynamics with the latest measured [measuredPose] at [timestampNs],
     * and returns the predicted future pose extrapolated by [horizonMs].
     */
    fun updateAndPredict(
        measuredPose: Pose,
        timestampNs: Long,
        horizonMs: Float = defaultPredictionHorizonMs
    ): Pose {
        val prevPose = lastPose
        val prevTimestamp = lastTimestampNs

        lastPose = measuredPose
        lastTimestampNs = timestampNs

        if (prevPose == null || prevTimestamp <= 0L || timestampNs <= prevTimestamp) {
            return measuredPose
        }

        val deltaSec = ((timestampNs - prevTimestamp) / 1_000_000_000.0f).coerceIn(0.001f, 0.1f)

        // 1. Estimate Linear Velocity (m/s)
        val rawLinearVel = (measuredPose.translation - prevPose.translation) / deltaSec
        val rawLinearSpeed = rawLinearVel.length()
        val clampedLinearVel = if (rawLinearSpeed > maxLinearSpeedMps && rawLinearSpeed > MathUtils.EPSILON) {
            rawLinearVel * (maxLinearSpeedMps / rawLinearSpeed)
        } else {
            rawLinearVel
        }

        linearVelocity = linearVelocity * (1.0f - velocitySmoothingAlpha) +
            clampedLinearVel * velocitySmoothingAlpha

        // 2. Estimate Angular Velocity via Shortest-Arc Quaternion Delta
        val qPrevInv = prevPose.rotation.inverted()
        var deltaQ = measuredPose.rotation * qPrevInv

        // Enforce shortest geodesic arc
        if (deltaQ.w < 0.0f) {
            deltaQ = Quaternionf(-deltaQ.x, -deltaQ.y, -deltaQ.z, -deltaQ.w)
        }

        val clampedW = MathUtils.clamp(deltaQ.w, -1.0f, 1.0f)
        val theta = 2.0f * acos(clampedW)

        val rawAngularVel = if (theta > 1e-4f) {
            val sinHalfTheta = sqrt(max(0.0f, 1.0f - clampedW * clampedW))
            if (sinHalfTheta > 1e-5f) {
                val axis = Vector3f(deltaQ.x, deltaQ.y, deltaQ.z) / sinHalfTheta
                axis * (theta / deltaSec)
            } else {
                Vector3f.ZERO
            }
        } else {
            Vector3f.ZERO
        }

        val rawAngularSpeed = rawAngularVel.length()
        val clampedAngularVel = if (rawAngularSpeed > maxAngularSpeedRps && rawAngularSpeed > MathUtils.EPSILON) {
            rawAngularVel * (maxAngularSpeedRps / rawAngularSpeed)
        } else {
            rawAngularVel
        }

        angularVelocity = angularVelocity * (1.0f - velocitySmoothingAlpha) +
            clampedAngularVel * velocitySmoothingAlpha

        // 3. Extrapolate Pose Forward along Trajectory
        val predHorizonSec = (horizonMs / 1000.0f).coerceIn(0.0f, 0.06f)
        if (predHorizonSec <= MathUtils.EPSILON) {
            return measuredPose
        }

        // Predicted translation
        val predTranslation = measuredPose.translation + linearVelocity * predHorizonSec

        // Predicted orientation
        val angSpeed = angularVelocity.length()
        val predRotation = if (angSpeed > 1e-4f) {
            val predAngle = angSpeed * predHorizonSec
            val rotAxis = angularVelocity / angSpeed
            val deltaRot = Quaternionf.fromAxisAngle(rotAxis, predAngle)
            (deltaRot * measuredPose.rotation).normalized()
        } else {
            measuredPose.rotation
        }

        return Pose(predTranslation, predRotation)
    }

    /**
     * Resets velocity history on tracking loss or camera pause.
     */
    fun reset() {
        lastPose = null
        lastTimestampNs = 0L
        linearVelocity = Vector3f.ZERO
        angularVelocity = Vector3f.ZERO
    }
}
