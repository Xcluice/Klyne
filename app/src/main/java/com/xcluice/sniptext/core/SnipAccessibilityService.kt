package com.xcluice.sniptext.core

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

class SnipAccessibilityService : AccessibilityService() {

    private var overlayManager: SelectionOverlayManager? = null
    private var store: SettingsStore? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        store = SettingsStore(this)
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        overlayManager = SelectionOverlayManager(this, wm)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        overlayManager?.dismiss()
    }

    override fun onDestroy() {
        overlayManager?.dismiss()
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun triggerCapture() {
        if (overlayManager?.isShowing == true) {
            overlayManager?.dismiss()
            return
        }

        val haptic = store?.loadSettings()?.hapticEnabled ?: true
        if (haptic) {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            vibrator?.vibrate(VibrationEffect.createOneShot(24L, VibrationEffect.DEFAULT_AMPLITUDE))
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        try {
                            val hwBitmap = Bitmap.wrapHardwareBuffer(
                                screenshot.hardwareBuffer,
                                screenshot.colorSpace
                            )
                            val softBitmap = hwBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                            hwBitmap?.recycle()
                            screenshot.hardwareBuffer.close()
                            if (softBitmap != null) {
                                showSelectionOverlay(softBitmap)
                            } else {
                                Toast.makeText(
                                    this@SnipAccessibilityService,
                                    "Could not read screen frame",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        } catch (e: Exception) {
                            Toast.makeText(
                                this@SnipAccessibilityService,
                                "Capture failed: ${e.message}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        Toast.makeText(
                            this@SnipAccessibilityService,
                            "Screenshot blocked on this screen (code $errorCode)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            )
        } else if (SnipProjectionService.isRunning) {
            val intent = Intent(this, SnipProjectionService::class.java).apply {
                action = SnipProjectionService.ACTION_CAPTURE_AGAIN
            }
            startForegroundService(intent)
        } else {
            val permIntent = Intent(this, ProjectionPermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(permIntent)
        }
    }

    fun showSelectionOverlay(bitmap: Bitmap) {
        overlayManager?.show(bitmap)
    }

    companion object {
        @Volatile
        var instance: SnipAccessibilityService? = null
    }
}
