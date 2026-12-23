package com.spatialos.engine.scenegraph.animation

import com.spatialos.engine.core.math.MathUtils

/**
 * High-efficiency mathematical easing functions driving smooth, natural
 * mechanical disassembly transitions during exploded-view animations.
 */
object AnimationCurve {

    /**
     * Constant velocity linear interpolation clamped between 0.0 and 1.0.
     */
    fun linear(t: Float): Float {
        return MathUtils.clamp(t, 0.0f, 1.0f)
    }

    /**
     * Smooth S-curve acceleration and deceleration with cubic progression.
     * Ideal for heavy mechanical parts easing in and out of resting seats.
     */
    fun easeInOutCubic(t: Float): Float {
        val clamped = MathUtils.clamp(t, 0.0f, 1.0f)
        return if (clamped < 0.5f) {
            4.0f * clamped * clamped * clamped
        } else {
            val f = -2.0f * clamped + 2.0f
            1.0f - (f * f * f) / 2.0f
        }
    }

    /**
     * Slight mechanical overshoot and snap at the end of travel, mimicking
     * spring-assisted or detent-seated mechanical components.
     *
     * @param tension Overshoot amplitude (defaults to 1.70158 standard cubic overshoot).
     */
    fun overshootSpring(t: Float, tension: Float = 1.70158f): Float {
        val clamped = MathUtils.clamp(t, 0.0f, 1.0f)
        val s = clamped - 1.0f
        return s * s * ((tension + 1.0f) * s + tension) + 1.0f
    }

    /**
     * Quadratic ease-out deceleration curve.
     */
    fun easeOutQuad(t: Float): Float {
        val clamped = MathUtils.clamp(t, 0.0f, 1.0f)
        return 1.0f - (1.0f - clamped) * (1.0f - clamped)
    }

    /**
     * Quadratic ease-in acceleration curve.
     */
    fun easeInQuad(t: Float): Float {
        val clamped = MathUtils.clamp(t, 0.0f, 1.0f)
        return clamped * clamped
    }
}
