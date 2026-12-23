package com.spatialos.engine.core.math

import kotlin.math.tan

/**
 * 4x4 Column-Major Transformation Matrix.
 * Compatible with OpenGL, Filament, and ARCore camera matrices.
 *
 * Column-major index mapping: values[col * 4 + row]
 *   | 0   4   8  12 |
 *   | 1   5   9  13 |
 *   | 2   6  10  14 |
 *   | 3   7  11  15 |
 */
class Matrix4f(
    val values: FloatArray = FloatArray(16)
) {
    init {
        require(values.size == 16) { "Matrix4f values array must have length 16" }
    }

    operator fun get(row: Int, col: Int): Float = values[col * 4 + row]

    operator fun set(row: Int, col: Int, value: Float) {
        values[col * 4 + row] = value
    }

    operator fun times(other: Matrix4f): Matrix4f {
        val res = Matrix4f()
        multiply(other, res)
        return res
    }

    /**
     * Zero-allocation matrix multiplication: result = this * rhs.
     * Safely handles aliasing (when result === this or result === rhs).
     */
    fun multiply(rhs: Matrix4f, result: Matrix4f) {
        // If result shares memory with inputs, use a temporary scratch buffer to prevent aliasing corruption
        val target = if (result === this || result === rhs) FloatArray(16) else result.values
        val a = this.values
        val b = rhs.values

        for (col in 0..3) {
            val b0 = b[col * 4 + 0]
            val b1 = b[col * 4 + 1]
            val b2 = b[col * 4 + 2]
            val b3 = b[col * 4 + 3]

            target[col * 4 + 0] = a[0] * b0 + a[4] * b1 + a[8] * b2 + a[12] * b3
            target[col * 4 + 1] = a[1] * b0 + a[5] * b1 + a[9] * b2 + a[13] * b3
            target[col * 4 + 2] = a[2] * b0 + a[6] * b1 + a[10] * b2 + a[14] * b3
            target[col * 4 + 3] = a[3] * b0 + a[7] * b1 + a[11] * b2 + a[15] * b3
        }

        if (target !== result.values) {
            System.arraycopy(target, 0, result.values, 0, 16)
        }
    }

    /**
     * Transforms a 3D point (w = 1.0) with perspective division.
     */
    fun transformPoint(p: Vector3f): Vector3f {
        val v = values
        val x = v[0] * p.x + v[4] * p.y + v[8] * p.z + v[12]
        val y = v[1] * p.x + v[5] * p.y + v[9] * p.z + v[13]
        val z = v[2] * p.x + v[6] * p.y + v[10] * p.z + v[14]
        val w = v[3] * p.x + v[7] * p.y + v[11] * p.z + v[15]

        return if (w != 0f && w != 1f) {
            val invW = 1.0f / w
            Vector3f(x * invW, y * invW, z * invW)
        } else {
            Vector3f(x, y, z)
        }
    }

    /**
     * Transforms a 3D direction vector (w = 0.0), ignoring translation.
     */
    fun transformDirection(d: Vector3f): Vector3f {
        val v = values
        return Vector3f(
            v[0] * d.x + v[4] * d.y + v[8] * d.z,
            v[1] * d.x + v[5] * d.y + v[9] * d.z,
            v[2] * d.x + v[6] * d.y + v[10] * d.z
        )
    }

    fun transpose(): Matrix4f {
        val res = Matrix4f()
        val s = values
        val d = res.values
        for (row in 0..3) {
            for (col in 0..3) {
                d[row * 4 + col] = s[col * 4 + row]
            }
        }
        return res
    }

    fun copy(): Matrix4f {
        val res = Matrix4f()
        System.arraycopy(values, 0, res.values, 0, 16)
        return res
    }

    /**
     * Computes analytical 4x4 matrix inverse using Laplace expansion.
     * Returns null if matrix is singular (determinant near 0).
     */
    fun inverse(): Matrix4f? {
        val m = values
        val inv = FloatArray(16)

        inv[0] = m[5] * m[10] * m[15] - m[5] * m[11] * m[14] - m[9] * m[6] * m[15] +
                m[9] * m[7] * m[14] + m[13] * m[6] * m[11] - m[13] * m[7] * m[10]
        inv[4] = -m[4] * m[10] * m[15] + m[4] * m[11] * m[14] + m[8] * m[6] * m[15] -
                m[8] * m[7] * m[14] - m[12] * m[6] * m[11] + m[12] * m[7] * m[10]
        inv[8] = m[4] * m[9] * m[15] - m[4] * m[11] * m[13] - m[8] * m[5] * m[15] +
                m[8] * m[7] * m[13] + m[12] * m[5] * m[11] - m[12] * m[7] * m[9]
        inv[12] = -m[4] * m[9] * m[14] + m[4] * m[10] * m[13] + m[8] * m[5] * m[14] -
                m[8] * m[6] * m[13] - m[12] * m[5] * m[10] + m[12] * m[6] * m[9]

        inv[1] = -m[1] * m[10] * m[15] + m[1] * m[11] * m[14] + m[9] * m[2] * m[15] -
                m[9] * m[3] * m[14] - m[13] * m[2] * m[11] + m[13] * m[3] * m[10]
        inv[5] = m[0] * m[10] * m[15] - m[0] * m[11] * m[14] - m[8] * m[2] * m[15] +
                m[8] * m[3] * m[14] + m[12] * m[2] * m[11] - m[12] * m[3] * m[10]
        inv[9] = -m[0] * m[9] * m[15] + m[0] * m[11] * m[13] + m[8] * m[1] * m[15] -
                m[8] * m[3] * m[13] - m[12] * m[1] * m[11] + m[12] * m[3] * m[9]
        inv[13] = m[0] * m[9] * m[14] - m[0] * m[10] * m[13] - m[8] * m[1] * m[14] +
                m[8] * m[2] * m[13] + m[12] * m[1] * m[10] - m[12] * m[2] * m[9]

        inv[2] = m[1] * m[6] * m[15] - m[1] * m[7] * m[14] - m[5] * m[2] * m[15] +
                m[5] * m[3] * m[14] + m[13] * m[2] * m[7] - m[13] * m[3] * m[6]
        inv[6] = -m[0] * m[6] * m[15] + m[0] * m[7] * m[14] + m[4] * m[2] * m[15] -
                m[4] * m[3] * m[14] - m[12] * m[2] * m[7] + m[12] * m[3] * m[6]
        inv[10] = m[0] * m[5] * m[15] - m[0] * m[7] * m[13] - m[4] * m[1] * m[15] +
                m[4] * m[3] * m[13] + m[12] * m[1] * m[7] - m[12] * m[3] * m[5]
        inv[14] = -m[0] * m[5] * m[14] + m[0] * m[6] * m[13] + m[4] * m[1] * m[14] -
                m[4] * m[2] * m[13] - m[12] * m[1] * m[6] + m[12] * m[2] * m[5]

        inv[3] = -m[1] * m[6] * m[11] + m[1] * m[7] * m[10] + m[5] * m[2] * m[11] -
                m[5] * m[3] * m[10] - m[9] * m[2] * m[7] + m[9] * m[3] * m[6]
        inv[7] = m[0] * m[6] * m[11] - m[0] * m[7] * m[10] - m[4] * m[2] * m[11] +
                m[4] * m[3] * m[10] + m[8] * m[2] * m[7] - m[8] * m[3] * m[6]
        inv[11] = -m[0] * m[5] * m[11] + m[0] * m[7] * m[9] + m[4] * m[1] * m[11] -
                m[4] * m[3] * m[9] - m[8] * m[1] * m[7] + m[8] * m[3] * m[5]
        inv[15] = m[0] * m[5] * m[10] - m[0] * m[6] * m[9] - m[4] * m[1] * m[10] +
                m[4] * m[2] * m[9] + m[8] * m[1] * m[6] - m[8] * m[2] * m[5]

        val det = m[0] * inv[0] + m[1] * inv[4] + m[2] * inv[8] + m[3] * inv[12]
        if (kotlin.math.abs(det) < MathUtils.EPSILON) return null

        val invDet = 1.0f / det
        val result = Matrix4f()
        for (i in 0..15) {
            result.values[i] = inv[i] * invDet
        }
        return result
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Matrix4f) return false
        return values.contentEquals(other.values)
    }

    override fun hashCode(): Int = values.contentHashCode()

    companion object {
        fun identity(): Matrix4f {
            val m = Matrix4f()
            m.values[0] = 1f
            m.values[5] = 1f
            m.values[10] = 1f
            m.values[15] = 1f
            return m
        }

        fun translation(t: Vector3f): Matrix4f {
            val m = identity()
            m.values[12] = t.x
            m.values[13] = t.y
            m.values[14] = t.z
            return m
        }

        fun scaling(s: Vector3f): Matrix4f {
            val m = identity()
            m.values[0] = s.x
            m.values[5] = s.y
            m.values[10] = s.z
            return m
        }

        fun rotation(q: Quaternionf): Matrix4f {
            val m = identity()
            val norm = q.normalized()
            val x = norm.x
            val y = norm.y
            val z = norm.z
            val w = norm.w

            val xx = x * x
            val yy = y * y
            val zz = z * z
            val xy = x * y
            val xz = x * z
            val yz = y * z
            val wx = w * x
            val wy = w * y
            val wz = w * z

            m.values[0] = 1f - 2f * (yy + zz)
            m.values[1] = 2f * (xy + wz)
            m.values[2] = 2f * (xz - wy)

            m.values[4] = 2f * (xy - wz)
            m.values[5] = 1f - 2f * (xx + zz)
            m.values[6] = 2f * (yz + wx)

            m.values[8] = 2f * (xz + wy)
            m.values[9] = 2f * (yz - wx)
            m.values[10] = 1f - 2f * (xx + yy)

            return m
        }

        fun perspective(fovYRad: Float, aspect: Float, near: Float, far: Float): Matrix4f {
            require(near > 0f && far > near && aspect > 0f) { "Invalid perspective projection parameters" }
            val m = Matrix4f()
            val tanHalfFov = tan(fovYRad * 0.5f)
            val range = far - near

            m.values[0] = 1.0f / (aspect * tanHalfFov)
            m.values[5] = 1.0f / tanHalfFov
            m.values[10] = -(far + near) / range
            m.values[11] = -1.0f
            m.values[14] = -(2.0f * far * near) / range
            m.values[15] = 0.0f
            return m
        }

        fun fromFloatArray(arr: FloatArray, offset: Int = 0): Matrix4f {
            val m = Matrix4f()
            System.arraycopy(arr, offset, m.values, 0, 16)
            return m
        }
    }
}
