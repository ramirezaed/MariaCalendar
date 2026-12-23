package com.example.widget.ui

import com.example.widget.ics.ParsedCalendar
import com.example.widget.ics.ParsedEvent
import com.example.widget.model.EventPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ImportPreviewTest {

    private val today = LocalDate.of(2026, 12, 19)

    private fun event(
        title: String,
        date: String = "2026-12-19",
        calendar: String = "Trabajo",
        categories: List<String> = emptyList(),
        description: String? = null,
    ) = ParsedEvent(
        title = title,
        date = date,
        startTime = "09:00",
        endTime = "10:00",
        allDay = false,
        calendarName = calendar,
        sourceKey = "$calendar|$title|$date",
        categories = categories,
        description = description,
    )

    private fun preview(
        vararg events: ParsedEvent,
        selected: Set<String>? = null,
        calendars: Map<String, EventPalette> = emptyMap(),
    ): ImportPreviewState {
        val parsed = ParsedCalendar(
            events = events.toList(),
            calendarNames = events.map { it.calendarName }.distinct().sorted(),
        )
        return ImportPreviewState(
            parsed = parsed,
            selectedKeys = selected ?: events.map { it.sourceKey }.toSet(),
            calendarPalettes = calendars,
        )
    }

    @Test
    fun `filtra por categoria sin perder la seleccion`() {
        val reunion = event("Reunión", categories = listOf("Reuniones"))
        val comida = event("Comida", categories = listOf("Comidas"))
        val estado = preview(reunion, comida)

        val filtrado = estado.copy(category = "Reuniones")

        assertEquals(listOf(reunion.sourceKey), filtrado.visibleEvents(today).map { it.sourceKey })
        assertEquals(estado.selectedKeys, filtrado.selectedKeys)
    }

    @Test
    fun `busca sin tildes en titulo y descripcion`() {
        val estado = preview(
            event("Reunión de equipo", description = "Seguimiento semanal del proyecto"),
            event("Cena", categories = listOf("Social")),
        )

        assertEquals(
            listOf("Reunión de equipo"),
            estado.copy(searchQuery = "reunion").visibleEvents(today).map { it.title },
        )
        assertEquals(
            listOf("Reunión de equipo"),
            estado.copy(searchQuery = "SEGUIMIENTO").visibleEvents(today).map { it.title },
        )
        assertEquals(
            listOf("Cena"),
            estado.copy(searchQuery = "social").visibleEvents(today).map { it.title },
        )
        assertTrue(estado.copy(searchQuery = "inexistente").visibleEvents(today).isEmpty())
    }

    @Test
    fun `el filtro desde hoy incluye el dia actual`() {
        val ayer = event("Ayer", date = "2026-12-18")
        val hoy = event("Hoy", date = "2026-12-19")
        val manana = event("Mañana", date = "2026-12-20")
        val estado = preview(ayer, hoy, manana).copy(onlyFuture = true)

        assertEquals(
            listOf(hoy.sourceKey, manana.sourceKey),
            estado.visibleEvents(today).map { it.sourceKey },
        )
    }

    @Test
    fun `seleccionar todos visibles solo afecta a los visibles`() {
        val reunion = event("Reunión", categories = listOf("Reuniones"))
        val reunion2 = event("Reunión 2", date = "2026-12-20", categories = listOf("Reuniones"))
        val comida = event("Comida", categories = listOf("Comidas"))
        val estado = preview(reunion, reunion2, comida, selected = emptySet())
            .copy(category = "Reuniones")

        val marcado = estado.toggleVisibleSelection(today)
        assertEquals(setOf(reunion.sourceKey, reunion2.sourceKey), marcado.selectedKeys)
        assertTrue(marcado.allVisibleSelected(today))
        assertFalse(comida.sourceKey in marcado.selectedKeys)

        val desmarcado = marcado.toggleVisibleSelection(today)
        assertTrue(desmarcado.selectedKeys.isEmpty())
    }

    @Test
    fun `el color de categoria tiene prioridad sobre el lote y el calendario`() {
        val reunion = event("Reunión", categories = listOf("Reuniones"))
        val comida = event("Comida", categories = listOf("Comidas"))
        val estado = preview(
            reunion,
            comida,
            calendars = mapOf("Trabajo" to EventPalette.ORANGE),
        ).copy(
            batchPalette = EventPalette.GREEN,
            categoryPalettes = mapOf("Reuniones" to EventPalette.PINK),
        )

        assertEquals(EventPalette.PINK, estado.colorFor(reunion))
        assertEquals(EventPalette.GREEN, estado.colorFor(comida))

        val sinLote = estado.copy(batchPalette = null)
        assertEquals(EventPalette.ORANGE, sinLote.colorFor(comida))
        assertEquals(EventPalette.PINK, sinLote.colorFor(reunion))
    }

    @Test
    fun `deriva categorias de prefijos repetidos cuando no hay CATEGORIES`() {
        val estado = preview(
            event("Trabajo: reunión"),
            event("Trabajo: informe"),
            event("Personal: cena"),
        )

        assertEquals(listOf("Trabajo"), estado.categories)
        assertEquals(
            listOf("Trabajo"),
            estado.effectiveCategories(estado.parsed.events.first()),
        )
        assertTrue(
            estado.effectiveCategories(estado.parsed.events.last()).isEmpty(),
        )
        assertEquals(
            listOf("Trabajo: reunión", "Trabajo: informe"),
            estado.copy(category = "Trabajo").visibleEvents(today).map { it.title },
        )
    }
}
