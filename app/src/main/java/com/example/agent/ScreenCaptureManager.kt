package com.example.agent

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Manages Android [MediaProjection] screen capture for Nexus AI Live Screen Vision.
 *
 * Captures a single crisp, scaled JPEG frame on demand (only when the user asks
 * about their screen), then immediately releases the VirtualDisplay & ImageReader
 * to maintain smooth 60fps performance and minimal battery impact.
 */
object ScreenCaptureManager {

    @Volatile
    private var mediaProjection: MediaProjection? = null

    private var callbackRegistered = false
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            releaseInternal(stopProjection = false)
        }
    }

    val isReady: Boolean
        get() = mediaProjection != null

    /**
     * Initializes [MediaProjection] from the user-approved consent Intent.
     * MUST be called while [VoiceAgentService] is running with FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION.
     */
    @Synchronized
    fun initializeFromConsent(context: Context, resultCode: Int, data: Intent): Boolean {
        release()
        return try {
            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mgr.getMediaProjection(resultCode, data) ?: return false

            val thread = HandlerThread("NexusScreenVisionThread").apply { start() }
            val handler = Handler(thread.looper)
            captureThread = thread
            captureHandler = handler

            // Android 14+ requires registering a MediaProjection.Callback before creating a VirtualDisplay
            projection.registerCallback(projectionCallback, handler)
            callbackRegistered = true
            mediaProjection = projection
            AgentStateHub.setScreenVisionReady(true)
            true
        } catch (_: Exception) {
            release()
            false
        }
    }

    /**
     * Captures the current screen frame as a Base64-encoded JPEG (max dimension 1080px)
     * ready to send directly to Gemini Vision `inline_data`.
     */
    suspend fun captureScreenJpegBase64(context: Context): String? = withContext(Dispatchers.Default) {
        val projection = mediaProjection ?: return@withContext null
        val handler = captureHandler ?: return@withContext null

        val dm = context.resources.displayMetrics
        val rawW = dm.widthPixels.coerceAtLeast(360)
        val rawH = dm.heightPixels.coerceAtLeast(640)
        val maxDim = 1080f
        val scale = if (max(rawW, rawH) > maxDim) maxDim / max(rawW, rawH).toFloat() else 1f
        val width = (rawW * scale).roundToInt().coerceAtLeast(320)
        val height = (rawH * scale).roundToInt().coerceAtLeast(320)
        val densityDpi = dm.densityDpi.coerceAtLeast(160)

        withTimeoutOrNull(2800L) {
            suspendCancellableCoroutine<String?> { cont ->
                var imageReader: ImageReader? = null
                var virtualDisplay: VirtualDisplay? = null
                val handled = AtomicBoolean(false)

                fun cleanup() {
                    try {
                        virtualDisplay?.release()
                    } catch (_: Exception) {
                    }
                    try {
                        imageReader?.setOnImageAvailableListener(null, null)
                        imageReader?.close()
                    } catch (_: Exception) {
                    }
                    virtualDisplay = null
                    imageReader = null
                }

                try {
                    val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
                    imageReader = reader

                    reader.setOnImageAvailableListener({ r ->
                        if (!handled.compareAndSet(false, true)) return@setOnImageAvailableListener
                        var base64Result: String? = null
                        val image = try {
                            r.acquireLatestImage()
                        } catch (_: Exception) {
                            null
                        }
                        try {
                            if (image != null) {
                                val plane = image.planes[0]
                                val buffer = plane.buffer
                                val pixelStride = plane.pixelStride
                                val rowStride = plane.rowStride
                                val rowPadding = rowStride - pixelStride * width

                                val paddedBitmap = Bitmap.createBitmap(
                                    width + rowPadding / pixelStride,
                                    height,
                                    Bitmap.Config.ARGB_8888
                                )
                                paddedBitmap.copyPixelsFromBuffer(buffer)
                                val croppedBitmap = Bitmap.createBitmap(paddedBitmap, 0, 0, width, height)
                                if (croppedBitmap !== paddedBitmap) {
                                    paddedBitmap.recycle()
                                }

                                val out = ByteArrayOutputStream()
                                croppedBitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
                                croppedBitmap.recycle()
                                base64Result = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                            }
                        } catch (_: Exception) {
                            base64Result = null
                        } finally {
                            try {
                                image?.close()
                            } catch (_: Exception) {
                            }
                            cleanup()
                            if (cont.isActive) {
                                cont.resume(base64Result)
                            }
                        }
                    }, handler)

                    virtualDisplay = projection.createVirtualDisplay(
                        "NexusLiveScreenVision",
                        width,
                        height,
                        densityDpi,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                        reader.surface,
                        null,
                        handler
                    )

                    cont.invokeOnCancellation {
                        handled.set(true)
                        cleanup()
                    }
                } catch (_: Exception) {
                    handled.set(true)
                    cleanup()
                    if (cont.isActive) {
                        cont.resume(null)
                    }
                }
            }
        }
    }

    @Synchronized
    fun release() {
        releaseInternal(stopProjection = true)
    }

    @Synchronized
    private fun releaseInternal(stopProjection: Boolean) {
        val proj = mediaProjection
        mediaProjection = null
        if (proj != null) {
            try {
                if (callbackRegistered) {
                    proj.unregisterCallback(projectionCallback)
                }
            } catch (_: Exception) {
            }
            if (stopProjection) {
                try {
                    proj.stop()
                } catch (_: Exception) {
                }
            }
        }
        callbackRegistered = false
        try {
            captureThread?.quitSafely()
        } catch (_: Exception) {
        }
        captureThread = null
        captureHandler = null
        AgentStateHub.setScreenVisionReady(false)
    }
}
