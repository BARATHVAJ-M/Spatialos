package com.spatialos.engine.renderer.materials

import android.content.Context
import com.google.android.filament.Engine
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.diagnostics.logging.EngineLogger
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap

/**
 * Loads and caches precompiled Filament material packages (.filamat) from app assets.
 */
class MaterialLibrary(
    private val engine: Engine,
    private val context: Context
) {

    private val logTag = "MaterialLibrary"
    private val cachedMaterials = ConcurrentHashMap<MaterialVariant, Material>()

    /**
     * Loads a compiled Filament [Material] package for the given [variant].
     * Returns cached instance if already loaded.
     */
    fun loadMaterial(variant: MaterialVariant): EngineResult<Material> {
        val existing = cachedMaterials[variant]
        if (existing != null) return EngineResult.success(existing)

        return try {
            val assetManager = context.assets
            val buffer = assetManager.open(variant.assetFileName).use { stream ->
                val bytes = stream.readBytes()
                ByteBuffer.allocateDirect(bytes.size).apply {
                    put(bytes)
                    position(0)
                }
            }

            val material = Material.Builder()
                .payload(buffer, buffer.remaining())
                .build(engine)

            cachedMaterials[variant] = material
            EngineLogger.i(logTag, "Loaded and cached material: ${variant.name} (${variant.assetFileName})")
            EngineResult.success(material)
        } catch (t: Throwable) {
            EngineLogger.w(logTag, "Material asset not found or invalid: ${variant.assetFileName}", t)
            EngineResult.failure(EngineError.MaterialNotFound(variant.assetFileName))
        }
    }

    /**
     * Creates a new [MaterialInstance] from a loaded material.
     */
    fun createInstance(variant: MaterialVariant): MaterialInstance? {
        val result = loadMaterial(variant)
        return when (result) {
            is EngineResult.Success -> result.data.createInstance()
            is EngineResult.Failure -> null
        }
    }

    /**
     * Destroys all cached native materials and frees GPU allocations.
     */
    fun destroy() {
        EngineLogger.i(logTag, "Destroying MaterialLibrary and all cached materials")
        for ((variant, material) in cachedMaterials) {
            try {
                engine.destroyMaterial(material)
            } catch (t: Throwable) {
                EngineLogger.w(logTag, "Error destroying material: ${variant.name}", t)
            }
        }
        cachedMaterials.clear()
    }
}
