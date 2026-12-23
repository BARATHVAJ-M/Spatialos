package com.spatialos.engine.diagnostics.metrics

/**
 * Circular rolling-buffer statistical sampler calculating moving averages for FPS and frame latency.
 */
class PerformanceSampler(private val windowSize: Int = 60) {

    private val samples = LongArray(windowSize)
    private var index = 0
    private var count = 0
    private var sumNs = 0L

    /**
     * Records a single frame duration in nanoseconds.
     */
    @Synchronized
    fun recordFrame(durationNs: Long) {
        if (count == windowSize) {
            sumNs -= samples[index]
        } else {
            count++
        }

        samples[index] = durationNs
        sumNs += durationNs
        index = (index + 1) % windowSize
    }

    /**
     * Returns the moving average frame duration in milliseconds.
     */
    @Synchronized
    fun getAverageFrameTimeMs(): Float {
        if (count == 0) return 0f
        val avgNs = sumNs.toDouble() / count
        return (avgNs / 1_000_000.0).toFloat()
    }

    /**
     * Returns the smoothed instantaneous Frames Per Second (FPS).
     */
    @Synchronized
    fun getAverageFps(): Float {
        val avgMs = getAverageFrameTimeMs()
        return if (avgMs > 0.001f) (1000.0f / avgMs) else 0f
    }

    /**
     * Resets all history and samples.
     */
    @Synchronized
    fun reset() {
        index = 0
        count = 0
        sumNs = 0L
        for (i in samples.indices) {
            samples[i] = 0L
        }
    }
}
