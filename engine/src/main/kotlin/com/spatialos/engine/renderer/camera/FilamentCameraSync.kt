package com.spatialos.engine.renderer.camera

import com.google.android.filament.Camera
import com.spatialos.engine.core.math.Matrix4f
import com.spatialos.engine.core.math.Pose

/**
 * Direct zero-copy transfer of 6-DoF optical View Matrix and Perspective Projection Matrix
 * from Phase 2 SLAM into the Filament [Camera] component.
 */
class FilamentCameraSync(private val camera: Camera) {

    private val viewMatrixBuffer = DoubleArray(16)
    private val projectionMatrixBuffer = DoubleArray(16)

    /**
     * Synchronizes View Matrix and Projection Matrix from ARCore tracking into the Filament camera.
     * Uses pre-allocated primitive double arrays to guarantee zero GC allocation at 60 FPS.
     */
    fun syncMatrices(
        viewMatrix: Matrix4f,
        projectionMatrix: Matrix4f,
        near: Double = 0.05,
        far: Double = 100.0
    ) {
        val vElements = viewMatrix.values
        val pElements = projectionMatrix.values

        for (i in 0..15) {
            viewMatrixBuffer[i] = vElements[i].toDouble()
            projectionMatrixBuffer[i] = pElements[i].toDouble()
        }

        camera.setModelMatrix(viewMatrixBuffer)
        camera.setCustomProjection(projectionMatrixBuffer, near, far)
    }

    /**
     * Synchronizes camera pose from a metric 6-DoF [pose].
     */
    fun syncPose(pose: Pose, projectionMatrix: Matrix4f, near: Double = 0.05, far: Double = 100.0) {
        val viewMatrix = pose.inverse().toMatrix()
        syncMatrices(viewMatrix, projectionMatrix, near, far)
    }
}
