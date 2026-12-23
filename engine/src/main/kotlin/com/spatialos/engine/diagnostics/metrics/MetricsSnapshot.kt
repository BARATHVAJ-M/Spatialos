package com.spatialos.engine.diagnostics.metrics

import com.spatialos.engine.core.types.TrackingQuality

/**
 * Immutable snapshot of real-time telemetry and performance statistics.
 */
data class MetricsSnapshot(
    val fps: Float = 0f,
    val frameTimeMs: Float = 0f,
    val trackingQuality: TrackingQuality = TrackingQuality.NONE,
    val activePlaneCount: Int = 0,
    val activeAnchorCount: Int = 0,
    val handTrackingConfidence: Float = 0f
)
