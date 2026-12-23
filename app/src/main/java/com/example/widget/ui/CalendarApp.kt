package com.example.widget.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.widget.util.DateFormats

/** Petición recibida desde el widget: importar un .ics o enfocar un día concreto. */
data class WidgetRequest(
    val openImport: Boolean = false,
    val focusDate: String? = null,
) {
    val isEmpty: Boolean get() = !openImport && focusDate == null
}

@Composable
fun CalendarApp(
    viewModel: CalendarViewModel,
    request: WidgetRequest,
    onRequestHandled: () -> Unit,
) {
    val events by viewModel.events.collectAsStateWithLifecycle()
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val deviceCalendars by viewModel.deviceCalendars.collectAsStateWithLifecycle()
    val draft = viewModel.draft
    val importPreview = viewModel.importPreview
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by rememberSaveable { mutableIntStateOf(TAB_AGENDA) }

    // Al volver a la app se refresca el permiso de Calendarios y la lista de calendarios.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAppResumed()
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.onCalendarPermissionResult(granted)
    }
    val requestCalendarPermission: () -> Unit = {
        calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    // OpenDocument devuelve una Uri temporal que se lee de inmediato con ContentResolver.
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.openImportPreview(uri)
    }
    val launchImport: () -> Unit = {
        importLauncher.launch(
            arrayOf(
                "text/calendar",
                "text/plain",
                "application/octet-stream",
                "*/*",
            )
        )
    }

    LaunchedEffect(request) {
        if (request.isEmpty) return@LaunchedEffect
        if (request.openImport) {
            viewModel.closeDraft()
            selectedTab = TAB_AGENDA
            launchImport()
            onRequestHandled()
        } else {
            request.focusDate
                ?.let(DateFormats::parseDateOrNull)
                ?.let { date ->
                    viewModel.closeDraft()
                    viewModel.focusDate(date)
                    selectedTab = TAB_AGENDA
                }
            onRequestHandled()
        }
    }

    BackHandler(enabled = importPreview != null || draft != null) {
        if (importPreview != null) {
            viewModel.closeImportPreview()
        } else {
            viewModel.closeDraft()
        }
    }

    if (importPreview != null) {
        ImportPreviewScreen(
            preview = importPreview,
            isImporting = viewModel.isImporting,
            snackbarHostState = snackbarHostState,
            onClose = viewModel::closeImportPreview,
            onUpdate = viewModel::updateImportPreview,
            onToggleEvent = viewModel::toggleImportEvent,
            onToggleAllVisible = viewModel::toggleAllVisibleImportEvents,
            onConfirm = viewModel::confirmImport,
        )
    } else if (draft != null) {
        EventEditorScreen(
            draft = draft,
            isSaving = viewModel.isSaving,
            snackbarHostState = snackbarHostState,
            onClose = viewModel::closeDraft,
            onUpdate = viewModel::updateDraft,
            onSave = viewModel::saveDraft,
            onDelete = viewModel::deleteDraft,
        )
    } else {
        MainScreen(
            viewModel = viewModel,
            events = events,
            sources = sources,
            subscriptions = subscriptions,
            deviceCalendars = deviceCalendars,
            snackbarHostState = snackbarHostState,
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it },
            onImportClick = launchImport,
            onRequestCalendarPermission = requestCalendarPermission,
        )
    }
}
