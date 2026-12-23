package com.spatialos.engine.tracking.planes

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer

/**
 * Tessellates physical plane boundary polygons into native GPU-compatible vertex
 * and index buffers for rendering wireframe outlines and translucent surface fills.
 */
class PlaneVisualizer {

    companion object {
        private val EMPTY_FLOAT_BUFFER: FloatBuffer = ByteBuffer.allocateDirect(0)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

        private val EMPTY_SHORT_BUFFER: ShortBuffer = ByteBuffer.allocateDirect(0)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
    }

    /**
     * Generates a line-loop mesh for the outer boundary contour of [plane].
     * Returns Pair(VertexBuffer, IndexBuffer).
     */
    fun generateBoundaryMesh(plane: DetectedPlane): Pair<FloatBuffer, ShortBuffer> {
        val vertices = plane.polygonVertices
        val count = vertices.size
        if (count < 2) {
            return Pair(EMPTY_FLOAT_BUFFER, EMPTY_SHORT_BUFFER)
        }

        // 3 floats per vertex (x, y, z)
        val vBuffer = ByteBuffer.allocateDirect(count * 3 * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

        for (v in vertices) {
            vBuffer.put(v.x)
            vBuffer.put(v.y)
            vBuffer.put(v.z)
        }
        vBuffer.position(0)

        // Line loop indices: (0->1, 1->2, ..., count-1->0)
        val indexCount = count * 2
        val iBuffer = ByteBuffer.allocateDirect(indexCount * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()

        for (i in 0 until count) {
            iBuffer.put(i.toShort())
            iBuffer.put(((i + 1) % count).toShort())
        }
        iBuffer.position(0)

        return Pair(vBuffer, iBuffer)
    }

    /**
     * Triangulates the convex boundary polygon into a triangle fan for translucent surface fills.
     * The first vertex is the plane center, followed by the boundary vertices.
     * Returns Pair(VertexBuffer, IndexBuffer).
     */
    fun generatePolygonTriangles(plane: DetectedPlane): Pair<FloatBuffer, ShortBuffer> {
        val vertices = plane.polygonVertices
        val count = vertices.size
        if (count < 3) {
            return Pair(EMPTY_FLOAT_BUFFER, EMPTY_SHORT_BUFFER)
        }

        val totalVertices = count + 1 // Center vertex + boundary vertices
        val vBuffer = ByteBuffer.allocateDirect(totalVertices * 3 * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

        // Vertex 0: Center position
        val center = plane.centerPose.translation
        vBuffer.put(center.x)
        vBuffer.put(center.y)
        vBuffer.put(center.z)

        // Boundary vertices
        for (v in vertices) {
            vBuffer.put(v.x)
            vBuffer.put(v.y)
            vBuffer.put(v.z)
        }
        vBuffer.position(0)

        // Triangles connecting center (0) to (i, i+1)
        val triangleCount = count
        val iBuffer = ByteBuffer.allocateDirect(triangleCount * 3 * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()

        for (i in 1..count) {
            val next = if (i == count) 1 else i + 1
            iBuffer.put(0.toShort())
            iBuffer.put(i.toShort())
            iBuffer.put(next.toShort())
        }
        iBuffer.position(0)

        return Pair(vBuffer, iBuffer)
    }
}
