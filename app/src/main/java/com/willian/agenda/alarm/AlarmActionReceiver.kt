package com.willian.agenda.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.willian.agenda.widget.CalendarWidgetProvider

class AlarmActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, -1L)
        ctx.stopService(Intent(ctx, AlarmService::class.java))
        NotificationManagerCompat.from(ctx).cancel(Notifications.notifId(id))
        if (intent.action == ACTION_DONE) {
            AlarmScheduler.complete(ctx, id)
            CalendarWidgetProvider.updateAll(ctx)
        }
    }

    companion object {
        const val ACTION_STOP = "com.willian.agenda.ACTION_STOP"
        const val ACTION_DONE = "com.willian.agenda.ACTION_DONE"
    }
}
