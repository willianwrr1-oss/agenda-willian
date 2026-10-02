package com.willian.agenda.alarm

import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.willian.agenda.widget.CalendarWidgetProvider

/** Ações do usuário sobre um alarme que está tocando/vibrando (notificação ou pop-up). */
object AlarmControl {

    /** Para som, vibração, notificação e pop-up. */
    fun stop(ctx: Context, id: Long) {
        ctx.stopService(Intent(ctx, AlarmService::class.java))
        NotificationManagerCompat.from(ctx).cancel(Notifications.notifId(id))
        AlarmPopupActivity.closeIfOpen()
    }

    /** Novo aviso daqui a [minutes] minutos. */
    fun snooze(ctx: Context, id: Long, minutes: Int) {
        stop(ctx, id)
        AlarmScheduler.snooze(ctx, id, minutes)
    }

    /** Conclui: sai da lista inicial e vai para "Finalizadas". */
    fun complete(ctx: Context, id: Long) {
        stop(ctx, id)
        AlarmScheduler.complete(ctx, id)
        try {
            CalendarWidgetProvider.refresh(ctx)
        } catch (_: Exception) {
        }
    }

    /** Mantém na lista inicial, sem agendar nova data. */
    fun keep(ctx: Context, id: Long) = stop(ctx, id)
}
