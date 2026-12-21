package com.abeernch.fitcoach.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class AdaptiveInputs(
    val sex: Sex,
    val currentKg: Double,
    val targetKg: Double,
    val weeksLeft: Int,
    /** Mifflin-St Jeor expenditure (with lifestyle and planned training) at the current trend weight. */
    val formulaTdee: Int,
    val currentCalories: Int,
    /** Logged calories for each day in the window that has any food logged. */
    val loggedKcal: List<Double>,
    val windowDays: Int,
    val weighIns: Int,
    /** Weight trend over the window, kg per week (negative = losing). */
    val weeklyRateKg: Double?,
)

data class AdaptiveProposal(
    val calories: Int,
    val change: Int,
    /** True when the person's own intake and weight trend were used, false for a weight-only update. */
    val basedOnData: Boolean,
    val impliedTdee: Int?,
    val formulaTdee: Int,
    val usedTdee: Int,
    val plannedKgPerWeek: Double,
    val reasons: List<String>,
)

/**
 * Adjusts the calorie target from what actually happened.
 *
 * Energy balance: intake − expenditure = stored energy. Over a few weeks the stored energy shows up as the
 * weight trend, at about 7,700 kcal per kg. So expenditure ≈ average intake − (trend kg per week × 7,700 / 7).
 * Example: eating 2,300 a day while the trend falls 0.5 kg a week means burning about 2,300 + 550 = 2,850.
 *
 * That "implied" figure is only as good as the logging, so it is used only with at least 14 full days of
 * food (days under 800 kcal count as incomplete and are left out) and 8 weigh-ins in the 21 days. It is kept
 * within 20% of the formula estimate and averaged with it, so one odd week cannot swing the target. The
 * new target then goes through the same safety limits as the first plan (1% a week, a quarter of
 * expenditure, the calorie floor), and moves at most 200 kcal per check.
 *
 * Without enough data, the target is still updated as the weight trend falls, because a lighter body
 * burns less: that is the formula at the new weight.
 */
object Adaptive {
    const val MIN_LOGGED_DAYS = 14
    const val MIN_WEIGH_INS = 8
    const val MIN_DAY_KCAL = 800.0
    const val MAX_STEP = 200
    const val MIN_CHANGE = 75
    const val WINDOW = 21

    fun evaluate(i: AdaptiveInputs): AdaptiveProposal? {
        val full = i.loggedKcal.filter { it >= MIN_DAY_KCAL }
        val rate = i.weeklyRateKg
        val enough = full.size >= MIN_LOGGED_DAYS && i.weighIns >= MIN_WEIGH_INS && rate != null
        val reasons = mutableListOf<String>()
        var implied: Double? = null
        val used: Double
        if (enough) {
            val avg = full.average()
            val imp = avg - rate!! * KCAL_PER_KG / 7.0
            implied = imp
            val low = i.formulaTdee * 0.8
            val high = i.formulaTdee * 1.2
            val clamped = imp.coerceIn(low, high)
            used = (i.formulaTdee + clamped) / 2.0
            reasons += "In the last ${i.windowDays} days you logged ${full.size} full days averaging ${k(avg)} kcal, " +
                "and your weight trend ${if (rate <= 0) "fell" else "rose"} ${kg(abs(rate))} kg a week."
            reasons += "So you burn about ${k(imp)} kcal a day (${k(avg)} ${if (rate <= 0) "+" else "−"} ${k(abs(rate) * KCAL_PER_KG / 7.0)} from the weight change)."
            if (imp != clamped) {
                reasons += "That is more than 20% from the formula's ${k(i.formulaTdee.toDouble())}, which usually means missed log entries or water swings, so it was limited to ${k(clamped)}."
            }
            reasons += "The target uses the average of your data and the formula: ${k(used)} kcal."
        } else {
            used = i.formulaTdee.toDouble()
            reasons += "At your trend weight of ${kg(i.currentKg)} kg the formula gives ${k(used)} kcal a day."
            reasons += "Log food on ${MIN_LOGGED_DAYS}+ days and weigh in ${MIN_WEIGH_INS}+ times in ${WINDOW} days and the target will follow your own data instead " +
                "(now ${full.size} full days, ${i.weighIns} weigh-ins)."
        }
        val plan = Goals.plan(GoalInputs(i.sex, i.currentKg, i.targetKg, i.weeksLeft, used.roundToInt()))
        val wanted = plan.calories - i.currentCalories
        val step = wanted.coerceIn(-MAX_STEP, MAX_STEP)
        if (abs(step) < MIN_CHANGE) return null
        val calories = max(i.currentCalories + step, Goals.calorieFloor(i.sex))
        val change = calories - i.currentCalories
        if (abs(change) < MIN_CHANGE) return null
        reasons += "Your plan aims for ${kg(plan.plannedKgPerWeek)} kg a week, a deficit of ${plan.deficit} kcal, so the target becomes " +
            "${k(calories.toDouble())} kcal (${if (change > 0) "+" else "−"}${abs(change)})."
        if (step != wanted) reasons += "Changes are limited to $MAX_STEP kcal at a time; the next check can move it further."
        return AdaptiveProposal(
            calories = calories,
            change = change,
            basedOnData = enough,
            impliedTdee = implied?.roundToInt(),
            formulaTdee = i.formulaTdee,
            usedTdee = used.roundToInt(),
            plannedKgPerWeek = plan.plannedKgPerWeek,
            reasons = reasons,
        )
    }

    private fun k(v: Double) = Units.thousands(v.roundToInt())
    private fun kg(v: Double) = "%.2f".format(Locale.US, v).trimEnd('0').trimEnd('.')
}
