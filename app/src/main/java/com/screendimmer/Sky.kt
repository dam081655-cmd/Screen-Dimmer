package com.screendimmer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// Pemandangan senja: geser naik untuk terang, turun untuk gelap.
class Sky(c: Context, private val level: () -> Int, private val warm: () -> Boolean,
          private val change: (Int) -> Unit) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val d = resources.displayMetrics.density
    private val tick = Runnable { invalidate() }
    private var startY = 0f
    private var startLevel = 0
    private var shown = -1f
    private var speed = 0f
    private var onBar = false
    private var onTrack = false
    private var touching = false
    private var grow = 0f
    private var fingerX = 0f
    private var fingerY = 0f
    private var downAt = 0L
    private var mood = ""
    private var moodAt = 0L
    // titik warna: malam, senja, sunset, siang
    private val stops = floatArrayOf(0f, 0.28f, 0.6f, 1f)

    private fun tone(t: Float, vararg c: Long): Int {
        var i = 0
        while (i < 2 && t > stops[i + 1]) i++
        val f = ((t - stops[i]) / (stops[i + 1] - stops[i])).coerceIn(0f, 1f)
        val a = c[i].toInt()
        val b = c[i + 1].toInt()
        fun ch(s: Int) = (((a shr s) and 255) + (((b shr s) and 255) - ((a shr s) and 255)) * f).toInt()
        return Color.rgb(ch(16), ch(8), ch(0))
    }

    private fun fade(color: Int, a: Float) =
        (color and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)

    private fun fill(color: Int) { p.shader = null; p.color = color }
    private fun shade(s: Shader) { p.color = Color.BLACK; p.shader = s }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val u = minOf(w, h)
        val lv = level()
        val motion = ValueAnimator.areAnimatorsEnabled()
        // mengikuti jari dengan cepat, memantul halus saat pilih preset
        if (shown < 0 || !motion) { shown = lv.toFloat(); speed = 0f }
        else if (touching) { shown += (lv - shown) * 0.6f; speed = 0f }
        else { speed = (speed + (lv - shown) * 0.09f) * 0.72f; shown += speed }
        val goal = if (touching) 1f else 0f
        grow = if (!motion) goal else grow + (goal - grow) * 0.28f
        val t = (shown.coerceIn(10f, 100f) - 10) / 90f
        val time = if (motion) (SystemClock.uptimeMillis() % 600_000) / 1000f else 0f
        val sea = h * 0.64f
        c.save()
        path.reset()
        path.addRoundRect(0f, 0f, w, h, 28 * d, 28 * d, Path.Direction.CW)
        c.clipPath(path)

        // langit
        val top = tone(t, 0xFF070A1F, 0xFF1F1B4D, 0xFF3B2A6E, 0xFF2F7CF6)
        val mid = tone(t, 0xFF151B45, 0xFF6A3A7C, 0xFFD9577A, 0xFF74B6FA)
        val low = tone(t, 0xFF2A3270, 0xFFE0637A, 0xFFFFA552, 0xFFD4EEFF)
        shade(LinearGradient(0f, 0f, 0f, sea, intArrayOf(top, mid, low),
            floatArrayOf(0f, 0.58f, 1f), Shader.TileMode.CLAMP))
        c.drawRect(0f, 0f, w, sea, p)

        // bintang berkelip
        val night = 1 - t / 0.45f
        if (night > 0) for (i in 1..60) {
            fill(fade(Color.WHITE, night * (0.65f + 0.35f * sin(time * 2 + i))))
            c.drawCircle(w * ((i * 0.618f) % 1f), sea * ((i * 0.367f) % 1f),
                d * (if (i % 9 == 0) 1.8f else 0.8f), p)
        }

        // matahari dan cahayanya
        val x = w * 0.6f
        val y = h * (0.78f - 0.58f * t * t)
        val r = u * 0.11f
        val sun = tone(t, 0xFFE0524A, 0xFFFF6A4D, 0xFFFFB347, 0xFFFFF0A8)
        shade(RadialGradient(x, y, r * 4, fade(sun, t * 1.2f), fade(sun, 0f), Shader.TileMode.CLAMP))
        c.drawCircle(x, y, r * 4, p)
        if (t > 0.2f) {
            c.save(); c.rotate(time * 4, x, y)
            fill(fade(sun, 0.1f))
            repeat(12) {
                path.reset(); path.moveTo(x, y)
                path.lineTo(x + r * 3.2f, y - r * 0.22f); path.lineTo(x + r * 3.2f, y + r * 0.22f)
                path.close(); c.drawPath(path, p); c.rotate(30f, x, y)
            }
            c.restore()
        }
        shade(LinearGradient(x, y - r, x, y + r, 0xFFFFF3C4.toInt(), sun, Shader.TileMode.CLAMP))
        c.drawCircle(x, y, r, p)

        // bulan berkawah
        val moon = ((0.4f - t) / 0.25f).coerceIn(0f, 1f)
        if (moon > 0) {
            val mx = w * 0.62f
            val my = h * 0.2f
            shade(RadialGradient(mx, my, r * 3, fade(0xFFCFD8FF.toInt(), moon * 0.5f),
                fade(0xFFCFD8FF.toInt(), 0f), Shader.TileMode.CLAMP))
            c.drawCircle(mx, my, r * 3, p)
            fill(fade(0xFFF4F1D8.toInt(), moon)); c.drawCircle(mx, my, r * 0.8f, p)
            fill(fade(0xFFD5D0B5.toInt(), moon))
            c.drawCircle(mx - r * 0.25f, my - r * 0.2f, r * 0.18f, p)
            c.drawCircle(mx + r * 0.3f, my + r * 0.1f, r * 0.12f, p)
            c.drawCircle(mx - r * 0.05f, my + r * 0.4f, r * 0.09f, p)
        }

        // awan berjalan pelan
        val cloud = tone(t, 0xFF3A4078, 0xFFB0577F, 0xFFFF8F7A, 0xFFFFFFFF)
        for (i in 0..3) {
            val cw = u * (0.34f + i % 2 * 0.14f)
            val cx = (w * (0.13f + i * 0.29f) + time * d * (3 + i)) % (w + cw * 2) - cw
            val cy = h * (0.14f + (i * 0.137f) % 0.3f)
            path.reset()
            path.addRoundRect(cx, cy, cx + cw, cy + cw * 0.12f, cw, cw, Path.Direction.CW)
            path.addOval(cx + cw * 0.2f, cy - cw * 0.09f, cx + cw * 0.62f, cy + cw * 0.1f, Path.Direction.CW)
            path.addOval(cx + cw * 0.48f, cy - cw * 0.05f, cx + cw * 0.8f, cy + cw * 0.1f, Path.Direction.CW)
            fill(fade(cloud, 0.55f)); c.drawPath(path, p)
        }

        // burung terbang melintas
        if (t > 0.25f) {
            p.style = Paint.Style.STROKE
            p.strokeCap = Paint.Cap.ROUND
            fill(0xCC2A1636.toInt())
            for (i in 0..7) {
                val far = i > 4
                val s = (if (far) 4 else 6 + i % 3 * 2) * d
                p.strokeWidth = (if (far) 1.1f else 1.8f) * d
                val bx = (time * (if (far) 18f else 34f) * d + w * 0.28f + i * w * 0.06f) % (w * 1.3f) - w * 0.15f
                val by = h * ((if (far) 0.27f else 0.37f) + i % 3 * 0.025f) + sin(time * 1.5f + i) * 6 * d
                val wing = by - s * 0.7f * sin(time * 8 + i * 1.3f)
                path.reset()
                path.moveTo(bx - s, wing)
                path.quadTo(bx - s * 0.4f, by - s * 0.5f, bx, by)
                path.quadTo(bx + s * 0.4f, by - s * 0.5f, bx + s, wing)
                c.drawPath(path, p)
            }
            p.style = Paint.Style.FILL
        }

        // dua lapis pegunungan
        fun ridge(color: Int, vararg pts: Float) {
            path.reset()
            path.moveTo(0f, sea)
            pts.forEachIndexed { i, v -> path.lineTo(w * i / (pts.size - 1), sea - h * v) }
            path.lineTo(w, sea)
            path.close()
            fill(color); c.drawPath(path, p)
        }
        ridge(tone(t, 0xFF1C2250, 0xFF5B2F66, 0xFFA8486F, 0xFF7FA6D6),
            .09f, .17f, .07f, .04f, .01f, 0f, 0f, .02f, .11f, .06f)
        ridge(tone(t, 0xFF11163A, 0xFF3A1F50, 0xFF6C2F5E, 0xFF4E7FA8),
            .03f, .07f, .11f, .02f, 0f, 0f, 0f, 0f, .03f, .06f, .02f)

        // laut dan pantulan cahaya
        shade(LinearGradient(0f, sea, 0f, h,
            tone(t, 0xFF222A5E, 0xFF8E3F6E, 0xFFE9775C, 0xFF6FB7E8),
            tone(t, 0xFF060818, 0xFF1A1238, 0xFF3A1C4A, 0xFF17618F), Shader.TileMode.CLAMP))
        c.drawRect(0f, sea, w, h, p)
        val shine = if (t < 0.28f) 0xFFDDE6FF.toInt() else sun
        val rx = if (t < 0.28f) w * 0.62f else x
        for (i in 0..15) {
            val k = i / 15f
            val yy = sea + 4 * d + (h - sea) * k * 0.9f
            val half = r * (1.1f - k * 0.5f) * (0.65f + 0.35f * sin(time * 2.2f + i * 1.7f))
            val mx = rx + sin(time * 1.3f + i) * 6 * d
            fill(fade(shine, 0.8f * (1 - k)))
            c.drawRoundRect(mx - half, yy, mx + half, yy + 2.5f * d, 2 * d, 2 * d, p)
        }

        // ombak bergerak dan kilau air
        p.strokeWidth = 1.5f * d
        for (j in 0..6) {
            val q = j / 6f
            val base = sea + (h - sea) * (0.08f + 0.85f * q)
            path.reset(); path.moveTo(0f, base)
            var px = 0f
            while (px < w) {
                px += 8 * d
                path.lineTo(px, base + sin(px / (d * (12 + j * 4)) + time * (2.8f - q) + j * 2) * (1.5f + 4 * q) * d)
            }
            p.style = Paint.Style.STROKE
            fill(fade(Color.WHITE, 0.1f + 0.12f * q)); c.drawPath(path, p)
            path.lineTo(px, h); path.lineTo(0f, h); path.close()
            p.style = Paint.Style.FILL
            fill(fade(top, 0.08f)); c.drawPath(path, p)
        }
        for (i in 1..26) {
            val a = sin(time * 3 + i * 2.4f)
            if (a > 0) {
                fill(fade(shine, a))
                c.drawCircle(w * ((i * 0.618f) % 1f), sea + (h - sea) * ((i * 0.367f) % 1f), 1.4f * d, p)
            }
        }

        // pantai dan pohon kelapa
        val dark = tone(t, 0xFF03040D, 0xFF0F0820, 0xFF220F2E, 0xFF12463F)
        path.reset()
        path.moveTo(0f, h * 0.78f)
        path.quadTo(w * 0.22f, h * 0.8f, w * 0.48f, h)
        path.lineTo(0f, h)
        path.close()
        fill(dark); c.drawPath(path, p)
        palm(c, w * 0.09f, h * 0.83f, u * 0.34f, dark, time)
        palm(c, w * 0.19f, h * 0.87f, u * 0.23f, dark, time + 2)
        // daun berguguran
        val leaf = tone(t, 0xFF4A6690, 0xFFE0805A, 0xFFFFB45E, 0xFF8BD17C)
        for (i in 0..11) {
            val k = (time * (0.08f + i % 3 * 0.025f) + i * 0.137f) % 1f
            val lx = w * (0.02f + 0.5f * k + i % 4 * 0.05f) + sin(time * 2 + i) * 14 * d
            val ly = h * (0.48f + 0.52f * k)
            c.save(); c.rotate(sin(time * 3 + i) * 50 + k * 360, lx, ly)
            fill(fade(leaf, 1 - k * k))
            c.drawOval(lx - 6 * d, ly - 2.5f * d, lx + 6 * d, ly + 2.5f * d, p)
            c.restore()
        }
        if (warm()) c.drawColor(0x30FF8A00)

        // teks
        p.setShadowLayer(8 * d, 0f, 2 * d, 0x88000000.toInt())
        fill(Color.WHITE)
        p.typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
        p.textSize = h * 0.18f
        c.drawText("${shown.coerceIn(10f, 100f).roundToInt()}%", 22 * d, h * 0.21f, p)
        p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        p.textSize = 15 * d
        val word = when {
            t < 0.2f -> "Malam tenang"
            t < 0.45f -> "Senja"
            t < 0.75f -> "Matahari terbenam"
            else -> "Siang cerah"
        }
        // tulisan suasana meluncur masuk saat berganti
        if (word != mood) {
            if (mood.isNotEmpty() && motion) moodAt = SystemClock.uptimeMillis()
            mood = word
        }
        val k = ((SystemClock.uptimeMillis() - moodAt) / 400f).coerceIn(0f, 1f)
        fill(fade(Color.WHITE, k))
        c.drawText(word, 24 * d - (1 - k) * 18 * d, h * 0.21f + 24 * d, p)
        p.clearShadowLayer()

        // slider kecerahan bergaya sunset
        val cx = w - 34 * d
        val top1 = 58 * d
        val bot = h - 58 * d
        val ky = bot - 19 * d - t * (h - 154 * d)
        fill(0x44000000); c.drawRoundRect(cx - 17 * d, top1, cx + 17 * d, bot, 17 * d, 17 * d, p)
        shade(LinearGradient(0f, bot, 0f, top1,
            intArrayOf(0xFF5B4BB7.toInt(), 0xFFFF6F7D.toInt(), 0xFFFFB45E.toInt(), 0xFFFFE9A3.toInt()),
            floatArrayOf(0f, 0.35f, 0.65f, 1f), Shader.TileMode.CLAMP))
        c.drawRoundRect(cx - 17 * d, ky - 17 * d, cx + 17 * d, bot, 17 * d, 17 * d, p)
        // gelembung dan kilau naik di dalam slider
        if (motion) {
            c.save()
            path.reset()
            path.addRoundRect(cx - 17 * d, ky - 17 * d, cx + 17 * d, bot, 17 * d, 17 * d, Path.Direction.CW)
            c.clipPath(path)
            val span = bot - ky + 17 * d
            val gy = bot + 24 * d - (time * 0.6f % 1f) * (span + 48 * d)
            shade(LinearGradient(0f, gy - 20 * d, 0f, gy + 20 * d,
                intArrayOf(0x00FFFFFF, 0x77FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP))
            c.drawRect(cx - 17 * d, gy - 20 * d, cx + 17 * d, gy + 20 * d, p)
            for (i in 0..6) {
                val k = (time * (0.3f + i % 3 * 0.08f) + i * 0.143f) % 1f
                fill(fade(Color.WHITE, 0.6f * (1 - k)))
                c.drawCircle(cx + sin(time * 2 + i * 2) * 9 * d, bot - k * span, (1.5f + i % 3) * d, p)
            }
            c.restore()
        }
        // bulatan mengembang saat disentuh
        fill(fade(Color.WHITE, 0.22f * grow)); c.drawCircle(cx, ky, 19 * d * (1 + 1.2f * grow), p)
        c.save()
        c.scale(1 + 0.35f * grow, 1 + 0.35f * grow, cx, ky)
        shade(RadialGradient(cx, ky, 34 * d, 0x99FFDC96.toInt(), 0x00FFDC96, Shader.TileMode.CLAMP))
        c.drawCircle(cx, ky, 34 * d, p)
        fill(0xFFFFF4D6.toInt()); c.drawCircle(cx, ky, 19 * d, p)
        if (t >= 0.28f) {
            fill(0xFFFF8A3D.toInt()); c.drawCircle(cx, ky, 6 * d, p)
            p.strokeWidth = 2 * d
            repeat(8) {
                val a = it * 0.785f + time
                c.drawLine(cx + cos(a) * 9 * d, ky + sin(a) * 9 * d,
                    cx + cos(a) * 12.5f * d, ky + sin(a) * 12.5f * d, p)
            }
        } else {
            fill(0xFF4A3C8C.toInt()); c.drawCircle(cx, ky, 9 * d, p)
            fill(0xFFFFF4D6.toInt()); c.drawCircle(cx + 5 * d, ky - 4 * d, 8 * d, p)
        }
        c.restore()
        p.strokeWidth = 2.5f * d
        for ((by, plus) in listOf(30 * d to true, h - 30 * d to false)) {
            val hit = onBar && !onTrack && (fingerY < h / 2) == plus
            fill(0x4D000000); c.drawCircle(cx, by, 18 * d * (if (hit) 1 + 0.3f * grow else 1f), p)
            fill(Color.WHITE); c.drawLine(cx - 6 * d, by, cx + 6 * d, by, p)
            if (plus) c.drawLine(cx, by - 6 * d, cx, by + 6 * d, p)
        }
        // riak sentuhan dan gelembung persen
        if (grow > 0.02f) {
            val age = ((SystemClock.uptimeMillis() - downAt) / 500f).coerceIn(0f, 1f)
            val ox = if (onBar) cx else fingerX
            val oy = if (onTrack) ky else fingerY
            if (!onBar) {
                fill(fade(Color.WHITE, 0.25f * grow)); c.drawCircle(ox, oy, 32 * d * grow, p)
                fill(fade(Color.WHITE, 0.8f * grow)); c.drawCircle(ox, oy, 10 * d * grow, p)
            }
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2 * d
            fill(fade(Color.WHITE, 1 - age)); c.drawCircle(ox, oy, (20 + 44 * age) * d, p)
            p.style = Paint.Style.FILL
            if (!onBar || onTrack) {
                val bx = if (onBar) cx - 66 * d else ox
                val by = if (onBar) ky else (oy - 62 * d).coerceAtLeast(30 * d)
                fill(fade(0xFFFFF4D6.toInt(), grow)); c.drawCircle(bx, by, 26 * d * grow, p)
                fill(fade(0xFF3A1C4A.toInt(), grow))
                p.typeface = Typeface.DEFAULT_BOLD
                p.textSize = 15 * d * grow
                p.textAlign = Paint.Align.CENTER
                c.drawText("$lv%", bx, by + 5 * d * grow, p)
                p.textAlign = Paint.Align.LEFT
            }
        }
        c.restore()

        removeCallbacks(tick)
        if (motion) postDelayed(tick, if (touching || grow > 0.02f || abs(lv - shown) > 0.3f) 16L else 33L)
    }

    private fun palm(c: Canvas, x: Float, y: Float, s: Float, color: Int, time: Float) {
        val tx = x + s * 0.18f + sin(time * 1.1f) * s * 0.05f
        val ty = y - s
        fill(color)
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = s * 0.06f
        path.reset(); path.moveTo(x, y); path.quadTo(x, y - s * 0.55f, tx, ty)
        c.drawPath(path, p)
        p.style = Paint.Style.FILL
        listOf(-.48f to .04f, -.34f to -.2f, .02f to -.3f, .36f to -.18f, .46f to .1f, -.28f to .24f)
            .forEachIndexed { k, (dx, dy) ->
                val wind = sin(time * 2.3f + k * 1.4f) * s * 0.06f
                val ex = tx + dx * s + wind * 0.5f
                val ey = ty + dy * s + wind
                path.reset()
                path.moveTo(tx, ty)
                path.quadTo((tx + ex) / 2, ey - s * 0.2f, ex, ey)
                path.quadTo((tx + ex) / 2, ey - s * 0.07f, tx, ty)
                c.drawPath(path, p)
            }
    }

    private fun pick(v: Int) {
        val n = v.coerceIn(10, 100)
        if (n != level()) change(n)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val down = e.action == MotionEvent.ACTION_DOWN
        val move = e.action == MotionEvent.ACTION_MOVE
        fingerX = e.x; fingerY = e.y
        if (down) { touching = true; downAt = SystemClock.uptimeMillis() }
        if (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL) touching = false
        if (down) {
            startY = e.y; startLevel = level()
            onBar = e.x > width - 68 * d
            onTrack = onBar && e.y > 54 * d && e.y < height - 54 * d
            if (onBar && !onTrack) pick(startLevel + (if (e.y < height / 2) 5 else -5))
        }
        if (onTrack && (down || move))
            pick(10 + ((height - 77 * d - e.y) / (height - 154 * d) * 90).roundToInt())
        else if (!onBar && move) pick(startLevel + ((startY - e.y) / height * 120).roundToInt())
        invalidate()
        return true
    }
}
