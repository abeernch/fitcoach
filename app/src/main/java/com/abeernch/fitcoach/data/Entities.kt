package com.abeernch.fitcoach.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * The one person this app belongs to. A single row with id 1. Every other record belongs to this
 * profile; a profileId column can be added later if the app ever has more than one user.
 * Weights are kg, lengths cm. Lists are stored as text joined by "|".
 */
@Serializable
@Entity(tableName = "profile")
data class Profile(
    @PrimaryKey val id: Int = 1,
    val name: String = "",
    // A. Personal
    val birthYear: Int = 1996,
    val sex: String = "MALE",
    val heightCm: Double = 0.0,
    val startWeightKg: Double = 0.0,
    val targetWeightKg: Double = 0.0,
    val timelineWeeks: Int = 16,
    val startDay: Long = 0,
    // B. Body fat if known from a scan or caliper (measurements live in their own table)
    val knownBodyFatPct: Double? = null,
    // C. Training background
    val experience: String = "INTERMEDIATE",
    val gymHistory: String = "",
    val currentRoutine: String = "",
    val lifestyle: String = "DESK",
    val avgSteps: Int = 6000,
    /** Gym days as a bitmask, Monday = bit 0. */
    val gymDays: Int = 0,
    val gymMinutes: Int = 75,
    /** Run days as a bitmask, Monday = bit 0. */
    val runDays: Int = 0,
    val runKmPerWeek: Double = 0.0,
    val runningGoal: String = "",
    val best5kSeconds: Int? = null,
    // D. Health
    val injuries: String = "",
    val limitations: String = "",
    val conditions: String = "",
    val medications: String = "",
    // E. Equipment, joined by "|"
    val equipment: String = "",
    // F. Food
    val dietStyle: String = "",
    val halal: Boolean = true,
    val allergies: String = "",
    val dislikes: String = "",
    val cuisines: String = "",
    val restrictions: String = "",
    /** Usual meal times, minutes after midnight. */
    val breakfastMin: Int = 8 * 60,
    val lunchMin: Int = 13 * 60 + 30,
    val snackMin: Int = 17 * 60,
    val dinnerMin: Int = 21 * 60,
    // G. Goals, joined by "|"
    val primaryGoal: String = "FAT_LOSS",
    val priorities: String = "",
    // Settings
    val metric: Boolean = true,
    val onboarded: Boolean = false,
    val updatedAt: Long = 0,
)

/** A weigh-in. Source "manual" or a wearable source; externalId stops the same imported record twice. */
@Serializable
@Entity(
    tableName = "weight",
    indices = [Index("day"), Index(value = ["source", "externalId"], unique = true)],
)
data class WeightEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val kg: Double,
    val at: Long,
    val source: String = "manual",
    val externalId: String? = null,
    val note: String = "",
)

/** Tape measurements on one day, all optional, in cm. */
@Serializable
@Entity(tableName = "measurement", indices = [Index("day")])
data class Measurement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val waist: Double? = null,
    val chest: Double? = null,
    val neck: Double? = null,
    val armLeft: Double? = null,
    val armRight: Double? = null,
    val thighLeft: Double? = null,
    val thighRight: Double? = null,
    val hips: Double? = null,
    val bodyFatPct: Double? = null,
    val note: String = "",
)

/**
 * Daily nutrition targets from a given day on. A new row is written whenever targets change, with the
 * reason, so the history of adjustments can be shown and explained.
 */
@Serializable
@Entity(tableName = "target", indices = [Index("fromDay")])
data class NutritionTarget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fromDay: Long,
    val calories: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val fibreG: Int,
    val waterMl: Int,
    val bmr: Int,
    val tdee: Int,
    val deficit: Int,
    val reason: String,
    val at: Long,
)
