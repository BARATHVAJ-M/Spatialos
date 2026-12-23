package com.spatialos.engine.renderer.camera

import android.opengl.GLES11Ext
import android.opengl.GLES20
import com.google.android.filament.Engine
import com.google.android.filament.Stream
import com.google.android.filament.Texture
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.diagnostics.logging.EngineLogger

/**
 * Binds the ARCore camera external texture (GL_TEXTURE_EXTERNAL_OES) into Filament's
 * native [Stream] and [Texture] components to render the camera video stream seamlessly.
 */
class CameraStreamBinder(private val engine: Engine) {

    private val logTag = "CameraStreamBinder"

    var cameraTextureId: Int = 0
        private set

    var filamentStream: Stream? = null
        private set

    var filamentTexture: Texture? = null
        private set

    /**
     * Allocates an external OpenGL OES texture for ARCore camera streaming.
     */
    fun createCameraTexture(): Int {
        if (cameraTextureId != 0) return cameraTextureId

        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        cameraTextureId = textures[0]

        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTextureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        EngineLogger.i(logTag, "Created GL_TEXTURE_EXTERNAL_OES texture ID: $cameraTextureId")
        return cameraTextureId
    }

    /**
     * Binds the allocated OpenGL texture into a Filament [Stream] and external [Texture].
     */
    fun bindToFilament(): EngineResult<Texture> {
        val texId = if (cameraTextureId != 0) cameraTextureId else createCameraTexture()

        return try {
            val stream = Stream.Builder()
                .stream(texId.toLong())
                .build(engine)

            val texture = Texture.Builder()
                .sampler(Texture.Sampler.SAMPLER_EXTERNAL)
                .format(Texture.InternalFormat.RGB8)
                .build(engine)

            texture.setExternalStream(engine, stream)

            filamentStream = stream
            filamentTexture = texture

            EngineLogger.i(logTag, "Successfully bound external camera stream to Filament Texture")
            EngineResult.success(texture)
        } catch (t: Throwable) {
            EngineLogger.e(logTag, "Failed to bind camera stream to Filament", t)
            release()
            EngineResult.failure(EngineError.RendererInitializationFailed(t))
        }
    }

    /**
     * Releases Filament native stream, texture, and OpenGL hardware texture allocations.
     */
    fun release() {
        EngineLogger.i(logTag, "Releasing camera stream resources")

        filamentTexture?.let {
            try {
                engine.destroyTexture(it)
            } catch (_: Throwable) {
            }
        }
        filamentTexture = null

        filamentStream?.let {
            try {
                engine.destroyStream(it)
            } catch (_: Throwable) {
            }
        }
        filamentStream = null

        if (cameraTextureId != 0) {
            val textures = intArrayOf(cameraTextureId)
            GLES20.glDeleteTextures(1, textures, 0)
            cameraTextureId = 0
        }
    }
}
