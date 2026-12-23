package com.spatialos.engine.bridge.flutter

import com.spatialos.engine.bridge.engine.SpatialXrEngine
import com.spatialos.engine.diagnostics.logging.EngineLogger
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel

/**
 * Flutter plugin entry point for the SpatialOS XR Engine.
 *
 * Registers the native [SpatialXrPlatformViewFactory] under `"com.spatialos.engine/spatial_view"`,
 * establishes the [MethodChannel] for incoming commands, and attaches the [EventChannel]
 * for asynchronous engine telemetry and spatial event broadcasting.
 */
class SpatialXrPlugin : FlutterPlugin {

    private val logTag = "SpatialXrPlugin"

    companion object {
        const val VIEW_TYPE_ID = "com.spatialos.engine/spatial_view"
        const val METHOD_CHANNEL_NAME = "com.spatialos.engine/commands"
        const val EVENT_CHANNEL_NAME = "com.spatialos.engine/events"
    }

    private var engine: SpatialXrEngine? = null
    private var methodChannel: MethodChannel? = null
    private var eventChannel: EventChannel? = null
    private var methodHandler: MethodChannelHandler? = null
    private var eventEmitter: EventChannelEmitter? = null

    override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        EngineLogger.i(logTag, "Attaching SpatialXrPlugin to Flutter engine")

        val context = binding.applicationContext
        val messenger = binding.binaryMessenger

        // 1. Instantiate pure Kotlin engine coordinator
        val engineInstance = SpatialXrEngine(context)
        engine = engineInstance

        // 2. Setup EventChannel emitter for asynchronous telemetry
        val emitter = EventChannelEmitter()
        eventEmitter = emitter
        engineInstance.callbacks = emitter

        val eventChan = EventChannel(messenger, EVENT_CHANNEL_NAME)
        eventChan.setStreamHandler(emitter)
        eventChannel = eventChan

        // 3. Setup MethodChannel handler for Dart commands
        val handler = MethodChannelHandler(engineInstance)
        methodHandler = handler

        val methodChan = MethodChannel(messenger, METHOD_CHANNEL_NAME)
        methodChan.setMethodCallHandler(handler)
        methodChannel = methodChan

        // 4. Register PlatformView factory for embedded native SurfaceView
        binding.platformViewRegistry.registerViewFactory(
            VIEW_TYPE_ID,
            SpatialXrPlatformViewFactory { engineInstance }
        )

        EngineLogger.i(logTag, "SpatialXrPlugin successfully registered channels and platform view factory")
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        EngineLogger.i(logTag, "Detaching SpatialXrPlugin from Flutter engine")

        methodChannel?.setMethodCallHandler(null)
        methodChannel = null
        methodHandler = null

        eventChannel?.setStreamHandler(null)
        eventChannel = null
        eventEmitter = null

        engine?.destroy()
        engine = null
    }
}
