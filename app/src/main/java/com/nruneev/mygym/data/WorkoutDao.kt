package com.nruneev.mygym.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM workouts ORDER BY startTime DESC")
    fun observeWorkouts(): Flow<List<WorkoutEntity>>

    @Query("SELECT * FROM workouts WHERE id = :id LIMIT 1")
    suspend fun getWorkout(id: String): WorkoutEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkout(workout: WorkoutEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSamples(samples: List<WorkoutSampleEntity>)

    @Query("SELECT * FROM workout_samples WHERE workoutId = :workoutId ORDER BY timestamp")
    suspend fun getSamples(workoutId: String): List<WorkoutSampleEntity>

    @Query("DELETE FROM workout_samples WHERE workoutId = :workoutId")
    suspend fun deleteSamples(workoutId: String)

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun deleteWorkout(id: String)

    @Query("DELETE FROM workout_samples WHERE workoutId IN (SELECT id FROM workouts WHERE source = 'demo')")
    suspend fun deleteDemoSamples()

    @Query("DELETE FROM exercise_sets WHERE workoutId IN (SELECT id FROM workouts WHERE source = 'demo')")
    suspend fun deleteDemoExerciseSets()

    @Query("DELETE FROM workouts WHERE source = 'demo'")
    suspend fun deleteDemoWorkouts()

    @Transaction
    suspend fun clearDemoData() {
        deleteDemoSamples()
        deleteDemoExerciseSets()
        deleteDemoWorkouts()
    }

    @Query("SELECT * FROM exercises ORDER BY name")
    fun observeExercises(): Flow<List<ExerciseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExercise(exercise: ExerciseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExercises(exercises: List<ExerciseEntity>)

    @Query("SELECT * FROM exercise_sets WHERE workoutId = :workoutId ORDER BY position")
    suspend fun getExerciseSets(workoutId: String): List<ExerciseSetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExerciseSets(sets: List<ExerciseSetEntity>)

    @Query("DELETE FROM exercise_sets WHERE workoutId = :workoutId")
    suspend fun deleteExerciseSets(workoutId: String)

    @Query("SELECT * FROM profile_metrics ORDER BY effectiveAt DESC")
    fun observeMetrics(): Flow<List<ProfileMetricEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetric(metric: ProfileMetricEntity)

    @Query("SELECT * FROM profile_metrics WHERE metricKey = :key ORDER BY effectiveAt DESC LIMIT 1")
    suspend fun latestMetric(key: String): ProfileMetricEntity?

    @Transaction
    suspend fun replaceSamples(workoutId: String, samples: List<WorkoutSampleEntity>) {
        deleteSamples(workoutId)
        upsertSamples(samples)
    }
}
