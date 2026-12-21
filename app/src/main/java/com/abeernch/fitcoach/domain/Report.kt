package com.abeernch.fitcoach.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ReportKind(val label: String) { WEEK("Weekly"), MONTH("Monthly") }

/** Days [start]..[end] inclusive (epoch days). [complete] is false for the period still running. */
data class Period(val kind: ReportKind, val start: Long, val end: Long, val label: String, val complete: Boolean) {
    val days: Int get() = (end - start + 1).toInt()
}

object Periods {
    private val DAY = DateTimeFormatter.ofPattern("d MMM", Locale.US)
    private val DAY_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)
    private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

    /** Weeks run Monday to Sunday. Offset 0 is this week up to today, -1 last week, and so on. */
    fun week(offset: Int, today: LocalDate): Period {
        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong()).plusWeeks(offset.toLong())
        val sunday = monday.plusDays(6)
        val end = if (sunday.isAfter(today)) today else sunday
        return Period(ReportKind.WEEK, monday.toEpochDay(), end.toEpochDay(), "${monday.format(DAY)} to ${sunday.format(DAY_YEAR)}", !sunday.isAfter(today))
    }

    fun month(offset: Int, today: LocalDate): Period {
        val first = today.withDayOfMonth(1).plusMonths(offset.toLong())
        val last = first.plusMonths(1).minusDays(1)
        val end = if (last.isAfter(today)) today else last
        return Period(ReportKind.MONTH, first.toEpochDay(), end.toEpochDay(), first.format(MONTH), !last.isAfter(today))
    }

    fun of(kind: ReportKind, offset: Int, today: LocalDate) = if (kind == ReportKind.WEEK) week(offset, today) else month(offset, today)
}

/** A new best estimated 1-rep max on an exercise, compared with every session before the period. */
data class PersonalBest(val name: String, val before: Double, val now: Double)

/** Everything a report says about one period. Null = no data for that line. */
data class ReportStats(
    val days: Int,
    val weightStart: Double? = null,
    val weightEnd: Double? = null,
    val weighIns: Int = 0,
    val loggedDays: Int = 0,
    val avgKcal: Double? = null,
    val targetKcal: Int? = null,
    val avgProtein: Double? = null,
    val targetProtein: Int? = null,
    val kcalOnTargetDays: Int = 0,
    val proteinHitDays: Int = 0,
    val avgFibre: Double? = null,
    val targetFibre: Int? = null,
    val avgWaterMl: Double? = null,
    val targetWaterMl: Int? = null,
    val impliedTdee: Double? = null,
    val gymDone: Int = 0,
    val gymPlanned: Int = 0,
    val sets: Int = 0,
    val volumeKg: Double = 0.0,
    val bests: List<PersonalBest> = emptyList(),
    val runs: Int = 0,
    val runKm: Double = 0.0,
    val runMin: Int = 0,
    val runsPlanned: Int = 0,
    val avgSteps: Double? = null,
    val stepDays: Int = 0,
    val avgSleepH: Double? = null,
    val sleepNights: Int = 0,
    val avgRestingHr: Double? = null,
    val waistStart: Double? = null,
    val waistEnd: Double? = null,
) {
    val weightChange: Double? get() = if (weightStart != null && weightEnd != null) weightEnd - weightStart else null
    val waistChange: Double? get() = if (waistStart != null && waistEnd != null) waistEnd - waistStart else null
}

/**
 * Plain rules that turn the numbers into what went well and what to work on. Every line names the
 * number behind it, so the person can see why it was said.
 */
object ReportRules {
    fun highlights(s: ReportStats, prev: ReportStats?, plannedKgPerWeek: Double): List<String> {
        val out = mutableListOf<String>()
        s.weightChange?.let { d ->
            if (d < -0.05) {
                // A weekly rate from fewer than 7 days is mostly water and noise, so it is only given for a full week or more.
                out += if (s.days < 7) "Trend weight down ${f2(abs(d))} kg so far." else {
                    val perWeek = d / s.days * 7
                    "Trend weight down ${f2(abs(d))} kg (${f2(abs(perWeek))} kg a week" +
                        if (plannedKgPerWeek > 0 && abs(perWeek) >= plannedKgPerWeek * 0.8) ", on plan)." else ")."
                }
            }
        }
        if (s.avgKcal != null && s.targetKcal != null && s.loggedDays >= s.days / 2 && abs(s.avgKcal - s.targetKcal) <= s.targetKcal * 0.05) {
            out += "Calories averaged ${n(s.avgKcal)}, within 5% of the ${n(s.targetKcal.toDouble())} target."
        }
        if (s.avgProtein != null && s.targetProtein != null && s.avgProtein >= s.targetProtein * 0.95) {
            out += "Protein averaged ${s.avgProtein.roundToInt()} g, at target."
        }
        if (s.gymPlanned > 0 && s.gymDone >= s.gymPlanned) out += "All ${s.gymPlanned} gym sessions done."
        s.bests.take(3).forEach { out += "New best on ${it.name}: estimated 1-rep max ${f1(it.now)} kg (was ${f1(it.before)})." }
        if (s.runKm > 0) out += "Ran ${f1(s.runKm)} km in ${s.runs} run${if (s.runs == 1) "" else "s"}."
        if (s.waistChange != null && s.waistChange!! <= -0.5) out += "Waist down ${f1(abs(s.waistChange!!))} cm."
        if (s.avgSleepH != null && s.avgSleepH >= 7.0) out += "Sleep averaged ${f1(s.avgSleepH)} hours."
        if (prev?.avgSteps != null && s.avgSteps != null && s.avgSteps > prev.avgSteps * 1.1) {
            out += "Steps up to ${n(s.avgSteps)} a day from ${n(prev.avgSteps)}."
        }
        return out
    }

    fun focus(s: ReportStats, prev: ReportStats?, plannedKgPerWeek: Double): List<String> {
        val out = mutableListOf<String>()
        if (s.loggedDays < s.days * 0.7) {
            out += "Food was logged on ${s.loggedDays} of ${s.days} days. Full logging is what makes the targets and the coach accurate."
        }
        if (s.avgProtein != null && s.targetProtein != null && s.avgProtein < s.targetProtein * 0.85) {
            out += "Protein averaged ${s.avgProtein.roundToInt()} g of ${s.targetProtein} g. Put a protein food in every meal: eggs, chicken, fish, daal with dahi, Greek yogurt."
        }
        if (s.avgKcal != null && s.targetKcal != null && s.loggedDays >= 3 && s.avgKcal > s.targetKcal * 1.1) {
            out += "Calories averaged ${n(s.avgKcal)}, ${n(s.avgKcal - s.targetKcal)} over target. Check oil and ghee in curries and the snacks between meals."
        }
        s.weightChange?.let { d ->
            val perWeek = d / s.days * 7
            if (plannedKgPerWeek > 0 && s.days >= 7 && perWeek > -plannedKgPerWeek * 0.5) {
                out += "Trend weight moved ${sign(d)}${f2(abs(d))} kg, slower than the plan's ${f2(plannedKgPerWeek)} kg a week. Water and salt can hide a week; two weeks in a row is a signal."
            }
        }
        if (s.gymPlanned > 0 && s.gymDone < s.gymPlanned) out += "${s.gymDone} of ${s.gymPlanned} planned gym sessions done."
        if (s.avgSleepH != null && s.avgSleepH < 7.0) out += "Sleep averaged ${f1(s.avgSleepH)} hours. Under 7 makes hunger and recovery harder: aim for a fixed bedtime."
        if (prev?.avgSteps != null && s.avgSteps != null && s.avgSteps < prev.avgSteps * 0.85) {
            out += "Steps fell to ${n(s.avgSteps)} a day from ${n(prev.avgSteps)}."
        }
        if (s.avgWaterMl != null && s.targetWaterMl != null && s.avgWaterMl < s.targetWaterMl * 0.7) {
            out += "Water averaged ${f1(s.avgWaterMl / 1000)} L of ${f1(s.targetWaterMl / 1000.0)} L."
        }
        return out.take(4)
    }

    private fun n(v: Double) = Units.thousands(v.roundToInt())
    private fun f1(v: Double) = "%.1f".format(Locale.US, v)
    private fun f2(v: Double) = "%.2f".format(Locale.US, v)
    private fun sign(v: Double) = if (v < 0) "−" else "+"
}
