package com.example.widget.sync

import com.example.widget.data.CalendarEvent
import com.example.widget.data.EventSourceType
import com.example.widget.model.EventPalette
import com.example.widget.util.DateFormats
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Instancia ya leída de `CalendarContract.Instances`, sin dependencias de Android. */
data class DeviceEventInstance(
    val eventId: Long,
    val beginMillis: Long,
    val endMillis: Long,
    val title: String?,
    val allDay: Boolean,
    val status: Int?,
)

/**
 * Convierte instancias del proveedor de Android al mismo modelo de un día por fila que usa el
 * resto de la app. Las claves incluyen calendario, evento, inicio de la instancia y día para que
 * una resincronización genere exactamente las mismas claves y no deje duplicados.
 */
object DeviceEventMapper {

    /** Valor de `CalendarContract.Events.STATUS_CANCELLED`. */
    const val STATUS_CANCELLED = 2
    private const val MAX_SEGMENTS = 400

    fun mapAll(
        instances: List<DeviceEventInstance>,
        calendarId: String,
        calendarName: String,
        colorHex: String,
        zone: ZoneId = ZoneId.systemDefault(),
        windowStart: LocalDate? = null,
        windowEnd: LocalDate? = null,
    ): List<CalendarEvent> = instances.flatMap { instance ->
        map(
            instance = instance,
            calendarId = calendarId,
            calendarName = calendarName,
            colorHex = colorHex,
            zone = zone,
            windowStart = windowStart,
            windowEnd = windowEnd,
        )
    }

    fun map(
        instance: DeviceEventInstance,
        calendarId: String,
        calendarName: String,
        colorHex: String,
        zone: ZoneId = ZoneId.systemDefault(),
        windowStart: LocalDate? = null,
        windowEnd: LocalDate? = null,
    ): List<CalendarEvent> {
        if (instance.status == STATUS_CANCELLED) return emptyList()
        if (instance.endMillis < instance.beginMillis) return emptyList()

        val title = instance.title?.trim().orEmpty().ifBlank { "(Sin título)" }
        val color = EventPalette.normalizeHex(colorHex)
        val displayCalendar = calendarName.ifBlank { "Calendario del dispositivo" }
        return if (instance.allDay) {
            mapAllDay(
                instance, title, calendarId, displayCalendar, color, windowStart, windowEnd,
            )
        } else {
            mapTimed(
                instance, title, calendarId, displayCalendar, color, zone, windowStart, windowEnd,
            )
        }
    }

    private fun mapAllDay(
        instance: DeviceEventInstance,
        title: String,
        calendarId: String,
        calendarName: String,
        colorHex: String,
        windowStart: LocalDate?,
        windowEnd: LocalDate?,
    ): List<CalendarEvent> {
        // En eventos de día completo, BEGIN y END están en medianoche UTC y END es exclusivo.
        val startDate = Instant.ofEpochMilli(instance.beginMillis)
            .atZone(ZoneOffset.UTC)
            .toLocalDate()
        val exclusiveEndDate = Instant.ofEpochMilli(instance.endMillis)
            .atZone(ZoneOffset.UTC)
            .toLocalDate()
        val lastDate = if (
            instance.endMillis > instance.beginMillis && exclusiveEndDate > startDate
        ) {
            exclusiveEndDate.minusDays(1)
        } else {
            startDate
        }

        val result = mutableListOf<CalendarEvent>()
        var day = startDate
        var guard = 0
        while (day <= lastDate && guard < MAX_SEGMENTS) {
            if (isInside(day, windowStart, windowEnd)) {
                result += event(
                    title = title,
                    date = day,
                    startTime = "00:00",
                    endTime = "23:59",
                    allDay = true,
                    calendarId = calendarId,
                    calendarName = calendarName,
                    colorHex = colorHex,
                    instance = instance,
                )
            }
            day = day.plusDays(1)
            guard++
        }
        return result
    }

    private fun mapTimed(
        instance: DeviceEventInstance,
        title: String,
        calendarId: String,
        calendarName: String,
        colorHex: String,
        zone: ZoneId,
        windowStart: LocalDate?,
        windowEnd: LocalDate?,
    ): List<CalendarEvent> {
        val start = Instant.ofEpochMilli(instance.beginMillis).atZone(zone)
        val end = Instant.ofEpochMilli(instance.endMillis).atZone(zone)
        val startDay = start.toLocalDate()
        val endDay = end.toLocalDate()
        val endsAtExclusiveMidnight = endDay > startDay && end.toLocalTime() == LocalTime.MIDNIGHT

        val result = mutableListOf<CalendarEvent>()
        var day = startDay
        var guard = 0
        while (day <= endDay && guard < MAX_SEGMENTS) {
            if (endsAtExclusiveMidnight && day == endDay) break
            if (isInside(day, windowStart, windowEnd)) {
                val startTime = if (day == startDay) start.toLocalTime() else LocalTime.MIDNIGHT
                val endTime = if (day == endDay) end.toLocalTime() else LocalTime.of(23, 59)
                result += event(
                    title = title,
                    date = day,
                    startTime = DateFormats.formatTime(startTime),
                    endTime = DateFormats.formatTime(endTime),
                    allDay = false,
                    calendarId = calendarId,
                    calendarName = calendarName,
                    colorHex = colorHex,
                    instance = instance,
                )
            }
            day = day.plusDays(1)
            guard++
        }
        return result
    }

    private fun event(
        title: String,
        date: LocalDate,
        startTime: String,
        endTime: String,
        allDay: Boolean,
        calendarId: String,
        calendarName: String,
        colorHex: String,
        instance: DeviceEventInstance,
    ): CalendarEvent = CalendarEvent(
        title = title,
        date = date.toString(),
        startTime = startTime,
        endTime = endTime,
        colorHex = colorHex,
        allDay = allDay,
        calendarName = calendarName,
        sourceKey = "device:$calendarId|${instance.eventId}|${instance.beginMillis}|$date",
        sourceType = EventSourceType.DEVICE,
        sourceId = calendarId,
    )

    private fun isInside(
        date: LocalDate,
        windowStart: LocalDate?,
        windowEnd: LocalDate?,
    ): Boolean =
        (windowStart == null || !date.isBefore(windowStart)) &&
            (windowEnd == null || !date.isAfter(windowEnd))
}
