package com.spatialos.engine.renderer.lighting

import com.google.android.filament.Engine
import com.spatialos.engine.diagnostics.logging.EngineLogger

/**
 * Configures directional light shadow cascades and contact shadows onto physical surfaces.
 */
class ShadowSystem(private val engine: Engine) {

    private val logTag = "ShadowSystem"

    /**
     * Enables or disables shadow casting on the specified [lightEntity].
     */
    fun setShadowsEnabled(lightEntity: Int, enabled: Boolean) {
        if (lightEntity == 0) return

        val lm = engine.lightManager
        val instance = lm.getInstance(lightEntity)
        if (instance != 0) {
            lm.setShadowCaster(instance, enabled)
            EngineLogger.d(logTag) { "Set shadow casting on entity $lightEntity to $enabled" }
        }
    }

    /**
     * Checks if [lightEntity] is currently configured as a shadow caster.
     */
    fun isShadowCaster(lightEntity: Int): Boolean {
        if (lightEntity == 0) return false
        val lm = engine.lightManager
        val instance = lm.getInstance(lightEntity)
        return if (instance != 0) lm.isShadowCaster(instance) else false
    }
}
