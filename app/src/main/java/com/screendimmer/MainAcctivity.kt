package com.screendimmer

import android.animation.ValueAnimator
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.app.Activity
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.sin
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
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val bg = 0xFF150E26.toInt()
    private val card = 0xFF2A1D42.toInt()
    private val ink = 0xFFFFF4EC.toInt()
    private val muted = 0xFFB3A3C2.toInt()
    private val amber = 0xFFFFC15E.toInt()

    private var level = 65
    private var warm = false
    private var timer = 0
    private var warmth = 40
    private lateinit var warmBar: WarmBar
    private var plain = false
    private val timers = intArrayOf(0, 15, 30, 60)
    private val prefs by lazy { getSharedPreferences("s", MODE_PRIVATE) }

    private lateinit var sky: Sky
    private lateinit var status: TextView
    private lateinit var soundBtn: TextView
    private lateinit var warmBtn: TextView
    private lateinit var timerBtn: TextView
    private lateinit var powerBtn: TextView
    private val presets = mutableListOf<Triple<TextView, String, Int>>()

    private var intro = true
    private var shimmer: ValueAnimator? = null
    private var entering = listOf<View>()

    private fun spring(v: View, from: Float? = null, to: Float = 1f) {
        if (from != null) { v.scaleX = from; v.scaleY = from }
        v.animate().scaleX(to).scaleY(to).setStartDelay(0).setDuration(if (to > 1f) 110L else 260L)
            .setInterpolator(DecelerateInterpolator()).start()
    }

    // huruf melompat bergelombang
    private fun hop(v: TextView) {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        (v.tag as? ValueAnimator)?.cancel()
        val base = SpannableString(v.text)
        base.getSpans(0, base.length, Lift::class.java).forEach { base.removeSpan(it) }
        val amp = v.textSize * 0.4f
        v.tag = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 520
            interpolator = LinearInterpolator()
            addUpdateListener { a ->
                val t = a.animatedValue as Float
                val s = SpannableString(base)
                for (i in 0 until base.length) {
                    val k = (t * (base.length + 6) - i) / 6f
                    if (k > 0f && k < 1f) s.setSpan(Lift((-amp * sin(k * PI)).toInt()), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                v.text = s
            }
            start()
        }
    }

    private fun bouncy(v: View) = v.setOnTouchListener { view, e ->
        if (e.action == MotionEvent.ACTION_DOWN) spring(view, to = 1.06f)
        else if (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL) spring(view)
        false
    }

    private fun swap(v: TextView, s: CharSequence) {
        (v.tag as? ValueAnimator)?.cancel()
        val changed = v.text.isNotEmpty() && v.text.toString() != s.toString()
        v.text = s
        if (changed) spring(v, from = 1.08f)
    }

    private fun enter() = entering.forEachIndexed { i, v ->
        v.translationY = dp(28).toFloat()
        v.animate().alpha(1f).translationY(0f).setStartDelay(i * 90L).setDuration(450)
            .setInterpolator(OvershootInterpolator(1.2f)).start()
    }

    // cahaya menyapu tombol
    private fun sweep(v: View) {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        val w = v.width.toFloat()
        val light = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(0x00FFFFFF, 0x77FFFFFF, 0x00FFFFFF)).apply { cornerRadius = dp(18).toFloat() }
        v.overlay.add(light)
        ValueAnimator.ofFloat(-0.4f, 1f).apply {
            duration = 450
            addUpdateListener {
                val x = w * (it.animatedValue as Float)
                light.setBounds(x.toInt().coerceAtLeast(0), 0, (x + w * 0.4f).toInt().coerceAtMost(v.width), v.height)
                v.invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) { v.overlay.remove(light) }
            })
            start()
        }
    }

    // kilau berjalan di judul
    private fun shine(t: TextView) {
        shimmer?.cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) return
        val w = t.paint.measureText(t.text.toString())
        val g = LinearGradient(0f, 0f, w / 2, 0f, intArrayOf(ink, amber, ink), null, Shader.TileMode.CLAMP)
        val m = Matrix()
        t.paint.shader = g
        shimmer = ValueAnimator.ofFloat(-w, w * 2.5f).apply {
            duration = 3200
            repeatCount = ValueAnimator.INFINITE
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationRepeat(animation: Animator) {
                    if (!DimService.running) sweep(powerBtn)
                }
            })
            addUpdateListener { m.setTranslate(it.animatedValue as Float, 0f); g.setLocalMatrix(m); t.invalidate() }
            start()
        }
    }

    override fun onPause() { shimmer?.pause(); super.onPause() }
    override fun onDestroy() { shimmer?.cancel(); super.onDestroy() }

    override fun onCreate(b: Bundle?) {
        intro = b == null
        super.onCreate(b)
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC // tombol volume atur suara app
        level = prefs.getInt("level", 65)
        warm = prefs.getBoolean("warm", false)
        timer = prefs.getInt("timer", 0)
        warmth = prefs.getInt("warmth", 40)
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

    private fun tile(s: String, sound: String? = "tap", tap: () -> Unit) = text(s, 14f).apply {
        compoundDrawablePadding = dp(6)
        isSoundEffectsEnabled = false
        setOnClickListener { v -> sound?.let { Sound.play(context, it) }; sweep(v); tap(); hop(v as TextView) }
        bouncy(this)
    }

    private fun row(views: List<View>) = LinearLayout(this).apply {
        clipChildren = false
        views.forEachIndexed { i, v ->
            addView(v, LinearLayout.LayoutParams(0, -1, 1f).apply { if (i > 0) leftMargin = dp(10) })
        }
    }

    private fun build() {
        sky = Sky(this, { level }, { false }) { Sound.play(this, "tap"); level = it; apply() }
        status = text("", 12f).apply {
            setPadding(dp(14), dp(7), dp(14), dp(7))
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        soundBtn = text("", 12f).apply {
            setPadding(dp(12), dp(7), dp(12), dp(7))
            isSoundEffectsEnabled = false
            bouncy(this)
            setOnClickListener {
                prefs.edit().putBoolean("sound", !prefs.getBoolean("sound", true)).apply()
                Sound.play(context, "pick")
                val audio = getSystemService(android.media.AudioManager::class.java)
                if (prefs.getBoolean("sound", true) && audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) == 0)
                    toast("Volume media masih 0, naikkan dulu")
                refresh()
                hop(it as TextView)
            }
        }
        bouncy(status)
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(text("Screen Dimmer", 21f).apply {
                typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.START
                shine(this)
                bouncy(this)
                isSoundEffectsEnabled = false
                setOnClickListener { Sound.play(context, "pick"); hop(it as TextView) }
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(soundBtn, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })
            addView(status)
        }

        presets.clear()
        for ((icon, name, v) in listOf(Triple("moon", "Malam", 25), Triple("sunset", "Senja", 40), Triple("book", "Baca", 60), Triple("sun", "Terang", 100))) {
            val b = tile(name, "pick") { level = v; apply() }
            b.setPadding(0, dp(12), 0, dp(10))
            presets.add(Triple(b, icon, v))
        }
        warmBtn = tile("") { changeWarm(if (warm) 0 else maxOf(warmth, 20)) }
        warmBar = WarmBar(this, { if (warm) warmth else 0 }) { Sound.play(this, "tap"); changeWarm(it) }
        timerBtn = tile("") { timer = (timer + 1) % timers.size; apply() }
        for (b in listOf(warmBtn, timerBtn)) b.setPadding(dp(16), 0, dp(8), 0)
        powerBtn = tile("", null) { plain = false; power() }.apply {
            textSize = 18f; typeface = Typeface.DEFAULT_BOLD
            setOnLongClickListener { plain = true; power(); true }
        }

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
            // ruang supaya tombol yang terangkat tidak terpotong
            setPadding(dp(10), dp(6), dp(10), dp(6))
            clipChildren = false; clipToPadding = false
            fun add(v: View, h: Int) = addView(v, LinearLayout.LayoutParams(-1, h).apply { topMargin = dp(10) })
            add(header, -2)
            add(row(presets.map { it.first }), dp(70))
            add(row(listOf(warmBtn, timerBtn)), dp(58))
            add(warmBar, dp(46))
            add(powerBtn, dp(52))
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(controls) }

        val main = LinearLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(bg, 0xFF32183F.toInt()))
            setPadding(dp(16), dp(16), dp(32), dp(16))
            addView(sky, LinearLayout.LayoutParams(0, -1, 1f))
            addView(scroll, LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = dp(24) })
        }
        val root = FrameLayout(this).apply { addView(main) }
        if (intro && ValueAnimator.areAnimatorsEnabled()) {
            entering = listOf<View>(sky) + (0 until controls.childCount).map { controls.getChildAt(it) }
            entering.forEach { it.alpha = 0f }
            Sound.play(this, "intro")
            root.addView(Splash(this) { enter() })
        }
        setContentView(root)
        refresh()
    }

    private fun toggle(v: TextView, icon: String, name: String, value: String, on: Boolean) {
        swap(v, "$name\n$value")
        v.background = press(if (on) 0xFF5A3148.toInt() else card)
        v.setCompoundDrawables(Icon(icon, if (on) amber else muted, dp(24)), null, null, null)
    }

    private fun refresh() {
        if (!::powerBtn.isInitialized) return
        sky.invalidate()
        warmBar.invalidate()
        sky.foreground = GradientDrawable().apply {
            cornerRadius = dp(28).toFloat()
            setColor((((if (warm) warmth else 0) * 1.1f).toInt() shl 24) or 0xFF931F)
        }

        val full = DimAccess.instance != null
        val tone = if (full) 0xFF5EE0A0.toInt() else amber
        swap(status, if (full) "Layar penuh aktif" else "Aktifkan layar penuh")
        status.setTextColor(tone)
        status.background = shape((tone and 0x00FFFFFF) or 0x22000000, 20)

        swap(soundBtn, if (prefs.getBoolean("sound", true)) "♪ On" else "♪ Off")
        soundBtn.background = shape(card, 20)

        for ((b, icon, v) in presets) {
            val on = level == v
            if (on && !b.isSelected && b.background != null) spring(b, from = 1.1f)
            b.isSelected = on
            b.background = if (on) glow(18, 0xFFFFD07A, 0xFFFF7A7A) else press(card)
            b.setTextColor(if (on) bg else ink)
            b.setCompoundDrawables(null, Icon(icon, if (on) bg else amber, dp(24)), null, null)
        }
        toggle(warmBtn, "flame", "Filter hangat", if (warm) "$warmth%" else "Mati", warm)
        toggle(timerBtn, "clock", "Timer", if (timer == 0) "Mati" else "${timers[timer]} menit", timer != 0)

        val on = DimService.running
        val fg = if (on) ink else bg
        val label = SpannableString(if (on) "   Matikan" else "   Nyalakan")
        label.setSpan(ImageSpan(Icon("power", fg, dp(22)), ImageSpan.ALIGN_BOTTOM), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        swap(powerBtn, label)
        powerBtn.setTextColor(fg)
        powerBtn.background = if (on) glow(30, 0xFF7A2E62, 0xFFC9485B) else glow(30, 0xFFFFD07A, 0xFFFF6F7D)
    }

    private fun save() = prefs.edit().putInt("level", level)
        .putBoolean("warm", warm).putInt("warmth", warmth).putInt("timer", timer).apply()

    private fun service() = Intent(this, DimService::class.java)
        .putExtra("level", level).putExtra("warm", warm).putExtra("minutes", timers[timer])

    private fun apply() {
        save(); refresh()
        if (DimService.running) startForegroundService(service())
    }

    private fun changeWarm(v: Int) {
        if (v > 0) warmth = v
        warm = v > 0
        save(); refresh()
        if (DimService.running) startForegroundService(service().putExtra("keep", true))
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun power() {
        if (DimService.running) {
            stopService(service()); DimService.running = false
            Sound.play(this, "off")
        } else if (DimAccess.instance == null && !plain) {
            toast("Aktifkan 'Screen Dimmer layar penuh'. Tahan tombol untuk mode biasa")
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } else if (DimAccess.instance == null && !Settings.canDrawOverlays(this)) {
            toast("Izinkan, lalu tahan tombol Nyalakan lagi")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } else {
            DimService.running = true
            startForegroundService(service())
            Sound.play(this, "on")
            if (Build.VERSION.SDK_INT >= 33)
                requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        }
        refresh()
    }

    private fun sync() {
        level = prefs.getInt("level", 65)
        warm = prefs.getBoolean("warm", false)
        warmth = prefs.getInt("warmth", 40)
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
        super.onResume(); sync(); shimmer?.resume()
        if (DimService.running) startForegroundService(service().putExtra("keep", true))
    }
}

// slider kekuatan filter hangat, 0 = mati
class WarmBar(context: Context, private val value: () -> Int,
              private val change: (Int) -> Unit) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density
    private var touching = false

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val v = value()
        val mid = h / 2
        val x = mid + (w - h) * v / 100f
        p.shader = null
        p.color = 0x22FFFFFF
        canvas.drawRoundRect(0f, h * 0.1f, w, h * 0.9f, h, h, p)
        if (v > 0) {
            p.color = Color.BLACK
            p.shader = LinearGradient(0f, 0f, w, 0f,
                0xFFFFE9A3.toInt(), 0xFFFF6A1E.toInt(), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(0f, h * 0.1f, x + mid * 0.8f, h * 0.9f, h, h, p)
            p.shader = null
        }
        // bulatan mengembang saat disentuh
        if (touching) { p.color = 0x55FFFFFF; canvas.drawCircle(x, mid, mid, p) }
        p.color = 0xFFFFF4D6.toInt()
        canvas.drawCircle(x, mid, h * (if (touching) 0.44f else 0.36f), p)
        p.color = 0xFFFF8A1E.toInt()
        canvas.drawCircle(x, mid, h * 0.14f, p)
        p.color = Color.WHITE
        p.textSize = (if (touching) 16 else 13) * d // teks membesar saat disentuh
        p.textAlign = if (v < 50) Paint.Align.RIGHT else Paint.Align.LEFT
        p.setShadowLayer(4 * d, 0f, d, 0xAA000000.toInt())
        canvas.drawText(if (v > 0) "Kehangatan $v%" else "Geser untuk hangat",
            if (v < 50) w - 16 * d else 16 * d, mid + 5 * d, p)
        p.clearShadowLayer()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent.requestDisallowInterceptTouchEvent(true)
        touching = e.action == MotionEvent.ACTION_DOWN || e.action == MotionEvent.ACTION_MOVE
        if (touching) {
            val v = ((e.x - height / 2f) / (width - height) * 20).roundToInt().coerceIn(0, 20) * 5
            if (v != value()) change(v)
        }
        invalidate()
        return true
    }
}

// menggeser satu huruf tanpa mengubah tata letak
private class Lift(private val y: Int) : CharacterStyle() {
    override fun updateDrawState(tp: TextPaint) { tp.baselineShift += y }
}
