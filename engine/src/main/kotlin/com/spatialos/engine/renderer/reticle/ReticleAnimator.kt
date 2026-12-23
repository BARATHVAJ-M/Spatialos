package com.spatialos.engine.renderer.reticle

import com.spatialos.engine.core.math.MathUtils
import kotlin.math.sin

/**
 * Handles smooth opacity fading and breathing scale pulse animations for the placement reticle.
 */
class ReticleAnimator(private val config: ReticleConfig = ReticleConfig()) {

    var currentAlpha: Float = 0.0f
        private set

    var currentScale: Float = 1.0f
        private set

    private var pulseTimer: Float = 0.0f

    /**
     * Updates reticle animation state based on elapsed time [deltaTimeSeconds]
     * and whether a valid physical surface is currently intersected.
     */
    fun update(deltaTimeSeconds: Float, isTrackingSurface: Boolean) {
        val targetAlpha = if (isTrackingSurface) 1.0f else 0.0f
        val alphaStep = config.fadeSpeed * deltaTimeSeconds
        currentAlpha = MathUtils.clamp(
            MathUtils.lerp(currentAlpha, targetAlpha, alphaStep),
            0.0f,
            1.0f
        )

        if (isTrackingSurface) {
            pulseTimer += deltaTimeSeconds * config.pulseSpeed
            val pulse = sin(pulseTimer) * config.pulseScaleAmount
            currentScale = 1.0f + pulse
        } else {
            pulseTimer = 0.0f
            currentScale = 1.0f
        }
    }

    /**
     * Resets animation timers and immediately fades out the reticle.
     */
    fun reset() {
        currentAlpha = 0.0f
        currentScale = 1.0f
        pulseTimer = 0.0f
    }
}
