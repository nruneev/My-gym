package com.nruneev.mygym

import com.nruneev.mygym.data.CalendarEventEntity
import com.nruneev.mygym.data.WorkoutEntity
import java.time.Instant
import java.time.ZoneId

/**
 * Scores how well an actual workout matches a planned calendar event.
 * Nearby calendar days are considered so a late-night/early-morning shift
 * does not fail solely because the local date changed.
 */
internal object CalendarMatching {
    const val AUTO_MATCH_THRESHOLD = 0.68
    const val AMBIGUITY_MARGIN = 0.18
    private const val MAX_TIME_DIFFERENCE_MS = 18L * 60L * 60L * 1000L

    fun score(event: CalendarEventEntity, workout: WorkoutEntity): Double? {
        if (event.type != "TRAINING") return null
        if (!event.sport.equals(workout.sport, ignoreCase = true)) return null

        val zone = ZoneId.systemDefault()
        val plannedDate = Instant.ofEpochMilli(event.startTime).atZone(zone).toLocalDate()
        val actualDate = Instant.ofEpochMilli(workout.startTime).atZone(zone).toLocalDate()
        if (kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(plannedDate, actualDate)) > 1L) return null

        val timeDifference = kotlin.math.abs(workout.startTime - event.startTime)
        if (timeDifference > MAX_TIME_DIFFERENCE_MS) return null
        val timeScore = 1.0 - timeDifference.toDouble() / MAX_TIME_DIFFERENCE_MS

        val plannedDuration = event.durationMinutes.coerceAtLeast(1) * 60.0
        val actualDuration = workout.durationSeconds.toDouble()
        val durationScore = if (actualDuration > 0.0) {
            1.0 - (kotlin.math.abs(actualDuration - plannedDuration) / maxOf(actualDuration, plannedDuration)).coerceIn(0.0, 1.0)
        } else {
            0.5
        }
        return (timeScore * 0.75 + durationScore * 0.25).coerceIn(0.0, 1.0)
    }
}
