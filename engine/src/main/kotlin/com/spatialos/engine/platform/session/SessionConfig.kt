package com.spatialos.engine.platform.session

import com.google.ar.core.Config

/**
 * Immutable configuration settings applied to the native ARCore Session.
 *
 * Note on [focusMode]: [Config.FocusMode.FIXED] is strongly recommended as the default for
 * 6-DoF VIO SLAM stability. Continuous autofocus causes lens focal changes that alter optical
 * intrinsics, inducing anchor jitter. Use [Config.FocusMode.AUTO] only when macro scanning
 * or explicit close-up document detection is required.
 */
data class SessionConfig(
    val planeFindingMode: Config.PlaneFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL,
    val depthMode: Config.DepthMode = Config.DepthMode.AUTOMATIC,
    val lightEstimationMode: Config.LightEstimationMode = Config.LightEstimationMode.ENVIRONMENTAL_HDR,
    val focusMode: Config.FocusMode = Config.FocusMode.FIXED,
    val updateMode: Config.UpdateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
) {
    /**
     * Applies these configuration properties to an ARCore [Config] instance.
     */
    fun applyTo(config: Config) {
        config.planeFindingMode = planeFindingMode
        config.depthMode = depthMode
        config.lightEstimationMode = lightEstimationMode
        config.focusMode = focusMode
        config.updateMode = updateMode
    }
}
