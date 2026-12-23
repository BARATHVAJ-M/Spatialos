package com.spatialos.engine.tracking.anchors

import com.google.ar.core.Anchor
import com.google.ar.core.TrackingState
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.math.Quaternionf
import com.spatialos.engine.core.math.Vector3f

/**
 * Concrete entity binding a unique UUID, mathematical 6-DoF world pose,
 * and the underlying native ARCore [Anchor] reference.
 *
 * Implements Option A Local Session Anchoring: when ARCore executes loop closures
 * or map bundle adjustments, [currentPose] dynamically resolves the latest metric
 * coordinates directly from native heap buffers, preventing spatial drift.
 */
data class SpatialAnchor(
    val id: String,
    val worldPose: Pose,
    val state: AnchorState = AnchorState.TRACKING,
    val nativeAnchor: Anchor? = null,
    val creationTimestampNs: Long = System.nanoTime()
) {
    /**
     * Dynamically resolves the real-time 6-DoF pose directly from the native ARCore anchor.
     * When ARCore performs loop closures or relocalizations, this property reflects the
     * updated spatial coordinates immediately. Falls back to [worldPose] if native is detached or paused.
     */
    val currentPose: Pose
        get() {
            val native = nativeAnchor
            if (native != null && native.trackingState == TrackingState.TRACKING) {
                val t = native.pose.translation
                val q = native.pose.rotationQuaternion
                return Pose(
                    translation = Vector3f(t[0], t[1], t[2]),
                    rotation = Quaternionf(q[0], q[1], q[2], q[3])
                )
            }
            return worldPose
        }
}
