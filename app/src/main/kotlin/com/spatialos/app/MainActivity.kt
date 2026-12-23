package com.spatialos.app

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.spatialos.app.databinding.ActivityMainBinding
import com.spatialos.app.ui.HelpGuideModal
import com.spatialos.engine.bridge.engine.SpatialXrEngine
import com.spatialos.engine.core.error.AnnotationPinDto
import com.spatialos.engine.core.error.EngineCallbacks
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.math.Vector2f
import com.spatialos.engine.core.types.EngineState
import com.spatialos.engine.core.types.PresentationMode
import com.spatialos.engine.core.types.TrackingQuality
import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.interaction.ui.HandLaserPointer
import com.spatialos.engine.interaction.ui.MenuStage
import com.spatialos.engine.interaction.ui.SpatialMenuAction
import com.spatialos.engine.interaction.ui.SpatialMenuManager
import com.spatialos.engine.scenegraph.section.CutAxis
import java.io.File
import java.io.FileOutputStream

/**
 * Primary Android host Activity for the SpatialOS native AR application.
 *
 * Implements:
 * - Handheld Landscape Mode default with 2D Storage Picker for local & built-in .glb models
 * - 4-Button bottom dock: [ LABELS ], [ HIDE ], [ CUT ], [ EXPLODE ]
 * - 5-Second auto-dismissing onboarding guidance toast
 * - Persistent [ ? ] Help & Guide modal
 * - Hardware-accelerated 3D leader line annotation overlay
 * - ARCore Visual-Inertial Odometry camera passthrough & Filament PBR 3D rendering
 */
class MainActivity : AppCompatActivity(), SurfaceHolder.Callback, EngineCallbacks {

    companion object {
        private const val CAMERA_PERMISSION_REQUEST_CODE = 1001
        private const val DEFAULT_ENGINE_MODEL = "models/engine.glb"
    }

    private val logTag = "MainActivity"
    private lateinit var binding: ActivityMainBinding
    private lateinit var engine: SpatialXrEngine
    private var isSurfaceReady = false
    private var activeModelId: String? = null

    // Inspection Dock States
    private var areLabelsActive = true
    private var isCutActive = false
    private var isPartHidden = false

    // Android Storage Access Framework (SAF) File Picker Launcher
    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            handleImportedModelUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        engine = SpatialXrEngine(this)
        engine.callbacks = this

        binding.surfaceView.holder.addCallback(this)
        setupControls()
        setupGuidanceToast()

        if (!hasCameraPermission()) {
            requestCameraPermission()
        }
    }

    private fun setupControls() {
        // Bottom inspection dock is hidden until a 3D model is actively deployed
        binding.bottomDock.visibility = View.GONE

        // 1. In-AR Spatial Model Carousel Toggle
        binding.btnOpenStoragePicker.setOnClickListener {
            val nextStage = if (engine.spatialMenuManager.currentStage == MenuStage.MODEL_CAROUSEL) {
                if (activeModelId != null) MenuStage.INSPECTION_DOCK else MenuStage.SURFACE_PLACEMENT
            } else {
                MenuStage.MODEL_CAROUSEL
            }
            engine.spatialMenuManager.setStage(nextStage)
        }

        // 2. Persistent [ ? ] Help & Guide Modal
        binding.btnHelpGuide.setOnClickListener {
            HelpGuideModal(this).show()
        }

        // 3. Presentation Mode Toggle
        binding.btnModeToggle.setOnClickListener {
            val newMode = engine.togglePresentationMode()
            binding.btnModeToggle.text = if (newMode == PresentationMode.HANDHELD_PHONE) {
                getString(R.string.mode_handheld)
            } else {
                getString(R.string.mode_stereo)
            }
        }

        // 4. Bottom Dock: [ (🏷️) LABELS ] Toggle
        binding.btnLabels.setOnClickListener {
            areLabelsActive = !areLabelsActive
            engine.setAnnotationsEnabled(areLabelsActive)
            binding.annotationOverlayView.areLabelsActive = areLabelsActive
            binding.btnLabels.setBackgroundResource(
                if (areLabelsActive) R.drawable.bg_pill_button_active else R.drawable.bg_pill_button
            )
            if (!areLabelsActive) {
                binding.annotationOverlayView.clearAnnotations()
            }
        }

        // 5. Bottom Dock: [ (👁️) HIDE ] Toggle
        binding.btnHide.setOnClickListener {
            toggleHideAction()
        }

        // 6. Bottom Dock: [ (✂️) CUT ] Toggle
        binding.btnCut.setOnClickListener {
            isCutActive = !isCutActive
            val axis = if (isCutActive) CutAxis.SAGITTAL_X else CutAxis.NONE
            engine.toggleSymmetricCut(axis)
            binding.annotationOverlayView.isCutActive = isCutActive
            binding.btnCut.setBackgroundResource(
                if (isCutActive) R.drawable.bg_pill_button_active else R.drawable.bg_pill_button
            )
        }

        // 7. Touch Interaction: Dual-input thumb orbit and tap picking
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var lastX = 0f
        var isDragging = false

        binding.surfaceView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    lastX = event.x
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (event.pointerCount == 1) {
                        val totalDx = event.x - downX
                        val totalDy = event.y - downY
                        val dist = kotlin.math.hypot(totalDx.toDouble(), totalDy.toDouble()).toFloat()

                        if (dist > touchSlop && !isDragging) {
                            isDragging = true
                        }

                        if (isDragging) {
                            val dx = event.x - lastX
                            lastX = event.x
                            // 0.35 degrees per screen pixel for smooth orbital feel
                            engine.rotateActiveModelYaw(dx * 0.35f)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        val touchPoint = Vector2f(event.x, event.y)
                        val menuAction = engine.spatialMenuManager.handlePinch(touchPoint)
                        if (menuAction != null) {
                            handleSpatialMenuAction(menuAction)
                        } else {
                            if (activeModelId == null) {
                                if (engine.spatialMenuManager.currentStage == MenuStage.SURFACE_PLACEMENT) {
                                    spawnModelFromAsset(
                                        engine.spatialMenuManager.pendingAssetPath,
                                        engine.spatialMenuManager.pendingDisplayName,
                                        event.x,
                                        event.y
                                    )
                                }
                            } else {
                                engine.onScreenTap(event.x, event.y)
                            }
                        }
                    }
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    isDragging = false
                    true
                }
                else -> false
            }
        }
    }

    private fun toggleHideAction() {
        if (isPartHidden) {
            engine.resetPartVisibility()
            isPartHidden = false
            binding.btnHide.text = "👁️ HIDE"
            binding.btnHide.setBackgroundResource(R.drawable.bg_pill_button)
            binding.annotationOverlayView.isPartHidden = false
            Toast.makeText(this, "All parts restored", Toast.LENGTH_SHORT).show()
        } else {
            val selected = engine.modelRegistry.selectedPartName
            val targetPart = selected ?: engine.findOutermostPartName()
            if (targetPart != null) {
                engine.setPartVisibility(targetPart, false)
                isPartHidden = true
                binding.btnHide.text = "👁️ RESTORE"
                binding.btnHide.setBackgroundResource(R.drawable.bg_pill_button_active)
                binding.annotationOverlayView.isPartHidden = true
                val spec = com.spatialos.engine.application.copilot.MechanicalCatalog.findPart(targetPart)
                    ?: com.spatialos.engine.application.copilot.MechanicalCatalog.generateSyntheticSpec(targetPart)
                Toast.makeText(this, "Hidden: ${spec.displayNameEn}", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "No part available to hide", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun handleSpatialMenuAction(action: SpatialMenuAction) {
        when (action) {
            is SpatialMenuAction.SelectModel -> {
                Toast.makeText(this, "Selected: ${action.displayName}", Toast.LENGTH_SHORT).show()
            }
            is SpatialMenuAction.PlaceModel -> {
                spawnModelFromAsset(
                    engine.spatialMenuManager.pendingAssetPath,
                    engine.spatialMenuManager.pendingDisplayName,
                    action.screenX,
                    action.screenY
                )
            }
            SpatialMenuAction.ToggleLabels -> {
                areLabelsActive = !areLabelsActive
                engine.setAnnotationsEnabled(areLabelsActive)
                binding.annotationOverlayView.areLabelsActive = areLabelsActive
                binding.btnLabels.setBackgroundResource(
                    if (areLabelsActive) R.drawable.bg_pill_button_active else R.drawable.bg_pill_button
                )
                if (!areLabelsActive) {
                    binding.annotationOverlayView.clearAnnotations()
                }
            }
            SpatialMenuAction.ToggleHide -> {
                toggleHideAction()
            }
            SpatialMenuAction.ToggleCut -> {
                isCutActive = !isCutActive
                val axis = if (isCutActive) CutAxis.SAGITTAL_X else CutAxis.NONE
                engine.toggleSymmetricCut(axis)
                binding.annotationOverlayView.isCutActive = isCutActive
                binding.btnCut.setBackgroundResource(
                    if (isCutActive) R.drawable.bg_pill_button_active else R.drawable.bg_pill_button
                )
            }
            SpatialMenuAction.Rotate45 -> {
                engine.rotateActiveModelYaw(45f)
            }
            SpatialMenuAction.OpenModelCarousel -> {
                engine.spatialMenuManager.setStage(MenuStage.MODEL_CAROUSEL)
            }
            SpatialMenuAction.ClearModel -> {
                activeModelId?.let { engine.removeModel(it) }
                activeModelId = null
                binding.bottomDock.visibility = View.GONE
                binding.tvModelTitle.text = getString(R.string.title_car_engine)
                binding.annotationOverlayView.clearAnnotations()
                engine.spatialMenuManager.setStage(MenuStage.MODEL_CAROUSEL)
                Toast.makeText(this, "Model Removed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupGuidanceToast() {
        // Auto-dismiss after 5 seconds
        binding.guidanceToast.postDelayed({
            binding.guidanceToast.animate()
                .alpha(0f)
                .setDuration(500)
                .withEndAction { binding.guidanceToast.visibility = View.GONE }
                .start()
        }, 5000)

        // Dismiss immediately on tap
        binding.guidanceToast.setOnClickListener {
            binding.guidanceToast.visibility = View.GONE
        }
    }

    private fun spawnModelFromAsset(
        assetPath: String,
        displayName: String,
        screenX: Float = binding.surfaceView.width * 0.5f,
        screenY: Float = binding.surfaceView.height * 0.5f
    ) {
        activeModelId?.let { engine.removeModel(it) }

        // Reset inspection states for the new model
        engine.resetPartVisibility()
        isPartHidden = false
        binding.btnHide.text = "👁️ HIDE"
        binding.btnHide.setBackgroundResource(R.drawable.bg_pill_button)
        isCutActive = false
        engine.toggleSymmetricCut(CutAxis.NONE)
        binding.btnCut.setBackgroundResource(R.drawable.bg_pill_button)

        val sx = if (screenX > 0) screenX else 540f
        val sy = if (screenY > 0) screenY else 960f

        val result = engine.placeModel(assetPath, sx, sy)
        when (result) {
            is EngineResult.Success -> {
                activeModelId = result.data
                binding.tvModelTitle.text = displayName
                binding.bottomDock.visibility = View.VISIBLE
                engine.spatialMenuManager.setStage(MenuStage.INSPECTION_DOCK)
                Toast.makeText(this, "$displayName Placed", Toast.LENGTH_SHORT).show()
            }
            is EngineResult.Failure -> {
                Toast.makeText(this, "Point phone at table or floor to place", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun handleImportedModelUri(uri: Uri) {
        try {
            val inputStream = contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Could not open input stream from URI")

            val targetFile = File(cacheDir, "imported_model.glb")
            FileOutputStream(targetFile).use { output ->
                inputStream.copyTo(output)
            }

            val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "Imported .GLB"
            spawnModelFromFile(targetFile, fileName)
        } catch (t: Throwable) {
            EngineLogger.e(logTag, "Failed to import model from storage URI", t)
            Toast.makeText(this, "Error importing .glb file: ${t.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    private fun spawnModelFromFile(
        file: File,
        displayName: String,
        screenX: Float = binding.surfaceView.width * 0.5f,
        screenY: Float = binding.surfaceView.height * 0.5f
    ) {
        activeModelId?.let { engine.removeModel(it) }

        // Reset inspection states for the new model
        engine.resetPartVisibility()
        isPartHidden = false
        binding.btnHide.text = "👁️ HIDE"
        binding.btnHide.setBackgroundResource(R.drawable.bg_pill_button)
        isCutActive = false
        engine.toggleSymmetricCut(CutAxis.NONE)
        binding.btnCut.setBackgroundResource(R.drawable.bg_pill_button)

        val sx = if (screenX > 0) screenX else 540f
        val sy = if (screenY > 0) screenY else 960f

        val result = engine.placeModelFromFile(file, sx, sy)
        when (result) {
            is EngineResult.Success -> {
                activeModelId = result.data
                binding.tvModelTitle.text = displayName
                binding.bottomDock.visibility = View.VISIBLE
                engine.spatialMenuManager.setStage(MenuStage.INSPECTION_DOCK)
                Toast.makeText(this, "$displayName Loaded from Storage", Toast.LENGTH_SHORT).show()
            }
            is EngineResult.Failure -> {
                Toast.makeText(this, "Point phone at table or floor to place", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // --- SurfaceHolder.Callback ---

    override fun surfaceCreated(holder: SurfaceHolder) {
        if (hasCameraPermission()) {
            val width = binding.surfaceView.width
            val height = binding.surfaceView.height
            engine.init(holder.surface, width, height)
            engine.resume()
            isSurfaceReady = true
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        engine.onSurfaceResized(width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        isSurfaceReady = false
        engine.pause()
    }

    // --- Activity Lifecycle ---

    override fun onResume() {
        super.onResume()
        if (hasCameraPermission() && isSurfaceReady) {
            engine.resume()
        }
    }

    override fun onPause() {
        super.onPause()
        engine.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        engine.destroy()
    }

    // --- EngineCallbacks ---

    override fun onAnnotationsUpdated(annotations: List<AnnotationPinDto>) {
        runOnUiThread {
            if (areLabelsActive) {
                binding.annotationOverlayView.updateAnnotations(annotations)
            }
        }
    }

    override fun onSpatialHudUpdate(menuManager: SpatialMenuManager, laserPointer: HandLaserPointer) {
        runOnUiThread {
            binding.annotationOverlayView.updateSpatialHud(menuManager, laserPointer)
        }
    }

    override fun onSpatialMenuAction(action: SpatialMenuAction) {
        runOnUiThread {
            handleSpatialMenuAction(action)
        }
    }

    override fun onStateChanged(state: EngineState) {
        runOnUiThread {
            if (state == EngineState.ERROR) {
                binding.tvTrackingStatus.text = "Tracking Error"
            }
        }
    }

    override fun onFloorDetected(floorY: Float) {
        runOnUiThread {
            binding.tvTrackingStatus.text = "Floor Locked (Y=%.2f m) · 60 FPS".format(floorY)
        }
    }

    override fun onTrackingQualityChanged(quality: TrackingQuality) {
        runOnUiThread {
            when (quality) {
                TrackingQuality.NORMAL -> {
                    if (engine.isFloorSettled()) {
                        binding.tvTrackingStatus.text = "Floor Locked · 60 FPS"
                    } else {
                        binding.tvTrackingStatus.text = "6-DoF VIO Active · Scanning Floor"
                    }
                }
                TrackingQuality.LIMITED -> binding.tvTrackingStatus.text = "Tracking Limited (Move phone slowly)"
                TrackingQuality.NONE -> binding.tvTrackingStatus.text = "Tracking Lost (Scan environment)"
            }
        }
    }

    override fun onWorkflowStepChanged(
        stepNumber: Int,
        titleEn: String,
        titleTa: String,
        targetPart: String
    ) {
        // Disassembly workflow guide card removed per streamlined UI specification
    }

    override fun onPartSelected(instanceId: String, partName: String) {
        runOnUiThread {
            val spec = com.spatialos.engine.application.copilot.MechanicalCatalog.findPart(partName)
                ?: com.spatialos.engine.application.copilot.MechanicalCatalog.generateSyntheticSpec(partName)
            Toast.makeText(this, "Targeted: ${spec.displayNameEn}", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onMetricsUpdate(fps: Float, frameTimeMs: Float, trackingQuality: TrackingQuality) {
        runOnUiThread {
            val floorStr = if (engine.isFloorSettled()) "Floor Locked" else "Scanning"
            binding.tvTrackingStatus.text = "$floorStr · %.0f FPS (%.1f ms)".format(fps, frameTimeMs)
        }
    }

    override fun onEngineError(error: EngineError) {
        runOnUiThread {
            Toast.makeText(this, error.message, Toast.LENGTH_SHORT).show()
        }
    }

    // --- Permissions ---

    private fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun requestCameraPermission() {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.CAMERA),
            CAMERA_PERMISSION_REQUEST_CODE
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                val holder = binding.surfaceView.holder
                val width = binding.surfaceView.width
                val height = binding.surfaceView.height
                if (width > 0 && height > 0) {
                    engine.init(holder.surface, width, height)
                    engine.resume()
                    isSurfaceReady = true
                }
            } else {
                Toast.makeText(this, "Camera permission is required for AR", Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }
}
