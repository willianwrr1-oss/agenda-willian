package com.willian.agenda

import com.willian.agenda.ui.Lang
import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ScrollView
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.graphics.ColorUtils
import android.widget.LinearLayout
import android.widget.TextView
import java.time.format.TextStyle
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
import com.willian.agenda.ui.NavBar
import com.willian.agenda.ui.CrashLog
import com.willian.agenda.ui.SoundChooser
import com.willian.agenda.ui.SettingsActivity
import com.willian.agenda.update.Updater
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
    private var statusFilter = 0 // 0 = todas, 1 = atrasadas, 2 = hoje
    private var formDialog: Dialog? = null
    private var allPending: List<Atividade> = emptyList()
    private val tick = object : Runnable {
        override fun run() {
            renderHeroNext(LocalDateTime.now())
            b.root.postDelayed(this, 30_000)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun dpf(v: Int): Float = v * resources.displayMetrics.density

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
        b.btnFormClose.setOnClickListener { clearForm() }
        b.btnClearFilter.setOnClickListener { filterDate = null; refresh() }
        b.btnMenu.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        b.ivCalendar.setOnClickListener { openPage("calendar") }
        b.fab.setOnClickListener { toggleForm() }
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
        updateBadge()
        Updater.onAppOpen(this) { if (!isFinishing) updateBadge() }
        b.root.removeCallbacks(tick)
        b.root.postDelayed(tick, 30_000)
    }

    override fun onDestroy() {
        formDialog?.setOnDismissListener(null)
        formDialog?.dismiss()
        super.onDestroy()
    }

    private var haloAnim: android.animation.ObjectAnimator? = null

    /** Selo verde com "!" sobre o ícone de configurações quando há versão nova (com halo pulsante). */
    private fun updateBadge() {
        val show = try { Updater.hasNew(this) } catch (_: Exception) { false }
        b.badgeUpdate.visibility = if (show) View.VISIBLE else View.GONE
        haloAnim?.cancel()
        haloAnim = null
        if (!show) { b.badgeHalo.visibility = View.GONE; return }
        val reduced = android.provider.Settings.Global.getFloat(
            contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f
        ) == 0f
        if (reduced) { b.badgeHalo.visibility = View.GONE; return }
        b.badgeHalo.visibility = View.VISIBLE
        val pv = android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.9f)
        val pv2 = android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.9f)
        val pv3 = android.animation.PropertyValuesHolder.ofFloat(View.ALPHA, 0.6f, 0f)
        haloAnim = android.animation.ObjectAnimator.ofPropertyValuesHolder(b.badgeHalo, pv, pv2, pv3).apply {
            duration = 1400
            repeatCount = android.animation.ValueAnimator.INFINITE
            start()
        }
    }

    override fun onPause() {
        super.onPause()
        haloAnim?.cancel()
        b.root.removeCallbacks(tick)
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
        b.btnClearFilter.setTextColor(p)
        b.btnSound.setTextColor(p)
        applyLayoutStyle()
        adapter.notifyDataSetChanged()
    }

    private fun alpha(c: Int, a: Int): Int = ColorUtils.setAlphaComponent(c, a)

    private fun roundBg(fill: Int, radius: Float, strokeW: Int = 0, strokeC: Int = 0): GradientDrawable {
        val g = GradientDrawable()
        g.cornerRadius = radius
        g.setColor(fill)
        if (strokeW > 0) g.setStroke(strokeW, strokeC)
        return g
    }

    private fun detach(v: View) {
        (v.parent as? ViewGroup)?.removeView(v)
    }

    private fun greeting(): String {
        val h = LocalTime.now().hour
        return getString(
            when {
                h < 12 -> R.string.greet_morning
                h < 18 -> R.string.greet_afternoon
                else -> R.string.greet_evening
            }
        )
    }

    /** Ajusta a tela inicial ao layout escolhido: 0 = Painel, 1 = Linha do tempo, 2 = Lista limpa. */
    private fun applyLayoutStyle() {
        val style = AppTheme.layout(this)
        val p = AppTheme.primary(this)
        val onP = AppTheme.onColor(p)
        val surface = ContextCompat.getColor(this, R.color.surface_card)
        val ink = ContextCompat.getColor(this, R.color.text_primary)
        val muted = ContextCompat.getColor(this, R.color.text_secondary)
        val line = ContextCompat.getColor(this, R.color.input_stroke)
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val match = LinearLayout.LayoutParams.MATCH_PARENT

        // ---------- Cabeçalho ----------
        for (v in listOf<ImageView>(b.ivCalendar, b.ivCalendarR, b.btnMenu)) {
            v.background = roundBg(surface, dpf(14), dp(1), line)
            v.setPadding(dp(10), dp(10), dp(10), dp(10))
            v.imageTintList = ColorStateList.valueOf(p)
        }
        val title = SpannableStringBuilder()
        when (style) {
            0 -> {
                val parts = getString(R.string.title_header).split("\n")
                title.append(parts[0])
                title.setSpan(AbsoluteSizeSpan(21, true), 0, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                title.setSpan(StyleSpan(Typeface.BOLD), 0, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                title.setSpan(ForegroundColorSpan(ink), 0, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (parts.size > 1) {
                    val s = title.length
                    title.append("\n").append(parts[1])
                    title.setSpan(AbsoluteSizeSpan(13, true), s, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    title.setSpan(ForegroundColorSpan(muted), s, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                b.tvAppTitle.gravity = Gravity.CENTER
                b.ivCalendar.visibility = View.VISIBLE
                b.ivCalendarR.visibility = View.GONE
                b.tvAppTitle.letterSpacing = 0f
            }
            1 -> {
                title.append(getString(R.string.nav_agenda).uppercase(loc))
                title.setSpan(AbsoluteSizeSpan(14, true), 0, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                title.setSpan(StyleSpan(Typeface.BOLD), 0, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                title.setSpan(ForegroundColorSpan(muted), 0, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                b.tvAppTitle.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                b.ivCalendar.visibility = View.VISIBLE
                b.ivCalendarR.visibility = View.GONE
                b.tvAppTitle.letterSpacing = 0.2f
            }
            else -> {
                val dateTxt = LocalDate.now().format(DateTimeFormatter.ofPattern(getString(R.string.fmt_clock_date), loc))
                title.append(dateTxt)
                title.setSpan(AbsoluteSizeSpan(13, true), 0, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                title.setSpan(ForegroundColorSpan(muted), 0, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                val s = title.length
                title.append("\n").append(greeting()).append(getString(R.string.greet_suffix))
                title.setSpan(AbsoluteSizeSpan(24, true), s, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                title.setSpan(StyleSpan(Typeface.BOLD), s, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                title.setSpan(ForegroundColorSpan(ink), s, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                b.tvAppTitle.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                b.ivCalendar.visibility = View.GONE
                b.ivCalendarR.visibility = View.VISIBLE
                b.tvAppTitle.letterSpacing = 0f
            }
        }
        b.tvAppTitle.text = title
        b.tvAppTitle.setPadding(if (style == 0) 0 else dp(if (style == 1) 14 else 0), 0, 0, 0)

        // ---------- Relógio + próxima atividade ----------
        val hero = b.heroCard
        val box = b.heroBox
        box.removeAllViews()
        val views = listOf<View>(b.tvHeroLabel, b.clock, b.dateClock, b.heroDivider, b.ivBell, b.tvNextLine)
        for (v in views) detach(v)
        b.clock.format24Hour = if (style == 2) "HH:mm" else "HH:mm:ss"
        b.clock.format12Hour = if (style == 2) "HH:mm" else "HH:mm:ss"
        b.tvHeroLabel.visibility = View.GONE
        b.heroDivider.visibility = View.GONE
        b.ivBell.imageTintList = ColorStateList.valueOf(if (style == 0) onP else p)
        b.tvNextLine.background = null
        b.tvNextLine.setPadding(0, 0, 0, 0)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.START
        hero.strokeWidth = 0

        when (style) {
            0 -> {
                hero.setCardBackgroundColor(p)
                hero.radius = dpf(20)
                hero.cardElevation = dpf(3)
                box.setPadding(dp(18), dp(16), dp(18), dp(16))
                b.clock.textSize = 32f
                b.clock.typeface = Typeface.create("sans-serif", Typeface.BOLD)
                b.clock.setTextColor(onP)
                b.dateClock.textSize = 13f
                b.dateClock.gravity = Gravity.END
                b.dateClock.setTextColor(alpha(onP, 225))
                b.dateClock.visibility = View.VISIBLE
                val top = LinearLayout(this)
                top.orientation = LinearLayout.HORIZONTAL
                top.gravity = Gravity.CENTER_VERTICAL
                top.addView(b.clock, LinearLayout.LayoutParams(wrap, wrap))
                top.addView(b.dateClock, LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = dp(12) })
                box.addView(top, LinearLayout.LayoutParams(match, wrap))
                b.heroDivider.setBackgroundColor(alpha(onP, 70))
                b.heroDivider.visibility = View.VISIBLE
                box.addView(b.heroDivider, LinearLayout.LayoutParams(match, dp(1)).apply {
                    topMargin = dp(12); bottomMargin = dp(12)
                })
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_VERTICAL
                b.ivBell.visibility = View.VISIBLE
                row.addView(b.ivBell, LinearLayout.LayoutParams(dp(18), dp(18)))
                b.tvNextLine.setTextColor(onP)
                row.addView(b.tvNextLine, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = dp(8) })
                box.addView(row, LinearLayout.LayoutParams(match, wrap))
            }
            1 -> {
                hero.setCardBackgroundColor(Color.TRANSPARENT)
                hero.radius = 0f
                hero.cardElevation = 0f
                box.setPadding(0, dp(8), 0, 0)
                b.clock.textSize = 60f
                b.clock.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                b.clock.setTextColor(ink)
                b.dateClock.textSize = 15f
                b.dateClock.gravity = Gravity.START
                b.dateClock.setTextColor(muted)
                b.dateClock.visibility = View.VISIBLE
                box.addView(b.clock, LinearLayout.LayoutParams(wrap, wrap))
                box.addView(b.dateClock, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(4) })
                val pill = LinearLayout(this)
                pill.orientation = LinearLayout.HORIZONTAL
                pill.gravity = Gravity.CENTER_VERTICAL
                pill.background = roundBg(surface, dpf(14), dp(1), line)
                pill.setPadding(dp(14), dp(11), dp(14), dp(11))
                b.ivBell.visibility = View.VISIBLE
                pill.addView(b.ivBell, LinearLayout.LayoutParams(dp(18), dp(18)))
                b.tvNextLine.setTextColor(ink)
                pill.addView(b.tvNextLine, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = dp(10) })
                box.addView(pill, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(16) })
            }
            else -> {
                hero.setCardBackgroundColor(surface)
                hero.radius = dpf(18)
                hero.cardElevation = dpf(1)
                box.setPadding(dp(18), dp(16), dp(18), dp(16))
                b.tvHeroLabel.text = getString(R.string.hero_label).uppercase(loc)
                b.tvHeroLabel.letterSpacing = 0.08f
                b.tvHeroLabel.setTextColor(p)
                b.tvHeroLabel.visibility = View.VISIBLE
                box.addView(b.tvHeroLabel, LinearLayout.LayoutParams(wrap, wrap))
                b.clock.textSize = 28f
                b.clock.typeface = Typeface.create("sans-serif", Typeface.BOLD)
                b.clock.setTextColor(p)
                b.dateClock.visibility = View.GONE
                b.ivBell.visibility = View.GONE
                b.tvNextLine.setTextColor(ink)
                b.tvNextLine.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
                b.tvNextLine.textSize = 18f
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_VERTICAL
                row.addView(b.tvNextLine, LinearLayout.LayoutParams(0, wrap, 1f))
                row.addView(b.clock, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = dp(12) })
                box.addView(row, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) })
            }
        }
        if (style != 2) b.tvNextLine.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL))
        if (style != 2) b.tvNextLine.textSize = 14f

        // ---------- Botão Nova atividade ----------
        b.fab.backgroundTintList = ColorStateList.valueOf(p)
        b.fab.setTextColor(onP)
        b.fab.setIconTint(ColorStateList.valueOf(onP))
        if (style == 1) b.fab.shrink() else b.fab.extend()

        // ---------- Barra inferior (compartilhada com as outras telas) ----------
        NavBar.setup(this, NavBar.AGENDA) {
            filterDate = null
            statusFilter = 0
            refresh()
            b.scrollView.smoothScrollTo(0, 0)
        }
    }

    /** O formulário abre num popup (janela) com botão fechar e cancelar. */
    private fun ensureFormDialog(): Dialog {
        formDialog?.let { return it }
        val card = b.formCard
        (card.parent as? ViewGroup)?.removeView(card)
        card.visibility = View.VISIBLE
        card.cardElevation = 0f
        val scroll = ScrollView(this)
        scroll.addView(card, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        val frame = FrameLayout(this)
        frame.setPadding(dp(16), dp(24), dp(16), dp(24))
        frame.addView(
            scroll,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER
            )
        )
        val dlg = Dialog(this)
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dlg.setContentView(frame)
        dlg.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dlg.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        dlg.window?.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        )
        dlg.setOnDismissListener { clearForm() }
        formDialog = dlg
        return dlg
    }

    private fun showForm(show: Boolean) {
        if (show) {
            val dlg = ensureFormDialog()
            if (!dlg.isShowing) dlg.show()
        } else {
            formDialog?.dismiss()
        }
    }

    private fun toggleForm() {
        showForm(true)
        b.etTitle.requestFocus()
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
        b.tvFormTitle.text = getString(R.string.form_edit_title)
        updateWhen()
        showForm(true)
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
        b.tvFormTitle.text = getString(R.string.fab_new)
        updateWhen()
        showForm(false)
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
        val today = now.toLocalDate()
        allPending = db.all().filter { !it.done }
        val f = filterDate
        var list = allPending
        if (f != null) list = list.filter { Schedule.occursOn(it, f) }
        when (statusFilter) {
            1 -> list = list.filter { Schedule.next(it, now) == null }
            2 -> list = list.filter { Schedule.next(it, now)?.toLocalDate() == today }
        }
        if (query.isNotBlank()) list = list.filter { Search.matches(it, query) }

        val sorted = list.sortedBy { Schedule.next(it, now) ?: LocalDateTime.of(it.date, it.time) }
        adapter.submitRows(groupRows(sorted, now))

        b.filterBar.visibility = if (f != null) View.VISIBLE else View.GONE
        if (f != null) b.tvFilter.text = getString(R.string.filter_showing_day, f.format(fDate))
        b.tvEmpty.visibility = if (sorted.isEmpty()) View.VISIBLE else View.GONE
        b.tvEmpty.text = getString(
            when {
                query.isNotBlank() -> R.string.empty_not_found
                f != null -> R.string.empty_day
                statusFilter != 0 -> R.string.empty_filter
                else -> R.string.empty_pending
            }
        )

        renderHeroNext(now)
        renderWeek(today)
        renderSummary(now, today)
    }

    /** Agrupa em Atrasadas / Hoje / Próximos, como nos modelos de layout. */
    private fun groupRows(sorted: List<Atividade>, now: LocalDateTime): List<ActivityAdapter.Row> {
        val today = now.toLocalDate()
        val late = ArrayList<Atividade>()
        val todayList = ArrayList<Atividade>()
        val upcoming = ArrayList<Atividade>()
        for (a in sorted) {
            val n = Schedule.next(a, now)
            when {
                n == null -> late.add(a)
                n.toLocalDate() == today -> todayList.add(a)
                else -> upcoming.add(a)
            }
        }
        val rows = ArrayList<ActivityAdapter.Row>()
        fun add(kind: Int, label: String, l: List<Atividade>) {
            if (l.isEmpty()) return
            rows.add(ActivityAdapter.Row.Header(label, l.size, kind))
            for ((i, a) in l.withIndex()) rows.add(ActivityAdapter.Row.Item(a, i == 0, i == l.size - 1))
        }
        add(0, getString(R.string.stat_late), late)
        add(1, getString(R.string.stat_today), todayList)
        add(2, getString(R.string.group_next), upcoming)
        return rows
    }

    private fun relativeTime(now: LocalDateTime, dt: LocalDateTime): String {
        val min = java.time.Duration.between(now, dt).toMinutes()
        return when {
            min < 60 -> getString(R.string.rel_in_min, maxOf(min, 1L).toInt())
            min < 24 * 60 -> getString(R.string.rel_in_hm, (min / 60).toInt(), (min % 60).toInt())
            else -> dt.format(DateTimeFormatter.ofPattern(getString(R.string.fmt_next), loc))
        }
    }

    private fun renderHeroNext(now: LocalDateTime) {
        var best: Atividade? = null
        var bestDt: LocalDateTime? = null
        for (a in allPending) {
            val dt = Schedule.next(a, now) ?: continue
            val cur = bestDt
            if (cur == null || dt.isBefore(cur)) {
                best = a
                bestDt = dt
            }
        }
        val a = best
        val dt = bestDt
        if (a == null || dt == null) {
            b.tvNextLine.text = getString(R.string.home_next_none)
            return
        }
        val rel = relativeTime(now, dt)
        if (AppTheme.layout(this) == 2) {
            b.tvNextLine.text = a.title + " · " + rel
            return
        }
        val full = getString(R.string.home_next, a.title, rel)
        val sb = SpannableStringBuilder(full)
        val i = full.indexOf(a.title)
        if (i >= 0) sb.setSpan(StyleSpan(Typeface.BOLD), i, i + a.title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        b.tvNextLine.text = sb
    }

    /** Faixa com os próximos 7 dias; tocar num dia filtra a lista. */
    private fun renderWeek(today: LocalDate) {
        val style = AppTheme.layout(this)
        val p = AppTheme.primary(this)
        val onP = AppTheme.onColor(p)
        val surface = ContextCompat.getColor(this, R.color.surface_card)
        val ink = ContextCompat.getColor(this, R.color.text_primary)
        val muted = ContextCompat.getColor(this, R.color.text_secondary)
        val line = ContextCompat.getColor(this, R.color.input_stroke)
        val dotColor = AppTheme.dot(this)
        b.weekStrip.removeAllViews()
        for (i in 0 until 7) {
            val day = today.plusDays(i.toLong())
            val sel = filterDate == day
            val has = allPending.any { Schedule.occursOn(it, day) }

            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            col.gravity = Gravity.CENTER_HORIZONTAL
            col.setPadding(0, dp(9), 0, dp(7))
            val bg = GradientDrawable()
            bg.cornerRadius = if (style == 1) dpf(40) else dpf(14)
            if (sel) {
                bg.setColor(p)
            } else if (style == 1) {
                bg.setColor(Color.TRANSPARENT)
                bg.setStroke(dp(1), line)
            } else {
                bg.setColor(surface)
                bg.setStroke(dp(1), alpha(line, 150))
            }
            col.background = bg

            val dow = TextView(this)
            dow.text = day.dayOfWeek.getDisplayName(TextStyle.SHORT, loc).replace(".", "").take(3).uppercase(loc)
            dow.textSize = 11f
            dow.gravity = Gravity.CENTER
            dow.letterSpacing = 0.05f
            dow.setTextColor(if (sel) onP else muted)

            val num = TextView(this)
            num.text = day.dayOfMonth.toString()
            num.textSize = 18f
            num.gravity = Gravity.CENTER
            num.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            num.setTextColor(if (sel) onP else if (i == 0) p else ink)

            val dot = View(this)
            val dd = GradientDrawable()
            dd.shape = GradientDrawable.OVAL
            dd.setColor(if (sel) onP else dotColor)
            dot.background = dd
            dot.visibility = if (has) View.VISIBLE else View.INVISIBLE

            col.addView(dow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            col.addView(num, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            col.addView(dot, LinearLayout.LayoutParams(dp(6), dp(6)).apply { topMargin = dp(3) })
            col.setOnClickListener {
                filterDate = if (filterDate == day) null else day
                refresh()
            }
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            if (i < 6) lp.marginEnd = dp(6)
            b.weekStrip.addView(col, lp)
        }
    }

    /** Resumo (Painel e Linha do tempo) ou filtros em chips (Lista limpa). */
    private fun renderSummary(now: LocalDateTime, today: LocalDate) {
        val style = AppTheme.layout(this)
        val late = allPending.count { Schedule.next(it, now) == null }
        val todayN = allPending.count { Schedule.next(it, now)?.toLocalDate() == today }
        val all = allPending.size
        b.statsRow.removeAllViews()
        b.chipRow.removeAllViews()
        b.statsRow.visibility = if (style == 2) View.GONE else View.VISIBLE
        b.chipRow.visibility = if (style == 2) View.VISIBLE else View.GONE
        if (style == 2) {
            addChip(0, getString(R.string.chip_all), all)
            addChip(1, getString(R.string.stat_late), late)
            addChip(2, getString(R.string.stat_today), todayN)
        } else {
            val ink = ContextCompat.getColor(this, R.color.text_primary)
            addStat(1, late, getString(R.string.stat_late), AppTheme.late(this))
            addStat(2, todayN, getString(R.string.stat_today), ink)
            addStat(0, all, getString(R.string.stat_pending), ink)
        }
    }

    private fun addStat(code: Int, n: Int, label: String, numColor: Int) {
        val horizontal = AppTheme.layout(this) == 1
        val p = AppTheme.primary(this)
        val surface = ContextCompat.getColor(this, R.color.surface_card)
        val muted = ContextCompat.getColor(this, R.color.text_secondary)
        val line = ContextCompat.getColor(this, R.color.input_stroke)
        val sel = code != 0 && statusFilter == code

        val box = LinearLayout(this)
        box.orientation = if (horizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        box.gravity = if (horizontal) Gravity.CENTER_VERTICAL else Gravity.START
        box.setPadding(dp(14), dp(if (horizontal) 8 else 11), dp(14), dp(if (horizontal) 8 else 11))
        val bg = GradientDrawable()
        bg.cornerRadius = if (horizontal) dpf(40) else dpf(16)
        bg.setColor(if (horizontal) Color.TRANSPARENT else surface)
        if (horizontal || sel) bg.setStroke(if (sel) dp(2) else dp(1), if (sel) p else line)
        box.background = bg
        if (!horizontal) box.elevation = dpf(2)

        val tn = TextView(this)
        tn.text = n.toString()
        tn.textSize = if (horizontal) 16f else 24f
        tn.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        tn.setTextColor(numColor)
        val tl = TextView(this)
        tl.text = label
        tl.textSize = 12f
        tl.setTextColor(muted)
        box.addView(tn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(tl, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { if (horizontal) marginStart = dp(8) })
        box.setOnClickListener {
            statusFilter = if (statusFilter == code) 0 else code
            refresh()
        }
        val lp = if (horizontal) {
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        } else {
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        lp.marginEnd = dp(10)
        if (!horizontal && code == 0) lp.marginEnd = 0
        b.statsRow.addView(box, lp)
    }

    private fun addChip(code: Int, label: String, n: Int) {
        val p = AppTheme.primary(this)
        val surface = ContextCompat.getColor(this, R.color.surface_card)
        val ink = ContextCompat.getColor(this, R.color.text_primary)
        val line = ContextCompat.getColor(this, R.color.input_stroke)
        val sel = statusFilter == code
        val chip = TextView(this)
        chip.text = "$label  $n"
        chip.textSize = 14f
        chip.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        chip.setTextColor(if (sel) AppTheme.onColor(p) else ink)
        chip.setPadding(dp(16), dp(10), dp(16), dp(10))
        val bg = GradientDrawable()
        bg.cornerRadius = dpf(40)
        bg.setColor(if (sel) p else surface)
        bg.setStroke(dp(1), if (sel) p else line)
        chip.background = bg
        chip.setOnClickListener {
            statusFilter = code
            refresh()
        }
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.marginEnd = dp(8)
        b.chipRow.addView(chip, lp)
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
