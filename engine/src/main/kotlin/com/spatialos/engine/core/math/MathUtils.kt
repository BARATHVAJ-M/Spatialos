package com.spatialos.engine.core.math

/**
 * High-performance mathematical constants and scalar utilities.
 */
object MathUtils {
    const val PI: Float = 3.141592653589793f
    const val TWO_PI: Float = 2.0f * PI
    const val HALF_PI: Float = 0.5f * PI

    const val DEG_TO_RAD: Float = PI / 180.0f
    const val RAD_TO_DEG: Float = 180.0f / PI

    const val EPSILON: Float = 1e-6f

    fun clamp(value: Float, min: Float, max: Float): Float {
        return when {
            value < min -> min
            value > max -> max
            else -> value
        }
    }

    fun lerp(start: Float, stop: Float, amount: Float): Float {
        return start + (stop - start) * amount
    }

    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = clamp((x - edge0) / (edge1 - edge0), 0.0f, 1.0f)
        return t * t * (3.0f - 2.0f * t)
    }

    fun toRadians(degrees: Float): Float = degrees * DEG_TO_RAD

    fun toDegrees(radians: Float): Float = radians * RAD_TO_DEG

    fun equalsEpsilon(a: Float, b: Float, epsilon: Float = EPSILON): Boolean {
        return kotlin.math.abs(a - b) <= epsilon
    }
}
