package com.abeernch.fitcoach.domain

import kotlin.math.pow
import kotlin.math.roundToInt

/** Seconds per kilometre, as a range. */
data class PaceRange(val fast: Int, val slow: Int) {
    fun text(): String = if (fast == slow) pace(fast) else "${pace(fast)} to ${pace(slow)}"
    companion object {
        fun pace(secPerKm: Int) = "%d:%02d /km".format(secPerKm / 60, secPerKm % 60)
    }
}

data class Paces(val easy: PaceRange, val threshold: PaceRange, val interval: PaceRange, val long: PaceRange)

enum class RunType(val label: String) { EASY("Easy run"), QUALITY_TEMPO("Tempo run"), QUALITY_INTERVALS("Intervals"), LONG("Long run") }

data class RunPlan(val weekday: Int, val type: RunType, val km: Double, val detail: String, val pace: PaceRange)

data class RunWeek(val week: Int, val totalKm: Double, val cutBack: Boolean, val runs: List<RunPlan>)

/**
 * Running paces and the weekly plan, from a recent 5K time.
 *
 * Paces scale the 5K pace by ratios that match Jack Daniels' training tables closely for 5K times of
 * 20 to 40 minutes: easy 1.22 to 1.32 times 5K pace, threshold (tempo) about 1.06, intervals about 0.98.
 * Race predictions use Riegel's formula T2 = T1 × (D2/D1)^1.06, which assumes training for that distance.
 *
 * Weekly distance starts from what the person runs now (at least 8 km), grows about 10% a week, and every
 * 4th week drops back 20% to absorb the training. The long run is about a third to 40% of the week, the
 * quality run about a quarter, the rest easy. Quality alternates between tempo and intervals.
 */
object Running {
    fun paces(fiveKSeconds: Int): Paces {
        val p5 = fiveKSeconds / 5.0
        fun r(k: Double) = (p5 * k).roundToInt()
        return Paces(
            easy = PaceRange(r(1.22), r(1.32)),
            threshold = PaceRange(r(1.05), r(1.08)),
            interval = PaceRange(r(0.97), r(0.99)),
            long = PaceRange(r(1.24), r(1.35)),
        )
    }

    fun predict(fiveKSeconds: Int, km: Double): Int = (fiveKSeconds * (km / 5.0).pow(1.06)).roundToInt()

    fun clock(sec: Int): String = if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60) else "%d:%02d".format(sec / 60, sec % 60)

    fun weeklyKm(startKm: Double, week: Int): Double {
        var km = startKm.coerceAtLeast(8.0)
        for (w in 1 until week) if (w % 4 != 0) km *= 1.10
        val cut = week % 4 == 0
        return ((if (cut) km * 0.8 else km) * 2).roundToInt() / 2.0
    }

    /** The runs for a week on the given weekdays (Monday = 0). First = quality, last = long, others easy. */
    fun week(fiveKSeconds: Int, startKm: Double, week: Int, runDays: List<Int>): RunWeek {
        val days = runDays.sorted()
        val total = weeklyKm(startKm, week)
        val cut = week % 4 == 0
        val p = paces(fiveKSeconds)
        if (days.isEmpty()) return RunWeek(week, 0.0, cut, emptyList())
        fun round(km: Double) = ((km * 2).roundToInt() / 2.0).coerceAtLeast(2.0)
        val runs = when (days.size) {
            1 -> listOf(RunPlan(days[0], RunType.EASY, round(total), "Steady easy run, conversational pace.", p.easy))
            2 -> listOf(
                RunPlan(days[0], RunType.EASY, round(total * 0.45), "Easy, conversational pace.", p.easy),
                RunPlan(days[1], RunType.LONG, round(total * 0.55), "Long and easy. The last 2 km can be a little quicker if you feel good.", p.long),
            )
            else -> {
                // With 3 runs the long run must stay the longest; with more runs the share spreads.
                val longKm = round(total * if (days.size == 3) 0.40 else 0.33)
                val qKm = round(total * if (days.size == 3) 0.27 else 0.22)
                val easyCount = days.size - 2
                val easyKm = round((total - longKm - qKm) / easyCount)
                val tempo = week % 2 == 1
                // A tempo or interval session needs about 5 km with its warm-up and cool-down. Below that,
                // the day is an easy run with short fast strides, which builds speed without the volume.
                val quality = if (cut) RunPlan(days[0], RunType.EASY, qKm, "Cut-back week: easy instead of a hard session.", p.easy)
                else if (qKm < 5.0) RunPlan(days[0], RunType.EASY, qKm, "Easy, then 6 × 20-second strides: quick and relaxed, full recovery walking between.", p.easy)
                else if (tempo) RunPlan(days[0], RunType.QUALITY_TEMPO, qKm, tempoDetail(qKm, p), p.threshold)
                else RunPlan(days[0], RunType.QUALITY_INTERVALS, qKm, intervalDetail(qKm, p), p.interval)
                listOf(quality) + days.subList(1, days.size - 1).map { RunPlan(it, RunType.EASY, easyKm, "Easy, conversational pace.", p.easy) } +
                    RunPlan(days.last(), RunType.LONG, longKm, "Long and easy. Walk breaks are fine.", p.long)
            }
        }
        return RunWeek(week, runs.sumOf { it.km }, cut, runs)
    }

    private fun tempoDetail(km: Double, p: Paces): String {
        val minutes = ((km - 3.0).coerceAtLeast(1.5) * p.threshold.slow / 60).roundToInt().coerceIn(10, 30)
        return "1.5 km easy, $minutes min at tempo (${p.threshold.text()}), 1.5 km easy. Tempo feels comfortably hard."
    }

    private fun intervalDetail(km: Double, p: Paces): String {
        val reps = ((km - 3.0) / 1.2).roundToInt().coerceIn(3, 8)
        return "1.5 km easy, $reps × 800 m at ${p.interval.text()} with 2 min easy jog between, 1.5 km easy."
    }

    /**
     * Adjusts today's run to how recovered the person is and how much they have already moved.
     * Never adds running: only keeps it, makes it easier, shortens it or drops it.
     */
    fun adjust(plan: RunPlan, readiness: Readiness, stepsSoFar: Long?, stepTarget: Int, p: Paces): Pair<RunPlan, String?> = when (readiness) {
        Readiness.REST -> plan.copy(type = RunType.EASY, km = 0.0, detail = "Rest today: skip the run.") to "Recovery says rest, so today's run is dropped."
        Readiness.ACTIVE_RECOVERY -> plan.copy(type = RunType.EASY, km = 0.0, detail = "Walk 30 to 40 minutes instead.", pace = p.easy) to "Recovery is low: an easy walk replaces the run."
        Readiness.REDUCED -> if (plan.type == RunType.EASY) plan.copy(km = (plan.km * 0.7 * 2).roundToInt() / 2.0) to "Recovery is down: shorter easy run."
            else plan.copy(type = RunType.EASY, detail = "Easy instead of the planned ${plan.type.label.lowercase()}.", pace = p.easy) to "Recovery is down: the hard session becomes an easy run."
        else -> if (stepsSoFar != null && stepsSoFar > stepTarget * 1.4 && plan.type == RunType.EASY)
            plan.copy(km = (plan.km * 0.75 * 2).roundToInt() / 2.0) to "You have already moved a lot today: the easy run is shortened."
        else plan to null
    }
}
