package com.spatialos.engine.renderer.reticle

import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Scene
import com.google.android.filament.VertexBuffer
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.diagnostics.logging.EngineLogger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin

/**
 * Constructs and manages the 3D circular placement reticle mesh in the Filament [Scene].
 */
class ReticleRenderer(
    private val engine: Engine,
    private val scene: Scene,
    private val config: ReticleConfig = ReticleConfig()
) {

    private val logTag = "ReticleRenderer"

    var reticleEntity: Int = 0
        private set

    private var vertexBuffer: VertexBuffer? = null
    private var indexBuffer: IndexBuffer? = null
    private var isAttachedToScene = false

    private val transformBuffer = DoubleArray(16)
    val animator = ReticleAnimator(config)

    /**
     * Constructs the circular annulus mesh geometry and registers the renderable entity.
     */
    fun init(materialInstance: MaterialInstance? = null): EngineResult<Unit> {
        if (reticleEntity != 0) return EngineResult.success(Unit)

        return try {
            val segments = config.ringSegments
            val vertexCount = (segments + 1) * 2

            // Allocate native vertex buffer (POSITION only: 3 floats per vertex)
            val vData = ByteBuffer.allocateDirect(vertexCount * 3 * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()

            val angleStep = (2.0 * Math.PI / segments).toFloat()
            for (i in 0..segments) {
                val theta = i * angleStep
                val cosT = cos(theta)
                val sinT = sin(theta)

                // Outer vertex (x, y, z) in local horizontal X-Z plane
                vData.put(config.outerRadiusMeters * cosT)
                vData.put(0.0f)
                vData.put(config.outerRadiusMeters * sinT)

                // Inner vertex (x, y, z)
                vData.put(config.innerRadiusMeters * cosT)
                vData.put(0.0f)
                vData.put(config.innerRadiusMeters * sinT)
            }
            vData.position(0)

            val vBuffer = VertexBuffer.Builder()
                .vertexCount(vertexCount)
                .bufferCount(1)
                .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 3 * 4)
                .build(engine)

            vBuffer.setBufferAt(engine, 0, vData)
            vertexBuffer = vBuffer

            // Allocate native index buffer (TRIANGLES: 6 indices per segment)
            val indexCount = segments * 6
            val iData = ByteBuffer.allocateDirect(indexCount * 2)
                .order(ByteOrder.nativeOrder())
                .asShortBuffer()

            for (i in 0 until segments) {
                val outer1 = (i * 2).toShort()
                val inner1 = (i * 2 + 1).toShort()
                val outer2 = ((i + 1) * 2).toShort()
                val inner2 = ((i + 1) * 2 + 1).toShort()

                // Triangle 1
                iData.put(outer1)
                iData.put(inner1)
                iData.put(outer2)

                // Triangle 2
                iData.put(outer2)
                iData.put(inner1)
                iData.put(inner2)
            }
            iData.position(0)

            val iBuffer = IndexBuffer.Builder()
                .indexCount(indexCount)
                .bufferType(IndexBuffer.Builder.IndexType.USHORT)
                .build(engine)

            iBuffer.setBuffer(engine, iData)
            indexBuffer = iBuffer

            // Create Renderable entity
            val entity = EntityManager.get().create()
            val builder = RenderableManager.Builder(1)
                .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vBuffer, iBuffer, 0, indexCount)
                .culling(false)
                .receiveShadows(false)
                .castShadows(false)

            if (materialInstance != null) {
                builder.material(0, materialInstance)
            }

            builder.build(engine, entity)
            reticleEntity = entity

            EngineLogger.i(logTag, "Reticle entity created successfully (entity=$entity)")
            EngineResult.success(Unit)
        } catch (t: Throwable) {
            EngineLogger.e(logTag, "Failed to initialize reticle mesh", t)
            destroy()
            EngineResult.failure(EngineError.RendererInitializationFailed(t))
        }
    }

    /**
     * Updates reticle world placement pose and visibility state.
     */
    fun updatePose(pose: Pose, isVisible: Boolean, deltaTimeSeconds: Float = 0.016f) {
        val entity = reticleEntity
        if (entity == 0) return

        animator.update(deltaTimeSeconds, isVisible)

        val shouldBeVisible = isVisible && animator.currentAlpha > 0.01f
        if (shouldBeVisible && !isAttachedToScene) {
            scene.addEntity(entity)
            isAttachedToScene = true
        } else if (!shouldBeVisible && isAttachedToScene) {
            scene.removeEntity(entity)
            isAttachedToScene = false
        }

        if (isAttachedToScene) {
            // Apply scale pulse from animator
            val scale = animator.currentScale
            val m = pose.toMatrix().values
            for (col in 0..2) {
                for (row in 0..2) {
                    transformBuffer[col * 4 + row] = (m[col * 4 + row] * scale).toDouble()
                }
            }
            // Affine bottom row [0, 0, 0, 1]
            transformBuffer[3] = 0.0
            transformBuffer[7] = 0.0
            transformBuffer[11] = 0.0

            // Translation column
            transformBuffer[12] = pose.translation.x.toDouble()
            transformBuffer[13] = pose.translation.y.toDouble()
            transformBuffer[14] = pose.translation.z.toDouble()
            transformBuffer[15] = 1.0

            val tm = engine.transformManager
            val inst = tm.getInstance(entity)
            if (inst != 0) {
                tm.setTransform(inst, transformBuffer)
            }
        }
    }

    /**
     * Cleans up all native Filament buffers and entity references.
     */
    fun destroy() {
        val entity = reticleEntity
        if (entity != 0) {
            if (isAttachedToScene) {
                scene.removeEntity(entity)
                isAttachedToScene = false
            }
            engine.destroyEntity(entity)
            EntityManager.get().destroy(entity)
            reticleEntity = 0
        }

        vertexBuffer?.let { engine.destroyVertexBuffer(it) }
        vertexBuffer = null

        indexBuffer?.let { engine.destroyIndexBuffer(it) }
        indexBuffer = null

        animator.reset()
        EngineLogger.i(logTag, "Reticle renderer destroyed")
    }
}
