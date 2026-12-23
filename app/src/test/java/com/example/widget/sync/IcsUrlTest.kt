package com.example.widget.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class IcsUrlTest {

    @Test
    fun `https se conserva tras quitar espacios`() {
        assertEquals(
            "https://ejemplo.com/calendario.ics?token=abc",
            IcsUrl.normalize("  https://ejemplo.com/calendario.ics?token=abc  "),
        )
    }

    @Test
    fun `webcal se convierte en https`() {
        assertEquals(
            "https://calendario.unir.net/feed.ics",
            IcsUrl.normalize("webcal://calendario.unir.net/feed.ics"),
        )
    }

    @Test
    fun `el esquema webcal no distingue mayusculas`() {
        assertEquals(
            "https://ejemplo.com/a.ics",
            IcsUrl.normalize("WEBCAL://ejemplo.com/a.ics"),
        )
    }

    @Test
    fun `webcals tambien se convierte en https`() {
        assertEquals(
            "https://ejemplo.com/a.ics",
            IcsUrl.normalize("webcals://ejemplo.com/a.ics"),
        )
    }

    @Test
    fun `un enlace vacio falla con mensaje claro`() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            IcsUrl.normalize("   ")
        }
        assertTrue(error.message.orEmpty().contains("enlace"))
    }

    @Test
    fun `http sin s no se acepta`() {
        assertThrows(IllegalArgumentException::class.java) {
            IcsUrl.normalize("http://ejemplo.com/a.ics")
        }
    }

    @Test
    fun `otros esquemas no se aceptan`() {
        assertThrows(IllegalArgumentException::class.java) {
            IcsUrl.normalize("ftp://ejemplo.com/a.ics")
        }
        assertThrows(IllegalArgumentException::class.java) {
            IcsUrl.normalize("ejemplo.com/a.ics")
        }
    }

    @Test
    fun `un enlace sin dominio falla`() {
        assertThrows(IllegalArgumentException::class.java) {
            IcsUrl.normalize("https://")
        }
        assertThrows(IllegalArgumentException::class.java) {
            IcsUrl.normalize("webcal:///solo-ruta.ics")
        }
    }
}
