package com.example.widget.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.widget.data.CalendarEvent
import com.example.widget.data.CalendarSubscription
import com.example.widget.data.DeviceCalendar
import com.example.widget.data.EventSourceType
import com.example.widget.model.EventPalette
import com.example.widget.ui.components.ColorDot
import com.example.widget.ui.components.PaletteRow
import com.example.widget.ui.theme.toComposeColor
import com.example.widget.util.DateFormats

/**
 * Pestaña «Sincronizar»: botón de sincronización manual, suscripciones `.ics` por URL y
 * calendarios detectados en el dispositivo Android.
 */
@Composable
fun SyncContent(
    modifier: Modifier,
    viewModel: CalendarViewModel,
    events: List<CalendarEvent>,
    subscriptions: List<CalendarSubscription>,
    deviceCalendars: List<DeviceCalendar>,
    onRequestCalendarPermission: () -> Unit,
) {
    val subscriptionCounts = remember(events) {
        events
            .filter { it.sourceType == EventSourceType.URL && it.sourceId.isNotBlank() }
            .groupingBy { it.sourceId }
            .eachCount()
    }
    val deviceCounts = remember(events) {
        events
            .filter { it.sourceType == EventSourceType.DEVICE && it.sourceId.isNotBlank() }
            .groupingBy { it.sourceId }
            .eachCount()
    }
    var pendingDelete by remember { mutableStateOf<CalendarSubscription?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Sincronizar",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Suscripciones .ics y calendarios de tu dispositivo",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(key = "sync-card") {
            SyncNowCard(
                isSyncing = viewModel.isSyncing,
                hasCalendarPermission = viewModel.hasCalendarPermission,
                subscriptionCount = subscriptions.size,
                enabledDeviceCount = deviceCalendars.count { it.enabled },
                onSyncNow = viewModel::syncNow,
            )
        }

        item(key = "subscriptions-header") {
            SyncSectionHeader(
                title = "Suscripciones por URL",
                actionLabel = "Añadir URL",
                onAction = viewModel::openAddSubscriptionDialog,
            )
        }

        if (subscriptions.isEmpty()) {
            item(key = "subscriptions-empty") {
                InfoCard(
                    text = "Pega el enlace de un calendario (.ics). Puedes usar https:// o " +
                        "webcal://: se descargará automáticamente y se actualizará cada 2 horas.",
                )
            }
        } else {
            items(items = subscriptions, key = { it.id }) { subscription ->
                SubscriptionCard(
                    subscription = subscription,
                    eventCount = subscriptionCounts[subscription.id] ?: 0,
                    isBusy = subscription.id in viewModel.busySubscriptionIds,
                    onSync = { viewModel.syncSubscription(subscription.id) },
                    onDelete = { pendingDelete = subscription },
                    onColorSelected = { palette ->
                        viewModel.updateSubscriptionColor(subscription.id, palette)
                    },
                )
            }
        }

        item(key = "device-header") {
            SyncSectionHeader(
                title = "Calendarios del dispositivo",
                actionLabel = when {
                    !viewModel.hasCalendarPermission -> null
                    viewModel.isDetectingCalendars -> "Detectando…"
                    else -> "Volver a detectar"
                },
                actionEnabled = !viewModel.isDetectingCalendars,
                onAction = viewModel::refreshDeviceCalendars,
            )
        }

        when {
            !viewModel.hasCalendarPermission -> {
                item(key = "device-permission") {
                    PermissionCard(onRequestPermission = onRequestCalendarPermission)
                }
            }

            deviceCalendars.isEmpty() -> {
                item(key = "device-empty") {
                    InfoCard(
                        text = if (viewModel.isDetectingCalendars) {
                            "Buscando calendarios en el dispositivo…"
                        } else {
                            "No se encontraron calendarios en el dispositivo. Añade una cuenta " +
                                "de Google en Ajustes o pulsa «Volver a detectar»."
                        },
                    )
                }
            }

            else -> {
                items(items = deviceCalendars, key = { it.id }) { calendar ->
                    DeviceCalendarCard(
                        calendar = calendar,
                        eventCount = deviceCounts[calendar.id] ?: 0,
                        isBusy = calendar.id in viewModel.busyDeviceCalendarIds,
                        onToggle = { checked ->
                            viewModel.setDeviceCalendarEnabled(calendar, checked)
                        },
                        onColorSelected = { palette ->
                            viewModel.updateDeviceCalendarColor(calendar.id, palette)
                        },
                    )
                }
            }
        }

        item(key = "sync-note") {
            Text(
                text = "Los eventos sincronizados se muestran con el color de su fuente y se " +
                    "reemplazan en cada actualización para evitar duplicados. Se editan en su " +
                    "calendario original.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
    }

    if (viewModel.isAddSubscriptionDialogVisible) {
        AddSubscriptionDialog(
            isSaving = viewModel.isSavingSubscription,
            error = viewModel.subscriptionFormError,
            initialPalette = EventPalette.entries[
                subscriptions.size % EventPalette.entries.size
            ],
            onClearError = viewModel::clearSubscriptionFormError,
            onDismiss = viewModel::closeAddSubscriptionDialog,
            onSubmit = viewModel::addSubscription,
        )
    }

    pendingDelete?.let { subscription ->
        val count = subscriptionCounts[subscription.id] ?: 0
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Eliminar suscripción") },
            text = {
                Text(
                    "Se eliminarán «${subscription.name}» y sus $count " +
                        (if (count == 1) "evento" else "eventos") +
                        ". La suscripción dejará de actualizarse. Esta acción no se puede deshacer."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteSubscription(subscription.id)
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
private fun SyncNowCard(
    isSyncing: Boolean,
    hasCalendarPermission: Boolean,
    subscriptionCount: Int,
    enabledDeviceCount: Int,
    onSyncNow: () -> Unit,
) {
    val sources = buildList {
        if (subscriptionCount > 0) {
            add("$subscriptionCount ${if (subscriptionCount == 1) "suscripción" else "suscripciones"}")
        }
        if (enabledDeviceCount > 0) {
            add(
                "$enabledDeviceCount " +
                    (if (enabledDeviceCount == 1) "calendario activado" else "calendarios activados")
            )
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Mantén tus eventos al día",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Se descargan las suscripciones, se releen los calendarios activados y se " +
                    "refresca el widget. También se sincroniza automáticamente cada 2 horas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (sources.isEmpty()) {
                    "Aún no hay fuentes configuradas."
                } else {
                    sources.joinToString(" · ")
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            if (enabledDeviceCount > 0 && !hasCalendarPermission) {
                Text(
                    text = "Concede el permiso de Calendarios para actualizar los calendarios " +
                        "del dispositivo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Button(
                onClick = onSyncNow,
                enabled = !isSyncing,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(vertical = 13.dp),
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Sincronizando…", fontWeight = FontWeight.SemiBold)
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sincronizar ahora", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun SyncSectionHeader(
    title: String,
    actionLabel: String?,
    onAction: () -> Unit,
    actionEnabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null) {
            TextButton(onClick = onAction, enabled = actionEnabled) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun InfoCard(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
        )
    }
}

@Composable
private fun PermissionCard(onRequestPermission: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Conecta con tus calendarios de Android",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Permite la lectura de calendarios para detectar tu cuenta de Google, " +
                    "feriados y calendarios suscritos. Tú decides cuáles aparecen en el widget " +
                    "y con qué color.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onRequestPermission,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
            ) {
                Text("Permitir acceso a calendarios", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SubscriptionCard(
    subscription: CalendarSubscription,
    eventCount: Int,
    isBusy: Boolean,
    onSync: () -> Unit,
    onDelete: () -> Unit,
    onColorSelected: (EventPalette) -> Unit,
) {
    val palette = EventPalette.fromHex(subscription.colorHex)
    val syncedAt = DateFormats.timestampDateTime(subscription.lastSyncedAt)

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
            Row(verticalAlignment = Alignment.Top) {
                ColorDot(
                    palette = palette,
                    size = 12.dp,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = subscription.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subscription.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append(eventCountText(eventCount))
                            append(" · ")
                            append(
                                if (syncedAt.isNotBlank()) {
                                    "Actualizado $syncedAt"
                                } else {
                                    "Sin sincronizar"
                                }
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subscription.lastError.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "Error: ${subscription.lastError}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = onSync, enabled = !isBusy) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Actualizar ${subscription.name}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Eliminar suscripción ${subscription.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            ColorSelector(
                palette = palette,
                onColorSelected = onColorSelected,
            )
        }
    }
}

@Composable
private fun DeviceCalendarCard(
    calendar: DeviceCalendar,
    eventCount: Int,
    isBusy: Boolean,
    onToggle: (Boolean) -> Unit,
    onColorSelected: (EventPalette) -> Unit,
) {
    val palette = EventPalette.fromHex(calendar.colorHex)
    val account = calendar.accountName
        .ifBlank { calendar.ownerAccount }
        .ifBlank { "Sin cuenta" }
    val syncedAt = DateFormats.timestampDateTime(calendar.lastSyncedAt)
    val hasError = calendar.enabled && calendar.lastError.isNotBlank()
    val status = when {
        !calendar.enabled -> "Oculto en la app y el widget"
        hasError -> "Error: ${calendar.lastError}"
        else -> buildString {
            append(eventCountText(eventCount))
            append(" · ")
            append(
                if (syncedAt.isNotBlank()) {
                    "Actualizado $syncedAt"
                } else {
                    "Pendiente de sincronizar"
                }
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                ColorDot(
                    palette = palette,
                    size = 12.dp,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = calendar.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = account,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(top = 10.dp, end = 6.dp)
                            .size(20.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Switch(
                    checked = calendar.enabled,
                    onCheckedChange = onToggle,
                    enabled = !isBusy,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            ColorSelector(
                palette = palette,
                onColorSelected = onColorSelected,
            )
        }
    }
}

@Composable
private fun ColorSelector(
    palette: EventPalette,
    onColorSelected: (EventPalette) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Color",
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
    Spacer(modifier = Modifier.height(8.dp))
    PaletteRow(
        selected = palette,
        onSelect = onColorSelected,
        modifier = Modifier.padding(end = 8.dp),
        swatchSize = 36.dp,
    )
}

@Composable
private fun AddSubscriptionDialog(
    isSaving: Boolean,
    error: String?,
    initialPalette: EventPalette,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (name: String, url: String, palette: EventPalette) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var palette by remember { mutableStateOf(initialPalette) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Nueva suscripción") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Pega el enlace del calendario compartido (.ics). Si empieza por " +
                        "webcal:// se convertirá automáticamente a https://.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { value ->
                        name = value.replace('\n', ' ').take(60)
                        onClearError()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Nombre") },
                    placeholder = { Text("Ej. UNIR") },
                    singleLine = true,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { value ->
                        url = value.replace('\n', ' ').replace(" ", "").take(2048)
                        onClearError()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Enlace .ics") },
                    placeholder = { Text("https://… o webcal://…") },
                    singleLine = true,
                    enabled = !isSaving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    shape = RoundedCornerShape(14.dp),
                )
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Color",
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
                    Spacer(modifier = Modifier.height(8.dp))
                    PaletteRow(
                        selected = palette,
                        onSelect = { selected ->
                            palette = selected
                            onClearError()
                        },
                        swatchSize = 32.dp,
                    )
                }
                if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(name, url, palette) },
                enabled = !isSaving,
                shape = RoundedCornerShape(12.dp),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Descargando…")
                } else {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Añadir y sincronizar")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("Cancelar")
            }
        },
    )
}

private fun eventCountText(count: Int): String =
    "$count ${if (count == 1) "evento" else "eventos"}"
