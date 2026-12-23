package com.spatialos.engine.core.contracts

import com.spatialos.engine.core.math.Ray3D
import com.spatialos.engine.core.math.Vector2f

/**
 * Architectural contract governing raycasting, hit testing, and spatial gesture recognition.
 */
interface IInteractionModule {

    /** Unprojects a 2D screen coordinate into a 3D parametric ray in world space. */
    fun castRay(screenPoint: Vector2f): Ray3D

    /** Performs a ray-OBB intersection test against all active 3D models and parts. */
    fun testHit(ray: Ray3D): String?
}
