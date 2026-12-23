package com.example.widget.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Evento normalizado a un único día. Un evento de varios días se divide en una fila por día para
 * que el widget pueda renderizarlo sin lógica adicional.
 *
 * [date] usa ISO-8601 (`yyyy-MM-dd`), [startTime] y [endTime] usan `HH:mm`.
 */
@Entity(
    tableName = "calendar_events",
    indices = [
        Index("date"),
        Index("calendarName"),
        Index(value = ["sourceKey"], unique = true),
    ],
)
data class CalendarEvent(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val date: String,
    val startTime: String,
    val endTime: String,
    val colorHex: String,
    val allDay: Boolean,
    /** Nombre del calendario de origen. Vacío para eventos creados a mano. */
    val calendarName: String = "",
    /** Clave estable para reimportar sin duplicar. */
    val sourceKey: String = "",
    /** Origen del evento: manual, local, URL o dispositivo. */
    @ColumnInfo(defaultValue = "'local'")
    val sourceType: String = EventSourceType.LOCAL,
    /** Identificador de la suscripción o calendario del dispositivo; vacío si no aplica. */
    @ColumnInfo(defaultValue = "''")
    val sourceId: String = "",
)
