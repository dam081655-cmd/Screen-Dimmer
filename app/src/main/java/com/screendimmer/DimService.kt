package com.screendimmer

import android.animation.ValueAnimator
import android.app.*
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.*
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.roundToInt

class DimService : Service() {
    companion object {
        var running = false
        var live: DimService? = null
        var asking = false // notifikasi sedang menanyakan "yakin berhenti?"
        private const val ASK_MS = 5000L
    }

    private var shade: View? = null
    private var manager: WindowManager? = null
    private var color = Color.TRANSPARENT
    private var level = 65
    private var paused = false
    private var fader: ValueAnimator? = null
    private val timer = Handler(Looper.getMainLooper())
    private val pauser = Handler(Looper.getMainLooper())
    private val frames = Handler(Looper.getMainLooper())
    private val asker = Handler(Looper.getMainLooper())
    private var why = "dimatikan" // alasan berhenti, masuk ke riwayat
    private val prefs by lazy { getSharedPreferences("s", MODE_PRIVATE) }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        val action = i?.action
        // tombol berhenti di notifikasi: tekan pertama bertanya, tekan kedua berhenti
        if (action == "ASK" || action == "CANCEL") {
            if (!running) { stopSelf(); return START_NOT_STICKY }
            if (action == "ASK" && asking) {
                asking = false
                why = "dimatikan"
                Sound.play(this, "off")
                prefs.edit().putBoolean("on", false).apply()
                stopSelf()
                return START_NOT_STICKY
            }
            Sound.play(this, "tap")
            ask(action == "ASK")
            return START_STICKY
        }
        if (action == "SHOT") {
            if (!running) { stopSelf(); return START_NOT_STICKY }
            screenshot()
            return START_STICKY
        }
        // i == null: dihidupkan lagi oleh Android setelah dimatikan di latar belakang
        val restore = i == null
        val endAt = prefs.getLong("endAt", 0)
        val expired = endAt > 0 && endAt <= System.currentTimeMillis()
        val allowed = Settings.canDrawOverlays(this) || Permit.accessEnabled(this)
        if (restore && (!prefs.getBoolean("on", false) || expired || !allowed)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("dim", "Screen Dimmer", NotificationManager.IMPORTANCE_LOW))

        // tombol lain atau perubahan dari aplikasi membatalkan pertanyaan
        asking = false
        asker.removeCallbacksAndMessages(null)
        why = "dimatikan"

        val oldLevel = prefs.getInt("level", 65)
        val oldWarmth = shownWarmth()
        // "SET" dan "WARM" ditekan dari notifikasi
        val set = action == "SET" || action == "WARM"
        if (action == "SET") prefs.edit().putInt("level", i.getIntExtra("level", 65)).apply()
        if (action == "WARM") {
            val w = i.getIntExtra("warmth", 0)
            val edit = prefs.edit().putBoolean("warm", w > 0)
            if (w > 0) edit.putInt("warmth", w)
            edit.apply()
        }
        if (set) Sound.play(this, if (action == "SET") "pick" else "tap")
        level = if (set || restore) prefs.getInt("level", 65) else i!!.getIntExtra("level", 65)

        val fresh = !running
        val keep = restore || set || i!!.getBooleanExtra("keep", false)
        frames.removeCallbacksAndMessages(null)
        try {
            if (set) glide(nm, oldLevel, oldWarmth) else startForeground(1, Notif.build(this, level))
        } catch (e: Exception) {
            // Android bisa menolak saat dihidupkan ulang dari latar belakang
            if (!restore) throw e
            stopSelf()
            return START_NOT_STICKY
        }
        // kirim ulang: status terakhir pasti tampil walau update terlalu cepat
        if (!set) frames.postDelayed({ nm.notify(1, Notif.build(this, level)) }, 400)

        // live masih kosong = service baru dibuat, sesi lama yang menggantung ditutup dulu
        if (live == null && !restore) History.closeStale(this)
        running = true
        live = this
        prefs.edit().putBoolean("on", true).apply()
        History.note(this, level, shownWarmth())

        if (!keep) {
            // mulai baru: hitung ulang timer
            unpause()
            val minutes = i!!.getIntExtra("minutes", 0)
            val end = if (minutes > 0) System.currentTimeMillis() + minutes * 60_000L else 0L
            prefs.edit().putLong("endAt", end).apply()
            schedule(end)
        } else if (fresh) schedule(endAt)

        draw()
        return START_STICKY
    }

    private fun shownWarmth() = if (prefs.getBoolean("warm", false)) prefs.getInt("warmth", 40) else 0

    private fun schedule(end: Long) {
        timer.removeCallbacksAndMessages(null)
        if (end > 0) timer.postDelayed({ why = "timer habis"; stopSelf() }, (end - System.currentTimeMillis()).coerceAtLeast(0))
    }

    // singkirkan lapisan seketika, lalu nyala lagi setelah ms
    fun pause(ms: Long) {
        paused = true
        fader?.cancel()
        color = Color.TRANSPARENT
        shade?.setBackgroundColor(color)
        pauser.removeCallbacksAndMessages(null)
        pauser.postDelayed({ paused = false; redraw() }, ms)
    }

    private fun unpause() {
        pauser.removeCallbacksAndMessages(null)
        paused = false
    }

    // tombol kamera di notifikasi
    private fun screenshot() {
        Sound.play(this, "tap")
        val access = DimAccess.instance
        if (access == null || Build.VERSION.SDK_INT < 28) return manualShot()
        pause(10_000)
        access.shoot { taken -> if (taken) pause(1500) else manualShot() }
    }

    private fun manualShot() {
        pause(8000)
        Toast.makeText(this, "Jeda 8 detik, ambil screenshot sekarang", Toast.LENGTH_SHORT).show()
    }

    private fun ask(on: Boolean) {
        asking = on
        frames.removeCallbacksAndMessages(null)
        asker.removeCallbacksAndMessages(null)
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(1, Notif.build(this, level))
        if (on) asker.postDelayed({ ask(false) }, ASK_MS)
    }

    // Slider meluncur ke posisi baru dan matahari di banner ikut naik atau turun.
    // Banner diputar mulus oleh sistem (ViewFlipper), sedangkan slider dikirim ulang
    // paling cepat tiap 220 ms karena Android membuang update yang terlalu rapat.
    private fun glide(nm: NotificationManager, fromLevel: Int, fromWarmth: Int) {
        val toLevel = level
        val toWarmth = shownWarmth()
        val cells = maxOf(abs(toLevel - fromLevel), abs(toWarmth - fromWarmth)) / 10
        val steps = cells.coerceIn(1, 3)
        val gap = 220L
        fun frame(n: Int): Notification {
            val left = 1f - n / steps.toFloat()
            val k = 1f - left * left
            return Notif.build(this, toLevel, true,
                (fromLevel + (toLevel - fromLevel) * k).roundToInt(),
                (fromWarmth + (toWarmth - fromWarmth) * k).roundToInt(),
                sunFrom = fromLevel, skip = ((n - 1) * gap / Notif.MOVE_MS).toInt())
        }
        startForeground(1, frame(1))
        for (n in 2..steps) frames.postDelayed({ nm.notify(1, frame(n)) }, (n - 1) * gap)
        // setelah animasi selesai, ganti dengan tampilan diam. Dikirim dua kali untuk jaga-jaga
        val end = Notif.MOVE_MS * Notif.MOVE_FRAMES + 250L
        for (wait in longArrayOf(end, end + 600L))
            frames.postDelayed({ nm.notify(1, Notif.build(this, level)) }, wait)
    }

    // dipanggil saat izin layar penuh dinyalakan atau dicabut
    fun redraw() {
        if (!running) return
        if (DimAccess.instance == null && !Settings.canDrawOverlays(this)) {
            why = "izin dicabut"
            stopSelf()
        } else draw()
    }

    private fun draw() {
        val dim = (100 - level) / 90f
        val warmth = prefs.getInt("warmth", 40)
        val tint = if (prefs.getBoolean("warm", false)) warmth / 100f * 0.45f else 0f
        val a = 1 - (1 - dim) * (1 - tint)
        val k = if (a > 0) tint / a else 0f
        val target = if (paused) Color.TRANSPARENT
            else Color.argb((a * 255).toInt(), (255 * k).toInt(), (147 * k).toInt(), (41 * k).toInt())

        val access = DimAccess.instance
        if (access == null && !Settings.canDrawOverlays(this)) { remove(); return }
        // ukuran dilebihkan supaya tetap penuh saat layar diputar
        val m = resources.displayMetrics
        val side = maxOf(m.widthPixels, m.heightPixels) * 2
        val lp = LayoutParams(side, side,
            if (access != null) LayoutParams.TYPE_ACCESSIBILITY_OVERLAY else LayoutParams.TYPE_APPLICATION_OVERLAY,
            LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or
                LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT)
        lp.alpha = 0.8f
        lp.gravity = android.view.Gravity.CENTER
        if (Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode =
            LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (Build.VERSION.SDK_INT >= 30) lp.fitInsetsTypes = 0
        if (level == 100) lp.screenBrightness = 1f

        val wm = (access ?: this).getSystemService(WindowManager::class.java)
        // kalau mode berganti, buat ulang lapisannya
        if (shade != null && manager !== wm) remove()
        manager = wm
        val old = shade
        val view = old ?: View(access ?: this).apply { setBackgroundColor(color) }
        runCatching { if (old == null) wm.addView(view, lp) else wm.updateViewLayout(view, lp) }
            .onSuccess { shade = view; fade(view, target) }
    }

    // gelap terang berubah halus, tidak meloncat
    private fun fade(view: View, target: Int) {
        fader?.cancel()
        fader = ValueAnimator.ofArgb(color, target).apply {
            duration = 260
            addUpdateListener { color = it.animatedValue as Int; view.setBackgroundColor(color) }
            start()
        }
    }

    override fun onDestroy() {
        timer.removeCallbacksAndMessages(null)
        pauser.removeCallbacksAndMessages(null)
        frames.removeCallbacksAndMessages(null)
        asker.removeCallbacksAndMessages(null)
        asking = false
        if (live === this) History.close(this, why) // hanya kalau sempat menyala
        fader?.cancel()
        remove()
        running = false
        live = null
        prefs.edit().putBoolean("on", false).apply()
    }

    private fun remove() {
        shade?.let { runCatching { manager?.removeView(it) } }
        shade = null
    }

    override fun onBind(i: Intent?): IBinder? = null
}
