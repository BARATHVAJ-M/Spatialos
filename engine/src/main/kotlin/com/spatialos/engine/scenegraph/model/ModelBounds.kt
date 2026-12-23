package com.spatialos.engine.scenegraph.model

import com.google.android.filament.Box
import com.spatialos.engine.core.math.BoundingBox
import com.spatialos.engine.core.math.Matrix4f
import com.spatialos.engine.core.math.Ray3D
import com.spatialos.engine.core.math.Vector3f

/**
 * Result of metric bounding box normalization for AR placement.
 *
 * @param scaleFactor Initial normalization scale factor applied to the root transform.
 * @param groundOffset Translation offset in unscaled local space ensuring the model's base sits flush on the detected plane.
 * @param originalSize Unscaled local bounding box dimensions (width, height, depth) in meters.
 * @param maxDimension The largest extent along any cardinal axis.
 */
data class NormalizationResult(
    val scaleFactor: Float,
    val groundOffset: Vector3f,
    val originalSize: Vector3f,
    val maxDimension: Float
)

/**
 * Encapsulates 3D Axis-Aligned Bounding Boxes (AABB) for a model instance
 * in both local coordinate space and transformed world coordinate space.
 *
 * Supports raycast hit testing for user gestures and metric dimension queries.
 *
 * @param localAabb Unscaled, untranslated bounding box in model coordinate space.
 * @param worldAabb Transformed bounding box positioned and scaled in world space.
 */
data class ModelBounds(
    val localAabb: BoundingBox,
    val worldAabb: BoundingBox
) {
    /** 3D world center point in metric room coordinates. */
    val center: Vector3f
        get() = worldAabb.center

    /** Dimensions (width, height, depth) in meters. */
    val size: Vector3f
        get() = worldAabb.size

    /**
     * Checks if [point] lies within the world-space bounding box.
     */
    fun contains(point: Vector3f): Boolean = worldAabb.contains(point)

    /**
     * Tests ray-AABB intersection in world space.
     * Returns the nearest positive distance along the ray or null if missed.
     */
    fun intersects(ray: Ray3D): Float? = worldAabb.intersects(ray)

    companion object {
        val EMPTY = ModelBounds(BoundingBox.EMPTY, BoundingBox.EMPTY)

        /**
         * Constructs [ModelBounds] by transforming [localAabb] with [worldTransform].
         */
        fun fromAabb(localAabb: BoundingBox, worldTransform: Matrix4f): ModelBounds {
            val worldAabb = localAabb.transform(worldTransform)
            return ModelBounds(localAabb, worldAabb)
        }

        /**
         * Constructs [ModelBounds] from a native Filament [Box] and [worldTransform].
         */
        fun fromFilamentBox(box: Box, worldTransform: Matrix4f): ModelBounds {
            val c = box.center
            val h = box.halfExtent
            val center = Vector3f(c[0], c[1], c[2])
            val halfExtent = Vector3f(h[0], h[1], h[2])
            val localAabb = BoundingBox(center - halfExtent, center + halfExtent)
            return fromAabb(localAabb, worldTransform)
        }

        /**
         * Calculates the dynamic normalization scale and ground-flush elevation offset
         * from a Filament [Box].
         *
         * @param box Native Filament bounding box extracted from gltfio asset.
         * @param targetDiameter Ergonomic inspection diameter in meters (defaults to 0.70m).
         * @param upperThreshold Maximum extent before auto-scaling down (defaults to 1.20m).
         * @param lowerThreshold Minimum extent before auto-scaling up (defaults to 0.25m).
         */
        fun calculateNormalization(
            box: Box,
            targetDiameter: Float = 0.70f,
            upperThreshold: Float = 1.20f,
            lowerThreshold: Float = 0.25f
        ): NormalizationResult {
            val c = box.center
            val h = box.halfExtent
            val size = Vector3f(h[0] * 2.0f, h[1] * 2.0f, h[2] * 2.0f)
            val maxDim = maxOf(size.x, maxOf(size.y, size.z))

            val scale = if (maxDim > upperThreshold || (maxDim < lowerThreshold && maxDim > 0.001f)) {
                (targetDiameter / maxDim).coerceIn(0.0001f, 100.0f)
            } else {
                1.0f
            }

            // Local lowest Y coordinate
            val yMin = c[1] - h[1]
            // Ground-flush offset in unscaled model space: centers X and Z, lifts Y so base is at Y=0
            val groundOffset = Vector3f(
                -c[0],
                -yMin,
                -c[2]
            )

            return NormalizationResult(
                scaleFactor = scale,
                groundOffset = groundOffset,
                originalSize = size,
                maxDimension = maxDim
            )
        }
    }
}
