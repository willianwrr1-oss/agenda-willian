package com.willian.agenda

import android.content.res.ColorStateList
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.willian.agenda.data.Atividade
import com.willian.agenda.data.Repeat
import com.willian.agenda.data.Schedule
import com.willian.agenda.databinding.ItemActivityBinding
import com.willian.agenda.ui.AppTheme
import com.willian.agenda.ui.Lang
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Lista usada nas duas telas, com cabeçalhos de grupo (Atrasadas, Hoje, Próximos...).
 * Em [completed] = true o botão principal vira "reabrir" e o selo mostra quando foi concluída.
 * A aparência segue o layout escolhido nas Configurações.
 */
class ActivityAdapter(
    private val completed: Boolean,
    private val onClick: (Atividade) -> Unit,
    private val onAction: (Atividade) -> Unit,
    private val onDelete: (Atividade) -> Unit
) : ListAdapter<ActivityAdapter.Row, RecyclerView.ViewHolder>(Diff) {

    sealed class Row {
        data class Header(val label: String, val count: Int, val kind: Int) : Row()
        data class Item(val a: Atividade, val first: Boolean, val last: Boolean) : Row()
    }

    object Diff : DiffUtil.ItemCallback<Row>() {
        override fun areItemsTheSame(o: Row, n: Row): Boolean = when {
            o is Row.Item && n is Row.Item -> o.a.id == n.a.id
            o is Row.Header && n is Row.Header -> o.kind == n.kind && o.label == n.label
            else -> false
        }

        override fun areContentsTheSame(o: Row, n: Row): Boolean = o == n
    }

    class VH(val b: ItemActivityBinding) : RecyclerView.ViewHolder(b.root)
    class HeadVH(val root: LinearLayout, val label: TextView, val count: TextView) : RecyclerView.ViewHolder(root)

    /** Envia as linhas e força a atualização visual (horários, atrasos e layout mudam sem mudar os dados). */
    fun submitRows(rows: List<Row>) {
        submitList(rows) { notifyDataSetChanged() }
    }

    override fun getItemViewType(position: Int): Int = if (getItem(position) is Row.Header) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        if (viewType == 0) {
            val ctx = parent.context
            val d = ctx.resources.displayMetrics.density
            val root = LinearLayout(ctx)
            root.orientation = LinearLayout.HORIZONTAL
            root.gravity = Gravity.CENTER_VERTICAL
            root.layoutParams = RecyclerView.LayoutParams(
                RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT
            )
            root.setPadding(0, (20 * d).toInt(), 0, (2 * d).toInt())
            val label = TextView(ctx)
            label.textSize = 12f
            label.letterSpacing = 0.08f
            label.setTypeface(label.typeface, Typeface.BOLD)
            val count = TextView(ctx)
            count.textSize = 11f
            count.setTypeface(count.typeface, Typeface.BOLD)
            count.setPadding((9 * d).toInt(), (2 * d).toInt(), (9 * d).toInt(), (2 * d).toInt())
            root.addView(label)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.marginStart = (8 * d).toInt()
            root.addView(count, lp)
            return HeadVH(root, label, count)
        }
        return VH(ItemActivityBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val r = getItem(position)) {
            is Row.Header -> bindHeader(holder as HeadVH, r)
            is Row.Item -> bindItem(holder as VH, r)
        }
    }

    private fun bindHeader(h: HeadVH, r: Row.Header) {
        val ctx = h.root.context
        val d = ctx.resources.displayMetrics.density
        val muted = ContextCompat.getColor(ctx, R.color.text_secondary)
        val color = if (r.kind == 0) 0xFFC2410C.toInt() else muted
        h.label.text = r.label.uppercase(Lang.locale(ctx))
        h.label.setTextColor(color)
        h.count.text = r.count.toString()
        h.count.setTextColor(color)
        val pill = GradientDrawable()
        pill.cornerRadius = 20 * d
        pill.setColor(ColorUtils.setAlphaComponent(color, 36))
        h.count.background = pill
    }

    private fun place(v: View, to: ViewGroup, index: Int) {
        if (v.parent === to) return
        (v.parent as? ViewGroup)?.removeView(v)
        to.addView(v, index)
    }

    private fun bindItem(h: VH, r: Row.Item) {
        val a = r.a
        val ctx = h.b.root.context
        val d = ctx.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d + 0.5f).toInt()
        val loc = Lang.locale(ctx)
        val style = AppTheme.layout(ctx)
        val p = AppTheme.primary(ctx)
        val ink = ContextCompat.getColor(ctx, R.color.text_primary)
        val muted = ContextCompat.getColor(ctx, R.color.text_secondary)
        val line = ContextCompat.getColor(ctx, R.color.input_stroke)
        val surface = ContextCompat.getColor(ctx, R.color.surface_card)
        val bgApp = ContextCompat.getColor(ctx, R.color.bg_app)
        val lateColor = 0xFFC2410C.toInt()

        val now = LocalDateTime.now()
        val today = LocalDate.now()
        val next = if (completed) null else Schedule.next(a, now)
        val overdue = !completed && next == null
        val shown: LocalDateTime = when {
            completed -> a.doneAt ?: LocalDateTime.of(a.date, a.time)
            next != null -> next
            else -> LocalDateTime.of(a.date, a.time)
        }

        // Texto
        h.b.tvTitle.text = a.title
        h.b.tvTitle.setTextColor(if (completed) muted else ink)
        h.b.tvTitle.paintFlags = if (completed) {
            h.b.tvTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        } else {
            h.b.tvTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        }
        h.b.tvDesc.text = a.description
        h.b.tvDesc.setTextColor(muted)
        h.b.tvDesc.visibility = if (a.description.isBlank()) View.GONE else View.VISIBLE

        // Horário e data
        h.b.tvTime.text = shown.format(DateTimeFormatter.ofPattern("HH:mm", loc))
        h.b.tvDate.text = if (shown.toLocalDate() == today) {
            ctx.getString(R.string.stat_today).uppercase(loc)
        } else {
            shown.format(DateTimeFormatter.ofPattern("dd/MM", loc))
        }
        h.b.tvDate.setTextColor(muted)

        // Selos
        h.b.chips.removeAllViews()
        fun chip(text: String, fg: Int, bg: Int) {
            val t = TextView(ctx)
            t.text = text
            t.textSize = 12f
            t.setTypeface(t.typeface, Typeface.BOLD)
            t.setTextColor(fg)
            t.setPadding(dp(10), dp(4), dp(10), dp(4))
            val g = GradientDrawable()
            g.cornerRadius = dp(20).toFloat()
            g.setColor(bg)
            t.background = g
            h.b.chips.addView(t)
        }
        val chipBg = ColorUtils.setAlphaComponent(ink, 22)
        if (completed) {
            val fDone = DateTimeFormatter.ofPattern(ctx.getString(R.string.fmt_done), loc)
            chip(ctx.getString(R.string.item_done_at, a.doneAt?.format(fDone) ?: "—"), muted, chipBg)
        } else {
            if (overdue) chip(ctx.getString(R.string.chip_overdue), lateColor, ColorUtils.setAlphaComponent(lateColor, 38))
            if (a.repeat != Repeat.NONE) chip("🔁 " + ctx.getString(a.repeat.labelRes), muted, chipBg)
            if (a.sound) {
                chip(
                    if (a.soundName != null) ctx.getString(R.string.info_alarm_named, a.soundName)
                    else ctx.getString(R.string.info_alarm),
                    muted, chipBg
                )
            }
        }
        h.b.chips.visibility = if (h.b.chips.childCount == 0) View.GONE else View.VISIBLE

        // Botão principal (concluir / reabrir)
        h.b.btnAction.setImageResource(if (completed) R.drawable.ic_undo else R.drawable.ic_check)
        h.b.btnAction.contentDescription =
            ctx.getString(if (completed) R.string.cd_reopen else R.string.cd_complete_activity)
        h.b.btnAction.imageTintList = ColorStateList.valueOf(if (completed) p else ColorUtils.setAlphaComponent(muted, 140))
        h.b.btnDelete.imageTintList = ColorStateList.valueOf(ColorUtils.setAlphaComponent(muted, 150))

        // Aparência por layout
        val card = h.b.card
        val cardLp = card.layoutParams as LinearLayout.LayoutParams
        val timeLp = h.b.timeBox.layoutParams as LinearLayout.LayoutParams
        val btnLp = h.b.btnAction.layoutParams as LinearLayout.LayoutParams
        val btnBg = GradientDrawable()
        btnBg.setStroke(dp(2), line)
        var timeBg: GradientDrawable? = null

        when (style) {
            0 -> { // Painel: bloco de horário à esquerda, círculo à direita
                card.radius = 16 * d
                card.cardElevation = 2 * d
                card.strokeWidth = 0
                cardLp.topMargin = dp(10)
                place(h.b.timeBox, h.b.slotLeft, 0)
                place(h.b.btnAction, h.b.slotRight, 0)
                timeBg = GradientDrawable()
                timeBg.cornerRadius = 12 * d
                timeBg.setColor(
                    if (overdue) ColorUtils.setAlphaComponent(lateColor, 38) else ColorUtils.setAlphaComponent(ink, 16)
                )
                h.b.timeBox.setPadding(dp(10), dp(8), dp(10), dp(8))
                h.b.timeBox.minimumWidth = dp(62)
                h.b.timeBox.gravity = Gravity.CENTER
                h.b.tvTime.textSize = 17f
                h.b.tvTime.setTextColor(if (overdue) lateColor else ink)
                btnBg.shape = GradientDrawable.OVAL
                btnLp.width = dp(40); btnLp.height = dp(40)
                h.b.divider.visibility = View.GONE
            }
            1 -> { // Linha do tempo: horário colorido, trilho à esquerda, quadrado arredondado
                card.radius = 16 * d
                card.cardElevation = 0f
                card.strokeWidth = dp(1)
                card.strokeColor = line
                cardLp.topMargin = dp(10)
                place(h.b.timeBox, h.b.slotLeft, 0)
                place(h.b.btnAction, h.b.slotRight, 0)
                h.b.timeBox.setPadding(0, dp(2), 0, 0)
                h.b.timeBox.minimumWidth = dp(54)
                h.b.timeBox.gravity = Gravity.CENTER_HORIZONTAL
                h.b.tvTime.textSize = 20f
                h.b.tvTime.setTextColor(if (overdue) lateColor else p)
                btnBg.shape = GradientDrawable.RECTANGLE
                btnBg.cornerRadius = 12 * d
                btnBg.setStroke(dp(1), line)
                btnLp.width = dp(40); btnLp.height = dp(40)
                h.b.divider.visibility = View.GONE
            }
            else -> { // Lista limpa: círculo à esquerda, horário à direita, linhas agrupadas
                card.cardElevation = 0f
                card.strokeWidth = 0
                cardLp.topMargin = 0
                place(h.b.btnAction, h.b.slotLeft, 0)
                place(h.b.timeBox, h.b.slotRight, 0)
                h.b.timeBox.setPadding(0, dp(2), 0, 0)
                h.b.timeBox.minimumWidth = dp(44)
                h.b.timeBox.gravity = Gravity.END
                h.b.tvTime.textSize = 16f
                h.b.tvTime.setTextColor(if (overdue) lateColor else ink)
                btnBg.shape = GradientDrawable.OVAL
                btnLp.width = dp(30); btnLp.height = dp(30)
                h.b.divider.visibility = if (r.last) View.GONE else View.VISIBLE
                // cantos arredondados só na primeira e na última linha do grupo
                card.radius = 0f
                val big = 18 * d
                card.shapeAppearanceModel = card.shapeAppearanceModel.toBuilder()
                    .setTopLeftCornerSize(if (r.first) big else 0f)
                    .setTopRightCornerSize(if (r.first) big else 0f)
                    .setBottomLeftCornerSize(if (r.last) big else 0f)
                    .setBottomRightCornerSize(if (r.last) big else 0f)
                    .build()
            }
        }
        card.layoutParams = cardLp
        h.b.timeBox.background = timeBg
        h.b.timeBox.layoutParams = timeLp
        h.b.btnAction.background = btnBg
        h.b.btnAction.layoutParams = btnLp
        h.b.btnAction.setPadding(dp(8), dp(8), dp(8), dp(8))

        // Trilho (só na linha do tempo)
        h.b.railBox.visibility = if (style == 1) View.VISIBLE else View.GONE
        if (style == 1) {
            h.b.railLine.setBackgroundColor(line)
            val dot = GradientDrawable()
            dot.shape = GradientDrawable.OVAL
            dot.setColor(bgApp)
            dot.setStroke(dp(2), if (overdue) lateColor else if (completed) muted else p)
            h.b.railDot.background = dot
        }

        card.setOnClickListener { onClick(a) }
        h.b.btnAction.setOnClickListener { onAction(a) }
        h.b.btnDelete.setOnClickListener { onDelete(a) }
    }
}
