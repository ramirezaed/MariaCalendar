package com.example.widget.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.example.widget.ics.IcsParser
import com.example.widget.ics.ParsedCalendar
import com.example.widget.ics.ParsedEvent
import com.example.widget.model.EventPalette
import com.example.widget.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID

/** Resultado de una importación de archivo `.ics`. */
data class ImportSummary(
    val importedEvents: Int,
    val calendars: List<String>,
    val skipped: Int,
) {
    val message: String
        get() = buildString {
            append("Se importaron ")
            append(importedEvents)
            append(if (importedEvents == 1) " evento" else " eventos")
            if (calendars.isNotEmpty()) {
                append(" de ")
                append(if (calendars.size == 1) "«${calendars.first()}»" else "${calendars.size} calendarios")
            }
            if (skipped > 0) {
                append(" · $skipped ")
                append(if (skipped == 1) "omitido" else "omitidos")
            }
        }
}

/** Evento elegido en la vista previa junto con el color con el que se guardará. */
data class ImportEventSelection(
    val event: ParsedEvent,
    val palette: EventPalette,
)

/**
 * Punto único de acceso a los datos. Todas las escrituras actualizan el widget al terminar.
 */
class CalendarRepository(
    context: Context,
    private val database: AppDatabase,
) {
    private val appContext = context.applicationContext
    private val dao = database.calendarDao()
    private val parser = IcsParser()

    fun observeAllEvents(): Flow<List<CalendarEvent>> = dao.observeAllEvents()

    fun observeSources(): Flow<List<CalendarSource>> = dao.observeSources()

    suspend fun getEvent(id: Long): CalendarEvent? = dao.getEvent(id)

    /**
     * Lee y parsea el `.ics` sin tocar la base de datos. El resultado alimenta la pantalla de
     * vista previa donde el usuario decide qué eventos y con qué color importar.
     */
    suspend fun parseIcs(uri: Uri, fallbackName: String? = null): Result<ParsedCalendar> =
        withContext(Dispatchers.IO) {
            runCatching {
                val text = readText(uri)
                val nameFromProvider = fallbackName?.takeIf { it.isNotBlank() }
                    ?: queryDisplayName(uri)
                    ?: "Calendario importado"
                parser.parse(rawText = text, fallbackCalendarName = nameFromProvider)
            }
        }

    /**
     * Guarda únicamente los eventos seleccionados en la vista previa. Los eventos ya guardados con
     * la misma `sourceKey` se reemplazan (reimportación sin duplicados) y el resto de la base de
     * datos no se modifica. Los calendarios nuevos reciben el color elegido o el siguiente de la
     * paleta; los existentes conservan el suyo salvo que la vista previa imponga otro.
     */
    suspend fun importSelected(
        selections: List<ImportEventSelection>,
        sourceColors: Map<String, EventPalette> = emptyMap(),
        skipped: Int = 0,
    ): Result<ImportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            if (selections.isEmpty()) {
                throw IllegalStateException("No hay eventos seleccionados para importar.")
            }

            val now = System.currentTimeMillis()
            val existingSources = dao.getSources().associateBy { it.name }
            val calendarNames = selections.map { it.event.calendarName }.distinct()
            val palette = EventPalette.entries
            var nextColorIndex = existingSources.size
            val sourcesToSave = calendarNames.map { calendarName ->
                val existing = existingSources[calendarName]
                val chosen = sourceColors[calendarName]
                if (existing != null) {
                    existing.copy(
                        colorHex = chosen?.hex ?: existing.colorHex,
                        lastImportedAt = now,
                    )
                } else {
                    CalendarSource(
                        name = calendarName,
                        colorHex = (chosen ?: palette[nextColorIndex++ % palette.size]).hex,
                        lastImportedAt = now,
                    )
                }
            }

            val eventsToSave = selections.map { selection ->
                selection.event.toCalendarEvent(colorHex = selection.palette.hex)
            }

            database.withTransaction {
                eventsToSave
                    .map { it.sourceKey }
                    .chunked(DELETE_KEYS_CHUNK)
                    .forEach { keys -> dao.deleteEventsBySourceKeys(keys) }
                dao.upsertSources(sourcesToSave)
                eventsToSave.chunked(INSERT_EVENTS_CHUNK).forEach { chunk ->
                    dao.upsertEvents(chunk)
                }
            }
            WidgetUpdater.updateAll(appContext)

            ImportSummary(
                importedEvents = eventsToSave.size,
                calendars = calendarNames,
                skipped = skipped,
            )
        }
    }

    /** Crea o actualiza un evento manual y refresca el widget. */
    suspend fun saveEvent(event: CalendarEvent): Long = withContext(Dispatchers.IO) {
        val normalized = event.copy(
            title = event.title.trim().ifBlank { "(Sin título)" },
            colorHex = EventPalette.normalizeHex(event.colorHex),
            sourceKey = event.sourceKey.ifBlank { "manual:${UUID.randomUUID()}" },
            sourceType = event.sourceType.ifBlank { EventSourceType.MANUAL },
            sourceId = event.sourceId,
        )
        val id = dao.upsertEvent(normalized)
        WidgetUpdater.updateAll(appContext)
        id
    }

    suspend fun deleteEvent(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteEventById(id)
        WidgetUpdater.updateAll(appContext)
    }

    /** Cambia el color de un calendario completo y de todos sus eventos. */
    suspend fun updateSourceColor(sourceName: String, palette: EventPalette) =
        withContext(Dispatchers.IO) {
            database.withTransaction {
                val source = dao.getSources().firstOrNull { it.name == sourceName }
                dao.updateColorForCalendar(sourceName, palette.hex)
                dao.upsertSource(
                    (source ?: CalendarSource(name = sourceName, colorHex = palette.hex))
                        .copy(colorHex = palette.hex)
                )
            }
            WidgetUpdater.updateAll(appContext)
        }

    /** Elimina un calendario importado junto con sus eventos. */
    suspend fun deleteSource(sourceName: String) = withContext(Dispatchers.IO) {
        database.withTransaction {
            dao.deleteEventsForCalendars(listOf(sourceName))
            dao.deleteSource(sourceName)
        }
        WidgetUpdater.updateAll(appContext)
    }

    private fun readText(uri: Uri): String {
        val stream = appContext.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("No se pudo abrir el archivo seleccionado.")
        return stream.use { input ->
            input.bufferedReader(Charsets.UTF_8).use { reader -> reader.readText() }
        }
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else {
                null
            }
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

    private companion object {
        /** SQLite admite pocos parámetros por consulta; se borra e inserta en bloques seguros. */
        const val DELETE_KEYS_CHUNK = 500
        const val INSERT_EVENTS_CHUNK = 80
    }
}
