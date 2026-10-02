package com.willian.agenda

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.ArrayAdapter
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.willian.agenda.alarm.AlarmScheduler
import com.willian.agenda.alarm.AlarmService
import com.willian.agenda.data.ActivityDb
import com.willian.agenda.data.Atividade
import com.willian.agenda.data.Repeat
import com.willian.agenda.data.Schedule
import com.willian.agenda.data.Search
import com.willian.agenda.databinding.ActivityMainBinding
import com.willian.agenda.ui.AppTheme
import com.willian.agenda.ui.CompletedActivity
import com.willian.agenda.ui.SettingsActivity
import com.willian.agenda.widget.CalendarWidgetProvider
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private lateinit var db: ActivityDb
    private lateinit var adapter: ActivityAdapter

    private var selDate: LocalDate = LocalDate.now()
    private var selTime: LocalTime = LocalTime.now()
    private var editing: Atividade? = null
    private var filterDate: LocalDate? = null
    private var query: String = ""

    private val pt = Locale("pt", "BR")
    private val fWhen = DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy 'às' HH:mm", pt)
    private val fDate = DateTimeFormatter.ofPattern("dd/MM/yyyy", pt)

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        db = ActivityDb.of(this)

        suggestDateTime()

        b.spRepeat.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, Repeat.values().map { it.label }
        )

        adapter = ActivityAdapter(
            completed = false,
            onClick = { startEdit(it) },
            onAction = { complete(it) },
            onDelete = { confirmDelete(it) }
        )
        b.rvList.layoutManager = LinearLayoutManager(this)
        b.rvList.adapter = adapter
        b.rvList.isNestedScrollingEnabled = false

        b.btnDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, y, m, d -> selDate = LocalDate.of(y, m + 1, d); updateWhen() },
                selDate.year, selDate.monthValue - 1, selDate.dayOfMonth
            ).show()
        }
        b.btnTime.setOnClickListener {
            TimePickerDialog(
                this,
                { _, h, m -> selTime = LocalTime.of(h, m); updateWhen() },
                selTime.hour, selTime.minute, true
            ).show()
        }
        b.btnAdd.setOnClickListener { save() }
        b.btnCancelEdit.setOnClickListener { clearForm() }
        b.btnClearFilter.setOnClickListener { filterDate = null; refresh() }
        b.btnFinished.setOnClickListener { startActivity(Intent(this, CompletedActivity::class.java)) }
        b.btnMenu.setOnClickListener { showMenu() }
        b.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, bf: Int, c: Int) {}
            override fun afterTextChanged(e: Editable?) {
                query = e?.toString() ?: ""
                refresh()
            }
        })

        updateWhen()
        refresh()
        handleIntent(intent)
        askNotificationPermission()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        applyColors()
        refresh()
    }

    private fun applyColors() {
        val p = AppTheme.primary(this)
        val s = AppTheme.secondary(this)
        b.tvAppTitle.setTextColor(p)
        b.ivCalendar.imageTintList = ColorStateList.valueOf(p)
        AppTheme.tintButton(b.btnAdd, p)
        AppTheme.tintButton(b.btnDate, s)
        AppTheme.tintButton(b.btnTime, s)
        b.cbSound.buttonTintList = ColorStateList.valueOf(p)
        b.btnFinished.setTextColor(p)
        b.btnFinished.strokeColor = ColorStateList.valueOf(p)
        b.btnClearFilter.setTextColor(p)
        adapter.notifyDataSetChanged()
    }

    private fun suggestDateTime() {
        val dt = LocalDateTime.now().plusHours(1).withMinute(0).withSecond(0).withNano(0)
        selDate = dt.toLocalDate()
        selTime = dt.toLocalTime()
    }

    private fun handleIntent(i: Intent?) {
        if (i == null) return
        i.getStringExtra(EXTRA_DATE)?.let {
            filterDate = try { LocalDate.parse(it) } catch (_: Exception) { null }
            i.removeExtra(EXTRA_DATE)
            refresh()
        }
        if (i.getBooleanExtra(EXTRA_STOP_ALARM, false)) {
            stopService(Intent(this, AlarmService::class.java))
            i.removeExtra(EXTRA_STOP_ALARM)
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun updateWhen() {
        b.tvWhen.text = LocalDateTime.of(selDate, selTime).format(fWhen)
    }

    private fun save() {
        val title = b.etTitle.text.toString().trim()
        if (title.isEmpty()) {
            b.etTitle.error = "Informe o nome da atividade"
            b.etTitle.requestFocus()
            return
        }
        val base = Atividade(
            id = editing?.id ?: 0L,
            title = title,
            description = b.etDesc.text.toString().trim(),
            date = selDate,
            time = selTime,
            repeat = Repeat.values()[b.spRepeat.selectedItemPosition],
            sound = b.cbSound.isChecked
        )
        val saved = if (editing == null) {
            base.copy(id = db.insert(base))
        } else {
            db.update(base)
            base
        }
        val scheduled = AlarmScheduler.schedule(this, saved)
        Toast.makeText(
            this,
            if (scheduled) "Atividade salva. Aviso agendado!" else "Salva, mas o horário já passou (sem aviso).",
            Toast.LENGTH_LONG
        ).show()
        clearForm()
        refresh()
        CalendarWidgetProvider.updateAll(this)
    }

    private fun startEdit(a: Atividade) {
        editing = a
        b.etTitle.setText(a.title)
        b.etDesc.setText(a.description)
        selDate = a.date
        selTime = a.time
        b.cbSound.isChecked = a.sound
        b.spRepeat.setSelection(a.repeat.ordinal)
        b.btnAdd.text = "Salvar alterações"
        b.btnCancelEdit.visibility = View.VISIBLE
        updateWhen()
        b.scrollView.smoothScrollTo(0, 0)
    }

    private fun clearForm() {
        editing = null
        b.etTitle.setText("")
        b.etTitle.error = null
        b.etDesc.setText("")
        b.cbSound.isChecked = false
        b.spRepeat.setSelection(0)
        suggestDateTime()
        b.btnAdd.text = "+ Adicionar Atividade"
        b.btnCancelEdit.visibility = View.GONE
        updateWhen()
    }

    private fun complete(a: Atividade) {
        fun doIt() {
            AlarmScheduler.complete(this, a.id)
            if (editing?.id == a.id) clearForm()
            refresh()
            CalendarWidgetProvider.updateAll(this)
            Toast.makeText(this, "Atividade concluída", Toast.LENGTH_SHORT).show()
        }
        if (a.repeat != Repeat.NONE) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Concluir atividade?")
                .setMessage("\"${a.title}\" se repete (${a.repeat.label.lowercase(pt)}). Concluir encerra todas as próximas repetições.")
                .setPositiveButton("Concluir") { _, _ -> doIt() }
                .setNegativeButton("Cancelar", null)
                .show()
        } else {
            doIt()
        }
    }

    private fun confirmDelete(a: Atividade) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Excluir atividade?")
            .setMessage(a.title)
            .setPositiveButton("Excluir") { _, _ ->
                AlarmScheduler.cancel(this, a.id)
                db.delete(a.id)
                if (editing?.id == a.id) clearForm()
                refresh()
                CalendarWidgetProvider.updateAll(this)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    /** Pendentes, da mais próxima (ou atrasada) para a mais distante. */
    private fun refresh() {
        val now = LocalDateTime.now()
        val f = filterDate
        var list = db.all().filter { !it.done }
        if (f != null) list = list.filter { Schedule.occursOn(it, f) }
        if (query.isNotBlank()) list = list.filter { Search.matches(it, query) }

        val sorted = list.sortedBy { Schedule.next(it, now) ?: LocalDateTime.of(it.date, it.time) }
        adapter.submitList(sorted)

        b.filterBar.visibility = if (f != null) View.VISIBLE else View.GONE
        if (f != null) b.tvFilter.text = "Mostrando o dia ${f.format(fDate)}"
        b.tvEmpty.visibility = if (sorted.isEmpty()) View.VISIBLE else View.GONE
        b.tvEmpty.text = when {
            query.isNotBlank() -> "Nada encontrado para a busca."
            f != null -> "Nenhuma atividade neste dia."
            else -> "Nenhuma atividade pendente."
        }
    }

    private fun showMenu() {
        val popup = PopupMenu(this, b.btnMenu)
        popup.menu.add(0, 1, 0, "Atividades finalizadas")
        popup.menu.add(0, 2, 1, "Configurações")
        popup.setOnMenuItemClickListener {
            when (it.itemId) {
                1 -> startActivity(Intent(this, CompletedActivity::class.java))
                2 -> startActivity(Intent(this, SettingsActivity::class.java))
            }
            true
        }
        popup.show()
    }

    companion object {
        const val EXTRA_DATE = "extra_date"
        const val EXTRA_STOP_ALARM = "extra_stop_alarm"
    }
}
