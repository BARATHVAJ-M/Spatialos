package com.spatialos.engine.sensing.camera

/**
 * Immutable container for frame timing and hardware camera sensor exposure metadata.
 */
data class FrameMetadata(
    val timestampNs: Long,
    val displayRotationDegrees: Int = 0,
    val exposureDurationNs: Long = 0L,
    val sensorSensitivityIso: Int = 0,
    val lensAperture: Float = 0f
)
