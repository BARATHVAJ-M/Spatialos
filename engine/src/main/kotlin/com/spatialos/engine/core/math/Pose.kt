package com.spatialos.engine.core.math

/**
 * Immutable 6-DoF spatial pose container combining a 3D metric translation vector and a unit quaternion rotation.
 */
data class Pose(
    val translation: Vector3f = Vector3f.ZERO,
    val rotation: Quaternionf = Quaternionf.IDENTITY
) {
    /**
     * Converts this 6-DoF pose into an affine transformation matrix: M = T * R.
     */
    fun toMatrix(): Matrix4f {
        val tMat = Matrix4f.translation(translation)
        val rMat = Matrix4f.rotation(rotation)
        return tMat * rMat
    }

    /**
     * Composes this pose with [relativePose]: Result = this * relativePose.
     */
    fun compose(relativePose: Pose): Pose {
        val newTranslation = translation + rotation.rotate(relativePose.translation)
        val newRotation = rotation * relativePose.rotation
        return Pose(newTranslation, newRotation.normalized())
    }

    /**
     * Inverts this rigid body pose: Pose^-1.
     */
    fun inverse(): Pose {
        val invRot = rotation.inverted()
        val invTrans = invRot.rotate(-translation)
        return Pose(invTrans, invRot)
    }

    companion object {
        val IDENTITY = Pose(Vector3f.ZERO, Quaternionf.IDENTITY)

        fun fromMatrix(m: Matrix4f): Pose {
            val trans = Vector3f(m[0, 3], m[1, 3], m[2, 3])

            // Extract rotation quaternion from 3x3 submatrix
            val r00 = m[0, 0]; val r01 = m[0, 1]; val r02 = m[0, 2]
            val r10 = m[1, 0]; val r11 = m[1, 1]; val r12 = m[1, 2]
            val r20 = m[2, 0]; val r21 = m[2, 1]; val r22 = m[2, 2]

            val trace = r00 + r11 + r22
            val q = if (trace > 0f) {
                val s = 0.5f / kotlin.math.sqrt(trace + 1.0f)
                Quaternionf((r21 - r12) * s, (r02 - r20) * s, (r10 - r01) * s, 0.25f / s)
            } else if (r00 > r11 && r00 > r22) {
                val s = 2.0f * kotlin.math.sqrt(1.0f + r00 - r11 - r22)
                Quaternionf(0.25f * s, (r01 + r10) / s, (r02 + r20) / s, (r21 - r12) / s)
            } else if (r11 > r22) {
                val s = 2.0f * kotlin.math.sqrt(1.0f + r11 - r00 - r22)
                Quaternionf((r01 + r10) / s, 0.25f * s, (r12 + r21) / s, (r02 - r20) / s)
            } else {
                val s = 2.0f * kotlin.math.sqrt(1.0f + r22 - r00 - r11)
                Quaternionf((r02 + r20) / s, (r12 + r21) / s, 0.25f * s, (r10 - r01) / s)
            }

            return Pose(trans, q.normalized())
        }
    }
}
