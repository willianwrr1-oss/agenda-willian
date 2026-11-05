package com.willian.agenda.ui

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.google.android.material.button.MaterialButton
import com.willian.agenda.R

/** Preferências visuais do app: modo claro/escuro/sistema e cores de destaque. */
object AppTheme {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    fun mode(ctx: Context): Int = sp(ctx).getInt("night_mode", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

    fun setMode(ctx: Context, mode: Int) {
        sp(ctx).edit().putInt("night_mode", mode).apply()
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    /** Layout da tela inicial: 0 = Painel, 1 = Linha do tempo, 2 = Lista limpa. */
    fun layout(ctx: Context): Int = sp(ctx).getInt("home_layout", 0).coerceIn(0, 2)

    fun setLayout(ctx: Context, value: Int) = sp(ctx).edit().putInt("home_layout", value).apply()

    /** Mostrar a notificação (janela no topo) quando um aviso dispara. */
    fun showNotification(ctx: Context): Boolean = sp(ctx).getBoolean("show_notif", true)

    fun setShowNotification(ctx: Context, value: Boolean) = sp(ctx).edit().putBoolean("show_notif", value).apply()

    fun applySavedMode(ctx: Context) = AppCompatDelegate.setDefaultNightMode(mode(ctx))

    /** Use sempre um contexto de Activity (assim a cor padrão acompanha claro/escuro). */
    fun isNight(ctx: Context): Boolean =
        (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private val blues = setOf(0xFF2563EB.toInt(), 0xFF60A5FA.toInt())
    private val purples = setOf(0xFF6A50A3.toInt(), 0xFF9575CD.toInt())

    /** No modo noturno o azul padrão vira branco; cores escolhidas pelo usuário são mantidas. */
    fun primary(ctx: Context): Int {
        val c = sp(ctx).getInt("primary", ContextCompat.getColor(ctx, R.color.accent_primary))
        return if (isNight(ctx) && c in blues) Color.WHITE else c
    }

    fun secondary(ctx: Context): Int {
        val c = sp(ctx).getInt("secondary", ContextCompat.getColor(ctx, R.color.accent_secondary))
        return if (isNight(ctx) && c in purples) 0xFFD1D5DB.toInt() else c
    }

    /** Vermelho (atrasado) no claro; amarelo no noturno. */
    fun late(ctx: Context): Int = if (isNight(ctx)) 0xFFFACC15.toInt() else 0xFFC2410C.toInt()
    fun dot(ctx: Context): Int = if (isNight(ctx)) 0xFFFACC15.toInt() else 0xFFE5484D.toInt()

    fun setPrimary(ctx: Context, c: Int) = sp(ctx).edit().putInt("primary", c).apply()
    fun setSecondary(ctx: Context, c: Int) = sp(ctx).edit().putInt("secondary", c).apply()

    fun resetColors(ctx: Context) = sp(ctx).edit().remove("primary").remove("secondary").apply()

    fun onColor(bg: Int): Int = if (ColorUtils.calculateLuminance(bg) > 0.55) Color.BLACK else Color.WHITE

    fun tintButton(btn: MaterialButton, color: Int) {
        btn.backgroundTintList = ColorStateList.valueOf(color)
        btn.setTextColor(onColor(color))
    }

    /** Temas prontos: texto (recurso), cor principal, cor secundária. */
    val presets: List<Triple<Int, Int, Int>> = listOf(
        Triple(R.string.preset_blue, 0xFF2563EB.toInt(), 0xFF6A50A3.toInt()),
        Triple(R.string.preset_teal, 0xFF14B8A6.toInt(), 0xFF0F766E.toInt()),
        Triple(R.string.preset_green, 0xFF16A34A.toInt(), 0xFF0F766E.toInt()),
        Triple(R.string.preset_purple, 0xFF7C3AED.toInt(), 0xFFDB2777.toInt()),
        Triple(R.string.preset_orange, 0xFFEA580C.toInt(), 0xFF92400E.toInt()),
        Triple(R.string.preset_pink, 0xFFDB2777.toInt(), 0xFF7C3AED.toInt()),
        Triple(R.string.preset_graphite, 0xFF374151.toInt(), 0xFF6B7280.toInt())
    )
}
