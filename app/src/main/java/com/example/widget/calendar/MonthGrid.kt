package com.example.widget.calendar

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.ceil

data class CalendarDay(
    val date: LocalDate,
    val inCurrentMonth: Boolean,
    val isToday: Boolean,
)

/**
 * Cuadrícula mensual que empieza en domingo, como la referencia visual.
 * Se muestran como mínimo 5 semanas para mantener una altura estable en el widget.
 */
data class MonthGrid(
    val month: YearMonth,
    val weeks: List<List<CalendarDay>>,
) {
    val visibleStart: LocalDate get() = weeks.first().first().date
    val visibleEnd: LocalDate get() = weeks.last().last().date

    val allDays: List<CalendarDay> get() = weeks.flatten()

    companion object {
        fun of(month: YearMonth, today: LocalDate = LocalDate.now()): MonthGrid {
            val firstOfMonth = month.atDay(1)
            // DayOfWeek.value: lunes = 1 ... domingo = 7.
            val leadingDays = firstOfMonth.dayOfWeek.value % 7
            val naturalWeeks = ceil((leadingDays + month.lengthOfMonth()) / 7.0).toInt()
            val weekCount = naturalWeeks.coerceAtLeast(5)
            val gridStart = firstOfMonth.minusDays(leadingDays.toLong())

            val weeks = (0 until weekCount).map { weekIndex ->
                (0 until 7).map { dayIndex ->
                    val date = gridStart.plusDays((weekIndex * 7 + dayIndex).toLong())
                    CalendarDay(
                        date = date,
                        inCurrentMonth = YearMonth.from(date) == month,
                        isToday = date == today,
                    )
                }
            }
            return MonthGrid(month = month, weeks = weeks)
        }
    }
}
