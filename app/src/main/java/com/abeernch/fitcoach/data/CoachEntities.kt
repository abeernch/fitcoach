package com.abeernch.fitcoach.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * A progress photo. The picture itself is an encrypted file in the app's private storage ([file] is its
 * name there); it is never written to the gallery and never sent anywhere.
 */
@Serializable
@Entity(tableName = "progress_photo", indices = [Index("day")])
data class ProgressPhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    /** FRONT, SIDE or BACK. */
    val pose: String,
    val file: String,
    val at: Long,
    val note: String = "",
)

/** One message in the coach chat. [role] is "user" or "assistant". */
@Serializable
@Entity(tableName = "coach_message")
data class CoachMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val role: String,
    val text: String,
)

enum class Pose(val label: String) { FRONT("Front"), SIDE("Side"), BACK("Back") }
