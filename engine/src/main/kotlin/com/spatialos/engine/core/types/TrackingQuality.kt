package com.spatialos.engine.core.types

/**
 * Metric spatial tracking confidence level reported by the SLAM subsystem.
 */
enum class TrackingQuality {
    /** No motion tracking available (camera covered, excessive motion, initializing). */
    NONE,

    /** Tracking active but degraded (feature-poor surfaces, poor lighting, fast panning). */
    LIMITED,

    /** Full 6-DoF metric VIO tracking with high geometric stability. */
    NORMAL
}
