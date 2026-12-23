package com.spatialos.engine.vision.depth_ml

/**
 * Encapsulates dense monocular depth estimation inference output.
 *
 * @param depthMap Normalized or metric per-pixel depth values in meters [0.0, maxDepthMeters].
 * @param width Horizontal resolution of the depth map grid.
 * @param height Vertical resolution of the depth map grid.
 * @param minDepthMeters Near clip distance in meters.
 * @param maxDepthMeters Far clip distance in meters.
 * @param timestampNs Acquisition timestamp in nanoseconds.
 */
data class DepthEstimationResult(
    val depthMap: FloatArray,
    val width: Int,
    val height: Int,
    val minDepthMeters: Float = 0.1f,
    val maxDepthMeters: Float = 8.0f,
    val timestampNs: Long = 0L
) {
    /**
     * Retrieves the metric depth at normalized grid coordinates ([u], [v]) in [0.0, 1.0].
     */
    fun getDepthAt(u: Float, v: Float): Float {
        val x = (u * (width - 1)).toInt().coerceIn(0, width - 1)
        val y = (v * (height - 1)).toInt().coerceIn(0, height - 1)
        val index = y * width + x
        return if (index in depthMap.indices) depthMap[index] else 0.0f
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as DepthEstimationResult
        if (!depthMap.contentEquals(other.depthMap)) return false
        if (width != other.width) return false
        if (height != other.height) return false
        if (minDepthMeters != other.minDepthMeters) return false
        if (maxDepthMeters != other.maxDepthMeters) return false
        return timestampNs == other.timestampNs
    }

    override fun hashCode(): Int {
        var result = depthMap.contentHashCode()
        result = 31 * result + width
        result = 31 * result + height
        result = 31 * result + minDepthMeters.hashCode()
        result = 31 * result + maxDepthMeters.hashCode()
        result = 31 * result + timestampNs.hashCode()
        return result
    }
}
