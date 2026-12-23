package com.example.widget.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Origen de un [CalendarEvent] para poder reemplazar solo los eventos de cada fuente. */
object EventSourceType {
    /** Evento creado a mano desde la app. */
    const val MANUAL = "manual"

    /** Evento procedente de un archivo `.ics` importado manualmente. */
    const val LOCAL = "local"

    /** Evento descargado de una suscripción por URL. */
    const val URL = "url"

    /** Evento leído del proveedor de calendarios de Android. */
    const val DEVICE = "device"

    fun isSynced(type: String): Boolean = type == URL || type == DEVICE
}

/** Suscripción a un calendario remoto `.ics` (`https://` o `webcal://`). */
@Entity(
    tableName = "calendar_subscriptions",
    indices = [Index(value = ["url"], unique = true)],
)
data class CalendarSubscription(
    @PrimaryKey
    val id: String,
    val name: String,
    /** URL ya normalizada a `https://`. */
    val url: String,
    val colorHex: String,
    /** Milisegundos de la última descarga correcta; 0 si nunca se ha sincronizado. */
    val lastSyncedAt: Long = 0L,
    /** Último error de descarga o formato; vacío si la última sincronización fue correcta. */
    val lastError: String = "",
)

/** Calendario detectado en el proveedor nativo de Android (Google Calendar, feriados, etc.). */
@Entity(tableName = "device_calendars")
data class DeviceCalendar(
    /** `_ID` del calendario en [android.provider.CalendarContract.Calendars]. */
    @PrimaryKey
    val id: String,
    val displayName: String,
    val accountName: String = "",
    val accountType: String = "",
    val ownerAccount: String = "",
    /** Si está activado, sus eventos se muestran en la app y en el widget. */
    val enabled: Boolean = false,
    val colorHex: String,
    val lastSyncedAt: Long = 0L,
    val lastError: String = "",
)
