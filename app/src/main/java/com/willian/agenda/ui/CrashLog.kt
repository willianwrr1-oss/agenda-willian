package com.willian.agenda.ui

import android.content.Context
import java.io.File
import java.util.Date

/** Guarda o último erro do app num arquivo para podermos ver o que aconteceu. */
object CrashLog {
    private fun file(ctx: Context) = File(ctx.filesDir, "last_error.txt")

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            record(app, e)
            previous?.uncaughtException(t, e)
        }
    }

    fun record(ctx: Context, e: Throwable) {
        try {
            file(ctx).writeText(Date().toString() + "\n" + e.stackTraceToString().take(6000))
        } catch (_: Throwable) {
        }
    }

    fun last(ctx: Context): String? = try {
        val f = file(ctx)
        if (f.exists()) f.readText() else null
    } catch (_: Throwable) {
        null
    }

    fun clear(ctx: Context) {
        try {
            file(ctx).delete()
        } catch (_: Throwable) {
        }
    }
}
