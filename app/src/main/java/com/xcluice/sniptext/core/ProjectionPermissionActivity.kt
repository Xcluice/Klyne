package com.xcluice.sniptext.core

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle

class ProjectionPermissionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(mgr.createScreenCaptureIntent(), REQ_PROJECTION)
    }

    @Deprecated("Using native Activity result to avoid AndroidX overhead")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PROJECTION && resultCode == RESULT_OK && data != null) {
            val serviceIntent = Intent(this, SnipProjectionService::class.java).apply {
                action = SnipProjectionService.ACTION_START_AND_CAPTURE
                putExtra(SnipProjectionService.EXTRA_RESULT_CODE, resultCode)
                putExtra(SnipProjectionService.EXTRA_DATA, data)
            }
            startForegroundService(serviceIntent)
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        private const val REQ_PROJECTION = 4101
    }
}
