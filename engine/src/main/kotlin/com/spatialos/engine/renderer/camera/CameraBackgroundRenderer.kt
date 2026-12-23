package com.spatialos.engine.renderer.camera

import android.opengl.GLES11Ext
import android.opengl.GLES20
import com.spatialos.engine.core.math.Matrix4f
import com.spatialos.engine.core.math.Vector2f
import com.spatialos.engine.diagnostics.logging.EngineLogger
import kotlin.math.abs

/**
 * Manages the external OpenGL OES texture for ARCore camera video streaming
 * and calculates display transform widening to ensure the real-world camera feed
 * is projected accurately onto the display without stretching or optical distortion.
 */
class CameraBackgroundRenderer {

    private val logTag = "CameraBackgroundRenderer"

    /** Hardware OpenGL OES texture ID allocated for camera streaming. */
    var textureId: Int = 0
        private set

    /** Whether the OpenGL texture resource has been allocated. */
    val isTextureAllocated: Boolean
        get() = textureId != 0

    /** Scratch buffer for computing the widened display matrix. */
    private val widenedMatrix = Matrix4f()

    /**
     * Allocates the hardware [GLES11Ext.GL_TEXTURE_EXTERNAL_OES] texture on the active EGL context.
     * Returns the allocated texture ID.
     */
    fun createOesTexture(): Int {
        if (textureId != 0) return textureId

        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        textureId = textures[0]

        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        EngineLogger.i(logTag, "Allocated camera GL_TEXTURE_EXTERNAL_OES with ID: $textureId")
        return textureId
    }

    /**
     * Widens the ARCore display transform matrix to cover the full screen UV coordinates [0, 1]
     * without unwanted aspect ratio stretching or cropping.
     *
     * Ported from CardboardXR's display transform widening mathematical solver.
     */
    fun computeWidenedDisplayTransform(rawDisplayTransform: FloatArray): Matrix4f {
        if (rawDisplayTransform.size < 16) {
            return Matrix4f.identity()
        }

        val m00 = rawDisplayTransform[0]
        val m01 = rawDisplayTransform[1]
        val m10 = rawDisplayTransform[4]
        val m11 = rawDisplayTransform[5]
        val m20 = rawDisplayTransform[12]
        val m21 = rawDisplayTransform[13]

        val determinant = m00 * m11 - m10 * m01
        if (abs(determinant) < 1e-6f) {
            return Matrix4f(rawDisplayTransform)
        }

        fun screenUv(texture: Vector2f): Vector2f {
            val tx = texture.x - m20
            val ty = texture.y - m21
            return Vector2f(
                (m11 * tx - m10 * ty) / determinant,
                (m00 * ty - m01 * tx) / determinant
            )
        }

        val a = screenUv(Vector2f(0f, 0f))
        val b = screenUv(Vector2f(1f, 0f))
        val c = screenUv(Vector2f(0f, 1f))
        val d = screenUv(Vector2f(1f, 1f))

        val minX = minOf(a.x, b.x, c.x, d.x)
        val minY = minOf(a.y, b.y, c.y, d.y)
        val maxX = maxOf(a.x, b.x, c.x, d.x)
        val maxY = maxOf(a.y, b.y, c.y, d.y)

        val sizeX = maxX - minX
        val sizeY = maxY - minY

        val widened = FloatArray(16)
        System.arraycopy(rawDisplayTransform, 0, widened, 0, 16)

        widened[0] = m00 * sizeX
        widened[1] = m01 * sizeX
        widened[4] = m10 * sizeY
        widened[5] = m11 * sizeY
        widened[12] = minX * m00 + minY * m10 + m20
        widened[13] = minX * m01 + minY * m11 + m21

        return Matrix4f(widened)
    }

    /**
     * Safely deletes the OpenGL hardware texture.
     */
    fun release() {
        if (textureId != 0) {
            EngineLogger.i(logTag, "Deleting OpenGL camera texture: $textureId")
            val textures = intArrayOf(textureId)
            GLES20.glDeleteTextures(1, textures, 0)
            textureId = 0
        }
    }
}
