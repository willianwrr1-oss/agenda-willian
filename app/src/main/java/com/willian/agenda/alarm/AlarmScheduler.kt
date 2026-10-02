package com.willian.agenda.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.willian.agenda.MainActivity
import com.willian.agenda.data.ActivityDb
import com.willian.agenda.data.Atividade
import com.willian.agenda.data.Schedule
import java.time.LocalDateTime
import java.time.ZoneId

object AlarmScheduler {
    const val ACTION_FIRE = "com.willian.agenda.ACTION_FIRE"
    const val EXTRA_ID = "activity_id"
    const val EXTRA_SNOOZE = "snooze"
    const val TEST_ID = -1L

    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun firePi(ctx: Context, id: Long, snooze: Boolean): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_FIRE)
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_SNOOZE, snooze)
        val rc = (id % 1_000_000).toInt() + if (snooze) 1_000_000 else 0
        return PendingIntent.getBroadcast(ctx, rc, intent, FLAGS)
    }

    private fun showPi(ctx: Context): PendingIntent =
        PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), FLAGS)

    private fun am(ctx: Context): AlarmManager = ctx.getSystemService(AlarmManager::class.java)

    /** Agenda (ou reagenda) a próxima ocorrência. Retorna false se não há próxima. */
    fun schedule(ctx: Context, a: Atividade): Boolean {
        val next = if (a.done) null else Schedule.next(a, LocalDateTime.now())
        if (next == null) {
            am(ctx).cancel(firePi(ctx, a.id, false))
            return false
        }
        val millis = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // setAlarmClock: dispara no horário exato, atravessa o modo Soneca (Doze)
        // e não exige a permissão de "alarmes exatos".
        am(ctx).setAlarmClock(AlarmManager.AlarmClockInfo(millis, showPi(ctx)), firePi(ctx, a.id, false))
        return true
    }

    fun cancel(ctx: Context, id: Long) {
        am(ctx).cancel(firePi(ctx, id, false))
        am(ctx).cancel(firePi(ctx, id, true))
    }

    fun snooze(ctx: Context, id: Long, minutes: Int) {
        val a = ActivityDb.of(ctx).get(id)
        if (a == null || a.done) return
        val millis = System.currentTimeMillis() + minutes * 60_000L
        am(ctx).setAlarmClock(AlarmManager.AlarmClockInfo(millis, showPi(ctx)), firePi(ctx, id, true))
    }

    /** Marca como concluída, cancela alarmes futuros e move para "Finalizadas". */
    fun complete(ctx: Context, id: Long) {
        val db = ActivityDb.of(ctx)
        val a = db.get(id) ?: return
        db.update(a.copy(done = true, doneAt = LocalDateTime.now()))
        cancel(ctx, id)
    }

    fun reopen(ctx: Context, id: Long) {
        val db = ActivityDb.of(ctx)
        val a = db.get(id) ?: return
        val r = a.copy(done = false, doneAt = null)
        db.update(r)
        schedule(ctx, r)
    }

    fun rescheduleAll(ctx: Context) {
        ActivityDb.of(ctx).all().forEach { schedule(ctx, it) }
    }
}
