package com.spatialos.engine.renderer.lighting

import android.content.Context
import com.google.android.filament.Engine
import com.google.android.filament.IndirectLight
import com.google.android.filament.utils.KTX1Loader
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.diagnostics.logging.EngineLogger
import java.nio.ByteBuffer

/**
 * Loads Image-Based Lighting (IBL) environment maps from assets, or generates
 * clean spherical harmonics ambient lighting defaults.
 */
class EnvironmentLoader(
    private val engine: Engine,
    private val context: Context
) {

    private val logTag = "EnvironmentLoader"

    /**
     * Loads a KTX environment map from [assetPath], creating an [IndirectLight] instance.
     * Falls back to spherical harmonics ambient light if the asset is missing.
     */
    fun loadIndirectLight(assetPath: String = "environments/default_ibl.ktx"): EngineResult<IndirectLight> {
        return try {
            val assetManager = context.assets
            val buffer = assetManager.open(assetPath).use { stream ->
                val bytes = stream.readBytes()
                ByteBuffer.allocateDirect(bytes.size).apply {
                    put(bytes)
                    position(0)
                }
            }

            val ibl = KTX1Loader.createIndirectLight(engine, buffer)
            EngineLogger.i(logTag, "Loaded KTX indirect light from: $assetPath")
            EngineResult.success(ibl)
        } catch (t: Throwable) {
            EngineLogger.w(logTag, "Could not open '$assetPath'; falling back to default ambient light", t)
            EngineResult.success(createDefaultIndirectLight())
        }
    }

    /**
     * Constructs a clean spherical harmonics ambient light with neutral white illumination.
     */
    fun createDefaultIndirectLight(): IndirectLight {
        // 9 spherical harmonics bands for neutral diffuse ambient light
        val shBands = floatArrayOf(
            0.75f, 0.75f, 0.75f,
            0.0f, 0.0f, 0.0f,
            0.0f, 0.0f, 0.0f,
            0.0f, 0.0f, 0.0f,
            0.0f, 0.0f, 0.0f,
            0.0f, 0.0f, 0.0f,
            0.0f, 0.0f, 0.0f,
            0.0f, 0.0f, 0.0f,
            0.0f, 0.0f, 0.0f
        )

        val ibl = IndirectLight.Builder()
            .irradiance(3, shBands)
            .intensity(30000.0f)
            .build(engine)

        EngineLogger.i(logTag, "Created default spherical harmonics IndirectLight")
        return ibl
    }
}
