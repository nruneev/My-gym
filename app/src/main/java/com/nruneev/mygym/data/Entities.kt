package com.nruneev.mygym.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "workouts", indices = [Index("startTime"), Index("sport")])
data class WorkoutEntity(
    @PrimaryKey val id: String,
    val startTime: Long,
    val sport: String,
    val subtype: String = "",
    val durationSeconds: Long = 0,
    val distanceMeters: Double? = null,
    val avgHeartRate: Int? = null,
    val maxHeartRate: Int? = null,
    val avgPower: Int? = null,
    val maxPower: Int? = null,
    val avgCadence: Int? = null,
    val rpe: Int? = null,
    val notes: String = "",
    val source: String = "manual",
    val sourceKey: String? = null,
    val activeSeconds: Long = durationSeconds,
    val isManual: Boolean = true
)

@Entity(tableName = "workout_samples", indices = [Index("workoutId"), Index("timestamp")])
data class WorkoutSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: String,
    val timestamp: Long,
    val heartRate: Int? = null,
    val power: Int? = null,
    val speedMetersPerSecond: Double? = null,
    val cadence: Int? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitudeMeters: Double? = null
)

@Entity(tableName = "exercises")
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val muscleGroups: String = "",
    val technique: String = "",
    val focus: String = ""
)

@Entity(tableName = "exercise_sets", indices = [Index("workoutId"), Index("exerciseId")])
data class ExerciseSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: String,
    val exerciseId: String,
    val position: Int,
    val kind: String = "Основной",
    val weightKg: Double? = null,
    val reps: Int? = null
)

@Entity(tableName = "profile_metrics", indices = [Index("metricKey"), Index("effectiveAt"), Index(value = ["metricKey", "source", "sourceKey"], unique = true)])
data class ProfileMetricEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val metricKey: String,
    val value: Double,
    val unit: String,
    val effectiveAt: Long,
    val source: String = "MANUAL",
    val sourceKey: String = ""
)


@Entity(tableName = "deleted_workouts")
data class DeletedWorkoutEntity(
    @PrimaryKey val sourceKey: String,
    val deletedAt: Long
)
