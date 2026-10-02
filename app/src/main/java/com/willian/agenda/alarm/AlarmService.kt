package com.willian.agenda.alarm

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Vibrator
import androidx.core.app.ServiceCompat
import com.willian.agenda.data.ActivityDb
import com.willian.agenda.data.Atividade
import com.willian.agenda.ui.CrashLog

/** Toca o som de alarme (em loop, até 60 s) e vibra, com notificação Parar / Adiar… / Concluir. */
class AlarmService : Service() {

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())
    private var current: Atividade? = null

    private val autoStop = Runnable {
        val a = current
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        if (a != null) Notifications.show(this, a, false, Notifications.CH_ALERT)
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getLongExtra(AlarmScheduler.EXTRA_ID, -1L) ?: -1L
        val a: Atividade? = if (id == AlarmScheduler.TEST_ID) {
            AlarmScheduler.testActivity(true)
        } else {
            ActivityDb.of(this).get(id)
        }
        if (a == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        current = a

        try {
            ServiceCompat.startForeground(
                this, Notifications.notifId(a.id),
                Notifications.build(this, a, true, Notifications.CH_ALARM),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } catch (e: Exception) {
            CrashLog.record(this, e)
            Notifications.show(this, a, false, Notifications.CH_RING)
            Vibe.once(this)
            stopSelf()
            return START_NOT_STICKY
        }

        stopSound()
        startSound()
        vibrator = Vibe.loop(this)
        handler.removeCallbacks(autoStop)
        handler.postDelayed(autoStop, 60_000L)
        return START_NOT_STICKY
    }

    private fun startSound() {
        try {
            val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            mp.setDataSource(this, uri)
            mp.isLooping = true
            mp.prepare()
            mp.start()
            player = mp
        } catch (e: Exception) {
            CrashLog.record(this, e)
            player = null
        }
    }

    private fun stopSound() {
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        player?.release()
        player = null
        vibrator?.cancel()
        vibrator = null
    }

    override fun onDestroy() {
        handler.removeCallbacks(autoStop)
        stopSound()
        super.onDestroy()
    }
}
