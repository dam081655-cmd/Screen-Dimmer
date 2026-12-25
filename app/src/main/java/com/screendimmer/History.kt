package com.screendimmer

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

// Database riwayat pemakaian (SQLite bawaan Android, hanya tersimpan di HP).
class History private constructor(c: Context) : SQLiteOpenHelper(c, "dimmer.db", null, 1) {
    // ended = 0 artinya sesi masih berjalan, seen = terakhir kali diketahui masih nyala
    data class Session(val started: Long, val ended: Long, val seen: Long,
                       val level: Int, val warmth: Int, val how: String)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE sessions(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            started INTEGER NOT NULL,
            ended INTEGER NOT NULL DEFAULT 0,
            seen INTEGER NOT NULL,
            level INTEGER NOT NULL,
            warmth INTEGER NOT NULL,
            how TEXT NOT NULL DEFAULT '')""")
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {}

    companion object {
        private const val KEEP = 200
        private var db: History? = null

        private fun get(c: Context) = db ?: History(c.applicationContext).also { db = it }

        // database bermasalah tidak boleh membuat peredup ikut mati
        private fun write(c: Context, job: (SQLiteDatabase) -> Unit) {
            runCatching { job(get(c).writableDatabase) }
        }

        // buka sesi baru, atau perbarui sesi yang sedang berjalan
        fun note(c: Context, level: Int, warmth: Int) = write(c) { d ->
            val now = System.currentTimeMillis()
            val v = ContentValues().apply {
                put("seen", now); put("level", level); put("warmth", warmth)
            }
            if (d.update("sessions", v, "ended = 0", null) == 0) {
                v.put("started", now)
                d.insert("sessions", null, v)
                d.execSQL("DELETE FROM sessions WHERE id NOT IN " +
                    "(SELECT id FROM sessions ORDER BY id DESC LIMIT $KEEP)")
            }
        }

        fun close(c: Context, how: String) = write(c) { d ->
            val now = System.currentTimeMillis()
            val v = ContentValues().apply { put("ended", now); put("seen", now); put("how", how) }
            d.update("sessions", v, "ended = 0", null)
        }

        // sesi lama yang tidak sempat ditutup (aplikasi dimatikan paksa atau HP restart)
        fun closeStale(c: Context) = write(c) { d ->
            d.execSQL("UPDATE sessions SET ended = seen, how = 'terputus' WHERE ended = 0")
        }

        fun recent(c: Context, limit: Int = 30): List<Session> = runCatching {
            get(c).readableDatabase.rawQuery(
                "SELECT started, ended, seen, level, warmth, how FROM sessions ORDER BY id DESC LIMIT $limit",
                null).use { q ->
                buildList {
                    while (q.moveToNext()) add(Session(q.getLong(0), q.getLong(1), q.getLong(2),
                        q.getInt(3), q.getInt(4), q.getString(5)))
                }
            }
        }.getOrDefault(emptyList())

        // total lama nyala sejak waktu tertentu, dalam milidetik
        fun totalSince(c: Context, from: Long): Long = runCatching {
            val now = System.currentTimeMillis()
            get(c).readableDatabase.rawQuery(
                "SELECT SUM(MAX(0, (CASE WHEN ended = 0 THEN $now ELSE ended END) - MAX(started, $from))) FROM sessions",
                null).use { q -> if (q.moveToFirst()) q.getLong(0) else 0L }
        }.getOrDefault(0L)

        // sesi yang sedang berjalan tidak ikut dihapus
        fun clear(c: Context) = write(c) { it.delete("sessions", "ended != 0", null) }
    }
}
