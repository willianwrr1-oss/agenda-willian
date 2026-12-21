package com.willian.agenda.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.willian.agenda.BuildConfig
import com.willian.agenda.R
import com.willian.agenda.alarm.AlarmScheduler
import com.willian.agenda.alarm.AlarmPopupActivity
import com.willian.agenda.alarm.AlarmService
import com.willian.agenda.alarm.Sounds
import com.willian.agenda.databinding.ActivitySettingsBinding
import com.willian.agenda.databinding.ItemColorRowBinding
import com.willian.agenda.update.Updater
import com.willian.agenda.widget.ColorPickerDialog

class SettingsActivity : AppCompatActivity() {

    private lateinit var b: ActivitySettingsBinding
    private val updaters = mutableListOf<() -> Unit>()
    private val soundChooser = SoundChooser(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(b.root)

        b.btnBack.setOnClickListener { finish() }

        // Idioma (Português / English / Español)
        b.rgLang.check(
            when (Lang.current(this)) {
                Lang.EN -> R.id.rbLangEn
                Lang.ES -> R.id.rbLangEs
                else -> R.id.rbLangPt
            }
        )
        b.rgLang.setOnCheckedChangeListener { _, id ->
            val code = when (id) {
                R.id.rbLangEn -> Lang.EN
                R.id.rbLangEs -> Lang.ES
                else -> Lang.PT
            }
            if (code != Lang.current(this)) Lang.set(this, code) // recria a tela no novo idioma
        }

        // Modo claro / escuro
        b.rgMode.check(
            when (AppTheme.mode(this)) {
                AppCompatDelegate.MODE_NIGHT_NO -> R.id.rbLight
                AppCompatDelegate.MODE_NIGHT_YES -> R.id.rbDark
                else -> R.id.rbSystem
            }
        )
        b.rgMode.setOnCheckedChangeListener { _, id ->
            val mode = when (id) {
                R.id.rbLight -> AppCompatDelegate.MODE_NIGHT_NO
                R.id.rbDark -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
            if (mode != AppTheme.mode(this)) AppTheme.setMode(this, mode) // recria a tela com o novo modo
        }

        // Layout da tela inicial
        b.rgLayout.check(
            when (AppTheme.layout(this)) {
                1 -> R.id.rbLayout2
                2 -> R.id.rbLayout3
                else -> R.id.rbLayout1
            }
        )
        b.rgLayout.setOnCheckedChangeListener { _, id ->
            AppTheme.setLayout(
                this,
                when (id) {
                    R.id.rbLayout2 -> 1
                    R.id.rbLayout3 -> 2
                    else -> 0
                }
            )
        }

        // Temas prontos (3 por linha)
        for (chunk in AppTheme.presets.chunked(3)) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (preset in chunk) {
                val btn = MaterialButton(this)
                btn.text = getString(preset.first)
                btn.isAllCaps = false
                AppTheme.tintButton(btn, preset.second)
                val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                lp.setMargins(4, 4, 4, 4)
                btn.setOnClickListener {
                    AppTheme.setPrimary(this, preset.second)
                    AppTheme.setSecondary(this, preset.third)
                    refreshColors()
                }
                row.addView(btn, lp)
            }
            b.themeRows.addView(row)
        }

        addColorRow(getString(R.string.set_color_primary),
            { AppTheme.primary(this) }, { AppTheme.setPrimary(this, it) })
        addColorRow(getString(R.string.set_color_secondary),
            { AppTheme.secondary(this) }, { AppTheme.setSecondary(this, it) })

        b.btnResetColors.setOnClickListener {
            AppTheme.resetColors(this)
            refreshColors()
        }

        // Som padrão do alarme
        b.btnPickSound.setOnClickListener {
            soundChooser.show(getString(R.string.sound_back_default)) { uri, name ->
                Sounds.setDefault(this, uri, name)
                updateSoundLabel()
            }
        }
        b.btnPreviewSound.setOnClickListener { Sounds.preview(this, null) }
        updateSoundLabel()

        // Alarmes e notificações
        b.swNotif.isChecked = AppTheme.showNotification(this)
        b.swNotif.setOnCheckedChangeListener { _, on -> AppTheme.setShowNotification(this, on) }
        b.btnNotif.setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
        }
        b.btnBattery.setOnClickListener { openBatterySettings() }
        b.btnTestAlarm.setOnClickListener {
            ContextCompat.startForegroundService(
                this,
                Intent(this, AlarmService::class.java)
                    .putExtra(AlarmScheduler.EXTRA_ID, AlarmScheduler.TEST_ID)
                    .putExtra(AlarmScheduler.EXTRA_TEST_SOUND, true)
            )
            AlarmPopupActivity.launch(this, AlarmScheduler.TEST_ID, true)
        }
        b.btnOverlay.setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).setData(Uri.parse("package:$packageName"))
            )
        }
        if (Build.VERSION.SDK_INT >= 34) {
            b.btnFullScreen.setOnClickListener {
                try {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                            .setData(Uri.parse("package:$packageName"))
                    )
                } catch (_: Exception) {
                }
            }
        } else {
            b.btnFullScreen.visibility = View.GONE
        }
        b.btnTestSched.setOnClickListener { scheduleTest(true) }
        b.btnTestSchedSilent.setOnClickListener { scheduleTest(false) }
        b.btnWidgetHelp.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.dlg_widget_title))
                .setMessage(getString(R.string.dlg_widget_msg, getString(R.string.app_name)))
                .setPositiveButton(getString(R.string.action_ok), null)
                .show()
        }

        b.btnUpdate.setOnClickListener { startActivity(Intent(this, UpdateActivity::class.java)) }

        // Informações do app
        b.tvVersion.text = getString(R.string.about_version, BuildConfig.VERSION_NAME)
        b.tvDev.text = getString(R.string.about_dev)
        b.tvBuildDate.text = getString(R.string.about_date, BuildConfig.BUILD_DATE)

        refreshColors()
    }

    private fun addColorRow(label: String, get: () -> Int, set: (Int) -> Unit) {
        val row = ItemColorRowBinding.inflate(layoutInflater, b.colorRows, false)
        row.tvLabel.text = label
        val updater = {
            val g = row.swatch.background.mutate() as GradientDrawable
            g.setColor(get() or (0xFF shl 24))
        }
        updaters.add(updater)
        row.root.setOnClickListener {
            ColorPickerDialog.show(this, label, get()) { c ->
                set(c)
                refreshColors()
            }
        }
        b.colorRows.addView(row.root)
    }

    private fun refreshColors() {
        updaters.forEach { it() }
        val p = AppTheme.primary(this)
        b.tvScreenTitle.setTextColor(p)
        b.btnResetColors.setTextColor(p)
        b.btnResetColors.strokeColor = ColorStateList.valueOf(p)
        for (btn in listOf(b.btnOverlay, b.btnFullScreen, b.btnPickSound, b.btnPreviewSound, b.btnNotif, b.btnBattery, b.btnTestAlarm, b.btnTestSched, b.btnTestSchedSilent, b.btnWidgetHelp, b.btnUpdate)) {
            btn.setTextColor(p)
            btn.strokeColor = ColorStateList.valueOf(p)
        }
        b.btnUpdate.iconTint = ColorStateList.valueOf(p)
    }

    override fun onResume() {
        super.onResume()
        b.btnUpdate.text = getString(R.string.upd_set_item) + if (Updater.hasNew(this)) "  ●" else ""
    }

    private fun updateSoundLabel() {
        b.tvSoundCurrent.text = getString(
            R.string.sound_current,
            Sounds.defaultName(this) ?: getString(R.string.sound_current_default)
        )
    }

    override fun onPause() {
        super.onPause()
        Sounds.stopPreview()
    }

    private fun scheduleTest(sound: Boolean) {
        try {
            AlarmScheduler.scheduleTest(this, 10, sound)
            Toast.makeText(this, getString(R.string.toast_test_scheduled), Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            CrashLog.record(this, e)
            Toast.makeText(this, getString(R.string.toast_sched_fail, e.message ?: ""), Toast.LENGTH_LONG).show()
        }
    }

    private fun openBatterySettings() {
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                    .setData(Uri.parse("package:$packageName"))
            )
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}
