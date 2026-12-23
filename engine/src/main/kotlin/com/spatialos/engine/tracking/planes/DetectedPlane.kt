package com.spatialos.engine.tracking.planes

import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.core.types.PlaneType

/**
 * Immutable snapshot of an identified physical planar surface (table, floor, wall).
 */
data class DetectedPlane(
    val id: String,
    val type: PlaneType,
    val centerPose: Pose,
    val extentX: Float,
    val extentZ: Float,
    val polygonVertices: List<Vector3f>
) {
    /**
     * Approximate physical area of the detected plane in square meters.
     */
    val areaM2: Float
        get() = extentX * extentZ

    /**
     * Determines whether [worldPoint] lies within the physical 2D boundary polygon of this plane.
     */
    fun isPoseInPolygon(worldPoint: Vector3f): Boolean {
        val count = polygonVertices.size
        if (count < 3) return false

        val invPose = centerPose.inverse()
        val localPt = invPose.rotation.rotate(worldPoint - centerPose.translation)

        // Transform vertices to local plane space once before running ray-casting
        val localVertices = Array(count) { index ->
            invPose.rotation.rotate(polygonVertices[index] - centerPose.translation)
        }

        var inside = false
        var j = count - 1
        for (i in 0 until count) {
            val vi = localVertices[i]
            val vj = localVertices[j]

            val dz = vj.z - vi.z
            if (kotlin.math.abs(dz) > 1e-6f) {
                val intersect = ((vi.z > localPt.z) != (vj.z > localPt.z)) &&
                    (localPt.x < (vj.x - vi.x) * (localPt.z - vi.z) / dz + vi.x)

                if (intersect) {
                    inside = !inside
                }
            }
            j = i
        }
        return inside
    }
}
