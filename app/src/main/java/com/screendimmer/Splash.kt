package com.screendimmer

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import kotlin.math.sin

// Layar pembuka: matahari terbit, judul muncul per huruf, lalu memudar.
class Splash(c: Context, private val done: () -> Unit) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density
    private var t = 0f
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
        super.onDetachedFromWindow()
    }

    private fun leave() {
        animate().alpha(0f).scaleX(1.06f).scaleY(1.06f).setDuration(350).withEndAction {
            (parent as? ViewGroup)?.removeView(this)
        }.start()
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
        val r = h * 0.13f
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
        p.textSize = h * 0.09f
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
    }
}
