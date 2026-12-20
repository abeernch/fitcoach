package com.abeernch.fitcoach.data

import androidx.room.withTransaction
import com.abeernch.fitcoach.domain.DayWeight
import com.abeernch.fitcoach.domain.Energy
import com.abeernch.fitcoach.domain.EnergyEstimate
import com.abeernch.fitcoach.domain.EnergyInputs
import com.abeernch.fitcoach.domain.GoalInputs
import com.abeernch.fitcoach.domain.GoalPlan
import com.abeernch.fitcoach.domain.Goals
import com.abeernch.fitcoach.domain.Lifestyle
import com.abeernch.fitcoach.domain.MacroPlanner
import com.abeernch.fitcoach.domain.Macros
import com.abeernch.fitcoach.domain.Sex
import com.abeernch.fitcoach.domain.Trend
import com.abeernch.fitcoach.domain.TrendPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.max

/** Everything the targets screen needs to show a plan and explain it. */
data class PlanSummary(
    val currentKg: Double,
    val weeksLeft: Int,
    val energy: EnergyEstimate,
    val goal: GoalPlan,
    val macros: Macros,
)

fun today(): Long = LocalDate.now().toEpochDay()

fun Profile.ageYears(): Int = LocalDate.now().year - birthYear

fun Profile.sexEnum(): Sex = runCatching { Sex.valueOf(sex) }.getOrDefault(Sex.MALE)

fun Profile.lifestyleEnum(): Lifestyle = runCatching { Lifestyle.valueOf(lifestyle) }.getOrDefault(Lifestyle.DESK)

fun Int.dayCount(): Int = Integer.bitCount(this and 0x7F)

fun String.splitList(): List<String> = split("|").map { it.trim() }.filter { it.isNotEmpty() }

fun List<String>.joinList(): String = joinToString("|")

object Planner {
    /** Builds the plan for a profile at a given current weight. Pure: used by onboarding before saving. */
    fun plan(p: Profile, currentKg: Double, onDay: Long = today()): PlanSummary {
        val weeksGone = if (p.startDay > 0) ((onDay - p.startDay) / 7).toInt() else 0
        val weeksLeft = max(1, p.timelineWeeks - weeksGone)
        val energy = Energy.estimate(
            EnergyInputs(
                sex = p.sexEnum(),
                ageYears = p.ageYears(),
                heightCm = p.heightCm,
                weightKg = currentKg,
                lifestyle = p.lifestyleEnum(),
                gymSessionsPerWeek = p.gymDays.dayCount(),
                gymMinutes = p.gymMinutes,
                runKmPerWeek = p.runKmPerWeek,
            )
        )
        val goal = Goals.plan(GoalInputs(p.sexEnum(), currentKg, p.targetWeightKg, weeksLeft, energy.tdee))
        val macros = MacroPlanner.plan(goal.calories, currentKg, p.targetWeightKg)
        return PlanSummary(currentKg, weeksLeft, energy, goal, macros)
    }
}

class Repository(private val db: AppDatabase) {
    val profile: Flow<Profile?> = db.profile().observe()
    val weights: Flow<List<WeightEntry>> = db.weight().observeAll()
    val measurements: Flow<List<Measurement>> = db.measurement().observeAll()
    val currentTarget: Flow<NutritionTarget?> = db.target().observeCurrent()
    val targetHistory: Flow<List<NutritionTarget>> = db.target().observeHistory()

    /** Smoothed weight from all weigh-ins. */
    fun trendOf(entries: List<WeightEntry>): List<TrendPoint> =
        Trend.smooth(entries.map { DayWeight(it.day, it.kg) })

    /** Latest smoothed weight, or the starting weight before any weigh-in. */
    suspend fun currentWeight(p: Profile): Double =
        trendOf(db.weight().all()).lastOrNull()?.trend ?: p.startWeightKg

    /** First save at the end of onboarding: profile, the starting weigh-in and the first targets. */
    suspend fun completeOnboarding(p: Profile, bodyMeasurement: Measurement?) {
        val now = System.currentTimeMillis()
        val day = today()
        val saved = p.copy(onboarded = true, startDay = if (p.startDay > 0) p.startDay else day, updatedAt = now)
        db.withTransaction {
            db.profile().save(saved)
            if (db.weight().all().isEmpty()) {
                db.weight().insert(WeightEntry(day = day, kg = p.startWeightKg, at = now, note = "Starting weight"))
            }
            if (bodyMeasurement != null) db.measurement().insert(bodyMeasurement.copy(day = day))
        }
        recalculate(saved, "Initial targets from onboarding")
    }

    /** Saves an edited profile and works the targets out again. */
    suspend fun updateProfile(p: Profile) {
        val saved = p.copy(updatedAt = System.currentTimeMillis())
        db.profile().save(saved)
        recalculate(saved, "Profile or goals edited")
    }

    suspend fun setMetric(metric: Boolean) {
        val p = db.profile().get() ?: return
        db.profile().save(p.copy(metric = metric))
    }

    suspend fun recalculate(p: Profile, reason: String): NutritionTarget {
        val plan = Planner.plan(p, currentWeight(p))
        val t = NutritionTarget(
            fromDay = today(),
            calories = plan.macros.calories,
            proteinG = plan.macros.proteinG,
            carbsG = plan.macros.carbsG,
            fatG = plan.macros.fatG,
            fibreG = plan.macros.fibreG,
            waterMl = plan.macros.waterMl,
            bmr = plan.energy.bmr,
            tdee = plan.energy.tdee,
            deficit = plan.goal.deficit,
            reason = reason,
            at = System.currentTimeMillis(),
        )
        db.target().insert(t)
        return t
    }

    suspend fun addWeight(kg: Double, day: Long = today(), note: String = "") {
        db.weight().insert(WeightEntry(day = day, kg = kg, at = System.currentTimeMillis(), note = note))
    }

    suspend fun deleteWeight(w: WeightEntry) = db.weight().delete(w)

    suspend fun addMeasurement(m: Measurement) {
        db.measurement().insert(m)
    }

    suspend fun deleteMeasurement(m: Measurement) = db.measurement().delete(m)

    /** Deletes every record in the app. Nothing can be recovered afterwards. */
    suspend fun deleteEverything() {
        withContext(Dispatchers.IO) { db.clearAllTables() }
        // The shipped foods are part of the app, not personal data: put them back.
        db.food().insertAll(builtinFoods())
    }

    /**
     * Emulator test build only: four weeks of weigh-ins marked "demo", so the charts and the trend can
     * be checked. Never called in the build installed on the phone.
     */
    suspend fun seedDemoWeights(startKg: Double) {
        val now = System.currentTimeMillis()
        val end = today()
        val wobble = doubleArrayOf(0.4, -0.3, 0.1, 0.6, -0.5, 0.2, -0.1)
        for (i in 28 downTo 1) {
            val kg = startKg - (28 - i) * 0.09 + wobble[i % 7]
            db.weight().insert(
                WeightEntry(day = end - i, kg = kg, at = now - i * 86_400_000L, source = "demo", externalId = "demo-$i", note = "Demo data")
            )
        }
    }
}
