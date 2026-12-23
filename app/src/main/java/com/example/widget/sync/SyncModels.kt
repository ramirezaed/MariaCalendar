package com.example.widget.sync

import com.example.widget.data.CalendarSubscription

/** Resultado de guardar una suscripción: queda creada aunque la primera descarga falle. */
data class SubscriptionAddResult(
    val subscription: CalendarSubscription,
    val eventCount: Int,
    val error: String?,
)

/** Resumen de una ejecución de sincronización (manual o periódica). */
data class SyncSummary(
    val subscriptionsSynced: Int = 0,
    val subscriptionEvents: Int = 0,
    val subscriptionsFailed: Int = 0,
    val deviceCalendarsSynced: Int = 0,
    val deviceEvents: Int = 0,
    val deviceCalendarsFailed: Int = 0,
    /** Calendarios activados que no se pudieron leer porque falta el permiso de Calendarios. */
    val deviceCalendarsSkipped: Int = 0,
) {
    val hasWork: Boolean
        get() = subscriptionsSynced + subscriptionsFailed +
            deviceCalendarsSynced + deviceCalendarsFailed + deviceCalendarsSkipped > 0

    val hasIssues: Boolean
        get() = subscriptionsFailed + deviceCalendarsFailed + deviceCalendarsSkipped > 0

    private fun plural(count: Int, singular: String, plural: String): String =
        "$count ${if (count == 1) singular else plural}"

    val message: String
        get() {
            if (!hasWork) {
                return "No hay suscripciones ni calendarios activados para sincronizar."
            }
            val updated = buildList {
                if (subscriptionsSynced > 0) {
                    add(plural(subscriptionsSynced, "suscripción", "suscripciones"))
                }
                if (deviceCalendarsSynced > 0) {
                    add(
                        plural(
                            deviceCalendarsSynced,
                            "calendario del dispositivo",
                            "calendarios del dispositivo",
                        )
                    )
                }
            }
            val issues = buildList {
                if (subscriptionsFailed > 0) {
                    add(plural(subscriptionsFailed, "suscripción con error", "suscripciones con error"))
                }
                if (deviceCalendarsFailed > 0) {
                    add(
                        plural(
                            deviceCalendarsFailed,
                            "calendario con error",
                            "calendarios con error",
                        )
                    )
                }
                if (deviceCalendarsSkipped > 0) {
                    add(
                        plural(
                            deviceCalendarsSkipped,
                            "calendario sin permiso",
                            "calendarios sin permiso",
                        )
                    )
                }
            }
            val updatedText = updated.joinToString(" y ")
            val issuesText = issues.joinToString(" y ")
            return when {
                issues.isEmpty() -> "Sincronización completada: $updatedText."
                updated.isEmpty() -> "No se pudo sincronizar: $issuesText."
                else -> "Sincronización parcial ($updatedText); $issuesText."
            }
        }
}
