# Progreso

## Funciona
- Widget mensual Glance con navegación de meses, overflow `+N`, día actual con círculo rosa pastel, tarjetas por color y apertura de la app en un día.
- Importación local `.ics` con parser de recurrencias, vista previa, filtros, selección y colores.
- CRUD de eventos manuales, pestaña Calendarios con color/eliminación y onboarding.
- Suscripciones `.ics` por URL: alta, actualización individual, cambio de color, borrado con confirmación y error visible si el enlace no es `.ics`.
- Calendarios Android: permiso en runtime, detección, activación/desactivación, color, resincronización por `ContentObserver` y solo lectura de eventos sincronizados.
- Sincronización manual («Sincronizar ahora»), programada cada 2 h con red y refresco del widget tras cada cambio.

## Verificación
- JVM: 61 tests en verde (`MonthGridTest` 6, `ExampleUnitTest` 1, `IcsParserTest` 18, `SampleIcsTest` 1, `DeviceEventMapperTest` 9, `HttpIcsDownloaderTest` 3, `IcsSyncMapperTest` 3, `IcsUrlTest` 8, `SyncSummaryTest` 6, `ImportPreviewTest` 6).
- `:app:testDebugUnitTest :app:assembleDebug :app:lintDebug` en verde; lint 0 errores y 13 avisos (versiones/checks obsoletos de lifecycle/dependencias).
- Emulador API 37: migración real v1→v2 conservando 14 eventos; job periódico en `dumpsys jobscheduler` con red y latencia ~2 h; permiso denegado/concedido; calendario `Prueba` (3 eventos de proveedor → 4 filas) activado, `ContentObserver` detectó alta sin acción manual; color Verde aplicado; suscripción `webcal://www.officeholidays.com/ics/spain` → `https://…`, 96 eventos sin duplicados, color Amarillo y luego Rosa reflejados en widget; URL inválida `https://www.example.com/` con `lastError` y 0 eventos; URL duplicada rechazada en diálogo; «Actualizar» y «Sincronizar ahora» con snackbar; borrado de suscripción elimina sus 96 eventos; Switch OFF elimina los 4 eventos del dispositivo y vuelve a sincronizar al reactivar; tocar evento sincronizado muestra aviso de solo lectura.
- `SyncWorker` ejecutado realmente por WorkManager (disparado con un `DebugSyncTrigger` temporal solo debug, ya eliminado del APK final): log `SyncWorker: Sincronización completada: 1 calendario del dispositivo.`, resultado `SUCCESS`, `lastSyncedAt` actualizado y 4 eventos de dispositivo resincronizados. `adb shell cmd jobscheduler run -f` no sirve para probar WorkManager 2.7.1 porque el forzado no entrega los extras con `workSpecId` a `SystemJobService`.
- Widget en launcher: feriados en rosa, eventos de dispositivo en verde, locales en amarillo, día 22 con círculo rosa; tras borrar suscripciones/desactivar calendario solo quedan los eventos locales.
- APK final: `app/build/outputs/apk/debug/app-debug.apk` (15 891 587 bytes, 22/12/2026 13:59, SHA-256 `A21AE7E14CC5953BEBEEC08F7A17951BB3341C79748FA33F76EF372FCA52EBAB`), sin receptor de depuración. Emulador apagado.

## Limitaciones conocidas
- La ejecución periódica de WorkManager es aproximada (puede retrasarse por Doze/batería); no se fuerza ejecución exacta.
- El `ContentObserver` solo actúa mientras el proceso de la app está vivo.
- La app lee calendarios del proveedor en modo solo lectura; no crea ni edita eventos nativos.
- Solo se aceptan enlaces `https`, `webcal` y `webcals` (sin HTTP plano).

## Pendiente / bloqueos
- Ninguno.
