package com.abeernch.fitcoach.domain

import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class Readiness(val label: String, val advice: String) {
    NORMAL("Normal training", "Train as planned."),
    REDUCED("Reduced intensity", "Train, but drop a set per exercise or keep runs easy. No max efforts."),
    ACTIVE_RECOVERY("Active recovery", "Walk, easy cycling or mobility for 20 to 40 minutes. No hard sessions."),
    REST("Rest", "Take the day off training. Sleep and eat well."),
    UNKNOWN("Not enough data", "Tell the app how you feel to get a recommendation."),
}

data class RecoveryInputs(
    /** Last night's sleep in minutes, or null if the watch has none. */
    val lastSleepMin: Int?,
    /** Sleep of the nights before last night, minutes, newest last. */
    val priorSleepMin: List<Int>,
    /** Sleep start times as minutes after 18:00 (so a 01:00 bedtime is 420), recent nights. */
    val bedtimesMin: List<Int>,
    val restingHrToday: Int?,
    /** Resting heart rate on earlier days (not today), oldest first. */
    val restingHrHistory: List<Int>,
    /** Exercise minutes per day for the last 31 days, oldest first, today last. */
    val exerciseMinByDay: List<Int>,
    val energy: Int? = null,
    val soreness: Int? = null,
    val stress: Int? = null,
)

data class RecoveryResult(
    val readiness: Readiness,
    val points: Int,
    /** Each factor that moved the result, in plain words. Positive notes too. */
    val reasons: List<String>,
    /** True when sleep or resting heart rate is missing and the person has not checked in today. */
    val askHowYouFeel: Boolean,
)

/**
 * A transparent points system, not a medical score. Each factor can only lower the readiness:
 * short sleep, irregular bedtimes, resting heart rate above the person's own normal, a sudden jump in
 * training load, and how they say they feel. 0 to -1 points is normal training.
 */
object Recovery {
    fun assess(i: RecoveryInputs): RecoveryResult {
        val reasons = mutableListOf<String>()
        var pts = 0

        i.lastSleepMin?.let { s ->
            val h = s / 60.0
            when {
                s < 300 -> { pts -= 2; reasons += "Slept ${fmtH(h)}: under 5 hours." }
                s < 360 -> { pts -= 1; reasons += "Slept ${fmtH(h)}: under 6 hours." }
                s >= 420 -> reasons += "Slept ${fmtH(h)}: enough."
                else -> reasons += "Slept ${fmtH(h)}: a little short of 7 hours."
            }
        }
        val recent = i.priorSleepMin.takeLast(6) + listOfNotNull(i.lastSleepMin)
        if (recent.size >= 4 && recent.average() < 360) {
            pts -= 1; reasons += "Averaging ${fmtH(recent.average() / 60)} over the last ${recent.size} nights: sleep debt."
        }
        if (i.bedtimesMin.size >= 5) {
            val sd = sd(i.bedtimesMin.map { it.toDouble() })
            if (sd > 90) { pts -= 1; reasons += "Bedtimes vary by about ${(sd / 60).roundToOneDecimal()} hours: irregular sleep." }
        }

        val base = i.restingHrHistory.takeLast(14)
        if (i.restingHrToday != null && base.size >= 5) {
            val mean = base.average()
            val diff = i.restingHrToday - mean
            when {
                diff >= 7 -> { pts -= 2; reasons += "Resting heart rate ${i.restingHrToday}, ${diff.roundToInt()} above your normal ${mean.roundToInt()}." }
                diff >= 4 -> { pts -= 1; reasons += "Resting heart rate ${i.restingHrToday}, ${diff.roundToInt()} above your normal ${mean.roundToInt()}." }
                else -> reasons += "Resting heart rate ${i.restingHrToday}, close to your normal ${mean.roundToInt()}."
            }
        }

        // Acute (last 3 days) against chronic (the 28 days before, as a 3-day average).
        if (i.exerciseMinByDay.size >= 14) {
            val acute = i.exerciseMinByDay.takeLast(3).sum().toDouble()
            val before = i.exerciseMinByDay.dropLast(3).takeLast(28)
            val chronic3 = before.average() * 3
            if (chronic3 >= 30 && acute / chronic3 > 1.5) {
                pts -= 1; reasons += "Last 3 days: ${acute.roundToInt()} min of exercise, ${(acute / chronic3 * 100).roundToInt()}% of your usual. Load jumped."
            }
        }

        i.energy?.let {
            when (it) { 1 -> { pts -= 2; reasons += "You feel drained." }; 2 -> { pts -= 1; reasons += "You feel low on energy." } }
        }
        i.soreness?.let {
            when (it) { 5 -> { pts -= 2; reasons += "Very sore." }; 4 -> { pts -= 1; reasons += "Quite sore." } }
        }
        i.stress?.let { if (it >= 5) { pts -= 1; reasons += "High stress." } }

        val checkedIn = i.energy != null
        val noWatch = i.lastSleepMin == null && i.restingHrToday == null
        val readiness = when {
            noWatch && !checkedIn -> Readiness.UNKNOWN
            pts >= -1 -> Readiness.NORMAL
            pts >= -3 -> Readiness.REDUCED
            pts >= -5 -> Readiness.ACTIVE_RECOVERY
            else -> Readiness.REST
        }
        val ask = !checkedIn && (i.lastSleepMin == null || i.restingHrToday == null)
        return RecoveryResult(readiness, pts, reasons, ask)
    }

    private fun sd(v: List<Double>): Double {
        val m = v.average()
        return sqrt(v.sumOf { (it - m) * (it - m) } / v.size)
    }

    private fun fmtH(h: Double): String {
        val total = (h * 60).roundToInt()
        return "${total / 60} h ${"%02d".format(total % 60)} min"
    }

    private fun Double.roundToOneDecimal() = "%.1f".format(java.util.Locale.US, this)
}

object HeartZones {
    /** Tanaka estimate of maximum heart rate, used when the person has not given theirs. */
    fun estimatedMax(age: Int): Int = (208 - 0.7 * age).roundToInt()

    /**
     * Minutes in zones 1 to 5 (50-60, 60-70, 70-80, 80-90, 90+ % of max). Each sample counts until the next
     * one, at most 2 minutes, so gaps in recording are not filled in. [samples] are (epoch seconds, bpm).
     */
    fun minutes(samples: List<Pair<Long, Int>>, maxHr: Int): List<Double> {
        val z = DoubleArray(5)
        val s = samples.sortedBy { it.first }
        for (k in s.indices) {
            val next = if (k + 1 < s.size) s[k + 1].first else s[k].first + 5
            val dt = (next - s[k].first).coerceIn(0, 120) / 60.0
            val pct = s[k].second.toDouble() / maxHr
            val zone = when {
                pct >= 0.9 -> 4
                pct >= 0.8 -> 3
                pct >= 0.7 -> 2
                pct >= 0.6 -> 1
                pct >= 0.5 -> 0
                else -> -1
            }
            if (zone >= 0) z[zone] += dt
        }
        return z.toList()
    }
}

object Steps {
    /**
     * Daily step target: 10% above the recent average, rounded to 500, kept between 7,000 and 12,000,
     * so it nudges up without jumping. Uses the onboarding answer until there are 7 days of watch data.
     */
    fun target(recentDailySteps: List<Long>, onboardingAvg: Int): Int {
        val base = if (recentDailySteps.size >= 7) recentDailySteps.average() else onboardingAvg.toDouble()
        val t = (base * 1.1 / 500).roundToInt() * 500
        return t.coerceIn(7000, 12000)
    }
}
