package com.screendimmer

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private val bg = 0xFF12161D.toInt()
    private val card = 0xFF1E2530.toInt()
    private val ink = 0xFFEEF1F5.toInt()
    private val muted = 0xFF8D97A8.toInt()
    private val amber = 0xFFF5B544.toInt()

    private var level = 65
    private var warm = false
    private var timer = 0
    private var plain = false
    private val timers = intArrayOf(0, 15, 30, 60)
    private val prefs by lazy { getSharedPreferences("s", MODE_PRIVATE) }

    private lateinit var preview: LinearLayout
    private lateinit var percent: TextView
    private lateinit var status: TextView
    private lateinit var seek: SeekBar
    private lateinit var warmBtn: TextView
    private lateinit var timerBtn: TextView
    private lateinit var powerBtn: TextView
    private val presets = mutableListOf<Pair<TextView, Int>>()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        level = prefs.getInt("level", 65)
        warm = prefs.getBoolean("warm", false)
        timer = prefs.getInt("timer", 0)
        build()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun shape(color: Int, radius: Int = 16) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }

    private fun press(color: Int) =
        RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), shape(color), null)

    private fun text(s: String, size: Float, color: Int = ink) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); gravity = Gravity.CENTER
    }

    private fun button(s: String, tap: () -> Unit) = text(s, 15f).apply {
        background = press(card)
        setOnClickListener { tap() }
    }

    private fun row(views: List<View>) = LinearLayout(this).apply {
        views.forEachIndexed { i, v ->
            addView(v, LinearLayout.LayoutParams(0, -1, 1f).apply { if (i > 0) leftMargin = dp(10) })
        }
    }

    private fun build() {
        // kiri: pratinjau kecerahan
        percent = text("", 72f).apply { typeface = Typeface.create("sans-serif-light", Typeface.NORMAL) }
        status = text("", 13f).apply {
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        preview = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            addView(percent)
            addView(status)
        }

        // kanan: kontrol
        seek = SeekBar(this).apply {
            min = 10; max = 100; progress = level
            progressTintList = ColorStateList.valueOf(amber)
            thumbTintList = ColorStateList.valueOf(amber)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                    if (user) { level = p; apply() }
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }

        presets.clear()
        for ((name, v) in listOf("Malam" to 25, "Baca" to 50, "Terang" to 100)) {
            presets.add(button(name) { level = v; seek.progress = v; apply() } to v)
        }
        warmBtn = button("") { warm = !warm; apply() }
        timerBtn = button("") { timer = (timer + 1) % timers.size; apply() }
        powerBtn = button("") { plain = false; power() }.apply {
            textSize = 18f; typeface = Typeface.DEFAULT_BOLD
            setOnLongClickListener { plain = true; power(); true }
        }

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
            fun add(v: View, h: Int) = addView(v, LinearLayout.LayoutParams(-1, dp(h)).apply { topMargin = dp(12) })
            add(seek, 48)
            add(row(presets.map { it.first }), 48)
            add(row(listOf(warmBtn, timerBtn)), 48)
            add(powerBtn, 56)
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(controls) }

        setContentView(LinearLayout(this).apply {
            setBackgroundColor(bg)
            setPadding(dp(20), dp(16), dp(20), dp(16))
            addView(preview, LinearLayout.LayoutParams(0, -1, 2f))
            addView(scroll, LinearLayout.LayoutParams(0, -1, 3f).apply { leftMargin = dp(20) })
        })
        refresh()
    }

    private fun mix(a: Int, b: Int, t: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt())

    private fun refresh() {
        if (!::powerBtn.isInitialized) return

        var screen = mix(0xFF07090C.toInt(), 0xFFE8EEF6.toInt(), level / 100f)
        if (warm) screen = mix(screen, 0xFFFF8C00.toInt(), 0.18f)
        val onScreen = if (level > 55) bg else ink
        preview.background = shape(screen, 24)
        percent.text = "$level%"
        percent.setTextColor(onScreen)
        status.text = if (DimAccess.instance != null) "Layar penuh aktif" else "Aktifkan layar penuh"
        status.setTextColor(onScreen)

        for ((v, value) in presets) {
            val on = level == value
            v.background = press(if (on) amber else card)
            v.setTextColor(if (on) bg else ink)
        }
        warmBtn.text = if (warm) "Filter hangat: nyala" else "Filter hangat: mati"
        warmBtn.setTextColor(if (warm) amber else muted)
        timerBtn.text = if (timer == 0) "Timer: mati" else "Timer: ${timers[timer]} menit"
        timerBtn.setTextColor(if (timer == 0) muted else amber)

        powerBtn.text = if (DimService.running) "Matikan" else "Nyalakan"
        powerBtn.background = press(if (DimService.running) card else amber)
        powerBtn.setTextColor(if (DimService.running) ink else bg)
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
}
