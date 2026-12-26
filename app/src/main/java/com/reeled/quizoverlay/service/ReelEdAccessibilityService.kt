package com.reeled.quizoverlay.service

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.accessibility.AccessibilityEvent

class ReelEdAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Accessibility events for short-form video scrolls (Reels, Shorts, TikTok)
    }

    override fun onInterrupt() {
        Log.d(TAG, "Accessibility service interrupted")
    }

    companion object {
        private const val TAG = "ReelEdAccessibility"
    }
}
