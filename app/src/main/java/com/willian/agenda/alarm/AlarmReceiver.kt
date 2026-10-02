package com.willian.agenda.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.willian.agenda.data.ActivityDb
import com.willian.agenda.widget.CalendarWidgetProvider

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, -1L)
        val snooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZE, false)
        val a = ActivityDb.of(ctx).get(id) ?: return
        if (a.done) return

        // Agenda já a próxima ocorrência (se houver repetição). Adiamentos não reagendam.
        if (!snooze) AlarmScheduler.schedule(ctx, a)

        if (a.sound) {
            try {
                ContextCompat.startForegroundService(
                    ctx, Intent(ctx, AlarmService::class.java).putExtra(AlarmScheduler.EXTRA_ID, id)
                )
            } catch (e: Exception) {
                // Sistema bloqueou o serviço: usa o canal com som de alarme como reserva.
                Notifications.show(ctx, a, false, Notifications.CH_RING)
            }
        } else {
            Notifications.show(ctx, a, false, Notifications.CH_ALERT)
        }
        CalendarWidgetProvider.updateAll(ctx)
    }
}
