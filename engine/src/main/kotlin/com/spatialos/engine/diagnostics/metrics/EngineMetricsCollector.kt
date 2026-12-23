package com.spatialos.engine.diagnostics.metrics

import com.spatialos.engine.core.types.TrackingQuality

/**
 * Aggregates live operational telemetry from tracking, rendering, and vision subsystems.
 */
class EngineMetricsCollector(
    private val sampler: PerformanceSampler = PerformanceSampler(60)
) {
    @Volatile
    private var trackingQuality: TrackingQuality = TrackingQuality.NONE

    @Volatile
    private var activePlaneCount: Int = 0

    @Volatile
    private var activeAnchorCount: Int = 0

    @Volatile
    private var handConfidence: Float = 0f

    /**
     * Records a completed frame execution duration in nanoseconds.
     */
    fun onFrameRendered(durationNs: Long) {
        sampler.recordFrame(durationNs)
    }

    /**
     * Updates current spatial tracking metrics.
     */
    fun updateTracking(quality: TrackingQuality, planeCount: Int, anchorCount: Int) {
        this.trackingQuality = quality
        this.activePlaneCount = planeCount
        this.activeAnchorCount = anchorCount
    }

    /**
     * Updates vision hand tracking confidence.
     */
    fun updateHandConfidence(confidence: Float) {
        this.handConfidence = confidence
    }

    /**
     * Takes an immutable snapshot of current engine metrics.
     */
    fun takeSnapshot(): MetricsSnapshot {
        return MetricsSnapshot(
            fps = sampler.getAverageFps(),
            frameTimeMs = sampler.getAverageFrameTimeMs(),
            trackingQuality = trackingQuality,
            activePlaneCount = activePlaneCount,
            activeAnchorCount = activeAnchorCount,
            handTrackingConfidence = handConfidence
        )
    }

    fun reset() {
        sampler.reset()
        trackingQuality = TrackingQuality.NONE
        activePlaneCount = 0
        activeAnchorCount = 0
        handConfidence = 0f
    }
}
