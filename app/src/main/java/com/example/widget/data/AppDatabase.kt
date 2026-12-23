package com.example.widget.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CalendarEvent::class,
        CalendarSource::class,
        CalendarSubscription::class,
        DeviceCalendar::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun calendarDao(): CalendarDao

    companion object {
        /**
         * Añade el origen de cada evento y las tablas de suscripciones URL y calendarios del
         * dispositivo. Los eventos existentes se conservan como importaciones locales.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `calendar_events` ADD COLUMN `sourceType` TEXT NOT NULL DEFAULT 'local'"
                )
                db.execSQL(
                    "ALTER TABLE `calendar_events` ADD COLUMN `sourceId` TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `calendar_subscriptions` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `colorHex` TEXT NOT NULL,
                        `lastSyncedAt` INTEGER NOT NULL,
                        `lastError` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_calendar_subscriptions_url` " +
                        "ON `calendar_subscriptions` (`url`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `device_calendars` (
                        `id` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `accountName` TEXT NOT NULL,
                        `accountType` TEXT NOT NULL,
                        `ownerAccount` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `colorHex` TEXT NOT NULL,
                        `lastSyncedAt` INTEGER NOT NULL,
                        `lastError` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "calendar_widget.db",
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
