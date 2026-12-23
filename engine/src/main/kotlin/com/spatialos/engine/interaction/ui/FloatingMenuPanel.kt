package com.spatialos.engine.interaction.ui

import com.spatialos.engine.core.math.MathUtils
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.math.Quaternionf
import com.spatialos.engine.core.math.Vector3f
import kotlin.math.acos

/**
 * Calculates world-space placement for a floating spatial UI panel using
 * a 35° angular deadzone lazy-follow filter.
 *
 * Prevents screen-locked HUD fatigue:
 * - When the user executes subtle head turns (<35° yaw or pitch), the panel remains
 *   statically anchored in world space.
 * - When the user turns past the 35° boundary, the panel glides smoothly with exponential
 *   damping to re-center 1.2 m in front of the optical camera.
 *
 * @param distanceMeters Metric distance from camera to panel (default 1.2 m).
 * @param deadzoneAngleDeg Half-angle deadzone threshold in degrees (default 35.0°).
 * @param followSpeed Exponential smoothing follow rate (default 6.0).
 */
class FloatingMenuPanel(
    val distanceMeters: Float = 1.2f,
    val deadzoneAngleDeg: Float = 35.0f,
    val followSpeed: Float = 6.0f
) {
    /** Current calculated 6-DoF world pose of the floating panel. */
    var panelPose: Pose = Pose(
        translation = Vector3f(0f, 0f, -distanceMeters),
        rotation = Quaternionf.IDENTITY
    )
        private set

    private var currentForward: Vector3f = Vector3f.FORWARD
    private var initialized: Boolean = false

    /**
     * Updates panel pose relative to [cameraPose].
     *
     * @param cameraPose Current 6-DoF camera pose in world space.
     * @param deltaTimeSec Frame delta time in seconds.
     * @return Updated world-space [Pose] of the floating panel.
     */
    fun update(cameraPose: Pose, deltaTimeSec: Float): Pose {
        val camPos = cameraPose.translation
        val camForward = cameraPose.rotation.rotate(Vector3f.FORWARD).normalized()

        if (!initialized) {
            currentForward = camForward
            val initialPos = camPos + currentForward * distanceMeters
            // Billboard orientation: facing back toward camera
            val initialRot = cameraPose.rotation
            panelPose = Pose(initialPos, initialRot)
            initialized = true
            return panelPose
        }

        // Compute angle between current panel direction and active camera gaze
        val dot = MathUtils.clamp(currentForward.dot(camForward), -1.0f, 1.0f)
        val angleRad = acos(dot)
        val angleDeg = MathUtils.toDegrees(angleRad)

        if (angleDeg > deadzoneAngleDeg) {
            // Camera has turned outside deadzone: smoothly slew toward camera forward
            val t = (deltaTimeSec * followSpeed).coerceIn(0.01f, 1.0f)
            currentForward = currentForward.lerp(camForward, t).normalized()
        }

        val targetPos = camPos + currentForward * distanceMeters
        val smoothPos = panelPose.translation.lerp(targetPos, (deltaTimeSec * followSpeed).coerceIn(0.01f, 1.0f))

        // Align panel orientation to camera rotation with smooth SLERP
        val smoothRot = panelPose.rotation.slerp(cameraPose.rotation, (deltaTimeSec * followSpeed).coerceIn(0.01f, 1.0f))

        panelPose = Pose(smoothPos, smoothRot)
        return panelPose
    }

    /**
     * Resets panel alignment to directly re-center in front of the camera.
     */
    fun recenter(cameraPose: Pose) {
        val camForward = cameraPose.rotation.rotate(Vector3f.FORWARD).normalized()
        currentForward = camForward
        val targetPos = cameraPose.translation + camForward * distanceMeters
        panelPose = Pose(targetPos, cameraPose.rotation)
    }

    /**
     * Resets internal tracking filter.
     */
    fun reset() {
        initialized = false
        currentForward = Vector3f.FORWARD
        panelPose = Pose(Vector3f(0f, 0f, -distanceMeters), Quaternionf.IDENTITY)
    }
}
