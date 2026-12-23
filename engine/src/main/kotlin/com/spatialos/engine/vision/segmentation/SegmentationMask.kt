package com.spatialos.engine.vision.segmentation

/**
 * Dense binary foreground/background occlusion segmentation mask.
 *
 * @param maskBytes Byte array representing alpha confidence [0, 255] per pixel.
 * @param width Mask horizontal resolution in pixels.
 * @param height Mask vertical resolution in pixels.
 * @param timestampNs Acquisition frame timestamp in nanoseconds.
 */
data class SegmentationMask(
    val maskBytes: ByteArray,
    val width: Int,
    val height: Int,
    val timestampNs: Long = 0L
) {
    /**
     * Returns true if pixel at normalized coordinates ([u], [v]) belongs to the foreground.
     */
    fun isForeground(u: Float, v: Float, threshold: Int = 128): Boolean {
        val x = (u * (width - 1)).toInt().coerceIn(0, width - 1)
        val y = (v * (height - 1)).toInt().coerceIn(0, height - 1)
        val index = y * width + x
        if (index !in maskBytes.indices) return false
        val alpha = maskBytes[index].toInt() and 0xFF
        return alpha >= threshold
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as SegmentationMask
        if (!maskBytes.contentEquals(other.maskBytes)) return false
        if (width != other.width) return false
        if (height != other.height) return false
        return timestampNs == other.timestampNs
    }

    override fun hashCode(): Int {
        var result = maskBytes.contentHashCode()
        result = 31 * result + width
        result = 31 * result + height
        result = 31 * result + timestampNs.hashCode()
        return result
    }
}
