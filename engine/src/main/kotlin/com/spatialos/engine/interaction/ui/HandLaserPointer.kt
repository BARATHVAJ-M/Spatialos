package com.spatialos.engine.interaction.ui

import com.spatialos.engine.core.math.MathUtils
import com.spatialos.engine.core.math.Vector2f
import com.spatialos.engine.vision.hands.HandLandmarkResult

/**
 * Encapsulates the CardboardXR-style straight-line hand laser beam math,
 * tracking the 2D/3D pointer origin from hand landmarks, smoothing with
 * exponential damping, and projecting toward interactive spatial UI targets or world planes.
 */
class HandLaserPointer {

    /** Current smoothed screen-space origin of the laser beam (hand pinch center). */
    var origin: Vector2f = Vector2f.ZERO
        private set

    /** Current target screen-space coordinate (menu item center or reticle aim point). */
    var target: Vector2f = Vector2f.ZERO
        private set

    /** Whether an active human hand is currently detected in the camera view. */
    var isHandActive: Boolean = false
        private set

    /** Whether the laser ray is currently hovering over an interactive spatial UI element. */
    var isHovering: Boolean = false

    /** Whether an active air-pinch gesture is in progress. */
    var isPinching: Boolean = false

    /** Animation progress for air-pinch pulse effect (0.0 = resting, 1.0 = fully contracted). */
    var pinchPulseProgress: Float = 0f
        private set

    private var targetPulseProgress: Float = 0f

    /**
     * Updates laser pointer coordinates given hand tracking landmarks and screen dimensions.
     *
     * @param hand Optional active primary hand landmark result.
     * @param viewportWidth Screen width in pixels.
     * @param viewportHeight Screen height in pixels.
     * @param deltaTimeSec Frame delta time in seconds.
     * @param aimTarget Optional explicit target point (e.g. center screen or hovered element).
     */
    fun update(
        hand: HandLandmarkResult?,
        viewportWidth: Int,
        viewportHeight: Int,
        deltaTimeSec: Float,
        aimTarget: Vector2f? = null
    ) {
        val w = viewportWidth.toFloat().coerceAtLeast(1f)
        val h = viewportHeight.toFloat().coerceAtLeast(1f)
        val centerScreen = Vector2f(w * 0.5f, h * 0.5f)

        if (hand != null && hand.confidence >= 0.4f) {
            isHandActive = true
            // Midpoint between thumb tip (4) and index tip (8)
            val thumb = hand.getThumbTip()
            val index = hand.getIndexTip()
            val rawX = (thumb.x + index.x) * 0.5f * w
            val rawY = (thumb.y + index.y) * 0.5f * h
            val rawOrigin = Vector2f(rawX, rawY)

            // Smooth origin with exponential damping (15.0f for snappy yet jitter-free tracking)
            val smoothFactor = (deltaTimeSec * 15.0f).coerceIn(0.01f, 1.0f)
            origin = if (origin == Vector2f.ZERO) rawOrigin else origin.lerp(rawOrigin, smoothFactor)
        } else {
            isHandActive = false
            // Fallback when hands are not in view: origin smoothly docks to bottom center
            val fallbackOrigin = Vector2f(w * 0.5f, h * 0.88f)
            val smoothFactor = (deltaTimeSec * 8.0f).coerceIn(0.01f, 1.0f)
            origin = if (origin == Vector2f.ZERO) fallbackOrigin else origin.lerp(fallbackOrigin, smoothFactor)
        }

        val rawTarget = aimTarget ?: centerScreen
        val targetSmoothFactor = (deltaTimeSec * 20.0f).coerceIn(0.01f, 1.0f)
        target = if (target == Vector2f.ZERO) rawTarget else target.lerp(rawTarget, targetSmoothFactor)

        // Advance pinch pulse animation
        if (isPinching) {
            targetPulseProgress = 1.0f
        } else {
            targetPulseProgress = 0.0f
        }
        pinchPulseProgress = MathUtils.lerp(pinchPulseProgress, targetPulseProgress, (deltaTimeSec * 18f).coerceIn(0.05f, 1f))
    }

    /**
     * Triggers a discrete pinch impulse for click animation.
     */
    fun triggerPinchPulse() {
        pinchPulseProgress = 1.0f
    }

    /**
     * Resets the pointer state.
     */
    fun reset() {
        origin = Vector2f.ZERO
        target = Vector2f.ZERO
        isHandActive = false
        isHovering = false
        isPinching = false
        pinchPulseProgress = 0f
    }
}
