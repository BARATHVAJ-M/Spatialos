package com.spatialos.engine.audio.player

/**
 * Operational playback states of an audio player or spatial audio source.
 */
enum class AudioState {
    /** Audio source loaded but idle; not emitting acoustic waves. */
    IDLE,

    /** Active audio playback in progress. */
    PLAYING,

    /** Playback paused; stream position retained. */
    PAUSED,

    /** Playback halted; stream released. */
    STOPPED
}
