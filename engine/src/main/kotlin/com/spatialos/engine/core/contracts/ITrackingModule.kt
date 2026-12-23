package com.spatialos.engine.core.contracts

import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.types.TrackingQuality

/**
 * Architectural contract governing 6-DoF spatial SLAM tracking and anchor management.
 */
interface ITrackingModule {

    /** Initializes the tracking engine with the underlying hardware session. */
    fun init(sessionContext: Any): EngineResult<Unit>

    /** Advances SLAM tracking for the current frame, returning the updated camera pose. */
    fun update(): EngineResult<Pose>

    /** Returns the instantaneous tracking quality of the spatial system. */
    fun getTrackingQuality(): TrackingQuality

    /** Creates a stable real-world anchor at the given physical pose. */
    fun createAnchor(pose: Pose): EngineResult<String>

    /** Detaches and frees a previously registered spatial anchor. */
    fun removeAnchor(anchorId: String): EngineResult<Unit>

    /** Cleans up all tracking resources and detaches all anchors. */
    fun destroy()
}
