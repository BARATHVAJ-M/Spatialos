package com.spatialos.engine.core.math

/**
 * 3D parametric ray defined as R(t) = origin + t * direction, with t >= 0.
 */
data class Ray3D(
    val origin: Vector3f,
    val direction: Vector3f
) {
    init {
        require(direction.lengthSquared() > MathUtils.EPSILON) { "Ray direction cannot be zero" }
    }

    /**
     * Normalized direction vector guaranteed during instantiation.
     */
    val normalizedDirection: Vector3f = direction.normalized()

    /**
     * Computes the 3D world coordinate at distance [distance] along the ray.
     */
    fun getPoint(distance: Float): Vector3f = origin + (normalizedDirection * distance)
}
