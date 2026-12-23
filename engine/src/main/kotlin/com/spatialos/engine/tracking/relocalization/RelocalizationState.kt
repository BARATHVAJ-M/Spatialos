package com.spatialos.engine.tracking.relocalization

/**
 * State machine representation for spatial map loading and visual-inertial relocalization.
 */
enum class RelocalizationState {
    /** No map graph loaded or relocalization not active. */
    UNINITIALIZED,

    /** Searching the physical scene for visual landmark feature matches. */
    SEARCHING,

    /** Convergence in progress; candidate feature correspondences detected. */
    LOCALIZING,

    /** 6-DoF pose successfully relocalized to the stored map coordinates. */
    LOCALIZED,

    /** Relocalization timed out or environmental features changed significantly. */
    FAILED
}
