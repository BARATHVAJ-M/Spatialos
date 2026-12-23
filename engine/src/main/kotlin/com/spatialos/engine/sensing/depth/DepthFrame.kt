package com.spatialos.engine.sensing.depth

import java.nio.ByteBuffer
import java.nio.ShortBuffer

/**
 * Encapsulates a 16-bit millimeter depth buffer and optional 8-bit confidence buffer.
 */
data class DepthFrame(
    val depthBuffer: ShortBuffer,
    val confidenceBuffer: ByteBuffer?,
    val width: Int,
    val height: Int,
    val timestampNs: Long
) {
    /**
     * Retrieves the metric depth at ([x], [y]) in millimeters.
     * Returns 0 if coordinates are out of bounds.
     */
    fun getMillimeters(x: Int, y: Int): Int {
        if (x !in 0 until width || y !in 0 until height) return 0
        val index = y * width + x
        return if (index < depthBuffer.capacity()) {
            depthBuffer.get(index).toInt() and 0xFFFF
        } else {
            0
        }
    }

    /**
     * Retrieves the depth at ([x], [y]) in meters.
     */
    fun getMeters(x: Int, y: Int): Float = getMillimeters(x, y) * 0.001f

    /**
     * Retrieves the confidence value (0..255) at ([x], [y]).
     * Defaults to 255 if confidence buffer is not present.
     */
    fun getConfidence(x: Int, y: Int): Int {
        val conf = confidenceBuffer ?: return 255
        if (x !in 0 until width || y !in 0 until height) return 0
        val index = y * width + x
        return if (index < conf.capacity()) {
            conf.get(index).toInt() and 0xFF
        } else {
            0
        }
    }
}
