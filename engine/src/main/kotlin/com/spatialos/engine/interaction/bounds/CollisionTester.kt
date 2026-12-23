package com.spatialos.engine.interaction.bounds

import com.spatialos.engine.core.math.BoundingBox
import com.spatialos.engine.core.math.Matrix4f
import com.spatialos.engine.core.math.Ray3D
import com.spatialos.engine.core.math.Vector3f
import kotlin.math.max
import kotlin.math.min

/**
 * Geometric intersection tests for 3D spatial bounding volumes.
 *
 * Implements Ray-AABB, Ray-OBB (Oriented Bounding Box via coordinate frame inversion),
 * and Sphere-AABB collision algorithms.
 */
object CollisionTester {

    /**
     * Tests intersection between [ray] and Axis-Aligned Bounding Box [aabb].
     *
     * @return Positive metric distance $t \ge 0$ along the ray to the first hit, or null if no hit.
     */
    fun testRayAabb(ray: Ray3D, aabb: BoundingBox): Float? {
        return aabb.intersects(ray)
    }

    /**
     * Tests intersection between [ray] in world coordinates and an Oriented Bounding Box (OBB)
     * defined by [localAabb] and [worldTransform].
     *
     * Inverts the world matrix to transform the ray into local box space, executes the Slab test,
     * and maps the hit point back to metric world distance.
     *
     * @return World metric distance along [ray] to hit point, or null if no hit occurs.
     */
    fun testRayObb(ray: Ray3D, localAabb: BoundingBox, worldTransform: Matrix4f): Float? {
        val invTransform = worldTransform.inverse() ?: return null

        // Transform ray into local model space
        val localOrigin = invTransform.transformPoint(ray.origin)
        val localDirection = invTransform.transformDirection(ray.normalizedDirection)

        val localRay = Ray3D(origin = localOrigin, direction = localDirection)
        val localT = localAabb.intersects(localRay) ?: return null

        // Compute local hit point and project back to world space to obtain true metric distance
        val localHitPoint = localRay.getPoint(localT)
        val worldHitPoint = worldTransform.transformPoint(localHitPoint)

        return (worldHitPoint - ray.origin).length()
    }

    /**
     * Tests intersection between a 3D sphere defined by [center] and [radius] and [aabb].
     */
    fun testSphereAabb(center: Vector3f, radius: Float, aabb: BoundingBox): Boolean {
        // Find closest point on AABB to sphere center
        val closestX = max(aabb.min.x, min(center.x, aabb.max.x))
        val closestY = max(aabb.min.y, min(center.y, aabb.max.y))
        val closestZ = max(aabb.min.z, min(center.z, aabb.max.z))

        val dx = center.x - closestX
        val dy = center.y - closestY
        val dz = center.z - closestZ

        val distanceSquared = dx * dx + dy * dy + dz * dz
        return distanceSquared <= (radius * radius)
    }
}
