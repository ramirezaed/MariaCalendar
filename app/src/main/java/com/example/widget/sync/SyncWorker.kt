package com.example.widget.sync

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.widget.CalendarApplication

/**
 * Trabajo periódico de WorkManager: vuelve a descargar todas las suscripciones, resincroniza los
 * calendarios de Android activados y refresca el widget. [CalendarSyncManager.syncAllNow] ya
 * registra los errores por fuente, así que solo se pide reintento ante un fallo inesperado.
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val application = applicationContext as? CalendarApplication
            ?: return Result.failure()
        return runCatching { application.syncManager.syncAllNow() }.fold(
            onSuccess = { summary ->
                Log.i(TAG, summary.message)
                Result.success()
            },
            onFailure = { error ->
                Log.w(TAG, "Fallo inesperado durante la sincronización periódica", error)
                Result.retry()
            },
        )
    }

    private companion object {
        const val TAG = "SyncWorker"
    }
}
