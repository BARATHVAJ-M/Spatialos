package com.spatialos.engine.core.math

import kotlin.math.sqrt

/**
 * Immutable 3D metric Euclidean vector in right-handed coordinates (+X right, +Y up, -Z forward).
 */
data class Vector3f(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
) {
    operator fun plus(other: Vector3f): Vector3f = Vector3f(x + other.x, y + other.y, z + other.z)

    operator fun minus(other: Vector3f): Vector3f = Vector3f(x - other.x, y - other.y, z - other.z)

    operator fun times(scalar: Float): Vector3f = Vector3f(x * scalar, y * scalar, z * scalar)

    operator fun div(scalar: Float): Vector3f {
        require(scalar != 0f) { "Division by zero" }
        return Vector3f(x / scalar, y / scalar, z / scalar)
    }

    operator fun unaryMinus(): Vector3f = Vector3f(-x, -y, -z)

    fun dot(other: Vector3f): Float = x * other.x + y * other.y + z * other.z

    fun cross(other: Vector3f): Vector3f = Vector3f(
        y * other.z - z * other.y,
        z * other.x - x * other.z,
        x * other.y - y * other.x
    )

    fun lengthSquared(): Float = x * x + y * y + z * z

    fun length(): Float = sqrt(lengthSquared())

    fun distanceTo(other: Vector3f): Float = (this - other).length()

    fun normalized(): Vector3f {
        val l = length()
        return if (l > MathUtils.EPSILON) this * (1.0f / l) else ZERO
    }

    fun lerp(target: Vector3f, alpha: Float): Vector3f = Vector3f(
        MathUtils.lerp(x, target.x, alpha),
        MathUtils.lerp(y, target.y, alpha),
        MathUtils.lerp(z, target.z, alpha)
    )

    fun toFloatArray(): FloatArray = floatArrayOf(x, y, z)

    companion object {
        val ZERO = Vector3f(0f, 0f, 0f)
        val ONE = Vector3f(1f, 1f, 1f)

        val FORWARD = Vector3f(0f, 0f, -1f)
        val BACK = Vector3f(0f, 0f, 1f)
        val UP = Vector3f(0f, 1f, 0f)
        val DOWN = Vector3f(0f, -1f, 0f)
        val RIGHT = Vector3f(1f, 0f, 0f)
        val LEFT = Vector3f(-1f, 0f, 0f)

        fun fromFloatArray(arr: FloatArray, offset: Int = 0): Vector3f =
            Vector3f(arr[offset], arr[offset + 1], arr[offset + 2])
    }
}
