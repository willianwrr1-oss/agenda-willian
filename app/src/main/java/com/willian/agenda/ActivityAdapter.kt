package com.willian.agenda

import android.content.res.ColorStateList
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.willian.agenda.data.Atividade
import com.willian.agenda.data.Repeat
import com.willian.agenda.data.Schedule
import com.willian.agenda.databinding.ItemActivityBinding
import com.willian.agenda.ui.AppTheme
import com.willian.agenda.ui.Lang
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Lista usada nas duas telas. Em [completed] = true o botão principal vira "reabrir"
 * e o texto mostra quando a atividade foi concluída.
 */
class ActivityAdapter(
    private val completed: Boolean,
    private val onClick: (Atividade) -> Unit,
    private val onAction: (Atividade) -> Unit,
    private val onDelete: (Atividade) -> Unit
) : ListAdapter<Atividade, ActivityAdapter.VH>(Diff) {

    object Diff : DiffUtil.ItemCallback<Atividade>() {
        override fun areItemsTheSame(o: Atividade, n: Atividade) = o.id == n.id
        override fun areContentsTheSame(o: Atividade, n: Atividade) = o == n
    }

    class VH(val b: ItemActivityBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemActivityBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(h: VH, position: Int) {
        val a = getItem(position)
        val ctx = h.b.root.context
        val loc = Lang.locale(ctx)
        val fDate = DateTimeFormatter.ofPattern("dd/MM/yyyy", loc)
        val fTime = DateTimeFormatter.ofPattern("HH:mm", loc)
        val fNext = DateTimeFormatter.ofPattern(ctx.getString(R.string.fmt_next), loc)
        val fDone = DateTimeFormatter.ofPattern(ctx.getString(R.string.fmt_done), loc)
        val secondary = ContextCompat.getColor(ctx, R.color.text_secondary)

        h.b.tvTitle.text = a.title
        h.b.tvTitle.paintFlags = if (completed) {
            h.b.tvTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        } else {
            h.b.tvTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        }
        h.b.tvDesc.text = a.description
        h.b.tvDesc.visibility = if (a.description.isBlank()) View.GONE else View.VISIBLE

        val parts = mutableListOf(ctx.getString(R.string.info_datetime, a.date.format(fDate), a.time.format(fTime)))
        if (a.repeat != Repeat.NONE) parts.add("🔁 " + ctx.getString(a.repeat.labelRes))
        if (a.sound) {
            parts.add(
                if (a.soundName != null) ctx.getString(R.string.info_alarm_named, a.soundName)
                else ctx.getString(R.string.info_alarm)
            )
        }
        h.b.tvInfo.text = parts.joinToString("  ·  ")

        var overdue = false
        if (completed) {
            h.b.tvNext.text = ctx.getString(R.string.item_done_at, a.doneAt?.format(fDone) ?: "—")
            h.b.tvNext.setTextColor(secondary)
        } else {
            val next = Schedule.next(a, LocalDateTime.now())
            if (next != null) {
                h.b.tvNext.text = ctx.getString(R.string.item_next_alert, next.format(fNext))
                h.b.tvNext.setTextColor(AppTheme.primary(ctx))
            } else {
                overdue = true
                h.b.tvNext.text = ctx.getString(R.string.item_overdue)
                h.b.tvNext.setTextColor(0xFFDC2626.toInt())
            }
        }

        h.b.btnAction.setImageResource(if (completed) R.drawable.ic_undo else R.drawable.ic_check)
        h.b.btnAction.contentDescription =
            ctx.getString(if (completed) R.string.cd_reopen else R.string.cd_complete_activity)
        h.b.btnAction.imageTintList = ColorStateList.valueOf(AppTheme.primary(ctx))

        // Aparência conforme o layout escolhido nas Configurações
        val d = ctx.resources.displayMetrics.density
        val style = AppTheme.layout(ctx)
        val line = ContextCompat.getColor(ctx, R.color.input_stroke)
        val card = h.b.card
        when (style) {
            1 -> {
                card.cardElevation = 0f
                card.strokeWidth = (1 * d).toInt()
                card.strokeColor = line
                card.radius = 18 * d
            }
            2 -> {
                card.cardElevation = 0f
                card.strokeWidth = (1 * d).toInt()
                card.strokeColor = line
                card.radius = 14 * d
            }
            else -> {
                card.cardElevation = 2 * d
                card.strokeWidth = 0
                card.radius = 16 * d
            }
        }
        h.b.railBox.visibility = if (style == 1) View.VISIBLE else View.GONE
        if (style == 1) {
            val dot = GradientDrawable()
            dot.shape = GradientDrawable.OVAL
            dot.setColor(
                when {
                    completed -> secondary
                    overdue -> 0xFFDC2626.toInt()
                    else -> AppTheme.primary(ctx)
                }
            )
            h.b.railDot.background = dot
        }

        card.setOnClickListener { onClick(a) }
        h.b.btnAction.setOnClickListener { onAction(a) }
        h.b.btnDelete.setOnClickListener { onDelete(a) }
    }
}
