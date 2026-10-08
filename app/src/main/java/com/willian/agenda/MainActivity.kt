package com.willian.agenda

import com.willian.agenda.ui.Lang
import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.core.app.NotificationManagerCompat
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
import com.willian.agenda.alarm.AlarmPopupActivity
import com.willian.agenda.alarm.AlarmScheduler
import com.willian.agenda.alarm.AlarmService
import com.willian.agenda.alarm.Sounds
import com.willian.agenda.data.ActivityDb
import com.willian.agenda.data.Atividade
import com.willian.agenda.data.Repeat
import com.willian.agenda.data.Schedule
import com.willian.agenda.data.Search
import com.willian.agenda.databinding.ActivityMainBinding
import com.willian.agenda.ui.AppTheme
import com.willian.agenda.ui.CompletedActivity
import com.willian.agenda.ui.CrashLog
import com.willian.agenda.ui.SoundChooser
import com.willian.agenda.ui.SettingsActivity
import com.willian.agenda.ui.WebPageActivity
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
    private var fixPermAction: (() -> Unit)? = null
    private var selSoundUri: String? = null
    private var selSoundName: String? = null
    private val soundChooser = SoundChooser(this)

    private val loc: java.util.Locale get() = Lang.locale(this)
    private val fWhen: DateTimeFormatter get() = DateTimeFormatter.ofPattern(getString(R.string.fmt_when), loc)
    private val fDate: DateTimeFormatter get() = DateTimeFormatter.ofPattern("dd/MM/yyyy", loc)

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        db = ActivityDb.of(this)

        suggestDateTime()

        b.spRepeat.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, Repeat.values().map { getString(it.labelRes) }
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
        b.ivCalendar.setOnClickListener { openPage("calendar") }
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
        b.btnFixPerm.setOnClickListener { fixPermAction?.invoke() }
        b.cbSound.setOnCheckedChangeListener { _, checked ->
            b.rowSound.visibility = if (checked) View.VISIBLE else View.GONE
        }
        b.btnSound.setOnClickListener {
            soundChooser.show(getString(R.string.sound_use_default_app)) { uri, name ->
                selSoundUri = uri
                selSoundName = name
                updateSoundLabel()
            }
        }
        updateSoundLabel()
        Thread { Sounds.cleanup(applicationContext) }.start()
        askNotificationPermission()
        showCrashIfAny()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        applyColors()
        checkPermissions()
        refresh()
    }

    override fun onStop() {
        super.onStop()
        // Ao sair do app (ex.: voltar para a tela inicial) o widget já aparece atualizado.
        try {
            CalendarWidgetProvider.refresh(this)
        } catch (_: Exception) {
        }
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
        b.btnSound.setTextColor(p)
        adapter.notifyDataSetChanged()
    }

    private fun updateSoundLabel() {
        val appDefault = Sounds.defaultName(this)
        val named = selSoundName
        b.tvSound.text = when {
            named != null -> getString(R.string.sound_label_named, named)
            appDefault != null -> getString(R.string.sound_label_app_default_named, appDefault)
            else -> getString(R.string.sound_label_app_default)
        }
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
            AlarmPopupActivity.closeIfOpen()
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
            b.etTitle.error = getString(R.string.err_enter_name)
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
            sound = b.cbSound.isChecked,
            soundUri = if (b.cbSound.isChecked) selSoundUri else null,
            soundName = if (b.cbSound.isChecked) selSoundName else null
        )
        val saved = if (editing == null) {
            base.copy(id = db.insert(base))
        } else {
            db.update(base)
            base
        }
        var scheduleError: String? = null
        val scheduled = try {
            AlarmScheduler.schedule(this, saved)
        } catch (e: Exception) {
            CrashLog.record(this, e)
            scheduleError = e.message ?: e.javaClass.simpleName
            false
        }
        val msg = when {
            scheduleError != null -> getString(R.string.toast_saved_sched_error, scheduleError)
            scheduled -> getString(R.string.toast_saved_ok)
            else -> getString(R.string.toast_saved_past)
        }
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

        clearForm()
        refresh()
        try {
            CalendarWidgetProvider.refresh(this)
        } catch (e: Exception) {
            CrashLog.record(this, e)
        }
        // Volta ao topo da página inicial, com o teclado fechado.
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(b.root.windowToken, 0)
        currentFocus?.clearFocus()
        b.scrollView.smoothScrollTo(0, 0)
    }

    private fun startEdit(a: Atividade) {
        editing = a
        b.etTitle.setText(a.title)
        b.etDesc.setText(a.description)
        selDate = a.date
        selTime = a.time
        b.cbSound.isChecked = a.sound
        selSoundUri = a.soundUri
        selSoundName = a.soundName
        updateSoundLabel()
        b.spRepeat.setSelection(a.repeat.ordinal)
        b.btnAdd.text = getString(R.string.btn_save_changes)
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
        selSoundUri = null
        selSoundName = null
        updateSoundLabel()
        b.spRepeat.setSelection(0)
        suggestDateTime()
        b.btnAdd.text = getString(R.string.btn_add_activity)
        b.btnCancelEdit.visibility = View.GONE
        updateWhen()
    }

    private fun complete(a: Atividade) {
        fun doIt() {
            AlarmScheduler.complete(this, a.id)
            if (editing?.id == a.id) clearForm()
            refresh()
            CalendarWidgetProvider.refresh(this)
            Toast.makeText(this, getString(R.string.toast_completed), Toast.LENGTH_SHORT).show()
        }
        if (a.repeat != Repeat.NONE) {
            MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.dlg_complete_title))
                .setMessage(getString(R.string.dlg_complete_repeating, a.title, getString(a.repeat.labelRes).lowercase(loc)))
                .setPositiveButton(getString(R.string.action_done)) { _, _ -> doIt() }
                .setNegativeButton(getString(R.string.action_cancel), null)
                .show()
        } else {
            doIt()
        }
    }

    private fun confirmDelete(a: Atividade) {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.dlg_delete_title))
            .setMessage(a.title)
            .setPositiveButton(getString(R.string.action_delete)) { _, _ ->
                AlarmScheduler.cancel(this, a.id)
                db.delete(a.id)
                if (editing?.id == a.id) clearForm()
                refresh()
                CalendarWidgetProvider.refresh(this)
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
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
        if (f != null) b.tvFilter.text = getString(R.string.filter_showing_day, f.format(fDate))
        b.tvEmpty.visibility = if (sorted.isEmpty()) View.VISIBLE else View.GONE
        b.tvEmpty.text = getString(
            when {
                query.isNotBlank() -> R.string.empty_not_found
                f != null -> R.string.empty_day
                else -> R.string.empty_pending
            }
        )
    }

    /** Mostra um aviso amarelo quando algo impede os avisos de aparecerem. */
    private fun checkPermissions() {
        val notifOk = NotificationManagerCompat.from(this).areNotificationsEnabled()
        val exactOk = AlarmScheduler.canScheduleExact(this)
        when {
            !notifOk -> {
                b.tvPerm.text = getString(R.string.perm_notif_text)
                b.btnFixPerm.text = getString(R.string.perm_notif_btn)
                fixPermAction = {
                    startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    )
                }
                b.bannerPerm.visibility = View.VISIBLE
            }
            !exactOk -> {
                b.tvPerm.text = getString(R.string.perm_exact_text)
                b.btnFixPerm.text = getString(R.string.perm_exact_btn)
                fixPermAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                .setData(Uri.parse("package:$packageName"))
                        )
                    }
                }
                b.bannerPerm.visibility = View.VISIBLE
            }
            !Settings.canDrawOverlays(this) -> {
                b.tvPerm.text = getString(R.string.perm_overlay_text)
                b.btnFixPerm.text = getString(R.string.perm_overlay_btn)
                fixPermAction = {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                            .setData(Uri.parse("package:$packageName"))
                    )
                }
                b.bannerPerm.visibility = View.VISIBLE
            }
            else -> b.bannerPerm.visibility = View.GONE
        }
    }

    /** Se o app fechou por erro, oferece copiar o relatório para enviar ao suporte. */
    private fun showCrashIfAny() {
        val log = CrashLog.last(this) ?: return
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.crash_title))
            .setMessage(log.take(1500))
            .setPositiveButton(getString(R.string.crash_copy)) { _, _ ->
                val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("erro", log))
                CrashLog.clear(this)
                Toast.makeText(this, getString(R.string.crash_copied), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(getString(R.string.action_close)) { _, _ -> CrashLog.clear(this) }
            .show()
    }

    private fun openPage(page: String) {
        startActivity(Intent(this, WebPageActivity::class.java).putExtra(WebPageActivity.EXTRA_PAGE, page))
    }

    private fun showMenu() {
        val popup = PopupMenu(this, b.btnMenu)
        popup.menu.add(0, 3, 0, getString(R.string.menu_notes))
        popup.menu.add(0, 4, 1, getString(R.string.menu_calendar))
        popup.menu.add(0, 1, 2, getString(R.string.completed_title))
        popup.menu.add(0, 2, 3, getString(R.string.set_title))
        popup.setOnMenuItemClickListener {
            when (it.itemId) {
                1 -> startActivity(Intent(this, CompletedActivity::class.java))
                2 -> startActivity(Intent(this, SettingsActivity::class.java))
                3 -> openPage("notes")
                4 -> openPage("calendar")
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
