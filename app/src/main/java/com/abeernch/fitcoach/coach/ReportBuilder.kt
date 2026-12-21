package com.abeernch.fitcoach.coach

import com.abeernch.fitcoach.data.AppDatabase
import com.abeernch.fitcoach.data.NutritionTarget
import com.abeernch.fitcoach.data.Planner
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.domain.DayWeight
import com.abeernch.fitcoach.domain.PersonalBest
import com.abeernch.fitcoach.domain.Period
import com.abeernch.fitcoach.domain.Periods
import com.abeernch.fitcoach.domain.ReportKind
import com.abeernch.fitcoach.domain.ReportRules
import com.abeernch.fitcoach.domain.ReportStats
import com.abeernch.fitcoach.domain.Trend
import com.abeernch.fitcoach.gym.Progression
import com.abeernch.fitcoach.gym.exercise
import com.abeernch.fitcoach.health.ExerciseNames
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

data class Report(
    val period: Period,
    val stats: ReportStats,
    val previous: ReportStats,
    val highlights: List<String>,
    val focus: List<String>,
    val plannedKgPerWeek: Double,
)

/** Works out a weekly or monthly report from everything logged and imported. Reads only; changes nothing. */
object ReportBuilder {
    suspend fun build(db: AppDatabase, p: Profile, kind: ReportKind, offset: Int, today: LocalDate = LocalDate.now()): Report {
        val period = Periods.of(kind, offset, today)
        val prevPeriod = Periods.of(kind, offset - 1, today)
        val all = AllData.load(db)
        val s = stats(db, p, period, all)
        val prev = stats(db, p, prevPeriod, all)
        val currentKg = all.trend.lastOrNull()?.trend ?: p.startWeightKg
        val planned = Planner.plan(p, currentKg).goal.plannedKgPerWeek
        return Report(period, s, prev, ReportRules.highlights(s, prev, planned), ReportRules.focus(s, prev, planned), planned)
    }

    /** The tables a report reads more than once, loaded one time. */
    private class AllData(
        val trend: List<com.abeernch.fitcoach.domain.TrendPoint>,
        val weighInDays: Set<Long>,
        val targets: List<NutritionTarget>,
        val sessionDay: Map<Long, Long>,
        val sets: List<com.abeernch.fitcoach.data.SetLog>,
        val measurements: List<com.abeernch.fitcoach.data.Measurement>,
    ) {
        companion object {
            suspend fun load(db: AppDatabase): AllData {
                val w = db.weight().all()
                val sessions = db.gym().allSessions().filter { it.end > 0 }
                return AllData(
                    trend = Trend.smooth(w.map { DayWeight(it.day, it.kg) }),
                    weighInDays = w.map { it.day }.toSet(),
                    targets = db.target().all(),
                    sessionDay = sessions.associate { it.id to it.day },
                    sets = db.gym().allSets(),
                    measurements = db.measurement().all(),
                )
            }
        }
    }

    private fun targetOn(targets: List<NutritionTarget>, day: Long): NutritionTarget? =
        targets.lastOrNull { it.fromDay <= day } ?: targets.firstOrNull()

    private fun bits(mask: Int, start: Long, end: Long): Int =
        (start..end).count { d -> mask and (1 shl (LocalDate.ofEpochDay(d).dayOfWeek.value - 1)) != 0 }

    private suspend fun stats(db: AppDatabase, p: Profile, period: Period, all: AllData): ReportStats {
        val start = period.start
        val end = period.end
        val days = period.days

        // Weight: the smoothed line where the period began and where it ends.
        val before = all.trend.lastOrNull { it.day < start }
        val inside = all.trend.filter { it.day in start..end }
        val first = before ?: inside.firstOrNull()
        val last = inside.lastOrNull()
        val (wStart, wEnd) = if (first != null && last != null && last.day > first.day) first.trend to last.trend else null to null

        // Food and water, against the target in force on each day.
        val totals = db.foodLog().observeTotals(start, end).first().filter { it.kcal > 0 }
        val targetsByDay = (start..end).mapNotNull { targetOn(all.targets, it) }
        val tKcal = targetsByDay.takeIf { it.isNotEmpty() }?.map { it.calories }?.average()?.roundToInt()
        val tProt = targetsByDay.takeIf { it.isNotEmpty() }?.map { it.proteinG }?.average()?.roundToInt()
        val tFibre = targetsByDay.takeIf { it.isNotEmpty() }?.map { it.fibreG }?.average()?.roundToInt()
        val tWater = targetsByDay.takeIf { it.isNotEmpty() }?.map { it.waterMl }?.average()?.roundToInt()
        val onTarget = totals.count { d -> targetOn(all.targets, d.day)?.let { abs(d.kcal - it.calories) <= it.calories * 0.1 } == true }
        val proteinHit = totals.count { d -> targetOn(all.targets, d.day)?.let { d.protein >= it.proteinG * 0.9 } == true }
        val water = db.water().byDay(start, end).filter { it.ml > 0 }
        val avgKcal = totals.takeIf { it.isNotEmpty() }?.map { it.kcal }?.average()
        val change = if (wStart != null && wEnd != null) wEnd - wStart else null
        val implied = if (avgKcal != null && change != null && days >= 7 && totals.size >= days * 0.7) avgKcal - change * 7700.0 / days else null

        // Gym: sessions done, sets, volume, and new bests against everything before the period.
        val sessionsIn = all.sessionDay.filterValues { it in start..end }.keys
        val setsIn = all.sets.filter { it.sessionId in sessionsIn }
        val setsBefore = all.sets.filter { s -> all.sessionDay[s.sessionId]?.let { it < start } == true }
        val bests = setsIn.groupBy { it.exerciseId }.mapNotNull { (id, list) ->
            val now = list.maxOf { Progression.e1rm(it.weightKg, it.reps) }
            val was = setsBefore.filter { it.exerciseId == id }.maxOfOrNull { Progression.e1rm(it.weightKg, it.reps) } ?: 0.0
            if (now > 0 && was > 0 && now > was + 0.4) PersonalBest(exercise(id)?.name ?: id, was, now) else null
        }.sortedByDescending { it.now - it.before }

        // Watch data.
        val h = db.health()
        val runs = h.workouts(start, end).filter { ExerciseNames.isRun(it.type) }
        val act = h.days(start, end)
        val steps = act.mapNotNull { it.steps?.takeIf { s -> s > 0 } }
        val sleep = h.sleep(start, end).groupBy { it.day }.mapValues { (_, v) -> v.sumOf { it.asleepMin } }.values.filter { it > 0 }
        val rhr = act.mapNotNull { it.restingHr }

        // Waist: last measurement at the start against the last by the end.
        val waists = all.measurements.filter { it.waist != null }
        val mStart = waists.lastOrNull { it.day <= start } ?: waists.firstOrNull { it.day in start..end }
        val mEnd = waists.lastOrNull { it.day <= end }
        val (waStart, waEnd) = if (mStart != null && mEnd != null && mEnd.id != mStart.id) mStart.waist to mEnd.waist else null to null

        val elapsedEnd = minOf(end, LocalDate.now().toEpochDay())
        return ReportStats(
            days = days,
            weightStart = wStart,
            weightEnd = wEnd,
            weighIns = all.weighInDays.count { it in start..end },
            loggedDays = totals.size,
            avgKcal = avgKcal,
            targetKcal = tKcal,
            avgProtein = totals.takeIf { it.isNotEmpty() }?.map { it.protein }?.average(),
            targetProtein = tProt,
            kcalOnTargetDays = onTarget,
            proteinHitDays = proteinHit,
            avgFibre = totals.takeIf { it.isNotEmpty() }?.map { it.fibre }?.average(),
            targetFibre = tFibre,
            avgWaterMl = water.takeIf { it.isNotEmpty() }?.map { it.ml }?.average(),
            targetWaterMl = tWater,
            impliedTdee = implied,
            gymDone = sessionsIn.size,
            gymPlanned = bits(p.gymDays, start, elapsedEnd),
            sets = setsIn.size,
            volumeKg = setsIn.sumOf { it.weightKg * it.reps },
            bests = bests,
            runs = runs.size,
            runKm = runs.sumOf { (it.distanceM ?: 0.0) / 1000.0 },
            runMin = runs.sumOf { it.durationMin },
            runsPlanned = bits(p.runDays, start, elapsedEnd),
            avgSteps = steps.takeIf { it.isNotEmpty() }?.average(),
            stepDays = steps.size,
            avgSleepH = sleep.takeIf { it.isNotEmpty() }?.average()?.div(60.0),
            sleepNights = sleep.size,
            avgRestingHr = rhr.takeIf { it.isNotEmpty() }?.average(),
            waistStart = waStart,
            waistEnd = waEnd,
        )
    }

    /** The report as plain text, for the coach. */
    fun asText(r: Report): String {
        val s = r.stats
        fun n(v: Double?) = v?.let { "%,d".format(java.util.Locale.US, it.roundToInt()) } ?: "no data"
        return buildString {
            appendLine("${r.period.kind.label} report, ${r.period.label}${if (r.period.complete) "" else " (so far, ${r.period.days} days)"}")
            appendLine("Weight trend: ${s.weightStart?.let { "%.1f".format(java.util.Locale.US, it) } ?: "?"} to ${s.weightEnd?.let { "%.1f".format(java.util.Locale.US, it) } ?: "?"} kg, ${s.weighIns} weigh-ins")
            appendLine("Food logged ${s.loggedDays} of ${s.days} days; average ${n(s.avgKcal)} kcal (target ${s.targetKcal ?: "?"}), protein ${n(s.avgProtein)} g (target ${s.targetProtein ?: "?"})")
            s.impliedTdee?.let { appendLine("Implied expenditure ${n(it)} kcal") }
            appendLine("Gym ${s.gymDone} of ${s.gymPlanned} sessions, ${s.sets} sets; runs ${s.runs} (${"%.1f".format(java.util.Locale.US, s.runKm)} km) of ${s.runsPlanned} planned")
            appendLine("Steps ${n(s.avgSteps)} a day; sleep ${s.avgSleepH?.let { "%.1f h".format(java.util.Locale.US, it) } ?: "no data"}; resting HR ${n(s.avgRestingHr)}")
            if (r.highlights.isNotEmpty()) appendLine("Went well: " + r.highlights.joinToString(" "))
            if (r.focus.isNotEmpty()) appendLine("To work on: " + r.focus.joinToString(" "))
        }
    }
}
