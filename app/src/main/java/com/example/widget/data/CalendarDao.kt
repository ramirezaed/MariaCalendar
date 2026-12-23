package com.example.widget.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CalendarDao {

    @Query(
        """
        SELECT * FROM calendar_events
        ORDER BY date ASC, allDay DESC, startTime ASC, title COLLATE NOCASE ASC
        """
    )
    fun observeAllEvents(): Flow<List<CalendarEvent>>

    @Query(
        """
        SELECT * FROM calendar_events
        WHERE date BETWEEN :startDate AND :endDate
        ORDER BY date ASC, allDay DESC, startTime ASC, title COLLATE NOCASE ASC
        """
    )
    fun observeEventsBetween(startDate: String, endDate: String): Flow<List<CalendarEvent>>

    @Query(
        """
        SELECT * FROM calendar_events
        WHERE date BETWEEN :startDate AND :endDate
        ORDER BY date ASC, allDay DESC, startTime ASC, title COLLATE NOCASE ASC
        """
    )
    suspend fun getEventsBetween(startDate: String, endDate: String): List<CalendarEvent>

    @Query("SELECT * FROM calendar_events WHERE id = :id LIMIT 1")
    suspend fun getEvent(id: Long): CalendarEvent?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEvent(event: CalendarEvent): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEvents(events: List<CalendarEvent>)

    @Delete
    suspend fun deleteEvent(event: CalendarEvent)

    @Query("DELETE FROM calendar_events WHERE id = :id")
    suspend fun deleteEventById(id: Long)

    /** Borra los eventos de calendarios importados localmente (no toca fuentes sincronizadas). */
    @Query("DELETE FROM calendar_events WHERE calendarName IN (:calendarNames) AND sourceType = 'local'")
    suspend fun deleteEventsForCalendars(calendarNames: List<String>)

    @Query("DELETE FROM calendar_events WHERE sourceKey IN (:sourceKeys)")
    suspend fun deleteEventsBySourceKeys(sourceKeys: List<String>)

    /** Reemplaza por completo los eventos de una suscripción URL o calendario del dispositivo. */
    @Query("DELETE FROM calendar_events WHERE sourceType = :sourceType AND sourceId = :sourceId")
    suspend fun deleteEventsBySource(sourceType: String, sourceId: String)

    @Query("UPDATE calendar_events SET colorHex = :colorHex WHERE calendarName = :calendarName AND sourceType = 'local'")
    suspend fun updateColorForCalendar(calendarName: String, colorHex: String)

    @Query("UPDATE calendar_events SET colorHex = :colorHex WHERE sourceType = :sourceType AND sourceId = :sourceId")
    suspend fun updateColorForSource(sourceType: String, sourceId: String, colorHex: String)

    @Query("DELETE FROM calendar_sources WHERE name = :name")
    suspend fun deleteSource(name: String)

    @Query("SELECT COUNT(*) FROM calendar_events")
    suspend fun countEvents(): Int

    @Query("SELECT * FROM calendar_sources ORDER BY name COLLATE NOCASE ASC")
    fun observeSources(): Flow<List<CalendarSource>>

    @Query("SELECT * FROM calendar_sources")
    suspend fun getSources(): List<CalendarSource>

    @Upsert
    suspend fun upsertSource(source: CalendarSource)

    @Upsert
    suspend fun upsertSources(sources: List<CalendarSource>)

    // ---------------------------------------------------------------------------------------------
    // Suscripciones por URL
    // ---------------------------------------------------------------------------------------------

    @Query("SELECT * FROM calendar_subscriptions ORDER BY name COLLATE NOCASE ASC")
    fun observeSubscriptions(): Flow<List<CalendarSubscription>>

    @Query("SELECT * FROM calendar_subscriptions ORDER BY name COLLATE NOCASE ASC")
    suspend fun getSubscriptions(): List<CalendarSubscription>

    @Query("SELECT * FROM calendar_subscriptions WHERE id = :id LIMIT 1")
    suspend fun getSubscription(id: String): CalendarSubscription?

    @Upsert
    suspend fun upsertSubscription(subscription: CalendarSubscription)

    @Query("DELETE FROM calendar_subscriptions WHERE id = :id")
    suspend fun deleteSubscription(id: String)

    // ---------------------------------------------------------------------------------------------
    // Calendarios del dispositivo
    // ---------------------------------------------------------------------------------------------

    @Query(
        """
        SELECT * FROM device_calendars
        ORDER BY displayName COLLATE NOCASE ASC, accountName COLLATE NOCASE ASC
        """
    )
    fun observeDeviceCalendars(): Flow<List<DeviceCalendar>>

    @Query(
        """
        SELECT * FROM device_calendars
        ORDER BY displayName COLLATE NOCASE ASC, accountName COLLATE NOCASE ASC
        """
    )
    suspend fun getDeviceCalendars(): List<DeviceCalendar>

    @Query("SELECT * FROM device_calendars WHERE id = :id LIMIT 1")
    suspend fun getDeviceCalendar(id: String): DeviceCalendar?

    @Upsert
    suspend fun upsertDeviceCalendar(calendar: DeviceCalendar)

    @Upsert
    suspend fun upsertDeviceCalendars(calendars: List<DeviceCalendar>)

    @Query("DELETE FROM device_calendars WHERE id = :id")
    suspend fun deleteDeviceCalendar(id: String)

    @Query("DELETE FROM device_calendars WHERE id IN (:ids)")
    suspend fun deleteDeviceCalendars(ids: List<String>)
}
