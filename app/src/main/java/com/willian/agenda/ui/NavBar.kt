package com.willian.agenda.ui

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.willian.agenda.MainActivity
import com.willian.agenda.R

/** Barra de botões inferior, igual em todas as telas principais (Agenda, Calendário, Notas, Finalizadas). */
object NavBar {
    const val AGENDA = 0
    const val CALENDAR = 1
    const val NOTES = 2
    const val DONE = 3

    /**
     * Pinta a barra, destaca [selected] e liga os botões.
     * [onReselect] é chamado quando o botão da tela atual é tocado de novo.
     */
    fun setup(act: Activity, selected: Int, onReselect: (() -> Unit)? = null) {
        val nav = act.findViewById<LinearLayout>(R.id.navBar) ?: return
        val d = act.resources.displayMetrics.density
        val p = AppTheme.primary(act)
        val surface = ContextCompat.getColor(act, R.color.surface_card)
        val muted = ContextCompat.getColor(act, R.color.text_secondary)
        val line = ContextCompat.getColor(act, R.color.input_stroke)
        val floating = AppTheme.layout(act) == 2

        // Layout 3: barra flutuante; os outros: barra reta
        val lp = nav.layoutParams as ViewGroup.MarginLayoutParams
        if (floating) {
            val g = GradientDrawable()
            g.cornerRadius = 24 * d
            g.setColor(surface)
            g.setStroke((1 * d).toInt(), line)
            nav.background = g
            nav.elevation = 6 * d
            lp.setMargins((14 * d).toInt(), 0, (14 * d).toInt(), (10 * d).toInt())
        } else {
            nav.setBackgroundColor(surface)
            nav.elevation = 8 * d
            lp.setMargins(0, 0, 0, 0)
        }
        nav.layoutParams = lp

        val tabs = listOf(
            Triple(R.id.navAgenda, R.id.navAgendaIcon, R.id.navAgendaLabel),
            Triple(R.id.navCalendar, R.id.navCalendarIcon, R.id.navCalendarLabel),
            Triple(R.id.navNotes, R.id.navNotesIcon, R.id.navNotesLabel),
            Triple(R.id.navDone, R.id.navDoneIcon, R.id.navDoneLabel)
        )
        for ((index, ids) in tabs.withIndex()) {
            val isSel = index == selected
            val c = if (isSel) p else muted
            val icon = act.findViewById<ImageView>(ids.second)
            val label = act.findViewById<TextView>(ids.third)
            icon.imageTintList = ColorStateList.valueOf(c)
            if (isSel) {
                val pill = GradientDrawable()
                pill.cornerRadius = 16 * d
                pill.setColor(ColorUtils.setAlphaComponent(p, 45))
                icon.background = pill
            } else {
                icon.background = null
            }
            label.setTextColor(c)
            label.setTypeface(Typeface.create("sans-serif", if (isSel) Typeface.BOLD else Typeface.NORMAL))
            act.findViewById<LinearLayout>(ids.first).setOnClickListener {
                if (index == selected) onReselect?.invoke() else go(act, index)
            }
        }
    }

    private fun go(act: Activity, index: Int) {
        val i = when (index) {
            AGENDA -> Intent(act, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            CALENDAR -> Intent(act, WebPageActivity::class.java).putExtra(WebPageActivity.EXTRA_PAGE, "calendar")
            NOTES -> Intent(act, WebPageActivity::class.java).putExtra(WebPageActivity.EXTRA_PAGE, "notes")
            else -> Intent(act, CompletedActivity::class.java)
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
        act.startActivity(i)
        // Fora da Agenda, trocar de aba substitui a tela atual (voltar leva à Agenda).
        if (act !is MainActivity && index != AGENDA) act.finish()
        act.overridePendingTransition(0, 0)
    }
}
