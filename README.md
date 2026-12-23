# Calendario mensual — app Android + widget Jetpack Glance

Aplicación Android nativa escrita en Kotlin que muestra un calendario mensual oscuro en la
pantalla de inicio mediante **Jetpack Glance** y permite gestionar los eventos desde una app
**Jetpack Compose / Material 3**. Los eventos se importan de archivos `.ics` locales, de
suscripciones `.ics` por URL (`https://` / `webcal://`) o de los calendarios nativos de Android,
se guardan en **Room** y se pueden crear, editar, colorear y eliminar. La sincronización se
mantiene al día con **WorkManager** y un `ContentObserver` sobre el proveedor de calendarios.

## Funcionalidades

### Widget mensual (Jetpack Glance)

- Fondo `#261D1E`, esquinas redondeadas (26 dp) y tarjetas de evento con esquinas suaves.
- Cabecera con el mes en blanco, flechas `<` / `>` para cambiar de mes sin abrir la app y botón
  rosa `+` que abre la app y lanza la importación de un `.ics`.
- Cuadrícula de 7 columnas que empieza en **domingo** y muestra siempre un mínimo de 5 semanas
  (6 en los meses que lo necesitan).
- Días fuera del mes atenuados; el día de hoy lleva un círculo rosa pastel con el número oscuro.
- Cada día apila sus eventos como tarjetas de color pastel. La tarjeta muestra el **título**
  (9 sp, negrita, truncado con `…` según el ancho de la celda) y el **horario** (8 sp, fuente
  condensada, `09:00-10:30`); los eventos de todo el día muestran `Todo el día`.
- Orden de las tarjetas dentro de la celda: todo el día primero, luego por color (lavanda,
  naranja, amarillo, verde, rosa), hora de inicio y título.
- Si no caben todos los eventos en una celda se muestran los que caben y un indicador `+N`
  (también clicable, abre la agenda de ese día). En celdas bajas se conserva la primera tarjeta
  y `+N` se muestra debajo.
- El número de eventos visibles y el largo máximo del título se adaptan al tamaño real del
  widget (`LocalSize` con `SizeMode.Exact`), por lo que funciona al redimensionarlo.
- El widget es interactivo: tocar un día o una tarjeta abre la app en esa fecha; el botón `+`
  abre la app y el selector de archivos.
- El mes visible se guarda por widget en `PreferencesGlanceStateDefinition`. El widget se
  refresca al importar, editar, colorear o eliminar eventos y también al cambiar la fecha, la
  hora o la zona horaria del dispositivo (para que el círculo de «hoy» no quede obsoleto).

### App (Compose + Material 3)

- Tema oscuro fijo con fondo `#171213`, superficie `#261D1E` y color primario rosa `#F2B8B5`.
- **Agenda**: cabecera con botón «Importar .ics», tarjeta de mes interactiva con puntos de
  color por día, agenda del día seleccionado, tarjeta con botón «Sincronizar ahora» y botón
  flotante «Nuevo evento».
- **Calendarios**: lista de calendarios importados localmente con su número de eventos, fecha de
  última importación, selector de color y eliminación con confirmación.
- **Sincronizar**: botón «Sincronizar ahora», gestión de suscripciones `.ics` por URL y lista de
  calendarios del dispositivo con interruptor y selector de color.
- **Editor de evento** a pantalla completa: título, fecha (DatePicker de Material 3), horario
  (TimePicker de Material 3), interruptor «Todo el día», selector de color de la paleta y
  eliminación con confirmación. Validación de título obligatorio y de que la hora de fin sea
  posterior a la de inicio.
- **Onboarding** cuando aún no hay eventos, con accesos directos para importar o crear uno.
- Importación con `ActivityResultContracts.OpenDocument` y lectura inmediata del `Uri` a través
  de `ContentResolver`.
- **Vista previa de importación**: tras leer el `.ics` se muestran todos los eventos con búsqueda,
  filtros por `CATEGORIES`, filtro «Desde hoy», selección individual o de los visibles, color del
  lote o por categoría y un botón «Importar seleccionados (X)». Nada se guarda hasta confirmar.
- Botón atrás del sistema cierra la vista previa o el editor antes de salir de la actividad.

### Importación `.ics`

- El archivo se parsea **en memoria**; la pantalla «Seleccionar eventos a importar» permite revisar, buscar
  por título/descripción/categoría, filtrar por categorías (`CATEGORIES`), por «Desde hoy» y
  marcar o desmarcar eventos. Si el archivo no trae categorías se ofrecen prefijos repetidos de
  los títulos y el buscador; siempre está disponible el filtro por fecha.
- Cada evento se puede marcar individualmente; el botón maestro «Seleccionar todos /
  Deseleccionar todos» actúa solo sobre los eventos visibles con los filtros activos.
- El color se puede aplicar a todo el lote con la paleta del widget o asignar por categoría
  (el color de categoría tiene prioridad). Si no se elige ninguno, cada calendario conserva su
  color y los nuevos reciben el siguiente de la paleta en el orden
  Lavanda → Naranja → Amarillo → Verde → Rosa.
- Al confirmar, se guardan **solo los eventos seleccionados** en una transacción y se refresca el
  widget. Los eventos con la misma `sourceKey` se actualizan sin duplicarse; los eventos no
  seleccionados y los manuales no se tocan.
- Los eventos con `STATUS:CANCELLED` y las entradas `VEVENT` inválidas se omiten y se informa
  del número de omitidos.

### Sincronización automática

- **Suscripciones por URL**: en la pestaña **Sincronizar** se pega un enlace `https://…` o
  `webcal://…`, se elige un nombre y un color de la paleta. Los enlaces `webcal://` (y
  `webcals://`) se convierten automáticamente a `https://` antes de descargar.
- La descarga se hace con `HttpURLConnection` en corrutinas (`Dispatchers.IO`), con timeouts,
  redirecciones y un límite de 10 MiB. El texto se parsea con el mismo `IcsParser` del archivo
  local y se rechaza cualquier respuesta que no contenga `BEGIN:VCALENDAR`.
- Cada suscripción tiene un `id` propio y sus eventos usan `sourceType = "url"`,
  `sourceId = id` y claves `url:<id>|<clave original>`. En cada actualización se borran **todos**
  los eventos anteriores de esa suscripción y se insertan los nuevos en una transacción: no hay
  duplicados y desaparecen los eventos cancelados o movidos. Si la descarga falla se conserva la
  última copia y se muestra el error en la tarjeta.
- Se puede cambiar el color (se aplica al instante a la suscripción y a sus eventos), actualizar
  una suscripción concreta, eliminarla (con confirmación) o añadir varias.
- **Calendarios del dispositivo**: se solicita `READ_CALENDAR` en tiempo de ejecución y se leen
  con `CalendarContract.Calendars` todos los calendarios visibles para la app (cuenta de Google,
  feriados, calendarios suscritos, etc.). Cada uno aparece con su cuenta, un `Switch` para
  activarlo o desactivarlo y el selector de color. Los nuevos empiezan desactivados.
- Los eventos de un calendario activado se leen de `CalendarContract.Instances` en la misma
  ventana de 18 meses atrás / 24 adelante. Se dividen en una fila por día igual que el parser,
  omiten los cancelados y usan `sourceType = "device"`, `sourceId = id` y claves
  `device:<id>|<evento>|<inicio>|<fecha>`. Al desactivar un calendario se borran sus eventos.
- Un `ContentObserver` registrado sobre `CalendarContract.Events.CONTENT_URI` detecta altas,
  ediciones y borrados del proveedor: tras una pequeña agrupación (700 ms) resincroniza los
  calendarios activados y refresca el widget.
- **WorkManager**: un `PeriodicWorkRequest` único cada **2 horas** con restricción de red
  ejecuta `SyncWorker`, que vuelve a descargar todas las suscripciones, refresca la lista y
  resincroniza los calendarios activados, y llama a `WidgetUpdater.updateAll`.
- El botón **Sincronizar ahora** (en la tarjeta de la Agenda y en la pestaña Sincronizar) hace
  lo mismo inmediatamente y muestra un resumen con fuentes actualizadas, errores o calendarios
  sin permiso.
- Los eventos sincronizados se muestran con el color de su fuente, pero son de solo lectura en
  la app: al tocarlos se avisa de que se editan en su calendario original. Los eventos manuales,
  los importados localmente y sus calendarios no se modifican al sincronizar.

## Paleta de colores

| Color    | HEX       | Uso                                        |
|----------|-----------|--------------------------------------------|
| Lavanda  | `#8AB4F8` | Tarjeta de evento y punto en la app        |
| Naranja  | `#F28B82` | Tarjeta de evento y punto en la app        |
| Amarillo | `#FDD663` | Tarjeta de evento y punto en la app        |
| Verde    | `#81C995` | Tarjeta de evento y punto en la app        |
| Rosa     | `#F2B8B5` | Tarjeta de evento y punto en la app        |

Los colores se guardan como HEX en Room. El texto oscuro `#211819` sobre las tarjetas pastel
mantiene un contraste alto; el horario se dibuja con una opacidad del 82 % para diferenciarse
del título sin perder legibilidad.

## Stack y versiones

| Componente                 | Versión        |
|----------------------------|----------------|
| Android Gradle Plugin      | 9.5.3          |
| Gradle (wrapper)           | 9.6.0          |
| Kotlin                     | 2.2.10         |
| KSP                        | 2.2.10-2.0.2   |
| Jetpack Compose BOM        | 2026.02.01     |
| Material 3                 | vía BOM        |
| Jetpack Glance AppWidget   | 1.2.0          |
| Room                       | 2.8.5          |
| Lifecycle                  | 2.9.4          |
| Activity Compose           | 1.10.1         |
| Coroutines                 | 1.10.2         |
| WorkManager                | 2.7.1          |
| Desugaring JDK libs        | 2.1.5          |
| compileSdk / targetSdk     | 37             |
| minSdk                     | 24             |

El proyecto usa `java.time` (desugaring activado) para toda la lógica de fechas y zonas
horarias.

> `gradle.properties` incluye `android.disallowKotlinSourceSets=false`. Es necesario para que
> KSP `2.2.10-2.0.2` funcione con AGP 9.5.3 y el soporte integrado de Kotlin; Gradle muestra una
> advertencia de opción experimental. Si en el futuro se actualiza KSP puede eliminarse.

## Estructura del proyecto

```
app/src/main/java/com/example/widget/
├── CalendarApplication.kt         # Application; base de datos, repositorio, sync y WorkManager
├── MainActivity.kt                # Actividad única (singleTop) que recibe extras del widget
├── calendar/
│   └── MonthGrid.kt               # Cuadrícula mensual domingo-primero (mínimo 5 semanas)
├── data/
│   ├── AppDatabase.kt             # Room v2 con migración 1→2 (fuentes sincronizadas)
│   ├── CalendarDao.kt             # Consultas y operaciones de Room
│   ├── CalendarEvent.kt           # Entidad CalendarEvent (un día por fila, con origen)
│   ├── CalendarRepository.kt      # Importación local, CRUD, colores y refresco del widget
│   ├── CalendarSource.kt          # Entidad de calendario importado localmente
│   └── SyncEntities.kt            # CalendarSubscription, DeviceCalendar y tipos de origen
├── ics/
│   └── IcsParser.kt               # Parser .ics propio (sin dependencias externas)
├── model/
│   └── EventPalette.kt            # Paleta compartida y normalización de HEX
├── sync/
│   ├── CalendarSyncManager.kt     # Suscripciones URL, calendarios Android, observador y sync total
│   ├── DeviceCalendarReader.kt    # Lectura de CalendarContract (Calendars e Instances)
│   ├── DeviceEventMapper.kt       # Conversión pura de instancias a eventos por día
│   ├── IcsDownloader.kt           # Descarga HTTP en corrutinas
│   ├── IcsSyncMapper.kt           # Claves y color de eventos de una suscripción
│   ├── IcsUrl.kt                  # Normalización webcal:// → https://
│   ├── SyncModels.kt              # Resúmenes de sincronización y mensajes
│   ├── SyncScheduler.kt           # PeriodicWorkRequest cada 2 h con red
│   └── SyncWorker.kt              # CoroutineWorker de sincronización completa
├── ui/
│   ├── CalendarApp.kt             # Raíz Compose, permisos, OpenDocument y extras del widget
│   ├── CalendarViewModel.kt       # Estado de navegación, edición, importación y sincronización
│   ├── ImportPreviewState.kt      # Filtros, selección y colores de la vista previa (puro)
│   ├── ImportPreviewScreen.kt     # Pantalla «Seleccionar eventos a importar» con chips y checkboxes
│   ├── AgendaScreen.kt            # Pantalla principal, mes, agenda y accesos de sincronización
│   ├── CalendarsScreen.kt         # Pestaña de calendarios importados localmente
│   ├── SyncScreen.kt              # Pestaña Sincronizar (suscripciones URL y calendarios Android)
│   ├── EventEditorScreen.kt       # Editor con DatePicker/TimePicker
│   ├── components/Components.kt   # Componentes reutilizables (paleta, campos, tarjetas)
│   └── theme/                     # Color.kt, Theme.kt (oscuro fijo), Type.kt
├── util/
│   └── DateFormats.kt             # Formatos y utilidades de fecha/hora
└── widget/
    ├── CalendarWidget.kt          # Interfaz Glance del widget mensual
    ├── CalendarWidgetActions.kt   # ChangeMonthAction (flechas < >)
    ├── CalendarWidgetReceiver.kt  # Receiver y refresco por fecha/hora/zona
    ├── CalendarWidgetState.kt     # Claves de estado y extras
    ├── CalendarWidgetTheme.kt     # Colores y medidas del widget
    └── WidgetUpdater.kt           # updateAll() envolviendo Glance updateAll

app/src/main/res/
├── drawable/                      # bg_widget, bg_add_button, bg_today, bg_event_*, chevrons
├── xml/calendar_widget_info.xml   # appwidget-provider del widget
├── values/                        # colors, strings, themes
└── ...

app/src/test/java/com/example/widget/
├── calendar/MonthGridTest.kt      # 6 tests de la cuadrícula
├── ics/
│   ├── IcsParserTest.kt           # 18 tests del parser
│   └── SampleIcsTest.kt           # Importación del archivo samples/ejemplo.ics
├── sync/
│   ├── DeviceEventMapperTest.kt   # Conversión de instancias Android a filas por día
│   ├── HttpIcsDownloaderTest.kt   # Descarga HTTP, errores y límite de tamaño
│   ├── IcsSyncMapperTest.kt       # Claves y atributos de suscripciones
│   ├── IcsUrlTest.kt              # Normalización webcal:// → https://
│   └── SyncSummaryTest.kt         # Mensajes de sincronización
└── ui/
    └── ImportPreviewTest.kt       # 6 tests de filtros, selección y colores

samples/ejemplo.ics                # Archivo .ics de ejemplo con dos calendarios y categorías
```

## Compilar y probar

Requisitos: Android Studio con el SDK de Android 37 instalado y un JDK 17 o superior (el JDK
integrado de Android Studio sirve). En Windows, si `java` no está en el `PATH`:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'

# Compilar el APK de depuración
.\gradlew.bat :app:assembleDebug

# Ejecutar los tests unitarios JVM
.\gradlew.bat :app:testDebugUnitTest

# Análisis estático (0 errores; solo avisos de versiones más recientes)
.\gradlew.bat :app:lintDebug
```

El APK de depuración se genera en `app/build/outputs/apk/debug/app-debug.apk` e incluye una
firma de depuración válida para instalarlo con `adb install -r`.

## Uso

1. Instala y abre la app.
2. Pulsa **Importar .ics** (en la cabecera, en la tarjeta de bienvenida o en el botón `+` del
   widget). Puedes usar `samples/ejemplo.ics` como archivo de prueba.
3. En la pantalla **Seleccionar eventos a importar** revisa la lista, usa el buscador y los chips de
   categoría o «Desde hoy», marca los eventos que quieras y elige el color del lote o por
   categoría. Pulsa **Importar seleccionados (X)**: solo esos eventos se guardan en Room y el
   widget se actualiza.
4. En la pestaña **Calendarios** asigna un color a cada calendario local; el cambio se aplica a
   todos sus eventos y al widget al instante.
5. En la pestaña **Sincronizar**, pulsa **Añadir URL**, pega un enlace `.ics` (`https://…` o
   `webcal://…`), ponle un nombre y elige su color. La suscripción se descarga al momento y se
   actualiza sola cada 2 horas y con **Sincronizar ahora**.
6. En **Calendarios del dispositivo**, pulsa **Permitir acceso a calendarios** y acepta el
   permiso. Activa con el interruptor los calendarios que quieras ver y elige su color; los
   cambios del proveedor se reflejan automáticamente.
7. Mantén pulsada la pantalla de inicio, entra en **Widgets**, busca **Calendario mensual** y
   colócalo. Redimensiónalo libremente: el widget se adapta.
8. Toca las flechas del widget para navegar entre meses, un día o una tarjeta para abrir la app
   en esa fecha, o `+` para importar otro `.ics`.
9. Desde la app puedes crear eventos con el botón **Nuevo evento**, editar los existentes
   (manuales o importados localmente) tocándolos en la agenda y eliminarlos con confirmación.
   Los eventos sincronizados se editan en su calendario de origen.

## Formato `.ics` soportado

El parser es propio y no depende de `ical4j`. Soporta:

- Líneas plegadas (`CRLF` + espacio o tabulador), BOM y finales de línea `LF`, `CRLF` o `CR`.
- Despliegue de escapes de texto (`\\`, `\,`, `\;` y `\n`/`\N` como espacio).
- Varios `VCALENDAR` en el mismo archivo y nombre de calendario mediante `X-WR-CALNAME`; si no
  existe, se usa el nombre del archivo o «Calendario importado».
- `CATEGORIES` (varias líneas y comas escapadas) y `DESCRIPTION`, usados para los filtros y la
  búsqueda de la vista previa. Las categorías se muestran en la lista de eventos.
- Eventos con hora (`DTSTART`/`DTEND`, `DURATION`) en zona local, con `TZID`, en UTC (`Z`) o
  flotantes (se interpretan en la zona del dispositivo). La hora se muestra en la zona horaria
  del dispositivo.
- Eventos de día completo (`VALUE=DATE`): `DTEND` exclusivo, duración de un día si no hay
  `DTEND`.
- Eventos de varios días: se dividen en una fila por día; si terminan justo a medianoche no
  ocupan el día siguiente, y el último tramo de cada día se muestra hasta `23:59`.
- `RRULE` con `FREQ=DAILY|WEEKLY|MONTHLY|YEARLY`, `INTERVAL`, `COUNT`, `UNTIL`, `BYDAY`
  (incluidos ordinales como `4TH` o `-1FR`), `BYMONTHDAY` (incluidos valores negativos como
  `-1`), `BYMONTH` y `WKST`.
- `EXDATE`, `RDATE` y `RECURRENCE-ID` (las instancias modificadas reemplazan a la ocurrencia
  original del evento maestro).
- `STATUS:CANCELLED` y entradas inválidas se omiten y se contabilizan como omitidos.
- Expansión de repeticiones entre 18 meses antes y 24 meses después de la fecha actual. Los
  eventos individuales se importan siempre, aunque estén fuera de esa ventana.

### Limitaciones conocidas

- No se procesan `VTODO`, `VJOURNAL`, `VALARM`, `VFREEBUSY` ni asistentes: solo interesan
  `VEVENT` con título y horario.
- No se interpretan definiciones `VTIMEZONE` personalizadas: si un `TZID` no es reconocible
  por `java.time`, se usa la zona horaria del dispositivo.
- `RRULE`: no se aplican `BYSETPOS`, `BYYEARDAY`, `BYWEEKNO`, `BYHOUR`, `BYMINUTE` ni
  `BYSECOND`. Las repeticiones muy antiguas sin `COUNT`/`UNTIL` se expanden desde su inicio
  hasta la ventana (con un límite de seguridad de 100 000 iteraciones).
- Los eventos recurrentes de más de 400 días seguidos se recortan a 400 filas diarias.
- El archivo debe poder leerse como UTF-8; no se convierten codificaciones heredadas.
- Reimportar un `.ics` actualiza solo los eventos seleccionados con la misma `sourceKey`; los
  eventos no seleccionados, los demás calendarios y los eventos manuales se conservan.
- Las suscripciones remotas solo aceptan `https://`, `webcal://` y `webcals://`; no se descarga
  texto sin cifrar (`http://`). Si el servidor devuelve una página de error o HTML sin
  `BEGIN:VCALENDAR`, se marca error y se conservan los últimos eventos válidos.
- Los calendarios del dispositivo y las suscripciones guardan la misma ventana de fechas que el
  parser (18 meses atrás y 24 adelante). Los eventos cancelados dejan de mostrarse en la
  siguiente sincronización.
- La sincronización periódica depende de WorkManager y de las optimizaciones de batería de
  Android: el intervalo de 2 horas es una frecuencia mínima aproximada, no exacta. El
  `ContentObserver` solo está activo mientras el proceso de la app está vivo; WorkManager y
  «Sincronizar ahora» cubren el resto.
- `READ_CALENDAR` es un permiso de solo lectura: la app nunca modifica ni borra eventos del
  proveedor de Android. Si se revoca el permiso, se conserva la última copia local y las
  sincronizaciones de calendarios del dispositivo se omiten hasta volver a concederlo.
- El widget no usa `updatePeriodMillis` (`0`): se refresca al cambiar datos, fecha, hora o zona
  horaria y al terminar cada sincronización.
