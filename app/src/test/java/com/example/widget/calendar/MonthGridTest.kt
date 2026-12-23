package com.example.widget.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class MonthGridTest {

    @Test
    fun `diciembre de 2026 tiene cinco semanas y empieza en domingo`() {
        val grid = MonthGrid.of(YearMonth.of(2026, 12), LocalDate.of(2026, 12, 19))

        assertEquals(5, grid.weeks.size)
        assertTrue(grid.weeks.all { it.size == 7 })
        assertEquals(LocalDate.of(2026, 11, 29), grid.visibleStart)
        assertEquals(LocalDate.of(2027, 1, 2), grid.visibleEnd)
        assertEquals(2026, grid.weeks.first().first().date.year)
        assertEquals(11, grid.weeks.first().first().date.monthValue)
        assertEquals(2027, grid.weeks.last().last().date.year)
    }

    @Test
    fun `marca el dia de hoy y los dias fuera del mes`() {
        val grid = MonthGrid.of(YearMonth.of(2026, 12), LocalDate.of(2026, 12, 19))
        val days = grid.allDays

        val today = days.single { it.isToday }
        assertEquals(LocalDate.of(2026, 12, 19), today.date)
        assertTrue(today.inCurrentMonth)

        val cell19 = grid.weeks[2][6]
        assertEquals(LocalDate.of(2026, 12, 19), cell19.date)
        assertTrue(cell19.isToday)

        assertEquals(31, days.count { it.inCurrentMonth })
        assertEquals(4, days.count { !it.inCurrentMonth })
        // Noviembre de 2026: días 29 y 30.
        assertEquals(
            listOf(LocalDate.of(2026, 11, 29), LocalDate.of(2026, 11, 30)),
            grid.weeks.first().take(2).map { it.date },
        )
        assertFalse(grid.weeks.first().first().inCurrentMonth)
    }

    @Test
    fun `febrero de 2026 se completa a cinco semanas`() {
        val grid = MonthGrid.of(YearMonth.of(2026, 2), LocalDate.of(2026, 2, 10))

        // Febrero de 2026 empieza en domingo y tiene 28 días: solo necesita 4 semanas,
        // pero el widget mantiene un mínimo de 5 filas.
        assertEquals(5, grid.weeks.size)
        assertEquals(LocalDate.of(2026, 2, 1), grid.visibleStart)
        assertEquals(LocalDate.of(2026, 3, 7), grid.visibleEnd)
        assertEquals(28, grid.allDays.count { it.inCurrentMonth })
        // Una fecha de hoy fuera del mes visible no se marca.
        assertTrue(MonthGrid.of(YearMonth.of(2026, 2), LocalDate.of(2026, 3, 7)).allDays.last().isToday)
    }

    @Test
    fun `agosto de 2026 necesita seis semanas`() {
        val grid = MonthGrid.of(YearMonth.of(2026, 8), LocalDate.of(2026, 8, 1))

        assertEquals(6, grid.weeks.size)
        assertEquals(LocalDate.of(2026, 7, 26), grid.visibleStart)
        assertEquals(LocalDate.of(2026, 9, 5), grid.visibleEnd)
        assertTrue(grid.weeks.first().first().date.dayOfWeek.value == 7) // domingo
        assertTrue(grid.weeks.all { week -> week.first().date.dayOfWeek.value == 7 })
    }

    @Test
    fun `mes que empieza en domingo no tiene dias iniciales de relleno`() {
        val grid = MonthGrid.of(YearMonth.of(2026, 11), LocalDate.of(2026, 11, 1))

        assertEquals(5, grid.weeks.size)
        assertEquals(LocalDate.of(2026, 11, 1), grid.visibleStart)
        assertTrue(grid.weeks.first().first().inCurrentMonth)
        assertEquals(30, grid.allDays.count { it.inCurrentMonth })
    }

    @Test
    fun `todos los dias son consecutivos y empiezan en domingo`() {
        YearMonth.of(2026, 1).let { start ->
            repeat(24) { offset ->
                val month = start.plusMonths(offset.toLong())
                val grid = MonthGrid.of(month, month.atDay(15))
                assertTrue(grid.weeks.size in 5..6)
                assertEquals(0, grid.weeks.first().first().date.dayOfWeek.value % 7)
                val dates = grid.allDays.map { it.date }
                dates.zipWithNext().forEach { (a, b) ->
                    assertEquals(a.plusDays(1), b)
                }
                assertEquals(month.lengthOfMonth(), grid.allDays.count { it.inCurrentMonth })
                assertEquals(1, grid.allDays.count { it.isToday })
            }
        }
    }
}
