package com.circlesearch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import java.io.File
import java.io.FileOutputStream

/**
 * Foreground service (type: mediaProjection) that grabs ONE screenshot.
 *
 * Android 14 rules followed here:
 * - startForeground() is called with FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION.
 * - A MediaProjection.Callback is registered BEFORE createVirtualDisplay()
 *   (Android 14 throws SecurityException otherwise).
 * - The capture token is used once, then everything is released.
 *
 * The frame is written only to the app's private cache (TempStore) —
 * never to the gallery.
 */
class ScreenCaptureService : Service() {

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var workerThread: HandlerThread? = null
    private var workerHandler: Handler? = null

    @Volatile
    private var finished = false
    private var pendingBitmap: Bitmap? = null
    private var timerStarted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action != ACTION_START) {
            stopSelf()
            return START_NOT_STICKY
        }
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        @Suppress("DEPRECATION")
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra(EXTRA_DATA)
        }
        if (data == null) {
            deliver(null)
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundWithNotification()

        workerThread = HandlerThread("circlesearch-capture").apply { start() }
        workerHandler = Handler(workerThread!!.looper)

        val manager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mp = manager.getMediaProjection(resultCode, data)
        projection = mp

        // Android 14: callback MUST be registered before createVirtualDisplay.
        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopSelf()
            }
        }, workerHandler)

        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(Context.WINDOW_SERVICE) as WindowManager)
            .defaultDisplay.getRealMetrics(metrics)
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val density = metrics.densityDpi

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        reader.setOnImageAvailableListener({ r ->
            if (finished) return@setOnImageAvailableListener
            val image: Image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val bitmap = imageToBitmap(image, width, height)
                synchronized(this) {
                    pendingBitmap?.recycle()
                    pendingBitmap = bitmap
                }
                // Keep updating the pending frame for a short moment so the
                // permission dialog is fully gone, then save the latest one.
                if (!timerStarted) {
                    timerStarted = true
                    workerHandler?.postDelayed({ finishCapture() }, SETTLE_MS)
                }
            } catch (_: Exception) {
                // Ignore a bad frame; the watchdog below will finish anyway.
            } finally {
                image.close()
            }
        }, workerHandler)

        virtualDisplay = mp.createVirtualDisplay(
            "CircleSearch",
            width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface, null, workerHandler
        )

        // Watchdog: if no frame ever arrives, fail cleanly instead of hanging.
        workerHandler?.postDelayed({ finishCapture() }, WATCHDOG_MS)
        return START_NOT_STICKY
    }

    private fun finishCapture() {
        if (finished) return
        finished = true
        var file: File? = null
        try {
            val bitmap: Bitmap?
            synchronized(this) {
                bitmap = pendingBitmap
                pendingBitmap = null
            }
            if (bitmap != null) {
                val out = TempStore.newFile(this, "full")
                FileOutputStream(out).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }
                bitmap.recycle()
                file = out
            }
        } catch (_: Exception) {
            file = null
        }
        deliver(file)
        stopCapture()
        stopSelf()
    }

    private fun imageToBitmap(image: Image, width: Int, height: Int): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * width
        val paddedWidth = width + rowPadding / pixelStride
        val bitmap = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
        bitmap.copyPixelsFromBuffer(buffer)
        if (rowPadding == 0) return bitmap
        val cropped = Bitmap.createBitmap(bitmap, 0, 0, width, height)
        bitmap.recycle()
        return cropped
    }

    private fun startForegroundWithNotification() {
        val channelId = "capture"
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    "Screen capture",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val notification: Notification = Notification.Builder(this, channelId)
            .setContentTitle("CircleSearch")
            .setContentText("Capturing screen...")
            .setSmallIcon(R.drawable.ic_stat_search)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopCapture() {
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        try {
            imageReader?.close()
        } catch (_: Exception) {
        }
        try {
            projection?.stop()
        } catch (_: Exception) {
        }
        virtualDisplay = null
        imageReader = null
        projection = null
        synchronized(this) {
            pendingBitmap?.recycle()
            pendingBitmap = null
        }
        workerThread?.quitSafely()
        workerThread = null
        workerHandler = null
    }

    override fun onDestroy() {
        stopCapture()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.circlesearch.ACTION_START"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "data"

        private const val NOTIFICATION_ID = 42
        private const val SETTLE_MS = 800L
        private const val WATCHDOG_MS = 5000L

        @Volatile
        var onResult: ((File?) -> Unit)? = null

        private fun deliver(file: File?) {
            val callback = onResult
            onResult = null
            if (callback != null) {
                Handler(Looper.getMainLooper()).post { callback(file) }
            }
        }
    }
}
