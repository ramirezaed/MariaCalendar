# Contexto actual (22/12/2026)

## Estado
- Funcionalidad de sincronización automática completada, compilada y verificada en emulador API 37.
- APK debug generado en `app/build/outputs/apk/debug/app-debug.apk`.
- No hay tareas pendientes de implementación; emulador apagado al cierre.

## Implementación clave
- Suscripciones `.ics` por URL: alta con nombre/color, `webcal`/`webcals` → `https`, descarga en IO, parseo reutilizando `IcsParser` y reemplazo total de eventos de la suscripción. Un fallo conserva eventos previos y registra `lastError`; un `.ics` válido vacío sí reemplaza por lista vacía. No se permiten URLs duplicadas.
- Calendarios Android: permiso `READ_CALENDAR` en runtime, lista con Switch/color, lectura de `Instances` (18 meses atrás / 24 adelante), multi-día dividido por día, all-day en UTC y omisión de `STATUS_CANCELLED`. Nuevos calendarios desactivados por defecto.
- `ContentObserver` con `notifyForDescendants=true` y debounce de 700 ms: refresca metadatos y resincroniza solo calendarios activados; sin permiso no actúa.
- WorkManager: trabajo único `calendar_periodic_sync` cada 2 h con `NetworkType.CONNECTED`; `SyncWorker` llama a `syncAllNow()` y pide reintento solo ante fallo inesperado. Botón «Sincronizar ahora» en Agenda y Sincronizar.
- UI: tercera pestaña «Sincronizar», tarjetas de suscripción/calendario con actualizar/eliminar y confirmación, errores de alta dentro del diálogo, snackbars con resumen; eventos sincronizados sin lápiz de edición y aviso de solo lectura.

## Decisiones recientes
- Room v2 con `MIGRATION_1_2`: `sourceType`/`sourceId` con defaults SQL `'local'`/`''`; tablas `calendar_subscriptions` y `device_calendars`.
- Orígenes `EventSourceType`: `manual`, `local`, `url`, `device`; `sourceKey` con prefijos `url:<id>|…` y `device:<calendarId>|…`.
- Las consultas de calendarios locales filtran `sourceType = 'local'` (también el conteo en Calendarios).
- `DateFormats.timestampDateTime(millis)` para «22 dic 2026 · 13:42».

## Próximos pasos
- Ninguno obligatorio. Mejoras futuras posibles: sincronización exacta con `AlarmManager`/JobScheduler, edición de eventos del dispositivo, soporte de proxies/TLS alternativos.
