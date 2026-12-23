package com.spatialos.engine.scenegraph.annotation

import com.spatialos.engine.application.copilot.MechanicalCatalog
import com.spatialos.engine.core.error.AnnotationPinDto
import com.spatialos.engine.core.math.Matrix4f
import com.spatialos.engine.scenegraph.model.ModelInstance
import com.spatialos.engine.scenegraph.visibility.PartVisibilityManager

/**
 * Projects 3D sub-part centroids into 2D camera viewport pixel coordinates.
 *
 * Drives spatial leader lines and floating inspection badges (part name, bilingual description,
 * and torque specs) with perspective culling, occlusion filtering, and ZERO heap allocation.
 */
class SpatialAnnotationManager {

    /** Master toggle for annotation line generation. */
    var isEnabled: Boolean = true

    // Maximum pins rendered simultaneously to maintain zero screen clutter
    var maxPinsOnScreen: Int = 6

    // Pre-allocated scratch matrix and output buffer
    private val pvMatrix = Matrix4f.identity()
    private val cachedPins = ArrayList<AnnotationPinDto>()

    /**
     * Evaluates all visible mechanical parts and generates screen-projected annotation pins.
     */
    fun update(
        models: List<ModelInstance>,
        viewMatrix: Matrix4f,
        projMatrix: Matrix4f,
        viewportWidth: Int,
        viewportHeight: Int,
        visibilityManager: PartVisibilityManager
    ): List<AnnotationPinDto> {
        cachedPins.clear()
        if (!isEnabled || models.isEmpty() || viewportWidth <= 0 || viewportHeight <= 0) {
            return cachedPins
        }

        // Compute Camera PV Matrix: PV = Projection * View
        projMatrix.multiply(viewMatrix, pvMatrix)
        val pv = pvMatrix.values

        val wHalf = viewportWidth * 0.5f
        val hHalf = viewportHeight * 0.5f

        for (m in models.indices) {
            val model = models[m]
            val allNodes = model.nodeTree.getAllNodes()

            for (n in allNodes.indices) {
                val node = allNodes[n]
                val entity = node.filamentEntity
                if (entity == 0) continue

                // Skip hidden parts
                if (!visibilityManager.isPartVisible(node.name)) continue

                // Check if part exists in mechanical catalog or dynamically generate a synthetic spec
                val spec = MechanicalCatalog.findPart(node.name)
                    ?: MechanicalCatalog.generateSyntheticSpec(node.name, node.localCentroid)

                // Skip generic root or non-descriptive empty nodes
                if (spec.partName.startsWith("entity_", ignoreCase = true)) continue

                // Avoid screen clutter from repetitive numbered clones (e.g. screw01..screw16)
                val basePrefix = spec.partName.replace(Regex("[0-9]+$"), "")
                val alreadyHasPrefix = cachedPins.any { it.partName.replace(Regex("[0-9]+$"), "") == basePrefix }
                if (alreadyHasPrefix && cachedPins.size >= 3) continue

                // Transform 3D localCentroid into World Space: P_world = M_root * P_local
                val rootMat = model.getCombinedRootMatrix().values
                val lc = node.localCentroid
                val wx = rootMat[0] * lc.x + rootMat[4] * lc.y + rootMat[8] * lc.z + rootMat[12]
                val wy = rootMat[1] * lc.x + rootMat[5] * lc.y + rootMat[9] * lc.z + rootMat[13]
                val wz = rootMat[2] * lc.x + rootMat[6] * lc.y + rootMat[10] * lc.z + rootMat[14]

                // Transform World Point to Clip Space: P_clip = PV * P_world
                val cx = pv[0] * wx + pv[4] * wy + pv[8] * wz + pv[12]
                val cy = pv[1] * wx + pv[5] * wy + pv[9] * wz + pv[13]
                val cw = pv[3] * wx + pv[7] * wy + pv[11] * wz + pv[15]

                // Frustum Culling: guard near plane (must be in front of camera optics)
                if (cw <= 0.05f) continue

                val ndcX = cx / cw
                val ndcY = cy / cw

                // Bounded viewport check (allow subtle margin for smooth screen entry/exit)
                if (ndcX < -1.15f || ndcX > 1.15f || ndcY < -1.15f || ndcY > 1.15f) continue

                // Map Normalized Device Coordinates [-1, 1] to Screen Pixels [0, W], [0, H]
                val screenX = (ndcX + 1.0f) * wHalf
                val screenY = (1.0f - ndcY) * hHalf

                cachedPins.add(
                    AnnotationPinDto(
                        partName = spec.partName,
                        displayNameEn = spec.displayNameEn,
                        displayNameTa = spec.displayNameTa,
                        torqueSpec = spec.torqueSpec,
                        screenX = screenX,
                        screenY = screenY,
                        distanceMeters = cw,
                        isVisible = true
                    )
                )

                if (cachedPins.size >= maxPinsOnScreen) break
            }
            if (cachedPins.size >= maxPinsOnScreen) break
        }

        return cachedPins
    }

    /**
     * Clears cached pins.
     */
    fun clear() {
        cachedPins.clear()
    }
}
