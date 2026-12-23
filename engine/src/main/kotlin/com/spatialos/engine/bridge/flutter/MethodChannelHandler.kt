package com.spatialos.engine.bridge.flutter

import com.spatialos.engine.bridge.engine.EngineConfig
import com.spatialos.engine.bridge.engine.SpatialXrEngine
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.core.types.PresentationMode
import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.scenegraph.section.CutAxis
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/**
 * Handles incoming Dart [MethodChannel] invocations and dispatches them to [SpatialXrEngine].
 *
 * Exposes commands:
 * - "init": reconfigures boot parameters
 * - "loadModel": places an anchored 3D model
 * - "removeModel": unloads model and frees GPU buffers
 * - "explode": triggers mechanical assembly explosion
 * - "collapse": restores assembly to resting seat
 * - "toggleDisassembly": toggles assembly state
 * - "selectPart": highlights and selects a sub-part
 * - "clearSelection": removes active selections
 * - "setHandTracking": enables or pauses vision pipeline
 * - "pause" / "resume": engine lifecycle controls
 * - "getState": retrieves current engine operational state
 */
class MethodChannelHandler(
    private val engine: SpatialXrEngine
) : MethodChannel.MethodCallHandler {

    private val logTag = "MethodChannelHandler"

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        try {
            when (call.method) {
                "init" -> handleInit(call, result)
                "loadModel" -> handleLoadModel(call, result)
                "removeModel" -> handleRemoveModel(call, result)
                "explode" -> {
                    engine.explodeAssembly()
                    result.success(true)
                }
                "collapse" -> {
                    engine.collapseAssembly()
                    result.success(true)
                }
                "toggleDisassembly" -> {
                    engine.toggleDisassembly()
                    result.success(true)
                }
                "selectPart" -> handleSelectPart(call, result)
                "clearSelection" -> {
                    engine.clearSelection()
                    result.success(true)
                }
                "setHandTracking" -> handleSetHandTracking(call, result)
                "pause" -> {
                    engine.pause()
                    result.success(true)
                }
                "resume" -> {
                    engine.resume()
                    result.success(true)
                }
                "getState" -> {
                    result.success(engine.state.name)
                }
                "getPresentationMode" -> {
                    result.success(engine.getPresentationMode().name)
                }
                "setPresentationMode" -> handleSetPresentationMode(call, result)
                "togglePresentationMode" -> {
                    val newMode = engine.togglePresentationMode()
                    result.success(newMode.name)
                }
                "getFloorHeight" -> {
                    result.success(engine.getFloorHeight().toDouble())
                }
                "isFloorSettled" -> {
                    result.success(engine.isFloorSettled())
                }
                "grabModel" -> {
                    val x = call.argument<Double>("screenX")?.toFloat() ?: 0f
                    val y = call.argument<Double>("screenY")?.toFloat() ?: 0f
                    val grabbed = engine.grabModelAtScreen(x, y)
                    result.success(grabbed)
                }
                "releaseModel" -> {
                    val withMomentum = call.argument<Boolean>("withMomentum") ?: true
                    engine.releaseGrabbedModel(withMomentum)
                    result.success(true)
                }
                "isHoldingModel" -> {
                    result.success(engine.isHoldingModel())
                }
                "workflowNext" -> {
                    val card = engine.workflowNextStep()
                    result.success(card.toMap())
                }
                "workflowPrevious" -> {
                    val card = engine.workflowPreviousStep()
                    result.success(card.toMap())
                }
                "workflowSetStep" -> {
                    val stepIndex = call.argument<Int>("stepIndex") ?: 0
                    val card = engine.workflowSetStep(stepIndex)
                    result.success(card.toMap())
                }
                "workflowReset" -> {
                    engine.workflowReset()
                    result.success(true)
                }
                "getCurrentRepairCard" -> {
                    result.success(engine.getCurrentRepairCard().toMap())
                }
                "getAllRepairCards" -> {
                    result.success(engine.getAllRepairCards().map { it.toMap() })
                }
                "getFloatingMenuPose" -> {
                    val pose = engine.getFloatingMenuPose()
                    result.success(
                        mapOf(
                            "tx" to pose.translation.x.toDouble(),
                            "ty" to pose.translation.y.toDouble(),
                            "tz" to pose.translation.z.toDouble(),
                            "rx" to pose.rotation.x.toDouble(),
                            "ry" to pose.rotation.y.toDouble(),
                            "rz" to pose.rotation.z.toDouble(),
                            "rw" to pose.rotation.w.toDouble()
                        )
                    )
                }
                "setPartVisibility" -> {
                    val partName = call.argument<String>("partName") ?: ""
                    val visible = call.argument<Boolean>("visible") ?: true
                    engine.setPartVisibility(partName, visible)
                    result.success(true)
                }
                "isolatePart" -> {
                    val partName = call.argument<String>("partName") ?: ""
                    engine.isolatePart(partName)
                    result.success(true)
                }
                "resetPartVisibility" -> {
                    engine.resetPartVisibility()
                    result.success(true)
                }
                "isPartVisible" -> {
                    val partName = call.argument<String>("partName") ?: ""
                    result.success(engine.isPartVisible(partName))
                }
                "toggleSymmetricCut" -> {
                    val axisStr = call.argument<String>("axis") ?: "SAGITTAL_X"
                    val axis = when (axisStr.uppercase()) {
                        "X", "SAGITTAL", "SAGITTAL_X" -> CutAxis.SAGITTAL_X
                        "Y", "TRANSVERSE", "TRANSVERSE_Y" -> CutAxis.TRANSVERSE_Y
                        "Z", "CORONAL", "CORONAL_Z" -> CutAxis.CORONAL_Z
                        else -> CutAxis.NONE
                    }
                    engine.toggleSymmetricCut(axis)
                    result.success(engine.symmetricCutManager.currentAxis.name)
                }
                "toggleAnnotations" -> {
                    val enabled = call.argument<Boolean>("enabled") ?: true
                    engine.setAnnotationsEnabled(enabled)
                    result.success(true)
                }
                "getAnnotations" -> {
                    val annotations = engine.getActiveAnnotations().map { it.toMap() }
                    result.success(annotations)
                }
                else -> result.notImplemented()
            }
        } catch (t: Throwable) {
            EngineLogger.e(logTag, "Uncaught error executing method '${call.method}'", t)
            result.error("ENGINE_INTERNAL_ERROR", t.message ?: "Internal error", null)
        }
    }

    private fun handleInit(call: MethodCall, result: MethodChannel.Result) {
        val enableHandTracking = call.argument<Boolean>("enableHandTracking") ?: true
        val enableDepthSensing = call.argument<Boolean>("enableDepthSensing") ?: false
        val enableDebugOverlay = call.argument<Boolean>("enableDebugOverlay") ?: false
        val defaultModel = call.argument<String>("defaultModelAssetPath")
        val handConfidence = call.argument<Double>("handTrackingConfidence")?.toFloat() ?: 0.65f
        val disassemblyDuration = call.argument<Double>("disassemblyDurationSeconds")?.toFloat() ?: 1.5f

        engine.config = EngineConfig(
            enableHandTracking = enableHandTracking,
            enableDepthSensing = enableDepthSensing,
            enableDebugOverlay = enableDebugOverlay,
            defaultModelAssetPath = defaultModel,
            handTrackingConfidence = handConfidence,
            disassemblyDurationSeconds = disassemblyDuration
        )
        result.success(true)
    }

    private fun handleLoadModel(call: MethodCall, result: MethodChannel.Result) {
        val assetPath = call.argument<String>("assetPath")
        if (assetPath.isNullOrBlank()) {
            result.error("INVALID_ARGUMENT", "Missing or empty 'assetPath'", null)
            return
        }

        val screenX = call.argument<Double>("screenX")?.toFloat()
            ?: (engine.filamentContext.viewportWidth / 2.0f)
        val screenY = call.argument<Double>("screenY")?.toFloat()
            ?: (engine.filamentContext.viewportHeight / 2.0f)

        val placeResult = engine.placeModel(assetPath, screenX, screenY)
        when (placeResult) {
            is EngineResult.Success -> {
                result.success(mapOf("modelId" to placeResult.data))
            }
            is EngineResult.Failure -> {
                result.error(placeResult.error.code, placeResult.error.message, null)
            }
        }
    }

    private fun handleRemoveModel(call: MethodCall, result: MethodChannel.Result) {
        val modelId = call.argument<String>("modelId")
        if (modelId.isNullOrBlank()) {
            result.error("INVALID_ARGUMENT", "Missing or empty 'modelId'", null)
            return
        }
        engine.removeModel(modelId)
        result.success(true)
    }

    private fun handleSelectPart(call: MethodCall, result: MethodChannel.Result) {
        val partName = call.argument<String>("partName")
        if (partName.isNullOrBlank()) {
            result.error("INVALID_ARGUMENT", "Missing or empty 'partName'", null)
            return
        }
        engine.selectPart(partName)
        result.success(true)
    }

    private fun handleSetHandTracking(call: MethodCall, result: MethodChannel.Result) {
        val enabled = call.argument<Boolean>("enabled") ?: true
        engine.setHandTrackingEnabled(enabled)
        result.success(true)
    }

    private fun handleSetPresentationMode(call: MethodCall, result: MethodChannel.Result) {
        val modeStr = call.argument<String>("mode")
        if (modeStr.isNullOrBlank()) {
            result.error("INVALID_ARGUMENT", "Missing 'mode' argument", null)
            return
        }
        try {
            val mode = PresentationMode.valueOf(modeStr)
            engine.setPresentationMode(mode)
            result.success(mode.name)
        } catch (_: IllegalArgumentException) {
            result.error("INVALID_ARGUMENT", "Unknown presentation mode '$modeStr'", null)
        }
    }
}
