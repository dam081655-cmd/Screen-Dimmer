package com.screendimmer

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

// Hanya dipakai supaya peredup bisa menutupi status bar dan tombol navigasi.
class DimAccess : AccessibilityService() {
    companion object { var instance: DimAccess? = null }
    override fun onServiceConnected() { instance = this }
    override fun onUnbind(i: Intent?): Boolean { instance = null; return false }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
