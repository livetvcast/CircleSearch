package com.circlesearch

import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Trigger-only accessibility service.
 *
 * Privacy: the service config (res/xml/accessibility_service_config.xml)
 * sets canRetrieveWindowContent=false and canPerformGestures=false, so
 * this service CANNOT read screen text and cannot tap or swipe.
 * onAccessibilityEvent() below intentionally does nothing.
 *
 * Triggers:
 * 1. The system Accessibility button (navigation bar or floating button).
 * 2. Volume Up + Volume Down pressed together (volume keys are only
 *    observed; normal single-key volume presses pass through untouched).
 */
class TriggerAccessibilityService : AccessibilityService() {

    private var volumeUpDown = false
    private var volumeDownDown = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                accessibilityButtonController.registerAccessibilityButtonCallback(
                    object : AccessibilityButtonController.AccessibilityButtonCallback() {
                        override fun onClicked(controller: AccessibilityButtonController) {
                            launchCapture()
                        }
                    }
                )
            } catch (_: Exception) {
                // If the button is unavailable, the volume-key trigger and
                // the in-app "Test capture" button still work.
            }
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP ->
                volumeUpDown = event.action == KeyEvent.ACTION_DOWN
            KeyEvent.KEYCODE_VOLUME_DOWN ->
                volumeDownDown = event.action == KeyEvent.ACTION_DOWN
            else -> return super.onKeyEvent(event)
        }
        if (volumeUpDown && volumeDownDown && event.action == KeyEvent.ACTION_DOWN) {
            volumeUpDown = false
            volumeDownDown = false
            launchCapture()
            return true // consume only this combined press
        }
        return super.onKeyEvent(event)
    }

    private fun launchCapture() {
        val intent = Intent(this, CaptureActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            // Some phones block background activity starts. Fallback:
            // a notification the user can tap to start the capture.
            notifyTapToCapture(intent)
        }
    }

    private fun notifyTapToCapture(captureIntent: Intent) {
        val channelId = "trigger"
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    "Capture trigger",
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
        val pending = PendingIntent.getActivity(
            this,
            0,
            captureIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("CircleSearch")
            .setContentText("Tap to capture the screen")
            .setSmallIcon(R.drawable.ic_stat_search)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        nm.notify(43, notification)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally empty: this service never inspects screen content.
    }

    override fun onInterrupt() {
        // Nothing to interrupt; the service holds no state about content.
    }
}
