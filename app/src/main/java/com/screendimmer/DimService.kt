package com.screendimmer

import android.app.*
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.*
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams

class DimService : Service() {
    companion object { var running = false }
    private var shade: View? = null
    private var manager: WindowManager? = null
    private val handler = Handler(Looper.getMainLooper())
    private val shrink = Handler(Looper.getMainLooper())

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (i?.action == "STOP") Sound.play(this, "off")
        if (i == null || i.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        if (i.action == "PAUSE") {
            Sound.play(this, "tap")
            shade?.visibility = View.INVISIBLE
            handler.postDelayed({ shade?.visibility = View.VISIBLE }, 8000)
            return START_NOT_STICKY
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("dim", "Screen Dimmer", NotificationManager.IMPORTANCE_LOW))
        val prefs = getSharedPreferences("s", MODE_PRIVATE)
        // "SET" dan "WARM" ditekan dari notifikasi
        val set = i.action == "SET" || i.action == "WARM"
        if (i.action == "SET") prefs.edit().putInt("level", i.getIntExtra("level", 65)).apply()
        if (i.action == "WARM") {
            val w = i.getIntExtra("warmth", 0)
            val edit = prefs.edit().putBoolean("warm", w > 0)
            if (w > 0) edit.putInt("warmth", w)
            edit.apply()
        }
        if (set) Sound.play(this, if (i.action == "SET") "pick" else "tap")
        val level = if (set) prefs.getInt("level", 65) else i.getIntExtra("level", 65)
        startForeground(1, Notif.build(this, level, set))
        shrink.removeCallbacksAndMessages(null)
        // kirim ulang: bulatan mengecil lagi dan status terakhir pasti tampil
        shrink.postDelayed({ nm.notify(1, Notif.build(this, level)) }, 400)

        val dim = (100 - level) / 90f
        val warmth = prefs.getInt("warmth", 40)
        val tint = if (prefs.getBoolean("warm", false)) warmth / 100f * 0.45f else 0f
        val a = 1 - (1 - dim) * (1 - tint)
        val k = if (a > 0) tint / a else 0f
        // ukuran dilebihkan supaya tetap penuh saat layar diputar
        val access = DimAccess.instance
        val m = resources.displayMetrics
        val side = maxOf(m.widthPixels, m.heightPixels) * 2
        val lp = LayoutParams(side, side,
            if (access != null) LayoutParams.TYPE_ACCESSIBILITY_OVERLAY else LayoutParams.TYPE_APPLICATION_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or
                LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT)
        lp.alpha = 0.8f
        lp.gravity = android.view.Gravity.CENTER
        if (Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode =
            LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (Build.VERSION.SDK_INT >= 30) lp.fitInsetsTypes = 0
        if (level == 100) lp.screenBrightness = 1f

        val wm = (access ?: this).getSystemService(WindowManager::class.java)
        // kalau mode berganti, buat ulang lapisannya
        if (shade != null && manager !== wm) { remove(); shade = null }
        manager = wm
        val view = shade ?: View(access ?: this)
        view.setBackgroundColor(Color.argb((a * 255).toInt(), (255 * k).toInt(), (147 * k).toInt(), (41 * k).toInt()))
        if (shade == null) wm.addView(view, lp) else wm.updateViewLayout(view, lp)
        shade = view
        running = true

        // timer tidak diulang kalau cuma kembali membuka aplikasi
        if (!set && !i.getBooleanExtra("keep", false)) {
            handler.removeCallbacksAndMessages(null)
            view.visibility = View.VISIBLE
            val minutes = i.getIntExtra("minutes", 0)
            if (minutes > 0) handler.postDelayed({ stopSelf() }, minutes * 60_000L)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        shrink.removeCallbacksAndMessages(null)
        remove()
        shade = null
        running = false
    }

    private fun remove() {
        shade?.let { runCatching { manager?.removeView(it) } }
    }

    override fun onBind(i: Intent?): IBinder? = null
}
