package com.example.widget.ics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

class IcsParserTest {

    private val madrid = ZoneId.of("Europe/Madrid")

    private fun parser(
        today: LocalDate = LocalDate.of(2026, 12, 19),
        monthsBack: Long = 1,
        monthsForward: Long = 2,
    ) = IcsParser(
        displayZone = madrid,
        today = today,
        monthsBack = monthsBack,
        monthsForward = monthsForward,
    )

    private fun ics(body: String): String = buildString {
        append("BEGIN:VCALENDAR\r\n")
        append("VERSION:2.0\r\n")
        append("PRODID:-//Test//Calendario//ES\r\n")
        append(body.trimIndent().replace("\n", "\r\n"))
        append("\r\nEND:VCALENDAR\r\n")
    }

    @Test
    fun `parsea evento simple con titulo plegado y escapes`() {
        val raw = ics(
            """
            X-WR-CALNAME:Trabajo
            BEGIN:VEVENT
            UID:simple-1
            DTSTART;TZID=Europe/Madrid:20261219T090000
            DTEND;TZID=Europe/Madrid:20261219T103000
            SUMMARY:Reunión de equipo con un título muy largo que se 
             pliega en varias líneas\, con coma y\; punto y coma
            END:VEVENT
            """.trimIndent()
        )

        val result = parser().parse(raw)

        assertEquals(1, result.events.size)
        assertEquals(listOf("Trabajo"), result.calendarNames)
        val event = result.events.single()
        assertEquals("Reunión de equipo con un título muy largo que se pliega en varias líneas, con coma y; punto y coma", event.title)
        assertEquals("2026-12-19", event.date)
        assertEquals("09:00", event.startTime)
        assertEquals("10:30", event.endTime)
        assertEquals(false, event.allDay)
        assertEquals("Trabajo", event.calendarName)
    }

    @Test
    fun `convierte UTC a la zona de visualizacion`() {
        val raw = ics(
            """
            BEGIN:VEVENT
            UID:utc-1
            DTSTART:20261219T080000Z
            DTEND:20261219T093000Z
            SUMMARY:Llamada internacional
            END:VEVENT
            """
        )

        val event = parser().parse(raw, fallbackCalendarName = "Personal").events.single()

        // En diciembre Madrid es UTC+1.
        assertEquals("2026-12-19", event.date)
        assertEquals("09:00", event.startTime)
        assertEquals("10:30", event.endTime)
        assertEquals("Personal", event.calendarName)
    }

    @Test
    fun `evento de todo el dia con varios dias se divide en una fila por dia`() {
        val raw = ics(
            """
            BEGIN:VEVENT
            UID:congreso-1
            DTSTART;VALUE=DATE:20261220
            DTEND;VALUE=DATE:20261223
            SUMMARY:Congreso anual
            END:VEVENT
            """
        )

        val events = parser().parse(raw).events

        assertEquals(listOf("2026-12-20", "2026-12-21", "2026-12-22"), events.map { it.date })
        assertTrue(events.all { it.allDay })
        assertTrue(events.all { it.startTime == "00:00" && it.endTime == "23:59" })
        assertTrue(events.all { it.title == "Congreso anual" })
        // La clave de origen es única para cada día.
        assertEquals(3, events.map { it.sourceKey }.distinct().size)
    }

    @Test
    fun `evento de todo el dia sin DTEND dura un solo dia`() {
        val raw = ics(
            """
            BEGIN:VEVENT
            UID:festivo-1
            DTSTART;VALUE=DATE:20261225
            SUMMARY:Navidad
            END:VEVENT
            """
        )

        val event = parser().parse(raw).events.single()
        assertEquals("2026-12-25", event.date)
        assertTrue(event.allDay)
        assertEquals("00:00", event.startTime)
        assertEquals("23:59", event.endTime)
    }

    @Test
    fun `evento con DURATION y cambio de dia se reparte por jornadas`() {
        val raw = ics(
            """
            BEGIN:VEVENT
            UID:guardia-1
            DTSTART;TZID=Europe/Madrid:20261219T220000
            DURATION:PT4H
            SUMMARY:Guardia de noche
            END:VEVENT
            """
        )

        val events = parser().parse(raw).events

        assertEquals(2, events.size)
        assertEquals("2026-12-19", events[0].date)
        assertEquals("22:00", events[0].startTime)
        assertEquals("23:59", events[0].endTime)
        assertEquals("2026-12-20", events[1].date)
        assertEquals("00:00", events[1].startTime)
        assertEquals("02:00", events[1].endTime)
    }

    @Test
    fun `evento que termina a medianoche no ocupa el dia siguiente`() {
        val raw = ics(
            """
            BEGIN:VEVENT
            UID:cena-1
            DTSTART;TZID=Europe/Madrid:20261219T210000
            DTEND;TZID=Europe/Madrid:20261220T000000
            SUMMARY:Cena de empresa
            END:VEVENT
            """
        )

        val events = parser().parse(raw).events

        // El día final que solo contiene la medianoche no genera una tarjeta vacía.
        val event = events.single()
        assertEquals("2026-12-19", event.date)
        assertEquals("21:00", event.startTime)
        assertEquals("23:59", event.endTime)
    }

    @Test
    fun `evento de varios dias que termina a medianoche conserva los dias completos`() {
        val raw = ics(
            """
            BEGIN:VEVENT
            UID:viaje-1
            DTSTART;TZID=Europe/Madrid:20261219T090000
            DTEND;TZID=Europe/Madrid:20261221T000000
            SUMMARY:Viaje
            END:VEVENT
            """
        )

        val events = parser().parse(raw).events

        assertEquals(2, events.size)
        assertEquals("2026-12-19", events[0].date)
        assertEquals("09:00", events[0].startTime)
        assertEquals("23:59", events[0].endTime)
        assertEquals("2026-12-20", events[1].date)
        assertEquals("00:00", events[1].startTime)
        assertEquals("23:59", events[1].endTime)
    }

    @Test
    fun `recurrencia semanal con BYDAY, COUNT y EXDATE`() {
        val raw = ics(
            """
            BEGIN:VEVENT
            UID:clase-1
            DTSTART;TZID=Europe/Madrid:20261201T090000
            DTEND;TZID=Europe/Madrid:20261201T100000
            RRULE:FREQ=WEEKLY;BYDAY=TU,TH;COUNT=5
            EXDATE;TZID=Europe/Madrid:20261203T090000
            SUMMARY:Clase de idiomas
            END:VEVENT
            """
        )

        val events = parser().parse(raw).events

        assertEquals(
            listOf("2026-12-01", "2026-12-08", "2026-12-10", "2026-12-15"),
            events.map { it.date },
        )
        assertTrue(events.all { it.startTime == "09:00" && it.endTime == "10:00" })
        assertTrue(events.all { it.title == "Clase de idiomas" })
    }

    @Test
    fun `recurrencia mensual con dia negativo y UNTIL`() {
        val raw = ics(
            """
            BEGIN:VEVENT
            UID:nomina-1
            DTSTART;TZID=Europe/Madrid:20261130T100000
            DTEND;TZID=Europe/Madrid:20261130T110000
            RRULE:FREQ=MONTHLY;BYMONTHDAY=-1;UNTIL=20270131T235959Z
            SUMMARY:Cierre de mes
            END:VEVENT
            """
        )

        val events = parser().parse(raw).events

        assertEquals(
            listOf("2026-11-30", "2026-12-31", "2027-01-31"),
            events.map { it.date },
        )
    }

    @Test
    fun `exclusion por ventana de expansion`() {
        val raw = ics(
            """
            BEGIN:VEVENT
            UID:diario-1
            DTSTART;TZID=Europe/Madrid:20260101T080000
            DURATION:PT30M
            RRULE:FREQ=DAILY
            SUMMARY:Rutina
            END:VEVENT
            """
        )

        // Ventana: 2026-11-19 .. 2027-02-19
        val events = parser().parse(raw.replace("\n", "\r\n")).events

        assertEquals("2026-11-19", events.first().date)
        assertEquals("2027-02-19", events.last().date)
        assertEquals(93, events.size)
    }

    @Test
    fun `RECURRENCE-ID reemplaza la ocurrencia original`() {
        val raw = ics(
            """
            BEGIN:VEVENT
            UID:semanal-1
            DTSTART;TZID=Europe/Madrid:20261201T090000
            DTEND;TZID=Europe/Madrid:20261201T100000
            RRULE:FREQ=WEEKLY;COUNT=3
            SUMMARY:Reunión semanal
            END:VEVENT
            BEGIN:VEVENT
            UID:semanal-1
            RECURRENCE-ID;TZID=Europe/Madrid:20261208T090000
            DTSTART;TZID=Europe/Madrid:20261209T110000
            DTEND;TZID=Europe/Madrid:20261209T120000
            SUMMARY:Reunión semanal (reprogramada)
            END:VEVENT
            """
        )

        val events = parser().parse(raw).events

        assertEquals(3, events.size)
        assertEquals(listOf("2026-12-01", "2026-12-09", "2026-12-15"), events.map { it.date })
        val moved = events.first { it.date == "2026-12-09" }
        assertEquals("Reunión semanal (reprogramada)", moved.title)
        assertEquals("11:00", moved.startTime)
        assertEquals("12:00", moved.endTime)
        assertEquals(2, events.count { it.title == "Reunión semanal" })
    }

    @Test
    fun `evento cancelado se omite`() {
        val raw = ics(
            """
            BEGIN:VEVENT
            UID:cancelado-1
            DTSTART;TZID=Europe/Madrid:20261219T120000
            DTEND;TZID=Europe/Madrid:20261219T130000
            STATUS:CANCELLED
            SUMMARY:Reunión cancelada
            END:VEVENT
            BEGIN:VEVENT
            UID:valido-1
            DTSTART;TZID=Europe/Madrid:20261219T140000
            DTEND;TZID=Europe/Madrid:20261219T150000
            SUMMARY:Válido
            END:VEVENT
            """
        )

        val result = parser().parse(raw)

        assertEquals(1, result.events.size)
        assertEquals("Válido", result.events.single().title)
        assertEquals(1, result.skipped)
    }

    @Test
    fun `varios calendarios en el mismo archivo`() {
        val raw = ics(
            """
            BEGIN:VEVENT
            UID:a-1
            DTSTART;TZID=Europe/Madrid:20261219T090000
            DTEND;TZID=Europe/Madrid:20261219T100000
            SUMMARY:Evento A
            END:VEVENT
            BEGIN:VEVENT
            UID:b-1
            DTSTART;TZID=Europe/Madrid:20261219T110000
            DTEND;TZID=Europe/Madrid:20261219T120000
            SUMMARY:Evento B
            END:VEVENT
            """
        )

        val separated = raw.replace(
            "\r\nEND:VCALENDAR\r\n",
            "\r\nEND:VCALENDAR\r\n" + """
                BEGIN:VCALENDAR
                VERSION:2.0
                X-WR-CALNAME:Familia
                BEGIN:VEVENT
                UID:c-1
                DTSTART;TZID=Europe/Madrid:20261220T180000
                DTEND;TZID=Europe/Madrid:20261220T190000
                SUMMARY:Cena
                END:VEVENT
                END:VCALENDAR
            """.trimIndent().replace("\n", "\r\n")
        )

        val result = parser().parse(separated, fallbackCalendarName = "Principal")

        assertEquals(listOf("Familia", "Principal"), result.calendarNames)
        assertEquals(3, result.events.size)
        assertEquals("Familia", result.events.first { it.title == "Cena" }.calendarName)
        assertEquals("Principal", result.events.first { it.title == "Evento A" }.calendarName)
    }

    @Test
    fun `archivo sin eventos devuelve resultado vacio`() {
        val result = parser().parse("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nEND:VCALENDAR\r\n")
        assertTrue(result.events.isEmpty())
        assertTrue(result.calendarNames.isEmpty())
    }

    @Test
    fun `evento anual con BYMONTH y BYDAY ordinal`() {
        val raw = ics(
            """
            BEGIN:VEVENT
            UID:thanksgiving-1
            DTSTART;TZID=Europe/Madrid:20251127T200000
            DURATION:PT2H
            RRULE:FREQ=YEARLY;BYMONTH=11;BYDAY=4TH
            SUMMARY:Día de Acción de Gracias
            END:VEVENT
            """
        )

        val events = parser(today = LocalDate.of(2026, 12, 19)).parse(raw).events

        // Ventana: 2026-11-19 .. 2027-02-19; el cuarto jueves de noviembre de 2026 es el día 26.
        assertEquals(1, events.size)
        assertEquals(LocalDate.of(2026, 11, 26), LocalDate.parse(events.single().date))
        assertEquals(DayOfWeek.THURSDAY, LocalDate.parse(events.single().date).dayOfWeek)
    }

    @Test
    fun `extrae categorias y descripcion de cada VEVENT`() {
        val raw = ics(
            """
            BEGIN:VEVENT
            UID:categorias-1
            DTSTART;TZID=Europe/Madrid:20261219T090000
            DTEND;TZID=Europe/Madrid:20261219T100000
            SUMMARY:Reunión de planificación
            DESCRIPTION:Línea uno\nLínea dos con \, coma
            CATEGORIES:Trabajo,Reuniones\,Importantes
            CATEGORIES:Equipo
            END:VEVENT
            """
        )

        val result = parser().parse(raw)
        val event = result.events.single()

        assertEquals(
            listOf("Trabajo", "Reuniones,Importantes", "Equipo"),
            event.categories,
        )
        assertEquals("Línea uno Línea dos con , coma", event.description)
        assertEquals(
            listOf("Equipo", "Reuniones,Importantes", "Trabajo"),
            result.categories,
        )
    }

    @Test
    fun `las categorias se propagan a las ocurrencias recurrentes`() {
        val raw = ics(
            """
            BEGIN:VEVENT
            UID:categorias-recurrente-1
            DTSTART;TZID=Europe/Madrid:20261201T090000
            DTEND;TZID=Europe/Madrid:20261201T100000
            RRULE:FREQ=WEEKLY;COUNT=2
            SUMMARY:Clase de idiomas
            CATEGORIES:Formación
            END:VEVENT
            """
        )

        val events = parser().parse(raw).events

        assertEquals(2, events.size)
        assertTrue(events.all { it.categories == listOf("Formación") })
    }

    @Test
    fun `parser es determinista en la generacion de claves`() {
        val raw = ics(
            """
            BEGIN:VEVENT
            DTSTART;TZID=Europe/Madrid:20261219T090000
            DTEND;TZID=Europe/Madrid:20261219T100000
            SUMMARY:Sin UID
            END:VEVENT
            """
        )

        val first = parser().parse(raw).events.single()
        val second = parser().parse(raw).events.single()

        assertNotNull(first.sourceKey)
        assertEquals(first.sourceKey, second.sourceKey)
        assertTrue(first.sourceKey.isNotBlank())
    }
}
