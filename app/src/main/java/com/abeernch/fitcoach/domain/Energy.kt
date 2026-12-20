package com.abeernch.fitcoach.domain

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Sex(val label: String) { MALE("Male"), FEMALE("Female") }

/**
 * Daily life outside planned training. Planned gym sessions and runs are added separately
 * (see [EnergyInputs]), so they are never counted twice.
 * The factors are the low end of the usual activity multipliers, because exercise is not in them.
 */
enum class Lifestyle(val label: String, val detail: String, val factor: Double) {
    DESK("Mostly sitting", "Desk job, under 5,000 steps", 1.20),
    LIGHT("Lightly active", "Some walking, 5,000 to 8,000 steps", 1.30),
    ACTIVE("On my feet", "Walking a lot, 8,000 to 12,000 steps", 1.40),
    VERY_ACTIVE("Physical work", "Manual work or over 12,000 steps", 1.55);

    companion object {
        /** Picks the lifestyle that matches an average daily step count. */
        fun fromSteps(steps: Int): Lifestyle = when {
            steps < 5000 -> DESK
            steps < 8000 -> LIGHT
            steps < 12000 -> ACTIVE
            else -> VERY_ACTIVE
        }
    }
}

data class EnergyInputs(
    val sex: Sex,
    val ageYears: Int,
    val heightCm: Double,
    val weightKg: Double,
    val lifestyle: Lifestyle,
    /** Planned strength sessions per week and their length. */
    val gymSessionsPerWeek: Int,
    val gymMinutes: Int,
    /** Planned running distance per week. */
    val runKmPerWeek: Double,
)

data class EnergyEstimate(
    val bmr: Int,
    /** BMR times the lifestyle factor: what a normal day costs without training. */
    val baseline: Int,
    /** Planned training, averaged over the week, net of the resting energy already in [baseline]. */
    val trainingPerDay: Int,
    val tdee: Int,
)

object Energy {
    /** Mifflin-St Jeor resting energy, kcal per day. */
    fun bmrMifflin(sex: Sex, ageYears: Int, heightCm: Double, weightKg: Double): Double {
        val base = 10.0 * weightKg + 6.25 * heightCm - 5.0 * ageYears
        return if (sex == Sex.MALE) base + 5.0 else base - 161.0
    }

    /** Katch-McArdle resting energy from lean mass, used only for comparison when body fat is known. */
    fun bmrKatch(weightKg: Double, bodyFatPct: Double): Double =
        370.0 + 21.6 * weightKg * (1.0 - bodyFatPct / 100.0)

    /**
     * Net energy of a resistance session: MET 5.0 (moderate to vigorous lifting with rests)
     * minus the 1 MET already counted as resting energy.
     */
    fun gymSessionKcal(weightKg: Double, minutes: Int): Double = (5.0 - 1.0) * weightKg * minutes / 60.0

    /** Net running cost is close to 0.9 kcal per kg per km at any easy-to-moderate pace. */
    fun runKcal(weightKg: Double, km: Double): Double = 0.9 * weightKg * km

    fun estimate(i: EnergyInputs): EnergyEstimate {
        val bmr = bmrMifflin(i.sex, i.ageYears, i.heightCm, i.weightKg)
        val baseline = bmr * i.lifestyle.factor
        val weekly = i.gymSessionsPerWeek * gymSessionKcal(i.weightKg, i.gymMinutes) +
            runKcal(i.weightKg, i.runKmPerWeek)
        val perDay = weekly / 7.0
        return EnergyEstimate(
            bmr = bmr.roundToInt(),
            baseline = baseline.roundToInt(),
            trainingPerDay = perDay.roundToInt(),
            tdee = (baseline + perDay).roundToInt(),
        )
    }

    /**
     * US Navy circumference estimate of body fat (centimetres). Returns null when the
     * measurements cannot give a sensible answer. It is an estimate, typically within 3 to 4 points.
     */
    fun navyBodyFat(sex: Sex, heightCm: Double, neckCm: Double, waistCm: Double, hipsCm: Double?): Double? {
        val value = if (sex == Sex.MALE) {
            val d = waistCm - neckCm
            if (d <= 0) return null
            495.0 / (1.0324 - 0.19077 * log10(d) + 0.15456 * log10(heightCm)) - 450.0
        } else {
            val h = hipsCm ?: return null
            val d = waistCm + h - neckCm
            if (d <= 0) return null
            495.0 / (1.29579 - 0.35004 * log10(d) + 0.22100 * log10(heightCm)) - 450.0
        }
        return if (value in 2.0..70.0) value else null
    }
}

/** Energy in one kilogram of body weight lost during a diet (mostly fat, some water and lean tissue). */
const val KCAL_PER_KG = 7700.0

data class GoalInputs(
    val sex: Sex,
    val currentKg: Double,
    val targetKg: Double,
    val weeks: Int,
    val tdee: Int,
)

data class GoalPlan(
    /** Loss per week the person asked for, kg. */
    val requestedKgPerWeek: Double,
    /** Loss per week the plan actually uses after the safety limits, kg. */
    val plannedKgPerWeek: Double,
    val deficit: Int,
    val calories: Int,
    /** Weeks the planned rate needs to reach the target. */
    val weeksNeeded: Int,
    /** Why the plan differs from the request, if it does. Empty when the request fits. */
    val limits: List<String>,
)

object Goals {
    /** Upper safe rate: 1% of body weight per week. Faster than this costs more muscle. */
    const val MAX_PCT_PER_WEEK = 0.01
    /** The deficit never takes more than this share of daily expenditure. */
    const val MAX_DEFICIT_SHARE = 0.25
    const val MAX_DEFICIT_KCAL = 1000

    fun calorieFloor(sex: Sex) = if (sex == Sex.MALE) 1500 else 1200

    fun plan(g: GoalInputs): GoalPlan {
        val toLose = max(0.0, g.currentKg - g.targetKg)
        val weeks = max(1, g.weeks)
        val requested = toLose / weeks
        val limits = mutableListOf<String>()

        var rate = requested
        val maxRate = g.currentKg * MAX_PCT_PER_WEEK
        if (rate > maxRate) {
            rate = maxRate
            limits += "Capped at 1%% of body weight per week (%.2f kg) to protect muscle.".format(java.util.Locale.US, maxRate)
        }
        var deficit = rate * KCAL_PER_KG / 7.0
        val maxDeficit = min(g.tdee * MAX_DEFICIT_SHARE, MAX_DEFICIT_KCAL.toDouble())
        if (deficit > maxDeficit) {
            deficit = maxDeficit
            limits += "Deficit capped at ${maxDeficit.roundToInt()} kcal (a quarter of daily expenditure, at most 1,000)."
        }
        var calories = g.tdee - deficit
        val floor = calorieFloor(g.sex)
        if (calories < floor) {
            calories = floor.toDouble()
            deficit = max(0.0, g.tdee - calories)
            limits += "Intake kept at or above $floor kcal."
        }
        val planned = deficit * 7.0 / KCAL_PER_KG
        val weeksNeeded = if (toLose == 0.0) 0 else if (planned <= 0.0) Int.MAX_VALUE
        else kotlin.math.ceil(toLose / planned).toInt()

        return GoalPlan(
            requestedKgPerWeek = requested,
            plannedKgPerWeek = planned,
            deficit = deficit.roundToInt(),
            calories = calories.roundToInt(),
            weeksNeeded = weeksNeeded,
            limits = limits,
        )
    }
}

data class Macros(
    val calories: Int,
    val proteinG: Int,
    val fatG: Int,
    val carbsG: Int,
    val fibreG: Int,
    val waterMl: Int,
    val basis: List<String>,
)

object MacroPlanner {
    /**
     * Protein 2.0 g per kg of target weight (within the 1.6 to 2.4 g/kg range used to keep muscle in a
     * deficit; target weight avoids inflating it by body fat). Fat 25% of calories, at least 0.6 g/kg of
     * target weight. Carbohydrate gets the rest. Fibre 14 g per 1,000 kcal. Water 35 ml per kg.
     */
    fun plan(calories: Int, currentKg: Double, targetKg: Double): Macros {
        val protein = (2.0 * targetKg).roundToInt()
        val fatFromShare = calories * 0.25 / 9.0
        val fat = max(fatFromShare, 0.6 * targetKg).roundToInt()
        val carbKcal = calories - protein * 4 - fat * 9
        val carbs = max(0, (carbKcal / 4.0).roundToInt())
        val fibre = max(25, (calories / 1000.0 * 14.0).roundToInt())
        val water = (35.0 * currentKg / 50.0).roundToInt() * 50
        return Macros(
            calories = calories,
            proteinG = protein,
            fatG = fat,
            carbsG = carbs,
            fibreG = fibre,
            waterMl = water,
            basis = listOf(
                "Protein: 2.0 g per kg of target weight (${"%.1f".format(targetKg)} kg).",
                "Fat: 25% of calories, at least 0.6 g per kg of target weight.",
                "Carbohydrate: the calories left after protein and fat.",
                "Fibre: 14 g per 1,000 kcal.",
                "Water: 35 ml per kg of current weight, more on training days.",
            ),
        )
    }
}
