package com.willian.agenda.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.willian.agenda.data.ActivityDb
import com.willian.agenda.data.Atividade
import com.willian.agenda.ui.CrashLog
import com.willian.agenda.widget.CalendarWidgetProvider

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        try {
            handle(ctx, intent)
        } catch (e: Exception) {
            CrashLog.record(ctx, e)
        }
    }

    private fun handle(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, -1L)
        val snooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZE, false)
        val isTest = id == AlarmScheduler.TEST_ID

        val a: Atividade = if (isTest) {
            AlarmScheduler.testActivity(intent.getBooleanExtra(AlarmScheduler.EXTRA_TEST_SOUND, false))
        } else {
            ActivityDb.of(ctx).get(id) ?: return
        }
        if (a.done) return

        // Agenda já a próxima ocorrência (se houver repetição). Adiamentos e testes não reagendam.
        if (!snooze && !isTest) {
            try {
                AlarmScheduler.schedule(ctx, a)
            } catch (e: Exception) {
                CrashLog.record(ctx, e)
            }
        }

        if (a.sound) {
            try {
                ContextCompat.startForegroundService(
                    ctx, Intent(ctx, AlarmService::class.java).putExtra(AlarmScheduler.EXTRA_ID, id)
                )
            } catch (e: Exception) {
                // Sistema bloqueou o serviço: aviso com som de alarme do próprio canal + vibração.
                CrashLog.record(ctx, e)
                Notifications.show(ctx, a, false, Notifications.CH_RING)
                Vibe.once(ctx)
            }
        } else {
            Notifications.show(ctx, a, false, Notifications.CH_ALERT)
            Vibe.once(ctx)
        }

        try {
            CalendarWidgetProvider.updateAll(ctx)
        } catch (_: Exception) {
        }
    }
}
