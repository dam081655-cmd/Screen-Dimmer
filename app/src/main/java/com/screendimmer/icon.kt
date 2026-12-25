package com.screendimmer

import android.graphics.*
import android.graphics.drawable.Drawable

// Ikon digambar sendiri di kanvas 24x24, tanpa emoji dan tanpa file gambar.
class Icon(private val kind: String, private val color: Int, size: Int) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    init { setBounds(0, 0, size, size) }

    override fun getIntrinsicWidth() = bounds.width()
    override fun getIntrinsicHeight() = bounds.height()

    override fun draw(c: Canvas) {
        p.color = color
        p.strokeWidth = 2f
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        c.save()
        c.translate(bounds.left.toFloat(), bounds.top.toFloat())
        c.scale(bounds.width() / 24f, bounds.height() / 24f)
        fun line() { p.style = Paint.Style.STROKE }
        fun fill() { p.style = Paint.Style.FILL }
        when (kind) {
            "moon" -> {
                fill()
                val moon = Path().apply { addCircle(11f, 13f, 9f, Path.Direction.CW) }
                val cut = Path().apply { addCircle(17f, 8f, 8f, Path.Direction.CW) }
                moon.op(cut, Path.Op.DIFFERENCE)
                c.drawPath(moon, p)
            }
            "sun" -> {
                fill(); c.drawCircle(12f, 12f, 5f, p)
                line()
                repeat(8) { c.drawLine(12f, 2f, 12f, 4f, p); c.rotate(45f, 12f, 12f) }
            }
            "sunset" -> {
                fill(); c.drawArc(RectF(6f, 9f, 18f, 21f), 180f, 180f, true, p)
                line()
                c.drawLine(2f, 15f, 22f, 15f, p); c.drawLine(6f, 20f, 18f, 20f, p)
                c.drawLine(12f, 3f, 12f, 5f, p); c.drawLine(4f, 7f, 6f, 9f, p); c.drawLine(20f, 7f, 18f, 9f, p)
            }
            "book" -> {
                line()
                c.drawPath(Path().apply {
                    moveTo(12f, 6f); quadTo(8f, 3f, 3f, 5f); lineTo(3f, 19f); quadTo(8f, 17f, 12f, 20f)
                    quadTo(16f, 17f, 21f, 19f); lineTo(21f, 5f); quadTo(16f, 3f, 12f, 6f); lineTo(12f, 20f)
                }, p)
            }
            "flame" -> {
                fill()
                c.drawPath(Path().apply {
                    moveTo(12f, 2f); cubicTo(13f, 8f, 20f, 9f, 19f, 15f); cubicTo(18f, 24f, 6f, 24f, 5f, 15f)
                    cubicTo(5f, 11f, 8f, 10f, 8f, 7f); cubicTo(11f, 9f, 12f, 6f, 12f, 2f)
                }, p)
            }
            "clock" -> {
                line(); c.drawCircle(12f, 12f, 9f, p)
                c.drawLine(12f, 7f, 12f, 12f, p); c.drawLine(12f, 12f, 16f, 14f, p)
            }
            "power" -> {
                line()
                c.drawArc(RectF(4f, 4f, 20f, 21f), -50f, 280f, false, p)
                c.drawLine(12f, 2f, 12f, 11f, p)
            }
            "camera" -> {
                line()
                c.drawRoundRect(RectF(3f, 7f, 21f, 20f), 3f, 3f, p)
                c.drawPath(Path().apply { moveTo(8f, 7f); lineTo(10f, 4f); lineTo(14f, 4f); lineTo(16f, 7f) }, p)
                c.drawCircle(12f, 13.5f, 3.5f, p)
            }
            "dot" -> { fill(); c.drawCircle(12f, 12f, 6f, p) }
        }
        c.restore()
    }

    override fun setAlpha(a: Int) { p.alpha = a }
    override fun setColorFilter(f: ColorFilter?) { p.colorFilter = f }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
