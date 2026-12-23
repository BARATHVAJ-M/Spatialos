package com.spatialos.engine.renderer.camera

import android.content.Context
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.VertexBuffer
import com.google.ar.core.Coordinates2d
import com.google.ar.core.Frame
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.diagnostics.logging.EngineLogger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer

/**
 * Constructs and manages the full-screen camera passthrough background quad in Google Filament.
 *
 * Implements:
 * - 4-vertex device-clip quad covering NDC coordinates [-1, 1]
 * - Unlit flat shader material from 'materials/camera_stream_flat.filamat'
 * - Background priority 7 (rendered behind all 3D virtual objects)
 * - Per-frame ARCore UV coordinate transformation for aspect ratio alignment without stretching
 */
class CameraBackgroundQuad(
    private val engine: Engine,
    private val context: Context
) {

    private val logTag = "CameraBackgroundQuad"

    companion object {
        private const val MATERIAL_ASSET_PATH = "materials/camera_stream_flat.filamat"
        private const val CAMERA_TEXTURE_PARAM = "cameraTexture"
        private const val UV_TRANSFORM_PARAM = "uvTransform"
        private const val VERTEX_COUNT = 4

        // 4 vertices in Normalized Device Coordinates (NDC) at far plane (Z = 0.9999f)
        private val QUAD_VERTICES = floatArrayOf(
            -1.0f, -1.0f, 0.9999f,
             1.0f, -1.0f, 0.9999f,
            -1.0f,  1.0f, 0.9999f,
             1.0f,  1.0f, 0.9999f
        )

        // Default UV coordinates (Normalized 0.0 to 1.0)
        private val DEFAULT_UVS = floatArrayOf(
            0.0f, 0.0f,
            1.0f, 0.0f,
            0.0f, 1.0f,
            1.0f, 1.0f
        )

        // Two counter-clockwise triangles forming the screen quad
        private val INDICES = shortArrayOf(0, 1, 2, 1, 3, 2)

        private val IDENTITY_MATRIX = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        )
    }

    /** Filament entity holding the renderable quad component. */
    val entity: Int = EntityManager.get().create()

    private var vertexBuffer: VertexBuffer? = null
    private var indexBuffer: IndexBuffer? = null
    private var material: Material? = null
    private var materialInstance: MaterialInstance? = null

    private val uvBuffer: FloatBuffer = ByteBuffer.allocateDirect(DEFAULT_UVS.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(DEFAULT_UVS)
            rewind()
        }

    private var transformedUvBuffer: FloatBuffer? = null

    /**
     * Initializes the background quad geometry, compiles the camera shader,
     * and sets up the renderable component.
     */
    fun init(cameraTexture: Texture): EngineResult<Unit> {
        return try {
            EngineLogger.i(logTag, "Initializing CameraBackgroundQuad (entity=$entity)")

            // 1. Build VertexBuffer (positions in slot 0, UVs in slot 1)
            val vb = VertexBuffer.Builder()
                .vertexCount(VERTEX_COUNT)
                .bufferCount(2)
                .attribute(
                    VertexBuffer.VertexAttribute.POSITION,
                    0,
                    VertexBuffer.AttributeType.FLOAT3,
                    0,
                    3 * 4
                )
                .attribute(
                    VertexBuffer.VertexAttribute.UV0,
                    1,
                    VertexBuffer.AttributeType.FLOAT2,
                    0,
                    2 * 4
                )
                .build(engine)

            vb.setBufferAt(engine, 0, FloatBuffer.wrap(QUAD_VERTICES))
            vb.setBufferAt(engine, 1, uvBuffer)
            vertexBuffer = vb

            // 2. Build IndexBuffer
            val ib = IndexBuffer.Builder()
                .indexCount(INDICES.size)
                .bufferType(IndexBuffer.Builder.IndexType.USHORT)
                .build(engine)

            ib.setBuffer(engine, ShortBuffer.wrap(INDICES))
            indexBuffer = ib

            // 3. Load precompiled flat camera material
            val matBytes = context.assets.open(MATERIAL_ASSET_PATH).use { it.readBytes() }
            val matBuffer = ByteBuffer.allocateDirect(matBytes.size).apply {
                put(matBytes)
                position(0)
            }

            val mat = Material.Builder()
                .payload(matBuffer, matBuffer.remaining())
                .build(engine)
            material = mat

            val matInst = mat.createInstance()

            // 4. Bind cameraTexture sampler and identity UV transform
            val sampler = TextureSampler(
                TextureSampler.MinFilter.LINEAR,
                TextureSampler.MagFilter.LINEAR,
                TextureSampler.WrapMode.CLAMP_TO_EDGE
            )
            matInst.setParameter(CAMERA_TEXTURE_PARAM, cameraTexture, sampler)
            matInst.setParameter(
                UV_TRANSFORM_PARAM,
                MaterialInstance.FloatElement.FLOAT4,
                IDENTITY_MATRIX,
                0,
                4
            )
            materialInstance = matInst

            // 5. Build RenderableComponent with priority 7 (background, drawn behind virtual models)
            RenderableManager.Builder(1)
                .castShadows(false)
                .receiveShadows(false)
                .culling(false)
                .priority(7)
                .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib)
                .material(0, matInst)
                .build(engine, entity)

            EngineLogger.i(logTag, "CameraBackgroundQuad initialized successfully with priority 7")
            EngineResult.success(Unit)
        } catch (t: Throwable) {
            EngineLogger.e(logTag, "Failed to initialize CameraBackgroundQuad", t)
            destroy()
            EngineResult.failure(EngineError.RendererInitializationFailed(t))
        }
    }

    /**
     * Synchronizes display geometry and updates UV coordinates according to ARCore display orientation.
     */
    fun update(frame: Frame) {
        val vb = vertexBuffer ?: return

        if (transformedUvBuffer == null || frame.hasDisplayGeometryChanged()) {
            val dest = transformedUvBuffer ?: ByteBuffer.allocateDirect(DEFAULT_UVS.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .also { transformedUvBuffer = it }

            uvBuffer.rewind()
            frame.transformCoordinates2d(
                Coordinates2d.VIEW_NORMALIZED,
                uvBuffer,
                Coordinates2d.TEXTURE_NORMALIZED,
                dest
            )

            // Adjust vertical coordinates to match OpenGL / Filament conventions
            for (i in 1 until (VERTEX_COUNT * 2) step 2) {
                dest.put(i, 1.0f - dest.get(i))
            }
            dest.rewind()

            vb.setBufferAt(engine, 1, dest)
        }
    }

    /**
     * Releases all native C++ GPU buffers and destroys the Filament entity in strict reverse order.
     */
    fun destroy() {
        EngineLogger.i(logTag, "Destroying CameraBackgroundQuad native allocations")

        try {
            if (entity != 0) {
                engine.destroyEntity(entity)
                EntityManager.get().destroy(entity)
            }
        } catch (t: Throwable) {
            EngineLogger.w(logTag, "Error destroying quad entity", t)
        }

        vertexBuffer?.let {
            try {
                engine.destroyVertexBuffer(it)
            } catch (t: Throwable) {
                EngineLogger.w(logTag, "Error destroying VertexBuffer", t)
            }
        }
        vertexBuffer = null

        indexBuffer?.let {
            try {
                engine.destroyIndexBuffer(it)
            } catch (t: Throwable) {
                EngineLogger.w(logTag, "Error destroying IndexBuffer", t)
            }
        }
        indexBuffer = null

        materialInstance?.let {
            try {
                engine.destroyMaterialInstance(it)
            } catch (t: Throwable) {
                EngineLogger.w(logTag, "Error destroying MaterialInstance", t)
            }
        }
        materialInstance = null

        material?.let {
            try {
                engine.destroyMaterial(it)
            } catch (t: Throwable) {
                EngineLogger.w(logTag, "Error destroying Material", t)
            }
        }
        material = null
    }
}
