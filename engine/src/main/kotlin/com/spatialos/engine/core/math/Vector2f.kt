package com.spatialos.engine.core.math

import kotlin.math.sqrt

/**
 * Immutable 2D vector for screen pixel coordinates and UV mapping.
 */
data class Vector2f(
    val x: Float = 0f,
    val y: Float = 0f
) {
    operator fun plus(other: Vector2f): Vector2f = Vector2f(x + other.x, y + other.y)

    operator fun minus(other: Vector2f): Vector2f = Vector2f(x - other.x, y - other.y)

    operator fun times(scalar: Float): Vector2f = Vector2f(x * scalar, y * scalar)

    operator fun div(scalar: Float): Vector2f {
        require(scalar != 0f) { "Division by zero" }
        return Vector2f(x / scalar, y / scalar)
    }

    operator fun unaryMinus(): Vector2f = Vector2f(-x, -y)

    fun dot(other: Vector2f): Float = x * other.x + y * other.y

    fun lengthSquared(): Float = x * x + y * y

    fun length(): Float = sqrt(lengthSquared())

    fun distanceTo(other: Vector2f): Float = (this - other).length()

    fun normalized(): Vector2f {
        val l = length()
        return if (l > MathUtils.EPSILON) this * (1.0f / l) else ZERO
    }

    fun lerp(target: Vector2f, alpha: Float): Vector2f =
        Vector2f(MathUtils.lerp(x, target.x, alpha), MathUtils.lerp(y, target.y, alpha))

    companion object {
        val ZERO = Vector2f(0f, 0f)
        val ONE = Vector2f(1f, 1f)
    }
}
