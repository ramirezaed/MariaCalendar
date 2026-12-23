package com.example.widget.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Calendario importado y el color elegido para sus eventos. */
@Entity(tableName = "calendar_sources")
data class CalendarSource(
    @PrimaryKey
    val name: String,
    val colorHex: String,
    val lastImportedAt: Long = 0L,
)
