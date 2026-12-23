package com.spatialos.engine.interaction.raycast

import com.spatialos.engine.core.contracts.IInteractionModule
import com.spatialos.engine.core.math.BoundingBox
import com.spatialos.engine.core.math.Matrix4f
import com.spatialos.engine.core.math.Ray3D
import com.spatialos.engine.core.math.Vector2f
import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.interaction.bounds.BoundingBoxTracker
import com.spatialos.engine.interaction.bounds.CollisionTester
import com.spatialos.engine.scenegraph.model.ModelRegistry

/**
 * Primary implementation of the architectural [IInteractionModule] contract.
 *
 * Coordinates 2D-to-3D screen unprojection and Ray-OBB intersection testing against
 * active placed 3D models and mechanical sub-parts.
 *
 * @param modelRegistry Repository of active placed 3D models.
 * @param unprojector Screen to world ray unprojector.
 * @param boxTracker Dynamic bounding box cache.
 */
class RaycastEngine(
    private val modelRegistry: ModelRegistry,
    private val unprojector: ScreenUnprojector = ScreenUnprojector(),
    private val boxTracker: BoundingBoxTracker = BoundingBoxTracker(modelRegistry)
) : IInteractionModule {

    var currentViewMatrix: Matrix4f = Matrix4f.identity()
    var currentProjMatrix: Matrix4f = Matrix4f.identity()
    var viewportWidth: Int = 1080
    var viewportHeight: Int = 2400

    /** Optional filter to skip hidden parts during raycast picking. */
    var visibilityFilter: ((partName: String) -> Boolean)? = null

    /**
     * Updates camera matrices and viewport dimensions for subsequent raycast operations.
     */
    fun updateCamera(viewMatrix: Matrix4f, projMatrix: Matrix4f, width: Int, height: Int) {
        currentViewMatrix = viewMatrix
        currentProjMatrix = projMatrix
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
    }

    /**
     * Unprojects a 2D screen coordinate in pixels to a 3D world ray.
     */
    override fun castRay(screenPoint: Vector2f): Ray3D {
        return unprojector.unproject(
            screenPoint = screenPoint,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            viewMatrix = currentViewMatrix,
            projMatrix = currentProjMatrix
        )
    }

    /**
     * Performs a raycast hit test against all active 3D models.
     * Returns the UUID of the closest hit model, or null if nothing was hit.
     */
    override fun testHit(ray: Ray3D): String? {
        val result = testHitDetailed(ray)
        return if (result.isHit) result.hitModelId else null
    }

    /**
     * Performs a comprehensive raycast hit test returning exact distance, 3D hit point,
     * and specific intersected mechanical part.
     */
    fun testHitDetailed(ray: Ray3D): RaycastResult {
        var closestDistance = Float.MAX_VALUE
        var closestModelId: String? = null
        var closestPartName: String? = null

        val activeModels = modelRegistry.getAllModels()

        for (i in activeModels.indices) {
            val model = activeModels[i]
            val bounds = model.bounds ?: continue

            // 1. Fast AABB bounding box test in world space
            val aabbDistance = CollisionTester.testRayAabb(ray, bounds.worldAabb)
            if (aabbDistance != null && aabbDistance < closestDistance) {
                // 2. Refined exact OBB test against each sub-part
                var partHitFound = false
                val allNodes = model.nodeTree.getAllNodes()
                val rootMatrix = model.getCombinedRootMatrix()

                for (j in allNodes.indices) {
                    val node = allNodes[j]
                    if (node.filamentEntity != 0 && (visibilityFilter?.invoke(node.name) != false)) {
                        // Construct exact sub-part local box from centroid and bounding extents
                        val c = node.localCentroid + node.disassemblyOffset
                        val e = if (node.boundingExtents.length() > 0.001f) {
                            node.boundingExtents
                        } else {
                            Vector3f(0.04f, 0.04f, 0.04f)
                        }
                        val partBox = BoundingBox(min = c - e, max = c + e)

                        val partDist = CollisionTester.testRayObb(ray, partBox, rootMatrix)
                        if (partDist != null && partDist < closestDistance) {
                            closestDistance = partDist
                            closestModelId = model.modelId
                            closestPartName = node.name
                            partHitFound = true
                        }
                    }
                }

                if (!partHitFound) {
                    closestDistance = aabbDistance
                    closestModelId = model.modelId
                    closestPartName = null
                }
            }
        }

        return if (closestModelId != null) {
            val hitPoint = ray.getPoint(closestDistance)
            RaycastResult(
                isHit = true,
                hitModelId = closestModelId,
                hitPartName = closestPartName,
                hitPoint = hitPoint,
                distanceMeters = closestDistance,
                ray = ray
            )
        } else {
            RaycastResult.miss(ray)
        }
    }
}
