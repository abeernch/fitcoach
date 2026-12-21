package com.abeernch.fitcoach.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/** A generated weekly gym programme. Only one is active; older ones are kept for history. */
@Serializable
@Entity(tableName = "programme")
data class Programme(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val startDay: Long,
    val split: String,
    val notes: String,
    val reason: String,
    val active: Boolean,
    /** The profile answers it was built from. When they change, the programme is rebuilt. */
    val signature: String = "",
)

/** One exercise in one session of a programme. [dayIndex] orders the sessions; [weekday] is Monday = 0. */
@Serializable
@Entity(tableName = "programme_slot", indices = [Index("programmeId")])
data class ProgrammeSlot(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programmeId: Long,
    val dayIndex: Int,
    val weekday: Int,
    val dayName: String,
    val position: Int,
    val pattern: String,
    val exerciseId: String,
    val sets: Int,
    val repMin: Int,
    val repMax: Int,
    val restSec: Int,
    val note: String = "",
)

/** A gym workout as done. [end] is 0 while it is still going. */
@Serializable
@Entity(tableName = "gym_session", indices = [Index("day")])
data class GymSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val programmeId: Long,
    val dayIndex: Int,
    val title: String,
    val start: Long,
    val end: Long = 0,
    /** Session effort, 1 to 10, if given. */
    val rpe: Int? = null,
    val notes: String = "",
)

/** One completed set. Weight 0 = bodyweight. For timed or distance exercises, reps holds seconds, minutes or metres. */
@Serializable
@Entity(tableName = "set_log", indices = [Index("sessionId"), Index("exerciseId")])
data class SetLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exerciseId: String,
    val position: Int,
    val setIndex: Int,
    val weightKg: Double,
    val reps: Int,
    val at: Long,
    /** The programme's exercise this replaced, when swapped for the day. */
    val substitutedFrom: String? = null,
)

/** Learned from swaps: positive = preferred, negative = avoided when building programmes. */
@Serializable
@Entity(tableName = "exercise_pref")
data class ExercisePref(@PrimaryKey val exerciseId: String, val score: Int)
