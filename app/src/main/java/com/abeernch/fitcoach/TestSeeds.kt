package com.abeernch.fitcoach

import com.abeernch.fitcoach.data.FoodLog
import com.abeernch.fitcoach.data.Measurement
import com.abeernch.fitcoach.data.Meal
import com.abeernch.fitcoach.data.Pose
import com.abeernch.fitcoach.data.ProgressPhoto
import com.abeernch.fitcoach.data.WaterLog
import com.abeernch.fitcoach.data.today
import com.abeernch.fitcoach.ui.progress.testBody

/**
 * Emulator test build only (called from launch options that exist only when TEST_HOOKS is on). Every row
 * written here is named as test data, so it is never mistaken for real data.
 */
object TestSeeds {
    /** Front and side photos four weeks ago and today, so the comparison has two dates. */
    suspend fun photos(app: FitApp) {
        if (!BuildConfig.TEST_HOOKS) return
        val t = today()
        for ((day, width) in listOf(t - 28 to 1.2f, t to 1.0f)) {
            for (pose in listOf(Pose.FRONT, Pose.SIDE)) {
                val name = app.photos.save(testBody(pose, width))
                app.db.photos().insert(ProgressPhoto(day = day, pose = pose.name, file = name, at = System.currentTimeMillis(), note = "Test data"))
            }
        }
    }

    /**
     * Three weeks of daily food totals (2,700 kcal, labelled "Test day"), water, two tape measurements, and the
     * targets moved back 21 days, so the target check and the reports have a history to work from.
     */
    suspend fun history(app: FitApp) {
        if (!BuildConfig.TEST_HOOKS) return
        val db = app.db
        val t = today()
        val now = System.currentTimeMillis()
        val logs = (1..21).map { i ->
            FoodLog(
                day = t - i, meal = Meal.LUNCH.name, name = "Test day (demo data)", grams = 1000.0, kcal = 2700.0, protein = 180.0,
                carbs = 250.0, fat = 75.0, fibre = 28.0, method = "quick", estimated = false, at = now - i * 86_400_000L,
            )
        }
        db.foodLog().insertAll(logs)
        db.water().insertAll((1..21).map { i -> WaterLog(day = t - i, ml = 2500, at = now - i * 86_400_000L) })
        db.measurement().insert(Measurement(day = t - 28, waist = 108.0, neck = 42.0, chest = 116.0, hips = 112.0, note = "Test data"))
        db.measurement().insert(Measurement(day = t - 1, waist = 105.5, neck = 41.5, chest = 114.0, hips = 110.0, note = "Test data"))
        db.target().shiftBack(21)
    }

    /**
     * Makes a backup with photos in memory, reads it back and restores it, then checks that every count
     * matches and every photo decrypts under the phone's key. The result goes to the log for the test.
     */
    suspend fun backupRoundTrip(app: FitApp): String {
        if (!BuildConfig.TEST_HOOKS) return "not a test build"
        val db = app.db
        suspend fun counts() = listOf(db.weight().all().size, db.foodLog().all().size, db.photos().all().size, db.coach().all().size, db.gym().allSets().size, db.measurement().all().size)
        val before = counts()
        val bytes = com.abeernch.fitcoach.backup.Backup.export(db, "roundtrip-pass".toCharArray(), "test", app.photos)
        val data = com.abeernch.fitcoach.backup.Backup.read(bytes, "roundtrip-pass".toCharArray())
        com.abeernch.fitcoach.backup.Backup.restore(db, data, app.photos)
        val after = counts()
        val readable = db.photos().all().all { app.photos.readJpeg(it.file) != null }
        val ok = before == after && readable && before[2] > 0
        return "backup roundtrip ${if (ok) "ok" else "FAILED"} size=${bytes.size / 1024}KB before=$before after=$after photosReadable=$readable"
    }
}
