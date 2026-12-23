package com.spatialos.engine.renderer.assets

import com.google.android.filament.Engine
import com.google.android.filament.Scene
import com.google.android.filament.gltfio.FilamentAsset
import com.spatialos.engine.core.math.Matrix4f
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.scenegraph.tree.SceneNodeTree
import java.util.concurrent.ConcurrentHashMap

/**
 * Tracks and synchronizes all active 3D model entities instantiated in the Filament [Scene].
 */
class AssetRegistry(
    private val engine: Engine,
    private val scene: Scene
) {

    private val logTag = "AssetRegistry"
    private val activeAssets = ConcurrentHashMap<String, FilamentAsset>()

    // Cached pristine initial resting local transforms: modelId -> (filamentEntity -> 16-element DoubleArray)
    private val initialTransforms = ConcurrentHashMap<String, MutableMap<Int, DoubleArray>>()

    // Pre-allocated scratch buffer to guarantee ZERO heap allocations during 60 FPS animation ticks
    private val transformBuffer = DoubleArray(16)

    /**
     * Attaches [asset]'s entities to the Filament [Scene] and tracks it under [modelId].
     * Caches pristine initial resting local transforms for all sub-part entities.
     */
    fun registerAsset(modelId: String, asset: FilamentAsset) {
        val old = activeAssets.put(modelId, asset)
        if (old != null) {
            scene.removeEntities(old.entities)
            initialTransforms.remove(modelId)
        }
        scene.addEntities(asset.entities)

        // Cache initial resting local transforms directly from native TransformManager
        val tm = engine.transformManager
        val entityMap = HashMap<Int, DoubleArray>(asset.entities.size)
        val readBuffer = DoubleArray(16)

        for (entity in asset.entities) {
            val inst = tm.getInstance(entity)
            if (inst != 0) {
                tm.getTransform(inst, readBuffer)
                entityMap[entity] = readBuffer.clone()
            }
        }
        initialTransforms[modelId] = entityMap

        EngineLogger.i(logTag, "Registered model asset: $modelId (${asset.entities.size} entities, ${entityMap.size} cached resting transforms)")
    }

    /**
     * Updates the 6-DoF world coordinate transform of [modelId]'s root entity using [worldTransform].
     */
    fun updateAssetTransform(modelId: String, worldTransform: Matrix4f) {
        val asset = activeAssets[modelId] ?: return
        val rootEntity = asset.root
        if (rootEntity == 0) return

        val m = worldTransform.values
        for (i in 0..15) {
            transformBuffer[i] = m[i].toDouble()
        }

        val tm = engine.transformManager
        val inst = tm.getInstance(rootEntity)
        if (inst != 0) {
            tm.setTransform(inst, transformBuffer)
        }
    }

    /**
     * Updates the 6-DoF world coordinate transform of [modelId]'s root entity.
     */
    fun updateAssetPose(modelId: String, pose: Pose) {
        val asset = activeAssets[modelId] ?: return
        val rootEntity = asset.root
        if (rootEntity == 0) return

        val m = pose.toMatrix().values
        for (i in 0..15) {
            transformBuffer[i] = m[i].toDouble()
        }

        val tm = engine.transformManager
        val inst = tm.getInstance(rootEntity)
        if (inst != 0) {
            tm.setTransform(inst, transformBuffer)
        }
    }

    /**
     * Synchronizes sub-part mechanical disassembly offsets into Filament's native [TransformManager]
     * using a single batch transaction.
     *
     * Performs ZERO heap memory allocations during execution.
     *
     * @param modelId Model identifier whose sub-parts are being animated.
     * @param nodeTree Hierarchical scene tree containing computed disassembly offsets.
     */
    fun syncNodeTransforms(modelId: String, nodeTree: SceneNodeTree) {
        val asset = activeAssets[modelId] ?: return
        val restingMap = initialTransforms[modelId] ?: return
        val rootEntity = asset.root
        val tm = engine.transformManager

        // Batch all native transform updates into a single transaction pass
        tm.openLocalTransformTransaction()
        try {
            val nodes = nodeTree.getAllNodes()
            for (i in nodes.indices) {
                val node = nodes[i]
                val entity = node.filamentEntity
                if (entity == 0 || entity == rootEntity) continue

                val restingTransform = restingMap[entity] ?: continue
                val inst = tm.getInstance(entity)
                if (inst == 0) continue

                // Copy initial resting transform into zero-alloc scratch buffer
                System.arraycopy(restingTransform, 0, transformBuffer, 0, 16)

                // Apply in-place model-space translation offset: indices 12, 13, 14
                val offset = node.disassemblyOffset
                transformBuffer[12] = restingTransform[12] + offset.x.toDouble()
                transformBuffer[13] = restingTransform[13] + offset.y.toDouble()
                transformBuffer[14] = restingTransform[14] + offset.z.toDouble()

                tm.setTransform(inst, transformBuffer)
            }
        } finally {
            tm.commitLocalTransformTransaction()
        }
    }

    /**
     * Removes [modelId]'s entities from the scene and untracks it.
     */
    fun unregisterAsset(modelId: String): FilamentAsset? {
        val asset = activeAssets.remove(modelId) ?: return null
        initialTransforms.remove(modelId)
        scene.removeEntities(asset.entities)
        EngineLogger.i(logTag, "Unregistered model asset from scene: $modelId")
        return asset
    }

    /**
     * Retrieves an active asset by its [modelId].
     */
    fun getAsset(modelId: String): FilamentAsset? = activeAssets[modelId]

    /**
     * Retrieves cached initial resting local transforms for all sub-part entities in [modelId].
     */
    fun getInitialTransforms(modelId: String): Map<Int, DoubleArray>? = initialTransforms[modelId]

    /**
     * Returns an immutable list of all currently tracked assets.
     */
    fun getAllAssets(): List<FilamentAsset> = activeAssets.values.toList()

    /**
     * Detaches all assets from the scene and clears the registry.
     */
    fun clear() {
        for ((id, asset) in activeAssets) {
            try {
                scene.removeEntities(asset.entities)
            } catch (t: Throwable) {
                EngineLogger.w(logTag, "Error removing entities for model $id", t)
            }
        }
        activeAssets.clear()
        initialTransforms.clear()
        EngineLogger.i(logTag, "AssetRegistry cleared")
    }
}
