package com.willian.agenda.alarm

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Vibração própria do app. Usa o "uso" ALARM, que o Android respeita mesmo com o app
 * em segundo plano (vibrações sem esse atributo costumam ser ignoradas).
 */
object Vibe {
    private val attrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun vibrator(ctx: Context): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            ctx.getSystemService(Vibrator::class.java)
        }
    } catch (_: Exception) {
        null
    }

    /** Padrão curto (3 pulsos) para avisos sem alarme. */
    @Suppress("DEPRECATION")
    fun once(ctx: Context) {
        try {
            val v = vibrator(ctx) ?: return
            if (!v.hasVibrator()) return
            v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 250, 500, 250, 500), -1), attrs)
        } catch (_: Exception) {
        }
    }

    /** Vibração contínua enquanto o alarme toca; chame cancel() no retorno para parar. */
    @Suppress("DEPRECATION")
    fun loop(ctx: Context): Vibrator? {
        return try {
            val v = vibrator(ctx) ?: return null
            if (!v.hasVibrator()) return null
            v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 400), 0), attrs)
            v
        } catch (_: Exception) {
            null
        }
    }
}
