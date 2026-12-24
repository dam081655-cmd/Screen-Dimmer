package com.screendimmer

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.drawable.RippleDrawable
import android.view.animation.OvershootInterpolator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.*
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ImageSpan
import android.provider.Settings
import android.view.*
import android.widget.*

class MainActivity : Activity() {
    private val orange = 0xFFFFB347.toInt()
    private var level = 65
    private var warm = false
    private var dark = true
    private var timer = 0
    private var step = 0
    private val timers = intArrayOf(0, 15, 30, 60)
    private val tips = arrayOf(
        "Geser slider: kiri redup, kanan terang. Coba sekarang.",
        "Ketuk salah satu preset.",
        "Coba Filter hangat, enak buat malam.",
        "Ketuk Nyalakan buat mengaktifkan.")

    private val fg get() = if (dark) Color.WHITE else 0xFF171444.toInt()
    private val card get() = if (dark) 0xFF1D1950.toInt() else Color.WHITE
    private val prefs by lazy { getSharedPreferences("s", Context.MODE_PRIVATE) }

    private lateinit var ring: Ring
    private lateinit var status: TextView
    private lateinit var seek: SeekBar
    private lateinit var warmBtn: TextView
    private lateinit var timerBtn: TextView
    private lateinit var powerBtn: TextView
    private lateinit var tipView: TextView
    private lateinit var banner: TextView
    private lateinit var targets: List<View>
    private val presets = mutableListOf<Pair<TextView, Int>>()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        level = prefs.getInt("level", 65)
        warm = prefs.getBoolean("warm", false)
        dark = prefs.getBoolean("dark", true)
        timer = prefs.getInt("timer", 0)
        step = prefs.getInt("step", 0)
        splash()
        Handler(Looper.getMainLooper()).postDelayed({ build() }, 1500)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun shape(color: Int, radius: Int = 18) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }

    private fun pill(color: Int, radius: Int = 18) = RippleDrawable(
        ColorStateList.valueOf(0x55FFB347), shape(color, radius).apply { setStroke(dp(1), 0x33FFFFFF) }, null)

    private fun text(s: String, size: Float, color: Int = fg) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); gravity = Gravity.CENTER
    }

    private fun button(s: String, tap: () -> Unit) = text(s, 15f).apply {
        background = pill(card)
        setOnClickListener {
            animate().scaleX(.95f).scaleY(.95f).setDuration(80).withEndAction {
                animate().scaleX(1f).scaleY(1f).duration = 80
            }
            tap()
        }
    }

    private fun backdrop() = GradientDrawable(GradientDrawable.Orientation.TL_BR,
        if (dark) intArrayOf(0xFF2B1F66.toInt(), 0xFF0B1030.toInt())
        else intArrayOf(0xFFF7F6FF.toInt(), 0xFFE6E2FA.toInt()))

    private fun splash() {
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(28).toFloat())
            }
        }
        val fill = View(this).apply { background = shape(orange, 4) }
        val track = FrameLayout(this).apply { background = shape(card, 4); addView(fill, -1, -1) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = backdrop()
            addView(logo, dp(112), dp(112))
            addView(text("Screen Dimmer", 28f).apply { typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(16), 0, 0) })
            addView(text("Nyaman di mata, siang dan malam", 13f, 0xFF9C98C8.toInt()).apply { setPadding(0, dp(4), 0, dp(20)) })
            addView(track, dp(220), dp(6))
        }
        setContentView(box)
        logo.scaleX = .5f; logo.scaleY = .5f; logo.alpha = 0f
        logo.animate().scaleX(1f).scaleY(1f).alpha(1f).duration = 600
        fill.pivotX = 0f; fill.scaleX = 0f
        fill.animate().scaleX(1f).duration = 1400
    }

    private fun build() {
        presets.clear()
        val moving = backdrop()
        val root = FrameLayout(this).apply { background = moving }
        glow?.cancel()
        val from = if (dark) 0xFF2B1F66.toInt() else 0xFFF7F6FF.toInt()
        val to = if (dark) 0xFF4A2468.toInt() else 0xFFFFEFD8.toInt()
        val end = if (dark) 0xFF0B1030.toInt() else 0xFFE6E2FA.toInt()
        glow = ValueAnimator.ofObject(ArgbEvaluator(), from, to).apply {
            duration = 5000; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE
            addUpdateListener { moving.colors = intArrayOf(it.animatedValue as Int, end) }
            start()
        }
        fun column() = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(16))
        }
        val left = column()
        var col = column()
        fun add(v: View, h: Int) = col.addView(v, LinearLayout.LayoutParams(-1, dp(h)).apply { topMargin = dp(8) })

        val head = LinearLayout(this)
        head.addView(text("Screen Dimmer", 22f).apply {
            gravity = Gravity.CENTER_VERTICAL; typeface = Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(0, -1, 1f))
        head.addView(button("") {
            dark = !dark; save(); build(); note(if (dark) "Tema gelap aktif" else "Tema terang aktif")
        }.apply { text = label(if (dark) "moon" else "sun", "", orange) }, dp(48), dp(48))
        head.addView(button("?") { step = 0; refresh() },
            LinearLayout.LayoutParams(dp(48), dp(48)).apply { leftMargin = dp(8) })
        add(head, 48)

        ring = Ring(this)
        add(ring, 170)
        status = text("", 13f).apply {
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        add(status, 30)
        // bagian kiri selesai, sisanya masuk kolom kanan
        left.also { l -> while (col.childCount > 0) col.getChildAt(0).let { col.removeView(it); l.addView(it) } }

        seek = SeekBar(this).apply {
            min = 10; max = 100; progress = level; background = shape(card)
            setPadding(dp(24), 0, dp(24), 0)
            progressDrawable.setTint(orange); thumb.setTint(orange)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                    if (user) { level = p; ring.show(p, false); refresh(); apply() }
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) { done(0) }
            })
        }
        add(seek, 48)

        val row = LinearLayout(this)
        for ((icon, name, v) in listOf(Triple("moon", "Malam", 25), Triple("book", "Baca", 50), Triple("sun", "Terang", 100))) {
            val p = button(name) {
                level = v; seek.progress = v; ring.show(v, true)
                done(1); apply(); note("Preset $name dipakai")
            }
            p.text = label(icon, name, orange)
            presets.add(p to v)
            row.addView(p, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        }
        add(row, 48)

        warmBtn = button("") {
            warm = !warm; done(2); apply(); note(if (warm) "Filter hangat nyala" else "Filter hangat mati")
        }
        timerBtn = button("") {
            timer = (timer + 1) % timers.size; refresh(); apply(); note(timerText())
        }
        // filter dan timer sejajar supaya muat di layar landscape
        val extra = LinearLayout(this)
        for (b in listOf(warmBtn, timerBtn)) {
            b.textSize = 13f
            extra.addView(b, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        }
        add(extra, 50)
        powerBtn = button("") { power() }.apply { typeface = Typeface.DEFAULT_BOLD; textSize = 18f }
        powerBtn.setOnLongClickListener { plain = true; power(); true }
        add(powerBtn, 52)

        tipView = text("", 12.5f, 0xFF171444.toInt()).apply {
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener { step = tips.size; refresh(); save() }
        }
        add(tipView, 80)
        targets = listOf(seek, row, warmBtn, powerBtn)

        banner = text("", 14f, 0xFF171444.toInt()).apply {
            background = shape(Color.WHITE); elevation = dp(8).toFloat(); visibility = View.GONE
        }
        val panes = LinearLayout(this)
        for (c in listOf(left, col)) panes.addView(ScrollView(this).apply { addView(c) },
            LinearLayout.LayoutParams(0, -1, 1f))
        root.addView(panes)
        root.addView(banner, FrameLayout.LayoutParams(-1, dp(56)).apply { setMargins(dp(16), dp(12), dp(16), 0) })
        setContentView(root)

        for (i in 0 until col.childCount) col.getChildAt(i).apply {
            alpha = 0f; translationY = dp(24).toFloat()
            animate().alpha(1f).translationY(0f).setStartDelay(i * 60L).duration = 300
        }
        for (i in 0 until left.childCount) left.getChildAt(i).apply {
            alpha = 0f; scaleX = .8f; scaleY = .8f
            animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(i * 90L).setDuration(450)
                .setInterpolator(OvershootInterpolator())
        }
        ring.show(level, true)
        refresh()
    }

    private var glow: ValueAnimator? = null

    override fun onDestroy() { glow?.cancel(); super.onDestroy() }

    private fun label(kind: String, s: String, color: Int): CharSequence {
        val out = SpannableString(if (s.isEmpty()) " " else "   $s")
        out.setSpan(ImageSpan(Icon(kind, color, dp(20)), ImageSpan.ALIGN_BOTTOM), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return out
    }

    private fun timerText() = if (timer == 0) "Timer: Mati" else "Timer: ${timers[timer]} menit"

    private fun refresh() {
        if (!::powerBtn.isInitialized) return
        warmBtn.text = label("flame", "Filter hangat: " + if (warm) "Nyala" else "Mati", if (warm) orange else fg)
        timerBtn.text = label("clock", timerText(), fg)
        val full = DimAccess.instance != null
        status.text = label("dot", if (full) "Layar penuh aktif" else "Layar penuh belum aktif (ketuk)",
            if (full) 0xFF4CD787.toInt() else orange)
        status.setTextColor(if (full) 0xFF4CD787.toInt() else orange)
        powerBtn.text = label("power", if (DimService.running) "Matikan" else "Nyalakan", 0xFF171444.toInt())
        powerBtn.background = pill(orange, 30); powerBtn.setTextColor(0xFF171444.toInt())
        for ((v, value) in presets) {
            v.background = pill(if (level == value) 0xFF5A45C9.toInt() else card)
            v.setTextColor(if (level == value) Color.WHITE else fg)
        }
        // sorot tombol yang sedang diajarkan
        targets.forEachIndexed { i, v ->
            v.foreground = if (i == step) shape(Color.TRANSPARENT, 20).apply { setStroke(dp(3), orange) } else null
        }
        tipView.visibility = if (step < tips.size) View.VISIBLE else View.GONE
        if (step < tips.size) {
            tipView.background = shape(0xFFFFE9C7.toInt())
            tipView.text = "Langkah ${step + 1}/4\n${tips[step]}\n(ketuk kotak ini untuk lewati)"
        }
    }

    private fun done(n: Int) { if (step == n) step++; refresh(); save() }

    private fun note(s: String) {
        banner.text = s; banner.visibility = View.VISIBLE
        banner.translationY = -dp(90).toFloat()
        banner.animate().cancel()
        banner.animate().translationY(0f).setStartDelay(0).setDuration(250).withEndAction {
            banner.animate().translationY(-dp(90).toFloat()).setStartDelay(1800).duration = 250
        }
    }

    private fun save() = prefs.edit().putInt("level", level).putBoolean("warm", warm)
        .putBoolean("dark", dark).putInt("timer", timer).putInt("step", step).apply()

    private fun intent() = Intent(this, DimService::class.java)
        .putExtra("level", level).putExtra("warm", warm).putExtra("minutes", timers[timer])

    private fun apply() { save(); refresh(); if (DimService.running) startForegroundService(intent()) }

    private var plain = false

    private fun askAccess() {
        note("Aktifkan 'Screen Dimmer layar penuh'. Tahan tombol untuk mode biasa")
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun power() {
        if (DimService.running) {
            stopService(intent()); DimService.running = false; refresh(); note("Screen Dimmer dimatikan")
        } else if (DimAccess.instance == null && !plain) {
            askAccess()
        } else if (DimAccess.instance == null && !Settings.canDrawOverlays(this)) {
            note("Izinkan, lalu ketuk Nyalakan lagi")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } else {
            DimService.running = true
            startForegroundService(intent())
            done(3); note("Screen Dimmer aktif")
            if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        }
    }

    override fun onWindowFocusChanged(focus: Boolean) {
        super.onWindowFocusChanged(focus)
        if (focus) window.decorView.systemUiVisibility = 5894 // sembunyikan status dan navigasi
    }

    override fun onResume() {
        super.onResume(); refresh()
        if (DimService.running) startForegroundService(intent().putExtra("keep", true))
    }

    inner class Ring(c: Context) : View(c) {
        private var value = 10f
        private var anim: ValueAnimator? = null
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)

        fun show(to: Int, smooth: Boolean) {
            anim?.cancel()
            if (!smooth) { value = to.toFloat(); invalidate(); return }
            anim = ValueAnimator.ofFloat(value, to.toFloat()).apply {
                duration = 400
                addUpdateListener { value = it.animatedValue as Float; invalidate() }
                start()
            }
        }

        override fun onDraw(c: Canvas) {
            val x = width / 2f
            val y = height / 2f
            val r = minOf(x, y) - dp(12)
            val box = RectF(x - r, y - r, x + r, y + r)
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(16).toFloat(); p.strokeCap = Paint.Cap.ROUND
            p.color = if (dark) 0xFF322B68.toInt() else 0xFFD9D6F0.toInt()
            c.drawOval(box, p)
            val beat = if (DimService.running) (Math.sin(SystemClock.uptimeMillis() / 350.0) + 1).toFloat() else 0f
            p.color = orange
            p.shader = SweepGradient(x, y, intArrayOf(0xFFFF7A45.toInt(), 0xFFFFE27A.toInt(), 0xFFFF7A45.toInt()), null)
            p.setShadowLayer(dp(8) + beat * dp(5), 0f, 0f, orange)
            c.drawArc(box, -90f, value * 3.6f, false, p)
            p.shader = null; p.clearShadowLayer()
            if (DimService.running) postInvalidateDelayed(33)
            p.style = Paint.Style.FILL; p.color = fg; p.textAlign = Paint.Align.CENTER
            p.textSize = dp(46).toFloat()
            c.drawText("${value.toInt()}%", x, y + dp(16), p)
        }
    }
}
