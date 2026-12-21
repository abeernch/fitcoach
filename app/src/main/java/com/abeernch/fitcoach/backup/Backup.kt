package com.abeernch.fitcoach.backup

import androidx.room.withTransaction
import com.abeernch.fitcoach.data.AppDatabase
import com.abeernch.fitcoach.data.CheckIn
import com.abeernch.fitcoach.data.CoachMessage
import com.abeernch.fitcoach.data.PhotoStore
import com.abeernch.fitcoach.data.ProgressPhoto
import com.abeernch.fitcoach.data.DailyActivity
import com.abeernch.fitcoach.data.ExercisePref
import com.abeernch.fitcoach.data.GymSession
import com.abeernch.fitcoach.data.Programme
import com.abeernch.fitcoach.data.ProgrammeSlot
import com.abeernch.fitcoach.data.SetLog
import com.abeernch.fitcoach.data.SleepNight
import com.abeernch.fitcoach.data.Workout
import com.abeernch.fitcoach.data.Food
import com.abeernch.fitcoach.data.FoodLog
import com.abeernch.fitcoach.data.Measurement
import com.abeernch.fitcoach.data.NutritionTarget
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.Reminder
import com.abeernch.fitcoach.data.SavedMeal
import com.abeernch.fitcoach.data.SavedMealItem
import com.abeernch.fitcoach.data.WaterLog
import com.abeernch.fitcoach.data.WeightEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Everything in the database. API keys are not included (they stay in the phone's keystore). */
@Serializable
data class BackupData(
    val format: Int = 4,
    val exportedAt: Long,
    val appVersion: String,
    val profile: Profile?,
    val weights: List<WeightEntry>,
    val measurements: List<Measurement>,
    val targets: List<NutritionTarget>,
    val foods: List<Food>,
    val foodLogs: List<FoodLog>,
    val savedMeals: List<SavedMeal>,
    val savedMealItems: List<SavedMealItem>,
    val water: List<WaterLog>,
    val reminders: List<Reminder>,
    // Added with format 2. Defaults keep format 1 files readable.
    val dailyActivity: List<DailyActivity> = emptyList(),
    val sleep: List<SleepNight> = emptyList(),
    val workouts: List<Workout> = emptyList(),
    val checkIns: List<CheckIn> = emptyList(),
    // Added with format 3.
    val programmes: List<Programme> = emptyList(),
    val programmeSlots: List<ProgrammeSlot> = emptyList(),
    val gymSessions: List<GymSession> = emptyList(),
    val sets: List<SetLog> = emptyList(),
    val exercisePrefs: List<ExercisePref> = emptyList(),
    // Added with format 4. Photo files are the decrypted JPEGs in base64, keyed by file name; the whole
    // backup is encrypted with the password.
    val photos: List<ProgressPhoto> = emptyList(),
    val photoFiles: Map<String, String> = emptyMap(),
    val coachMessages: List<CoachMessage> = emptyList(),
)

class BackupError(message: String) : Exception(message)

/**
 * Password-encrypted backup files. The password is stretched with PBKDF2 (SHA-256, 150,000 rounds) into an
 * AES-256 key, and the data is sealed with AES-GCM, which also detects a wrong password or a damaged file.
 * File layout: "FCBK1" | salt (16 bytes) | nonce (12 bytes) | ciphertext.
 */
object Backup {
    private val MAGIC = "FCBK1".toByteArray(Charsets.US_ASCII)
    private const val ROUNDS = 150_000
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun key(password: CharArray, salt: ByteArray): SecretKeySpec {
        val f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val k = f.generateSecret(PBEKeySpec(password, salt, ROUNDS, 256)).encoded
        return SecretKeySpec(k, "AES")
    }

    fun encrypt(plain: ByteArray, password: CharArray): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also { rnd.nextBytes(it) }
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        return MAGIC + salt + iv + c.doFinal(plain)
    }

    fun decrypt(file: ByteArray, password: CharArray): ByteArray {
        if (file.size < MAGIC.size + 28 || !file.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) throw BackupError("This is not a FitCoach backup file.")
        val salt = file.copyOfRange(MAGIC.size, MAGIC.size + 16)
        val iv = file.copyOfRange(MAGIC.size + 16, MAGIC.size + 28)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        return try {
            c.doFinal(file, MAGIC.size + 28, file.size - MAGIC.size - 28)
        } catch (e: AEADBadTagException) {
            throw BackupError("Wrong password, or the file is damaged.")
        }
    }

    suspend fun export(db: AppDatabase, password: CharArray, appVersion: String, photos: PhotoStore? = null): ByteArray = withContext(Dispatchers.IO) {
        val photoRows = if (photos != null) db.photos().all() else emptyList()
        val files = photoRows.mapNotNull { ph -> photos?.readJpeg(ph.file)?.let { ph.file to java.util.Base64.getEncoder().encodeToString(it) } }.toMap()
        val data = BackupData(
            exportedAt = System.currentTimeMillis(),
            appVersion = appVersion,
            profile = db.profile().get(),
            weights = db.weight().all(),
            measurements = db.measurement().all(),
            targets = db.target().all(),
            foods = db.food().all(),
            foodLogs = db.foodLog().all(),
            savedMeals = db.savedMeal().all(),
            savedMealItems = db.savedMeal().allItems(),
            water = db.water().all(),
            reminders = db.reminder().all(),
            dailyActivity = db.health().allDays(),
            sleep = db.health().allSleep(),
            workouts = db.health().allWorkouts(),
            checkIns = db.health().allCheckIns(),
            programmes = db.gym().allProgrammes(),
            programmeSlots = db.gym().allSlots(),
            gymSessions = db.gym().allSessions(),
            sets = db.gym().allSets(),
            exercisePrefs = db.gym().prefs(),
            photos = photoRows.filter { it.file in files },
            photoFiles = files,
            coachMessages = db.coach().all(),
        )
        encrypt(json.encodeToString(data).toByteArray(Charsets.UTF_8), password)
    }

    /** Reads a backup without changing anything, so a wrong password never touches the current data. */
    suspend fun read(file: ByteArray, password: CharArray): BackupData = withContext(Dispatchers.Default) {
        val plain = decrypt(file, password)
        runCatching { json.decodeFromString<BackupData>(String(plain, Charsets.UTF_8)) }
            .getOrElse { throw BackupError("The backup could not be read.") }
    }

    /** Replaces everything on this phone with the backup's contents. */
    suspend fun restore(db: AppDatabase, data: BackupData, photos: PhotoStore) = withContext(Dispatchers.IO) {
        db.clearAllTables()
        photos.deleteAll()
        // Photos are encrypted again under this phone's own key, under new file names.
        val restoredPhotos = data.photos.mapNotNull { ph ->
            data.photoFiles[ph.file]?.let { b64 -> ph.copy(file = photos.saveJpeg(java.util.Base64.getDecoder().decode(b64))) }
        }
        db.withTransaction {
            data.profile?.let { db.profile().save(it) }
            db.weight().insertAll(data.weights)
            db.measurement().insertAll(data.measurements)
            db.target().insertAll(data.targets)
            db.food().insertAll(data.foods)
            db.foodLog().insertAll(data.foodLogs)
            db.savedMeal().insertAll(data.savedMeals)
            db.savedMeal().insertItems(data.savedMealItems)
            db.water().insertAll(data.water)
            db.reminder().saveAll(data.reminders)
            db.health().saveDays(data.dailyActivity)
            db.health().saveSleep(data.sleep)
            db.health().saveWorkouts(data.workouts)
            db.health().saveCheckIns(data.checkIns)
            db.gym().insertProgrammes(data.programmes)
            db.gym().insertSlots(data.programmeSlots)
            db.gym().insertSessions(data.gymSessions)
            db.gym().insertSets(data.sets)
            db.gym().savePrefs(data.exercisePrefs)
            db.photos().insertAll(restoredPhotos)
            db.coach().insertAll(data.coachMessages)
        }
    }
}
