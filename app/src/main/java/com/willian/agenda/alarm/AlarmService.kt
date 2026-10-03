package com.willian.agenda.alarm

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaPlayer
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Vibrator
import androidx.core.app.ServiceCompat
import com.willian.agenda.data.ActivityDb
import com.willian.agenda.data.Atividade
import com.willian.agenda.ui.CrashLog

/**
 * Mantém o aviso ativo: notificação fixa com Manter / Adiar… / Concluir, vibração contínua
 * até o usuário agir e, se a atividade tiver "Tocar Som", o som por 60 s.
 */
class AlarmService : Service() {

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())
    private var current: Atividade? = null

    /** O som para depois de 60 s; a vibração continua. */
    private val soundStop = Runnable { releasePlayer() }

    /** Limite de segurança (30 min) para o celular não vibrar para sempre se ficar esquecido. */
    private val safetyStop = Runnable {
        val a = current
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        if (a != null) Notifications.show(this, a, false, Notifications.CH_ALERT)
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getLongExtra(AlarmScheduler.EXTRA_ID, -1L) ?: -1L
        val a: Atividade? = if (id == AlarmScheduler.TEST_ID) {
            AlarmScheduler.testActivity(this, intent?.getBooleanExtra(AlarmScheduler.EXTRA_TEST_SOUND, true) ?: true)
        } else {
            ActivityDb.of(this).get(id)
        }
        if (a == null || a.done) {
            stopSelf()
            return START_NOT_STICKY
        }
        current = a

        // Com som: canal silencioso (o som é tocado pelo serviço). Sem som: som padrão de notificação.
        val channel = if (a.sound) Notifications.CH_ALARM else Notifications.CH_ALERT
        try {
            ServiceCompat.startForeground(
                this, Notifications.notifId(a.id),
                Notifications.build(this, a, true, channel, fullScreen = true),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } catch (e: Exception) {
            CrashLog.record(this, e)
            Notifications.show(this, a, false, if (a.sound) Notifications.CH_RING else Notifications.CH_ALERT)
            Vibe.once(this)
            stopSelf()
            return START_NOT_STICKY
        }

        handler.removeCallbacks(soundStop)
        handler.removeCallbacks(safetyStop)
        releasePlayer()
        stopVibration()

        if (a.sound) {
            startSound()
            handler.postDelayed(soundStop, 60_000L)
        }
        vibrator = Vibe.loop(this)
        handler.postDelayed(safetyStop, 30 * 60_000L)
        return START_NOT_STICKY
    }

    private fun startSound() {
        try {
            val mp = Sounds.playerFor(this, current, loop = true)
            mp?.start()
            player = mp
        } catch (e: Exception) {
            CrashLog.record(this, e)
            player = null
        }
    }

    private fun releasePlayer() {
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        player?.release()
        player = null
    }

    private fun stopVibration() {
        vibrator?.cancel()
        vibrator = null
    }

    override fun onDestroy() {
        handler.removeCallbacks(soundStop)
        handler.removeCallbacks(safetyStop)
        releasePlayer()
        stopVibration()
        super.onDestroy()
    }
}
