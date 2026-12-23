package com.spatialos.engine.bridge.flutter

import android.content.Context
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import com.spatialos.engine.bridge.engine.SpatialXrEngine
import com.spatialos.engine.diagnostics.logging.EngineLogger
import io.flutter.plugin.common.StandardMessageCodec
import io.flutter.plugin.platform.PlatformView
import io.flutter.plugin.platform.PlatformViewFactory
import kotlin.math.abs

/**
 * Implements Flutter's [PlatformView] interface, hosting an Android [SurfaceView]
 * and binding native surface lifecycle events to [SpatialXrEngine].
 *
 * Also intercepts user touch input to enable discrete 3D spatial tap selection.
 */
class SpatialXrPlatformView(
    context: Context,
    private val viewId: Int,
    @Suppress("UNUSED_PARAMETER") args: Any?,
    private val engine: SpatialXrEngine
) : PlatformView, SurfaceHolder.Callback, View.OnTouchListener {

    private val logTag = "SpatialXrPlatformView"
    private val surfaceView = SurfaceView(context)

    private var touchDownX = 0f
    private var touchDownY = 0f
    private var touchDownTime = 0L

    init {
        surfaceView.holder.addCallback(this)
        surfaceView.setOnTouchListener(this)
    }

    override fun getView(): View = surfaceView

    override fun surfaceCreated(holder: SurfaceHolder) {
        val width = surfaceView.width.coerceAtLeast(1)
        val height = surfaceView.height.coerceAtLeast(1)
        EngineLogger.i(logTag, "Surface created for view $viewId ($width x $height)")
        engine.init(holder.surface, width, height)
        engine.resume()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        EngineLogger.d(logTag) { "Surface changed for view $viewId ($width x $height)" }
        engine.onSurfaceResized(width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        EngineLogger.i(logTag, "Surface destroyed for view $viewId")
        engine.pause()
    }

    override fun onTouch(v: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDownX = event.x
                touchDownY = event.y
                touchDownTime = System.currentTimeMillis()
                return true
            }
            MotionEvent.ACTION_UP -> {
                val dx = abs(event.x - touchDownX)
                val dy = abs(event.y - touchDownY)
                val dt = System.currentTimeMillis() - touchDownTime
                // Classify as tap if finger moved less than 20px and duration was under 300ms
                if (dx < 20f && dy < 20f && dt < 300L) {
                    engine.onScreenTap(event.x, event.y)
                }
                v.performClick()
                return true
            }
        }
        return false
    }

    override fun dispose() {
        EngineLogger.i(logTag, "Disposing SpatialXrPlatformView $viewId")
        surfaceView.holder.removeCallback(this)
        engine.destroy()
    }
}

/**
 * Factory creating [SpatialXrPlatformView] instances for the Flutter embedding registry.
 */
class SpatialXrPlatformViewFactory(
    private val engineProvider: () -> SpatialXrEngine
) : PlatformViewFactory(StandardMessageCodec.INSTANCE) {

    override fun create(context: Context, viewId: Int, args: Any?): PlatformView {
        return SpatialXrPlatformView(context, viewId, args, engineProvider())
    }
}
