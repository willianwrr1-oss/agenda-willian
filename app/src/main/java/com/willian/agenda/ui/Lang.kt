package com.willian.agenda.ui

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.willian.agenda.alarm.Notifications
import com.willian.agenda.widget.CalendarWidgetProvider
import java.util.Locale

/** Idioma do app: Português (Brasil), Inglês (Reino Unido) ou Espanhol (Espanha). */
object Lang {
    const val PT = "pt"
    const val EN = "en"
    const val ES = "es"

    private fun sp(ctx: Context) = ctx.getSharedPreferences("lang_prefs", Context.MODE_PRIVATE)

    fun stored(ctx: Context): String? = sp(ctx).getString("lang", null)

    /** Idioma em uso: o escolhido no app; sem escolha, o do aparelho (se for en/es), senão português. */
    fun current(ctx: Context): String {
        stored(ctx)?.let { return it }
        return when (Locale.getDefault().language) {
            "en" -> EN
            "es" -> ES
            else -> PT
        }
    }

    fun locale(ctx: Context): Locale = when (current(ctx)) {
        EN -> Locale.UK
        ES -> Locale("es", "ES")
        else -> Locale("pt", "BR")
    }

    private fun tag(code: String): String = when (code) {
        EN -> "en-GB"
        ES -> "es-ES"
        else -> "pt-BR"
    }

    /** Reaplica o idioma salvo (chamado ao abrir o app). */
    fun applySaved(ctx: Context) {
        val code = stored(ctx) ?: return
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag(code)))
    }

    /** Troca o idioma: salva, recria as telas, os canais de notificação e o widget. */
    fun set(ctx: Context, code: String) {
        sp(ctx).edit().putString("lang", code).apply()
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag(code)))
        try {
            Notifications.createChannels(ctx)
            CalendarWidgetProvider.refresh(ctx)
        } catch (_: Exception) {
        }
    }

    /**
     * Contexto com o idioma do app, para textos criados fora de telas
     * (notificações, widget, serviços), onde o Android não troca o idioma sozinho.
     */
    fun wrap(ctx: Context): Context {
        val cfg = Configuration(ctx.resources.configuration)
        cfg.setLocale(locale(ctx))
        return ctx.createConfigurationContext(cfg)
    }
}
