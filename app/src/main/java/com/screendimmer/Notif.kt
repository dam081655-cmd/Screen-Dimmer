package com.screendimmer

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object Notif {
    private fun act(c: Context, code: Int, action: String, level: Int = 0) = PendingIntent.getService(
        c, code, Intent(c, DimService::class.java).setAction(action).putExtra("level", level),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun build(c: Context, level: Int, pop: Boolean = false): Notification {
        val mood = when {
            level < 28 -> "Malam tenang"
            level < 51 -> "Senja"
            level < 78 -> "Matahari terbenam"
            else -> "Siang cerah"
        }
        val open = PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        return Notification.Builder(c, "dim")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setColor(0xFFFF7A5C.toInt())
            .setContentTitle("Screen Dimmer - $level%")
            .setContentText(if (pop) "Kecerahan diperbarui" else mood)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(android.R.drawable.ic_media_previous, "-10%",
                act(c, 10, "SET", (level - 10).coerceAtLeast(10)))
            .addAction(android.R.drawable.ic_media_next, "+10%",
                act(c, 11, "SET", (level + 10).coerceAtMost(100)))
            .addAction(android.R.drawable.ic_media_pause, "Jeda 8 detik", act(c, 1, "PAUSE"))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Matikan", act(c, 0, "STOP"))
            .build()
    }
}
