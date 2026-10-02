package com.willian.agenda.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.willian.agenda.ActivityAdapter
import com.willian.agenda.alarm.AlarmScheduler
import com.willian.agenda.data.ActivityDb
import com.willian.agenda.data.Atividade
import com.willian.agenda.data.Search
import com.willian.agenda.databinding.ActivityCompletedBinding
import com.willian.agenda.widget.CalendarWidgetProvider
import java.time.LocalDateTime

/** Atividades concluídas, da mais recente para a mais antiga, com busca. */
class CompletedActivity : AppCompatActivity() {

    private lateinit var b: ActivityCompletedBinding
    private lateinit var db: ActivityDb
    private lateinit var adapter: ActivityAdapter
    private var query = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityCompletedBinding.inflate(layoutInflater)
        setContentView(b.root)
        db = ActivityDb.of(this)

        adapter = ActivityAdapter(
            completed = true,
            onClick = { },
            onAction = { reopen(it) },
            onDelete = { confirmDelete(it) }
        )
        b.rvList.layoutManager = LinearLayoutManager(this)
        b.rvList.adapter = adapter

        b.btnBack.setOnClickListener { finish() }
        b.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, bf: Int, c: Int) {}
            override fun afterTextChanged(e: Editable?) {
                query = e?.toString() ?: ""
                refresh()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        b.tvScreenTitle.setTextColor(AppTheme.primary(this))
        refresh()
    }

    private fun refresh() {
        val list = db.all()
            .filter { it.done }
            .filter { Search.matches(it, query) }
            .sortedByDescending { it.doneAt ?: LocalDateTime.MIN }
        adapter.submitList(list)
        b.tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        b.tvEmpty.text = if (query.isNotBlank()) "Nada encontrado para a busca." else "Nenhuma atividade finalizada ainda."
    }

    private fun reopen(a: Atividade) {
        AlarmScheduler.reopen(this, a.id)
        CalendarWidgetProvider.updateAll(this)
        refresh()
        Toast.makeText(this, "Atividade reaberta", Toast.LENGTH_SHORT).show()
    }

    private fun confirmDelete(a: Atividade) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Excluir definitivamente?")
            .setMessage(a.title)
            .setPositiveButton("Excluir") { _, _ ->
                db.delete(a.id)
                refresh()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}
