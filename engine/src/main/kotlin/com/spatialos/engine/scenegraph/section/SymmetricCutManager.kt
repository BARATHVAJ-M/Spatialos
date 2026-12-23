package com.spatialos.engine.scenegraph.section

import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.scenegraph.model.ModelInstance
import com.spatialos.engine.scenegraph.visibility.PartVisibilityManager

/** Supported cutting plane axes for mechanical cross-section inspection. */
enum class CutAxis {
    NONE,
    SAGITTAL_X,   // Slices along X=0 (Left / Right half)
    TRANSVERSE_Y, // Slices along Y=0 (Top / Bottom half)
    CORONAL_Z     // Slices along Z=0 (Front / Rear half)
}

/**
 * Executes instant 60 FPS symmetric cross-sectional cuts across 3D mechanical assemblies
 * without boolean mesh CSG operations or vertex buffer modifications.
 *
 * Evaluates sub-part spatial centroids against cutting planes and selectively partitions
 * outer enclosures to reveal internal kinematic components (pistons, crankshafts, powertrain, engine).
 */
class SymmetricCutManager(
    private val visibilityManager: PartVisibilityManager
) {
    private val logTag = "SymmetricCutManager"

    /** Currently active cutting plane axis. */
    var currentAxis: CutAxis = CutAxis.NONE
        private set

    // Outer structural shell and body panels that get sectioned when cut is active
    private val enclosureParts = setOf(
        // Turbofan Jet Engine Cowling
        "turbine_hull",

        // Car Concept & Powertrain outer enclosures
        "BodyHood",
        "BodyRoofPanel",
        "BodyDoorLColor1",
        "BodyDoorRColor1",
        "BodyDoorLColor2",
        "BodyDoorRColor2",
        "BodyWindshield",
        "BodyRearwindow",
        "BodyRearPanelsColor1",
        "BodyPanelsColor2",
        "BodyPillars",
        "BodyWindowsRearSides",
        "BodyTaillightsPanels",
        "BodyTurnsignalsRear",
        "BodyDoorRMirrorColor1",
        "BodyDoorLMirrorColor1",

        // Internal engine casings (V4 & Toyota 2JZ compatibility)
        "CylinderHead",
        "Crankcase",
        "HeadGasket",
        "Object_3"
    )

    /**
     * Toggles symmetric cross-section cut along [axis].
     * If the specified axis is already active, disables the cut and restores full assembly.
     */
    fun toggleCut(model: ModelInstance, axis: CutAxis) {
        if (currentAxis == axis || axis == CutAxis.NONE) {
            disableCut(model)
        } else {
            applyCut(model, axis)
        }
    }

    /**
     * Applies a 50% symmetric section cut along [axis].
     */
    fun applyCut(model: ModelInstance, axis: CutAxis) {
        currentAxis = axis
        val allNodes = model.nodeTree.getAllNodes()
        val center = model.bounds?.localAabb?.center ?: com.spatialos.engine.core.math.Vector3f.ZERO
        val maxExtent = model.bounds?.localAabb?.extents?.let {
            maxOf(it.x, it.y, it.z)
        } ?: 0.5f
        val coreRadius = maxExtent * 0.28f

        var catalogEnclosureCount = 0
        for (i in allNodes.indices) {
            val node = allNodes[i]
            if (node.filamentEntity == 0) continue

            val isEnclosure = enclosureParts.any { enc ->
                node.name.equals(enc, ignoreCase = true) ||
                (enc.length >= 4 && (node.name.startsWith(enc, ignoreCase = true) || node.name.contains(enc, ignoreCase = true)))
            }
            if (isEnclosure) {
                visibilityManager.setPartVisible(model.nodeTree, node.name, false)
                catalogEnclosureCount++
            }
        }

        // Geometric centroid slicing for all other / uncataloged mechanical parts
        if (catalogEnclosureCount == 0 && allNodes.isNotEmpty()) {
            for (i in allNodes.indices) {
                val node = allNodes[i]
                if (node.filamentEntity == 0) continue

                val dx = node.localCentroid.x - center.x
                val dy = node.localCentroid.y - center.y
                val dz = node.localCentroid.z - center.z
                val radialDist = kotlin.math.sqrt(dx * dx + dz * dz)

                // Protect core internal rotating assembly (crankshaft, pistons, turbine disks)
                if (radialDist < coreRadius) {
                    visibilityManager.setPartVisible(model.nodeTree, node.name, true)
                    continue
                }

                // Slices the positive coordinate half along the selected axis
                val shouldCut = when (axis) {
                    CutAxis.SAGITTAL_X -> dx > 0.005f
                    CutAxis.TRANSVERSE_Y -> dy > 0.005f
                    CutAxis.CORONAL_Z -> dz > 0.005f
                    CutAxis.NONE -> false
                }

                visibilityManager.setPartVisible(model.nodeTree, node.name, !shouldCut)
            }
        }

        EngineLogger.i(logTag, "Applied symmetric section cut along $axis (enclosure/outer half sectioned, core preserved)")
    }

    /**
     * Restores the complete assembly by disabling active section cuts.
     */
    fun disableCut(model: ModelInstance) {
        currentAxis = CutAxis.NONE
        visibilityManager.showAllParts(model.nodeTree)
        EngineLogger.i(logTag, "Disabled symmetric section cut (full assembly restored)")
    }
}
