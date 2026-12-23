package com.spatialos.engine.interaction.events

import com.spatialos.engine.core.error.EngineCallbacks
import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.scenegraph.model.ModelRegistry
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Central event router for spatial interactions.
 *
 * Routes incoming [InteractionEvent] instances to the [ModelRegistry] for model manipulation,
 * broadcasts to external [EngineCallbacks], and notifies custom interaction listeners.
 *
 * @param modelRegistry Active scene graph model registry.
 * @param callbacks Optional global engine callback listener.
 */
class InteractionDispatcher(
    private val modelRegistry: ModelRegistry,
    private val callbacks: EngineCallbacks? = null
) {

    private val logTag = "InteractionDispatcher"
    private val listeners = CopyOnWriteArrayList<(InteractionEvent) -> Unit>()

    /**
     * Registers an external observer for interaction events.
     */
    fun addListener(listener: (InteractionEvent) -> Unit) {
        listeners.add(listener)
    }

    /**
     * Unregisters an observer.
     */
    fun removeListener(listener: (InteractionEvent) -> Unit) {
        listeners.remove(listener)
    }

    /**
     * Clears all registered event observers.
     */
    fun clearListeners() {
        listeners.clear()
    }

    /**
     * Dispatches [event] to scene components, callbacks, and registered listeners.
     */
    fun dispatch(event: InteractionEvent) {
        when (event) {
            is InteractionEvent.PartSelected -> {
                modelRegistry.selectPart(event.modelId, event.partName)
                callbacks?.onPartSelected(event.modelId, event.partName)
                EngineLogger.d(logTag) { "Dispatched PartSelected: ${event.partName} on ${event.modelId}" }
            }
            is InteractionEvent.TwoHandScale -> {
                val model = (modelRegistry.selectedModelId?.let { modelRegistry.getModel(it) })
                    ?: modelRegistry.getAllModels().firstOrNull()

                if (model != null) {
                    val newScale = (model.metricScale * event.scaleMultiplier).coerceIn(0.05f, 10.0f)
                    model.metricScale = newScale
                    callbacks?.onModelScaled(model.modelId, newScale)
                    EngineLogger.d(logTag) { "TwoHandScale applied: model '${model.modelId}' scale=${newScale}x" }
                }
            }
            is InteractionEvent.Tap -> {
                if (event.hitModelId != null && event.hitPartName != null) {
                    dispatch(InteractionEvent.PartSelected(event.hitModelId, event.hitPartName))
                }
            }
            else -> {
                // PinchStart, PinchUpdate, PinchEnd, OrbitRotate
            }
        }

        // Notify all registered interaction listeners
        for (i in listeners.indices) {
            try {
                listeners[i].invoke(event)
            } catch (t: Throwable) {
                EngineLogger.w(logTag, "Error in interaction listener", t)
            }
        }
    }
}
