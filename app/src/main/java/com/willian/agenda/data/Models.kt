package com.willian.agenda.data

import androidx.annotation.StringRes
import com.willian.agenda.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

enum class Repeat(@StringRes val labelRes: Int) {
    NONE(R.string.rep_none),
    DAILY(R.string.rep_daily),
    WEEKDAYS(R.string.rep_weekdays),
    WEEKLY(R.string.rep_weekly),
    MONTHLY(R.string.rep_monthly),
    YEARLY(R.string.rep_yearly);

    companion object {
        fun fromName(name: String?): Repeat = values().firstOrNull { it.name == name } ?: NONE
    }
}

data class Atividade(
    val id: Long = 0,
    val title: String,
    val description: String,
    val date: LocalDate,
    val time: LocalTime,
    val repeat: Repeat,
    val sound: Boolean,
    val done: Boolean = false,
    val doneAt: LocalDateTime? = null,
    val soundUri: String? = null,   // null = usar o som padrão do app
    val soundName: String? = null
)

object Search {
    private val accents = Regex("\\p{M}+")

    fun norm(s: String): String =
        java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(accents, "")

    /** Busca por nome ou descrição, ignorando acentos e maiúsculas. */
    fun matches(a: Atividade, query: String): Boolean {
        val q = norm(query.trim())
        if (q.isEmpty()) return true
        return norm(a.title).contains(q) || norm(a.description).contains(q)
    }
}

object Schedule {

    /** A atividade acontece neste dia (considerando a repetição)? */
    fun occursOn(a: Atividade, day: LocalDate): Boolean {
        if (day.isBefore(a.date)) return false
        return when (a.repeat) {
            Repeat.NONE -> day == a.date
            Repeat.DAILY -> true
            Repeat.WEEKDAYS -> day.dayOfWeek != DayOfWeek.SATURDAY && day.dayOfWeek != DayOfWeek.SUNDAY
            Repeat.WEEKLY -> day.dayOfWeek == a.date.dayOfWeek
            Repeat.MONTHLY -> day.dayOfMonth == minOf(a.date.dayOfMonth, day.lengthOfMonth())
            Repeat.YEARLY -> day.monthValue == a.date.monthValue &&
                day.dayOfMonth == minOf(a.date.dayOfMonth, day.lengthOfMonth())
        }
    }

    /** Próxima ocorrência estritamente posterior a [after], ou null se não houver. */
    fun next(a: Atividade, after: LocalDateTime): LocalDateTime? {
        if (a.repeat == Repeat.NONE) {
            val dt = LocalDateTime.of(a.date, a.time)
            return if (dt.isAfter(after)) dt else null
        }
        val start = if (after.toLocalDate().isAfter(a.date)) after.toLocalDate() else a.date
        for (i in 0L until 800L) {
            val day = start.plusDays(i)
            if (occursOn(a, day)) {
                val dt = LocalDateTime.of(day, a.time)
                if (dt.isAfter(after)) return dt
            }
        }
        return null
    }
}
