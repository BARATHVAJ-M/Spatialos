package com.spatialos.engine.vision.landmarks

/**
 * Standard 21 anatomical keypoints of the human hand tracked by the MediaPipe model.
 *
 * Each enum value encapsulates its canonical index (0 to 20) matching the MediaPipe landmark output.
 */
enum class HandLandmark(val index: Int) {
    /** Wrist joint (Landmark 0) — base anchor of the hand. */
    WRIST(0),

    /** Thumb Carpometacarpal joint (Landmark 1). */
    THUMB_CMC(1),

    /** Thumb Metacarpophalangeal joint (Landmark 2). */
    THUMB_MCP(2),

    /** Thumb Interphalangeal joint (Landmark 3). */
    THUMB_IP(3),

    /** Thumb fingertip (Landmark 4) — used for pinch detection. */
    THUMB_TIP(4),

    /** Index finger Metacarpophalangeal joint (Landmark 5). */
    INDEX_FINGER_MCP(5),

    /** Index finger Proximal Interphalangeal joint (Landmark 6). */
    INDEX_FINGER_PIP(6),

    /** Index finger Distal Interphalangeal joint (Landmark 7). */
    INDEX_FINGER_DIP(7),

    /** Index finger fingertip (Landmark 8) — used for pinch and raycasting. */
    INDEX_FINGER_TIP(8),

    /** Middle finger Metacarpophalangeal joint (Landmark 9) — palm center reference. */
    MIDDLE_FINGER_MCP(9),

    /** Middle finger Proximal Interphalangeal joint (Landmark 10). */
    MIDDLE_FINGER_PIP(10),

    /** Middle finger Distal Interphalangeal joint (Landmark 11). */
    MIDDLE_FINGER_DIP(11),

    /** Middle finger fingertip (Landmark 12). */
    MIDDLE_FINGER_TIP(12),

    /** Ring finger Metacarpophalangeal joint (Landmark 13). */
    RING_FINGER_MCP(13),

    /** Ring finger Proximal Interphalangeal joint (Landmark 14). */
    RING_FINGER_PIP(14),

    /** Ring finger Distal Interphalangeal joint (Landmark 15). */
    RING_FINGER_DIP(15),

    /** Ring finger fingertip (Landmark 16). */
    RING_FINGER_TIP(16),

    /** Pinky finger Metacarpophalangeal joint (Landmark 17). */
    PINKY_MCP(17),

    /** Pinky finger Proximal Interphalangeal joint (Landmark 18). */
    PINKY_PIP(18),

    /** Pinky finger Distal Interphalangeal joint (Landmark 19). */
    PINKY_DIP(19),

    /** Pinky finger fingertip (Landmark 20). */
    PINKY_TIP(20);

    companion object {
        private val indexMap = values().associateBy { it.index }

        /**
         * Resolves a [HandLandmark] by its numerical [index] (0..20).
         */
        fun fromIndex(index: Int): HandLandmark? = indexMap[index]
    }
}
