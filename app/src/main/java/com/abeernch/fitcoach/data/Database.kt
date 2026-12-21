package com.abeernch.fitcoach.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profile WHERE id = 1")
    fun observe(): Flow<Profile?>

    @Query("SELECT * FROM profile WHERE id = 1")
    suspend fun get(): Profile?

    @Upsert
    suspend fun save(p: Profile)
}

@Dao
interface WeightDao {
    @Query("SELECT * FROM weight ORDER BY at")
    fun observeAll(): Flow<List<WeightEntry>>

    @Query("SELECT * FROM weight ORDER BY at")
    suspend fun all(): List<WeightEntry>

    /** IGNORE: an imported record with a known externalId is skipped instead of duplicated. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(w: WeightEntry): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(w: List<WeightEntry>)

    @Query("SELECT COUNT(*) FROM weight WHERE day = :day")
    suspend fun countDay(day: Long): Int

    @Delete
    suspend fun delete(w: WeightEntry)
}

@Dao
interface MeasurementDao {
    @Query("SELECT * FROM measurement ORDER BY day")
    fun observeAll(): Flow<List<Measurement>>

    @Query("SELECT * FROM measurement ORDER BY day")
    suspend fun all(): List<Measurement>

    @Insert
    suspend fun insert(m: Measurement): Long

    @Insert
    suspend fun insertAll(m: List<Measurement>)

    @Delete
    suspend fun delete(m: Measurement)
}

@Dao
interface TargetDao {
    @Query("SELECT * FROM target ORDER BY fromDay DESC, at DESC LIMIT 1")
    fun observeCurrent(): Flow<NutritionTarget?>

    @Query("SELECT * FROM target ORDER BY fromDay DESC, at DESC")
    fun observeHistory(): Flow<List<NutritionTarget>>

    @Query("SELECT * FROM target ORDER BY fromDay, at")
    suspend fun all(): List<NutritionTarget>

    @Query("SELECT * FROM target ORDER BY fromDay DESC, at DESC LIMIT 1")
    suspend fun current(): NutritionTarget?

    /** Emulator test build only: moves every target back in time, as if set [days] days earlier. */
    @Query("UPDATE target SET fromDay = fromDay - :days, at = at - :days * 86400000")
    suspend fun shiftBack(days: Int)

    @Insert
    suspend fun insertAll(t: List<NutritionTarget>)

    @Insert
    suspend fun insert(t: NutritionTarget): Long
}

@Dao
interface FoodDao {
    @Query("SELECT * FROM food WHERE name LIKE '%' || :q || '%' OR aliases LIKE '%' || :q || '%' ORDER BY favorite DESC, useCount DESC, name LIMIT 60")
    suspend fun search(q: String): List<Food>

    @Query("SELECT * FROM food WHERE useCount > 0 OR favorite = 1 ORDER BY favorite DESC, lastUsedAt DESC LIMIT 30")
    fun observeRecent(): Flow<List<Food>>

    @Query("SELECT * FROM food WHERE id = :id")
    suspend fun get(id: Long): Food?

    @Query("SELECT * FROM food WHERE barcode = :code LIMIT 1")
    suspend fun byBarcode(code: String): Food?

    @Query("SELECT * FROM food WHERE source = :source AND externalId = :externalId LIMIT 1")
    suspend fun byExternal(source: String, externalId: String): Food?

    @Query("SELECT COUNT(*) FROM food WHERE source = 'builtin'")
    suspend fun builtinCount(): Int

    @Query("SELECT * FROM food")
    suspend fun all(): List<Food>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(foods: List<Food>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(f: Food): Long

    @Query("UPDATE food SET useCount = useCount + 1, lastUsedAt = :at WHERE id = :id")
    suspend fun markUsed(id: Long, at: Long)

    @Query("UPDATE food SET favorite = :fav WHERE id = :id")
    suspend fun setFavorite(id: Long, fav: Boolean)
}

@Dao
interface FoodLogDao {
    @Query("SELECT * FROM food_log WHERE day = :day ORDER BY at")
    fun observeDay(day: Long): Flow<List<FoodLog>>

    @Query("SELECT * FROM food_log WHERE day = :day ORDER BY at")
    suspend fun day(day: Long): List<FoodLog>

    @Query("SELECT COUNT(*) FROM food_log WHERE day = :day AND meal = :meal")
    suspend fun countMeal(day: Long, meal: String): Int

    @Query(
        "SELECT day, SUM(kcal) AS kcal, SUM(protein) AS protein, SUM(carbs) AS carbs, SUM(fat) AS fat, SUM(fibre) AS fibre " +
            "FROM food_log WHERE day BETWEEN :from AND :to GROUP BY day ORDER BY day"
    )
    fun observeTotals(from: Long, to: Long): Flow<List<DayTotal>>

    @Query("SELECT * FROM food_log")
    suspend fun all(): List<FoodLog>

    @Insert
    suspend fun insert(l: FoodLog): Long

    @Insert
    suspend fun insertAll(l: List<FoodLog>)

    @Update
    suspend fun update(l: FoodLog)

    @Delete
    suspend fun delete(l: FoodLog)
}

@Dao
interface SavedMealDao {
    @Query("SELECT * FROM saved_meal ORDER BY useCount DESC, name")
    fun observeAll(): Flow<List<SavedMeal>>

    @Query("SELECT * FROM saved_meal")
    suspend fun all(): List<SavedMeal>

    @Query("SELECT * FROM saved_meal_item WHERE mealId = :mealId")
    suspend fun items(mealId: Long): List<SavedMealItem>

    @Query("SELECT * FROM saved_meal_item")
    suspend fun allItems(): List<SavedMealItem>

    @Insert
    suspend fun insert(m: SavedMeal): Long

    @Insert
    suspend fun insertAll(m: List<SavedMeal>)

    @Insert
    suspend fun insertItems(items: List<SavedMealItem>)

    @Query("UPDATE saved_meal SET useCount = useCount + 1 WHERE id = :id")
    suspend fun markUsed(id: Long)

    @Query("DELETE FROM saved_meal_item WHERE mealId = :id")
    suspend fun deleteItems(id: Long)

    @Query("DELETE FROM saved_meal WHERE id = :id")
    suspend fun deleteMeal(id: Long)
}

@Dao
interface WaterDao {
    @Query("SELECT COALESCE(SUM(ml), 0) FROM water WHERE day = :day")
    fun observeDay(day: Long): Flow<Int>

    @Query("SELECT COALESCE(SUM(ml), 0) FROM water WHERE day = :day")
    suspend fun day(day: Long): Int

    @Query("SELECT * FROM water")
    suspend fun all(): List<WaterLog>

    @Query("SELECT day, SUM(ml) AS ml FROM water WHERE day BETWEEN :from AND :to GROUP BY day")
    suspend fun byDay(from: Long, to: Long): List<DayWater>

    @Insert
    suspend fun insert(w: WaterLog): Long

    @Insert
    suspend fun insertAll(w: List<WaterLog>)

    @Query("DELETE FROM water WHERE id = (SELECT id FROM water WHERE day = :day ORDER BY at DESC LIMIT 1)")
    suspend fun undoLast(day: Long)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminder")
    fun observeAll(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminder")
    suspend fun all(): List<Reminder>

    @Query("SELECT * FROM reminder WHERE `key` = :key")
    suspend fun get(key: String): Reminder?

    @Upsert
    suspend fun save(r: Reminder)

    @Upsert
    suspend fun saveAll(r: List<Reminder>)
}

@Dao
interface HealthDao {
    @Query("SELECT * FROM daily_activity WHERE day BETWEEN :from AND :to ORDER BY day")
    fun observeDays(from: Long, to: Long): Flow<List<DailyActivity>>

    @Query("SELECT * FROM daily_activity WHERE day BETWEEN :from AND :to ORDER BY day")
    suspend fun days(from: Long, to: Long): List<DailyActivity>

    @Query("SELECT * FROM daily_activity")
    suspend fun allDays(): List<DailyActivity>

    @Upsert
    suspend fun saveDays(d: List<DailyActivity>)

    @Query("SELECT * FROM sleep WHERE day BETWEEN :from AND :to ORDER BY start")
    fun observeSleep(from: Long, to: Long): Flow<List<SleepNight>>

    @Query("SELECT * FROM sleep WHERE day BETWEEN :from AND :to ORDER BY start")
    suspend fun sleep(from: Long, to: Long): List<SleepNight>

    @Query("SELECT * FROM sleep")
    suspend fun allSleep(): List<SleepNight>

    @Upsert
    suspend fun saveSleep(s: List<SleepNight>)

    @Query("SELECT * FROM workout WHERE day BETWEEN :from AND :to ORDER BY start DESC")
    fun observeWorkouts(from: Long, to: Long): Flow<List<Workout>>

    @Query("SELECT * FROM workout WHERE day BETWEEN :from AND :to ORDER BY start")
    suspend fun workouts(from: Long, to: Long): List<Workout>

    @Query("SELECT * FROM workout")
    suspend fun allWorkouts(): List<Workout>

    @Query("SELECT id FROM workout WHERE id IN (:ids)")
    suspend fun existingWorkoutIds(ids: List<String>): List<String>

    @Upsert
    suspend fun saveWorkouts(w: List<Workout>)

    @Query("SELECT * FROM checkin WHERE day = :day")
    fun observeCheckIn(day: Long): Flow<CheckIn?>

    @Query("SELECT * FROM checkin WHERE day = :day")
    suspend fun checkIn(day: Long): CheckIn?

    @Query("SELECT * FROM checkin")
    suspend fun allCheckIns(): List<CheckIn>

    @Upsert
    suspend fun saveCheckIn(c: CheckIn)

    @Upsert
    suspend fun saveCheckIns(c: List<CheckIn>)

    @Query("SELECT * FROM sync_state WHERE id = 1")
    fun observeSync(): Flow<SyncState?>

    @Query("SELECT * FROM sync_state WHERE id = 1")
    suspend fun sync(): SyncState?

    @Upsert
    suspend fun saveSync(s: SyncState)
}

@Dao
interface GymDao {
    @Query("SELECT * FROM programme WHERE active = 1 ORDER BY createdAt DESC LIMIT 1")
    fun observeActive(): Flow<Programme?>

    @Query("SELECT * FROM programme WHERE active = 1 ORDER BY createdAt DESC LIMIT 1")
    suspend fun active(): Programme?

    @Query("UPDATE programme SET active = 0")
    suspend fun deactivateAll()

    @Insert
    suspend fun insertProgramme(p: Programme): Long

    @Insert
    suspend fun insertSlots(s: List<ProgrammeSlot>)

    @Query("SELECT * FROM programme_slot WHERE programmeId = :pid ORDER BY dayIndex, position")
    fun observeSlots(pid: Long): Flow<List<ProgrammeSlot>>

    @Query("SELECT * FROM programme_slot WHERE programmeId = :pid ORDER BY dayIndex, position")
    suspend fun slots(pid: Long): List<ProgrammeSlot>

    @Update
    suspend fun updateSlot(s: ProgrammeSlot)

    @Insert
    suspend fun insertSession(s: GymSession): Long

    @Update
    suspend fun updateSession(s: GymSession)

    @Query("DELETE FROM gym_session WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("SELECT * FROM gym_session WHERE `end` = 0 ORDER BY start DESC LIMIT 1")
    fun observeOpenSession(): Flow<GymSession?>

    @Query("SELECT * FROM gym_session WHERE id = :id")
    suspend fun session(id: Long): GymSession?

    @Query("SELECT * FROM gym_session WHERE `end` > 0 ORDER BY start DESC LIMIT :n")
    fun observeRecentSessions(n: Int): Flow<List<GymSession>>

    @Query("SELECT * FROM gym_session WHERE day BETWEEN :from AND :to AND `end` > 0 ORDER BY start")
    fun observeSessions(from: Long, to: Long): Flow<List<GymSession>>

    @Query("SELECT * FROM set_log WHERE sessionId = :sid ORDER BY position, setIndex")
    fun observeSets(sid: Long): Flow<List<SetLog>>

    @Query("SELECT * FROM set_log WHERE sessionId = :sid ORDER BY position, setIndex")
    suspend fun sets(sid: Long): List<SetLog>

    @Query("SELECT s.* FROM set_log s JOIN gym_session g ON s.sessionId = g.id WHERE s.exerciseId = :ex AND g.`end` > 0 ORDER BY g.start DESC, s.setIndex")
    suspend fun history(ex: String): List<SetLog>

    @Query("SELECT s.* FROM set_log s JOIN gym_session g ON s.sessionId = g.id WHERE g.`end` > 0 AND g.day BETWEEN :from AND :to")
    fun observeSetsBetween(from: Long, to: Long): Flow<List<SetLog>>

    @Insert
    suspend fun insertSet(s: SetLog): Long

    @Update
    suspend fun updateSet(s: SetLog)

    @Delete
    suspend fun deleteSet(s: SetLog)

    @Query("SELECT * FROM exercise_pref")
    suspend fun prefs(): List<ExercisePref>

    @Upsert
    suspend fun savePref(p: ExercisePref)

    @Query("SELECT * FROM programme") suspend fun allProgrammes(): List<Programme>
    @Query("SELECT * FROM programme_slot") suspend fun allSlots(): List<ProgrammeSlot>
    @Query("SELECT * FROM gym_session") suspend fun allSessions(): List<GymSession>
    @Query("SELECT * FROM set_log") suspend fun allSets(): List<SetLog>
    @Insert suspend fun insertProgrammes(p: List<Programme>)
    @Insert suspend fun insertSessions(s: List<GymSession>)
    @Insert suspend fun insertSets(s: List<SetLog>)
    @Upsert suspend fun savePrefs(p: List<ExercisePref>)
}

@Dao
interface PhotoDao {
    @Query("SELECT * FROM progress_photo ORDER BY day, at")
    fun observeAll(): Flow<List<ProgressPhoto>>

    @Query("SELECT * FROM progress_photo ORDER BY day, at")
    suspend fun all(): List<ProgressPhoto>

    @Insert
    suspend fun insert(p: ProgressPhoto): Long

    @Insert
    suspend fun insertAll(p: List<ProgressPhoto>)

    @Delete
    suspend fun delete(p: ProgressPhoto)
}

@Dao
interface CoachDao {
    @Query("SELECT * FROM coach_message ORDER BY at, id")
    fun observeAll(): Flow<List<CoachMessage>>

    @Query("SELECT * FROM coach_message ORDER BY at, id")
    suspend fun all(): List<CoachMessage>

    @Insert
    suspend fun insert(m: CoachMessage): Long

    @Insert
    suspend fun insertAll(m: List<CoachMessage>)

    @Query("DELETE FROM coach_message")
    suspend fun clear()
}

@Database(
    entities = [
        Profile::class, WeightEntry::class, Measurement::class, NutritionTarget::class,
        Food::class, FoodLog::class, SavedMeal::class, SavedMealItem::class, WaterLog::class, Reminder::class,
        DailyActivity::class, SleepNight::class, Workout::class, CheckIn::class, SyncState::class,
        Programme::class, ProgrammeSlot::class, GymSession::class, SetLog::class, ExercisePref::class,
        ProgressPhoto::class, CoachMessage::class,
    ],
    version = 5,
    exportSchema = true,
    // Versions 2 to 5 only add tables, so Room upgrades in place and keeps all existing data.
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun profile(): ProfileDao
    abstract fun weight(): WeightDao
    abstract fun measurement(): MeasurementDao
    abstract fun target(): TargetDao
    abstract fun food(): FoodDao
    abstract fun foodLog(): FoodLogDao
    abstract fun savedMeal(): SavedMealDao
    abstract fun water(): WaterDao
    abstract fun reminder(): ReminderDao
    abstract fun health(): HealthDao
    abstract fun gym(): GymDao
    abstract fun photos(): PhotoDao
    abstract fun coach(): CoachDao

    companion object {
        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "fitcoach.db").build()
    }
}
