package com.willian.agenda.alarm

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.willian.agenda.MainActivity
import com.willian.agenda.R
import com.willian.agenda.data.Atividade
import com.willian.agenda.ui.AppTheme
import com.willian.agenda.ui.Lang
import java.time.format.DateTimeFormatter

object Notifications {
    const val CH_ALERT = "atividades_v2"        // aviso comum (som padrão de notificação)
    const val CH_ALARM = "alarme_v2"            // alarme tocado pelo serviço (canal silencioso)
    const val CH_RING = "alarme_sistema_v2"     // reserva: som de alarme tocado pelo próprio canal
    const val CH_QUIET = "aviso_discreto_v1"    // notificação silenciosa (quando o aviso na barra está desligado)

    private const val BASE = 10000

    fun notifId(activityId: Long): Int = BASE + (activityId % 100000).toInt()

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val c = Lang.wrap(ctx)
        // Remove os canais da versão anterior (as configurações de um canal não mudam depois de criado).
        listOf("atividades", "alarme", "alarme_sistema").forEach { nm.deleteNotificationChannel(it) }

        nm.createNotificationChannel(
            NotificationChannel(CH_ALERT, c.getString(R.string.notif_ch_alert_name), NotificationManager.IMPORTANCE_HIGH).apply {
                description = c.getString(R.string.notif_ch_alert_desc)
                enableVibration(false) // a vibração é feita pelo app (Vibe), com prioridade de alarme
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALARM, c.getString(R.string.notif_ch_alarm_name), NotificationManager.IMPORTANCE_HIGH).apply {
                description = c.getString(R.string.notif_ch_alarm_desc)
                setSound(null, null)
                enableVibration(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_QUIET, c.getString(R.string.notif_ch_quiet_name), NotificationManager.IMPORTANCE_LOW).apply {
                description = c.getString(R.string.notif_ch_quiet_desc)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
        )
        val audio = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        nm.createNotificationChannel(
            NotificationChannel(CH_RING, c.getString(R.string.notif_ch_ring_name), NotificationManager.IMPORTANCE_HIGH).apply {
                description = c.getString(R.string.notif_ch_ring_desc)
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), audio)
                enableVibration(false)
            }
        )
    }

    fun build(
        ctx: Context,
        a: Atividade,
        ringing: Boolean,
        channel: String,
        fullScreen: Boolean = false
    ): Notification {
        val id = notifId(a.id)
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        val openIntent = Intent(ctx, MainActivity::class.java)
        openIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        openIntent.putExtra(MainActivity.EXTRA_STOP_ALARM, true)
        val open = PendingIntent.getActivity(ctx, id, openIntent, piFlags)

        fun action(act: String, rc: Int): PendingIntent {
            val i = Intent(ctx, AlarmActionReceiver::class.java).setAction(act)
                .putExtra(AlarmScheduler.EXTRA_ID, a.id)
            return PendingIntent.getBroadcast(ctx, id * 10 + rc, i, piFlags)
        }

        val snoozeIntent = Intent(ctx, SnoozeActivity::class.java)
        snoozeIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        snoozeIntent.putExtra(AlarmScheduler.EXTRA_ID, a.id)
        val snoozePi = PendingIntent.getActivity(ctx, id * 10 + 2, snoozeIntent, piFlags)

        val c = Lang.wrap(ctx)

        // Aviso na barra desligado nas Configurações: só uma notificação discreta (o Android exige
        // uma enquanto o serviço do alarme está ativo), sem janela no topo e sem botões.
        if (!AppTheme.showNotification(ctx)) {
            return NotificationCompat.Builder(ctx, CH_QUIET)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(a.title)
                .setContentText(c.getString(R.string.notif_quiet_text))
                .setContentIntent(open)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .setOngoing(ringing)
                .setAutoCancel(!ringing)
                .setOnlyAlertOnce(true)
                .build()
        }
        val hora = a.time.format(DateTimeFormatter.ofPattern("HH:mm"))
        val timeLine = c.getString(R.string.notif_time, hora)
        val text = if (a.description.isNotBlank()) a.description else timeLine
        val big = if (a.description.isNotBlank()) a.description + "\n\n" + timeLine else text

        val b = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(a.title)
            .setContentText(text)
            .setSubText(hora)
            .setStyle(NotificationCompat.BigTextStyle().bigText(big))
            .setContentIntent(open)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (ringing) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setOngoing(ringing)
            .setAutoCancel(!ringing)
            .addAction(0, c.getString(if (ringing) R.string.notif_keep else R.string.notif_dismiss), action(AlarmActionReceiver.ACTION_STOP, 1))
            .addAction(0, c.getString(R.string.notif_snooze_action), snoozePi)
            .addAction(0, c.getString(R.string.action_done), action(AlarmActionReceiver.ACTION_DONE, 3))

        if (ringing) b.setDeleteIntent(action(AlarmActionReceiver.ACTION_STOP, 1))

        if (fullScreen) {
            // Com a tela bloqueada, abre o pop-up por cima (o Android decide se mostra ou só avisa).
            val popup = Intent(ctx, AlarmPopupActivity::class.java)
            popup.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            popup.putExtra(AlarmScheduler.EXTRA_ID, a.id)
            popup.putExtra(AlarmScheduler.EXTRA_TEST_SOUND, a.sound)
            b.setFullScreenIntent(PendingIntent.getActivity(ctx, id * 10 + 4, popup, piFlags), true)
        }
        return b.build()
    }

    @SuppressLint("MissingPermission")
    fun show(ctx: Context, a: Atividade, ringing: Boolean, channel: String) {
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) return
        if (!AppTheme.showNotification(ctx)) return
        try {
            nm.notify(notifId(a.id), build(ctx, a, ringing, channel))
        } catch (_: SecurityException) {
        }
    }
}
