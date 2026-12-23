package com.spatialos.engine.tracking.anchors

import com.google.ar.core.HitResult
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.math.Quaternionf
import com.spatialos.engine.core.math.Vector3f
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages the lifecycle, tracking synchronization, and safe memory detachment of world anchors.
 */
class AnchorManager {

    private val managedAnchors = ConcurrentHashMap<String, SpatialAnchor>()

    /**
     * Creates a spatial anchor at [pose] within the active ARCore [session].
     */
    fun createAnchor(session: Session, pose: Pose): EngineResult<SpatialAnchor> {
        return try {
            val arcorePose = com.google.ar.core.Pose(
                floatArrayOf(pose.translation.x, pose.translation.y, pose.translation.z),
                floatArrayOf(pose.rotation.x, pose.rotation.y, pose.rotation.z, pose.rotation.w)
            )
            val native = session.createAnchor(arcorePose)
            val id = UUID.randomUUID().toString()
            val anchor = SpatialAnchor(
                id = id,
                worldPose = pose,
                state = AnchorState.TRACKING,
                nativeAnchor = native
            )
            managedAnchors[id] = anchor
            EngineResult.success(anchor)
        } catch (t: Throwable) {
            EngineResult.failure(
                EngineError.AnchorCreationFailed(t.message ?: "Failed to create spatial anchor", t)
            )
        }
    }

    /**
     * Creates a spatial anchor directly from an ARCore raycast [hitResult].
     */
    fun createAnchorFromHit(hitResult: HitResult): EngineResult<SpatialAnchor> {
        return try {
            val native = hitResult.createAnchor()
            val t = native.pose.translation
            val q = native.pose.rotationQuaternion

            val pose = Pose(
                translation = Vector3f(t[0], t[1], t[2]),
                rotation = Quaternionf(q[0], q[1], q[2], q[3])
            )

            val id = UUID.randomUUID().toString()
            val anchor = SpatialAnchor(
                id = id,
                worldPose = pose,
                state = AnchorState.TRACKING,
                nativeAnchor = native
            )
            managedAnchors[id] = anchor
            EngineResult.success(anchor)
        } catch (t: Throwable) {
            EngineResult.failure(
                EngineError.AnchorCreationFailed(t.message ?: "Failed to create anchor from hit result", t)
            )
        }
    }

    /**
     * Synchronizes all active anchor poses with their latest native tracking coordinates.
     * Prevents metric drift by updating 6-DoF poses directly from the SLAM engine.
     */
    fun updateAnchors(): Map<String, SpatialAnchor> {
        for ((id, anchor) in managedAnchors) {
            val native = anchor.nativeAnchor ?: continue
            val nativeState = native.trackingState

            val state = when (nativeState) {
                TrackingState.TRACKING -> AnchorState.TRACKING
                TrackingState.PAUSED -> AnchorState.PAUSED
                TrackingState.STOPPED -> AnchorState.STOPPED
            }

            if (nativeState == TrackingState.TRACKING) {
                val t = native.pose.translation
                val q = native.pose.rotationQuaternion
                val updatedPose = Pose(
                    translation = Vector3f(t[0], t[1], t[2]),
                    rotation = Quaternionf(q[0], q[1], q[2], q[3])
                )
                managedAnchors[id] = anchor.copy(worldPose = updatedPose, state = state)
            } else {
                managedAnchors[id] = anchor.copy(state = state)
            }
        }
        return managedAnchors
    }

    /**
     * Detaches a spatial anchor and frees its native C++ memory inside ARCore.
     */
    fun detachAnchor(anchorId: String): EngineResult<Unit> {
        val anchor = managedAnchors.remove(anchorId) ?: return EngineResult.success(Unit)
        return try {
            anchor.nativeAnchor?.detach()
            EngineResult.success(Unit)
        } catch (t: Throwable) {
            EngineResult.failure(
                EngineError.AnchorCreationFailed("Failed to detach anchor: ${t.message}", t)
            )
        }
    }

    /**
     * Retrieves an active spatial anchor by its [anchorId].
     */
    fun getAnchor(anchorId: String): SpatialAnchor? = managedAnchors[anchorId]

    /**
     * Returns an immutable list of all managed spatial anchors.
     */
    fun getAllAnchors(): List<SpatialAnchor> = managedAnchors.values.toList()

    /**
     * Detaches all active anchors and clears internal registries.
     */
    fun clearAll() {
        for ((_, anchor) in managedAnchors) {
            try {
                anchor.nativeAnchor?.detach()
            } catch (_: Throwable) {
            }
        }
        managedAnchors.clear()
    }
}
