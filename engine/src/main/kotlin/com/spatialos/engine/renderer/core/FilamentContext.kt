package com.spatialos.engine.renderer.core

import android.content.Context
import android.view.Surface
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.spatialos.engine.core.contracts.IRendererModule
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.core.math.Matrix4f
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.types.PresentationMode
import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.renderer.assets.AssetRegistry
import com.spatialos.engine.renderer.assets.ModelLoader
import com.spatialos.engine.renderer.camera.CameraBackgroundQuad
import com.spatialos.engine.renderer.camera.CameraStreamBinder
import java.io.File

/**
 * Central graphics context managing Google Filament singletons:
 * [Engine], [Renderer], [Scene], [View], [Camera], and [SwapChain].
 *
 * Implements [IRendererModule] to provide a unified 3D rendering facade.
 */
class FilamentContext(private val context: Context) : IRendererModule {

    private val logTag = "FilamentContext"

    var engine: Engine? = null
        private set

    var renderer: Renderer? = null
        private set

    var scene: Scene? = null
        private set

    var view: View? = null
        private set

    var camera: Camera? = null
        private set

    private var cameraEntity: Int = 0

    var swapChain: SwapChain? = null
        private set

    var modelLoader: ModelLoader? = null
        private set

    var assetRegistry: AssetRegistry? = null
        private set

    var viewportWidth: Int = 0
        private set

    var viewportHeight: Int = 0
        private set

    var cameraStreamBinder: CameraStreamBinder? = null
        private set

    var cameraBackgroundQuad: CameraBackgroundQuad? = null
        private set

    var presentationMode: PresentationMode = PresentationMode.HANDHELD_PHONE

    private val eyeMatrixBuffer = DoubleArray(16)
    private val projMatrixBuffer = DoubleArray(16)

    @Volatile
    var isInitialized: Boolean = false
        private set

    override fun init(surface: Any, width: Int, height: Int): EngineResult<Unit> {
        if (isInitialized) {
            EngineLogger.w(logTag, "FilamentContext is already initialized")
            return EngineResult.success(Unit)
        }

        return try {
            EngineLogger.i(logTag, "Initializing Filament native libraries")
            Filament.init()

            // Create Filament Engine (defaults to GLES for Mali-G57 stability)
            val eng = Engine.create()
            val rnd = eng.createRenderer()
            val scn = eng.createScene()
            val vw = eng.createView()

            // Create Camera entity
            val camEntity = EntityManager.get().create()
            val cam = eng.createCamera(camEntity)

            vw.scene = scn
            vw.camera = cam
            vw.viewport = Viewport(0, 0, width, height)

            val reg = AssetRegistry(eng, scn)
            val ldr = ModelLoader(eng, context)

            val csb = CameraStreamBinder(eng)
            csb.createCameraTexture()
            val texResult = csb.bindToFilament()

            var bgQuad: CameraBackgroundQuad? = null
            if (texResult is EngineResult.Success) {
                val quad = CameraBackgroundQuad(eng, context)
                val quadResult = quad.init(texResult.data)
                if (quadResult is EngineResult.Success) {
                    scn.addEntity(quad.entity)
                    bgQuad = quad
                    EngineLogger.i(logTag, "CameraBackgroundQuad successfully attached to Filament Scene")
                } else if (quadResult is EngineResult.Failure) {
                    EngineLogger.w(logTag, "Failed to initialize CameraBackgroundQuad: ${quadResult.error}")
                }
            }

            engine = eng
            renderer = rnd
            scene = scn
            view = vw
            camera = cam
            cameraEntity = camEntity
            assetRegistry = reg
            modelLoader = ldr
            cameraStreamBinder = csb
            cameraBackgroundQuad = bgQuad
            viewportWidth = width
            viewportHeight = height

            if (surface is Surface && surface.isValid) {
                swapChain = eng.createSwapChain(surface)
                EngineLogger.i(logTag, "Created initial SwapChain for Surface")
            }

            isInitialized = true
            EngineLogger.i(logTag, "FilamentContext initialized successfully ($width x $height)")
            EngineResult.success(Unit)
        } catch (t: Throwable) {
            EngineLogger.e(logTag, "Failed to initialize FilamentContext", t)
            destroy()
            EngineResult.failure(EngineError.RendererInitializationFailed(t))
        }
    }

    /**
     * Binds a new Android [Surface] to the existing graphics context.
     */
    fun onSurfaceCreated(surface: Surface) {
        val eng = engine ?: return
        if (!surface.isValid) return

        try {
            swapChain?.let { eng.destroySwapChain(it) }
            swapChain = eng.createSwapChain(surface)
            EngineLogger.i(logTag, "Recreated SwapChain for active Surface")
        } catch (t: Throwable) {
            EngineLogger.e(logTag, "Failed to recreate SwapChain", t)
        }
    }

    override fun onSurfaceResized(width: Int, height: Int) {
        viewportWidth = width
        viewportHeight = height
        view?.viewport = Viewport(0, 0, width, height)
        EngineLogger.d(logTag) { "Viewport resized: $width x $height" }
    }

    /**
     * Releases the active [SwapChain] when the Android Surface is destroyed.
     */
    fun onSurfaceDestroyed() {
        val eng = engine ?: return
        val sc = swapChain ?: return

        try {
            eng.destroySwapChain(sc)
            swapChain = null
            EngineLogger.i(logTag, "Destroyed SwapChain on surface destruction")
        } catch (t: Throwable) {
            EngineLogger.w(logTag, "Error destroying SwapChain", t)
        }
    }

    override fun renderFrame(cameraPose: Pose, viewMatrix: Matrix4f, projMatrix: Matrix4f) {
        val rnd = renderer ?: return
        val sc = swapChain ?: return
        val vw = view ?: return
        val cam = camera ?: return

        // 1. Synchronize camera World Transform (Model Matrix) and Projection matrices
        val cameraModelMatrix = cameraPose.toMatrix()
        val mElements = cameraModelMatrix.values
        val pElements = projMatrix.values
        for (i in 0..15) {
            eyeMatrixBuffer[i] = mElements[i].toDouble()
            projMatrixBuffer[i] = pElements[i].toDouble()
        }
        cam.setModelMatrix(eyeMatrixBuffer)
        cam.setCustomProjection(projMatrixBuffer, 0.05, 100.0)

        // 2. Render frame to swapChain with guaranteed endFrame execution
        if (rnd.beginFrame(sc, System.nanoTime())) {
            try {
                when (presentationMode) {
                    PresentationMode.HANDHELD_PHONE -> {
                        vw.viewport = Viewport(0, 0, viewportWidth, viewportHeight)
                        rnd.render(vw)
                    }
                    PresentationMode.STEREO_VIEWER -> {
                        val halfWidth = viewportWidth / 2
                        // Left eye viewport
                        vw.viewport = Viewport(0, 0, halfWidth, viewportHeight)
                        rnd.render(vw)
                        // Right eye viewport
                        vw.viewport = Viewport(halfWidth, 0, halfWidth, viewportHeight)
                        rnd.render(vw)
                    }
                }
            } finally {
                rnd.endFrame()
            }
        }
    }

    override fun loadModel(modelId: String, assetPath: String): EngineResult<Unit> {
        val ldr = modelLoader ?: return EngineResult.failure(
            EngineError.RendererInitializationFailed(IllegalStateException("ModelLoader not initialized"))
        )
        val reg = assetRegistry ?: return EngineResult.failure(
            EngineError.RendererInitializationFailed(IllegalStateException("AssetRegistry not initialized"))
        )

        val result = ldr.loadModelFromAssets(assetPath)
        return when (result) {
            is EngineResult.Success -> {
                reg.registerAsset(modelId, result.data)
                EngineResult.success(Unit)
            }
            is EngineResult.Failure -> EngineResult.failure(result.error)
        }
    }

    /**
     * Loads a binary glTF (.glb) model directly from local filesystem storage [file].
     */
    fun loadModelFromFile(modelId: String, file: File): EngineResult<Unit> {
        val ldr = modelLoader ?: return EngineResult.failure(
            EngineError.RendererInitializationFailed(IllegalStateException("ModelLoader not initialized"))
        )
        val reg = assetRegistry ?: return EngineResult.failure(
            EngineError.RendererInitializationFailed(IllegalStateException("AssetRegistry not initialized"))
        )

        val result = ldr.loadModelFromFile(file)
        return when (result) {
            is EngineResult.Success -> {
                reg.registerAsset(modelId, result.data)
                EngineResult.success(Unit)
            }
            is EngineResult.Failure -> EngineResult.failure(result.error)
        }
    }

    override fun removeModel(modelId: String): EngineResult<Unit> {
        val reg = assetRegistry ?: return EngineResult.success(Unit)
        val ldr = modelLoader ?: return EngineResult.success(Unit)

        val asset = reg.unregisterAsset(modelId)
        if (asset != null) {
            ldr.destroyAsset(asset)
        }
        return EngineResult.success(Unit)
    }

    override fun destroy() {
        EngineLogger.i(logTag, "Destroying FilamentContext in strict reverse creation order")
        val eng = engine

        if (eng != null) {
            try {
                cameraBackgroundQuad?.let {
                    scene?.removeEntity(it.entity)
                    it.destroy()
                }
                cameraBackgroundQuad = null

                cameraStreamBinder?.release()
                cameraStreamBinder = null

                assetRegistry?.clear()
                assetRegistry = null

                modelLoader?.destroy()
                modelLoader = null

                swapChain?.let { eng.destroySwapChain(it) }
                swapChain = null

                view?.let { eng.destroyView(it) }
                view = null

                scene?.let { eng.destroyScene(it) }
                scene = null

                if (cameraEntity != 0) {
                    eng.destroyCameraComponent(cameraEntity)
                    EntityManager.get().destroy(cameraEntity)
                    cameraEntity = 0
                }
                camera = null

                renderer?.let { eng.destroyRenderer(it) }
                renderer = null

                eng.destroy()
            } catch (t: Throwable) {
                EngineLogger.e(logTag, "Error during Filament teardown", t)
            } finally {
                engine = null
                isInitialized = false
            }
        }
    }
}
