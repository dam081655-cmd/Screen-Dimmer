package com.screendimmer

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.Icon as SysIcon
import android.os.Build
import android.widget.RemoteViews

// Notifikasi sunset. Semua gambar digambar di sini, tanpa file drawable tambahan.
object Notif {
    private val CELLS = intArrayOf(R.id.s1, R.id.s2, R.id.s3, R.id.s4, R.id.s5,
        R.id.s6, R.id.s7, R.id.s8, R.id.s9, R.id.s10)

    private fun act(c: Context, code: Int, action: String, level: Int = 0) = PendingIntent.getService(
        c, code, Intent(c, DimService::class.java).setAction(action).putExtra("level", level),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun art(w: Int, h: Int, draw: Canvas.(Paint) -> Unit): Bitmap {
        val b = Bitmap.createBitmap(w * 2, h * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.scale(2f, 2f)
        c.draw(Paint(Paint.ANTI_ALIAS_FLAG))
        return b
    }

    private fun symbol(c: Canvas, p: Paint, kind: String, x: Int, y: Int, s: Int) {
        val u = s / 24f
        fun box(l: Int, t: Int, r: Int, b: Int) =
            c.drawRect(x + l * u, y + t * u, x + r * u, y + b * u, p)
        p.color = Color.WHITE
        when (kind) {
            "minus" -> box(5, 11, 19, 13)
            "plus" -> { box(5, 11, 19, 13); box(11, 5, 13, 19) }
            "pause" -> { box(6, 5, 10, 19); box(14, 5, 18, 19) }
            else -> Icon(kind, Color.WHITE, s).apply { setBounds(x, y, x + s, y + s) }.draw(c)
        }
    }

    // tombol bulat tumpul; "stacked" = ikon di atas tulisan
    private fun button(w: Int, h: Int, kind: String, label: String = "",
                       stacked: Boolean = false, on: Boolean = false) = art(w, h) { p ->
        p.color = if (on) 0xFFF4647A.toInt() else 0x30FFFFFF
        drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), 12f, 12f, p)
        when {
            label.isEmpty() -> symbol(this, p, kind, w / 2 - 12, h / 2 - 12, 24)
            stacked -> symbol(this, p, kind, w / 2 - 10, 7, 20)
            else -> symbol(this, p, kind, w / 2 - 50, h / 2 - 9, 18)
        }
        p.style = Paint.Style.FILL
        p.color = Color.WHITE
        p.textSize = 12f
        p.textAlign = Paint.Align.CENTER
        if (stacked) drawText(label, w / 2f, h - 9f, p)
        else if (label.isNotEmpty()) drawText(label, w / 2f + 10, h / 2f + 4, p)
    }

    // satu potongan bar; potongan ke-"knob" berisi bulatan matahari atau bulan
    private fun cell(w: Int, h: Int, n: Int, knob: Int, level: Int, pop: Boolean) = art(w, h) { p ->
        if (n <= knob) p.shader = LinearGradient(-n * w.toFloat(), 0f, (10 - n) * w.toFloat(), 0f,
            intArrayOf(0xFF8F7BFF.toInt(), 0xFFFF6F7D.toInt(), 0xFFFFE08A.toInt()),
            null, Shader.TileMode.CLAMP)
        else p.color = 0x40FFFFFF
        drawRect(0f, h / 2f - 4, w.toFloat(), h / 2f + 4, p)
        p.shader = null
        if (n == knob) {
            val x = w / 2f
            val y = h / 2f
            if (pop) { p.color = 0x66FFFFFF; drawCircle(x, y, 12f, p) }
            p.color = 0xFFFFF4D6.toInt()
            drawCircle(x, y, if (pop) 10f else 8f, p)
            if (level < 35) {
                p.color = 0xFF4A3C8C.toInt(); drawCircle(x, y, 4.5f, p)
                p.color = 0xFFFFF4D6.toInt(); drawCircle(x + 2, y - 2, 3.5f, p)
            } else {
                p.color = 0xFFFF8A3D.toInt(); drawCircle(x, y, if (pop) 5f else 3.5f, p)
            }
        }
    }

    fun build(c: Context, level: Int, pop: Boolean = false): Notification {
        val small = RemoteViews(c.packageName, R.layout.notif_small)
        val big = RemoteViews(c.packageName, R.layout.notif_big)
        val knob = ((level - 5) / 10).coerceIn(0, 9)
        val minus = button(40, 40, "minus")
        val plus = button(40, 40, "plus")
        for (v in listOf(small, big)) {
            v.setImageViewBitmap(R.id.minus, minus)
            v.setImageViewBitmap(R.id.plus, plus)
            v.setOnClickPendingIntent(R.id.minus, act(c, 10, "SET", (level - 10).coerceAtLeast(10)))
            v.setOnClickPendingIntent(R.id.plus, act(c, 11, "SET", (level + 10).coerceAtMost(100)))
            CELLS.forEachIndexed { n, id ->
                val image = if (v === small) cell(22, 24, n, knob, level, pop)
                    else cell(26, 32, n, knob, level, pop)
                v.setImageViewBitmap(id, image)
                v.setOnClickPendingIntent(id, act(c, 30 + n, "SET", (n + 1) * 10))
            }
        }
        val mood = when {
            level < 28 -> "Malam tenang"
            level < 51 -> "Senja"
            level < 78 -> "Matahari terbenam"
            else -> "Siang cerah"
        }
        small.setTextViewText(R.id.title, "Kecerahan $level%")
        big.setTextViewText(R.id.title, "$level%  $mood")
        big.setImageViewBitmap(R.id.logo, button(28, 28, "sunset", on = true))
        listOf(Triple(R.id.p1, "moon" to "Malam", 25), Triple(R.id.p2, "sunset" to "Senja", 40),
            Triple(R.id.p3, "book" to "Baca", 60), Triple(R.id.p4, "sun" to "Terang", 100))
            .forEachIndexed { n, (id, look, v) ->
                big.setImageViewBitmap(id, button(70, 50, look.first, look.second, true, level == v))
                big.setOnClickPendingIntent(id, act(c, 20 + n, "SET", v))
            }
        big.setImageViewBitmap(R.id.pause, button(140, 36, "pause", "Jeda 8 detik"))
        big.setImageViewBitmap(R.id.off, button(140, 36, "power", "Matikan"))
        big.setOnClickPendingIntent(R.id.pause, act(c, 1, "PAUSE"))
        big.setOnClickPendingIntent(R.id.off, act(c, 0, "STOP"))
        val open = PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        val statusIcon = art(24, 24) { p -> symbol(this, p, "sunset", 0, 0, 24) }
        return Notification.Builder(c, "dim")
            .setSmallIcon(SysIcon.createWithBitmap(statusIcon))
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
