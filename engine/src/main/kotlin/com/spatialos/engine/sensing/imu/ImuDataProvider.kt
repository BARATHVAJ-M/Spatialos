package com.spatialos.engine.sensing.imu

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.diagnostics.logging.EngineLogger
import java.util.concurrent.atomic.AtomicReference

/**
 * Samples device hardware accelerometer and gyroscope at high frequency (up to 200 Hz).
 * Maintains a fused gravity direction vector for orientation anchoring and smart glasses support.
 */
class ImuDataProvider(private val context: Context) : SensorEventListener {

    private val logTag = "ImuDataProvider"
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val latestReading = AtomicReference<ImuReading?>(null)
    private val gravityVector = AtomicReference(Vector3f(0f, 9.81f, 0f))

    @Volatile
    private var lastAccel = Vector3f()

    @Volatile
    private var lastGyro = Vector3f()

    @Volatile
    private var isRunning = false

    private val gravityAlpha = 0.8f

    /**
     * Starts listening to hardware accelerometer and gyroscope at [sampleRateHz].
     */
    fun start(sampleRateHz: Int = 200): EngineResult<Unit> {
        val sm = sensorManager ?: return EngineResult.failure(
            EngineError.SessionInitializationFailed(IllegalStateException("SensorManager unavailable on this device"))
        )

        if (isRunning) return EngineResult.success(Unit)

        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

        val samplingPeriodUs = (1_000_000 / sampleRateHz).coerceAtLeast(1000)

        val accelRegistered = accel != null && sm.registerListener(this, accel, samplingPeriodUs)
        val gyroRegistered = gyro != null && sm.registerListener(this, gyro, samplingPeriodUs)

        return if (accelRegistered || gyroRegistered) {
            isRunning = true
            EngineLogger.i(logTag, "IMU sensors registered successfully (accel=$accelRegistered, gyro=$gyroRegistered)")
            EngineResult.success(Unit)
        } else {
            EngineLogger.e(logTag, "Failed to register IMU sensor listeners")
            EngineResult.failure(
                EngineError.SessionInitializationFailed(IllegalStateException("Failed to register IMU sensor listeners"))
            )
        }
    }

    /**
     * Stops sampling IMU sensors.
     */
    fun stop() {
        if (!isRunning) return
        EngineLogger.i(logTag, "Stopping IMU sensor listeners")
        sensorManager?.unregisterListener(this)
        isRunning = false
    }

    /**
     * Retrieves the latest calibrated IMU sample.
     */
    fun getLatestReading(): ImuReading? = latestReading.get()

    /**
     * Retrieves the latest normalized gravity direction vector in device coordinates.
     */
    fun getGravityVector(): Vector3f = gravityVector.get().normalized()

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return

        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]
                lastAccel = Vector3f(ax, ay, az)

                // Low-pass filter to isolate gravity
                val currentGrav = gravityVector.get()
                val gx = gravityAlpha * currentGrav.x + (1.0f - gravityAlpha) * ax
                val gy = gravityAlpha * currentGrav.y + (1.0f - gravityAlpha) * ay
                val gz = gravityAlpha * currentGrav.z + (1.0f - gravityAlpha) * az
                gravityVector.set(Vector3f(gx, gy, gz))

                latestReading.set(
                    ImuReading(
                        acceleration = lastAccel,
                        angularVelocity = lastGyro,
                        timestampNs = event.timestamp,
                        accuracy = event.accuracy
                    )
                )
            }
            Sensor.TYPE_GYROSCOPE -> {
                val rx = event.values[0]
                val ry = event.values[1]
                val rz = event.values[2]
                lastGyro = Vector3f(rx, ry, rz)

                latestReading.set(
                    ImuReading(
                        acceleration = lastAccel,
                        angularVelocity = lastGyro,
                        timestampNs = event.timestamp,
                        accuracy = event.accuracy
                    )
                )
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No-op
    }
}
