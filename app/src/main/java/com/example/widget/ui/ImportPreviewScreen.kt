package com.example.widget.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.widget.ics.ParsedEvent
import com.example.widget.model.EventPalette
import com.example.widget.ui.components.ColorDot
import com.example.widget.ui.components.PaletteRow
import com.example.widget.ui.components.SectionLabel
import com.example.widget.ui.theme.toComposeColor
import com.example.widget.util.DateFormats
import java.time.LocalDate

/**
 * Vista previa de importación: permite buscar, filtrar por categoría o por fecha, marcar eventos
 * y elegir el color antes de escribir en Room. No guarda nada por sí sola.
 */
@Composable
fun ImportPreviewScreen(
    preview: ImportPreviewState,
    isImporting: Boolean,
    snackbarHostState: SnackbarHostState,
    onClose: () -> Unit,
    onUpdate: ((ImportPreviewState) -> ImportPreviewState) -> Unit,
    onToggleEvent: (String) -> Unit,
    onToggleAllVisible: () -> Unit,
    onConfirm: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    val visibleEvents = remember(preview, today) { preview.visibleEvents(today) }
    val allVisibleSelected = remember(preview, visibleEvents) {
        visibleEvents.isNotEmpty() && visibleEvents.all { it.sourceKey in preview.selectedKeys }
    }
    var showCategoryColors by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Seleccionar eventos a importar",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Revisa, filtra y elige qué importar",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp),
                ) {
                    Button(
                        onClick = onConfirm,
                        enabled = preview.selectedKeys.isNotEmpty() && !isImporting,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(vertical = 14.dp),
                    ) {
                        if (isImporting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = LocalContentColor.current,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Importando…")
                        } else {
                            Text("Importar seleccionados (${preview.selectedKeys.size})")
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (preview.selectedKeys.isEmpty()) {
                            "Marca al menos un evento para continuar."
                        } else {
                            "${preview.selectedKeys.size} de ${preview.parsed.events.size} eventos seleccionados."
                        },
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .imePadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "selection-summary") {
                SelectionSummary(
                    selectedCount = preview.selectedKeys.size,
                    totalCount = preview.parsed.events.size,
                    visibleCount = visibleEvents.size,
                    allVisibleSelected = allVisibleSelected,
                    enabled = visibleEvents.isNotEmpty() && !isImporting,
                    onToggleAllVisible = onToggleAllVisible,
                )
            }

            item(key = "search") {
                OutlinedTextField(
                    value = preview.searchQuery,
                    onValueChange = { value -> onUpdate { it.copy(searchQuery = value) } },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Buscar") },
                    placeholder = { Text("Título, descripción o categoría") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    leadingIcon = {
                        Icon(imageVector = Icons.Filled.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (preview.searchQuery.isNotBlank()) {
                            IconButton(
                                onClick = { onUpdate { it.copy(searchQuery = "") } }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Clear,
                                    contentDescription = "Borrar búsqueda",
                                )
                            }
                        }
                    },
                )
            }

            item(key = "filters") {
                FilterChips(
                    preview = preview,
                    onUpdate = onUpdate,
                )
            }

            item(key = "colors") {
                ColorAssignmentCard(
                    preview = preview,
                    onUpdate = onUpdate,
                    onOpenCategoryColors = { showCategoryColors = true },
                )
            }

            item(key = "list-header") {
                Text(
                    text = buildString {
                        append(visibleEvents.size)
                        append(if (visibleEvents.size == 1) " evento visible" else " eventos visibles")
                        if (preview.categories.isEmpty()) {
                            append(" · sin CATEGORIES en el archivo")
                        }
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                )
            }

            if (visibleEvents.isEmpty()) {
                item(key = "empty-filter") {
                    EmptyFilterCard(
                        onClearFilters = {
                            onUpdate {
                                it.copy(searchQuery = "", category = null, onlyFuture = false)
                            }
                        },
                    )
                }
            } else {
                items(items = visibleEvents, key = { it.sourceKey }) { event ->
                    ImportEventRow(
                        preview = preview,
                        event = event,
                        selected = event.sourceKey in preview.selectedKeys,
                        onToggle = { onToggleEvent(event.sourceKey) },
                    )
                }
            }
        }
    }

    if (showCategoryColors) {
        CategoryColorDialog(
            preview = preview,
            onDismiss = { showCategoryColors = false },
            onUpdate = onUpdate,
        )
    }
}

@Composable
private fun SelectionSummary(
    selectedCount: Int,
    totalCount: Int,
    visibleCount: Int,
    allVisibleSelected: Boolean,
    enabled: Boolean,
    onToggleAllVisible: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = allVisibleSelected,
                    enabled = enabled,
                    role = Role.Checkbox,
                    onValueChange = { onToggleAllVisible() },
                )
                .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = allVisibleSelected,
                onCheckedChange = null,
                enabled = enabled,
            )
            Column(modifier = Modifier.padding(start = 4.dp)) {
                Text(
                    text = if (allVisibleSelected) {
                        "Deseleccionar todos"
                    } else {
                        "Seleccionar todos"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    },
                )
                Text(
                    text = "$selectedCount de $totalCount seleccionados · solo los $visibleCount visibles",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FilterChips(
    preview: ImportPreviewState,
    onUpdate: ((ImportPreviewState) -> ImportPreviewState) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "all") {
            FilterChip(
                selected = preview.category == null,
                onClick = { onUpdate { it.copy(category = null) } },
                label = { Text("Todos") },
            )
        }
        items(items = preview.categories, key = { it }) { category ->
            FilterChip(
                selected = preview.category == category,
                onClick = { onUpdate { it.copy(category = category) } },
                label = { Text(category) },
            )
        }
        item(key = "future") {
            FilterChip(
                selected = preview.onlyFuture,
                onClick = { onUpdate { it.copy(onlyFuture = !it.onlyFuture) } },
                label = { Text("Desde hoy") },
            )
        }
    }
}

@Composable
private fun ColorAssignmentCard(
    preview: ImportPreviewState,
    onUpdate: ((ImportPreviewState) -> ImportPreviewState) -> Unit,
    onOpenCategoryColors: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Color", modifier = Modifier.weight(1f))
                Text(
                    text = preview.batchPalette?.displayName ?: "Por calendario",
                    style = MaterialTheme.typography.labelLarge,
                    color = preview.batchPalette?.toComposeColor()
                        ?: MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            PaletteRow(
                selected = preview.batchPalette,
                onSelect = { palette -> onUpdate { it.copy(batchPalette = palette) } },
                swatchSize = 36.dp,
            )

            Text(
                text = if (preview.batchPalette == null) {
                    "Cada calendario conserva su color. Toca uno para aplicar el mismo a todo el lote."
                } else {
                    "Se aplicará ${preview.batchPalette.displayName.lowercase()} a los eventos " +
                        "sin color de categoría."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (preview.batchPalette != null) {
                TextButton(
                    onClick = { onUpdate { it.copy(batchPalette = null) } },
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                ) {
                    Text("Volver a color por calendario")
                }
            }

            if (preview.batchPalette == null && preview.calendarPalettes.size > 1) {
                Text(
                    text = preview.calendarPalettes.entries.joinToString(" · ") {
                        "${it.key}: ${it.value.displayName}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (preview.categories.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val ownColorCount = preview.categoryPalettes.size
                    Text(
                        text = when (ownColorCount) {
                            0 -> "Puedes dar un color distinto a cada categoría."
                            1 -> "1 categoría con color propio."
                            else -> "$ownColorCount categorías con color propio."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onOpenCategoryColors) {
                        Text("Color por categoría")
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportEventRow(
    preview: ImportPreviewState,
    event: ParsedEvent,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    val palette = preview.colorFor(event)
    val categories = preview.effectiveCategories(event)
    val dateLabel = DateFormats.parseDateOrNull(event.date)
        ?.let(DateFormats::shortDateWithWeekday)
        ?: event.date

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = selected,
                    role = Role.Checkbox,
                    onValueChange = { onToggle() },
                )
                .padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = selected, onCheckedChange = null)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 4.dp),
            ) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "$dateLabel · " +
                        DateFormats.timeRange(event.allDay, event.startTime, event.endTime),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.toComposeColor(),
                    maxLines = 1,
                )
                if (categories.isNotEmpty() || event.calendarName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColorDot(palette = palette, size = 7.dp)
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = (categories.ifEmpty { listOf(event.calendarName) })
                                .joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyFilterCard(
    onClearFilters: () -> Unit,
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
                text = "No hay eventos con estos filtros",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Prueba con otra búsqueda, otra categoría o quita el filtro «Desde hoy».",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            TextButton(onClick = onClearFilters) {
                Text("Limpiar filtros")
            }
        }
    }
}

@Composable
private fun CategoryColorDialog(
    preview: ImportPreviewState,
    onDismiss: () -> Unit,
    onUpdate: ((ImportPreviewState) -> ImportPreviewState) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Color por categoría") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "El color de categoría tiene prioridad sobre el color del lote y solo " +
                        "se aplica a los eventos seleccionados.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                preview.categories.forEach { category ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = category,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            if (preview.categoryPalettes[category] != null) {
                                TextButton(
                                    onClick = {
                                        onUpdate {
                                            it.copy(
                                                categoryPalettes = it.categoryPalettes - category,
                                            )
                                        }
                                    }
                                ) {
                                    Text("Quitar")
                                }
                            }
                        }
                        PaletteRow(
                            selected = preview.categoryPalettes[category],
                            onSelect = { palette ->
                                onUpdate {
                                    it.copy(
                                        categoryPalettes = it.categoryPalettes +
                                            (category to palette),
                                    )
                                }
                            },
                            swatchSize = 30.dp,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Listo")
            }
        },
    )
}
