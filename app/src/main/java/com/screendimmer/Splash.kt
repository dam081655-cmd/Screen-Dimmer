package com.screendimmer

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import kotlin.math.hypot
import kotlin.math.sin

// Layar pembuka: matahari terbit, judul muncul per huruf, lalu terbuka melingkar ke menu.
class Splash(c: Context, private val done: () -> Unit) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density
    private var t = 0f
    private var open = 0f // 0 = tertutup, 1 = menu terlihat penuh
    private val path = Path()
    private val reveal = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 800
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener { open = it.animatedValue as Float; invalidate() }
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                (parent as? ViewGroup)?.removeView(this@Splash)
            }
        })
    }
    private val run = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1600
        interpolator = LinearInterpolator()
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) = leave()
        })
    }

    init { isClickable = true }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); run.start() }

    override fun onDetachedFromWindow() {
        run.removeAllListeners()
        run.cancel()
        reveal.removeAllListeners()
        reveal.cancel()
        super.onDetachedFromWindow()
    }

    private fun leave() {
        reveal.start()
        done()
    }

    private fun ease(x: Float): Float {
        val r = 1 - x.coerceIn(0f, 1f)
        return 1 - r * r * r
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2
        val sea = h * 0.46f
        val r = minOf(h, w) * 0.13f // layar tegak: ukur dari lebar
        // lingkaran dari matahari membesar, menu muncul di dalamnya
        val oy = sea - r * 0.35f
        val hole = hypot(cx, maxOf(oy, h - oy)) * open
        c.save()
        if (open > 0f) {
            path.reset()
            path.addCircle(cx, oy, hole, Path.Direction.CW)
            c.clipOutPath(path)
        }
        p.shader = LinearGradient(0f, 0f, w, h, 0xFF150E26.toInt(), 0xFF4A1F4E.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        p.shader = null

        val sunY = sea + r * (1 - 1.35f * ease(t * 1.6f))
        c.save()
        c.clipRect(0f, 0f, w, sea)
        p.color = 0x22FFC15E
        c.drawCircle(cx, sunY, r * (1.6f + 0.12f * sin(t * 12)), p)
        p.color = 0xFFFFC15E.toInt()
        c.drawCircle(cx, sunY, r, p)
        c.restore()

        p.color = 0xFFFF7A7A.toInt()
        for (i in 0..2) {
            val half = r * (2.6f - i * 0.8f) * ease(t * 2 - i * 0.2f)
            val y = sea + i * 9 * d
            c.drawRoundRect(cx - half, y, cx + half, y + 3 * d, 2 * d, 2 * d, p)
        }

        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = minOf(h, w) * 0.09f
        val name = "Screen Dimmer"
        var x = cx - p.measureText(name) / 2
        name.forEachIndexed { i, ch ->
            val k = ease((t - 0.15f - i * 0.03f) * 4)
            p.color = Color.argb((255 * k).toInt(), 255, 244, 236)
            c.drawText(ch.toString(), x, h * 0.68f + (1 - k) * 20 * d, p)
            x += p.measureText(ch.toString())
        }

        val half = 90 * d
        val y = h * 0.77f
        p.color = 0x33FFFFFF
        c.drawRoundRect(cx - half, y, cx + half, y + 6 * d, 3 * d, 3 * d, p)
        p.color = 0xFFFFC15E.toInt()
        c.drawRoundRect(cx - half, y, cx - half + 2 * half * t, y + 6 * d, 3 * d, 3 * d, p)
        p.typeface = Typeface.DEFAULT
        p.textSize = 12 * d
        p.textAlign = Paint.Align.CENTER
        p.color = 0xFFB3A3C2.toInt()
        c.drawText("Memuat ${(t * 100).toInt()}%", cx, y + 26 * d, p)
        p.textAlign = Paint.Align.LEFT
        c.restore()

        // tepi bercahaya di lingkaran
        if (open > 0f) {
            val fade = 1 - open
            p.style = Paint.Style.STROKE
            for ((width, alpha, color) in listOf(Triple(34f, 60, 0xFF7A7A), Triple(16f, 130, 0xFFC15E), Triple(5f, 255, 0xFFF4D6))) {
                p.strokeWidth = width * d
                p.color = ((alpha * fade).toInt() shl 24) or color
                c.drawCircle(cx, oy, hole, p)
            }
            p.style = Paint.Style.FILL
        }
    }
}
