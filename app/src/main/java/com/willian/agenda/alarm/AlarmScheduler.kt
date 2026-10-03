package com.willian.agenda.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.willian.agenda.MainActivity
import com.willian.agenda.R
import com.willian.agenda.data.ActivityDb
import com.willian.agenda.data.Atividade
import com.willian.agenda.data.Schedule
import com.willian.agenda.ui.Lang
import com.willian.agenda.data.Repeat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object AlarmScheduler {
    const val ACTION_FIRE = "com.willian.agenda.ACTION_FIRE"
    const val EXTRA_ID = "activity_id"
    const val EXTRA_SNOOZE = "snooze"
    const val EXTRA_TEST_SOUND = "test_sound"
    const val TEST_ID = -1L

    fun testActivity(ctx: Context, sound: Boolean): Atividade {
        val c = Lang.wrap(ctx)
        return Atividade(
            TEST_ID,
            c.getString(if (sound) R.string.test_alarm_title else R.string.test_alert_title),
            c.getString(R.string.test_body),
            LocalDate.now(), LocalTime.now(), Repeat.NONE, sound
        )
    }

    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun firePi(ctx: Context, id: Long, snooze: Boolean, testSound: Boolean = false): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_FIRE)
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_SNOOZE, snooze)
            .putExtra(EXTRA_TEST_SOUND, testSound)
        val rc = (id % 1_000_000).toInt() + if (snooze) 1_000_000 else 0
        return PendingIntent.getBroadcast(ctx, rc, intent, FLAGS)
    }

    private fun showPi(ctx: Context): PendingIntent =
        PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), FLAGS)

    private fun am(ctx: Context): AlarmManager = ctx.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am(ctx).canScheduleExactAlarms()

    /** Alarme exato; se o sistema recusar a permissão, cai para um alarme aproximado em vez de travar o app. */
    private fun setClock(ctx: Context, millis: Long, pi: PendingIntent) {
        try {
            am(ctx).setAlarmClock(AlarmManager.AlarmClockInfo(millis, showPi(ctx)), pi)
        } catch (e: SecurityException) {
            am(ctx).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        }
    }

    /** Teste do caminho completo (agendador, receptor, notificação, som e vibração). */
    fun scheduleTest(ctx: Context, seconds: Int, sound: Boolean) {
        setClock(ctx, System.currentTimeMillis() + seconds * 1000L, firePi(ctx, TEST_ID, false, sound))
    }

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
        setClock(ctx, millis, firePi(ctx, a.id, false))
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
        setClock(ctx, millis, firePi(ctx, id, true))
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
