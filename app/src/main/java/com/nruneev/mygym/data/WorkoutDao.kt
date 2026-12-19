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

    @Query("SELECT * FROM workouts WHERE source = :source AND sourceKey = :sourceKey LIMIT 1")
    suspend fun getWorkoutBySourceKey(source: String, sourceKey: String): WorkoutEntity?

    @Query("""
        SELECT * FROM workouts
        WHERE ABS(startTime - :startTime) <= :timeToleranceMs
          AND (sport = :sport OR sport = 'Другое')
          AND ABS(durationSeconds - :durationSeconds) <= :durationToleranceSeconds
        ORDER BY ABS(startTime - :startTime)
        LIMIT 1
    """)
    suspend fun findPotentialDuplicate(
        startTime: Long,
        sport: String,
        durationSeconds: Long,
        timeToleranceMs: Long = 300000L,
        durationToleranceSeconds: Long = 900L
    ): WorkoutEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkout(workout: WorkoutEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSamples(samples: List<WorkoutSampleEntity>)

    @Query("SELECT * FROM workout_samples WHERE workoutId = :workoutId ORDER BY timestamp")
    suspend fun getSamples(workoutId: String): List<WorkoutSampleEntity>

    @Query("SELECT * FROM workout_samples WHERE timestamp >= :fromTimestamp AND timestamp < :toTimestamp ORDER BY timestamp")
    fun observeSamplesBetween(fromTimestamp: Long, toTimestamp: Long): Flow<List<WorkoutSampleEntity>>

    @Query("DELETE FROM workout_samples WHERE workoutId = :workoutId")
    suspend fun deleteSamples(workoutId: String)

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun deleteWorkout(id: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDeletedCorosWorkout(deleted: DeletedWorkoutEntity)

    @Query("SELECT EXISTS(SELECT 1 FROM deleted_workouts WHERE sourceKey = :sourceKey)")
    suspend fun isCorosWorkoutDeleted(sourceKey: String): Boolean

    @Transaction
    suspend fun deleteWorkoutAndRelated(id: String, corosSourceKey: String?) {
        if (!corosSourceKey.isNullOrBlank()) {
            insertDeletedCorosWorkout(DeletedWorkoutEntity(sourceKey = corosSourceKey, deletedAt = System.currentTimeMillis()))
        }
        deleteSamples(id)
        deleteExerciseSets(id)
        deleteWorkout(id)
    }

    @Query("SELECT * FROM exercises ORDER BY name")
    fun observeExercises(): Flow<List<ExerciseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExercise(exercise: ExerciseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExercises(exercises: List<ExerciseEntity>)

    @Query("SELECT * FROM exercise_sets WHERE workoutId = :workoutId ORDER BY position")
    suspend fun getExerciseSets(workoutId: String): List<ExerciseSetEntity>

    @Query("SELECT * FROM exercise_sets ORDER BY workoutId, position")
    fun observeExerciseSets(): Flow<List<ExerciseSetEntity>>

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

    @Query("SELECT * FROM profile_metrics WHERE metricKey = :key AND source = :source AND sourceKey = :sourceKey LIMIT 1")
    suspend fun findMetric(key: String, source: String, sourceKey: String): ProfileMetricEntity?

    @Transaction
    suspend fun replaceSamples(workoutId: String, samples: List<WorkoutSampleEntity>) {
        deleteSamples(workoutId)
        upsertSamples(samples)
    }
}
