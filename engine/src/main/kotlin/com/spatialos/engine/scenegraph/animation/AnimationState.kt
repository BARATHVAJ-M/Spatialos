package com.spatialos.engine.scenegraph.animation

/**
 * Discrete operational states of the mechanical exploded-view animation state machine.
 */
enum class AnimationState {
    /** Model is assembled in resting factory seat (disassembly progress = 0.0). */
    IDLE,

    /** Sub-parts are actively moving outward along designated disassembly vectors. */
    EXPLODING,

    /** Model is fully disassembled in maximum inspection view (disassembly progress = 1.0). */
    EXPLODED,

    /** Sub-parts are actively moving inward back to their resting seated positions. */
    COLLAPSING
}
