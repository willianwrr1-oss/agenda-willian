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
    SQLiteOpenHelper(ctx.applicationContext, "agenda.db", null, 1) {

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
                "done_at TEXT)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Sem migrações por enquanto (versão 1).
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
            ?.let { LocalDateTime.parse(it) }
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
