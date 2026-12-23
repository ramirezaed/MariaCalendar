package com.example.widget.sync

import com.example.widget.data.EventSourceType
import com.example.widget.model.EventPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class DeviceEventMapperTest {

    private val utc = ZoneOffset.UTC
    private val madrid = ZoneId.of("Europe/Madrid")

    private fun millis(iso: String): Long = Instant.parse(iso).toEpochMilli()

    private fun timed(
        begin: String,
        end: String,
        title: String? = "Reunión",
        status: Int? = 1,
        eventId: Long = 42L,
    ) = DeviceEventInstance(
        eventId = eventId,
        beginMillis = millis(begin),
        endMillis = millis(end),
        title = title,
        allDay = false,
        status = status,
    )

    @Test
    fun `evento de un dia se convierte a la zona local`() {
        val events = DeviceEventMapper.map(
            instance = timed("2026-12-22T09:00:00Z", "2026-12-22T10:30:00Z", title = "  Clase  "),
            calendarId = "7",
            calendarName = "UNIR",
            colorHex = EventPalette.GREEN.hex,
            zone = madrid,
        )

        assertEquals(1, events.size)
        val event = events.single()
        assertEquals("Clase", event.title)
        assertEquals("2026-12-22", event.date)
        assertEquals("10:00", event.startTime)
        assertEquals("11:30", event.endTime)
        assertFalse(event.allDay)
        assertEquals("UNIR", event.calendarName)
        assertEquals(EventPalette.GREEN.hex, event.colorHex)
        assertEquals(EventSourceType.DEVICE, event.sourceType)
        assertEquals("7", event.sourceId)
        assertEquals(
            "device:7|42|${millis("2026-12-22T09:00:00Z")}|2026-12-22",
            event.sourceKey,
        )
    }

    @Test
    fun `evento de varios dias se divide en una fila por dia`() {
        val events = DeviceEventMapper.map(
            instance = timed("2026-12-22T22:00:00Z", "2026-12-24T01:00:00Z"),
            calendarId = "7",
            calendarName = "Trabajo",
            colorHex = EventPalette.LAVENDER.hex,
            zone = utc,
        )

        assertEquals(listOf("2026-12-22", "2026-12-23", "2026-12-24"), events.map { it.date })
        assertEquals(listOf("22:00", "00:00", "00:00"), events.map { it.startTime })
        assertEquals(listOf("23:59", "23:59", "01:00"), events.map { it.endTime })
        assertTrue(events.all { !it.allDay })
        assertEquals(3, events.map { it.sourceKey }.distinct().size)
    }

    @Test
    fun `un evento que termina a medianoche no ocupa el dia siguiente`() {
        val events = DeviceEventMapper.map(
            instance = timed("2026-12-22T22:00:00Z", "2026-12-23T00:00:00Z"),
            calendarId = "7",
            calendarName = "Trabajo",
            colorHex = EventPalette.LAVENDER.hex,
            zone = utc,
        )

        assertEquals(1, events.size)
        assertEquals("2026-12-22", events.single().date)
        assertEquals("22:00", events.single().startTime)
        assertEquals("23:59", events.single().endTime)
    }

    @Test
    fun `evento de dia completo usa fechas UTC y fin exclusivo`() {
        val begin = millis("2026-12-24T00:00:00Z")
        val end = millis("2026-12-26T00:00:00Z")
        val events = DeviceEventMapper.map(
            instance = DeviceEventInstance(
                eventId = 9,
                beginMillis = begin,
                endMillis = end,
                title = "Vacaciones",
                allDay = true,
                status = 1,
            ),
            calendarId = "3",
            calendarName = "Feriados",
            colorHex = EventPalette.YELLOW.hex,
            zone = madrid,
        )

        assertEquals(listOf("2026-12-24", "2026-12-25"), events.map { it.date })
        assertTrue(events.all { it.allDay && it.startTime == "00:00" && it.endTime == "23:59" })
        assertEquals(
            listOf(
                "device:3|9|$begin|2026-12-24",
                "device:3|9|$begin|2026-12-25",
            ),
            events.map { it.sourceKey },
        )
    }

    @Test
    fun `un dia completo sin fin valido sigue mostrando al menos un dia`() {
        val begin = millis("2026-12-24T00:00:00Z")
        val events = DeviceEventMapper.map(
            instance = DeviceEventInstance(5, begin, begin, "Feriado", true, 1),
            calendarId = "3",
            calendarName = "Feriados",
            colorHex = EventPalette.YELLOW.hex,
            zone = utc,
        )

        assertEquals(1, events.size)
        assertEquals("2026-12-24", events.single().date)
    }

    @Test
    fun `eventos cancelados o con fin anterior al inicio se omiten`() {
        val cancelled = DeviceEventMapper.map(
            instance = timed(
                "2026-12-22T09:00:00Z",
                "2026-12-22T10:00:00Z",
                status = DeviceEventMapper.STATUS_CANCELLED,
            ),
            calendarId = "1",
            calendarName = "UNIR",
            colorHex = EventPalette.LAVENDER.hex,
            zone = utc,
        )
        val invalid = DeviceEventMapper.map(
            instance = timed("2026-12-22T10:00:00Z", "2026-12-22T09:00:00Z"),
            calendarId = "1",
            calendarName = "UNIR",
            colorHex = EventPalette.LAVENDER.hex,
            zone = utc,
        )

        assertTrue(cancelled.isEmpty())
        assertTrue(invalid.isEmpty())
    }

    @Test
    fun `titulo vacio y color desconocido usan valores por defecto`() {
        val events = DeviceEventMapper.map(
            instance = timed(
                "2026-12-22T09:00:00Z",
                "2026-12-22T10:00:00Z",
                title = "   ",
            ),
            calendarId = "1",
            calendarName = "UNIR",
            colorHex = "#123456",
            zone = utc,
        )

        assertEquals("(Sin título)", events.single().title)
        assertEquals(EventPalette.LAVENDER.hex, events.single().colorHex)
    }

    @Test
    fun `la ventana de fechas recorta los dias fuera de rango`() {
        val begin = millis("2026-12-24T00:00:00Z")
        val end = millis("2026-12-27T00:00:00Z")
        val events = DeviceEventMapper.map(
            instance = DeviceEventInstance(9, begin, end, "Vacaciones", true, 1),
            calendarId = "3",
            calendarName = "Feriados",
            colorHex = EventPalette.YELLOW.hex,
            zone = utc,
            windowStart = LocalDate.of(2026, 12, 25),
            windowEnd = LocalDate.of(2026, 12, 26),
        )

        assertEquals(listOf("2026-12-25", "2026-12-26"), events.map { it.date })
    }

    @Test
    fun `mapAll conserva todas las instancias y sus claves son distintas`() {
        val events = DeviceEventMapper.mapAll(
            instances = listOf(
                timed("2026-12-22T09:00:00Z", "2026-12-22T10:00:00Z", eventId = 1),
                timed("2026-12-29T09:00:00Z", "2026-12-29T10:00:00Z", eventId = 1),
                timed("2026-12-22T11:00:00Z", "2026-12-22T12:00:00Z", eventId = 2),
            ),
            calendarId = "1",
            calendarName = "UNIR",
            colorHex = EventPalette.PINK.hex,
            zone = utc,
        )

        assertEquals(3, events.size)
        assertEquals(3, events.map { it.sourceKey }.distinct().size)
        assertNotEquals(events[0].sourceKey, events[1].sourceKey)
    }
}
