package com.spatialos.engine.interaction.bounds

import com.spatialos.engine.core.math.Matrix4f
import com.spatialos.engine.scenegraph.model.ModelBounds
import com.spatialos.engine.scenegraph.model.ModelRegistry

/**
 * Tracks and caches spatial bounding boxes for all active placed 3D models and sub-parts.
 *
 * Provides raycast engines with bounding geometry and world transformation matrices
 * for real-time intersection testing.
 *
 * @param modelRegistry Repository of active placed models in the scene.
 */
class BoundingBoxTracker(
    private val modelRegistry: ModelRegistry
) {

    /**
     * Retrieves the current world and local bounding box for [modelId].
     */
    fun getModelBounds(modelId: String): ModelBounds? {
        return modelRegistry.getModel(modelId)?.bounds
    }

    /**
     * Returns a snapshot mapping of all active model IDs to their world bounding boxes.
     */
    fun getAllActiveModelBounds(): Map<String, ModelBounds> {
        val map = HashMap<String, ModelBounds>()
        val models = modelRegistry.getAllModels()
        for (i in models.indices) {
            val m = models[i]
            m.bounds?.let { map[m.modelId] = it }
        }
        return map
    }

    /**
     * Returns the accumulated world transformation matrix for a specific sub-part.
     */
    fun getPartWorldTransform(modelId: String, partName: String): Matrix4f? {
        val model = modelRegistry.getModel(modelId) ?: return null
        val node = model.nodeTree.findNodeByName(partName) ?: return null
        return node.worldMatrix
    }

    /**
     * Refreshes world transforms across all tracked models.
     */
    fun update() {
        val models = modelRegistry.getAllModels()
        for (i in models.indices) {
            val model = models[i]
            model.updateTransforms(model.getRootPose())
        }
    }
}
