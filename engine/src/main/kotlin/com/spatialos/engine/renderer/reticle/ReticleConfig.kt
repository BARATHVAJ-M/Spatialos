package com.spatialos.engine.renderer.reticle

/**
 * Geometric and visual styling parameters for the interactive surface placement reticle.
 */
data class ReticleConfig(
    val outerRadiusMeters: Float = 0.15f,
    val innerRadiusMeters: Float = 0.03f,
    val ringSegments: Int = 36,
    val colorRgba: FloatArray = floatArrayOf(0.0f, 0.8f, 1.0f, 0.85f),
    val fadeSpeed: Float = 6.0f,
    val pulseSpeed: Float = 3.0f,
    val pulseScaleAmount: Float = 0.04f
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as ReticleConfig

        if (outerRadiusMeters != other.outerRadiusMeters) return false
        if (innerRadiusMeters != other.innerRadiusMeters) return false
        if (ringSegments != other.ringSegments) return false
        if (!colorRgba.contentEquals(other.colorRgba)) return false
        if (fadeSpeed != other.fadeSpeed) return false
        if (pulseSpeed != other.pulseSpeed) return false
        if (pulseScaleAmount != other.pulseScaleAmount) return false

        return true
    }

    override fun hashCode(): Int {
        var result = outerRadiusMeters.hashCode()
        result = 31 * result + innerRadiusMeters.hashCode()
        result = 31 * result + ringSegments
        result = 31 * result + colorRgba.contentHashCode()
        result = 31 * result + fadeSpeed.hashCode()
        result = 31 * result + pulseSpeed.hashCode()
        result = 31 * result + pulseScaleAmount.hashCode()
        return result
    }
}
