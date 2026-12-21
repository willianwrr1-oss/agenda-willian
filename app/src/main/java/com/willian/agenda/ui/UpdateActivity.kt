package com.willian.agenda.ui

import android.app.TimePickerDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.willian.agenda.BuildConfig
import com.willian.agenda.R
import com.willian.agenda.databinding.ActivityUpdateBinding
import com.willian.agenda.update.Updater
import java.util.Date
import java.util.Locale

class UpdateActivity : AppCompatActivity() {

    private lateinit var b: ActivityUpdateBinding
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityUpdateBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.btnBack.setOnClickListener { finish() }

        val p = AppTheme.primary(this)
        b.tvScreenTitle.setTextColor(p)
        AppTheme.tintButton(b.btnInstall, p)
        for (btn in listOf(b.btnCheck, b.btnLater, b.btnIgnore, b.btnBrowser, b.btnTime)) outline(btn, p)

        b.btnCheck.setOnClickListener { runCheck() }
        b.btnLater.setOnClickListener { b.cardNew.visibility = View.GONE }
        b.btnIgnore.setOnClickListener {
            val f = Updater.found(this) ?: return@setOnClickListener
            Updater.setIgnored(this, if (Updater.ignoredCode(this) == f.code) 0L else f.code)
            render()
        }
        b.btnInstall.setOnClickListener { startInstall() }
        b.btnBrowser.setOnClickListener {
            val f = Updater.found(this) ?: return@setOnClickListener
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Updater.browserUrl(f))))
        }

        b.rgAuto.check(
            when (Updater.autoMode(this)) {
                Updater.AUTO_OPEN -> R.id.rbAutoOpen
                Updater.AUTO_DAILY -> R.id.rbAutoDaily
                Updater.AUTO_WEEKLY -> R.id.rbAutoWeekly
                else -> R.id.rbAutoManual
            }
        )
        b.rgAuto.setOnCheckedChangeListener { _, id ->
            val mode = when (id) {
                R.id.rbAutoOpen -> Updater.AUTO_OPEN
                R.id.rbAutoDaily -> Updater.AUTO_DAILY
                R.id.rbAutoWeekly -> Updater.AUTO_WEEKLY
                else -> Updater.AUTO_MANUAL
            }
            Updater.setAuto(this, mode, Updater.autoHour(this), Updater.autoMinute(this))
            updateTimeButton()
        }
        b.btnTime.setOnClickListener {
            TimePickerDialog(this, { _, h, m ->
                Updater.setAuto(this, Updater.autoMode(this), h, m)
                updateTimeButton()
            }, Updater.autoHour(this), Updater.autoMinute(this), DateFormat.is24HourFormat(this)).show()
        }

        b.tvInstalled.text = getString(R.string.upd_installed, BuildConfig.VERSION_NAME)
        updateTimeButton()
        render()
    }

    private fun outline(btn: MaterialButton, color: Int) {
        btn.setTextColor(color)
        btn.strokeColor = ColorStateList.valueOf(color)
    }

    private fun updateTimeButton() {
        val mode = Updater.autoMode(this)
        val timed = mode == Updater.AUTO_DAILY || mode == Updater.AUTO_WEEKLY
        b.btnTime.visibility = if (timed) View.VISIBLE else View.GONE
        b.btnTime.text = getString(
            R.string.upd_time,
            String.format(Locale.getDefault(), "%02d:%02d", Updater.autoHour(this), Updater.autoMinute(this))
        )
    }

    /** Redesenha textos e o cartão de nova versão a partir do que está guardado. */
    private fun render() {
        val last = Updater.lastCheck(this)
        b.tvLastCheck.text = if (last == 0L) getString(R.string.upd_never)
        else getString(
            R.string.upd_last_check,
            DateFormat.getMediumDateFormat(this).format(Date(last)) + " " +
                DateFormat.getTimeFormat(this).format(Date(last))
        )
        val f = Updater.found(this)
        if (f != null && Updater.hasNewAny(this)) {
            b.cardNew.visibility = View.VISIBLE
            b.tvNewTitle.text = getString(R.string.upd_new_version, f.name)
            val mb = String.format(Locale.getDefault(), "%.1f MB", f.size / 1048576.0)
            b.tvNewInfo.text = getString(R.string.upd_new_info, f.date, mb)
            b.tvNewBody.text = f.body.ifBlank { getString(R.string.upd_no_notes) }
            val ignored = Updater.ignoredCode(this) == f.code
            b.btnIgnore.text = getString(if (ignored) R.string.upd_unignore else R.string.upd_ignore)
        } else {
            b.cardNew.visibility = View.GONE
        }
    }

    private fun status(text: String?) {
        b.tvStatus.visibility = if (text == null) View.GONE else View.VISIBLE
        b.tvStatus.text = text ?: ""
    }

    private fun runCheck() {
        if (busy) return
        busy = true
        b.btnCheck.isEnabled = false
        status(getString(R.string.upd_checking))
        Updater.check(this) { r ->
            busy = false
            b.btnCheck.isEnabled = true
            when (r) {
                is Updater.Check.Error -> status(getString(R.string.upd_check_fail, r.msg))
                is Updater.Check.Done -> status(
                    getString(if (r.info != null) R.string.upd_found else R.string.upd_up_to_date)
                )
            }
            render()
        }
    }

    private fun startInstall() {
        val f = Updater.found(this) ?: return
        if (busy) return
        busy = true
        b.tvError.visibility = View.GONE
        b.btnBrowser.visibility = View.GONE
        b.actionsBox.visibility = View.GONE
        b.progressBox.visibility = View.VISIBLE
        b.progress.progress = 0
        b.tvProgress.text = getString(R.string.upd_downloading, 0)
        Updater.install(this, f, { done, total ->
            val pct = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
            b.progress.progress = pct
            b.tvProgress.text = getString(R.string.upd_downloading, pct)
        }) { r ->
            busy = false
            b.progressBox.visibility = View.GONE
            b.actionsBox.visibility = View.VISIBLE
            when (r) {
                is Updater.Install.NeedPermission -> {
                    b.tvError.visibility = View.VISIBLE
                    b.tvError.text = getString(R.string.upd_need_perm)
                }
                is Updater.Install.Error -> {
                    b.tvError.visibility = View.VISIBLE
                    b.tvError.text = getString(R.string.upd_install_fail, r.msg)
                    b.btnBrowser.visibility = View.VISIBLE
                }
                is Updater.Install.Started -> {}
            }
        }
    }
}
