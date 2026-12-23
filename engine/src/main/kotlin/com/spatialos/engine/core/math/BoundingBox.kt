package com.spatialos.engine.core.math

import kotlin.math.max
import kotlin.math.min

/**
 * Axis-Aligned Bounding Box (AABB) defined by minimum and maximum extents in 3D metric space.
 */
data class BoundingBox(
    val min: Vector3f,
    val max: Vector3f
) {
    val center: Vector3f get() = (min + max) * 0.5f
    val extents: Vector3f get() = (max - min) * 0.5f
    val size: Vector3f get() = max - min

    fun contains(point: Vector3f): Boolean {
        return point.x >= min.x && point.x <= max.x &&
                point.y >= min.y && point.y <= max.y &&
                point.z >= min.z && point.z <= max.z
    }

    /**
     * Tests ray-AABB intersection using the Kay-Kajiya Slab method.
     * Returns the nearest positive distance t >= 0 along the ray, or null if no intersection occurs.
     */
    fun intersects(ray: Ray3D): Float? {
        val o = ray.origin
        val d = ray.normalizedDirection

        var tMin = Float.NEGATIVE_INFINITY
        var tMax = Float.POSITIVE_INFINITY

        // X slab
        if (kotlin.math.abs(d.x) > MathUtils.EPSILON) {
            val invD = 1.0f / d.x
            var t1 = (min.x - o.x) * invD
            var t2 = (max.x - o.x) * invD
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1)
            tMax = min(tMax, t2)
            if (tMin > tMax) return null
        } else if (o.x < min.x || o.x > max.x) {
            return null
        }

        // Y slab
        if (kotlin.math.abs(d.y) > MathUtils.EPSILON) {
            val invD = 1.0f / d.y
            var t1 = (min.y - o.y) * invD
            var t2 = (max.y - o.y) * invD
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1)
            tMax = min(tMax, t2)
            if (tMin > tMax) return null
        } else if (o.y < min.y || o.y > max.y) {
            return null
        }

        // Z slab
        if (kotlin.math.abs(d.z) > MathUtils.EPSILON) {
            val invD = 1.0f / d.z
            var t1 = (min.z - o.z) * invD
            var t2 = (max.z - o.z) * invD
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1)
            tMax = min(tMax, t2)
            if (tMin > tMax) return null
        } else if (o.z < min.z || o.z > max.z) {
            return null
        }

        return when {
            tMin >= 0f -> tMin
            tMax >= 0f -> 0f // Origin is inside the box
            else -> null     // Box is behind the ray
        }
    }

    /**
     * Transforms this bounding box by an affine transformation matrix, returning a new enclosing AABB.
     */
    fun transform(matrix: Matrix4f): BoundingBox {
        val corners = arrayOf(
            Vector3f(min.x, min.y, min.z),
            Vector3f(max.x, min.y, min.z),
            Vector3f(min.x, max.y, min.z),
            Vector3f(max.x, max.y, min.z),
            Vector3f(min.x, min.y, max.z),
            Vector3f(max.x, min.y, max.z),
            Vector3f(min.x, max.y, max.z),
            Vector3f(max.x, max.y, max.z)
        )

        var newMin = Vector3f(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
        var newMax = Vector3f(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY)

        for (c in corners) {
            val tc = matrix.transformPoint(c)
            newMin = Vector3f(min(newMin.x, tc.x), min(newMin.y, tc.y), min(newMin.z, tc.z))
            newMax = Vector3f(max(newMax.x, tc.x), max(newMax.y, tc.y), max(newMax.z, tc.z))
        }

        return BoundingBox(newMin, newMax)
    }

    companion object {
        val EMPTY = BoundingBox(Vector3f.ZERO, Vector3f.ZERO)

        fun fromCenterAndExtents(center: Vector3f, extents: Vector3f): BoundingBox {
            return BoundingBox(center - extents, center + extents)
        }
    }
}
