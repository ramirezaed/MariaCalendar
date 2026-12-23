package com.example.widget.sync

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import com.example.widget.data.AppDatabase
import com.example.widget.data.CalendarSubscription
import com.example.widget.data.DeviceCalendar
import com.example.widget.data.EventSourceType
import com.example.widget.ics.IcsParser
import com.example.widget.model.EventPalette
import com.example.widget.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import javax.net.ssl.SSLException

/**
 * Coordina las fuentes que se actualizan solas: suscripciones `.ics` por URL y calendarios del
 * proveedor nativo de Android. Serializa todas las escrituras con un [Mutex] para que el
 * observador, el botón «Sincronizar ahora» y WorkManager no se pisen entre sí.
 */
class CalendarSyncManager(
    context: Context,
    private val database: AppDatabase,
    private val fetcher: IcsFetcher = HttpIcsDownloader(),
    private val parser: IcsParser = IcsParser(),
    private val reader: DeviceCalendarReader = DeviceCalendarReader(context),
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val appContext = context.applicationContext
    private val dao = database.calendarDao()
    private val mutex = Mutex()
    private val observerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var deviceObserver: ContentObserver? = null
    private var observerJob: Job? = null

    fun observeSubscriptions() = dao.observeSubscriptions()

    fun observeDeviceCalendars() = dao.observeDeviceCalendars()

    fun hasCalendarPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    /** Ejecuta siempre en IO (descargas, parseo y consultas al proveedor) y en exclusión mutua. */
    private suspend fun <T> lockedIo(block: suspend () -> T): T =
        withContext(Dispatchers.IO) { mutex.withLock { block() } }

    // ---------------------------------------------------------------------------------------------
    // Suscripciones por URL
    // ---------------------------------------------------------------------------------------------

    /** Valida, guarda y descarga por primera vez una suscripción. */
    suspend fun addSubscription(
        name: String,
        rawUrl: String,
        palette: EventPalette,
    ): Result<SubscriptionAddResult> = lockedIo {
        runCatching {
            val cleanName = name.trim().take(MAX_NAME_LENGTH)
            if (cleanName.isEmpty()) {
                throw IllegalArgumentException("Escribe un nombre para la suscripción.")
            }
            val url = IcsUrl.normalize(rawUrl.take(MAX_URL_LENGTH))
            if (dao.getSubscriptions().any { it.url.equals(url, ignoreCase = true) }) {
                throw IllegalArgumentException("Ya tienes una suscripción con ese enlace.")
            }
            val subscription = CalendarSubscription(
                id = UUID.randomUUID().toString(),
                name = cleanName,
                url = url,
                colorHex = palette.hex,
            )
            dao.upsertSubscription(subscription)

            val firstSync = runCatching { syncSubscriptionInternal(subscription) }
            WidgetUpdater.updateAll(appContext)
            val latest = dao.getSubscription(subscription.id) ?: subscription
            SubscriptionAddResult(
                subscription = latest,
                eventCount = firstSync.getOrDefault(0),
                error = firstSync.exceptionOrNull()
                    ?.toUserMessage("No se pudo descargar el calendario."),
            )
        }
    }

    /** Vuelve a descargar una suscripción y reemplaza sus eventos anteriores. */
    suspend fun syncSubscription(id: String): Result<Int> = lockedIo {
        val subscription = dao.getSubscription(id)
            ?: return@lockedIo Result.failure(
                IllegalStateException("La suscripción ya no existe.")
            )
        val result = runCatching { syncSubscriptionInternal(subscription) }
        WidgetUpdater.updateAll(appContext)
        result.fold(
            onSuccess = { Result.success(it) },
            onFailure = {
                Result.failure(it.asUserException("No se pudo actualizar la suscripción."))
            },
        )
    }

    suspend fun updateSubscriptionColor(id: String, palette: EventPalette): Boolean =
        lockedIo {
            val subscription = dao.getSubscription(id) ?: return@lockedIo false
            database.withTransaction {
                dao.upsertSubscription(subscription.copy(colorHex = palette.hex))
                dao.updateColorForSource(EventSourceType.URL, id, palette.hex)
            }
            WidgetUpdater.updateAll(appContext)
            true
        }

    suspend fun deleteSubscription(id: String) = lockedIo {
        database.withTransaction {
            dao.deleteEventsBySource(EventSourceType.URL, id)
            dao.deleteSubscription(id)
        }
        WidgetUpdater.updateAll(appContext)
    }

    /** Descarga, parsea y sustituye los eventos de una suscripción. Lanza si algo falla. */
    private suspend fun syncSubscriptionInternal(subscription: CalendarSubscription): Int =
        try {
            val rawText = fetcher.fetch(subscription.url)
            if (!rawText.contains("BEGIN:VCALENDAR", ignoreCase = true)) {
                throw IllegalStateException("El enlace no devolvió un calendario .ics válido.")
            }
            val parsed = parser.parse(
                rawText = rawText,
                fallbackCalendarName = subscription.name,
            )
            val events = IcsSyncMapper.map(subscription, parsed)
            val timestamp = now()
            database.withTransaction {
                dao.deleteEventsBySource(EventSourceType.URL, subscription.id)
                events.chunked(INSERT_CHUNK).forEach { chunk -> dao.upsertEvents(chunk) }
                dao.upsertSubscription(
                    subscription.copy(lastSyncedAt = timestamp, lastError = "")
                )
            }
            events.size
        } catch (error: Throwable) {
            runCatching {
                dao.upsertSubscription(
                    subscription.copy(
                        lastError = error.toUserMessage("No se pudo actualizar la suscripción.")
                    )
                )
            }
            throw error
        }

    // ---------------------------------------------------------------------------------------------
    // Calendarios del dispositivo
    // ---------------------------------------------------------------------------------------------

    /**
     * Detecta los calendarios del proveedor y los guarda conservando activación, color y fecha de
     * última sincronización. Los calendarios nuevos empiezan desactivados.
     */
    suspend fun refreshDeviceCalendars(): Result<List<DeviceCalendar>> = lockedIo {
        startObservingDeviceCalendar()
        runCatching {
            val removedEnabled = refreshDeviceCalendarsInternal()
            if (removedEnabled) WidgetUpdater.updateAll(appContext)
            dao.getDeviceCalendars()
        }.fold(
            onSuccess = { Result.success(it) },
            onFailure = {
                Result.failure(
                    it.asUserException(
                        "Concede el permiso de Calendarios para detectar los calendarios."
                    )
                )
            },
        )
    }

    /** Activa un calendario (sincronizándolo al momento) o lo desactiva y borra sus eventos. */
    suspend fun setDeviceCalendarEnabled(id: String, enabled: Boolean): Result<Int> =
        lockedIo {
            val calendar = dao.getDeviceCalendar(id)
                ?: return@lockedIo Result.failure(
                    IllegalStateException("El calendario ya no está disponible.")
                )
            if (!enabled) {
                database.withTransaction {
                    dao.upsertDeviceCalendar(calendar.copy(enabled = false, lastError = ""))
                    dao.deleteEventsBySource(EventSourceType.DEVICE, id)
                }
                WidgetUpdater.updateAll(appContext)
                return@lockedIo Result.success(0)
            }
            if (!hasCalendarPermission()) {
                return@lockedIo Result.failure(
                    IllegalStateException(
                        "Concede el permiso de Calendarios para activar este calendario."
                    )
                )
            }
            val active = calendar.copy(enabled = true)
            dao.upsertDeviceCalendar(active)
            runCatching { syncDeviceCalendarInternal(active) }.fold(
                onSuccess = { count ->
                    WidgetUpdater.updateAll(appContext)
                    Result.success(count)
                },
                onFailure = { error ->
                    if (error is SecurityException) {
                        dao.upsertDeviceCalendar(calendar.copy(enabled = false))
                    } else {
                        recordDeviceError(active, error)
                    }
                    WidgetUpdater.updateAll(appContext)
                    Result.failure(
                        error.asUserException("No se pudieron leer los eventos del calendario.")
                    )
                },
            )
        }

    suspend fun updateDeviceCalendarColor(id: String, palette: EventPalette): Boolean =
        lockedIo {
            val calendar = dao.getDeviceCalendar(id) ?: return@lockedIo false
            database.withTransaction {
                dao.upsertDeviceCalendar(calendar.copy(colorHex = palette.hex))
                dao.updateColorForSource(EventSourceType.DEVICE, id, palette.hex)
            }
            WidgetUpdater.updateAll(appContext)
            true
        }

    /**
     * Sincroniza la lista de calendarios del proveedor. Devuelve `true` si se eliminó algún
     * calendario activado (por lo que hay que refrescar el widget).
     */
    private suspend fun refreshDeviceCalendarsInternal(): Boolean {
        val detected = reader.readCalendars()
        var removedEnabled = false
        database.withTransaction {
            val existingList = dao.getDeviceCalendars()
            val existing = existingList.associateBy { it.id }
            val detectedIds = detected.map { it.id }.toSet()
            val removed = existingList.filter { it.id !in detectedIds }
            if (removed.isNotEmpty()) {
                removedEnabled = removed.any { it.enabled }
                dao.deleteDeviceCalendars(removed.map { it.id })
                removed.forEach { dao.deleteEventsBySource(EventSourceType.DEVICE, it.id) }
            }

            val existingCount = existingList.size
            var newIndex = 0
            val merged = detected.map { info ->
                val old = existing[info.id]
                if (old != null) {
                    old.copy(
                        displayName = info.displayName,
                        accountName = info.accountName,
                        accountType = info.accountType,
                        ownerAccount = info.ownerAccount,
                    )
                } else {
                    DeviceCalendar(
                        id = info.id,
                        displayName = info.displayName,
                        accountName = info.accountName,
                        accountType = info.accountType,
                        ownerAccount = info.ownerAccount,
                        enabled = false,
                        colorHex = EventPalette.entries[
                            (existingCount + newIndex++) % EventPalette.entries.size
                        ].hex,
                    )
                }
            }
            if (merged.isNotEmpty()) {
                dao.upsertDeviceCalendars(merged)
            }
        }
        return removedEnabled
    }

    /** Lee las instancias de un calendario y sustituye sus eventos. Lanza si algo falla. */
    private suspend fun syncDeviceCalendarInternal(calendar: DeviceCalendar): Int = try {
        val events = reader.readEvents(
            calendarId = calendar.id,
            calendarName = calendar.displayName,
            colorHex = calendar.colorHex,
        )
        val timestamp = now()
        database.withTransaction {
            dao.deleteEventsBySource(EventSourceType.DEVICE, calendar.id)
            events.chunked(INSERT_CHUNK).forEach { chunk -> dao.upsertEvents(chunk) }
            dao.upsertDeviceCalendar(calendar.copy(lastSyncedAt = timestamp, lastError = ""))
        }
        events.size
    } catch (error: Throwable) {
        recordDeviceError(calendar, error)
        throw error
    }

    private suspend fun recordDeviceError(calendar: DeviceCalendar, error: Throwable) {
        runCatching {
            dao.upsertDeviceCalendar(
                calendar.copy(
                    lastError = error.toUserMessage(
                        "No se pudieron leer los eventos del calendario."
                    )
                )
            )
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Sincronización completa, manual y periódica
    // ---------------------------------------------------------------------------------------------

    /**
     * Descarga todas las suscripciones, vuelve a leer los calendarios activados y refresca el
     * widget. Los errores de una fuente se registran en ella sin detener a las demás.
     */
    suspend fun syncAllNow(): SyncSummary = lockedIo {
        startObservingDeviceCalendar()
        syncAllInternal()
    }

    private suspend fun syncAllInternal(): SyncSummary {
        if (hasCalendarPermission()) {
            runCatching { refreshDeviceCalendarsInternal() }
                .onFailure { Log.w(TAG, "No se pudieron detectar los calendarios", it) }
        }

        var subscriptionsSynced = 0
        var subscriptionEvents = 0
        var subscriptionsFailed = 0
        dao.getSubscriptions().forEach { subscription ->
            runCatching { syncSubscriptionInternal(subscription) }.fold(
                onSuccess = {
                    subscriptionsSynced++
                    subscriptionEvents += it
                },
                onFailure = { subscriptionsFailed++ },
            )
        }

        var deviceCalendarsSynced = 0
        var deviceEvents = 0
        var deviceCalendarsFailed = 0
        var deviceCalendarsSkipped = 0
        val enabledCalendars = dao.getDeviceCalendars().filter { it.enabled }
        if (enabledCalendars.isNotEmpty()) {
            if (!hasCalendarPermission()) {
                deviceCalendarsSkipped = enabledCalendars.size
            } else {
                enabledCalendars.forEach { calendar ->
                    runCatching { syncDeviceCalendarInternal(calendar) }.fold(
                        onSuccess = {
                            deviceCalendarsSynced++
                            deviceEvents += it
                        },
                        onFailure = { deviceCalendarsFailed++ },
                    )
                }
            }
        }

        WidgetUpdater.updateAll(appContext)
        return SyncSummary(
            subscriptionsSynced = subscriptionsSynced,
            subscriptionEvents = subscriptionEvents,
            subscriptionsFailed = subscriptionsFailed,
            deviceCalendarsSynced = deviceCalendarsSynced,
            deviceEvents = deviceEvents,
            deviceCalendarsFailed = deviceCalendarsFailed,
            deviceCalendarsSkipped = deviceCalendarsSkipped,
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Observador de cambios del proveedor de calendarios
    // ---------------------------------------------------------------------------------------------

    /**
     * Registra un [ContentObserver] sobre `Events.CONTENT_URI`. Los cambios externos (altas,
     * ediciones, borrados) se agrupan durante un instante y después resincronizan los calendarios
     * activados y el widget. No hace falta llamarlo más de una vez.
     */
    @Synchronized
    fun startObservingDeviceCalendar() {
        if (deviceObserver != null) return
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                onDeviceCalendarChanged()
            }

            override fun onChange(selfChange: Boolean, uri: Uri?) {
                onDeviceCalendarChanged()
            }
        }
        runCatching {
            appContext.contentResolver.registerContentObserver(
                CalendarContract.Events.CONTENT_URI,
                true,
                observer,
            )
        }.onSuccess {
            deviceObserver = observer
        }.onFailure {
            Log.w(TAG, "No se pudo registrar el observador de calendarios", it)
        }
    }

    @Synchronized
    fun stopObservingDeviceCalendar() {
        observerJob?.cancel()
        observerJob = null
        deviceObserver?.let { observer ->
            runCatching { appContext.contentResolver.unregisterContentObserver(observer) }
        }
        deviceObserver = null
    }

    private fun onDeviceCalendarChanged() {
        observerJob?.cancel()
        observerJob = observerScope.launch {
            delay(OBSERVER_DEBOUNCE_MS)
            mutex.withLock {
                if (!hasCalendarPermission()) return@withLock
                var removedEnabled = false
                runCatching { refreshDeviceCalendarsInternal() }
                    .onSuccess { removedEnabled = it }
                    .onFailure { Log.w(TAG, "No se pudieron refrescar los calendarios", it) }
                val enabled = dao.getDeviceCalendars().filter { it.enabled }
                if (enabled.isEmpty()) {
                    if (removedEnabled) WidgetUpdater.updateAll(appContext)
                    return@withLock
                }
                enabled.forEach { calendar ->
                    runCatching { syncDeviceCalendarInternal(calendar) }
                        .onFailure {
                            Log.w(TAG, "No se pudo sincronizar «${calendar.displayName}»", it)
                        }
                }
                WidgetUpdater.updateAll(appContext)
            }
        }
    }

    private companion object {
        const val TAG = "CalendarSyncManager"
        const val OBSERVER_DEBOUNCE_MS = 700L
        const val INSERT_CHUNK = 80
        const val MAX_NAME_LENGTH = 60
        const val MAX_URL_LENGTH = 2048
    }
}

private fun Throwable.toUserMessage(fallback: String): String = when (this) {
    is UnknownHostException, is ConnectException -> "No se pudo conectar con el servidor."
    is SocketTimeoutException -> "El servidor tardó demasiado en responder."
    is SSLException -> "No se pudo establecer una conexión segura."
    is SecurityException -> fallback
    else -> message?.takeIf { it.isNotBlank() } ?: fallback
}

private fun Throwable.asUserException(fallback: String): Throwable =
    IllegalStateException(toUserMessage(fallback), this)
