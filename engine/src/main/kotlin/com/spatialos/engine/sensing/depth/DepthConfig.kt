package com.spatialos.engine.sensing.depth

/**
 * Operating mode for the depth sensor subsystem.
 */
enum class DepthMode {
    DISABLED,
    RAW,
    SMOOTHED
}

/**
 * Configuration parameters for real-time depth buffer ingestion.
 */
data class DepthConfig(
    val mode: DepthMode = DepthMode.RAW,
    val maxRangeMeters: Float = 5.0f,
    val minConfidenceThreshold: Int = 30
)
