package com.example.widget.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.widget.CalendarApplication
import com.example.widget.data.CalendarEvent
import com.example.widget.data.CalendarSource
import com.example.widget.data.CalendarSubscription
import com.example.widget.data.DeviceCalendar
import com.example.widget.data.EventSourceType
import com.example.widget.data.ImportEventSelection
import com.example.widget.model.EventPalette
import com.example.widget.util.DateFormats
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** Borrador en edición. `id == 0L` significa que el evento aún no existe en Room. */
data class EventDraft(
    val id: Long = 0L,
    val title: String = "",
    val date: LocalDate,
    val allDay: Boolean = false,
    val startTime: LocalTime = LocalTime.of(9, 0),
    val endTime: LocalTime = LocalTime.of(10, 0),
    val palette: EventPalette = EventPalette.LAVENDER,
    val calendarName: String = "",
    val sourceKey: String = "",
    val sourceType: String = EventSourceType.MANUAL,
    val sourceId: String = "",
) {
    val isNew: Boolean get() = id == 0L
}

class CalendarViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as CalendarApplication).repository
    private val syncManager = (application as CalendarApplication).syncManager

    val events: StateFlow<List<CalendarEvent>> = repository.observeAllEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sources: StateFlow<List<CalendarSource>> = repository.observeSources()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val subscriptions: StateFlow<List<CalendarSubscription>> = syncManager.observeSubscriptions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val deviceCalendars: StateFlow<List<DeviceCalendar>> = syncManager.observeDeviceCalendars()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var hasCalendarPermission by mutableStateOf(syncManager.hasCalendarPermission())
        private set

    var isSyncing by mutableStateOf(false)
        private set

    var isDetectingCalendars by mutableStateOf(false)
        private set

    var isSavingSubscription by mutableStateOf(false)
        private set

    var isAddSubscriptionDialogVisible by mutableStateOf(false)
        private set

    var subscriptionFormError by mutableStateOf<String?>(null)
        private set

    var busySubscriptionIds by mutableStateOf<Set<String>>(emptySet())
        private set

    var busyDeviceCalendarIds by mutableStateOf<Set<String>>(emptySet())
        private set

    var month by mutableStateOf(YearMonth.now())
        private set

    var selectedDate by mutableStateOf(LocalDate.now())
        private set

    var draft by mutableStateOf<EventDraft?>(null)
        private set

    /** Vista previa de importación; si no es `null`, la app muestra el selector de eventos. */
    var importPreview by mutableStateOf<ImportPreviewState?>(null)
        private set

    var isImporting by mutableStateOf(false)
        private set

    var isSaving by mutableStateOf(false)
        private set

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    // ---------------------------------------------------------------------------------------------
    // Navegación mensual
    // ---------------------------------------------------------------------------------------------

    fun previousMonth() = moveMonth(-1)

    fun nextMonth() = moveMonth(1)

    fun goToToday() {
        val today = LocalDate.now()
        month = YearMonth.from(today)
        selectedDate = today
    }

    private fun moveMonth(delta: Long) {
        val next = month.plusMonths(delta)
        month = next
        selectedDate = defaultSelection(next)
    }

    fun selectDate(date: LocalDate) {
        selectedDate = date
        month = YearMonth.from(date)
    }

    /** Abre el mes y el día indicados, p. ej. al pulsar una celda o un evento del widget. */
    fun focusDate(date: LocalDate) {
        month = YearMonth.from(date)
        selectedDate = date
    }

    private fun defaultSelection(target: YearMonth): LocalDate {
        val today = LocalDate.now()
        return if (YearMonth.from(today) == target) today else target.atDay(1)
    }

    // ---------------------------------------------------------------------------------------------
    // Importación
    // ---------------------------------------------------------------------------------------------

    /** Lee el `.ics` en memoria y abre la vista previa; todavía no escribe en Room. */
    fun openImportPreview(uri: Uri) {
        if (isImporting) return
        viewModelScope.launch {
            isImporting = true
            repository.parseIcs(uri)
                .onSuccess { parsed ->
                    if (parsed.events.isEmpty()) {
                        _messages.emit(
                            "El archivo no contiene eventos compatibles que se puedan importar."
                        )
                    } else {
                        val existing = sources.value.associateBy { it.name }
                        var nextColorIndex = existing.size
                        val calendarPalettes = parsed.calendarNames.associateWith { name ->
                            existing[name]?.colorHex?.let(EventPalette::fromHexOrNull)
                                ?: EventPalette.entries[
                                    nextColorIndex++ % EventPalette.entries.size
                                ]
                        }
                        importPreview = ImportPreviewState(
                            parsed = parsed,
                            calendarPalettes = calendarPalettes,
                        )
                    }
                }
                .onFailure { error ->
                    val detail = error.message?.takeIf { it.isNotBlank() }
                    _messages.emit("No se pudo leer el archivo: ${detail ?: "formato no válido"}")
                }
            isImporting = false
        }
    }

    fun closeImportPreview() {
        importPreview = null
    }

    fun updateImportPreview(transform: (ImportPreviewState) -> ImportPreviewState) {
        importPreview = importPreview?.let(transform)
    }

    fun toggleImportEvent(sourceKey: String) {
        importPreview = importPreview?.let { preview ->
            val keys = if (sourceKey in preview.selectedKeys) {
                preview.selectedKeys - sourceKey
            } else {
                preview.selectedKeys + sourceKey
            }
            preview.copy(selectedKeys = keys)
        }
    }

    /** Marca o desmarca solo los eventos visibles con la búsqueda y los filtros actuales. */
    fun toggleAllVisibleImportEvents() {
        importPreview = importPreview?.toggleVisibleSelection()
    }

    fun confirmImport() {
        val preview = importPreview ?: return
        if (isImporting) return

        val selected = preview.parsed.events.filter { it.sourceKey in preview.selectedKeys }
        if (selected.isEmpty()) {
            _messages.tryEmit("Marca al menos un evento para importar.")
            return
        }

        val selections = selected.map { event ->
            ImportEventSelection(event = event, palette = preview.colorFor(event))
        }
        // El color del calendario refleja el color dominante de sus eventos seleccionados.
        val sourceColors = selections
            .groupBy { it.event.calendarName }
            .mapValues { (calendarName, list) ->
                list.groupingBy { it.palette }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
                    ?: preview.batchPalette
                    ?: preview.calendarPalettes[calendarName]
                    ?: EventPalette.LAVENDER
            }

        viewModelScope.launch {
            isImporting = true
            repository.importSelected(
                selections = selections,
                sourceColors = sourceColors,
                skipped = preview.parsed.skipped,
            )
                .onSuccess { summary ->
                    importPreview = null
                    selected.firstOrNull()
                        ?.date
                        ?.let(DateFormats::parseDateOrNull)
                        ?.let { date ->
                            month = YearMonth.from(date)
                            selectedDate = date
                        }
                    _messages.emit(summary.message)
                }
                .onFailure { error ->
                    val detail = error.message?.takeIf { it.isNotBlank() }
                    _messages.emit("No se pudo importar: ${detail ?: "error desconocido"}")
                }
            isImporting = false
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Edición de eventos
    // ---------------------------------------------------------------------------------------------

    fun openNewEvent(date: LocalDate = selectedDate) {
        draft = EventDraft(
            date = date,
            palette = EventPalette.LAVENDER,
        )
    }

    fun openEvent(event: CalendarEvent) {
        if (EventSourceType.isSynced(event.sourceType)) {
            _messages.tryEmit(
                "Este evento se sincroniza desde «${event.calendarName.ifBlank { "otro calendario" }}» " +
                    "y se edita en su origen."
            )
            return
        }
        val date = DateFormats.parseDateOrNull(event.date) ?: selectedDate
        val start = DateFormats.parseTimeOrNull(event.startTime) ?: LocalTime.of(9, 0)
        val parsedEnd = DateFormats.parseTimeOrNull(event.endTime) ?: LocalTime.of(10, 0)
        val end = if (!event.allDay && !parsedEnd.isAfter(start)) {
            start.plusHours(1).takeIf { it.isAfter(start) } ?: LocalTime.of(23, 59)
        } else {
            parsedEnd
        }
        draft = EventDraft(
            id = event.id,
            title = event.title,
            date = date,
            allDay = event.allDay,
            startTime = start,
            endTime = end,
            palette = EventPalette.fromHex(event.colorHex),
            calendarName = event.calendarName,
            sourceKey = event.sourceKey,
            sourceType = event.sourceType.ifBlank { EventSourceType.LOCAL },
            sourceId = event.sourceId,
        )
    }

    fun updateDraft(transform: (EventDraft) -> EventDraft) {
        draft = draft?.let(transform)
    }

    fun closeDraft() {
        draft = null
    }

    fun saveDraft() {
        val current = draft ?: return
        if (isSaving) return

        val title = current.title.trim()
        if (title.isEmpty()) {
            _messages.tryEmit("Escribe un título para el evento.")
            return
        }
        if (!current.allDay && !current.endTime.isAfter(current.startTime)) {
            _messages.tryEmit("La hora de fin debe ser posterior a la hora de inicio.")
            return
        }

        val event = CalendarEvent(
            id = current.id,
            title = title,
            date = current.date.toString(),
            startTime = if (current.allDay) "00:00" else DateFormats.formatTime(current.startTime),
            endTime = if (current.allDay) "23:59" else DateFormats.formatTime(current.endTime),
            colorHex = current.palette.hex,
            allDay = current.allDay,
            calendarName = current.calendarName,
            sourceKey = current.sourceKey,
            sourceType = current.sourceType,
            sourceId = current.sourceId,
        )

        viewModelScope.launch {
            isSaving = true
            runCatching { repository.saveEvent(event) }
                .onSuccess {
                    draft = null
                    month = YearMonth.from(current.date)
                    selectedDate = current.date
                    _messages.emit(if (current.isNew) "Evento creado." else "Evento actualizado.")
                }
                .onFailure { _messages.emit("No se pudo guardar el evento.") }
            isSaving = false
        }
    }

    fun deleteDraft() {
        val current = draft ?: return
        if (current.isNew) {
            draft = null
            return
        }
        viewModelScope.launch {
            runCatching { repository.deleteEvent(current.id) }
                .onSuccess {
                    draft = null
                    _messages.emit("Evento eliminado.")
                }
                .onFailure { _messages.emit("No se pudo eliminar el evento.") }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Calendarios importados
    // ---------------------------------------------------------------------------------------------

    fun updateSourceColor(sourceName: String, palette: EventPalette) {
        viewModelScope.launch {
            runCatching { repository.updateSourceColor(sourceName, palette) }
                .onSuccess { _messages.emit("«$sourceName» ahora usa ${palette.displayName.lowercase()}.") }
                .onFailure { _messages.emit("No se pudo cambiar el color del calendario.") }
        }
    }

    fun deleteSource(sourceName: String) {
        viewModelScope.launch {
            runCatching { repository.deleteSource(sourceName) }
                .onSuccess { _messages.emit("Calendario «$sourceName» eliminado.") }
                .onFailure { _messages.emit("No se pudo eliminar el calendario.") }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Sincronización: suscripciones URL y calendarios del dispositivo
    // ---------------------------------------------------------------------------------------------

    /** Refresca el estado del permiso y, si está concedido, vuelve a detectar calendarios. */
    fun onAppResumed() {
        val granted = syncManager.hasCalendarPermission()
        hasCalendarPermission = granted
        if (granted) refreshDeviceCalendars(showMessage = false)
    }

    fun onCalendarPermissionResult(granted: Boolean) {
        hasCalendarPermission = granted
        if (granted) {
            refreshDeviceCalendars(showMessage = true)
        } else {
            _messages.tryEmit(
                "Sin permiso de Calendarios no se pueden leer los eventos del dispositivo."
            )
        }
    }

    fun refreshDeviceCalendars() {
        refreshDeviceCalendars(showMessage = true)
    }

    private fun refreshDeviceCalendars(showMessage: Boolean) {
        if (isDetectingCalendars) return
        viewModelScope.launch {
            isDetectingCalendars = true
            syncManager.refreshDeviceCalendars().fold(
                onSuccess = { calendars ->
                    if (showMessage) {
                        _messages.emit(
                            if (calendars.isEmpty()) {
                                "No se encontraron calendarios en el dispositivo."
                            } else {
                                "Calendarios detectados: ${calendars.size}."
                            }
                        )
                    }
                },
                onFailure = { error ->
                    hasCalendarPermission = syncManager.hasCalendarPermission()
                    if (showMessage) {
                        _messages.emit(
                            error.message ?: "No se pudieron detectar los calendarios."
                        )
                    }
                },
            )
            isDetectingCalendars = false
        }
    }

    /** Descarga todas las suscripciones, resincroniza los calendarios activados y refresca. */
    fun syncNow() {
        if (isSyncing) return
        viewModelScope.launch {
            isSyncing = true
            runCatching { syncManager.syncAllNow() }.fold(
                onSuccess = { summary ->
                    hasCalendarPermission = syncManager.hasCalendarPermission()
                    _messages.emit(summary.message)
                },
                onFailure = { error ->
                    _messages.emit(
                        "No se pudo sincronizar: ${error.message ?: "error desconocido"}"
                    )
                },
            )
            isSyncing = false
        }
    }

    fun openAddSubscriptionDialog() {
        subscriptionFormError = null
        isAddSubscriptionDialogVisible = true
    }

    fun closeAddSubscriptionDialog() {
        if (!isSavingSubscription) {
            isAddSubscriptionDialogVisible = false
            subscriptionFormError = null
        }
    }

    fun clearSubscriptionFormError() {
        subscriptionFormError = null
    }

    fun addSubscription(name: String, url: String, palette: EventPalette) {
        if (isSavingSubscription) return
        viewModelScope.launch {
            isSavingSubscription = true
            subscriptionFormError = null
            syncManager.addSubscription(name = name, rawUrl = url, palette = palette).fold(
                onSuccess = { result ->
                    isAddSubscriptionDialogVisible = false
                    subscriptionFormError = null
                    val message = if (result.error != null) {
                        "Suscripción «${result.subscription.name}» añadida, pero no se pudo " +
                            "descargar: ${result.error}"
                    } else {
                        "Suscripción «${result.subscription.name}» añadida con " +
                            "${eventsLabel(result.eventCount)}."
                    }
                    _messages.emit(message)
                },
                onFailure = { error ->
                    subscriptionFormError = error.message ?: "No se pudo añadir la suscripción."
                },
            )
            isSavingSubscription = false
        }
    }

    fun syncSubscription(id: String) {
        if (id in busySubscriptionIds) return
        viewModelScope.launch {
            busySubscriptionIds = busySubscriptionIds + id
            val name = subscriptions.value.firstOrNull { it.id == id }?.name ?: "Suscripción"
            val result = syncManager.syncSubscription(id)
            busySubscriptionIds = busySubscriptionIds - id
            result.fold(
                onSuccess = { count ->
                    _messages.emit("«$name» actualizada con ${eventsLabel(count)}.")
                },
                onFailure = { error ->
                    _messages.emit(
                        "No se pudo actualizar «$name»: ${error.message ?: "error desconocido"}"
                    )
                },
            )
        }
    }

    fun updateSubscriptionColor(id: String, palette: EventPalette) {
        viewModelScope.launch {
            val updated = syncManager.updateSubscriptionColor(id, palette)
            if (updated) {
                val name = subscriptions.value.firstOrNull { it.id == id }?.name ?: "Suscripción"
                _messages.emit("«$name» ahora usa ${palette.displayName.lowercase()}.")
            } else {
                _messages.emit("La suscripción ya no existe.")
            }
        }
    }

    fun deleteSubscription(id: String) {
        viewModelScope.launch {
            val name = subscriptions.value.firstOrNull { it.id == id }?.name ?: "Suscripción"
            runCatching { syncManager.deleteSubscription(id) }
                .onSuccess { _messages.emit("Suscripción «$name» eliminada.") }
                .onFailure { _messages.emit("No se pudo eliminar la suscripción.") }
        }
    }

    fun setDeviceCalendarEnabled(calendar: DeviceCalendar, enabled: Boolean) {
        if (calendar.id in busyDeviceCalendarIds) return
        viewModelScope.launch {
            busyDeviceCalendarIds = busyDeviceCalendarIds + calendar.id
            val result = syncManager.setDeviceCalendarEnabled(calendar.id, enabled)
            busyDeviceCalendarIds = busyDeviceCalendarIds - calendar.id
            result.fold(
                onSuccess = { count ->
                    if (enabled) {
                        _messages.emit(
                            "«${calendar.displayName}» activado con ${eventsLabel(count)}."
                        )
                    } else {
                        _messages.emit("«${calendar.displayName}» desactivado.")
                    }
                },
                onFailure = { error ->
                    hasCalendarPermission = syncManager.hasCalendarPermission()
                    _messages.emit(
                        "No se pudo actualizar «${calendar.displayName}»: " +
                            (error.message ?: "error desconocido")
                    )
                },
            )
        }
    }

    fun updateDeviceCalendarColor(id: String, palette: EventPalette) {
        viewModelScope.launch {
            val updated = syncManager.updateDeviceCalendarColor(id, palette)
            if (updated) {
                val name = deviceCalendars.value.firstOrNull { it.id == id }?.displayName
                    ?: "Calendario"
                _messages.emit("«$name» ahora usa ${palette.displayName.lowercase()}.")
            } else {
                _messages.emit("El calendario ya no está disponible.")
            }
        }
    }

    private fun eventsLabel(count: Int): String =
        "$count ${if (count == 1) "evento" else "eventos"}"
}
