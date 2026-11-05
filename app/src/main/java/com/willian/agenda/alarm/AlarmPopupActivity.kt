package com.willian.agenda.alarm

import com.willian.agenda.R
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.drawable.GradientDrawable
import androidx.core.graphics.ColorUtils
import com.willian.agenda.ui.Lang
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.willian.agenda.data.ActivityDb
import com.willian.agenda.databinding.ActivityAlarmPopupBinding
import com.willian.agenda.ui.AppTheme
import java.lang.ref.WeakReference
import java.time.format.DateTimeFormatter

/** Pop-up que aparece na tela quando uma atividade é notificada. */
class AlarmPopupActivity : AppCompatActivity() {

    private lateinit var b: ActivityAlarmPopupBinding
    private var activityId = AlarmScheduler.TEST_ID
    private var pulse: ObjectAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        b = ActivityAlarmPopupBinding.inflate(layoutInflater)
        setContentView(b.root)
        ref = WeakReference(this)

        val p = AppTheme.primary(this)
        val s = AppTheme.secondary(this)
        b.tvPopupLabel.setTextColor(p)
        b.tvPopupClock.setTextColor(p)
        val badge = GradientDrawable()
        badge.shape = GradientDrawable.OVAL
        badge.setColor(ColorUtils.setAlphaComponent(p, 40))
        b.ivPopupIcon.background = badge
        b.ivPopupIcon.imageTintList = ColorStateList.valueOf(p)
        pulse = ObjectAnimator.ofPropertyValuesHolder(
            b.ivPopupIcon,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.12f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.12f)
        ).apply {
            duration = 700
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
        AppTheme.tintButton(b.btnPopupSnooze, s)
        AppTheme.tintButton(b.btnPopupDone, p)
        b.btnPopupKeep.setTextColor(p)
        b.btnPopupKeep.strokeColor = ColorStateList.valueOf(p)
        b.btnPopupMore.setTextColor(p)

        b.btnPopupSnooze.setOnClickListener {
            AlarmControl.snooze(this, activityId, 5)
            Toast.makeText(this, getString(R.string.toast_snoozed, 5), Toast.LENGTH_SHORT).show()
            finish()
        }
        b.btnPopupMore.setOnClickListener {
            val mins = intArrayOf(10, 15, 20)
            MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.snooze_title))
                .setItems(mins.map { getString(R.string.minutes_n, it) }.toTypedArray()) { _, which ->
                    AlarmControl.snooze(this, activityId, mins[which])
                    Toast.makeText(this, getString(R.string.toast_snoozed, mins[which]), Toast.LENGTH_SHORT).show()
                    finish()
                }
                .setNegativeButton(getString(R.string.action_cancel), null)
                .show()
        }
        b.btnPopupDone.setOnClickListener {
            AlarmControl.complete(this, activityId)
            Toast.makeText(this, getString(R.string.toast_completed), Toast.LENGTH_SHORT).show()
            finish()
        }
        b.btnPopupKeep.setOnClickListener {
            AlarmControl.keep(this, activityId)
            Toast.makeText(this, getString(R.string.toast_kept), Toast.LENGTH_SHORT).show()
            finish()
        }

        bind(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        bind(intent)
    }

    private fun bind(i: Intent) {
        activityId = i.getLongExtra(AlarmScheduler.EXTRA_ID, AlarmScheduler.TEST_ID)
        val a = if (activityId == AlarmScheduler.TEST_ID) {
            AlarmScheduler.testActivity(this, i.getBooleanExtra(AlarmScheduler.EXTRA_TEST_SOUND, true))
        } else {
            ActivityDb.of(this).get(activityId)
        }
        if (a == null || a.done) {
            finish()
            return
        }
        b.tvPopupTitle.text = a.title
        b.tvPopupClock.text = a.time.format(DateTimeFormatter.ofPattern("HH:mm"))
        b.tvPopupTime.text = a.date.format(DateTimeFormatter.ofPattern(getString(R.string.fmt_clock_date), Lang.locale(this)))
        b.tvPopupDesc.text = a.description
        b.cardPopupDesc.visibility = if (a.description.isBlank()) View.GONE else View.VISIBLE
    }

    @Suppress("DEPRECATION")
    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onDestroy() {
        pulse?.cancel()
        pulse = null
        if (ref?.get() === this) ref = null
        super.onDestroy()
    }

    companion object {
        private var ref: WeakReference<AlarmPopupActivity>? = null

        fun closeIfOpen() {
            ref?.get()?.finish()
        }

        /** Abre o pop-up. Precisa da permissão "Exibir sobre outros apps" quando o app está em segundo plano. */
        fun launch(ctx: Context, id: Long, testSound: Boolean = true) {
            try {
                val i = Intent(ctx, AlarmPopupActivity::class.java)
                i.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
                i.putExtra(AlarmScheduler.EXTRA_ID, id)
                i.putExtra(AlarmScheduler.EXTRA_TEST_SOUND, testSound)
                ctx.startActivity(i)
            } catch (_: Exception) {
            }
        }
    }
}
