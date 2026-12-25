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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.PowerManager
import android.view.ViewGroup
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
    private val watch = Handler(Looper.getMainLooper())
    private var shimmer: ValueAnimator? = null
    private var entering = listOf<View>()
    private lateinit var root: FrameLayout
    private var sheet: View? = null
    private var expanded = false // panel bawah sedang mengembang
    private var sheetKind = "" // "stop" atau "history" kalau sedang terbuka

    private fun spring(v: View, from: Float? = null) {
        if (from != null) { v.scaleX = from; v.scaleY = from }
        v.animate().scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(320)
            .setInterpolator(OvershootInterpolator(3.5f)).start()
    }

    // cincin dan percikan cahaya dari titik sentuh
    private fun burst(v: View, x: Float, y: Float) {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        val root = window.decorView as ViewGroup
        val at = IntArray(2)
        v.getLocationInWindow(at)
        val spark = Burst(at[0] + x, at[1] + y, resources.displayMetrics.density)
        spark.setBounds(0, 0, root.width, root.height)
        root.overlay.add(spark)
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 480
            interpolator = DecelerateInterpolator()
            addUpdateListener { spark.t = it.animatedValue as Float; spark.invalidateSelf() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) { root.overlay.remove(spark) }
            })
            start()
        }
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

    // tombol mengempis saat ditekan lalu memantul
    private fun bouncy(v: View) = v.setOnTouchListener { view, e ->
        when (e.action) {
            MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.92f).scaleY(0.92f).setStartDelay(0)
                .setDuration(90).setInterpolator(DecelerateInterpolator()).start()
            MotionEvent.ACTION_UP -> {
                spring(view)
                if (e.x >= 0 && e.y >= 0 && e.x <= view.width && e.y <= view.height) burst(view, e.x, e.y)
            }
            MotionEvent.ACTION_CANCEL -> spring(view)
        }
        false
    }

    private fun swap(v: TextView, s: CharSequence) {
        (v.tag as? ValueAnimator)?.cancel()
        val changed = v.text.isNotEmpty() && v.text.toString() != s.toString()
        v.text = s
        if (changed) spring(v, from = 1.08f)
    }

    // menu masuk: langit mengecil ke ukuran asli, tombol meluncur dari kanan satu per satu
    private fun enter() = entering.forEachIndexed { i, v ->
        if (i == 0) { v.scaleX = 1.15f; v.scaleY = 1.15f }
        else { v.translationX = dp(90).toFloat(); v.scaleX = 0.9f; v.scaleY = 0.9f }
        v.animate().alpha(1f).translationX(0f).scaleX(1f).scaleY(1f)
            .setStartDelay(150 + i * 80L).setDuration(if (i == 0) 750L else 500L)
            .setInterpolator(if (i == 0) DecelerateInterpolator(2f) else OvershootInterpolator(1.1f)).start()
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
    override fun onDestroy() {
        shimmer?.cancel()
        watch.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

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
        window.navigationBarColor = bg
        build()
    }

    // HP diputar: susun ulang tampilan sesuai posisi tegak atau miring
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val open = sheetKind
        sheet = null
        sheetKind = ""
        intro = false
        entering = emptyList()
        build()
        if (open.isNotEmpty()) openSheet(open, false)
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
        sky = Sky(this, { level }, { false }) { Sound.play(this, "tap"); level = it; apply(); autoStart() }
        status = text("", 12f).apply {
            setPadding(dp(14), dp(7), dp(14), dp(7))
            setOnClickListener {
                if (DimAccess.instance == null) openAccess("back")
                else startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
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
        val tall = resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        val title = text("Screen Dimmer", 21f).apply {
            typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.START
            shine(this)
            bouncy(this)
            isSoundEffectsEnabled = false
            setOnClickListener { Sound.play(context, "pick"); hop(it as TextView) }
        }
        val top = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(title, LinearLayout.LayoutParams(0, -2, 1f))
            addView(soundBtn, LinearLayout.LayoutParams(-2, -2))
        }
        // layar tegak lebih sempit: status turun ke baris kedua
        val header = if (tall) LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(top, LinearLayout.LayoutParams(-1, -2))
            addView(status, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        } else top.apply {
            addView(status, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(8) })
        }

        presets.clear()
        for ((icon, name, v) in listOf(Triple("moon", "Malam", 25), Triple("sunset", "Senja", 40), Triple("book", "Baca", 60), Triple("sun", "Terang", 100))) {
            val b = tile(name, "pick") { level = v; apply(); autoStart() }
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
        val historyBtn = tile("Riwayat") { openSheet("history") }.apply {
            background = press(card, 30)
        }
        val powerRow = LinearLayout(this).apply {
            clipChildren = false
            addView(powerBtn, LinearLayout.LayoutParams(0, -1, 1f))
            addView(historyBtn, LinearLayout.LayoutParams(dp(104), -1).apply { leftMargin = dp(10) })
        }

        val presetRow = row(presets.map { it.first })
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
            // ruang supaya tombol yang terangkat tidak terpotong
            setPadding(dp(10), dp(6), dp(10), dp(6))
            clipChildren = false; clipToPadding = false
            fun add(v: View, h: Int) = addView(v, LinearLayout.LayoutParams(-1, h).apply { topMargin = dp(10) })
            add(header, -2)
            if (tall) add(powerRow, dp(52))
            add(presetRow, dp(70))
            add(row(listOf(warmBtn, timerBtn)), dp(58))
            add(warmBar, dp(46))
            if (!tall) add(powerRow, dp(52))
        }
        val scroll = ScrollView(this).apply { isFillViewport = !tall; addView(controls) }

        val pad = if (tall) intArrayOf(12, 12, 12, 8) else intArrayOf(16, 16, 32, 16)
        val main = LinearLayout(this).apply {
            orientation = if (tall) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(bg, 0xFF32183F.toInt()))
            setPadding(dp(pad[0]), dp(pad[1]), dp(pad[2]), dp(pad[3]))
            // jangan sampai tertutup poni atau lubang kamera
            setOnApplyWindowInsetsListener { v, insets ->
                val cut = if (Build.VERSION.SDK_INT >= 28) insets.displayCutout else null
                v.setPadding(maxOf(dp(pad[0]), cut?.safeInsetLeft ?: 0),
                    maxOf(dp(pad[1]), cut?.safeInsetTop ?: 0),
                    maxOf(dp(pad[2]), cut?.safeInsetRight ?: 0),
                    maxOf(dp(pad[3]), cut?.safeInsetBottom ?: 0))
                insets
            }
            if (tall) {
                addView(sky, LinearLayout.LayoutParams(-1, 0, 1f))
            } else {
                addView(sky, LinearLayout.LayoutParams(0, -1, 1f))
                addView(scroll, LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = dp(24) })
            }
        }
        root = FrameLayout(this).apply { addView(main) }
        if (tall) {
            // layar tegak: tombol pindah ke panel geser di bawah, langit dapat ruang sisanya
            val drawer = Drawer(this, scroll, presetRow, expanded, { expanded = it; Sound.play(this, "tap") }) { peek ->
                val lp = sky.layoutParams as LinearLayout.LayoutParams
                val gap = (peek + dp(8) - main.paddingBottom).coerceAtLeast(0)
                if (lp.bottomMargin != gap) sky.post { lp.bottomMargin = gap; sky.layoutParams = lp }
            }
            controls.setOnClickListener { drawer.toggle() }
            root.addView(drawer, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        }
        if (intro && ValueAnimator.areAnimatorsEnabled()) {
            entering = listOf<View>(sky) + (0 until controls.childCount).map { controls.getChildAt(it) }
            entering.forEach { it.alpha = 0f }
            Sound.play(this, "intro")
            root.addView(Splash(this) { enter() })
        }
        setContentView(root)
        intro = false
        refresh()
    }

    // kotak di tengah layar dengan latar digelapkan
    private fun openSheet(kind: String, animate: Boolean = true) {
        closeSheet()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            background = shape(card, 24)
            setPadding(dp(20), dp(18), dp(20), dp(18))
        }
        if (kind == "stop") fillStop(box) else fillHistory(box)
        val wide = minOf(resources.displayMetrics.widthPixels - dp(40), dp(380))
        val scrim = FrameLayout(this).apply {
            setBackgroundColor(0xB3000000.toInt())
            setOnClickListener { closeSheet() } // ketuk di luar kotak = batal
            addView(box, FrameLayout.LayoutParams(wide, -2, Gravity.CENTER))
        }
        root.addView(scrim)
        sheet = scrim
        sheetKind = kind
        if (animate && ValueAnimator.areAnimatorsEnabled()) {
            scrim.alpha = 0f
            scrim.animate().alpha(1f).setDuration(180).start()
            spring(box, from = 0.85f)
        }
    }

    private fun closeSheet() {
        sheet?.let { root.removeView(it) }
        sheet = null
        sheetKind = ""
    }

    private fun buttons(box: LinearLayout, left: View, right: View) = box.addView(row(listOf(left, right)),
        LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(16) })

    private fun fillStop(box: LinearLayout) {
        box.addView(text("Yakin berhenti?", 20f).apply { typeface = Typeface.DEFAULT_BOLD })
        box.addView(text("Layar akan kembali terang seperti biasa.", 14f).apply {
            setTextColor(muted); setPadding(0, dp(6), 0, 0)
        })
        val no = tile("Batal") { closeSheet() }.apply { background = press(0xFF45325F.toInt()) }
        val yes = tile("Berhenti", null) { stopDimmer() }.apply {
            background = glow(18, 0xFFC9485B, 0xFF7A2E62); typeface = Typeface.DEFAULT_BOLD
        }
        buttons(box, no, yes)
    }

    private fun stopDimmer() {
        closeSheet()
        if (DimService.running) {
            prefs.edit().putBoolean("on", false).apply()
            stopService(service()); DimService.running = false
            Sound.play(this, "off")
        }
        refresh()
    }

    private fun span(ms: Long): String {
        val minutes = ms / 60_000
        return when {
            minutes < 1 -> "< 1 menit"
            minutes < 60 -> "$minutes menit"
            else -> "${minutes / 60} jam ${minutes % 60} menit"
        }
    }

    private fun fillHistory(box: LinearLayout) {
        // peredup tidak jalan tapi masih ada sesi terbuka = sempat dimatikan paksa
        if (!DimService.running) History.closeStale(this)
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        box.addView(text("Riwayat pemakaian", 18f).apply { typeface = Typeface.DEFAULT_BOLD })
        box.addView(text("Hari ini: ${span(History.totalSince(this, today))}", 13f).apply { setTextColor(amber) })

        val format = SimpleDateFormat("d MMM, HH:mm", Locale.forLanguageTag("id-ID"))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sessions = History.recent(this)
        if (sessions.isEmpty()) list.addView(text("Belum ada riwayat", 14f).apply {
            setTextColor(muted); setPadding(0, dp(24), 0, 0)
        })
        for (item in sessions) {
            val open = item.ended == 0L
            val end = if (open) System.currentTimeMillis() else item.ended
            val warmText = if (item.warmth > 0) " • Hangat ${item.warmth}%" else ""
            list.addView(text("${format.format(Date(item.started))}  •  ${span(end - item.started)}\n" +
                "Kecerahan ${item.level}%$warmText • ${if (open) "masih nyala" else item.how}", 13f).apply {
                gravity = Gravity.START
                setPadding(dp(12), dp(8), dp(12), dp(8))
                background = shape(0xFF38284F.toInt(), 12)
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
        val tall = (resources.displayMetrics.heightPixels - dp(220)).coerceIn(dp(80), dp(320))
        box.addView(ScrollView(this).apply { addView(list) },
            LinearLayout.LayoutParams(-1, tall).apply { topMargin = dp(6) })

        // hapus juga minta ditekan dua kali
        var sure = false
        lateinit var wipe: TextView
        wipe = tile("Hapus") {
            if (!sure) { sure = true; wipe.text = "Yakin hapus?" }
            else { History.clear(this); openSheet("history", false) }
        }.apply { background = press(0xFF45325F.toInt()) }
        val done = tile("Tutup") { closeSheet() }.apply { background = press(0xFF45325F.toInt()) }
        buttons(box, wipe, done)
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (sheet != null) closeSheet() else super.onBackPressed()
    }

    private fun toggle(v: TextView, icon: String, name: String, value: String, on: Boolean) {
        swap(v, "$name\n$value")
        v.background = press(if (on) 0xFF5A3148.toInt() else card)
        v.setCompoundDrawables(Icon(icon, if (on) amber else muted, dp(24)), null, null, null)
    }

    private fun refresh() {
        if (!::powerBtn.isInitialized) return
        if (sheetKind == "stop" && !DimService.running) closeSheet()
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
            Sound.play(this, "tap")
            openSheet("stop")
        } else if (DimAccess.instance == null && !plain) {
            toast("Aktifkan 'Screen Dimmer layar penuh', nanti otomatis balik ke sini. Tahan tombol untuk mode biasa")
            openAccess("access")
        } else if (DimAccess.instance == null && !Settings.canDrawOverlays(this)) {
            toast("Izinkan, nanti otomatis balik ke sini")
            openOverlay()
        } else begin()
        refresh()
    }

    private fun begin() {
        Permit.clear(this)
        DimService.running = true
        startForegroundService(service())
        Sound.play(this, "on")
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        else keepAlive()
        refresh()
    }

    // geser slider atau pilih preset langsung meredupkan, kalau izinnya sudah ada
    private fun autoStart() {
        if (!DimService.running && (DimAccess.instance != null || Settings.canDrawOverlays(this))) begin()
    }

    // minta sekali saja supaya tidak dimatikan penghemat baterai
    private fun keepAlive() {
        val power = getSystemService(PowerManager::class.java)
        if (prefs.getBoolean("askedBattery", false) || power.isIgnoringBatteryOptimizations(packageName)) return
        prefs.edit().putBoolean("askedBattery", true).apply()
        runCatching {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code != 1 || !DimService.running) return
        startForegroundService(service().putExtra("keep", true)) // tampilkan notifikasi
        keepAlive()
    }

    private fun openAccess(kind: String) {
        Permit.wait(this, kind)
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun openOverlay() {
        Permit.wait(this, "overlay")
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        watch.removeCallbacksAndMessages(null)
        var tries = 0
        watch.postDelayed(object : Runnable {
            override fun run() {
                if (Settings.canDrawOverlays(this@MainActivity)) Permit.back(this@MainActivity)
                else if (++tries < 400) watch.postDelayed(this, 300)
            }
        }, 300)
    }

    // dipanggil saat kembali: lanjutkan yang tadi tertunda karena izin
    private fun granted() {
        val kind = Permit.pending(this) ?: return
        val ok = if (kind == "overlay") Settings.canDrawOverlays(this) else DimAccess.instance != null
        if (!ok) return
        Permit.clear(this)
        watch.removeCallbacksAndMessages(null)
        if (kind != "back" && !DimService.running) begin() else refresh()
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
            // sembunyikan status bar saja. Navigasi tetap tampil supaya tombol rotasi
            // bawaan HP bisa muncul saat HP dimiringkan
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            sync() // level bisa berubah dari notifikasi
        }
    }

    override fun onResume() {
        super.onResume(); sync(); shimmer?.resume()
        if (DimService.running) startForegroundService(service().putExtra("keep", true))
        granted()
    }
}

// slider kekuatan filter hangat, 0 = mati
class WarmBar(context: Context, private val value: () -> Int,
              private val change: (Int) -> Unit) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val d = resources.displayMetrics.density
    private val tick = Runnable { invalidate() }
    private var touching = false
    private var shown = -1f
    private var speed = 0f
    private var grow = 0f
    private var downAt = 0L

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val v = value()
        val mid = h / 2
        val motion = ValueAnimator.areAnimatorsEnabled()
        val now = SystemClock.uptimeMillis()
        val time = (now % 600_000) / 1000f
        // bulatan meluncur dengan sedikit pantulan
        if (shown < 0 || !motion) { shown = v.toFloat(); speed = 0f }
        else if (touching) { shown += (v - shown) * 0.5f; speed = 0f }
        else { speed = (speed + (v - shown) * 0.12f) * 0.7f; shown += speed }
        val goal = if (touching) 1f else 0f
        grow = if (motion) grow + (goal - grow) * 0.3f else goal
        val at = shown.coerceIn(0f, 100f)
        val x = mid + (w - h) * at / 100f

        p.shader = null
        p.color = 0x22FFFFFF
        canvas.drawRoundRect(0f, h * 0.1f, w, h * 0.9f, h, h, p)
        if (at > 0.5f) {
            val end = x + mid * 0.8f
            p.color = Color.BLACK
            p.shader = LinearGradient(0f, 0f, w, 0f,
                0xFFFFE9A3.toInt(), 0xFFFF6A1E.toInt(), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(0f, h * 0.1f, end, h * 0.9f, h, h, p)
            // kilau mengalir di bagian yang terisi
            if (motion) {
                canvas.save()
                path.reset()
                path.addRoundRect(0f, h * 0.1f, end, h * 0.9f, h, h, Path.Direction.CW)
                canvas.clipPath(path)
                val lx = (time * 0.55f % 1f) * (w + h * 3) - h * 1.5f
                p.shader = LinearGradient(lx - h, 0f, lx + h, 0f,
                    intArrayOf(0x00FFFFFF, 0x88FFFFFF.toInt(), 0x00FFFFFF), null, Shader.TileMode.CLAMP)
                canvas.drawRect(lx - h, 0f, lx + h, h, p)
                canvas.restore()
            }
            p.shader = null
        }
        // cincin cahaya berdenyut dan riak saat disentuh
        val beat = if (motion) 0.5f + 0.5f * sin(time * 4) else 0f
        p.color = Color.argb((30 + 40 * beat + 60 * grow).toInt().coerceIn(0, 255), 255, 224, 150)
        canvas.drawCircle(x, mid, h * (0.42f + 0.06f * beat + 0.14f * grow), p)
        val age = (now - downAt) / 500f
        if (motion && age < 1f) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2 * d
            p.color = Color.argb((200 * (1 - age)).toInt(), 255, 255, 255)
            canvas.drawCircle(x, mid, h * (0.4f + age), p)
            p.style = Paint.Style.FILL
        }
        p.color = 0xFFFFF4D6.toInt()
        canvas.drawCircle(x, mid, h * (0.36f + 0.1f * grow), p)
        p.color = 0xFFFF8A1E.toInt()
        canvas.drawCircle(x, mid, h * (0.14f + 0.03f * beat), p)
        p.color = Color.WHITE
        p.textSize = (13 + 3 * grow) * d // teks membesar saat disentuh
        p.textAlign = if (v < 50) Paint.Align.RIGHT else Paint.Align.LEFT
        p.setShadowLayer(4 * d, 0f, d, 0xAA000000.toInt())
        canvas.drawText(if (v > 0) "Kehangatan $v%" else "Geser untuk hangat",
            if (v < 50) w - 16 * d else 16 * d, mid + 5 * d, p)
        p.clearShadowLayer()

        removeCallbacks(tick)
        if (motion) postDelayed(tick, if (touching || age < 1f || abs(v - shown) > 0.3f) 16L else 33L)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent.requestDisallowInterceptTouchEvent(true)
        if (e.action == MotionEvent.ACTION_DOWN) downAt = SystemClock.uptimeMillis()
        touching = e.action == MotionEvent.ACTION_DOWN || e.action == MotionEvent.ACTION_MOVE
        if (touching) {
            val v = ((e.x - height / 2f) / (width - height) * 20).roundToInt().coerceIn(0, 20) * 5
            if (v != value()) change(v)
        }
        invalidate()
        return true
    }
}

// Panel bawah: digeser naik turun, atau diketuk supaya mengembang setinggi isinya.
private class Drawer(c: Context, private val content: ScrollView, private val lastPeek: View,
                     private var open: Boolean, private val changed: (Boolean) -> Unit,
                     private val peeked: (Int) -> Unit) : LinearLayout(c) {
    private val d = resources.displayMetrics.density
    private val slop = android.view.ViewConfiguration.get(c).scaledTouchSlop
    private var startX = 0f
    private var startY = 0f
    private var startT = 0f
    private var travel = 0f // jarak antara posisi kecil dan mengembang
    private var dragging = false
    private var busyUntil = 0L

    init {
        orientation = VERTICAL
        val r = 28 * d
        background = GradientDrawable().apply {
            setColor(0xF5211637.toInt())
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        }
        val bar = View(c).apply {
            background = GradientDrawable().apply { setColor(0x80FFFFFF.toInt()); cornerRadius = r }
        }
        val grip = FrameLayout(c).apply {
            contentDescription = "Buka atau tutup panel"
            addView(bar, FrameLayout.LayoutParams((44 * d).toInt(), (5 * d).toInt(), Gravity.CENTER))
            setOnClickListener { toggle() }
        }
        addView(grip, LayoutParams(-1, (30 * d).toInt()))
        addView(content, LayoutParams(-1, -2))
        setOnClickListener { toggle() }
    }

    fun toggle() = settle(!open)

    private fun settle(to: Boolean) {
        if (to != open) changed(to)
        open = to
        busyUntil = SystemClock.uptimeMillis() + 300
        animate().translationY(if (to) 0f else travel).setStartDelay(0).setDuration(300)
            .setInterpolator(DecelerateInterpolator(2f)).start()
    }

    // tidak pernah memenuhi layar
    override fun onMeasure(w: Int, h: Int) = super.onMeasure(w,
        MeasureSpec.makeMeasureSpec((MeasureSpec.getSize(h) * 0.8f).toInt(), MeasureSpec.AT_MOST))

    override fun onLayout(moved: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(moved, l, t, r, b)
        val peek = minOf(content.top + lastPeek.bottom + (10 * d).toInt(), height)
        travel = (height - peek).toFloat()
        if (!dragging && SystemClock.uptimeMillis() > busyUntil) translationY = if (open) 0f else travel
        peeked(peek)
    }

    private fun down(e: MotionEvent) {
        startX = e.rawX; startY = e.rawY; dragging = false
    }

    private fun check(e: MotionEvent) {
        val dy = e.rawY - startY
        if (dragging || abs(dy) < slop || abs(dy) < abs(e.rawX - startX)) return
        // kalau isinya masih bisa digulung, biarkan digulung dulu
        if (if (dy < 0) translationY <= 0f else content.canScrollVertically(-1)) return
        animate().cancel()
        dragging = true; startY = e.rawY; startT = translationY
        parent.requestDisallowInterceptTouchEvent(true)
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) down(e)
        else if (e.actionMasked == MotionEvent.ACTION_MOVE) check(e)
        return dragging
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> down(e)
            MotionEvent.ACTION_MOVE ->
                if (dragging) translationY = (startT + e.rawY - startY).coerceIn(0f, travel)
                else check(e)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                if (dragging) {
                    dragging = false
                    val moved = translationY - startT
                    settle(if (abs(moved) > 30 * d) moved < 0 else translationY < travel / 2)
                } else if (e.actionMasked == MotionEvent.ACTION_UP &&
                    abs(e.rawY - startY) < slop) performClick()
        }
        return true
    }
}

// percikan saat tombol diklik
private class Burst(private val x: Float, private val y: Float, private val d: Float) : Drawable() {
    var t = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(c: Canvas) {
        val fade = (1 - t).coerceIn(0f, 1f)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3 * d * fade
        p.color = Color.argb((220 * fade).toInt(), 255, 244, 214)
        c.drawCircle(x, y, (8 + 34 * t) * d, p)
        p.style = Paint.Style.FILL
        for (i in 0 until 10) {
            val a = i * 0.628f
            val far = (12 + (if (i % 2 == 0) 44 else 30) * t) * d
            p.color = Color.argb((255 * fade).toInt(), 255, if (i % 2 == 0) 193 else 122, if (i % 2 == 0) 94 else 122)
            c.drawCircle(x + cos(a) * far, y + sin(a) * far, 3.5f * d * fade, p)
        }
    }

    override fun setAlpha(a: Int) { p.alpha = a }
    override fun setColorFilter(f: ColorFilter?) { p.colorFilter = f }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// menggeser satu huruf tanpa mengubah tata letak
private class Lift(private val y: Int) : CharacterStyle() {
    override fun updateDrawState(tp: TextPaint) { tp.baselineShift += y }
}
