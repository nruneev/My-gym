package com.nruneev.mygym.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "calendar_events",
    indices = [Index("startTime"), Index("linkedWorkoutId")]
)
data class CalendarEventEntity(
    @PrimaryKey val id: String,
    val startTime: Long,
    val type: String,
    val sport: String = "Велосипед",
    val title: String = "",
    val durationMinutes: Int = 60,
    val notes: String = "",
    val status: String = "PLANNED",
    val linkedWorkoutId: String? = null
)
