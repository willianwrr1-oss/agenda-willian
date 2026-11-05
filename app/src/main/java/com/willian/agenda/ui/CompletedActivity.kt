package com.willian.agenda.ui

import com.willian.agenda.R
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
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
        val p = AppTheme.primary(this)
        b.tvScreenTitle.setTextColor(p)
        if (AppTheme.layout(this) == 0) {
            b.cardCount.setCardBackgroundColor(p)
            b.tvCount.setTextColor(AppTheme.onColor(p))
        } else {
            b.cardCount.setCardBackgroundColor(ContextCompat.getColor(this, R.color.surface_card))
            b.tvCount.setTextColor(p)
        }
        adapter.notifyDataSetChanged()
        refresh()
    }

    private fun refresh() {
        val list = db.all()
            .filter { it.done }
            .filter { Search.matches(it, query) }
            .sortedByDescending { it.doneAt ?: LocalDateTime.MIN }
        adapter.submitList(list)
        b.tvCount.text = getString(R.string.completed_count, db.all().count { it.done })
        b.tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        b.tvEmpty.text = getString(if (query.isNotBlank()) R.string.empty_not_found else R.string.empty_completed)
    }

    private fun reopen(a: Atividade) {
        AlarmScheduler.reopen(this, a.id)
        CalendarWidgetProvider.refresh(this)
        refresh()
        Toast.makeText(this, getString(R.string.toast_reopened), Toast.LENGTH_SHORT).show()
    }

    private fun confirmDelete(a: Atividade) {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.dlg_delete_perm))
            .setMessage(a.title)
            .setPositiveButton(getString(R.string.action_delete)) { _, _ ->
                db.delete(a.id)
                refresh()
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }
}
