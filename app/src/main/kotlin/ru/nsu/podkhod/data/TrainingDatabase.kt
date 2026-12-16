package ru.nsu.podkhod.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "workouts", indices = [Index("workout_date", "id")])
internal data class WorkoutRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "workout_date") val epochDay: Long,
    val title: String?,
)

@Entity(tableName = "exercises", indices = [Index("name_key", unique = true)])
internal data class ExerciseRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "display_name") val name: String,
    @ColumnInfo(name = "name_key") val nameKey: String,
    val origin: String,
)

@Entity(
    tableName = "workout_exercises",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutRow::class,
            parentColumns = ["id"],
            childColumns = ["workout_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseRow::class,
            parentColumns = ["id"],
            childColumns = ["exercise_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index("workout_id", "exercise_id", unique = true),
        Index("workout_id", "position", unique = true),
        Index("exercise_id"),
    ],
)
internal data class WorkoutExerciseRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "workout_id") val workoutId: Long,
    @ColumnInfo(name = "exercise_id") val exerciseId: Long,
    val position: Long,
)

@Entity(
    tableName = "workout_sets",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutExerciseRow::class,
            parentColumns = ["id"],
            childColumns = ["workout_exercise_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("workout_exercise_id", "position", unique = true)],
)
internal data class SetRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "workout_exercise_id") val workoutExerciseId: Long,
    val position: Long,
    @ColumnInfo(name = "weight_hundredths_kg") val weight: Int,
    val reps: Int,
)

internal data class HistoryRow(
    val id: Long,
    val epochDay: Long,
    val title: String?,
    val exerciseCount: Int,
    val setCount: Int,
)

internal data class WorkoutDetailRow(
    val workoutId: Long,
    val epochDay: Long,
    val title: String?,
    val workoutExerciseId: Long?,
    val exerciseId: Long?,
    val exerciseName: String?,
    val setId: Long?,
    val weight: Int?,
    val reps: Int?,
)

@Dao
internal interface TrainingDao {
    @Query(
        """
        SELECT w.id, w.workout_date AS epochDay, w.title,
          COUNT(DISTINCT we.id) AS exerciseCount, COUNT(s.id) AS setCount
        FROM workouts w
        LEFT JOIN workout_exercises we ON we.workout_id = w.id
        LEFT JOIN workout_sets s ON s.workout_exercise_id = we.id
        GROUP BY w.id
        ORDER BY w.workout_date DESC, w.id DESC
        """,
    )
    fun observeHistory(): Flow<List<HistoryRow>>

    @Query(
        """
        SELECT w.id AS workoutId, w.workout_date AS epochDay, w.title,
          we.id AS workoutExerciseId, e.id AS exerciseId, e.display_name AS exerciseName,
          s.id AS setId, s.weight_hundredths_kg AS weight, s.reps
        FROM workouts w
        LEFT JOIN workout_exercises we ON we.workout_id = w.id
        LEFT JOIN exercises e ON e.id = we.exercise_id
        LEFT JOIN workout_sets s ON s.workout_exercise_id = we.id
        WHERE w.id = :workoutId
        ORDER BY we.position, s.position
        """,
    )
    fun observeWorkout(workoutId: Long): Flow<List<WorkoutDetailRow>>

    @Query("SELECT * FROM exercises")
    fun observeCatalog(): Flow<List<ExerciseRow>>

    @Insert
    suspend fun insertWorkout(row: WorkoutRow): Long

    @Query("UPDATE workouts SET workout_date = :epochDay, title = :title WHERE id = :id")
    suspend fun updateWorkout(id: Long, epochDay: Long, title: String?): Int

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun deleteWorkout(id: Long): Int

    @Query("SELECT EXISTS(SELECT 1 FROM workouts WHERE id = :id)")
    suspend fun workoutExists(id: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun seedExercises(rows: List<ExerciseRow>)

    @Insert
    suspend fun insertExercise(row: ExerciseRow): Long

    @Query("SELECT * FROM exercises WHERE name_key = :key")
    suspend fun findExerciseByKey(key: String): ExerciseRow?

    @Query("SELECT EXISTS(SELECT 1 FROM exercises WHERE id = :id)")
    suspend fun exerciseExists(id: Long): Boolean

    @Query("SELECT id FROM workout_exercises WHERE workout_id = :workoutId AND exercise_id = :exerciseId")
    suspend fun findWorkoutExercise(workoutId: Long, exerciseId: Long): Long?

    @Query("SELECT EXISTS(SELECT 1 FROM workout_exercises WHERE id = :id AND workout_id = :workoutId)")
    suspend fun workoutExerciseExists(workoutId: Long, id: Long): Boolean

    @Query("SELECT COALESCE(MAX(position), 0) + 1 FROM workout_exercises WHERE workout_id = :workoutId")
    suspend fun nextExercisePosition(workoutId: Long): Long

    @Insert
    suspend fun insertWorkoutExercise(row: WorkoutExerciseRow): Long

    @Query("DELETE FROM workout_exercises WHERE id = :id AND workout_id = :workoutId")
    suspend fun deleteWorkoutExercise(workoutId: Long, id: Long): Int

    @Query("SELECT COALESCE(MAX(position), 0) + 1 FROM workout_sets WHERE workout_exercise_id = :exerciseId")
    suspend fun nextSetPosition(exerciseId: Long): Long

    @Insert
    suspend fun insertSet(row: SetRow): Long

    @Query(
        "UPDATE workout_sets SET weight_hundredths_kg = :weight, reps = :reps " +
            "WHERE id = :id AND workout_exercise_id = :exerciseId",
    )
    suspend fun updateSet(exerciseId: Long, id: Long, weight: Int, reps: Int): Int

    @Query("DELETE FROM workout_sets WHERE id = :id AND workout_exercise_id = :exerciseId")
    suspend fun deleteSet(exerciseId: Long, id: Long): Int
}

@Database(
    entities = [WorkoutRow::class, ExerciseRow::class, WorkoutExerciseRow::class, SetRow::class],
    version = 1,
    exportSchema = true,
)
internal abstract class TrainingDatabase : RoomDatabase() {
    abstract fun trainingDao(): TrainingDao
}
