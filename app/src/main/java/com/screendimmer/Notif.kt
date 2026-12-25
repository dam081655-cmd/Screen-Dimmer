package com.screendimmer

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.Icon as SysIcon
import android.os.Build
import android.view.View
import android.widget.RemoteViews

// Notifikasi sunset. Semua gambar digambar di sini.
object Notif {
    private val CELLS = intArrayOf(R.id.s1, R.id.s2, R.id.s3, R.id.s4, R.id.s5,
        R.id.s6, R.id.s7, R.id.s8, R.id.s9, R.id.s10)
    private val WARM = intArrayOf(R.id.w1, R.id.w2, R.id.w3, R.id.w4, R.id.w5,
        R.id.w6, R.id.w7, R.id.w8, R.id.w9, R.id.w10)
    private val TRACKS = intArrayOf(R.id.t1, R.id.t2, R.id.t3, R.id.t4, R.id.t5,
        R.id.t6, R.id.t7, R.id.t8, R.id.t9, R.id.t10)
    private val WTRACKS = intArrayOf(R.id.wt1, R.id.wt2, R.id.wt3, R.id.wt4, R.id.wt5,
        R.id.wt6, R.id.wt7, R.id.wt8, R.id.wt9, R.id.wt10)
    private val HALOS = intArrayOf(R.id.h1, R.id.h2, R.id.h3, R.id.h4, R.id.h5,
        R.id.h6, R.id.h7, R.id.h8, R.id.h9, R.id.h10)
    private val WHALOS = intArrayOf(R.id.wh1, R.id.wh2, R.id.wh3, R.id.wh4, R.id.wh5,
        R.id.wh6, R.id.wh7, R.id.wh8, R.id.wh9, R.id.wh10)
    private val GLOWS = intArrayOf(R.id.g1, R.id.g2, R.id.g3, R.id.g4)
    private var scale = 3f // ikut kerapatan layar supaya tajam
    private val cache = HashMap<String, Bitmap>()

    private fun act(c: Context, code: Int, action: String, key: String = "level", value: Int = 0) =
        PendingIntent.getService(c, code,
            Intent(c, DimService::class.java).setAction(action).putExtra(key, value),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun art(w: Int, h: Int, draw: Canvas.(Paint) -> Unit): Bitmap {
        val b = Bitmap.createBitmap((w * scale).toInt(), (h * scale).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.scale(scale, scale)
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

    // jalur boleh melebar, bulatan dipisah supaya tidak pernah gepeng
    private fun track(n: Int, knob: Int, warm: Boolean): Bitmap {
        val on = n <= knob
        return cached("t.$n.$on.$warm", 22, 10) { p ->
            if (on) {
                val colors = if (warm)
                    intArrayOf(0xFFFFF0B0.toInt(), 0xFFFFB347.toInt(), 0xFFFF5A1E.toInt())
                else intArrayOf(0xFF8F7BFF.toInt(), 0xFFFF6F7D.toInt(), 0xFFFFE08A.toInt())
                p.color = Color.BLACK
                p.shader = LinearGradient(-n * 22f, 0f, (10 - n) * 22f, 0f, colors, null, Shader.TileMode.CLAMP)
            } else p.color = 0x40FFFFFF
            drawRoundRect(if (n == 0) 3f else -6f, 0f, if (n == 9) 19f else 28f, 10f, 5f, 5f, p)
        }
    }

    private fun thumb(moon: Boolean, pop: Boolean) = cached("k.$moon.$pop", 24, 24) { p ->
        if (pop) { p.color = 0x66FFFFFF; drawCircle(12f, 12f, 12f, p) }
        p.color = 0xFFFFF4D6.toInt()
        drawCircle(12f, 12f, 10f, p)
        p.color = if (moon) 0xFF4A3C8C.toInt() else 0xFFFF8A2A.toInt()
        drawCircle(12f, 12f, 5f, p)
        if (moon) { p.color = 0xFFFFF4D6.toInt(); drawCircle(14f, 10f, 4f, p) }
    }

    // pemandangan saja, tulisannya pakai TextView biar tajam
    private fun banner(level: Int) = art(360, 44) { p ->
        val t = (level - 10) / 90f
        val night = t < 0.3f
        val top = (if (night) 0xFF0E1240 else if (t < 0.75f) 0xFF4A2A78 else 0xFF2F76D8).toInt()
        val low = (if (night) 0xFF46397A else if (t < 0.75f) 0xFFFF7A5C else 0xFF9AD0FF).toInt()
        p.shader = LinearGradient(0f, 0f, 0f, 44f, top, low, Shader.TileMode.CLAMP)
        drawRect(0f, 0f, 360f, 44f, p)
        p.shader = null
        if (night) {
            p.color = 0xCCFFFFFF.toInt()
            for (i in 0..6) drawCircle(130f + i * 22f, 7f + i * 11 % 23, 1f, p)
        }
        p.color = 0x992A1450.toInt()
        drawPath(Path().apply {
            moveTo(0f, 44f); lineTo(0f, 34f); lineTo(90f, 30f); lineTo(160f, 39f)
            lineTo(210f, 40f); lineTo(270f, 26f); lineTo(360f, 37f); lineTo(360f, 44f); close()
        }, p)
    }

    // level = nilai tujuan (dipakai tombol), shown/warmShown = posisi yang sedang digambar
    fun build(c: Context, level: Int, pop: Boolean = false, shown: Int = level,
              warmShown: Int? = null): Notification {
        scale = c.resources.displayMetrics.density.coerceIn(2f, 3f)
        val prefs = c.getSharedPreferences("s", Context.MODE_PRIVATE)
        val warm = prefs.getBoolean("warm", false)
        val warmth = prefs.getInt("warmth", 40)
        val small = RemoteViews(c.packageName, R.layout.dim_small)
        val big = RemoteViews(c.packageName, R.layout.dim_big)
        val knob = ((shown - 5) / 10).coerceIn(0, 9)
        val heat = warmShown ?: if (warm) warmth else 0
        val warmKnob = if (heat > 0) ((heat - 5) / 10).coerceIn(0, 9) else -1
        for (v in listOf(small, big)) {
            v.setImageViewBitmap(R.id.minus, round(36, "minus"))
            v.setImageViewBitmap(R.id.plus, round(36, "plus"))
            v.setOnClickPendingIntent(R.id.minus,
                act(c, 10, "SET", value = (level - 10).coerceAtLeast(10)))
            v.setOnClickPendingIntent(R.id.plus,
                act(c, 11, "SET", value = (level + 10).coerceAtMost(100)))
            CELLS.forEachIndexed { n, id ->
                v.setImageViewBitmap(TRACKS[n], track(n, knob, false))
                if (n == knob) v.setImageViewBitmap(id, thumb(shown < 35, pop))
                else v.setImageViewResource(id, 0)
                v.setViewVisibility(HALOS[n], if (n == knob) View.VISIBLE else View.GONE)
                v.setOnClickPendingIntent(id, act(c, 30 + n, "SET", value = (n + 1) * 10))
            }
        }
        WARM.forEachIndexed { n, id ->
            big.setImageViewBitmap(WTRACKS[n], track(n, warmKnob, true))
            if (n == warmKnob) big.setImageViewBitmap(id, thumb(false, false))
            else big.setImageViewResource(id, 0)
            big.setViewVisibility(WHALOS[n], if (n == warmKnob) View.VISIBLE else View.GONE)
            big.setOnClickPendingIntent(id, act(c, 40 + n, "WARM", "warmth", (n + 1) * 10))
        }
        big.setImageViewBitmap(R.id.flame, round(30, "flame", warm))
        big.setOnClickPendingIntent(R.id.flame,
            act(c, 50, "WARM", "warmth", if (warm) 0 else maxOf(warmth, 20)))
        big.setTextViewText(R.id.wtext, if (heat > 0) "$heat%" else "Mati")
        big.setViewVisibility(R.id.fhalo, if (warm) View.VISIBLE else View.GONE)
        big.setViewVisibility(R.id.wshine, if (warm) View.VISIBLE else View.GONE)
        val mood = when {
            shown < 28 -> "Malam tenang"
            shown < 51 -> "Senja"
            shown < 78 -> "Matahari terbenam"
            else -> "Siang cerah"
        }
        small.setTextViewText(R.id.title,
            "Kecerahan $shown%" + if (warm) "  •  Hangat $warmth%" else "")
        big.setImageViewBitmap(R.id.banner, banner(shown))
        big.setTextViewText(R.id.btitle, "$shown%")
        big.setTextViewText(R.id.bmood, mood)
        val night = shown < 37
        big.setViewVisibility(R.id.sun, if (night) View.GONE else View.VISIBLE)
        big.setViewVisibility(R.id.moon, if (night) View.VISIBLE else View.GONE)
        big.setViewVisibility(R.id.star, if (night) View.VISIBLE else View.GONE)
        listOf(Triple(R.id.p1, "moon" to "Malam", 25), Triple(R.id.p2, "sunset" to "Senja", 40),
            Triple(R.id.p3, "book" to "Baca", 60), Triple(R.id.p4, "sun" to "Terang", 100))
            .forEachIndexed { n, (id, look, v) ->
                big.setImageViewBitmap(id, preset(look.first, look.second, level == v))
                big.setOnClickPendingIntent(id, act(c, 20 + n, "SET", value = v))
                big.setViewVisibility(GLOWS[n], if (level == v) View.VISIBLE else View.GONE)
            }
        big.setImageViewBitmap(R.id.pause, round(40, "camera"))
        big.setImageViewBitmap(R.id.off, round(40, "power", true))
        big.setOnClickPendingIntent(R.id.pause, act(c, 1, "SHOT"))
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
