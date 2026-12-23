package com.spatialos.engine.tracking.anchors

/**
 * Discrete tracking lifecycle states of an active spatial Euclidean anchor.
 */
enum class AnchorState {
    /** The anchor is actively tracked with high confidence by the SLAM subsystem. */
    TRACKING,

    /** Tracking for this anchor is temporarily paused or degraded. */
    PAUSED,

    /** The anchor has been permanently detached or tracking was irrecoverably lost. */
    STOPPED
}
