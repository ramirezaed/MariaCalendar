# Proyecto: Calendario mensual (app Android + widget Glance)

## Objetivo
App Android nativa en Kotlin (Compose/Material 3) con widget mensual Jetpack Glance. Muestra eventos con título y horario, importa `.ics` locales con vista previa y sincroniza automáticamente suscripciones `.ics` por URL y calendarios nativos de Android.

## Stack
- AGP 9.5.3, Gradle 9.6.0, Kotlin 2.2.10, Compose BOM 2026.02.01, compileSdk/targetSdk 37, minSdk 24, Java 11 + desugaring.
- Glance 1.2.0, Room 2.8.5 (KSP), Lifecycle 2.9.4, Activity Compose 1.10.1, Coroutines 1.10.2.
- WorkManager `androidx.work:work-runtime-ktx:2.7.1` (en caché; sin OkHttp: descarga con `HttpURLConnection`).
- `JAVA_HOME`: `C:\Program Files\Android\Android Studio\jbr` (java no está en PATH).

## Arquitectura
- `data/`: Room v2 (`calendar_widget.db`): `CalendarEvent` (un día por fila, `sourceKey` único, `sourceType`/`sourceId`), `CalendarSource`, `CalendarSubscription` (URL única), `DeviceCalendar`, DAO y `CalendarRepository` (inserciones en bloques de 80).
- `ics/`: parser propio (`IcsParser`) con recurrencias, zonas, CATEGORIES/DESCRIPTION.
- `sync/`: `IcsUrl` (normaliza `webcal://`/`webcals://` a `https://`), `HttpIcsDownloader`, `IcsSyncMapper`, `DeviceEventMapper`, `DeviceCalendarReader` (`CalendarContract.Instances`), `SyncModels`, `CalendarSyncManager` (Mutex + `lockedIo` en `Dispatchers.IO`, flujos, observer), `SyncScheduler` y `SyncWorker`.
- `ui/`: `CalendarApp` + `CalendarViewModel`; pestañas Agenda, Calendarios y Sincronizar (`SyncScreen.kt`), vista previa de importación, editor y selector de paleta.
- `widget/`: `CalendarWidget` (Glance, `SizeMode.Exact`), `WidgetUpdater.updateAll`.
- `CalendarApplication`: programa el trabajo periódico y registra el `ContentObserver` de `CalendarContract.Events.CONTENT_URI`.
- Tests JVM en `app/src/test` (61 tests).

## Reglas
- Widget: fondo `#261D1E`, radio 26dp, paleta Lavanda `#8AB4F8`, Naranja `#F28B82`, Amarillo `#FDD663`, Verde `#81C995`, Rosa `#F2B8B5`; tarjetas por color, horario `HH:mm-HH:mm` o `Todo el día`, overflow `+N` clicable.
- Conservar importación manual `.ics` con vista previa/filtros/selección.
- Tras cualquier cambio de datos, refrescar el widget con `WidgetUpdater.updateAll`.
- Eventos `url`/`device` son de solo lectura en la app; se editan en su origen.
- `gradle.properties`: `android.disallowKotlinSourceSets=false`.
- Lint debe quedar sin errores.
