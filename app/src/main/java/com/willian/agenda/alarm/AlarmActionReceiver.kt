package com.willian.agenda.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Botões da notificação: Manter (para o alarme e mantém na lista) e Concluir. */
class AlarmActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, -1L)
        if (intent.action == ACTION_DONE) AlarmControl.complete(ctx, id) else AlarmControl.keep(ctx, id)
    }

    companion object {
        const val ACTION_STOP = "com.willian.agenda.ACTION_STOP"
        const val ACTION_DONE = "com.willian.agenda.ACTION_DONE"
    }
}
