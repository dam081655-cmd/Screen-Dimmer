package com.screendimmer

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings

// Mengingat izin yang sedang ditunggu, supaya bisa otomatis kembali ke aplikasi.
object Permit {
    private fun prefs(c: Context) = c.getSharedPreferences("s", Context.MODE_PRIVATE)

    fun wait(c: Context, kind: String) = prefs(c).edit()
        .putString("pending", kind).putLong("pendingAt", System.currentTimeMillis()).apply()

    // permintaan lama (lebih dari 5 menit) dianggap batal
    fun pending(c: Context): String? = prefs(c).getString("pending", null)
        ?.takeIf { System.currentTimeMillis() - prefs(c).getLong("pendingAt", 0) < 300_000 }

    fun clear(c: Context) = prefs(c).edit().remove("pending").apply()

    fun back(c: Context) {
        runCatching {
            c.startActivity(Intent(c, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
    }

    fun accessEnabled(c: Context): Boolean {
        val me = ComponentName(c, DimAccess::class.java)
        return Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.split(':')?.any { ComponentName.unflattenFromString(it) == me } == true
    }
}
