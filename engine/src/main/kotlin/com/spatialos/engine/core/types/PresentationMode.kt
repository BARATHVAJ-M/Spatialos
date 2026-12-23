package com.spatialos.engine.core.types

/**
 * Operational display presentation mode for SpatialOS.
 */
enum class PresentationMode {
    /**
     * Handheld Mobile AR Mode (Default):
     * Single full-screen viewport spanning the entire phone display.
     * Zero interpupillary distance (IPD = 0) to eliminate stereo disparity and retinal doubling
     * against the 2D mono camera feed. Uses screen touch and center-reticle gaze for interaction.
     */
    HANDHELD_PHONE,

    /**
     * Stereo Viewer Mode (Optional):
     * Dual split-screen viewports (Left & Right) with standard 64mm IPD separation
     * and optical barrel distortion compensation for Google Cardboard or DIY smart glass visors.
     */
    STEREO_VIEWER
}
