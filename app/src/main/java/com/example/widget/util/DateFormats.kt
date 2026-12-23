package com.example.widget.util

import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object DateFormats {

    val SPANISH: Locale = Locale.forLanguageTag("es-ES")
    val ISO_DATE: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    val HOUR_MINUTE: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    private val SHORT_DAY_MONTH: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMM", SPANISH)
    private val FULL_DATE: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy", SPANISH)
    private val DAY_MONTH_YEAR: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMM yyyy", SPANISH)
    private val DAY_MONTH_YEAR_TIME: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm", SPANISH)

    /** Iniciales de domingo a sábado, en el mismo orden que la cuadrícula del widget. */
    val weekdayInitials: List<String> = listOf("D", "L", "M", "M", "J", "V", "S")
    val weekdayLabels: List<String> = listOf("DOM", "LUN", "MAR", "MIÉ", "JUE", "VIE", "SÁB")

    fun monthTitle(month: YearMonth): String {
        val name = month.month.getDisplayName(TextStyle.FULL, SPANISH)
        return name.replaceFirstChar { char ->
            if (char.isLowerCase()) char.titlecase(SPANISH) else char.toString()
        }
    }

    fun capitalizeSpanish(text: String): String =
        text.replaceFirstChar { char ->
            if (char.isLowerCase()) char.titlecase(SPANISH) else char.toString()
        }

    /** «Sábado, 19 de diciembre de 2026» */
    fun fullDate(date: LocalDate): String = capitalizeSpanish(date.format(FULL_DATE))

    /** «19 dic 2026» a partir de milisegundos guardados en Room. */
    fun timestampDate(millis: Long): String =
        if (millis <= 0L) {
            ""
        } else {
            java.time.Instant.ofEpochMilli(millis)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDate()
                .format(DAY_MONTH_YEAR)
        }

    /** «19 dic 2026 · 14:32» a partir de milisegundos guardados en Room. */
    fun timestampDateTime(millis: Long): String =
        if (millis <= 0L) {
            ""
        } else {
            java.time.Instant.ofEpochMilli(millis)
                .atZone(java.time.ZoneId.systemDefault())
                .format(DAY_MONTH_YEAR_TIME)
        }

    /** Rango horario legible para la app; el widget usa un guion sin espacios por espacio. */
    fun timeRange(allDay: Boolean, startTime: String, endTime: String): String =
        if (allDay) "Todo el día" else "$startTime – $endTime"

    fun monthAndYear(month: YearMonth): String = "${monthTitle(month)} ${month.year}"

    fun shortDate(date: LocalDate): String = date.format(SHORT_DAY_MONTH)

    fun weekdayShort(date: LocalDate): String = when (date.dayOfWeek.value) {
        1 -> "LUN"
        2 -> "MAR"
        3 -> "MIÉ"
        4 -> "JUE"
        5 -> "VIE"
        6 -> "SÁB"
        else -> "DOM"
    }

    fun parseDateOrNull(value: String): LocalDate? =
        runCatching { LocalDate.parse(value.trim(), ISO_DATE) }.getOrNull()

    fun parseTimeOrNull(value: String): LocalTime? =
        runCatching { LocalTime.parse(value.trim(), HOUR_MINUTE) }.getOrNull()

    fun formatTime(time: LocalTime): String = time.format(HOUR_MINUTE)

    /** «SÁB 19 dic»: fecha compacta con día de la semana para listas. */
    fun shortDateWithWeekday(date: LocalDate): String =
        "${weekdayShort(date)} ${shortDate(date)}"

    /** Índice estable para guardar el mes mostrado por cada widget. */
    fun monthIndex(month: YearMonth): Int = month.year * 12 + (month.monthValue - 1)

    fun monthFromIndex(index: Int): YearMonth =
        YearMonth.of(Math.floorDiv(index, 12), Math.floorMod(index, 12) + 1)
}
