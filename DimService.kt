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
    private val handler = Handler(Looper.getMainLooper())

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (i == null || i.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("dim", "Screen Dimmer", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 0,
            Intent(this, DimService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE)
        startForeground(1, Notification.Builder(this, "dim")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("Screen Dimmer aktif")
            .setContentText("Ketuk untuk mematikan")
            .setContentIntent(stop)
            .build())

        val level = i.getIntExtra("level", 65)
        val dim = (100 - level) / 90f
        val tint = if (i.getBooleanExtra("warm", false)) 0.18f else 0f
        val a = 1 - (1 - dim) * (1 - tint)
        val k = if (a > 0) tint / a else 0f
        val lp = LayoutParams(-1, -1, LayoutParams.TYPE_APPLICATION_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or
                LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT)
        lp.alpha = 0.8f
        if (level == 100) lp.screenBrightness = 1f

        val wm = getSystemService(WindowManager::class.java)
        val view = shade ?: View(this)
        view.setBackgroundColor(Color.argb((a * 255).toInt(), (255 * k).toInt(), (140 * k).toInt(), 0))
        if (shade == null) wm.addView(view, lp) else wm.updateViewLayout(view, lp)
        shade = view
        running = true

        handler.removeCallbacksAndMessages(null)
        val minutes = i.getIntExtra("minutes", 0)
        if (minutes > 0) handler.postDelayed({ stopSelf() }, minutes * 60_000L)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        shade?.let { getSystemService(WindowManager::class.java).removeView(it) }
        shade = null
        running = false
    }

    override fun onBind(i: Intent?): IBinder? = null
}
