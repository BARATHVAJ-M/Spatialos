package com.spatialos.engine.core.contracts

import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.math.Vector3f

/**
 * Architectural contract governing 3D spatial HRTF audio rendering.
 */
interface IAudioModule {

    /** Updates the virtual audio listener pose from current camera pose. */
    fun updateListenerPose(headPose: Pose)

    /** Plays a spatialized sound anchored at a 3D coordinate in the room. */
    fun playSpatialSound(soundAsset: String, worldPosition: Vector3f)

    /** Stops all audio playback. */
    fun stopAll()
}
