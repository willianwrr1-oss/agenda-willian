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
        val testSound = intent.getBooleanExtra(AlarmScheduler.EXTRA_TEST_SOUND, false)
        val isTest = id == AlarmScheduler.TEST_ID

        val a: Atividade = if (isTest) {
            AlarmScheduler.testActivity(ctx, testSound)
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

        // O serviço mostra a notificação, toca o som (se marcado) e vibra até o usuário agir.
        try {
            ContextCompat.startForegroundService(
                ctx,
                Intent(ctx, AlarmService::class.java)
                    .putExtra(AlarmScheduler.EXTRA_ID, id)
                    .putExtra(AlarmScheduler.EXTRA_TEST_SOUND, testSound)
            )
        } catch (e: Exception) {
            // Sistema bloqueou o serviço: aviso simples (com som de alarme, se marcado) + vibração.
            CrashLog.record(ctx, e)
            Notifications.show(ctx, a, false, if (a.sound) Notifications.CH_RING else Notifications.CH_ALERT)
            Vibe.once(ctx)
        }

        // Pop-up na tela (precisa de "Exibir sobre outros apps"; sem isso, a notificação em tela cheia cobre a tela bloqueada).
        AlarmPopupActivity.launch(ctx, id, testSound)

        try {
            CalendarWidgetProvider.updateAll(ctx)
        } catch (_: Exception) {
        }
    }
}
