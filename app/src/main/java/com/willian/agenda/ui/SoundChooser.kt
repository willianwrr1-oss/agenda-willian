package com.willian.agenda.ui

import com.willian.agenda.R
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.IntentCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.willian.agenda.alarm.Sounds

/**
 * Janela para escolher o som: toque do sistema, arquivo de áudio do celular ou padrão.
 * Crie como propriedade da Activity (precisa registrar os seletores antes de a tela iniciar).
 */
class SoundChooser(private val act: ComponentActivity) {

    private var callback: ((String?, String?) -> Unit)? = null

    private val filePicker =
        act.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) importAsync(uri)
        }

    private val ringtonePicker =
        act.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
            val data = res.data
            if (res.resultCode == Activity.RESULT_OK && data != null) {
                val uri = IntentCompat.getParcelableExtra(
                    data, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java
                )
                if (uri != null) {
                    val title = try {
                        RingtoneManager.getRingtone(act, uri)?.getTitle(act)
                    } catch (_: Exception) {
                        null
                    }
                    callback?.invoke(uri.toString(), title ?: act.getString(R.string.sound_system_default_title))
                }
            }
        }

    fun show(defaultLabel: String, onPicked: (uri: String?, name: String?) -> Unit) {
        callback = onPicked
        MaterialAlertDialogBuilder(act)
            .setTitle(act.getString(R.string.set_sound_title))
            .setItems(
                arrayOf(act.getString(R.string.sc_system), act.getString(R.string.sc_file), defaultLabel)
            ) { _, which ->
                when (which) {
                    0 -> {
                        val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                        i.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                        i.putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, act.getString(R.string.sc_pick_title))
                        i.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                        i.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        ringtonePicker.launch(i)
                    }
                    1 -> filePicker.launch(arrayOf("audio/*"))
                    else -> onPicked(null, null)
                }
            }
            .setNegativeButton(act.getString(R.string.action_cancel), null)
            .show()
    }

    private fun importAsync(uri: Uri) {
        Toast.makeText(act, act.getString(R.string.sc_copying), Toast.LENGTH_SHORT).show()
        Thread {
            val r = Sounds.importFile(act.applicationContext, uri)
            act.runOnUiThread {
                if (r != null) {
                    callback?.invoke(r.first, r.second)
                } else {
                    Toast.makeText(act, act.getString(R.string.sc_error), Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }
}
