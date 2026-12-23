package com.spatialos.engine.core.contracts

import com.spatialos.engine.core.math.Vector3f

/**
 * Architectural contract governing 3D scene hierarchy and exploded assembly control.
 */
interface ISceneModule {

    /** Binds a loaded model instance to a designated spatial world anchor. */
    fun attachModelToAnchor(modelId: String, anchorId: String)

    /** Translates a specific sub-part along its disassembly explosion vector. */
    fun setPartDisassemblyOffset(partName: String, offset: Vector3f)

    /** Applies a visual emissive highlight glow to an individual sub-part. */
    fun highlightPart(partName: String, colorArgb: Int)

    /** Clears all highlights from all parts. */
    fun clearHighlights()
}
