package com.abeernch.fitcoach.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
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

    @Insert
    suspend fun insert(t: NutritionTarget): Long
}

@Database(
    entities = [Profile::class, WeightEntry::class, Measurement::class, NutritionTarget::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun profile(): ProfileDao
    abstract fun weight(): WeightDao
    abstract fun measurement(): MeasurementDao
    abstract fun target(): TargetDao

    companion object {
        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "fitcoach.db").build()
    }
}
