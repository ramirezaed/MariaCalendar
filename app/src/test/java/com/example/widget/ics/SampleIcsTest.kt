package com.example.widget.ics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** Comprueba que el archivo de ejemplo del repositorio se importa como se espera. */
class SampleIcsTest {

    @Test
    fun `el archivo de ejemplo genera los eventos esperados`() {
        val candidates = listOf(
            File("samples/ejemplo.ics"),
            File("../samples/ejemplo.ics"),
            File("../../samples/ejemplo.ics"),
        )
        val file = candidates.firstOrNull { it.isFile }
        assumeTrue("No se encontró samples/ejemplo.ics", file != null)

        val parser = IcsParser(
            displayZone = ZoneId.of("Europe/Madrid"),
            today = LocalDate.of(2026, 12, 19),
            monthsBack = 1,
            monthsForward = 2,
        )
        val result = parser.parse(file!!.readText(Charsets.UTF_8), "ejemplo.ics")

        assertEquals(listOf("Personal", "Trabajo"), result.calendarNames)
        assertEquals(1, result.skipped)
        assertEquals(18, result.events.size)
        assertEquals(7, result.events.count { it.calendarName == "Trabajo" })
        assertEquals(11, result.events.count { it.calendarName == "Personal" })

        // Reunión semanal: 4 ocurrencias (una excluida) + 1 reprogramada.
        val reuniones = result.events.filter { it.title.startsWith("Reunión de equipo") }
        assertEquals(
            listOf("2026-11-30", "2026-12-07", "2026-12-15", "2026-12-21", "2026-12-28"),
            reuniones.map { it.date },
        )
        val reprogramada = reuniones.first { it.title.contains("reprogramada") }
        assertEquals("11:00", reprogramada.startTime)
        assertEquals("12:30", reprogramada.endTime)

        // Eventos del 19 de diciembre: tres con hora y el de todo el día no aplica.
        val dia19 = result.events.filter { it.date == "2026-12-19" }
        assertEquals(
            listOf("09:00-10:30", "14:00-15:00", "18:00-19:30", "21:00-23:30"),
            dia19.map { "${it.startTime}-${it.endTime}" },
        )

        // Vacaciones de invierno: 24, 25 y 26 de diciembre.
        val vacaciones = result.events.filter { it.title == "Vacaciones de invierno" }
        assertEquals(listOf("2026-12-24", "2026-12-25", "2026-12-26"), vacaciones.map { it.date })
        assertTrue(vacaciones.all { it.allDay })

        // Gimnasio: sábados 19 y 26 de diciembre, 2 y 9 de enero.
        val gimnasio = result.events.filter { it.title == "Gimnasio" }
        assertEquals(
            listOf("2026-12-19", "2026-12-26", "2027-01-02", "2027-01-09"),
            gimnasio.map { it.date },
        )

        // Fiesta de Nochevieja con DURATION: termina a medianoche y no ocupa el 1 de enero.
        val nochevieja = result.events.filter { it.title == "Fiesta de Nochevieja" }.single()
        assertEquals("2026-12-31", nochevieja.date)
        assertEquals("20:00", nochevieja.startTime)
        assertEquals("23:59", nochevieja.endTime)

        // Categorías declaradas en el archivo, ordenadas alfabéticamente.
        assertEquals(
            listOf(
                "Comidas",
                "Deporte",
                "Festivos",
                "Fiesta",
                "Presentaciones",
                "Reuniones",
                "Social",
                "Vacaciones",
            ),
            result.categories,
        )
        val comida = result.events.first { it.title == "Comida de equipo de fin de año" }
        assertEquals(listOf("Comidas"), comida.categories)
        val reunion = result.events.first { it.title == "Reunión de equipo" }
        assertTrue(reunion.description?.contains("Seguimiento semanal") == true)
        assertTrue(
            result.events.filter { it.title.startsWith("Reunión de equipo") }
                .all { it.categories == listOf("Reuniones") }
        )
    }
}
