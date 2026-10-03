package com.willian.agenda.widget

import com.willian.agenda.ui.Lang
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.willian.agenda.MainActivity
import com.willian.agenda.R
import com.willian.agenda.data.Atividade
import com.willian.agenda.data.Schedule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.IsoFields
import java.util.Locale

object WidgetRenderer {
    private const val OPAQUE = 0xFF shl 24
    private val DOT_RES = intArrayOf(
        R.drawable.dot_0, R.drawable.dot_1, R.drawable.dot_2,
        R.drawable.dot_3, R.drawable.dot_4, R.drawable.dot_5
    )
    private const val PI_FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun dim(c: Int, alpha: Int = 0x66): Int = (c and 0x00FFFFFF) or (alpha shl 24)

    fun build(
        ctx: Context,
        widgetId: Int,
        s: WidgetSettings,
        offset: Int,
        items: List<Atividade>,
        interactive: Boolean = true
    ): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_calendar)
        val c = Lang.wrap(ctx)           // textos no idioma escolhido no app
        val loc = Lang.locale(ctx)
        val today = LocalDate.now()
        val month = YearMonth.from(today).plusMonths(offset.toLong())
        val first = month.atDay(1)
        val last = month.atEndOfMonth()
        val lead = ((first.dayOfWeek.value % 7) - s.firstDay + 7) % 7
        val gridStart = first.minusDays(lead.toLong())
        val sp = s.fontSp.toFloat()

        // Bolinha: tamanho escolhido nas configurações; o número do dia sobe para abrir espaço.
        val dotIdx = s.dotSize.coerceIn(0, DotSizes.dp.size - 1)
        val density = ctx.resources.displayMetrics.density
        val boxPadBottom = if (s.showDots) ((DotSizes.dp[dotIdx] - 1) * density).toInt() else 0

        fun size(id: Int, v: Float) = rv.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, v)

        // Fundo: cor + transparência
        rv.setInt(R.id.widget_bg, "setColorFilter", s.bgColor or OPAQUE)
        rv.setInt(R.id.widget_bg, "setImageAlpha", s.bgOpacity * 255 / 100)

        // Cabeçalho
        val title = month.month.getDisplayName(TextStyle.FULL, loc)
            .replaceFirstChar { it.uppercase(loc) } + " " + month.year
        rv.setTextViewText(R.id.tv_title, title)
        rv.setTextColor(R.id.tv_title, s.headerColor)
        size(R.id.tv_title, sp * 1.7f)
        for (id in intArrayOf(R.id.btn_cfg, R.id.btn_prev, R.id.btn_today, R.id.btn_next)) {
            rv.setTextColor(id, s.headerColor)
        }
        size(R.id.btn_cfg, sp * 1.1f)
        size(R.id.btn_today, sp * 1.1f)
        size(R.id.btn_prev, sp * 1.6f)
        size(R.id.btn_next, sp * 1.6f)

        // Dias da semana
        val allDays = listOf(
            R.string.wd_sun, R.string.wd_mon, R.string.wd_tue, R.string.wd_wed,
            R.string.wd_thu, R.string.wd_fri, R.string.wd_sat
        )
        val order = if (s.firstDay == 0) allDays else allDays.drop(1) + allDays.first()
        val names = order.map { c.getString(it) }
        for (i in 0..6) {
            val weekend = if (s.firstDay == 0) (i == 0 || i == 6) else (i >= 5)
            val id = WidgetIds.weekdayLabels[i]
            rv.setTextViewText(id, names[i])
            rv.setTextColor(id, if (weekend) s.weekendColor else s.headerColor)
            size(id, sp * 0.85f)
        }
        val wkVis = if (s.showWeekNumbers) View.VISIBLE else View.GONE
        rv.setViewVisibility(R.id.lbl_wk, wkVis)
        rv.setTextViewText(R.id.lbl_wk, c.getString(R.string.w_week))
        rv.setTextViewText(R.id.btn_cfg, c.getString(R.string.w_cfg))
        rv.setTextViewText(R.id.btn_today, c.getString(R.string.w_today))
        rv.setTextColor(R.id.lbl_wk, s.weekNumColor)
        size(R.id.lbl_wk, sp * 0.8f)

        // Linhas (a 6ª some quando o mês não precisa dela)
        for (r in 0..5) {
            val rowStart = gridStart.plusDays(r * 7L)
            val visible = r == 0 || !rowStart.isAfter(last)
            rv.setViewVisibility(WidgetIds.rows[r], if (visible) View.VISIBLE else View.GONE)
            if (!visible) continue
            val thursday = rowStart.plusDays(if (s.firstDay == 0) 4L else 3L)
            val wk = WidgetIds.weekNum[r]
            rv.setTextViewText(wk, thursday.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR).toString())
            rv.setTextColor(wk, s.weekNumColor)
            rv.setViewVisibility(wk, wkVis)
            size(wk, sp * 0.8f)
        }

        // Células
        for (i in 0..41) {
            val row = i / 7
            if (row > 0 && gridStart.plusDays(row * 7L).isAfter(last)) continue

            val d = gridStart.plusDays(i.toLong())
            val inMonth = YearMonth.from(d) == month
            val isToday = d == today
            val weekend = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY

            val color = when {
                isToday -> s.todayText
                !inMonth -> dim(if (weekend) s.weekendColor else s.textColor)
                weekend -> s.weekendColor
                else -> s.textColor
            }
            rv.setTextViewText(WidgetIds.dayText[i], d.dayOfMonth.toString())
            rv.setTextColor(WidgetIds.dayText[i], color)
            size(WidgetIds.dayText[i], sp)

            rv.setViewVisibility(WidgetIds.todayBg[i], if (isToday) View.VISIBLE else View.GONE)
            if (isToday) rv.setInt(WidgetIds.todayBg[i], "setColorFilter", s.todayBg or OPAQUE)

            rv.setViewPadding(WidgetIds.box[i], 0, 0, 0, boxPadBottom)
            rv.setImageViewResource(WidgetIds.dot[i], DOT_RES[dotIdx])
            val hasDot = s.showDots && items.any { Schedule.occursOn(it, d) }
            rv.setViewVisibility(WidgetIds.dot[i], if (hasDot) View.VISIBLE else View.INVISIBLE)
            if (hasDot) {
                rv.setInt(WidgetIds.dot[i], "setColorFilter", s.dotColor or OPAQUE)
                rv.setInt(WidgetIds.dot[i], "setImageAlpha", if (inMonth || isToday) 255 else 110)
            }

            if (interactive) {
                val open = Intent(ctx, MainActivity::class.java)
                open.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                open.putExtra(MainActivity.EXTRA_DATE, d.toString())
                rv.setOnClickPendingIntent(
                    WidgetIds.cells[i],
                    PendingIntent.getActivity(ctx, widgetId * 100 + i, open, PI_FLAGS)
                )
            }
        }

        if (interactive) {
            fun broadcast(action: String, rc: Int): PendingIntent {
                val i = Intent(ctx, CalendarWidgetProvider::class.java).setAction(action)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                return PendingIntent.getBroadcast(ctx, widgetId * 100 + rc, i, PI_FLAGS)
            }
            rv.setOnClickPendingIntent(R.id.btn_prev, broadcast(CalendarWidgetProvider.ACTION_PREV, 50))
            rv.setOnClickPendingIntent(R.id.btn_next, broadcast(CalendarWidgetProvider.ACTION_NEXT, 51))
            rv.setOnClickPendingIntent(R.id.btn_today, broadcast(CalendarWidgetProvider.ACTION_TODAY, 52))

            val cfg = Intent(ctx, WidgetConfigActivity::class.java)
            cfg.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            cfg.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            rv.setOnClickPendingIntent(R.id.btn_cfg, PendingIntent.getActivity(ctx, widgetId * 100 + 53, cfg, PI_FLAGS))

            val app = Intent(ctx, MainActivity::class.java)
            app.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            rv.setOnClickPendingIntent(R.id.tv_title, PendingIntent.getActivity(ctx, widgetId * 100 + 54, app, PI_FLAGS))
        }
        return rv
    }
}
