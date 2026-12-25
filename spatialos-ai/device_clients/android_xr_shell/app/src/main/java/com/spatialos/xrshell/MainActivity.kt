package com.spatialos.xrshell

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import android.util.Size
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var previewView: PreviewView
    private lateinit var webView: WebView
    private lateinit var errorOverlay: LinearLayout
    private lateinit var errorLabel: TextView
    private lateinit var cameraExecutor: ExecutorService

    private val latestFrameBase64 = AtomicReference<String>("")
    private val hudUrl = "http://127.0.0.1:8000/"

    // Native TTS state
    private var tts: TextToSpeech? = null
    private val ttsReady = AtomicBoolean(false)
    private val currentUtteranceId = AtomicReference<String?>(null)

    // Native Mic state
    private val micLock = Any()
    private val isRecording = AtomicBoolean(false)
    private var audioRecord: AudioRecord? = null
    private var micThread: Thread? = null

    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val cameraGranted = grants[Manifest.permission.CAMERA] == true || hasCameraPermission()
        if (cameraGranted) {
            startCamera()
        } else {
            showError("Camera permission is required for SpatialOS XR view.")
        }
        // RECORD_AUDIO denial degrades gracefully: CameraX and WebView HUD continue working,
        // while SpatialAudio.isMicAvailable() and SpatialAudio.startMicStream() return false.
        notifyCapabilitiesChanged()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        cameraExecutor = Executors.newSingleThreadExecutor()
        tts = TextToSpeech(this, this)

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        // Bottom Layer: Fullscreen CameraX PreviewView (TextureView COMPATIBLE mode for WebView alpha)
        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        root.addView(
            previewView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        // Top Layer: Transparent WebView loading live HUD from SpatialOS-AI
        webView = createTransparentWebView()
        root.addView(
            webView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        // Error/Retry Overlay if USB tunnel or SpatialOS-AI server isn't up yet
        errorOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(215, 15, 23, 42))
            setPadding(48, 48, 48, 48)
            visibility = View.GONE
        }
        errorLabel = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 15f
            gravity = Gravity.CENTER
        }
        val retryBtn = Button(this).apply {
            text = "Retry Connection"
            setOnClickListener {
                errorOverlay.visibility = View.GONE
                webView.loadUrl(hudUrl)
            }
        }
        errorOverlay.addView(errorLabel)
        errorOverlay.addView(retryBtn)
        root.addView(
            errorOverlay,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        setContentView(root)
        webView.loadUrl(hudUrl)

        requestRuntimePermissions()
    }

    private fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun requestRuntimePermissions() {
        val missing = mutableListOf<String>()
        if (!hasCameraPermission()) {
            missing.add(Manifest.permission.CAMERA)
        } else {
            startCamera()
        }
        if (!hasMicPermission()) {
            missing.add(Manifest.permission.RECORD_AUDIO)
        }
        if (missing.isNotEmpty()) {
            requestPermissionsLauncher.launch(missing.toTypedArray())
        }
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            ttsReady.set(false)
            return
        }
        val engine = tts ?: return
        val langResult = engine.setLanguage(Locale.US)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            ttsReady.set(false)
            return
        }
        engine.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        engine.setSpeechRate(0.84f)
        engine.setPitch(0.98f)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                val activeId = currentUtteranceId.get()
                if (utteranceId != null && utteranceId == activeId) {
                    currentUtteranceId.compareAndSet(activeId, null)
                    notifyNativeTtsComplete()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                val activeId = currentUtteranceId.get()
                if (utteranceId != null && utteranceId == activeId) {
                    currentUtteranceId.compareAndSet(activeId, null)
                    notifyNativeTtsComplete()
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                val activeId = currentUtteranceId.get()
                if (utteranceId != null && utteranceId == activeId) {
                    currentUtteranceId.compareAndSet(activeId, null)
                    notifyNativeTtsComplete()
                }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                if (utteranceId != null) {
                    currentUtteranceId.compareAndSet(utteranceId, null)
                } else {
                    currentUtteranceId.set(null)
                }
                // Intentionally do NOT fire onNativeTtsComplete() on stop/barge-in.
            }
        })
        ttsReady.set(true)
        notifyCapabilitiesChanged()
    }

    private fun notifyCapabilitiesChanged() {
        webView.post {
            webView.evaluateJavascript(
                "window.onNativeCapabilitiesChanged && window.onNativeCapabilitiesChanged();",
                null
            )
        }
    }

    private fun notifyNativeTtsComplete() {
        webView.post {
            webView.evaluateJavascript(
                "window.onNativeTtsComplete && window.onNativeTtsComplete();",
                null
            )
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createTransparentWebView(): WebView {
        return WebView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.mediaPlaybackRequiresUserGesture = false

            addJavascriptInterface(SpatialCameraBridge(), "SpatialCamera")
            addJavascriptInterface(SpatialAudioBridge(), "SpatialAudio")

            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    errorOverlay.visibility = View.GONE
                    notifyCapabilitiesChanged()
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        showError(
                            "Cannot connect to SpatialOS-AI at $hudUrl.\n" +
                                "Start SpatialOS-AI and run 'adb reverse tcp:8000 tcp:8000'."
                        )
                    }
                }
            }
        }
    }

    private fun showError(msg: String) {
        runOnUiThread {
            errorLabel.text = msg
            errorOverlay.visibility = View.VISIBLE
        }
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            val cameraProvider = providerFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            val analyzer = ImageAnalysis.Builder()
                .setTargetResolution(Size(1280, 720))
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()

            analyzer.setAnalyzer(cameraExecutor) { imageProxy ->
                try {
                    val bitmap = imageProxy.toBitmap()
                    val rotated = rotateBitmapIfNeeded(
                        bitmap,
                        imageProxy.imageInfo.rotationDegrees.toFloat()
                    )
                    val stream = ByteArrayOutputStream()
                    rotated.compress(Bitmap.CompressFormat.JPEG, 82, stream)
                    val b64 = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
                    latestFrameBase64.set("data:image/jpeg;base64,$b64")
                    if (rotated !== bitmap) rotated.recycle()
                    bitmap.recycle()
                } catch (_ignored: Exception) {
                } finally {
                    imageProxy.close()
                }
            }

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analyzer
                )
            } catch (exc: Exception) {
                showError("Camera init failed: ${exc.message}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun rotateBitmapIfNeeded(source: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return source
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun startNativeMic(): Boolean {
        if (!hasMicPermission()) {
            return false
        }
        synchronized(micLock) {
            if (isRecording.get()) {
                return true
            }
            val sampleRate = 16000
            val channelConfig = AudioFormat.CHANNEL_IN_MONO
            val audioFormat = AudioFormat.ENCODING_PCM_16BIT
            val minBuffer = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
            if (minBuffer <= 0) {
                return false
            }
            val bufferSize = maxOf(minBuffer * 2, 4096)

            val recorder = try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    channelConfig,
                    audioFormat,
                    bufferSize
                )
            } catch (_sec: SecurityException) {
                return false
            } catch (_arg: IllegalArgumentException) {
                return false
            }

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                try {
                    recorder.release()
                } catch (_ignored: Exception) {
                }
                return false
            }

            try {
                recorder.startRecording()
            } catch (_sec: SecurityException) {
                try {
                    recorder.release()
                } catch (_ignored: Exception) {
                }
                return false
            } catch (_state: IllegalStateException) {
                try {
                    recorder.release()
                } catch (_ignored: Exception) {
                }
                return false
            }

            audioRecord = recorder
            isRecording.set(true)

            micThread = thread(start = true, name = "SpatialAudioMic") {
                val readBuffer = ByteArray(3200) // ~100ms at 16 kHz mono 16-bit
                while (isRecording.get()) {
                    val bytesRead = try {
                        recorder.read(readBuffer, 0, readBuffer.size)
                    } catch (_ignored: Exception) {
                        -1
                    }
                    if (bytesRead > 0 && isRecording.get()) {
                        val b64 = Base64.encodeToString(readBuffer, 0, bytesRead, Base64.NO_WRAP)
                        webView.post {
                            webView.evaluateJavascript(
                                "window.onNativeMicPcm && window.onNativeMicPcm('$b64');",
                                null
                            )
                        }
                    } else if (bytesRead < 0) {
                        break
                    }
                }
            }
            return true
        }
    }

    private fun stopNativeMic() {
        synchronized(micLock) {
            isRecording.set(false)
            val recorder = audioRecord
            audioRecord = null
            if (recorder != null) {
                try {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                } catch (_ignored: Exception) {
                }
                try {
                    recorder.release()
                } catch (_ignored: Exception) {
                }
            }
            val worker = micThread
            micThread = null
            if (worker != null && worker != Thread.currentThread()) {
                try {
                    worker.join(250)
                } catch (_ignored: InterruptedException) {
                }
            }
        }
    }

    override fun onDestroy() {
        stopNativeMic()
        currentUtteranceId.set(null)
        ttsReady.set(false)
        tts?.let { engine ->
            try {
                engine.stop()
            } catch (_ignored: Exception) {
            }
            try {
                engine.shutdown()
            } catch (_ignored: Exception) {
            }
        }
        tts = null
        cameraExecutor.shutdown()
        super.onDestroy()
    }

    inner class SpatialCameraBridge {
        @JavascriptInterface
        fun isNativeCameraAvailable(): Boolean = true

        @JavascriptInterface
        fun captureFrameBase64(): String = latestFrameBase64.get() ?: ""
    }

    inner class SpatialAudioBridge {
        @JavascriptInterface
        fun isTtsAvailable(): Boolean = ttsReady.get()

        @JavascriptInterface
        fun speak(text: String) {
            if (!ttsReady.get()) {
                notifyNativeTtsComplete()
                return
            }
            val engine = tts ?: run {
                notifyNativeTtsComplete()
                return
            }
            val utteranceId = UUID.randomUUID().toString()
            currentUtteranceId.set(utteranceId)
            val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            if (result != TextToSpeech.SUCCESS) {
                currentUtteranceId.compareAndSet(utteranceId, null)
                notifyNativeTtsComplete()
            }
        }

        @JavascriptInterface
        fun stopSpeaking() {
            currentUtteranceId.set(null)
            try {
                tts?.stop()
            } catch (_ignored: Exception) {
            }
        }

        @JavascriptInterface
        fun isMicAvailable(): Boolean = hasMicPermission()

        @JavascriptInterface
        fun startMicStream(): Boolean = startNativeMic()

        @JavascriptInterface
        fun stopMicStream() {
            stopNativeMic()
        }
    }
}
