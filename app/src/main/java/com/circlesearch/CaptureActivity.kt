package com.circlesearch

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.Toast

/**
 * Invisible (translucent) activity whose only job is to show Android's own
 * MediaProjection permission dialog and hand the result to
 * ScreenCaptureService.
 *
 * Android 14 rules this follows:
 * - Permission is asked every time (a capture token can be used only once).
 * - The activity stays alive until the frame arrives, so CropActivity is
 *   opened from an Activity — this avoids Android 14 background
 *   activity-launch restrictions.
 */
class CaptureActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Delete leftovers from any previous session before starting a new one.
        TempStore.cleanup(this)

        ScreenCaptureService.onResult = { file ->
            if (file != null) {
                val intent = Intent(this, CropActivity::class.java)
                intent.putExtra(CropActivity.EXTRA_IMAGE_PATH, file.absolutePath)
                startActivity(intent)
            } else {
                Toast.makeText(this, "Capture failed", Toast.LENGTH_SHORT).show()
            }
            finish()
        }

        val manager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CODE)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_CODE) return

        if (resultCode != RESULT_OK || data == null) {
            Toast.makeText(this, "Screen capture permission denied", Toast.LENGTH_SHORT)
                .show()
            ScreenCaptureService.onResult = null
            finish()
            return
        }

        val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
            action = ScreenCaptureService.ACTION_START
            putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenCaptureService.EXTRA_DATA, data)
        }
        // Start the mediaProjection foreground service while this activity
        // is in the foreground (required on Android 14).
        startForegroundService(serviceIntent)
        // Do NOT finish here: we wait for ScreenCaptureService.onResult.
    }

    companion object {
        private const val REQUEST_CODE = 1001
    }
}
