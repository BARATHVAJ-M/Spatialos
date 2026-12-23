package com.spatialos.engine.core.types

/**
 * Geometric classification of real-world physical surfaces detected by SLAM.
 */
enum class PlaneType {
    /** Floors, desk tops, tables, and horizontal surfaces facing upward (+Y). */
    HORIZONTAL_UP,

    /** Ceilings, overhangs, and surfaces facing downward (-Y). */
    HORIZONTAL_DOWN,

    /** Walls, doors, room dividers, and vertical structural surfaces. */
    VERTICAL
}
