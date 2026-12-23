package com.spatialos.engine.renderer.lighting

import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Scene
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.diagnostics.logging.EngineLogger

/**
 * Creates and dynamically updates directional sunlight and indirect ambient illumination
 * in the Filament [Scene], matching real-world ARCore light estimation.
 */
class LightingSystem(
    private val engine: Engine,
    private val scene: Scene
) {

    private val logTag = "LightingSystem"

    var sunEntity: Int = 0
        private set

    var indirectLight: IndirectLight? = null
        private set

    val shadowSystem = ShadowSystem(engine)

    private val defaultSunIntensity = 80000.0f

    /**
     * Instantiates the directional sun light and binds an initial [ibl] indirect light to the scene.
     */
    fun init(ibl: IndirectLight): EngineResult<Unit> {
        if (sunEntity != 0) return EngineResult.success(Unit)

        return try {
            val entity = EntityManager.get().create()

            LightManager.Builder(LightManager.Type.DIRECTIONAL)
                .color(1.0f, 1.0f, 1.0f)
                .intensity(defaultSunIntensity)
                .direction(0.2f, -1.0f, -0.4f)
                .castShadows(true)
                .build(engine, entity)

            scene.addEntity(entity)
            scene.indirectLight = ibl

            sunEntity = entity
            indirectLight = ibl

            shadowSystem.setShadowsEnabled(entity, true)
            EngineLogger.i(logTag, "LightingSystem initialized successfully with sun entity $entity")
            EngineResult.success(Unit)
        } catch (t: Throwable) {
            EngineLogger.e(logTag, "Failed to initialize LightingSystem", t)
            destroy()
            EngineResult.failure(EngineError.RendererInitializationFailed(t))
        }
    }

    /**
     * Updates real-world illumination based on ARCore [intensity] (0.0 to 1.0)
     * and optional 4-element [colorCorrection] (R, G, B, gamma).
     */
    fun updateLighting(intensity: Float, colorCorrection: FloatArray?) {
        val entity = sunEntity
        if (entity == 0) return

        val lm = engine.lightManager
        val instance = lm.getInstance(entity)
        if (instance == 0) return

        // 1. Scale sunlight intensity smoothly
        val scaledIntensity = (defaultSunIntensity * intensity.coerceIn(0.1f, 1.5f))
        lm.setIntensity(instance, scaledIntensity)

        // 2. Apply color correction
        if (colorCorrection != null && colorCorrection.size >= 3) {
            lm.setColor(
                instance,
                colorCorrection[0].coerceIn(0.0f, 1.0f),
                colorCorrection[1].coerceIn(0.0f, 1.0f),
                colorCorrection[2].coerceIn(0.0f, 1.0f)
            )
        }

        // 3. Scale indirect ambient light intensity
        indirectLight?.let {
            it.intensity = 30000.0f * intensity.coerceIn(0.2f, 1.2f)
        }
    }

    /**
     * Cleans up sun light entity and indirect light resources.
     */
    fun destroy() {
        val entity = sunEntity
        if (entity != 0) {
            scene.removeEntity(entity)
            engine.destroyEntity(entity)
            EntityManager.get().destroy(entity)
            sunEntity = 0
        }

        indirectLight?.let {
            scene.indirectLight = null
            engine.destroyIndirectLight(it)
            indirectLight = null
        }

        EngineLogger.i(logTag, "LightingSystem destroyed")
    }
}
