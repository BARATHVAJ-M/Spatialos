package com.spatialos.engine.scenegraph.model

import com.spatialos.engine.core.contracts.ISceneModule
import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.tracking.anchors.SpatialAnchor
import java.util.concurrent.ConcurrentHashMap

/**
 * Central repository managing all active placed 3D model instances in the scene.
 *
 * Implements the architectural [ISceneModule] contract, encapsulating node hierarchy,
 * spatial anchor binding, part disassembly offsets, and selection state.
 *
 * @param anchorProvider Optional lookup function to resolve a [SpatialAnchor] by its ID.
 * @param onHighlightRequested Optional callback invoked when a part highlight is triggered.
 */
class ModelRegistry(
    private val anchorProvider: ((anchorId: String) -> SpatialAnchor?)? = null,
    private val onHighlightRequested: ((partName: String, r: Float, g: Float, b: Float, intensity: Float) -> Unit)? = null,
    private val onClearHighlightsRequested: (() -> Unit)? = null
) : ISceneModule {

    private val logTag = "ModelRegistry"
    private val activeModels = ConcurrentHashMap<String, ModelInstance>()

    /** Identifier of the currently selected model instance, if any. */
    var selectedModelId: String? = null
        private set

    /** Name of the currently selected mechanical part, if any. */
    var selectedPartName: String? = null
        private set

    /**
     * Registers a new [model] instance under active scene tracking.
     */
    fun registerModel(model: ModelInstance) {
        activeModels[model.modelId] = model
        EngineLogger.i(logTag, "Registered model '${model.modelId}' (${model.assetPath})")
    }

    /**
     * Unregisters and detaches [modelId] from active tracking.
     */
    fun unregisterModel(modelId: String): ModelInstance? {
        val removed = activeModels.remove(modelId)
        if (removed != null) {
            removed.detachAnchor()
            if (selectedModelId == modelId) {
                clearSelection()
            }
            EngineLogger.i(logTag, "Unregistered model '$modelId'")
        }
        return removed
    }

    /**
     * Retrieves an active model instance by its [modelId].
     */
    fun getModel(modelId: String): ModelInstance? = activeModels[modelId]

    /**
     * Returns a snapshot list of all currently active model instances.
     */
    fun getAllModels(): List<ModelInstance> = ArrayList(activeModels.values)

    /**
     * Sets the active selection to [modelId] and optional [partName].
     */
    fun selectPart(modelId: String, partName: String) {
        selectedModelId = modelId
        selectedPartName = partName
        EngineLogger.d(logTag) { "Selected part '$partName' on model '$modelId'" }
    }

    /**
     * Selects an entire model instance.
     */
    fun selectModel(modelId: String) {
        selectedModelId = modelId
        selectedPartName = null
        EngineLogger.d(logTag) { "Selected model '$modelId'" }
    }

    /**
     * Clears any active model or part selection.
     */
    fun clearSelection() {
        selectedModelId = null
        selectedPartName = null
        clearHighlights()
        EngineLogger.d(logTag) { "Cleared active scene selection" }
    }

    /**
     * Directly binds [modelId] to a concrete [spatialAnchor].
     */
    fun attachModelToAnchor(modelId: String, spatialAnchor: SpatialAnchor) {
        val model = activeModels[modelId]
        if (model == null) {
            EngineLogger.w(logTag, "attachModelToAnchor failed: model '$modelId' not registered")
            return
        }
        model.attachAnchor(spatialAnchor)
    }

    // --- ISceneModule Architectural Contract Implementation ---

    /**
     * Resolves [anchorId] via the configured [anchorProvider] and binds it to [modelId].
     */
    override fun attachModelToAnchor(modelId: String, anchorId: String) {
        val model = activeModels[modelId]
        if (model == null) {
            EngineLogger.w(logTag, "attachModelToAnchor failed: model '$modelId' not found")
            return
        }

        val anchor = anchorProvider?.invoke(anchorId)
        if (anchor != null) {
            model.attachAnchor(anchor)
        } else {
            EngineLogger.w(logTag, "attachModelToAnchor failed: anchor '$anchorId' not resolved")
        }
    }

    /**
     * Updates the disassembly explosion offset of [partName] across active models.
     */
    override fun setPartDisassemblyOffset(partName: String, offset: Vector3f) {
        var applied = false
        for (model in activeModels.values) {
            val node = model.nodeTree.findNodeByName(partName)
            if (node != null) {
                node.disassemblyOffset = offset
                model.updateTransforms(model.getRootPose())
                applied = true
            }
        }
        if (!applied) {
            EngineLogger.d(logTag) { "Part '$partName' not found for disassembly offset update" }
        }
    }

    /**
     * Applies an emissive holographic highlight tint to [partName].
     */
    override fun highlightPart(partName: String, colorArgb: Int) {
        selectedPartName = partName
        val r = ((colorArgb ushr 16) and 0xFF) / 255.0f
        val g = ((colorArgb ushr 8) and 0xFF) / 255.0f
        val b = (colorArgb and 0xFF) / 255.0f
        val intensity = 2.0f

        onHighlightRequested?.invoke(partName, r, g, b, intensity)
        EngineLogger.d(logTag) { "Applied highlight to '$partName' (color=#${Integer.toHexString(colorArgb)})" }
    }

    /**
     * Clears all holographic highlights from all parts.
     */
    override fun clearHighlights() {
        onClearHighlightsRequested?.invoke()
        EngineLogger.d(logTag) { "Cleared all part highlights" }
    }

    /**
     * Clears all models and resets scene state.
     */
    fun clearAll() {
        for (model in activeModels.values) {
            model.detachAnchor()
        }
        activeModels.clear()
        clearSelection()
        EngineLogger.i(logTag, "Cleared all models from ModelRegistry")
    }
}
