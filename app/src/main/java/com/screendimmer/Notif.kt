package com.screendimmer

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews

// Notifikasi dengan pengatur kecerahan.
object Notif {
    private val CELLS = intArrayOf(R.id.s1, R.id.s2, R.id.s3, R.id.s4, R.id.s5, R.id.s6, R.id.s7, R.id.s8, R.id.s9, R.id.s10)
    private val ON = intArrayOf(R.drawable.on0, R.drawable.on1, R.drawable.on2, R.drawable.on3, R.drawable.on4, R.drawable.on5, R.drawable.on6, R.drawable.on7, R.drawable.on8, R.drawable.on9)
    private val OFF = intArrayOf(R.drawable.off0, R.drawable.off1, R.drawable.off2, R.drawable.off3, R.drawable.off4, R.drawable.off5, R.drawable.off6, R.drawable.off7, R.drawable.off8, R.drawable.off9)
    private fun act(c: Context, code: Int, action: String, level: Int = 0) = PendingIntent.getService(
        c, code, Intent(c, DimService::class.java).setAction(action).putExtra("level", level),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun build(c: Context, level: Int, pop: Boolean = false): Notification {
        // bulatan slider; "pop" = mengembang sesaat setelah diketuk
        val knob = ((level - 5) / 10).coerceIn(0, 9)
        val icon = if (level < 35) {
            if (pop) R.drawable.knob_moon_big else R.drawable.knob_moon
        } else if (pop) R.drawable.knob_sun_big else R.drawable.knob_sun
        val small = RemoteViews(c.packageName, R.layout.notif_small)
        val big = RemoteViews(c.packageName, R.layout.notif_big)
        for (v in listOf(small, big)) {
            CELLS.forEachIndexed { n, id ->
                v.setInt(id, "setBackgroundResource", if (n <= knob) ON[n] else OFF[n])
                v.setImageViewResource(id, if (n == knob) icon else 0)
                v.setOnClickPendingIntent(id, act(c, 30 + n, "SET", (n + 1) * 10))
            }
            v.setOnClickPendingIntent(R.id.minus, act(c, 10, "SET", (level - 10).coerceAtLeast(10)))
            v.setOnClickPendingIntent(R.id.plus, act(c, 11, "SET", (level + 10).coerceAtMost(100)))
        }
        val mood = when {
            level < 28 -> "Malam tenang"
            level < 51 -> "Senja"
            level < 78 -> "Matahari terbenam"
            else -> "Siang cerah"
        }
        small.setTextViewText(R.id.title, "Kecerahan $level%")
        big.setTextViewText(R.id.title, "$level%  $mood")
        listOf(R.id.p1 to 25, R.id.p2 to 40, R.id.p3 to 60, R.id.p4 to 100).forEachIndexed { n, (id, v) ->
            big.setInt(id, "setBackgroundResource", if (level == v) R.drawable.bg_sel else R.drawable.bg_btn)
            big.setOnClickPendingIntent(id, act(c, 20 + n, "SET", v))
        }
        big.setOnClickPendingIntent(R.id.pause, act(c, 1, "PAUSE"))
        big.setOnClickPendingIntent(R.id.off, act(c, 0, "STOP"))
        val open = PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(c, "dim")
            .setSmallIcon(R.drawable.ic_notif)
            .setColor(0xFFFF7A5C.toInt())
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomContentView(small)
            .setCustomBigContentView(big)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .apply {
                if (Build.VERSION.SDK_INT >= 31)
                    setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            }
            .build()
    }
}
