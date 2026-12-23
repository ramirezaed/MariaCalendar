package com.example.widget.sync

import com.example.widget.data.CalendarSubscription
import com.example.widget.data.EventSourceType
import com.example.widget.ics.ParsedCalendar
import com.example.widget.ics.ParsedEvent
import com.example.widget.model.EventPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class IcsSyncMapperTest {

    private val subscription = CalendarSubscription(
        id = "sub-1",
        name = "UNIR",
        url = "https://ejemplo.com/unir.ics",
        colorHex = EventPalette.GREEN.hex,
    )

    private fun parsedEvent(
        sourceKey: String,
        calendarName: String = "Calendario original",
        title: String = "Clase",
    ) = ParsedEvent(
        title = title,
        date = "2026-12-22",
        startTime = "09:00",
        endTime = "10:00",
        allDay = false,
        calendarName = calendarName,
        sourceKey = sourceKey,
    )

    @Test
    fun `los eventos adoptan nombre color y claves de la suscripcion`() {
        val parsed = ParsedCalendar(
            events = listOf(parsedEvent("a|uid-1|2026-12-22")),
            calendarNames = listOf("Calendario original"),
        )

        val event = IcsSyncMapper.map(subscription, parsed).single()

        assertEquals("UNIR", event.calendarName)
        assertEquals(EventPalette.GREEN.hex, event.colorHex)
        assertEquals(EventSourceType.URL, event.sourceType)
        assertEquals("sub-1", event.sourceId)
        assertEquals("url:sub-1|a|uid-1|2026-12-22", event.sourceKey)
        assertEquals("Clase", event.title)
        assertEquals("09:00", event.startTime)
    }

    @Test
    fun `el prefijo incluye la suscripcion para no chocar con archivos locales`() {
        val originalKey = "Trabajo|uid-1|2026-12-22"
        val parsed = ParsedCalendar(
            events = listOf(parsedEvent(originalKey)),
            calendarNames = listOf("Trabajo"),
        )

        val first = IcsSyncMapper.map(subscription, parsed).single()
        val other = IcsSyncMapper.map(subscription.copy(id = "sub-2"), parsed).single()

        assertNotEquals(first.sourceKey, other.sourceKey)
        assertEquals("url:sub-2|$originalKey", other.sourceKey)
    }

    @Test
    fun `el mapeo es estable y elimina claves repetidas`() {
        val parsed = ParsedCalendar(
            events = listOf(
                parsedEvent("a|uid-1|2026-12-22", title = "Primero"),
                parsedEvent("a|uid-1|2026-12-22", title = "Duplicado"),
                parsedEvent("a|uid-2|2026-12-23"),
            ),
            calendarNames = listOf("Calendario original"),
        )

        val first = IcsSyncMapper.map(subscription, parsed)
        val second = IcsSyncMapper.map(subscription, parsed)

        assertEquals(2, first.size)
        assertEquals("Primero", first.first().title)
        assertEquals(
            first.map { it.sourceKey },
            second.map { it.sourceKey },
        )
    }
}
