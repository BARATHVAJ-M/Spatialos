package com.spatialos.engine.sensing.imu

import com.spatialos.engine.core.math.Vector3f

/**
 * Calibrated linear accelerometer and angular gyroscope reading from device hardware sensors.
 */
data class ImuReading(
    val acceleration: Vector3f,
    val angularVelocity: Vector3f,
    val timestampNs: Long,
    val accuracy: Int
)
