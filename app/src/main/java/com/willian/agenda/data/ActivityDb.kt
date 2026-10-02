package com.willian.agenda.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class ActivityDb private constructor(ctx: Context) :
    SQLiteOpenHelper(ctx.applicationContext, "agenda.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE $T (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "title TEXT NOT NULL, " +
                "description TEXT NOT NULL DEFAULT '', " +
                "date TEXT NOT NULL, " +
                "time TEXT NOT NULL, " +
                "repeat TEXT NOT NULL, " +
                "sound INTEGER NOT NULL DEFAULT 0, " +
                "done INTEGER NOT NULL DEFAULT 0, " +
                "done_at TEXT, " +
                "sound_uri TEXT, " +
                "sound_name TEXT)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $T ADD COLUMN sound_uri TEXT")
            db.execSQL("ALTER TABLE $T ADD COLUMN sound_name TEXT")
        }
    }

    fun all(): List<Atividade> {
        val out = mutableListOf<Atividade>()
        readableDatabase.query(T, null, null, null, null, null, "date ASC, time ASC").use { c ->
            while (c.moveToNext()) out.add(c.toAtividade())
        }
        return out
    }

    fun get(id: Long): Atividade? {
        readableDatabase.query(T, null, "id = ?", arrayOf(id.toString()), null, null, null).use { c ->
            return if (c.moveToFirst()) c.toAtividade() else null
        }
    }

    fun insert(a: Atividade): Long = writableDatabase.insert(T, null, a.toValues())

    fun update(a: Atividade) {
        writableDatabase.update(T, a.toValues(), "id = ?", arrayOf(a.id.toString()))
    }

    fun delete(id: Long) {
        writableDatabase.delete(T, "id = ?", arrayOf(id.toString()))
    }

    private fun Atividade.toValues() = ContentValues().apply {
        put("title", title)
        put("description", description)
        put("date", date.toString())
        put("time", time.toString())
        put("repeat", repeat.name)
        put("sound", if (sound) 1 else 0)
        put("done", if (done) 1 else 0)
        if (doneAt != null) put("done_at", doneAt.toString()) else putNull("done_at")
        if (soundUri != null) put("sound_uri", soundUri) else putNull("sound_uri")
        if (soundName != null) put("sound_name", soundName) else putNull("sound_name")
    }

    private fun Cursor.toAtividade() = Atividade(
        id = getLong(getColumnIndexOrThrow("id")),
        title = getString(getColumnIndexOrThrow("title")),
        description = getString(getColumnIndexOrThrow("description")) ?: "",
        date = LocalDate.parse(getString(getColumnIndexOrThrow("date"))),
        time = LocalTime.parse(getString(getColumnIndexOrThrow("time"))),
        repeat = Repeat.fromName(getString(getColumnIndexOrThrow("repeat"))),
        sound = getInt(getColumnIndexOrThrow("sound")) == 1,
        done = getInt(getColumnIndexOrThrow("done")) == 1,
        doneAt = getString(getColumnIndexOrThrow("done_at"))
            ?.takeIf { it.isNotEmpty() }
            ?.let { LocalDateTime.parse(it) },
        soundUri = getString(getColumnIndexOrThrow("sound_uri")),
        soundName = getString(getColumnIndexOrThrow("sound_name"))
    )

    companion object {
        private const val T = "activities"

        @Volatile
        private var instance: ActivityDb? = null

        fun of(ctx: Context): ActivityDb =
            instance ?: synchronized(this) {
                instance ?: ActivityDb(ctx).also { instance = it }
            }
    }
}
