package com.xcluice.sniptext.core

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper

class SnipTriggerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)

        Handler(Looper.getMainLooper()).postDelayed({
            SnipAccessibilityService.instance?.triggerCapture()
        }, 420L)
    }
}
