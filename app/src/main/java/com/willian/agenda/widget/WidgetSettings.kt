package com.willian.agenda.widget

import android.content.Context

data class WidgetSettings(
    var bgColor: Int = 0xFFFFFFFF.toInt(),
    var bgOpacity: Int = 100,            // 0..100 (%) — transparência = 100 - opacidade
    var textColor: Int = 0xFF1F2937.toInt(),
    var headerColor: Int = 0xFF1F2937.toInt(),
    var weekendColor: Int = 0xFFB91C1C.toInt(),
    var weekNumColor: Int = 0xFF6B7280.toInt(),
    var todayBg: Int = 0xFF2563EB.toInt(),
    var todayText: Int = 0xFFFFFFFF.toInt(),
    var dotColor: Int = 0xFFE53935.toInt(),
    var showWeekNumbers: Boolean = true,
    var showDots: Boolean = true,
    var fontSp: Int = 13,                // 8..22
    var firstDay: Int = 0,               // 0 = domingo, 1 = segunda
    var dotSize: Int = 2                 // 0..5 (índice em DotSizes.dp)
) {
    fun copyColorsFrom(o: WidgetSettings) {
        bgColor = o.bgColor
        bgOpacity = o.bgOpacity
        textColor = o.textColor
        headerColor = o.headerColor
        weekendColor = o.weekendColor
        weekNumColor = o.weekNumColor
        todayBg = o.todayBg
        todayText = o.todayText
        dotColor = o.dotColor
    }
}

/** Tamanhos disponíveis para a bolinha de atividade (em dp). */
object DotSizes {
    val dp = intArrayOf(8, 10, 13, 16, 20, 24)
}

object WidgetPresets {
    fun light() = WidgetSettings()

    fun dark() = WidgetSettings(
        bgColor = 0xFF111827.toInt(), bgOpacity = 100,
        textColor = 0xFFF9FAFB.toInt(), headerColor = 0xFFF9FAFB.toInt(),
        weekendColor = 0xFFFCA5A5.toInt(), weekNumColor = 0xFF9CA3AF.toInt(),
        todayBg = 0xFF3B82F6.toInt(), todayText = 0xFFFFFFFF.toInt(), dotColor = 0xFFEF4444.toInt()
    )

    fun glass() = WidgetSettings(
        bgColor = 0xFF000000.toInt(), bgOpacity = 35,
        textColor = 0xFFFFFFFF.toInt(), headerColor = 0xFFFFFFFF.toInt(),
        weekendColor = 0xFFFCA5A5.toInt(), weekNumColor = 0xFFD1D5DB.toInt(),
        todayBg = 0xFF3B82F6.toInt(), todayText = 0xFFFFFFFF.toInt(), dotColor = 0xFFEF4444.toInt()
    )
}

/** Configurações guardadas por widget (cada widget na tela tem as suas). */
object WidgetPrefs {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("widget_prefs", Context.MODE_PRIVATE)

    fun load(ctx: Context, id: Int): WidgetSettings {
        val p = sp(ctx)
        val d = WidgetSettings()
        return WidgetSettings(
            bgColor = p.getInt("${id}_bg", d.bgColor),
            bgOpacity = p.getInt("${id}_opacity", d.bgOpacity),
            textColor = p.getInt("${id}_text", d.textColor),
            headerColor = p.getInt("${id}_header", d.headerColor),
            weekendColor = p.getInt("${id}_weekend", d.weekendColor),
            weekNumColor = p.getInt("${id}_weeknum", d.weekNumColor),
            todayBg = p.getInt("${id}_todaybg", d.todayBg),
            todayText = p.getInt("${id}_todaytext", d.todayText),
            dotColor = p.getInt("${id}_dot_red", d.dotColor),
            showWeekNumbers = p.getBoolean("${id}_showweek", d.showWeekNumbers),
            showDots = p.getBoolean("${id}_showdots", d.showDots),
            fontSp = p.getInt("${id}_font", d.fontSp),
            firstDay = p.getInt("${id}_firstday", d.firstDay),
            dotSize = p.getInt("${id}_dot_size", d.dotSize)
        )
    }

    fun save(ctx: Context, id: Int, s: WidgetSettings) {
        sp(ctx).edit()
            .putInt("${id}_bg", s.bgColor)
            .putInt("${id}_opacity", s.bgOpacity)
            .putInt("${id}_text", s.textColor)
            .putInt("${id}_header", s.headerColor)
            .putInt("${id}_weekend", s.weekendColor)
            .putInt("${id}_weeknum", s.weekNumColor)
            .putInt("${id}_todaybg", s.todayBg)
            .putInt("${id}_todaytext", s.todayText)
            .putInt("${id}_dot_red", s.dotColor)
            .putBoolean("${id}_showweek", s.showWeekNumbers)
            .putBoolean("${id}_showdots", s.showDots)
            .putInt("${id}_font", s.fontSp)
            .putInt("${id}_firstday", s.firstDay)
            .putInt("${id}_dot_size", s.dotSize)
            .apply()
    }

    fun delete(ctx: Context, id: Int) {
        val p = sp(ctx)
        val e = p.edit()
        p.all.keys.filter { it.startsWith("${id}_") }.forEach { e.remove(it) }
        e.apply()
    }

    fun offset(ctx: Context, id: Int): Int = sp(ctx).getInt("${id}_offset", 0)

    fun setOffset(ctx: Context, id: Int, value: Int) {
        sp(ctx).edit().putInt("${id}_offset", value).apply()
    }
}
