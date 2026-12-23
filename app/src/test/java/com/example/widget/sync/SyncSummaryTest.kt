package com.example.widget.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncSummaryTest {

    @Test
    fun `sin fuentes configuradas informa que no hay trabajo`() {
        val summary = SyncSummary()

        assertFalse(summary.hasWork)
        assertFalse(summary.hasIssues)
        assertEquals(
            "No hay suscripciones ni calendarios activados para sincronizar.",
            summary.message,
        )
    }

    @Test
    fun `todo correcto usa singular y plural`() {
        val summary = SyncSummary(
            subscriptionsSynced = 1,
            subscriptionEvents = 5,
            deviceCalendarsSynced = 2,
            deviceEvents = 9,
        )

        assertTrue(summary.hasWork)
        assertFalse(summary.hasIssues)
        assertEquals(
            "Sincronización completada: 1 suscripción y 2 calendarios del dispositivo.",
            summary.message,
        )
    }

    @Test
    fun `solo suscripciones correctas no menciona calendarios`() {
        val summary = SyncSummary(subscriptionsSynced = 2, subscriptionEvents = 3)

        assertEquals("Sincronización completada: 2 suscripciones.", summary.message)
    }

    @Test
    fun `si todo falla explica los errores sin decir completada`() {
        val summary = SyncSummary(
            subscriptionsFailed = 2,
            deviceCalendarsFailed = 1,
        )

        assertEquals(
            "No se pudo sincronizar: 2 suscripciones con error y 1 calendario con error.",
            summary.message,
        )
    }

    @Test
    fun `una sincronizacion parcial menciona lo actualizado y los problemas`() {
        val summary = SyncSummary(
            subscriptionsSynced = 1,
            subscriptionsFailed = 1,
            deviceCalendarsSkipped = 2,
        )

        assertEquals(
            "Sincronización parcial (1 suscripción); " +
                "1 suscripción con error y 2 calendarios sin permiso.",
            summary.message,
        )
    }

    @Test
    fun `calendarios sin permiso cuentan como trabajo con incidencia`() {
        val summary = SyncSummary(deviceCalendarsSkipped = 1)

        assertTrue(summary.hasWork)
        assertTrue(summary.hasIssues)
        assertEquals("No se pudo sincronizar: 1 calendario sin permiso.", summary.message)
    }
}
