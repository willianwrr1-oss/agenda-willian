package com.willian.agenda.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.willian.agenda.widget.CalendarWidgetProvider

/** Reagenda os alarmes após reiniciar o celular, atualizar o app ou mudar hora/fuso. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        AlarmScheduler.rescheduleAll(ctx)
        CalendarWidgetProvider.updateAll(ctx)
    }
}
