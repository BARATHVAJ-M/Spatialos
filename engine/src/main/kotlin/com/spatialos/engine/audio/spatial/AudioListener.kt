package com.spatialos.engine.audio.spatial

import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.math.Vector3f

/**
 * Encapsulates the virtual listener / user's ears in 3D world space.
 *
 * Synchronized frame-by-frame with optical camera 6-DoF pose to orient acoustic perception.
 */
class AudioListener {

    /** Current 6-DoF position and orientation of the listener. */
    var headPose: Pose = Pose.IDENTITY
        private set

    /**
     * Updates the listener's metric world pose.
     */
    fun updatePose(pose: Pose) {
        headPose = pose
    }

    /**
     * Computes the unit vector pointing in the listener's forward gaze direction (-Z in camera space).
     */
    fun getForwardVector(): Vector3f {
        return headPose.rotation.rotate(Vector3f.FORWARD).normalized()
    }

    /**
     * Computes the unit vector pointing along the inter-aural axis connecting left to right ear (+X in camera space).
     */
    fun getRightVector(): Vector3f {
        return headPose.rotation.rotate(Vector3f.RIGHT).normalized()
    }
}
