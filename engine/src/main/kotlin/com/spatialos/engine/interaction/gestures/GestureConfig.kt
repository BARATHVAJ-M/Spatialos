package com.spatialos.engine.interaction.gestures

/**
 * Configuration parameters and sensitivity thresholds for spatial hand gesture detection.
 *
 * @param pinchDistanceRatioThreshold Ratio of thumb-to-index tip distance relative to palm length
 *   required to trigger a pinch (defaults to 0.35). Normalizing by palm length ensures invariant
 *   pinch detection regardless of hand distance from the camera.
 * @param pinchReleaseRatioThreshold Ratio required to release a pinch (defaults to 0.50).
 *   Hysteresis gap prevents gesture flutter at boundary distances.
 * @param holdDurationMs Time in milliseconds a pinch must be held before transitioning from PINCH to DRAG.
 * @param scaleSensitivity Metric scaling gain for two-handed pinch-to-zoom gestures.
 * @param rotateSensitivity Angular rotation multiplier for single-hand orbit gestures.
 * @param minTwoHandSeparation Normalized distance threshold required to distinguish two separate hands.
 */
data class GestureConfig(
    val pinchDistanceRatioThreshold: Float = 0.35f,
    val pinchReleaseRatioThreshold: Float = 0.50f,
    val holdDurationMs: Long = 200L,
    val scaleSensitivity: Float = 1.0f,
    val rotateSensitivity: Float = 1.0f,
    val minTwoHandSeparation: Float = 0.08f
)
