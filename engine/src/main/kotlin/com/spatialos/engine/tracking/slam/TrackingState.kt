package com.spatialos.engine.tracking.slam

import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.types.TrackingQuality

/**
 * Complete instantaneous snapshot of the 6-DoF SLAM system for a single frame,
 * containing both measured optical camera pose and forward-predicted pose.
 *
 * @param cameraPose Measured raw optical camera 6-DoF pose from ARCore VIO.
 * @param predictedCameraPose Latency-compensated predicted camera pose (~30 ms horizon) for rendering.
 * @param quality Instantaneous SLAM tracking confidence level.
 * @param timestampNs Hardware sensor capture timestamp in nanoseconds.
 * @param ambientIntensity Estimated pixel intensity of ambient scene illumination.
 * @param lightColorCorrection Normalized RGBA color correction filter coefficients.
 */
data class TrackingState(
    val cameraPose: Pose = Pose.IDENTITY,
    val predictedCameraPose: Pose = cameraPose,
    val quality: TrackingQuality = TrackingQuality.NONE,
    val timestampNs: Long = 0L,
    val ambientIntensity: Float = 1.0f,
    val lightColorCorrection: FloatArray? = null
) {
    val isTracking: Boolean
        get() = quality == TrackingQuality.NORMAL

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as TrackingState

        if (cameraPose != other.cameraPose) return false
        if (predictedCameraPose != other.predictedCameraPose) return false
        if (quality != other.quality) return false
        if (timestampNs != other.timestampNs) return false
        if (ambientIntensity != other.ambientIntensity) return false
        if (lightColorCorrection != null) {
            if (other.lightColorCorrection == null) return false
            if (!lightColorCorrection.contentEquals(other.lightColorCorrection)) return false
        } else if (other.lightColorCorrection != null) return false

        return true
    }

    override fun hashCode(): Int {
        var result = cameraPose.hashCode()
        result = 31 * result + predictedCameraPose.hashCode()
        result = 31 * result + quality.hashCode()
        result = 31 * result + timestampNs.hashCode()
        result = 31 * result + ambientIntensity.hashCode()
        result = 31 * result + (lightColorCorrection?.contentHashCode() ?: 0)
        return result
    }
}
