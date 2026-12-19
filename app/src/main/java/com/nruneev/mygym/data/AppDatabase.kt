package com.nruneev.mygym.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [WorkoutEntity::class, WorkoutSampleEntity::class, ExerciseEntity::class, ExerciseSetEntity::class, ProfileMetricEntity::class, DeletedWorkoutEntity::class, CalendarEventEntity::class],
    version = 4,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun workoutDao(): WorkoutDao
    abstract fun calendarDao(): CalendarDao
    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS deleted_workouts (sourceKey TEXT NOT NULL PRIMARY KEY, deletedAt INTEGER NOT NULL)"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE profile_metrics ADD COLUMN source TEXT NOT NULL DEFAULT 'MANUAL'")
                database.execSQL("ALTER TABLE profile_metrics ADD COLUMN sourceKey TEXT NOT NULL DEFAULT ''")
                database.execSQL("UPDATE profile_metrics SET sourceKey = 'legacy-' || id")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_profile_metrics_metricKey_source_sourceKey ON profile_metrics(metricKey, source, sourceKey)")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS calendar_events (
                        id TEXT NOT NULL PRIMARY KEY,
                        startTime INTEGER NOT NULL,
                        type TEXT NOT NULL,
                        sport TEXT NOT NULL,
                        title TEXT NOT NULL,
                        durationMinutes INTEGER NOT NULL,
                        notes TEXT NOT NULL,
                        status TEXT NOT NULL,
                        linkedWorkoutId TEXT
                    )
                """.trimIndent())
                database.execSQL("CREATE INDEX IF NOT EXISTS index_calendar_events_startTime ON calendar_events(startTime)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_calendar_events_linkedWorkoutId ON calendar_events(linkedWorkoutId)")
            }
        }

        @Volatile private var INSTANCE: AppDatabase? = null
        fun get(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "mygym.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build().also { INSTANCE = it }
        }
        fun closeInstance() { synchronized(this) { INSTANCE?.close(); INSTANCE = null } }
    }
}