package com.screendimmer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ImageSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.*

class MainActivity : Activity() {
    private val bg = 0xFF0D101C.toInt()
    private val card = 0xFF1A1F33.toInt()
    private val ink = 0xFFF2F4FA.toInt()
    private val muted = 0xFF8C94AD.toInt()
    private val amber = 0xFFFFC15E.toInt()

    private var level = 65
    private var warm = false
    private var timer = 0
    private var plain = false
    private val timers = intArrayOf(0, 15, 30, 60)
    private val prefs by lazy { getSharedPreferences("s", MODE_PRIVATE) }

    private lateinit var sky: Sky
    private lateinit var status: TextView
    private lateinit var warmBtn: TextView
    private lateinit var timerBtn: TextView
    private lateinit var powerBtn: TextView
    private val presets = mutableListOf<Triple<TextView, String, Int>>()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        level = prefs.getInt("level", 65)
        warm = prefs.getBoolean("warm", false)
        timer = prefs.getInt("timer", 0)
        if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        build()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun shape(color: Int, radius: Int = 18) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }

    private fun press(color: Int, radius: Int = 18) =
        RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), shape(color, radius), null)

    private fun text(s: String, size: Float) = TextView(this).apply {
        text = s; textSize = size; setTextColor(ink); gravity = Gravity.CENTER
    }

    private fun tile(s: String, tap: () -> Unit) = text(s, 14f).apply {
        compoundDrawablePadding = dp(6)
        setOnClickListener { tap() }
    }

    private fun row(views: List<View>) = LinearLayout(this).apply {
        views.forEachIndexed { i, v ->
            addView(v, LinearLayout.LayoutParams(0, -1, 1f).apply { if (i > 0) leftMargin = dp(10) })
        }
    }

    private fun build() {
        sky = Sky(this)
        status = text("", 12f).apply {
            setPadding(dp(14), dp(7), dp(14), dp(7))
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(text("Screen Dimmer", 21f).apply {
                typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.START
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(status)
        }

        presets.clear()
        for ((icon, name, v) in listOf(Triple("moon", "Malam", 25), Triple("book", "Baca", 50), Triple("sun", "Terang", 100))) {
            val b = tile(name) { level = v; apply() }
            b.setPadding(0, dp(12), 0, dp(10))
            presets.add(Triple(b, icon, v))
        }
        warmBtn = tile("") { warm = !warm; apply() }
        timerBtn = tile("") { timer = (timer + 1) % timers.size; apply() }
        for (b in listOf(warmBtn, timerBtn)) b.setPadding(dp(16), 0, dp(8), 0)
        powerBtn = tile("") { plain = false; power() }.apply {
            textSize = 18f; typeface = Typeface.DEFAULT_BOLD
            setOnLongClickListener { plain = true; power(); true }
        }

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
            fun add(v: View, h: Int) = addView(v, LinearLayout.LayoutParams(-1, h).apply { topMargin = dp(12) })
            add(header, -2)
            add(row(presets.map { it.first }), dp(78))
            add(row(listOf(warmBtn, timerBtn)), dp(64))
            add(powerBtn, dp(60))
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(controls) }

        setContentView(LinearLayout(this).apply {
            setBackgroundColor(bg)
            setPadding(dp(16), dp(16), dp(32), dp(16))
            addView(sky, LinearLayout.LayoutParams(0, -1, 1f))
            addView(scroll, LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = dp(24) })
        })
        refresh()
    }

    private fun toggle(v: TextView, icon: String, name: String, value: String, on: Boolean) {
        v.text = "$name\n$value"
        v.background = press(if (on) 0xFF3A2F22.toInt() else card)
        v.setCompoundDrawables(Icon(icon, if (on) amber else muted, dp(24)), null, null, null)
    }

    private fun refresh() {
        if (!::powerBtn.isInitialized) return
        sky.invalidate()

        val full = DimAccess.instance != null
        val tone = if (full) 0xFF5EE0A0.toInt() else amber
        status.text = if (full) "Layar penuh aktif" else "Aktifkan layar penuh"
        status.setTextColor(tone)
        status.background = shape((tone and 0x00FFFFFF) or 0x22000000, 20)

        for ((b, icon, v) in presets) {
            val on = level == v
            b.background = press(if (on) amber else card)
            b.setTextColor(if (on) bg else ink)
            b.setCompoundDrawables(null, Icon(icon, if (on) bg else amber, dp(24)), null, null)
        }
        toggle(warmBtn, "flame", "Filter hangat", if (warm) "Nyala" else "Mati", warm)
        toggle(timerBtn, "clock", "Timer", if (timer == 0) "Mati" else "${timers[timer]} menit", timer != 0)

        val on = DimService.running
        val fg = if (on) ink else bg
        val label = SpannableString(if (on) "   Matikan" else "   Nyalakan")
        label.setSpan(ImageSpan(Icon("power", fg, dp(22)), ImageSpan.ALIGN_BOTTOM), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        powerBtn.text = label
        powerBtn.setTextColor(fg)
        powerBtn.background = press(if (on) 0xFFB8434E.toInt() else amber, 30)
    }

    private fun save() = prefs.edit().putInt("level", level)
        .putBoolean("warm", warm).putInt("timer", timer).apply()

    private fun service() = Intent(this, DimService::class.java)
        .putExtra("level", level).putExtra("warm", warm).putExtra("minutes", timers[timer])

    private fun apply() {
        save(); refresh()
        if (DimService.running) startForegroundService(service())
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun power() {
        if (DimService.running) {
            stopService(service()); DimService.running = false
        } else if (DimAccess.instance == null && !plain) {
            toast("Aktifkan 'Screen Dimmer layar penuh'. Tahan tombol untuk mode biasa")
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } else if (DimAccess.instance == null && !Settings.canDrawOverlays(this)) {
            toast("Izinkan, lalu tahan tombol Nyalakan lagi")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } else {
            DimService.running = true
            startForegroundService(service())
            if (Build.VERSION.SDK_INT >= 33)
                requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        }
        refresh()
    }

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(focus: Boolean) {
        super.onWindowFocusChanged(focus)
        if (focus) window.decorView.systemUiVisibility = 5894 // sembunyikan status dan navigasi
    }

    override fun onResume() {
        super.onResume(); refresh()
        if (DimService.running) startForegroundService(service().putExtra("keep", true))
    }

    private fun mix(a: Long, b: Long, t: Float): Int {
        val x = a.toInt()
        val y = b.toInt()
        fun ch(s: Int) = (((x shr s) and 255) + (((y shr s) and 255) - ((x shr s) and 255)) * t).toInt()
        return Color.rgb(ch(16), ch(8), ch(0))
    }

    private fun blend(night: Long, dusk: Long, day: Long, t: Float) =
        if (t < 0.5f) mix(night, dusk, t * 2) else mix(dusk, day, t * 2 - 1)

    // langit: geser naik untuk terang, turun untuk gelap
    inner class Sky(c: Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var startY = 0f
        private var startLevel = 0

        override fun onDraw(c: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val t = (level - 10) / 90f
            val round = dp(28).toFloat()
            c.save()
            c.clipPath(Path().apply { addRoundRect(0f, 0f, w, h, round, round, Path.Direction.CW) })

            p.shader = LinearGradient(0f, 0f, 0f, h,
                blend(0xFF080B1E, 0xFF3B3F8C, 0xFF2F7CF6, t),
                blend(0xFF232A63, 0xFFF28C62, 0xFFBFE4FF, t), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p)
            p.shader = null

            // bintang memudar saat makin terang
            p.color = Color.argb(((1 - t * 2).coerceIn(0f, 1f) * 220).toInt(), 255, 255, 255)
            for (i in 1..28) c.drawCircle(w * ((i * 0.618f) % 1f), h * 0.65f * ((i * 0.367f) % 1f),
                dp(1) * (if (i % 5 == 0) 1.8f else 1f), p)

            // matahari, berubah jadi bulan saat gelap
            val x = w * 0.68f
            val y = h * (0.66f - 0.44f * t)
            val r = minOf(w, h) * 0.11f
            if (level < 35) {
                val moon = Path().apply { addCircle(x, y, r, Path.Direction.CW) }
                moon.op(Path().apply { addCircle(x + r * 0.55f, y - r * 0.4f, r * 0.9f, Path.Direction.CW) },
                    Path.Op.DIFFERENCE)
                p.color = 0xFFF4F1D0.toInt()
                c.drawPath(moon, p)
            } else {
                p.color = mix(0xFFFFA040, 0xFFFFF3B0, t)
                p.alpha = 60; c.drawCircle(x, y, r * 1.6f, p)
                p.alpha = 255; c.drawCircle(x, y, r, p)
            }

            fun hill(base: Float, peak: Float, color: Int) {
                p.color = color
                c.drawPath(Path().apply {
                    moveTo(0f, h * base); quadTo(w * peak, h * (base - 0.22f), w, h * base)
                    lineTo(w, h); lineTo(0f, h); close()
                }, p)
            }
            hill(0.82f, 0.25f, mix(0xFF141939, 0xFF3D8C6E, t))
            hill(0.91f, 0.75f, mix(0xFF0A0D24, 0xFF286650, t))
            if (warm) c.drawColor(0x30FF8A00)

            p.color = Color.WHITE
            p.setShadowLayer(dp(6).toFloat(), 0f, dp(2).toFloat(), 0x66000000)
            p.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            p.textSize = h * 0.17f
            c.drawText("$level%", dp(24).toFloat(), h * 0.21f, p)
            p.typeface = Typeface.DEFAULT
            p.textSize = dp(13).toFloat()
            c.drawText("Geser naik atau turun", dp(24).toFloat(), h - dp(18), p)
            p.clearShadowLayer()
            c.restore()
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (e.action == MotionEvent.ACTION_DOWN) { startY = e.y; startLevel = level }
            if (e.action == MotionEvent.ACTION_MOVE) {
                val next = (startLevel + (startY - e.y) / height * 120).toInt().coerceIn(10, 100)
                if (next != level) { level = next; apply() }
            }
            return true
        }
    }
}
