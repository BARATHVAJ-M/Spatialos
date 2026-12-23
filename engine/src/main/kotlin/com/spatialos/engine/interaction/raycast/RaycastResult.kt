package com.spatialos.engine.interaction.raycast

import com.spatialos.engine.core.math.Ray3D
import com.spatialos.engine.core.math.Vector3f

/**
 * Encapsulates the outcome of a 3D raycast intersection query.
 *
 * @param isHit True if an active model or sub-part was intersected.
 * @param hitModelId Unique identifier of the intersected model instance, or null.
 * @param hitPartName Name of the specific mechanical sub-part intersected, or null.
 * @param hitPoint 3D world coordinates where the ray pierced the bounding surface.
 * @param distanceMeters Metric distance from ray origin to the intersection point.
 * @param ray The originating 3D ray used for this query.
 */
data class RaycastResult(
    val isHit: Boolean,
    val hitModelId: String? = null,
    val hitPartName: String? = null,
    val hitPoint: Vector3f = Vector3f.ZERO,
    val distanceMeters: Float = Float.MAX_VALUE,
    val ray: Ray3D
) {
    companion object {
        /**
         * Creates a miss outcome for [ray].
         */
        fun miss(ray: Ray3D): RaycastResult {
            return RaycastResult(
                isHit = false,
                hitModelId = null,
                hitPartName = null,
                hitPoint = Vector3f.ZERO,
                distanceMeters = Float.MAX_VALUE,
                ray = ray
            )
        }
    }
}
