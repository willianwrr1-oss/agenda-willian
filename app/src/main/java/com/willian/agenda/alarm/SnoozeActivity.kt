package com.willian.agenda.alarm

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
            .setTitle("Adiar aviso por…")
            .setItems(arrayOf("5 minutos", "10 minutos", "15 minutos", "20 minutos")) { _, which ->
                val m = minutes[which]
                AlarmControl.snooze(this, id, m)
                Toast.makeText(this, "Novo aviso em $m minutos", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancelar", null)
            .setOnDismissListener { finish() }
            .show()
    }
}
