package com.screendimmer

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

// Dipakai untuk menutupi status bar dan navigasi, serta jeda saat screenshot.
class DimAccess : AccessibilityService() {
    companion object { var instance: DimAccess? = null }

    private val handler = Handler(Looper.getMainLooper())

    // Screenshot = volume bawah + power. Tombol power tidak bisa dibaca, jadi dicek hasilnya:
    // kalau volume berubah berarti cuma atur suara, kalau tetap berarti screenshot.
    // Tombol tetap diteruskan (false), jadi volume dan screenshot berjalan biasa.
    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && event.action == KeyEvent.ACTION_DOWN &&
            event.repeatCount == 0) {
            val before = volumes()
            handler.postDelayed({ if (volumes() == before) DimService.live?.pause(2500) }, 250)
        }
        return false
    }

    private fun volumes(): List<Int> {
        val audio = getSystemService(android.media.AudioManager::class.java)
        return (0..5).map { audio.getStreamVolume(it) }
    }

    // tutup panel notifikasi, tunggu hilang, lalu ambil screenshot
    fun shoot(done: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < 28) return done(false)
        performGlobalAction(if (Build.VERSION.SDK_INT >= 31) GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE
            else GLOBAL_ACTION_BACK)
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ done(performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)) }, 900)
    }

    override fun onServiceConnected() {
        instance = this
        DimService.live?.redraw() // pindah ke lapisan layar penuh
        // baru saja diizinkan dari aplikasi: langsung kembali
        val kind = Permit.pending(this)
        if (kind == "access" || kind == "back") Permit.back(this)
    }

    override fun onUnbind(i: Intent?): Boolean {
        instance = null
        handler.removeCallbacksAndMessages(null)
        DimService.live?.redraw()
        return false
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
