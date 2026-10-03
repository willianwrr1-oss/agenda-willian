package com.willian.agenda.alarm

import com.willian.agenda.R
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Janelinha aberta pelo botão "Adiar…" da notificação: 5, 10, 15 ou 20 minutos. */
class SnoozeActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, -1L)
        val minutes = intArrayOf(5, 10, 15, 20)

        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.snooze_title))
            .setItems(minutes.map { getString(R.string.minutes_n, it) }.toTypedArray()) { _, which ->
                val m = minutes[which]
                AlarmControl.snooze(this, id, m)
                Toast.makeText(this, getString(R.string.toast_snoozed, m), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .setOnDismissListener { finish() }
            .show()
    }
}
