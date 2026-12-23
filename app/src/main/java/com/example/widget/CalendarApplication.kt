package com.example.widget

import android.app.Application
import com.example.widget.data.AppDatabase
import com.example.widget.data.CalendarRepository
import com.example.widget.sync.CalendarSyncManager
import com.example.widget.sync.SyncScheduler

class CalendarApplication : Application() {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }

    val repository: CalendarRepository by lazy { CalendarRepository(this, database) }

    val syncManager: CalendarSyncManager by lazy { CalendarSyncManager(this, database) }

    override fun onCreate() {
        super.onCreate()
        SyncScheduler.schedulePeriodicSync(this)
        syncManager.startObservingDeviceCalendar()
    }
}
