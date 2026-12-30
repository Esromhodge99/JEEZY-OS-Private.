package com.jeezy.os

import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.Camera
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.content.Intent
import android.view.TextureView
import android.view.Surface
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Foreground, opt-in listening. Stops while Jeezy is answering or speaking. */
@Composable
fun AutoVoiceListener(enabled: Boolean, busy: Boolean, onSpeech: (String) -> Unit, onBargeIn: () -> Unit = {}, onRms: (Float) -> Unit = {}) {
    val context = LocalContext.current
    val callback by rememberUpdatedState(onSpeech)
    val bargeIn by rememberUpdatedState(onBargeIn)
    val rmsCallback by rememberUpdatedState(onRms)
    DisposableEffect(enabled, busy) {
        val handler = Handler(Looper.getMainLooper())
        var live = true
        var recognizer: SpeechRecognizer? = null
        lateinit var start: Runnable
        start = Runnable {
            if (live && enabled && !busy && SpeechRecognizer.isRecognitionAvailable(context)) {
                try {
                    recognizer?.destroy()
                    val rec = SpeechRecognizer.createSpeechRecognizer(context)
                    recognizer = rec
                    rec.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {}
                        override fun onBeginningOfSpeech() { bargeIn() }
                        override fun onRmsChanged(rmsdB: Float) { rmsCallback(((rmsdB + 2f) / 14f).coerceIn(0f, 1f)) }
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() {}
                        override fun onError(error: Int) {
                            if (live) handler.postDelayed(start, 1200)
                        }
                        override fun onResults(results: Bundle?) {
                            if (!live) return
                            val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                            if (!words.isNullOrBlank()) callback(words)
                            handler.postDelayed(start, 900)
                        }
                        override fun onPartialResults(partialResults: Bundle?) {}
                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                    rec.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false))
                } catch (_: Exception) { if (live) handler.postDelayed(start, 2000) }
            }
        }
        if (enabled && !busy) handler.post(start)
        onDispose {
            live = false
            handler.removeCallbacksAndMessages(null)
            try { recognizer?.cancel(); recognizer?.destroy() } catch (_: Exception) {}
        }
    }
}

/** Local front-camera preview; no frames are uploaded or recorded. */
@Suppress("DEPRECATION")
@Composable
fun FrontCameraPreview(modifier: Modifier = Modifier, onFacePresence: (Boolean) -> Unit = {}, showStatus: Boolean = true) {
    val context = LocalContext.current
    var error by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<TextureView?>(null) }
    var facePresent by remember { mutableStateOf(false) }
    val reportFace by rememberUpdatedState(onFacePresence)
    LaunchedEffect(preview) {
        val view = preview ?: return@LaunchedEffect
        while (true) {
            delay(750)
            try {
                val bitmap = view.getBitmap(160, 120)
                if (bitmap != null) {
                    val rgb = bitmap.copy(android.graphics.Bitmap.Config.RGB_565, false)
                    val faces = arrayOfNulls<android.media.FaceDetector.Face>(3)
                    facePresent = android.media.FaceDetector(160, 120, 3).findFaces(rgb, faces) > 0
                    rgb.recycle()
                    bitmap.recycle()
                } else facePresent = false
            } catch (_: Exception) { facePresent = false }
            reportFace(facePresent)
        }
    }
    DisposableEffect(Unit) { onDispose { reportFace(false) } }
    if (error) {
        Text("Front camera unavailable on this device.")
    } else {
        AndroidView(modifier = modifier, factory = {
            TextureView(context).apply {
                preview = this
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    var camera: Camera? = null
                    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                        try {
                            val info = Camera.CameraInfo()
                            val id = (0 until Camera.getNumberOfCameras()).firstOrNull {
                                Camera.getCameraInfo(it, info)
                                info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT
                            } ?: throw IllegalStateException("No front camera")
                            Camera.getCameraInfo(id, info)
                            val c = Camera.open(id)
                            camera = c
                            val rotation = when ((context as? android.app.Activity)?.windowManager?.defaultDisplay?.rotation) {
                                Surface.ROTATION_90 -> 90
                                Surface.ROTATION_180 -> 180
                                Surface.ROTATION_270 -> 270
                                else -> 0
                            }
                            c.setDisplayOrientation((360 - (info.orientation + rotation) % 360) % 360)
                            c.setPreviewTexture(surface)
                            c.startPreview()
                        } catch (_: Exception) {
                            camera?.release(); camera = null; error = true
                        }
                    }
                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {}
                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        try { camera?.stopPreview(); camera?.release() } catch (_: Exception) {}
                        camera = null
                        return true
                    }
                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
                }
            }
        }, onReset = null, onRelease = { view ->
            // Detaching the texture invokes its destruction callback.
            preview = null
            view.visibility = android.view.View.GONE
        })
        if (showStatus) Text(if (facePresent) "PERSON DETECTED · LOCAL" else "LOOKING FOR A FACE", color = Color(0xFFE5B85C))
    }
}
