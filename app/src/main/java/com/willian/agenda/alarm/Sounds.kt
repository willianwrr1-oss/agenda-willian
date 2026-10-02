package com.willian.agenda.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import com.willian.agenda.data.ActivityDb
import com.willian.agenda.data.Atividade
import java.io.File

/** Escolha e reprodução do som do alarme (padrão do app, por atividade ou do sistema). */
object Sounds {
    private const val MAX_BYTES = 25L * 1024 * 1024

    private fun sp(ctx: Context) = ctx.getSharedPreferences("sound_prefs", Context.MODE_PRIVATE)

    fun defaultUri(ctx: Context): String? = sp(ctx).getString("uri", null)
    fun defaultName(ctx: Context): String? = sp(ctx).getString("name", null)

    fun setDefault(ctx: Context, uri: String?, name: String?) {
        val e = sp(ctx).edit()
        if (uri == null) e.remove("uri").remove("name") else e.putString("uri", uri).putString("name", name)
        e.apply()
    }

    private fun systemAlarm(ctx: Context): Uri =
        RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    private val attrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun createPlayer(ctx: Context, uri: Uri, loop: Boolean): MediaPlayer? {
        val mp = MediaPlayer()
        return try {
            mp.setAudioAttributes(attrs)
            mp.setDataSource(ctx, uri)
            mp.isLooping = loop
            mp.prepare()
            mp
        } catch (e: Exception) {
            try {
                mp.release()
            } catch (_: Exception) {
            }
            null
        }
    }

    /**
     * Ordem de tentativa: som da atividade, som padrão do app, som de alarme do sistema.
     * Se um arquivo sumiu ou não abre, passa para o próximo (o alarme nunca fica mudo).
     */
    fun playerFor(ctx: Context, a: Atividade?, loop: Boolean = true): MediaPlayer? {
        val candidates = mutableListOf<Uri>()
        a?.soundUri?.let { candidates.add(Uri.parse(it)) }
        defaultUri(ctx)?.let { candidates.add(Uri.parse(it)) }
        candidates.add(systemAlarm(ctx))
        for (u in candidates) {
            val mp = createPlayer(ctx, u, loop)
            if (mp != null) return mp
        }
        return null
    }

    // ---- pré-escuta nas configurações
    private var preview: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val stopPreview = Runnable { stopPreview() }

    fun stopPreview() {
        handler.removeCallbacks(stopPreview)
        try {
            preview?.stop()
        } catch (_: Exception) {
        }
        preview?.release()
        preview = null
    }

    fun preview(ctx: Context, uri: String?) {
        stopPreview()
        val probe = Atividade(
            0, "", "", java.time.LocalDate.now(), java.time.LocalTime.now(),
            com.willian.agenda.data.Repeat.NONE, true, soundUri = uri
        )
        val mp = playerFor(ctx, probe, loop = false) ?: return
        mp.start()
        preview = mp
        handler.postDelayed(stopPreview, 6000L)
    }

    // ---- arquivos do celular: copiados para dentro do app (não dependem de permissão nem de o arquivo ficar no lugar)
    fun displayName(ctx: Context, uri: Uri): String? = try {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }

    /** Retorna (uri interna, nome) ou null se falhar ou passar de 25 MB. */
    fun importFile(ctx: Context, src: Uri): Pair<String, String>? {
        return try {
            val name = displayName(ctx, src) ?: "áudio"
            val ext = name.substringAfterLast('.', "").lowercase().takeIf { it.length in 2..5 } ?: "mp3"
            val dir = File(ctx.filesDir, "sounds")
            dir.mkdirs()
            val out = File(dir, "s${System.currentTimeMillis()}.$ext")
            val input = ctx.contentResolver.openInputStream(src) ?: return null
            input.use { i -> out.outputStream().use { o -> i.copyTo(o) } }
            if (out.length() > MAX_BYTES || out.length() == 0L) {
                out.delete()
                return null
            }
            Uri.fromFile(out).toString() to name
        } catch (_: Exception) {
            null
        }
    }

    /** Apaga cópias de áudio que nenhuma atividade nem o padrão usam mais. */
    fun cleanup(ctx: Context) {
        try {
            val used = HashSet<String>()
            ActivityDb.of(ctx).all().forEach { a -> a.soundUri?.let { used.add(it) } }
            defaultUri(ctx)?.let { used.add(it) }
            File(ctx.filesDir, "sounds").listFiles()?.forEach { f ->
                if (!used.contains(Uri.fromFile(f).toString())) f.delete()
            }
        } catch (_: Exception) {
        }
    }
}
