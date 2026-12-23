package com.example.widget.widget

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.updateAll

object WidgetUpdater {
    private const val TAG = "WidgetUpdater"

    /** Recompone todos los widgets mensuales tras importar o editar eventos. */
    suspend fun updateAll(context: Context) {
        runCatching {
            CalendarWidget().updateAll(context.applicationContext)
        }.onFailure {
            Log.w(TAG, "No se pudo actualizar el widget", it)
        }
    }
}
