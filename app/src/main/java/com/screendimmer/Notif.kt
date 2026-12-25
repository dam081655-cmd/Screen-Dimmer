package com.screendimmer

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.Icon as SysIcon
import android.os.Build
import android.widget.RemoteViews

// Notifikasi sunset. Semua gambar digambar di sini.
object Notif {
    private val CELLS = intArrayOf(R.id.s1, R.id.s2, R.id.s3, R.id.s4, R.id.s5,
        R.id.s6, R.id.s7, R.id.s8, R.id.s9, R.id.s10)
    private val WARM = intArrayOf(R.id.w1, R.id.w2, R.id.w3, R.id.w4, R.id.w5,
        R.id.w6, R.id.w7, R.id.w8, R.id.w9, R.id.w10)
    private val cache = HashMap<String, Bitmap>()

    private fun act(c: Context, code: Int, action: String, key: String = "level", value: Int = 0) =
        PendingIntent.getService(c, code,
            Intent(c, DimService::class.java).setAction(action).putExtra(key, value),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun art(w: Int, h: Int, draw: Canvas.(Paint) -> Unit): Bitmap {
        val b = Bitmap.createBitmap(w * 2, h * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.scale(2f, 2f)
        c.draw(Paint(Paint.ANTI_ALIAS_FLAG))
        return b
    }

    private fun cached(key: String, w: Int, h: Int, draw: Canvas.(Paint) -> Unit): Bitmap =
        cache.getOrPut(key) { art(w, h, draw) }

    private fun fillSunset(p: Paint, from: Float, to: Float) {
        p.color = Color.BLACK
        p.shader = LinearGradient(from, from, to, to,
            0xFFFFB45E.toInt(), 0xFFF0527A.toInt(), Shader.TileMode.CLAMP)
    }

    private fun ring(c: Canvas, p: Paint, x: Float, y: Float, r: Float) {
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1f
        p.color = 0x66FFFFFF
        c.drawCircle(x, y, r, p)
        p.style = Paint.Style.FILL
    }

    private fun symbol(c: Canvas, p: Paint, kind: String, cx: Float, cy: Float, s: Int) {
        val u = s / 24f
        p.shader = null
        p.color = Color.WHITE
        p.strokeWidth = 2.6f * u
        p.strokeCap = Paint.Cap.ROUND
        fun line(x1: Int, y1: Int, x2: Int, y2: Int) =
            c.drawLine(cx + x1 * u, cy + y1 * u, cx + x2 * u, cy + y2 * u, p)
        when (kind) {
            "minus" -> line(-6, 0, 6, 0)
            "plus" -> { line(-6, 0, 6, 0); line(0, -6, 0, 6) }
            "pause" -> { line(-4, -6, -4, 6); line(4, -6, 4, 6) }
            else -> {
                val x = (cx - s / 2f).toInt()
                val y = (cy - s / 2f).toInt()
                Icon(kind, Color.WHITE, s).apply { setBounds(x, y, x + s, y + s) }.draw(c)
            }
        }
    }

    // tombol bulat
    private fun round(size: Int, kind: String, on: Boolean = false) =
        cached("r.$size.$kind.$on", size, size) { p ->
            val m = size / 2f
            if (on) fillSunset(p, 0f, size.toFloat()) else p.color = 0x33FFFFFF
            drawCircle(m, m, m - 1, p)
            ring(this, p, m, m, m - 1.5f)
            symbol(this, p, kind, m, m, size / 2 + 2)
        }

    // preset: lingkaran berikon dengan nama di bawahnya
    private fun preset(kind: String, label: String, on: Boolean) =
        cached("p.$kind.$on", 56, 50) { p ->
            if (on) fillSunset(p, 11f, 45f) else p.color = 0x33FFFFFF
            drawCircle(28f, 18f, 17f, p)
            if (on) ring(this, p, 28f, 18f, 17f)
            symbol(this, p, kind, 28f, 18f, 20)
            p.style = Paint.Style.FILL
            p.color = if (on) 0xFFFFD98A.toInt() else Color.WHITE
            p.textSize = 11f
            p.textAlign = Paint.Align.CENTER
            drawText(label, 28f, 47f, p)
        }

    // potongan slider berujung tumpul; potongan ke-"knob" diberi bulatan
    private fun cell(n: Int, knob: Int, h: Int, warm: Boolean, moon: Boolean, pop: Boolean): Bitmap {
        val on = n <= knob
        val dot = n == knob
        return cached("c.$h.$n.$on.$dot.$warm.${dot && moon}.${dot && pop}", 22, h) { p ->
            val y = h / 2f
            val left = if (n == 0) 3f else -6f
            val right = if (n == 9) 19f else 28f
            if (on) {
                val colors = if (warm)
                    intArrayOf(0xFFFFF0B0.toInt(), 0xFFFFB347.toInt(), 0xFFFF5A1E.toInt())
                else intArrayOf(0xFF8F7BFF.toInt(), 0xFFFF6F7D.toInt(), 0xFFFFE08A.toInt())
                p.color = Color.BLACK
                p.shader = LinearGradient(-n * 22f, 0f, (10 - n) * 22f, 0f,
                    colors, null, Shader.TileMode.CLAMP)
            } else p.color = 0x40FFFFFF
            drawRoundRect(left, y - 5, right, y + 5, 5f, 5f, p)
            p.shader = null
            if (dot) {
                if (pop) { p.color = 0x66FFFFFF; drawCircle(11f, y, 11f, p) }
                p.color = 0xFFFFF4D6.toInt()
                drawCircle(11f, y, if (pop) 10f else 9f, p)
                p.color = if (moon) 0xFF4A3C8C.toInt() else 0xFFFF8A2A.toInt()
                drawCircle(11f, y, 4.5f, p)
                if (moon) { p.color = 0xFFFFF4D6.toInt(); drawCircle(13f, y - 2, 3.5f, p) }
            }
        }
    }

    // spanduk pemandangan senja bersudut tumpul
    private fun banner(level: Int, mood: String) = art(220, 48) { p ->
        val t = (level - 10) / 90f
        val night = t < 0.3f
        val top = (if (night) 0xFF0E1240 else if (t < 0.75f) 0xFF4A2A78 else 0xFF2F76D8).toInt()
        val low = (if (night) 0xFF46397A else if (t < 0.75f) 0xFFFF7A5C else 0xFF9AD0FF).toInt()
        clipPath(Path().apply { addRoundRect(0f, 0f, 220f, 48f, 18f, 18f, Path.Direction.CW) })
        p.shader = LinearGradient(0f, 0f, 0f, 48f, top, low, Shader.TileMode.CLAMP)
        drawRect(0f, 0f, 220f, 48f, p)
        p.shader = null
        p.color = if (night) 0xFFF4F1D8.toInt() else 0xFFFFE08A.toInt()
        val sunY = if (night) 16f else 42f - 30f * t
        drawCircle(170f, sunY, 11f, p)
        if (night) { p.color = top; drawCircle(175f, sunY - 4, 9f, p) }
        p.color = 0x992A1450.toInt()
        drawPath(Path().apply {
            moveTo(0f, 48f); lineTo(0f, 40f); lineTo(70f, 34f); lineTo(100f, 42f)
            lineTo(140f, 43f); lineTo(198f, 29f); lineTo(220f, 39f); lineTo(220f, 48f); close()
        }, p)
        p.color = 0x88FFFFFF.toInt()
        p.strokeWidth = 1.5f
        p.strokeCap = Paint.Cap.ROUND
        drawLine(154f, 42f, 186f, 42f, p)
        drawLine(161f, 46f, 179f, 46f, p)
        p.color = Color.WHITE
        p.typeface = Typeface.DEFAULT_BOLD
        p.setShadowLayer(3f, 0f, 1f, 0x99000000.toInt())
        p.textSize = 19f
        drawText("$level%", 12f, 23f, p)
        p.textSize = 10f
        drawText(mood, 12f, 37f, p)
    }

    fun build(c: Context, level: Int, pop: Boolean = false): Notification {
        val prefs = c.getSharedPreferences("s", Context.MODE_PRIVATE)
        val warm = prefs.getBoolean("warm", false)
        val warmth = prefs.getInt("warmth", 40)
        val small = RemoteViews(c.packageName, R.layout.notif_small)
        val big = RemoteViews(c.packageName, R.layout.notif_big)
        val knob = ((level - 5) / 10).coerceIn(0, 9)
        val warmKnob = if (warm) ((warmth - 5) / 10).coerceIn(0, 9) else -1
        for (v in listOf(small, big)) {
            v.setImageViewBitmap(R.id.minus, round(36, "minus"))
            v.setImageViewBitmap(R.id.plus, round(36, "plus"))
            v.setOnClickPendingIntent(R.id.minus,
                act(c, 10, "SET", value = (level - 10).coerceAtLeast(10)))
            v.setOnClickPendingIntent(R.id.plus,
                act(c, 11, "SET", value = (level + 10).coerceAtMost(100)))
            CELLS.forEachIndexed { n, id ->
                v.setImageViewBitmap(id,
                    cell(n, knob, if (v === small) 24 else 32, false, level < 35, pop))
                v.setOnClickPendingIntent(id, act(c, 30 + n, "SET", value = (n + 1) * 10))
            }
        }
        WARM.forEachIndexed { n, id ->
            big.setImageViewBitmap(id, cell(n, warmKnob, 28, true, false, false))
            big.setOnClickPendingIntent(id, act(c, 40 + n, "WARM", "warmth", (n + 1) * 10))
        }
        big.setImageViewBitmap(R.id.flame, round(30, "flame", warm))
        big.setOnClickPendingIntent(R.id.flame,
            act(c, 50, "WARM", "warmth", if (warm) 0 else maxOf(warmth, 20)))
        big.setTextViewText(R.id.wtext, if (warm) "$warmth%" else "Mati")
        val mood = when {
            level < 28 -> "Malam tenang"
            level < 51 -> "Senja"
            level < 78 -> "Matahari terbenam"
            else -> "Siang cerah"
        }
        small.setTextViewText(R.id.title,
            "Kecerahan $level%" + if (warm) "  •  Hangat $warmth%" else "")
        big.setImageViewBitmap(R.id.banner, banner(level, mood))
        listOf(Triple(R.id.p1, "moon" to "Malam", 25), Triple(R.id.p2, "sunset" to "Senja", 40),
            Triple(R.id.p3, "book" to "Baca", 60), Triple(R.id.p4, "sun" to "Terang", 100))
            .forEachIndexed { n, (id, look, v) ->
                big.setImageViewBitmap(id, preset(look.first, look.second, level == v))
                big.setOnClickPendingIntent(id, act(c, 20 + n, "SET", value = v))
            }
        big.setImageViewBitmap(R.id.pause, round(40, "pause"))
        big.setImageViewBitmap(R.id.off, round(40, "power", true))
        big.setOnClickPendingIntent(R.id.pause, act(c, 1, "PAUSE"))
        big.setOnClickPendingIntent(R.id.off, act(c, 0, "STOP"))
        val open = PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        val statusIcon = art(24, 24) { p -> symbol(this, p, "sunset", 12f, 12f, 24) }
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
