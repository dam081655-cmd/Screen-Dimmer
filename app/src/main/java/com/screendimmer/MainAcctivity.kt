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
    private val bg = 0xFF150E26.toInt()
    private val card = 0xFF2A1D42.toInt()
    private val ink = 0xFFFFF4EC.toInt()
    private val muted = 0xFFB3A3C2.toInt()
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
        setColor(color); cornerRadius = dp(radius).toFloat(); setStroke(dp(1), 0x1FFFFFFF)
    }

    private fun press(color: Int, radius: Int = 18) =
        RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), shape(color, radius), null)

    private fun glow(radius: Int, vararg colors: Long) = RippleDrawable(
        ColorStateList.valueOf(0x40FFFFFF),
        GradientDrawable(GradientDrawable.Orientation.TL_BR, IntArray(colors.size) { colors[it].toInt() })
            .apply { cornerRadius = dp(radius).toFloat() }, null)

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
        sky = Sky(this, { level }, { warm }) { level = it; apply() }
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
        for ((icon, name, v) in listOf(Triple("moon", "Malam", 25), Triple("sunset", "Senja", 40), Triple("book", "Baca", 60), Triple("sun", "Terang", 100))) {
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
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(bg, 0xFF32183F.toInt()))
            setPadding(dp(16), dp(16), dp(32), dp(16))
            addView(sky, LinearLayout.LayoutParams(0, -1, 1f))
            addView(scroll, LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = dp(24) })
        })
        refresh()
    }

    private fun toggle(v: TextView, icon: String, name: String, value: String, on: Boolean) {
        v.text = "$name\n$value"
        v.background = press(if (on) 0xFF5A3148.toInt() else card)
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
            b.background = if (on) glow(18, 0xFFFFD07A, 0xFFFF7A7A) else press(card)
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
        powerBtn.background = if (on) glow(30, 0xFF7A2E62, 0xFFC9485B) else glow(30, 0xFFFFD07A, 0xFFFF6F7D)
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

    private fun sync() {
        level = prefs.getInt("level", 65)
        refresh()
    }

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(focus: Boolean) {
        super.onWindowFocusChanged(focus)
        if (focus) {
            window.decorView.systemUiVisibility = 5894 // sembunyikan status dan navigasi
            sync() // level bisa berubah dari notifikasi
        }
    }

    override fun onResume() {
        super.onResume(); sync()
        if (DimService.running) startForegroundService(service().putExtra("keep", true))
    }
}
