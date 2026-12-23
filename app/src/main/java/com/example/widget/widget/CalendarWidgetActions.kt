package com.example.widget.widget

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.example.widget.util.DateFormats
import java.time.YearMonth

class ChangeMonthAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val delta = parameters[MonthDeltaKey] ?: return
        val state: Preferences = getAppWidgetState(
            context = context,
            definition = PreferencesGlanceStateDefinition,
            glanceId = glanceId,
        )
        val currentIndex = state[MonthIndexKey]
            ?: DateFormats.monthIndex(YearMonth.now())
        val nextIndex = currentIndex + delta

        updateAppWidgetState(context = context, glanceId = glanceId) { preferences ->
            preferences[MonthIndexKey] = nextIndex
        }
        CalendarWidget().update(context, glanceId)
    }
}
