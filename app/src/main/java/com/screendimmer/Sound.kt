package com.screendimmer

import android.content.Context
import android.media.*
import android.os.SystemClock
import kotlin.math.*

// Bunyi pendek dibuat dari kode, tanpa file audio.
object Sound {
    private const val RATE = 22050
    private val cache = HashMap<String, AudioTrack>()
    private var last = 0L

    fun play(c: Context, name: String) {
        if (!c.getSharedPreferences("s", Context.MODE_PRIVATE).getBoolean("sound", true)) return
        // diam kalau HP mode senyap atau getar
        if (c.getSystemService(AudioManager::class.java).ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val now = SystemClock.uptimeMillis()
        if (name == "tap" && now - last < 70) return
        last = now
        runCatching {
            val t = cache.getOrPut(name) { make(name) }
            t.stop()
            t.reloadStaticData()
            t.play()
        }
    }

    private fun make(name: String): AudioTrack {
        val notes = when (name) {
            "on" -> floatArrayOf(523f, 659f, 988f)
            "off" -> floatArrayOf(784f, 523f, 392f)
            "intro" -> floatArrayOf(392f, 523f, 659f, 784f)
            "pick" -> floatArrayOf(740f, 988f)
            else -> floatArrayOf(880f)
        }
        val len = RATE * (if (name == "tap") 45 else 80) / 1000
        val data = ShortArray(notes.size * len)
        for (i in data.indices) {
            val x = (i % len).toFloat() / len
            val env = min(1f, x * 12) * (1 - x) * (1 - x)
            data[i] = (sin(2 * PI * notes[i / len] * i / RATE) * env * 9000).toInt().toShort()
        }
        val use = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        return AudioTrack.Builder().setAudioAttributes(use).setAudioFormat(format)
            .setBufferSizeInBytes(data.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
            .apply { write(data, 0, data.size) }
    }
}
