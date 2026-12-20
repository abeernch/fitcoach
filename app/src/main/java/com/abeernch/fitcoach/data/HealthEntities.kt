package com.abeernch.fitcoach.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * One day of watch data, imported from Health Connect. Kept apart from anything typed in by hand.
 * Values are Health Connect's own daily aggregates (it removes overlaps between apps). Null = not recorded.
 */
@Serializable
@Entity(tableName = "daily_activity")
data class DailyActivity(
    @PrimaryKey val day: Long,
    val steps: Long? = null,
    val distanceM: Double? = null,
    val activeKcal: Double? = null,
    val totalKcal: Double? = null,
    val restingHr: Int? = null,
    val avgHr: Int? = null,
    val minHr: Int? = null,
    val maxHr: Int? = null,
    val exerciseMin: Int? = null,
    val spo2: Double? = null,
    val sources: String = "",
    val updatedAt: Long,
)

/** One night's sleep. [day] is the day the person woke up. Stage minutes are 0 when the watch gave none. */
@Serializable
@Entity(tableName = "sleep", indices = [Index("day")])
data class SleepNight(
    @PrimaryKey val id: String,
    val day: Long,
    val start: Long,
    val end: Long,
    val asleepMin: Int,
    val deepMin: Int,
    val lightMin: Int,
    val remMin: Int,
    val awakeMin: Int,
    val source: String,
)

/** A workout recorded by the watch, with heart-rate zones worked out from its heart-rate samples. */
@Serializable
@Entity(tableName = "workout", indices = [Index("day")])
data class Workout(
    @PrimaryKey val id: String,
    val day: Long,
    val start: Long,
    val end: Long,
    val type: Int,
    val title: String,
    val durationMin: Int,
    val activeKcal: Double? = null,
    val distanceM: Double? = null,
    val avgHr: Int? = null,
    val maxHr: Int? = null,
    /** Minutes in heart-rate zones 1 to 5, joined by "|". Empty when there were no samples. */
    val zoneMinutes: String = "",
    val source: String,
)

/** How the person says they feel, for the recovery advice when the watch alone is not enough. */
@Serializable
@Entity(tableName = "checkin")
data class CheckIn(
    @PrimaryKey val day: Long,
    /** 1 (drained) to 5 (fresh). */
    val energy: Int,
    /** 1 (none) to 5 (very sore). */
    val soreness: Int,
    /** 1 (calm) to 5 (very stressed). */
    val stress: Int,
    val at: Long,
)

/** The state of the watch import. One row, id 1. */
@Entity(tableName = "sync_state")
data class SyncState(
    @PrimaryKey val id: Int = 1,
    val lastAttempt: Long = 0,
    val lastSuccess: Long = 0,
    /** The most recent day with any imported data. */
    val lastDataDay: Long = 0,
    val lastError: String = "",
    /** Records written by the last successful run, for the status line. */
    val lastCount: Int = 0,
    /** Last run that re-read the whole window, so days the watch app filled in late are picked up. */
    val lastFull: Long = 0,
)
