package com.example.widget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.widget.calendar.CalendarDay
import com.example.widget.calendar.MonthGrid
import com.example.widget.data.CalendarEvent
import com.example.widget.data.CalendarSource
import com.example.widget.data.CalendarSubscription
import com.example.widget.data.DeviceCalendar
import com.example.widget.data.EventSourceType
import com.example.widget.model.EventPalette
import com.example.widget.ui.components.ClickableCard
import com.example.widget.ui.components.PaletteDotsIcon
import com.example.widget.ui.components.StepRow
import com.example.widget.ui.theme.toComposeColor
import com.example.widget.util.DateFormats
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

@Composable
fun MainScreen(
    viewModel: CalendarViewModel,
    events: List<CalendarEvent>,
    sources: List<CalendarSource>,
    subscriptions: List<CalendarSubscription>,
    deviceCalendars: List<DeviceCalendar>,
    snackbarHostState: SnackbarHostState,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onImportClick: () -> Unit,
    onRequestCalendarPermission: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
            ) {
                val itemColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                NavigationBarItem(
                    selected = selectedTab == TAB_AGENDA,
                    onClick = { onSelectTab(TAB_AGENDA) },
                    icon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
                    label = { Text("Agenda") },
                    colors = itemColors,
                )
                NavigationBarItem(
                    selected = selectedTab == TAB_CALENDARS,
                    onClick = { onSelectTab(TAB_CALENDARS) },
                    icon = { PaletteDotsIcon() },
                    label = { Text("Calendarios") },
                    colors = itemColors,
                )
                NavigationBarItem(
                    selected = selectedTab == TAB_SYNC,
                    onClick = { onSelectTab(TAB_SYNC) },
                    icon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                    label = { Text("Sincronizar") },
                    colors = itemColors,
                )
            }
        },
        floatingActionButton = {
            if (selectedTab == TAB_AGENDA) {
                ExtendedFloatingActionButton(
                    onClick = { viewModel.openNewEvent() },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Nuevo evento") },
                )
            }
        },
    ) { innerPadding ->
        when (selectedTab) {
            TAB_CALENDARS -> CalendarsContent(
                modifier = Modifier.padding(innerPadding),
                viewModel = viewModel,
                events = events,
                sources = sources,
                onImportClick = onImportClick,
            )

            TAB_SYNC -> SyncContent(
                modifier = Modifier.padding(innerPadding),
                viewModel = viewModel,
                events = events,
                subscriptions = subscriptions,
                deviceCalendars = deviceCalendars,
                onRequestCalendarPermission = onRequestCalendarPermission,
            )

            else -> AgendaContent(
                modifier = Modifier.padding(innerPadding),
                viewModel = viewModel,
                events = events,
                onImportClick = onImportClick,
            )
        }
    }
}

internal const val TAB_AGENDA = 0
internal const val TAB_CALENDARS = 1
internal const val TAB_SYNC = 2

/** Cabecera común de ambas pestañas con el botón de importación. */
@Composable
internal fun ScreenHeader(
    title: String,
    subtitle: String,
    isImporting: Boolean,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        FilledTonalButton(
            onClick = onImportClick,
            enabled = !isImporting,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        ) {
            if (isImporting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = LocalContentColor.current,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Importando…")
            } else {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Importar .ics")
            }
        }
    }
}

@Composable
private fun AgendaContent(
    modifier: Modifier,
    viewModel: CalendarViewModel,
    events: List<CalendarEvent>,
    onImportClick: () -> Unit,
) {
    val today = LocalDate.now()
    val month = viewModel.month
    val selectedDate = viewModel.selectedDate
    val grid = remember(month, today) { MonthGrid.of(month = month, today = today) }
    val eventsByDate = remember(events) { events.groupBy { it.date } }
    val selectedEvents = remember(events, selectedDate) {
        events
            .filter { it.date == selectedDate.toString() }
            .sortedWith(
                compareBy<CalendarEvent>(
                    { !it.allDay },
                    { it.startTime },
                    { it.title.lowercase(Locale.ROOT) },
                )
            )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") {
            ScreenHeader(
                title = "Calendario",
                subtitle = DateFormats.monthAndYear(month),
                isImporting = viewModel.isImporting,
                onImportClick = onImportClick,
            )
        }

        item(key = "month-card") {
            MonthCard(
                month = month,
                grid = grid,
                selectedDate = selectedDate,
                eventsByDate = eventsByDate,
                onPrevious = viewModel::previousMonth,
                onNext = viewModel::nextMonth,
                onSelectDate = viewModel::selectDate,
            )
        }

        item(key = "sync-shortcut") {
            SyncShortcutCard(
                isSyncing = viewModel.isSyncing,
                onSyncNow = viewModel::syncNow,
            )
        }

        if (events.isEmpty()) {
            item(key = "onboarding") {
                OnboardingCard(
                    onImportClick = onImportClick,
                    onAddEvent = { viewModel.openNewEvent(selectedDate) },
                )
            }
        } else {
            item(key = "selected-day-header") {
                SelectedDayHeader(
                    selectedDate = selectedDate,
                    today = today,
                    eventCount = selectedEvents.size,
                    onToday = viewModel::goToToday,
                )
            }

            if (selectedEvents.isEmpty()) {
                item(key = "empty-day") {
                    EmptyDayCard(onAddEvent = { viewModel.openNewEvent(selectedDate) })
                }
            } else {
                items(items = selectedEvents, key = { it.id }) { event ->
                    EventCard(event = event, onClick = { viewModel.openEvent(event) })
                }
            }
        }
    }
}

@Composable
private fun MonthCard(
    month: YearMonth,
    grid: MonthGrid,
    selectedDate: LocalDate,
    eventsByDate: Map<String, List<CalendarEvent>>,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPrevious) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Mes anterior",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = DateFormats.monthTitle(month),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = month.year.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Mes siguiente",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
                DateFormats.weekdayLabels.forEach { label ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            letterSpacing = 0.6.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            grid.weeks.forEach { week ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                ) {
                    week.forEach { day ->
                        DayCell(
                            modifier = Modifier.weight(1f),
                            day = day,
                            isSelected = day.date == selectedDate,
                            events = eventsByDate[day.date.toString()].orEmpty(),
                            onClick = { onSelectDate(day.date) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    modifier: Modifier,
    day: CalendarDay,
    isSelected: Boolean,
    events: List<CalendarEvent>,
    onClick: () -> Unit,
) {
    val isToday = day.isToday
    val circleColor = when {
        isToday -> MaterialTheme.colorScheme.primary
        isSelected -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> Color.Transparent
    }
    val textColor = when {
        isToday -> MaterialTheme.colorScheme.onPrimary
        day.inCurrentMonth -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    }

    Column(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(top = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(circleColor)
                .then(
                    if (isSelected && !isToday) {
                        Modifier.border(1.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = day.date.dayOfMonth.toString(),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = textColor,
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Row(
            modifier = Modifier.height(6.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val dots = events
                .map { EventPalette.fromHex(it.colorHex) }
                .distinct()
                .take(3)
            dots.forEach { palette ->
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(palette.toComposeColor().copy(alpha = if (day.inCurrentMonth) 1f else 0.55f)),
                )
            }
        }
    }
}

@Composable
private fun SelectedDayHeader(
    selectedDate: LocalDate,
    today: LocalDate,
    eventCount: Int,
    onToday: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = DateFormats.fullDate(selectedDate),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = when (eventCount) {
                    0 -> "Sin eventos"
                    1 -> "1 evento"
                    else -> "$eventCount eventos"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (selectedDate != today) {
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(onClick = onToday) {
                Text("Hoy")
            }
        }
    }
}

@Composable
private fun EventCard(
    event: CalendarEvent,
    onClick: () -> Unit,
) {
    val palette = EventPalette.fromHex(event.colorHex)
    val accent = palette.toComposeColor()
    val editable = !EventSourceType.isSynced(event.sourceType)

    ClickableCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(accent),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = DateFormats.timeRange(event.allDay, event.startTime, event.endTime),
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    maxLines = 1,
                )
                if (event.calendarName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = event.calendarName.uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (editable) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "Editar evento",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .padding(end = 14.dp)
                        .size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun SyncShortcutCard(
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Sincronización automática",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isSyncing) "Actualizando fuentes…" else "Cada 2 horas",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            FilledTonalButton(
                onClick = onSyncNow,
                enabled = !isSyncing,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current,
                    )
                } else {
                    Text("Sincronizar ahora", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun EmptyDayCard(
    onAddEvent: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Día libre",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "No hay eventos programados para este día.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onAddEvent) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Añadir evento")
            }
        }
    }
}

@Composable
private fun OnboardingCard(
    onImportClick: () -> Unit,
    onAddEvent: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Tu calendario, también en la pantalla de inicio",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Importa un archivo .ics exportado de Google Calendar o de cualquier app " +
                    "compatible. Los eventos aparecerán en el widget mensual con su título y horario.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StepRow(1, "Importa tu archivo .ics.")
                StepRow(2, "Asigna un color a cada calendario: lavanda, naranja, amarillo, verde o rosa.")
                StepRow(3, "Añade el widget «Calendario mensual» a tu pantalla de inicio.")
            }
            Spacer(modifier = Modifier.height(2.dp))
            Button(
                onClick = onImportClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Importar archivo .ics")
            }
            TextButton(
                onClick = onAddEvent,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("O crea un evento manualmente")
            }
        }
    }
}
