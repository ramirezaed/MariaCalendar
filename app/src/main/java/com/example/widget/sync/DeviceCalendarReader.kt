package com.example.widget.sync

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.provider.CalendarContract
import com.example.widget.data.CalendarEvent
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Datos mínimos de un calendario nativo devueltos por [CalendarContract.Calendars]. */
data class DeviceCalendarInfo(
    val id: String,
    val displayName: String,
    val accountName: String,
    val accountType: String,
    val ownerAccount: String,
)

/** Lee calendarios y eventos del proveedor nativo de Android usando [ContentResolver]. */
class DeviceCalendarReader(
    context: Context,
    private val today: LocalDate = LocalDate.now(),
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val resolver: ContentResolver = context.applicationContext.contentResolver
    private val windowStart: LocalDate = today.minusMonths(MONTHS_BACK)
    private val windowEnd: LocalDate = today.plusMonths(MONTHS_FORWARD)

    /** Lanza [SecurityException] si la app no tiene `READ_CALENDAR`. */
    fun readCalendars(): List<DeviceCalendarInfo> {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.OWNER_ACCOUNT,
        )
        val result = mutableListOf<DeviceCalendarInfo>()
        val cursor = resolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            null,
            null,
            null,
        ) ?: throw IllegalStateException("El proveedor de calendarios no está disponible.")
        cursor.use {
            val idIndex = it.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
            val nameIndex = it.getColumnIndex(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
            val accountIndex = it.getColumnIndex(CalendarContract.Calendars.ACCOUNT_NAME)
            val typeIndex = it.getColumnIndex(CalendarContract.Calendars.ACCOUNT_TYPE)
            val ownerIndex = it.getColumnIndex(CalendarContract.Calendars.OWNER_ACCOUNT)
            while (it.moveToNext()) {
                val id = it.getLong(idIndex).toString()
                val displayName = it.stringOrNull(nameIndex)?.trim().orEmpty()
                    .ifBlank { "Calendario $id" }
                val accountName = it.stringOrNull(accountIndex)?.trim().orEmpty()
                result += DeviceCalendarInfo(
                    id = id,
                    displayName = displayName,
                    accountName = accountName,
                    accountType = it.stringOrNull(typeIndex)?.trim().orEmpty(),
                    ownerAccount = it.stringOrNull(ownerIndex)?.trim().orEmpty(),
                )
            }
        }
        return result
    }

    /**
     * Lee las instancias del calendario dentro de la misma ventana que usa el parser `.ics`.
     * Lanza [SecurityException] si falta `READ_CALENDAR`.
     */
    fun readEvents(
        calendarId: String,
        calendarName: String,
        colorHex: String,
    ): List<CalendarEvent> {
        // Se amplía el rango en UTC para no perder eventos de día completo ni zonas extremas; el
        // mapper vuelve a filtrar por fecha local exacta.
        val queryBegin = windowStart.minusDays(2)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val queryEnd = windowEnd.plusDays(2)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(queryBegin.toString())
            .appendPath(queryEnd.toString())
            .build()
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.STATUS,
        )
        val selection = "${CalendarContract.Instances.CALENDAR_ID} = ?"
        val instances = mutableListOf<DeviceEventInstance>()
        val cursor = resolver.query(
            uri,
            projection,
            selection,
            arrayOf(calendarId),
            "${CalendarContract.Instances.BEGIN} ASC",
        ) ?: throw IllegalStateException("El proveedor de calendarios no está disponible.")
        cursor.use {
            val eventIdIndex = it.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
            val beginIndex = it.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
            val endIndex = it.getColumnIndexOrThrow(CalendarContract.Instances.END)
            val titleIndex = it.getColumnIndex(CalendarContract.Instances.TITLE)
            val allDayIndex = it.getColumnIndex(CalendarContract.Instances.ALL_DAY)
            val statusIndex = it.getColumnIndex(CalendarContract.Instances.STATUS)
            while (it.moveToNext()) {
                val begin = it.getLong(beginIndex)
                val end = if (endIndex >= 0 && !it.isNull(endIndex)) {
                    it.getLong(endIndex)
                } else {
                    begin
                }
                instances += DeviceEventInstance(
                    eventId = it.getLong(eventIdIndex),
                    beginMillis = begin,
                    endMillis = end,
                    title = it.stringOrNull(titleIndex),
                    allDay = allDayIndex >= 0 && !it.isNull(allDayIndex) &&
                        it.getInt(allDayIndex) != 0,
                    status = if (statusIndex >= 0 && !it.isNull(statusIndex)) {
                        it.getInt(statusIndex)
                    } else {
                        null
                    },
                )
            }
        }
        return DeviceEventMapper.mapAll(
            instances = instances,
            calendarId = calendarId,
            calendarName = calendarName,
            colorHex = colorHex,
            zone = zone,
            windowStart = windowStart,
            windowEnd = windowEnd,
        )
    }

    private fun Cursor.stringOrNull(index: Int): String? =
        if (index >= 0 && !isNull(index)) getString(index) else null

    companion object {
        const val MONTHS_BACK = 18L
        const val MONTHS_FORWARD = 24L
    }
}
