package com.spatialos.engine.bridge.engine

import android.content.Context
import com.google.ar.core.exceptions.NotYetAvailableException
import com.spatialos.engine.application.copilot.DisassemblyWorkflow
import com.spatialos.engine.application.copilot.RepairGuideCard
import com.spatialos.engine.core.error.EngineCallbacks
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.math.Vector2f
import com.spatialos.engine.core.types.EngineState
import com.spatialos.engine.core.types.PresentationMode
import com.spatialos.engine.core.types.TrackingQuality
import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.diagnostics.metrics.EngineMetricsCollector
import com.spatialos.engine.interaction.events.InteractionDispatcher
import com.spatialos.engine.interaction.events.InteractionEvent
import com.spatialos.engine.interaction.gestures.GestureStateMachine
import com.spatialos.engine.interaction.physics.SpatialManipulator
import com.spatialos.engine.interaction.raycast.AimHistory
import com.spatialos.engine.interaction.raycast.RaycastEngine
import com.spatialos.engine.interaction.ui.FloatingMenuPanel
import com.spatialos.engine.platform.session.ArSessionManager
import com.spatialos.engine.renderer.camera.CameraBackgroundRenderer
import com.spatialos.engine.renderer.core.FilamentContext
import com.spatialos.engine.renderer.core.RenderLoop
import com.spatialos.engine.renderer.materials.PartHighlighter
import com.spatialos.engine.renderer.presentation.PresentationManager
import com.spatialos.engine.scenegraph.animation.PartAnimator
import com.spatialos.engine.scenegraph.model.ModelBounds
import com.spatialos.engine.scenegraph.model.ModelInstance
import com.spatialos.engine.scenegraph.model.ModelRegistry
import com.spatialos.engine.scenegraph.tree.SceneNode
import com.spatialos.engine.scenegraph.tree.SceneNodeTree
import com.spatialos.engine.scenegraph.annotation.SpatialAnnotationManager
import com.spatialos.engine.scenegraph.visibility.PartVisibilityManager
import com.spatialos.engine.scenegraph.section.CutAxis
import com.spatialos.engine.scenegraph.section.SymmetricCutManager
import com.spatialos.engine.core.error.AnnotationPinDto
import java.io.File
import com.spatialos.engine.tracking.planes.FloorLeveler
import com.spatialos.engine.tracking.planes.PlaneDetector
import com.spatialos.engine.tracking.anchors.SpatialAnchor
import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.tracking.slam.ArTrackingEngine
import com.spatialos.engine.tracking.slam.CameraProjection
import com.spatialos.engine.tracking.slam.PosePredictor
import com.spatialos.engine.vision.hands.HandLandmarkResult
import com.spatialos.engine.vision.hands.HandTrackingConfig
import com.spatialos.engine.vision.hands.HandTrackingPipeline
import com.spatialos.engine.interaction.ui.HandLaserPointer
import com.spatialos.engine.interaction.ui.SpatialMenuManager
import com.spatialos.engine.interaction.ui.SpatialMenuAction
import com.spatialos.engine.interaction.ui.MenuStage
import java.util.UUID

/**
 * Central pure-Kotlin coordinator facade for the Spatial XR Engine.
 *
 * Implements [EngineLifecycle] and orchestrates all 12 architectural subsystems:
 * - ARCore Session Lifecycle & 6-DoF VIO SLAM tracking
 * - Filament PBR 3D Graphics Engine & SwapChain
 * - MediaPipe ML Hand Landmark Tracking & Spatial Gestures
 * - Scene Graph, 3D Model Registry & Mechanical Part Disassembly
 * - Screen Raycasting, Collision Testing & Event Dispatching
 * - Real-time Performance Telemetry & Diagnostics
 *
 * Enforces strict decoupling with ZERO Flutter imports.
 *
 * @param context Android application or activity context.
 * @param config Initial boot configuration parameters.
 */
class SpatialXrEngine(
    val context: Context,
    var config: EngineConfig = EngineConfig()
) : EngineLifecycle {

    private val logTag = "SpatialXrEngine"

    /** Primary callback listener receiving asynchronous engine events and telemetry. */
    var callbacks: EngineCallbacks? = null

    /** Current operational state of the engine. */
    @Volatile
    var state: EngineState = EngineState.UNINITIALIZED
        private set

    // Subsystem Coordinators
    val sessionManager: ArSessionManager = ArSessionManager(context)
    val trackingEngine: ArTrackingEngine = ArTrackingEngine(sessionManager)
    val filamentContext: FilamentContext = FilamentContext(context)
    val handTrackingPipeline: HandTrackingPipeline = HandTrackingPipeline(
        context,
        HandTrackingConfig(minHandDetectionConfidence = config.handTrackingConfidence)
    )
    val partHighlighter: PartHighlighter = PartHighlighter()
    private var currentlyHighlightedEntity: Int = 0

    val modelRegistry: ModelRegistry = ModelRegistry(
        anchorProvider = { anchorId -> trackingEngine.anchorManager.getAnchor(anchorId) },
        onHighlightRequested = { partName, r, g, b, intensity ->
            highlightSubPart(partName, r, g, b, intensity)
        },
        onClearHighlightsRequested = {
            clearSubPartHighlight()
        }
    )
    val partAnimator: PartAnimator = PartAnimator(durationSeconds = config.disassemblyDurationSeconds)
    val raycastEngine: RaycastEngine = RaycastEngine(modelRegistry)
    val aimHistory: AimHistory = AimHistory()
    val spatialManipulator: SpatialManipulator = SpatialManipulator(modelRegistry)
    val gestureStateMachine: GestureStateMachine = GestureStateMachine()
    val interactionDispatcher: InteractionDispatcher = InteractionDispatcher(
        modelRegistry = modelRegistry,
        callbacks = object : EngineCallbacks {
            override fun onPartSelected(instanceId: String, partName: String) {
                callbacks?.onPartSelected(instanceId, partName)
            }
        }
    )
    val metricsCollector: EngineMetricsCollector = EngineMetricsCollector()
    val planeDetector: PlaneDetector = PlaneDetector()
    val floorLeveler: FloorLeveler = FloorLeveler()
    val posePredictor: PosePredictor get() = trackingEngine.posePredictor
    val presentationManager: PresentationManager = PresentationManager()
    val handLaserPointer: HandLaserPointer = HandLaserPointer()
    val spatialMenuManager: SpatialMenuManager = SpatialMenuManager()
    private var latestHands: List<HandLandmarkResult> = emptyList()
    val cameraBackgroundRenderer: CameraBackgroundRenderer = CameraBackgroundRenderer()
    val floatingMenuPanel: FloatingMenuPanel = FloatingMenuPanel()
    val disassemblyWorkflow: DisassemblyWorkflow = DisassemblyWorkflow(modelRegistry, partAnimator)
    val partVisibilityManager: PartVisibilityManager = PartVisibilityManager { filamentContext.engine }
    val annotationManager: SpatialAnnotationManager = SpatialAnnotationManager()
    val symmetricCutManager: SymmetricCutManager = SymmetricCutManager(partVisibilityManager)

    private var renderLoop: RenderLoop? = null
    private var lastFrameTimeNs: Long = 0L
    private var lastMetricsDispatchMs: Long = 0L

    /**
     * Initializes all underlying engine subsystems on the provided [surface].
     */
    override fun init(surface: Any, width: Int, height: Int): EngineResult<Unit> {
        if (state == EngineState.RUNNING || state == EngineState.INITIALIZING) {
            EngineLogger.w(logTag, "SpatialXrEngine is already initialized or initializing")
            return EngineResult.success(Unit)
        }

        transitionState(EngineState.INITIALIZING)
        EngineLogger.i(logTag, "Initializing SpatialXrEngine subsystems (viewport=${width}x${height})")

        // 1. Initialize ARCore Session
        val sessionResult = sessionManager.createSession()
        if (sessionResult is EngineResult.Failure) {
            transitionState(EngineState.ERROR)
            callbacks?.onEngineError(sessionResult.error)
            return EngineResult.failure(sessionResult.error)
        }

        // 2. Initialize SLAM Tracking Engine
        val trackingResult = trackingEngine.init(sessionManager)
        if (trackingResult is EngineResult.Failure) {
            transitionState(EngineState.ERROR)
            callbacks?.onEngineError(trackingResult.error)
            return EngineResult.failure(trackingResult.error)
        }

        // 3. Initialize Filament Graphics Context
        val filamentResult = filamentContext.init(surface, width, height)
        if (filamentResult is EngineResult.Failure) {
            transitionState(EngineState.ERROR)
            callbacks?.onEngineError(filamentResult.error)
            return EngineResult.failure(filamentResult.error)
        }

        // 3b. Bind camera OES hardware texture to ARCore Session & set initial presentation mode
        filamentContext.cameraStreamBinder?.cameraTextureId?.let { texId ->
            if (texId != 0) {
                sessionManager.session?.setCameraTextureName(texId)
                EngineLogger.i(logTag, "Bound ARCore session camera texture to OES ID: $texId")
            }
        }
        filamentContext.presentationMode = presentationManager.mode

        // 4. Update Raycast Viewport & Visibility Filter
        raycastEngine.viewportWidth = width
        raycastEngine.viewportHeight = height
        raycastEngine.visibilityFilter = { partName -> partVisibilityManager.isPartVisible(partName) }

        // 5. Initialize MediaPipe Hand Tracking (if enabled)
        if (config.enableHandTracking) {
            handTrackingPipeline.init(
                HandTrackingConfig(minHandDetectionConfidence = config.handTrackingConfidence)
            )
            handTrackingPipeline.onHandsDetected = { hands ->
                onHandsDetected(hands)
            }
        }

        // 6. Connect Gesture State Machine Hooks to Interaction Dispatcher & Spatial Manipulator
        gestureStateMachine.onPinchStarted = { handIndex, pos ->
            handLaserPointer.isPinching = true
            handLaserPointer.triggerPinchPulse()

            // 1. First test if spatial menu handles this air pinch (card selection or surface placement)
            val menuAction = spatialMenuManager.handlePinch(handLaserPointer.target)
            if (menuAction != null) {
                callbacks?.onSpatialMenuAction(menuAction)
            } else {
                // Evaluate aim ray 200 ms prior to contact to eliminate 5.6° finger-closure wobble
                val lookbackRay = aimHistory.getPinchAim(System.nanoTime(), 200L)
                val hit = raycastEngine.testHitDetailed(lookbackRay)
                if (hit.isHit && hit.hitModelId != null) {
                    spatialManipulator.grab(hit.hitModelId, lookbackRay, hit.distanceMeters)
                }
            }
            interactionDispatcher.dispatch(InteractionEvent.PinchStart(handIndex, pos))
        }
        gestureStateMachine.onPinchUpdated = { handIndex, delta ->
            interactionDispatcher.dispatch(InteractionEvent.PinchUpdate(handIndex, delta))
        }
        gestureStateMachine.onPinchEnded = { handIndex ->
            handLaserPointer.isPinching = false
            spatialManipulator.release(withMomentum = true)
            interactionDispatcher.dispatch(InteractionEvent.PinchEnd(handIndex))
        }
        gestureStateMachine.onScaleUpdated = { scaleMultiplier ->
            interactionDispatcher.dispatch(InteractionEvent.TwoHandScale(scaleMultiplier))
        }

        // 6b. Connect Disassembly Workflow Callbacks
        disassemblyWorkflow.onStepChanged = { card ->
            callbacks?.onWorkflowStepChanged(
                card.stepNumber,
                card.titleEn,
                card.titleTa,
                card.targetPartName
            )
        }

        // 7. Setup 60 FPS Render Loop
        renderLoop = RenderLoop { frameTimeNanos ->
            onRenderTick(frameTimeNanos)
        }

        transitionState(EngineState.PAUSED)
        EngineLogger.i(logTag, "SpatialXrEngine initialized successfully")
        return EngineResult.success(Unit)
    }

    /**
     * Resumes spatial tracking sensors and starts the 60 FPS render loop.
     */
    override fun resume(): EngineResult<Unit> {
        if (state == EngineState.RUNNING) {
            return EngineResult.success(Unit)
        }
        if (state != EngineState.PAUSED && state != EngineState.INITIALIZING) {
            val error = EngineError.SessionInitializationFailed(IllegalStateException("Engine not initialized"))
            callbacks?.onEngineError(error)
            return EngineResult.failure(error)
        }

        val resumeResult = sessionManager.resume()
        if (resumeResult is EngineResult.Failure) {
            callbacks?.onEngineError(resumeResult.error)
            return EngineResult.failure(resumeResult.error)
        }

        filamentContext.cameraStreamBinder?.cameraTextureId?.let { texId ->
            if (texId != 0) {
                sessionManager.session?.setCameraTextureName(texId)
            }
        }

        if (config.enableHandTracking) {
            handTrackingPipeline.setTrackingEnabled(true)
        }

        renderLoop?.start()
        transitionState(EngineState.RUNNING)
        EngineLogger.i(logTag, "SpatialXrEngine resumed")
        return EngineResult.success(Unit)
    }

    /**
     * Pauses the render loop and sensor updates to conserve power when backgrounded.
     */
    override fun pause(): EngineResult<Unit> {
        if (state != EngineState.RUNNING) {
            return EngineResult.success(Unit)
        }

        renderLoop?.stop()

        if (config.enableHandTracking) {
            handTrackingPipeline.setTrackingEnabled(false)
        }

        val pauseResult = sessionManager.pause()
        transitionState(EngineState.PAUSED)
        EngineLogger.i(logTag, "SpatialXrEngine paused")
        return pauseResult
    }

    /**
     * Releases all native C++ heap buffers, GPU swapchains, and session allocations
     * in strict reverse dependency order.
     */
    override fun destroy() {
        EngineLogger.i(logTag, "Destroying SpatialXrEngine in strict reverse order")

        renderLoop?.stop()
        renderLoop = null

        if (config.enableHandTracking) {
            handTrackingPipeline.destroy()
        }

        modelRegistry.clearAll()
        spatialManipulator.reset()
        aimHistory.clear()
        floatingMenuPanel.reset()
        floorLeveler.reset()
        planeDetector.clear()
        filamentContext.destroy()
        trackingEngine.destroy()
        sessionManager.destroy()
        metricsCollector.reset()

        transitionState(EngineState.STOPPED)
    }

    /**
     * Synchronizes new viewport dimensions with Filament and Raycast subsystems.
     */
    override fun onSurfaceResized(width: Int, height: Int) {
        filamentContext.onSurfaceResized(width, height)
        raycastEngine.viewportWidth = width
        raycastEngine.viewportHeight = height
    }

    // --- High-Level Model & Assembly API ---

    /**
     * Raycasts a detected physical plane or instant placement surface at screen coordinates ([screenX], [screenY]),
     * anchors the point in real-world metric space, and loads the specified glTF asset.
     */
    fun placeModel(glbAssetPath: String, screenX: Float, screenY: Float): EngineResult<String> {
        val hitResults = trackingEngine.hitTest(screenX, screenY)
        val anchorResult = if (hitResults.isNotEmpty()) {
            trackingEngine.anchorManager.createAnchorFromHit(hitResults[0])
        } else {
            val instantHits = trackingEngine.hitTestInstantPlacement(
                screenX, screenY, config.instantPlacementDistanceMeters
            )
            if (instantHits.isNotEmpty()) {
                trackingEngine.anchorManager.createAnchorFromHit(instantHits[0])
            } else {
                return EngineResult.failure(
                    EngineError.AnchorCreationFailed("No surface detected at touch coordinates ($screenX, $screenY)")
                )
            }
        }

        val spatialAnchor = when (anchorResult) {
            is EngineResult.Success -> anchorResult.data
            is EngineResult.Failure -> return EngineResult.failure(anchorResult.error)
        }

        val modelId = UUID.randomUUID().toString()
        val loadResult = filamentContext.loadModel(modelId, glbAssetPath)
        if (loadResult is EngineResult.Failure) {
            trackingEngine.anchorManager.detachAnchor(spatialAnchor.id)
            return EngineResult.failure(loadResult.error)
        }

        val instance = buildAndRegisterModelInstance(modelId, glbAssetPath, spatialAnchor)
            ?: return EngineResult.failure(EngineError.ModelLoadFailed(glbAssetPath, IllegalStateException("Failed to build model instance")))

        EngineLogger.i(logTag, "Placed model '$modelId' at pose ${spatialAnchor.worldPose.translation}")
        return EngineResult.success(modelId)
    }

    /**
     * Raycasts a detected physical plane or instant placement surface at screen coordinates ([screenX], [screenY]),
     * anchors the point in real-world metric space, and loads the specified binary glTF (.glb) model from local [file].
     */
    fun placeModelFromFile(file: File, screenX: Float, screenY: Float): EngineResult<String> {
        val hitResults = trackingEngine.hitTest(screenX, screenY)
        val anchorResult = if (hitResults.isNotEmpty()) {
            trackingEngine.anchorManager.createAnchorFromHit(hitResults[0])
        } else {
            val instantHits = trackingEngine.hitTestInstantPlacement(
                screenX, screenY, config.instantPlacementDistanceMeters
            )
            if (instantHits.isNotEmpty()) {
                trackingEngine.anchorManager.createAnchorFromHit(instantHits[0])
            } else {
                return EngineResult.failure(
                    EngineError.AnchorCreationFailed("No surface detected at touch coordinates ($screenX, $screenY)")
                )
            }
        }

        val spatialAnchor = when (anchorResult) {
            is EngineResult.Success -> anchorResult.data
            is EngineResult.Failure -> return EngineResult.failure(anchorResult.error)
        }

        val modelId = UUID.randomUUID().toString()
        val loadResult = filamentContext.loadModelFromFile(modelId, file)
        if (loadResult is EngineResult.Failure) {
            trackingEngine.anchorManager.detachAnchor(spatialAnchor.id)
            return EngineResult.failure(loadResult.error)
        }

        val instance = buildAndRegisterModelInstance(modelId, file.name, spatialAnchor)
            ?: return EngineResult.failure(EngineError.ModelLoadFailed(file.absolutePath, IllegalStateException("Failed to build model instance")))

        EngineLogger.i(logTag, "Placed model from file '${file.name}' ($modelId) at pose ${spatialAnchor.worldPose.translation}")
        return EngineResult.success(modelId)
    }

    /**
     * Anchors and instantiates a 3D model instance at an explicit real-world 6-DoF [pose].
     */
    fun placeModelAtPose(glbAssetPath: String, pose: Pose): EngineResult<String> {
        val session = sessionManager.session ?: return EngineResult.failure(
            EngineError.SessionInitializationFailed(IllegalStateException("ARCore session is null"))
        )

        val anchorResult = trackingEngine.anchorManager.createAnchor(session, pose)
        val spatialAnchor = when (anchorResult) {
            is EngineResult.Success -> anchorResult.data
            is EngineResult.Failure -> return EngineResult.failure(anchorResult.error)
        }

        val modelId = UUID.randomUUID().toString()
        val loadResult = filamentContext.loadModel(modelId, glbAssetPath)
        if (loadResult is EngineResult.Failure) {
            trackingEngine.anchorManager.detachAnchor(spatialAnchor.id)
            return EngineResult.failure(loadResult.error)
        }

        val instance = buildAndRegisterModelInstance(modelId, glbAssetPath, spatialAnchor)
            ?: return EngineResult.failure(EngineError.ModelLoadFailed(glbAssetPath, IllegalStateException("Failed to build model instance")))

        return EngineResult.success(modelId)
    }

    /**
     * Builds and registers a fully configured ModelInstance with dynamic centroids and explosion vectors.
     */
    private fun buildAndRegisterModelInstance(
        modelId: String,
        sourceTag: String,
        spatialAnchor: SpatialAnchor
    ): ModelInstance? {
        val asset = filamentContext.assetRegistry?.getAsset(modelId) ?: return null
        val rootEntity = asset.root
        val rootNode = SceneNode(name = modelId, filamentEntity = rootEntity)

        val initialTransforms = filamentContext.assetRegistry?.getInitialTransforms(modelId)
        val filEngine = filamentContext.engine
        val rm = filEngine?.renderableManager

        for (entity in asset.entities) {
            if (entity != rootEntity) {
                val partName = asset.getName(entity) ?: "entity_$entity"
                val child = SceneNode(name = partName, filamentEntity = entity)

                val resting = initialTransforms?.get(entity)
                if (resting != null) {
                    val tx = resting[12].toFloat()
                    val ty = resting[13].toFloat()
                    val tz = resting[14].toFloat()
                    child.localPosition = Vector3f(tx, ty, tz)

                    val rInst = rm?.getInstance(entity) ?: 0
                    if (rInst != 0 && rm != null) {
                        val box = com.google.android.filament.Box()
                        rm.getAxisAlignedBoundingBox(rInst, box)
                        child.localCentroid = Vector3f(tx + box.center[0], ty + box.center[1], tz + box.center[2])
                        child.boundingExtents = Vector3f(box.halfExtent[0], box.halfExtent[1], box.halfExtent[2])
                    } else {
                        child.localCentroid = Vector3f(tx, ty, tz)
                    }
                }
                rootNode.addChild(child)
            }
        }

        val nodeTree = SceneNodeTree(rootNode)
        val modelInstance = ModelInstance(modelId, sourceTag, nodeTree)

        // Dynamic Bounding Box Metric Normalization & Ground-Flush Tabletop Alignment
        asset.boundingBox?.let { box ->
            val norm = ModelBounds.calculateNormalization(box)
            modelInstance.initialScale = norm.scaleFactor
            modelInstance.groundOffset = norm.groundOffset
            EngineLogger.i(logTag, "Normalized asset '$sourceTag' ($modelId): extent=${norm.maxDimension}m -> scale=${norm.scaleFactor}, groundOffset=${norm.groundOffset}")
        }

        modelInstance.attachAnchor(spatialAnchor)
        asset.boundingBox?.let { box ->
            modelInstance.bounds = ModelBounds.fromFilamentBox(box, modelInstance.getCombinedRootMatrix())
        }
        modelRegistry.registerModel(modelInstance)
        modelRegistry.selectModel(modelId)

        filamentContext.assetRegistry?.updateAssetTransform(modelId, modelInstance.getCombinedRootMatrix())
        callbacks?.onModelPlaced(modelId, spatialAnchor.worldPose)

        return modelInstance
    }

    /**
     * Intelligently discovers the outermost enclosure shell or largest structural part of the loaded model.
     */
    fun findOutermostPartName(): String? {
        val all = modelRegistry.getAllModels()
        if (all.isEmpty()) return null
        val model = all[0]
        val allNodes = model.nodeTree.getAllNodes()

        // 1. Search for recognized enclosure naming keywords
        val enclosureKeywords = listOf("hull", "casing", "hood", "roof", "cover", "panel", "door", "head", "cowl", "shell", "body")
        for (keyword in enclosureKeywords) {
            val match = allNodes.firstOrNull { node ->
                node.filamentEntity != 0 && node.name.contains(keyword, ignoreCase = true)
            }
            if (match != null) return match.name
        }

        // 2. Otherwise pick the node with the farthest radial centroid
        var outermostNode: SceneNode? = null
        var maxDist = -1f
        val center = model.bounds?.localAabb?.center ?: Vector3f.ZERO

        for (node in allNodes) {
            if (node.filamentEntity == 0) continue
            val dist = (node.localCentroid - center).length()
            if (dist > maxDist) {
                maxDist = dist
                outermostNode = node
            }
        }
        return outermostNode?.name ?: allNodes.firstOrNull { it.filamentEntity != 0 }?.name
    }

    private fun highlightSubPart(partName: String, r: Float, g: Float, b: Float, intensity: Float) {
        clearSubPartHighlight()
        val engine = filamentContext.engine ?: return
        val rm = engine.renderableManager
        val allModels = modelRegistry.getAllModels()

        for (model in allModels) {
            val node = model.nodeTree.findNodeByName(partName)
            if (node != null && node.filamentEntity != 0) {
                val rInst = rm.getInstance(node.filamentEntity)
                if (rInst != 0) {
                    currentlyHighlightedEntity = node.filamentEntity
                    val count = rm.getPrimitiveCount(rInst)
                    for (p in 0 until count) {
                        val mat = rm.getMaterialInstanceAt(rInst, p)
                        partHighlighter.highlightPart(mat, floatArrayOf(r, g, b), intensity)
                    }
                    EngineLogger.i(logTag, "Rendered 3D emissive highlight on '$partName' (entity ${node.filamentEntity})")
                }
                break
            }
        }
    }

    private fun clearSubPartHighlight() {
        if (currentlyHighlightedEntity != 0) {
            val engine = filamentContext.engine ?: return
            val rm = engine.renderableManager
            val rInst = rm.getInstance(currentlyHighlightedEntity)
            if (rInst != 0) {
                val count = rm.getPrimitiveCount(rInst)
                for (p in 0 until count) {
                    val mat = rm.getMaterialInstanceAt(rInst, p)
                    partHighlighter.clearHighlight(mat)
                }
            }
            currentlyHighlightedEntity = 0
        }
    }

    /**
     * Unregisters and removes a placed 3D model instance and frees its GPU buffers.
     */
    fun removeModel(modelId: String): EngineResult<Unit> {
        val instance = modelRegistry.unregisterModel(modelId)
        if (instance != null) {
            instance.anchor?.let { anchor ->
                trackingEngine.anchorManager.detachAnchor(anchor.id)
            }
            filamentContext.removeModel(modelId)
            partAnimator.clearOffsets()
            callbacks?.onModelRemoved(modelId)
            EngineLogger.i(logTag, "Removed model '$modelId'")
        }
        return EngineResult.success(Unit)
    }

    /** Initiates outward mechanical exploded-view disassembly. */
    fun explodeAssembly() {
        partAnimator.startExplode()
    }

    /** Initiates inward mechanical assembly collapse. */
    fun collapseAssembly() {
        partAnimator.startCollapse()
    }

    /** Toggles between exploded-view and assembled state. */
    fun toggleDisassembly() {
        partAnimator.toggle()
    }

    /** Selects a specific mechanical sub-part by name. */
    fun selectPart(partName: String) {
        val selectedId = modelRegistry.selectedModelId
        if (selectedId != null) {
            modelRegistry.selectPart(selectedId, partName)
            callbacks?.onPartSelected(selectedId, partName)
        } else {
            val all = modelRegistry.getAllModels()
            if (all.isNotEmpty()) {
                val firstModel = all[0]
                modelRegistry.selectPart(firstModel.modelId, partName)
                callbacks?.onPartSelected(firstModel.modelId, partName)
            }
        }
    }

    /** Clears active model and part selections. */
    fun clearSelection() {
        modelRegistry.clearSelection()
    }

    /** Sets visibility of an individual sub-part across active models. */
    fun setPartVisibility(partName: String, visible: Boolean) {
        val all = modelRegistry.getAllModels()
        for (i in all.indices) {
            partVisibilityManager.setPartVisible(all[i].nodeTree, partName, visible)
        }
    }

    /** Isolates a single sub-part by hiding all other parts in the active assembly. */
    fun isolatePart(partName: String) {
        val all = modelRegistry.getAllModels()
        for (i in all.indices) {
            partVisibilityManager.isolatePart(all[i].nodeTree, partName)
        }
    }

    /** Restores visibility across all parts in all active models. */
    fun resetPartVisibility() {
        val all = modelRegistry.getAllModels()
        for (i in all.indices) {
            partVisibilityManager.showAllParts(all[i].nodeTree)
        }
    }

    /** Checks whether [partName] is currently visible. */
    fun isPartVisible(partName: String): Boolean = partVisibilityManager.isPartVisible(partName)

    /** Toggles a 50% symmetric section cut along [axis]. */
    fun toggleSymmetricCut(axis: CutAxis) {
        val all = modelRegistry.getAllModels()
        for (i in all.indices) {
            symmetricCutManager.toggleCut(all[i], axis)
        }
    }

    /** Enables or disables 3D spatial annotation leader line generation. */
    fun setAnnotationsEnabled(enabled: Boolean) {
        annotationManager.isEnabled = enabled
    }

    /** Returns the currently active screen-projected annotation pins. */
    fun getActiveAnnotations(): List<AnnotationPinDto> {
        val all = modelRegistry.getAllModels()
        return annotationManager.update(
            models = all,
            viewMatrix = raycastEngine.currentViewMatrix,
            projMatrix = raycastEngine.currentProjMatrix,
            viewportWidth = raycastEngine.viewportWidth,
            viewportHeight = raycastEngine.viewportHeight,
            visibilityManager = partVisibilityManager
        )
    }

    /** Enables or pauses 21-landmark neural hand tracking. */
    fun setHandTrackingEnabled(enabled: Boolean) {
        handTrackingPipeline.setTrackingEnabled(enabled)
    }

    /** Returns the current presentation display mode. */
    fun getPresentationMode(): PresentationMode = presentationManager.mode

    /** Switches the presentation display mode to [mode]. */
    fun setPresentationMode(mode: PresentationMode) {
        presentationManager.setMode(mode)
        filamentContext.presentationMode = mode
    }

    /** Toggles between Handheld Phone view and Stereo Viewer modes. */
    fun togglePresentationMode(): PresentationMode {
        val newMode = presentationManager.toggleMode()
        filamentContext.presentationMode = newMode
        return newMode
    }

    /** Returns current estimated ground floor elevation Y in meters. */
    fun getFloorHeight(): Float = floorLeveler.currentFloorY

    /** True when the physical floor surface has been identified and leveled. */
    fun isFloorSettled(): Boolean = floorLeveler.isSettled

    /**
     * Grabs the 3D model under screen coordinates ([screenX], [screenY]) for direct touch manipulation.
     */
    fun grabModelAtScreen(screenX: Float, screenY: Float): Boolean {
        val ray = raycastEngine.castRay(Vector2f(screenX, screenY))
        val hit = raycastEngine.testHitDetailed(ray)
        return if (hit.isHit && hit.hitModelId != null) {
            spatialManipulator.grab(hit.hitModelId, ray, hit.distanceMeters)
            true
        } else {
            false
        }
    }

    /** Releases any currently grabbed model with optional momentum. */
    fun releaseGrabbedModel(withMomentum: Boolean = true) {
        spatialManipulator.release(withMomentum)
    }

    /** True when a 3D model is currently held or frozen in mid-air. */
    fun isHoldingModel(): Boolean = spatialManipulator.isHolding

    /**
     * Rotates the actively selected 3D model around its vertical Y-axis by [deltaDegrees].
     * Preserves the physical 6-DoF ARCore anchor and tabletop surface seating.
     */
    fun rotateActiveModelYaw(deltaDegrees: Float) {
        val model = (modelRegistry.selectedModelId?.let { modelRegistry.getModel(it) })
            ?: modelRegistry.getAllModels().firstOrNull() ?: return

        val deltaRad = Math.toRadians(deltaDegrees.toDouble()).toFloat()
        val twoPi = (2.0 * Math.PI).toFloat()
        model.userRotationYaw = (model.userRotationYaw + deltaRad) % twoPi

        val rootPose = model.getRootPose()
        model.updateTransforms(rootPose)
        filamentContext.assetRegistry?.updateAssetTransform(model.modelId, model.getCombinedRootMatrix())
    }

    // --- Disassembly Workflow & Spatial UI API ---

    /** Advances to the next sequential disassembly step. */
    fun workflowNextStep(): RepairGuideCard = disassemblyWorkflow.nextStep()

    /** Steps backward to the previous assembly step. */
    fun workflowPreviousStep(): RepairGuideCard = disassemblyWorkflow.previousStep()

    /** Jumps directly to workflow step [index]. */
    fun workflowSetStep(index: Int): RepairGuideCard {
        disassemblyWorkflow.setStep(index)
        return disassemblyWorkflow.currentCard
    }

    /** Resets workflow to step 1 and collapses assembly. */
    fun workflowReset() = disassemblyWorkflow.reset()

    /** Returns currently active bilingual repair guide card. */
    fun getCurrentRepairCard(): RepairGuideCard = disassemblyWorkflow.currentCard

    /** Returns all bilingual repair cards in the workflow. */
    fun getAllRepairCards(): List<RepairGuideCard> = disassemblyWorkflow.steps

    /** Returns current 6-DoF world pose of the 35° deadzone floating UI panel. */
    fun getFloatingMenuPose(): Pose = floatingMenuPanel.panelPose

    /**
     * Intercepts a discrete screen tap at ([screenX], [screenY]) and executes 3D hit testing.
     */
    fun onScreenTap(screenX: Float, screenY: Float) {
        val screenPoint = Vector2f(screenX, screenY)
        val ray = raycastEngine.castRay(screenPoint)
        val result = raycastEngine.testHitDetailed(ray)

        if (result.isHit && result.hitModelId != null) {
            val partName = result.hitPartName ?: ""
            interactionDispatcher.dispatch(
                InteractionEvent.Tap(
                    screenPoint = screenPoint,
                    worldRay = ray,
                    hitModelId = result.hitModelId,
                    hitPartName = result.hitPartName
                )
            )
            if (partName.isNotEmpty()) {
                interactionDispatcher.dispatch(
                    InteractionEvent.PartSelected(
                        modelId = result.hitModelId,
                        partName = partName
                    )
                )
            }
        }
    }

    // --- Internal Render Loop & Pipeline Synchronization ---

    private fun onRenderTick(frameTimeNanos: Long) {
        val tickStartNs = System.nanoTime()

        val deltaTimeSeconds = if (lastFrameTimeNs > 0L) {
            ((frameTimeNanos - lastFrameTimeNs) / 1_000_000_000.0f).coerceIn(0.001f, 0.1f)
        } else {
            0.0166f
        }
        lastFrameTimeNs = frameTimeNanos

        // 1. Advance SLAM Tracking Engine
        val trackingResult = trackingEngine.updateFrame()
        if (trackingResult is EngineResult.Success) {
            val (frame, trackingState) = trackingResult.data
            val camera = frame.camera

            // 1b. Synchronize camera passthrough background quad UV transform
            filamentContext.cameraBackgroundQuad?.update(frame)

            // 1c. Gated ML Hand Tracking Frame Ingestion (Zero-Starvation Guarantee)
            if (config.enableHandTracking && handTrackingPipeline.isReadyForFrame()) {
                try {
                    val cameraImage = frame.acquireCameraImage()
                    handTrackingPipeline.processCameraImage(cameraImage, frame.timestamp, 90)
                } catch (e: NotYetAvailableException) {
                    // Normal when buffer is not yet produced by camera sensor on this tick
                } catch (t: Throwable) {
                    EngineLogger.w(logTag, "Could not acquire camera image for hand tracking", t)
                }
            }

            // 2. Track & update physical planes & Floor Leveler
            val planes = planeDetector.updatePlanes(frame)
            for (i in planes.indices) {
                val plane = planes[i]
                callbacks?.onPlaneDetected(plane.id, plane.centerPose, plane.type)
            }

            val floorLockedBefore = floorLeveler.isFloorLocked
            floorLeveler.update(planes, trackingState.cameraPose, deltaTimeSeconds)
            planeDetector.throttlePolygons = floorLeveler.isSettled

            if (floorLeveler.isFloorLocked && !floorLockedBefore) {
                callbacks?.onFloorDetected(floorLeveler.currentFloorY)
            }

            // 3. Extract camera optics View and Projection matrices
            val projection = CameraProjection.fromCamera(camera)
            raycastEngine.updateCamera(
                projection.viewMatrix,
                projection.projectionMatrix,
                filamentContext.viewportWidth,
                filamentContext.viewportHeight
            )

            // 3b. Record center reticle ray in 500 ms lookback history & advance spatial physics
            val centerScreen = Vector2f(filamentContext.viewportWidth * 0.5f, filamentContext.viewportHeight * 0.5f)
            val centerRay = raycastEngine.castRay(centerScreen)
            aimHistory.recordAim(centerRay, frameTimeNanos)

            val hasValidHands = gestureStateMachine.currentState != GestureStateMachine.State.IDLE
            spatialManipulator.update(
                aimRay = centerRay,
                hasValidHandTracking = hasValidHands,
                floorY = floorLeveler.currentFloorY,
                deltaTimeSec = deltaTimeSeconds
            )

            // 3c. Update 35° deadzone floating UI panel pose
            floatingMenuPanel.update(trackingState.cameraPose, deltaTimeSeconds)

            // 3d. Update CardboardXR straight-line hand laser beam and in-AR spatial menu
            val primaryHand = if (latestHands.isNotEmpty()) latestHands[0] else null
            handLaserPointer.update(
                hand = primaryHand,
                viewportWidth = filamentContext.viewportWidth,
                viewportHeight = filamentContext.viewportHeight,
                deltaTimeSec = deltaTimeSeconds
            )
            spatialMenuManager.update(
                viewportWidth = filamentContext.viewportWidth,
                viewportHeight = filamentContext.viewportHeight,
                laserTarget = handLaserPointer.target
            )
            handLaserPointer.isHovering = spatialMenuManager.hoveredItem != null
            callbacks?.onSpatialHudUpdate(spatialMenuManager, handLaserPointer)

            // 4. Update mechanical part animation for all active models
            val allModels = modelRegistry.getAllModels()
            for (i in allModels.indices) {
                val model = allModels[i]
                val needsSync = partAnimator.update(deltaTimeSeconds, model.nodeTree)

                // Sync anchor pose and dynamic scale/ground offset to Filament asset root
                val rootPose = model.getRootPose()
                model.updateTransforms(rootPose)
                filamentContext.assetRegistry?.updateAssetTransform(model.modelId, model.getCombinedRootMatrix())

                // Synchronize sub-part disassembly offsets to Filament GPU entities
                if (needsSync) {
                    filamentContext.assetRegistry?.syncNodeTransforms(model.modelId, model.nodeTree)
                }
            }

            // 4b. Synchronize 3D sub-part centroids to 2D screen annotations
            if (annotationManager.isEnabled && allModels.isNotEmpty()) {
                val pins = annotationManager.update(
                    models = allModels,
                    viewMatrix = projection.viewMatrix,
                    projMatrix = projection.projectionMatrix,
                    viewportWidth = filamentContext.viewportWidth,
                    viewportHeight = filamentContext.viewportHeight,
                    visibilityManager = partVisibilityManager
                )
                if (pins.isNotEmpty()) {
                    callbacks?.onAnnotationsUpdated(pins)
                }
            }

            // 5. Render 3D frame via Filament using latency-compensated predicted camera pose
            filamentContext.renderFrame(
                trackingState.predictedCameraPose,
                projection.viewMatrix,
                projection.projectionMatrix
            )

            // 6. Metrics & Telemetry
            val tickDurationNs = System.nanoTime() - tickStartNs
            metricsCollector.onFrameRendered(tickDurationNs)
            metricsCollector.updateTracking(
                trackingState.quality,
                planes.size,
                trackingEngine.anchorManager.getAllAnchors().size
            )

            val nowMs = System.currentTimeMillis()
            if (nowMs - lastMetricsDispatchMs >= 500L) {
                lastMetricsDispatchMs = nowMs
                val snapshot = metricsCollector.takeSnapshot()
                callbacks?.onMetricsUpdate(snapshot.fps, snapshot.frameTimeMs, snapshot.trackingQuality)
            }
        } else if (trackingResult is EngineResult.Failure) {
            callbacks?.onEngineError(trackingResult.error)
        }
    }

    private fun onHandsDetected(hands: List<HandLandmarkResult>) {
        latestHands = hands
        gestureStateMachine.update(hands, 0.0166f)
        if (hands.isNotEmpty()) {
            metricsCollector.updateHandConfidence(hands[0].confidence)
        } else {
            metricsCollector.updateHandConfidence(0f)
        }
    }

    private fun transitionState(newState: EngineState) {
        if (state != newState) {
            state = newState
            callbacks?.onStateChanged(newState)
        }
    }
}
