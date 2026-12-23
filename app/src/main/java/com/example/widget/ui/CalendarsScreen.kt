package com.example.widget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.widget.data.CalendarEvent
import com.example.widget.data.CalendarSource
import com.example.widget.data.EventSourceType
import com.example.widget.model.EventPalette
import com.example.widget.ui.components.ColorDot
import com.example.widget.ui.components.PaletteRow
import com.example.widget.ui.theme.toComposeColor
import com.example.widget.util.DateFormats

@Composable
fun CalendarsContent(
    modifier: Modifier,
    viewModel: CalendarViewModel,
    events: List<CalendarEvent>,
    sources: List<CalendarSource>,
    onImportClick: () -> Unit,
) {
    val eventCounts = remember(events) {
        events
            .filter {
                it.sourceType == EventSourceType.LOCAL && it.calendarName.isNotBlank()
            }
            .groupBy { it.calendarName }
            .mapValues { (_, list) -> list.size }
    }
    var pendingDelete by remember { mutableStateOf<CalendarSource?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") {
            ScreenHeader(
                title = "Calendarios",
                subtitle = "Origen y color de tus eventos",
                isImporting = viewModel.isImporting,
                onImportClick = onImportClick,
            )
        }

        if (sources.isEmpty()) {
            item(key = "empty-sources") {
                NoSourcesCard(onImportClick = onImportClick)
            }
        } else {
            items(items = sources, key = { it.name }) { source ->
                CalendarSourceCard(
                    source = source,
                    eventCount = eventCounts[source.name] ?: 0,
                    onColorSelected = { palette -> viewModel.updateSourceColor(source.name, palette) },
                    onDelete = { pendingDelete = source },
                )
            }
            item(key = "note") {
                Text(
                    text = "La importación selectiva añade o actualiza solo los eventos marcados " +
                        "en la vista previa, sin duplicarlos. El resto de eventos no se modifica.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
        }
    }

    pendingDelete?.let { source ->
        val count = eventCounts[source.name] ?: 0
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Eliminar calendario") },
            text = {
                Text(
                    "Se eliminarán «${source.name}» y sus " +
                        (if (count == 1) "1 evento" else "$count eventos") +
                        ". Esta acción no se puede deshacer."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteSource(source.name)
                        pendingDelete = null
                    }
                ) {
                    Text("Eliminar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@Composable
private fun CalendarSourceCard(
    source: CalendarSource,
    eventCount: Int,
    onColorSelected: (EventPalette) -> Unit,
    onDelete: () -> Unit,
) {
    val palette = EventPalette.fromHex(source.colorHex)
    val importedAt = DateFormats.timestampDate(source.lastImportedAt)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ColorDot(palette = palette, size = 12.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = source.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append(eventCount)
                            append(if (eventCount == 1) " evento" else " eventos")
                            if (importedAt.isNotBlank()) {
                                append(" · Importado el ")
                                append(importedAt)
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Eliminar calendario ${source.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(modifier = Modifier.padding(end = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Color del calendario",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = palette.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.toComposeColor(),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                PaletteRow(
                    selected = palette,
                    onSelect = onColorSelected,
                )
            }
        }
    }
}

@Composable
private fun NoSourcesCard(
    onImportClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EventPalette.entries.forEach { palette ->
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(palette.toComposeColor()),
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Sin calendarios importados",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Importa un archivo .ics para ver aquí cada calendario y elegir el color " +
                    "de sus eventos: lavanda, naranja, amarillo, verde o rosa.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onImportClick,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Importar archivo .ics", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
