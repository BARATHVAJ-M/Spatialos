package com.spatialos.engine.core.math

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Unit quaternion representing spatial 3D rotation without gimbal lock.
 */
data class Quaternionf(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val w: Float = 1f
) {
    operator fun times(other: Quaternionf): Quaternionf {
        return Quaternionf(
            w * other.x + x * other.w + y * other.z - z * other.y,
            w * other.y - x * other.z + y * other.w + z * other.x,
            w * other.z + x * other.y - y * other.x + z * other.w,
            w * other.w - x * other.x - y * other.y - z * other.z
        )
    }

    fun rotate(v: Vector3f): Vector3f {
        val qv = Vector3f(x, y, z)
        val uv = qv.cross(v)
        val uuv = qv.cross(uv)
        return v + (uv * (2.0f * w)) + (uuv * 2.0f)
    }

    fun lengthSquared(): Float = x * x + y * y + z * z + w * w

    fun length(): Float = sqrt(lengthSquared())

    fun normalized(): Quaternionf {
        val l = length()
        return if (l > MathUtils.EPSILON) {
            val inv = 1.0f / l
            Quaternionf(x * inv, y * inv, z * inv, w * inv)
        } else {
            IDENTITY
        }
    }

    fun inverted(): Quaternionf {
        val lSq = lengthSquared()
        return if (lSq > MathUtils.EPSILON) {
            val inv = 1.0f / lSq
            Quaternionf(-x * inv, -y * inv, -z * inv, w * inv)
        } else {
            IDENTITY
        }
    }

    fun dot(other: Quaternionf): Float = x * other.x + y * other.y + z * other.z + w * other.w

    /**
     * Spherical Linear Interpolation (SLERP) between this quaternion and [target].
     * Always takes the shortest arc.
     */
    fun slerp(target: Quaternionf, t: Float): Quaternionf {
        var cosOmega = dot(target)
        var targetSign = 1.0f

        cosOmega = MathUtils.clamp(cosOmega, -1.0f, 1.0f)
        if (cosOmega < 0.0f) {
            cosOmega = -cosOmega
            targetSign = -1.0f
        }

        val k0: Float
        val k1: Float

        if (cosOmega > 0.9995f) {
            // Very close: use linear interpolation to avoid division by zero
            k0 = 1.0f - t
            k1 = t * targetSign
        } else {
            val sinOmega = sqrt(kotlin.math.max(0.0f, 1.0f - cosOmega * cosOmega))
            val omega = atan2(sinOmega, cosOmega)
            val invSinOmega = 1.0f / sinOmega

            k0 = sin((1.0f - t) * omega) * invSinOmega
            k1 = sin(t * omega) * invSinOmega * targetSign
        }

        return Quaternionf(
            x * k0 + target.x * k1,
            y * k0 + target.y * k1,
            z * k0 + target.z * k1,
            w * k0 + target.w * k1
        ).normalized()
    }

    /**
     * Converts rotation to Euler angles in degrees: Vector3f(yaw, pitch, roll).
     */
    fun toEulerAngles(): Vector3f {
        // Roll (x-axis rotation)
        val sinrCosp = 2.0f * (w * x + y * z)
        val cosrCosp = 1.0f - 2.0f * (x * x + y * y)
        val roll = atan2(sinrCosp, cosrCosp)

        // Pitch (y-axis rotation)
        val sinp = 2.0f * (w * y - z * x)
        val pitch = if (kotlin.math.abs(sinp) >= 1.0f) {
            if (sinp > 0) MathUtils.HALF_PI else -MathUtils.HALF_PI
        } else {
            asin(sinp)
        }

        // Yaw (z-axis rotation)
        val sinyCosp = 2.0f * (w * z + x * y)
        val cosyCosp = 1.0f - 2.0f * (y * y + z * z)
        val yaw = atan2(sinyCosp, cosyCosp)

        return Vector3f(
            MathUtils.toDegrees(yaw),
            MathUtils.toDegrees(pitch),
            MathUtils.toDegrees(roll)
        )
    }

    companion object {
        val IDENTITY = Quaternionf(0f, 0f, 0f, 1f)

        fun fromAxisAngle(axis: Vector3f, angleRad: Float): Quaternionf {
            val normAxis = axis.normalized()
            val halfAngle = angleRad * 0.5f
            val s = sin(halfAngle)
            return Quaternionf(
                normAxis.x * s,
                normAxis.y * s,
                normAxis.z * s,
                cos(halfAngle)
            )
        }

        fun fromEuler(yawDeg: Float, pitchDeg: Float, rollDeg: Float): Quaternionf {
            val y = MathUtils.toRadians(yawDeg) * 0.5f
            val p = MathUtils.toRadians(pitchDeg) * 0.5f
            val r = MathUtils.toRadians(rollDeg) * 0.5f

            val cy = cos(y)
            val sy = sin(y)
            val cp = cos(p)
            val sp = sin(p)
            val cr = cos(r)
            val sr = sin(r)

            return Quaternionf(
                sr * cp * cy - cr * sp * sy,
                cr * sp * cy + sr * cp * sy,
                cr * cp * sy - sr * sp * cy,
                cr * cp * cy + sr * sp * sy
            ).normalized()
        }
    }
}
