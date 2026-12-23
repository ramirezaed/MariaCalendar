package com.example.widget.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.widget.MainActivity
import com.example.widget.R
import com.example.widget.calendar.CalendarDay
import com.example.widget.calendar.MonthGrid
import com.example.widget.data.CalendarEvent
import com.example.widget.model.EventPalette
import com.example.widget.util.DateFormats
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

class CalendarWidget : GlanceAppWidget() {

    /**
     * Compone una variante por cada tamaño real notificado por el launcher. Con el modo [SizeMode.Single]
     * (por defecto) Glance expone en [LocalSize] el tamaño mínimo de redimensionado (240 dp), no el
     * tamaño real del widget, por lo que las tarjetas y el título no se adaptarían al redimensionar.
     */
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val application = context.applicationContext as com.example.widget.CalendarApplication
        val dao = application.database.calendarDao()

        val preferences: Preferences = runCatching {
            getAppWidgetState(
                context = context,
                definition = PreferencesGlanceStateDefinition,
                glanceId = id,
            )
        }.getOrDefault(androidx.datastore.preferences.core.emptyPreferences())

        val initialMonthIndex = preferences[MonthIndexKey]
            ?: DateFormats.monthIndex(YearMonth.now())
        val initialMonth = DateFormats.monthFromIndex(initialMonthIndex)
        val initialEvents = dao.getEventsBetween(
            initialMonth.atDay(1).toString(),
            initialMonth.atEndOfMonth().toString(),
        )

        provideContent {
            val monthIndex = currentState(MonthIndexKey) ?: initialMonthIndex
            val month = DateFormats.monthFromIndex(monthIndex)
            val allEvents by dao.observeAllEvents().collectAsState(initial = initialEvents)
            val monthEvents = allEvents.filter { it.date.startsWith(month.toString()) }
            val eventsByDate = monthEvents.groupBy { it.date }

            CalendarWidgetContent(
                month = month,
                eventsByDate = eventsByDate,
            )
        }
    }
}

@Composable
private fun CalendarWidgetContent(
    month: YearMonth,
    eventsByDate: Map<String, List<CalendarEvent>>,
) {
    val today = LocalDate.now()
    val grid = MonthGrid.of(month = month, today = today)
    val size = LocalSize.current

    // Altura aproximada disponible para la cuadrícula. Con ella se decide cuántas tarjetas
    // caben por celda sin que Glance recorte el contenido (cabecera 42 + días 22 + relleno 16).
    val gridHeightDp = (size.height.value - 9f - 7f - 42f - 22f).coerceAtLeast(120f)
    val rowHeightDp = gridHeightDp / grid.weeks.size
    // Cada tarjeta ocupa ~29dp (título 9sp + horario 8sp + relleno) y el número del día ~22dp.
    val maxEventsPerDay = ((rowHeightDp - 22f) / 29f).toInt().coerceIn(1, 4)
    // Con una sola tarjeta visible aún cabe debajo la etiqueta "+N" si la fila tiene ~58dp.
    val canFitOverflowWithSingleCard = rowHeightDp >= 58f
    val cellWidthDp = ((size.width.value - 16f) / 7f).coerceAtLeast(28f)
    // El título usa 9sp en negrita (~4.9dp por carácter de ancho medio).
    val maxTitleChars = ((cellWidthDp - 5f) / 4.9f).toInt().coerceIn(4, 22)
    val headerTitle = if (size.width.value >= 300f) {
        DateFormats.monthAndYear(month)
    } else {
        DateFormats.monthTitle(month)
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ImageProvider(R.drawable.bg_widget))
            .cornerRadius(26.dp)
            .padding(start = 8.dp, top = 9.dp, end = 8.dp, bottom = 7.dp)
    ) {
        CalendarHeader(title = headerTitle)

        WeekdayHeader()

        CalendarGrid(
            modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
            grid = grid,
            eventsByDate = eventsByDate,
            maxEventsPerDay = maxEventsPerDay,
            canFitOverflowWithSingleCard = canFitOverflowWithSingleCard,
            maxTitleChars = maxTitleChars,
        )
    }
}

@Composable
private fun CalendarHeader(title: String) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(42.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = GlanceModifier.defaultWeight(),
            maxLines = 1,
            style = TextStyle(
                color = ColorProvider(CalendarWidgetTheme.OnBackground),
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
        )

        HeaderIcon(
            iconRes = R.drawable.ic_chevron_left,
            description = "Mes anterior",
            action = actionRunCallback<ChangeMonthAction>(
                actionParametersOf(MonthDeltaKey to -1)
            ),
        )
        HeaderIcon(
            iconRes = R.drawable.ic_chevron_right,
            description = "Mes siguiente",
            action = actionRunCallback<ChangeMonthAction>(
                actionParametersOf(MonthDeltaKey to 1)
            ),
        )

        Spacer(GlanceModifier.width(5.dp))

        Box(
            modifier = GlanceModifier
                .width(42.dp)
                .height(30.dp)
                .background(ImageProvider(R.drawable.bg_add_button))
                .clickable(
                    actionStartActivity<MainActivity>(
                        actionParametersOf(OpenImportParameter to true)
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "+",
                style = TextStyle(
                    color = ColorProvider(CalendarWidgetTheme.OnAccent),
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                ),
            )
        }
    }
}

@Composable
private fun HeaderIcon(
    iconRes: Int,
    description: String,
    action: Action,
) {
    Box(
        modifier = GlanceModifier.size(28.dp, 32.dp).clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(iconRes),
            contentDescription = description,
            modifier = GlanceModifier.size(18.dp),
        )
    }
}

@Composable
private fun WeekdayHeader() {
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DateFormats.weekdayInitials.forEach { label ->
            Text(
                text = label,
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(
                    color = ColorProvider(CalendarWidgetTheme.Weekday),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                ),
            )
        }
    }
}

@Composable
private fun CalendarGrid(
    modifier: GlanceModifier,
    grid: MonthGrid,
    eventsByDate: Map<String, List<CalendarEvent>>,
    maxEventsPerDay: Int,
    canFitOverflowWithSingleCard: Boolean,
    maxTitleChars: Int,
) {
    Column(modifier = modifier.fillMaxHeight()) {
        grid.weeks.forEach { week ->
            Box(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                Row(modifier = GlanceModifier.fillMaxSize()) {
                    week.forEachIndexed { index, day ->
                        DayCell(
                            modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                            day = day,
                            events = eventsByDate[day.date.toString()].orEmpty(),
                            maxEventsPerDay = maxEventsPerDay,
                            canFitOverflowWithSingleCard = canFitOverflowWithSingleCard,
                            maxTitleChars = maxTitleChars,
                            showEndDivider = index < week.lastIndex,
                        )
                    }
                }
                // Línea horizontal superior de cada semana.
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(ColorProvider(CalendarWidgetTheme.GridLine))
                ) {}
            }
        }
    }
}

@Composable
private fun DayCell(
    modifier: GlanceModifier,
    day: CalendarDay,
    events: List<CalendarEvent>,
    maxEventsPerDay: Int,
    canFitOverflowWithSingleCard: Boolean,
    maxTitleChars: Int,
    showEndDivider: Boolean,
) {
    val orderedEvents = events.sortedWith(WidgetEventComparator)
    val overflow = (orderedEvents.size - maxEventsPerDay).coerceAtLeast(0)
    val showOverflow = overflow > 0 && (maxEventsPerDay > 1 || canFitOverflowWithSingleCard)
    val visibleEvents = when {
        !showOverflow -> orderedEvents.take(maxEventsPerDay)
        // Con sitio para varias tarjetas se sacrifica la última para mostrar "+N".
        maxEventsPerDay > 1 -> orderedEvents.take(maxEventsPerDay - 1)
        // En celdas bajas se conserva la primera tarjeta y "+N" se apila debajo.
        else -> orderedEvents.take(1)
    }
    val hiddenCount = orderedEvents.size - visibleEvents.size

    Box(
        modifier = modifier,
        contentAlignment = Alignment.TopEnd,
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(start = 0.5.dp, top = 2.dp, end = 0.5.dp, bottom = 1.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val dayNumberModifier = GlanceModifier
                .size(18.dp)
                .then(
                    if (day.isToday) {
                        GlanceModifier.background(ImageProvider(R.drawable.bg_today))
                    } else {
                        GlanceModifier
                    }
                )
                .clickable(
                    actionStartActivity<MainActivity>(
                        actionParametersOf(FocusDateParameter to day.date.toString())
                    )
                )

            Box(
                modifier = dayNumberModifier,
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = day.date.dayOfMonth.toString(),
                    style = TextStyle(
                        color = ColorProvider(
                            when {
                                day.isToday -> CalendarWidgetTheme.OnAccent
                                day.inCurrentMonth -> CalendarWidgetTheme.OnBackground
                                else -> CalendarWidgetTheme.OutsideMonth
                            }
                        ),
                        fontSize = if (day.isToday) 9.sp else 10.sp,
                        fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                    ),
                )
            }

            if (orderedEvents.isNotEmpty()) {
                Spacer(GlanceModifier.height(1.dp))
                Column(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    visibleEvents.forEach { event ->
                        EventCard(
                            event = event,
                            maxTitleChars = maxTitleChars,
                        )
                        Spacer(GlanceModifier.height(2.dp))
                    }
                    if (showOverflow) {
                        Text(
                            text = "+$hiddenCount",
                            modifier = GlanceModifier.clickable(
                                actionStartActivity<MainActivity>(
                                    actionParametersOf(FocusDateParameter to day.date.toString())
                                )
                            ),
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(CalendarWidgetTheme.Overflow),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                            ),
                        )
                    }
                }
            }
        }

        if (showEndDivider) {
            Box(
                modifier = GlanceModifier
                    .width(0.5.dp)
                    .fillMaxHeight()
                    .background(ColorProvider(CalendarWidgetTheme.GridLine))
            ) {}
        }
    }
}

@Composable
private fun EventCard(
    event: CalendarEvent,
    maxTitleChars: Int,
) {
    val palette = EventPalette.fromHex(event.colorHex)
    val timeText = if (event.allDay) {
        "Todo el día"
    } else {
        "${event.startTime}-${event.endTime}"
    }

    Column(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(ImageProvider(palette.cardBackgroundRes()))
            .padding(horizontal = 1.5.dp, vertical = 1.dp)
            .clickable(
                actionStartActivity<MainActivity>(
                    actionParametersOf(FocusDateParameter to event.date)
                )
            ),
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            text = truncateTitle(event.title, maxTitleChars),
            maxLines = 1,
            style = TextStyle(
                color = ColorProvider(CalendarWidgetTheme.EventText),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Start,
            ),
        )
        Text(
            text = timeText,
            maxLines = 1,
            style = TextStyle(
                color = ColorProvider(CalendarWidgetTheme.EventText.copy(alpha = 0.82f)),
                fontSize = 8.sp,
                fontWeight = FontWeight.Medium,
                // Roboto Condensed es ~12 % más estrecha: el rango completo cabe en la celda.
                fontFamily = CondensedFont,
                textAlign = TextAlign.Start,
            ),
        )
    }
}

private val CondensedFont = FontFamily("sans-serif-condensed")

private fun truncateTitle(title: String, maxChars: Int): String {
    val clean = title.replace('\n', ' ').trim()
    if (clean.length <= maxChars) return clean
    return clean.take((maxChars - 1).coerceAtLeast(1)).trimEnd() + "…"
}

private fun EventPalette.cardBackgroundRes(): Int = when (this) {
    EventPalette.LAVENDER -> R.drawable.bg_event_lavender
    EventPalette.ORANGE -> R.drawable.bg_event_orange
    EventPalette.YELLOW -> R.drawable.bg_event_yellow
    EventPalette.GREEN -> R.drawable.bg_event_green
    EventPalette.PINK -> R.drawable.bg_event_pink
}

private val WidgetEventComparator: Comparator<CalendarEvent> =
    compareBy<CalendarEvent>(
        { if (it.allDay) 0 else 1 },
        { EventPalette.sortIndex(it.colorHex) },
        { it.startTime },
        { it.title.lowercase(Locale.ROOT) },
    )
