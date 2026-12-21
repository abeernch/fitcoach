package com.abeernch.fitcoach.coach

import com.abeernch.fitcoach.FitApp
import com.abeernch.fitcoach.data.Meal
import com.abeernch.fitcoach.data.ageYears
import com.abeernch.fitcoach.data.dayCount
import com.abeernch.fitcoach.data.splitList
import com.abeernch.fitcoach.domain.Goals
import com.abeernch.fitcoach.domain.Running
import com.abeernch.fitcoach.domain.Trend
import com.abeernch.fitcoach.gym.Progression
import com.abeernch.fitcoach.gym.SetResult
import com.abeernch.fitcoach.gym.exercise
import com.abeernch.fitcoach.health.ExerciseNames
import com.abeernch.fitcoach.data.sexEnum
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The data sent to Claude with each coach question, as plain labelled text. The same text is shown on the
 * "What is sent" page, so the person can see exactly what leaves the phone. Body photos are never included.
 */
object CoachContext {
    private val DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.US)
    private fun d(day: Long) = LocalDate.ofEpochDay(day).format(DATE)
    private fun f1(v: Double) = "%.1f".format(Locale.US, v)
    private fun n(v: Double) = "%,d".format(Locale.US, v.roundToInt())
    private val WEEKDAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private fun days(mask: Int) = (0..6).filter { mask and (1 shl it) != 0 }.joinToString(", ") { WEEKDAYS[it] }.ifEmpty { "none" }

    suspend fun build(app: FitApp, s: Snapshot, includeHealth: Boolean): String {
        val p = s.profile
        val db = app.db
        val now = LocalDateTime.now()
        return buildString {
            appendLine("NOW: ${now.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm", Locale.US))} (phone time)")
            appendLine()
            appendLine("PERSON")
            appendLine("${p.sexEnum().label}, ${p.ageYears()} years, ${f1(p.heightCm)} cm. Units shown to him: ${if (p.metric) "kg, cm" else "lb, in"}.")
            appendLine("Goal: ${p.primaryGoal.lowercase().replace('_', ' ')}; started at ${f1(p.startWeightKg)} kg on ${d(p.startDay)}, target ${f1(p.targetWeightKg)} kg in ${p.timelineWeeks} weeks. Priorities: ${p.priorities.splitList().joinToString(", ").ifEmpty { "not given" }}.")
            appendLine("Training: ${p.experience.lowercase()}; gym ${days(p.gymDays)} (${p.gymMinutes} min); runs ${days(p.runDays)}, about ${f1(p.runKmPerWeek)} km a week now; running goal: ${p.runningGoal.ifBlank { "not given" }}; recent 5K ${p.best5kSeconds?.let { Running.clock(it) } ?: "not given"}.")
            appendLine("Equipment: ${p.equipment.splitList().joinToString(", ").ifEmpty { "not given" }}.")
            appendLine("Injuries: ${p.injuries.ifBlank { "none given" }}. Limitations: ${p.limitations.ifBlank { "none given" }}.")
            if (includeHealth) appendLine("Health conditions: ${p.conditions.ifBlank { "none given" }}. Medications: ${p.medications.ifBlank { "none given" }}.")
            else appendLine("Health conditions and medications: not shared with the coach (his choice).")
            appendLine("Food: ${if (p.halal) "halal only" else "no halal requirement"}; style: ${p.dietStyle.ifBlank { "not given" }}; allergies: ${p.allergies.ifBlank { "none given" }}; dislikes: ${p.dislikes.ifBlank { "none given" }}; cuisines: ${p.cuisines.splitList().joinToString(", ").ifEmpty { "not given" }}; restrictions: ${p.restrictions.ifBlank { "none" }}.")
            appendLine()

            appendLine("TARGETS (daily, since ${s.target?.let { d(it.fromDay) } ?: "?"})")
            s.target?.let { t ->
                appendLine("${n(t.calories.toDouble())} kcal, protein ${t.proteinG} g, carbs ${t.carbsG} g, fat ${t.fatG} g, fibre ${t.fibreG} g, water ${f1(t.waterMl / 1000.0)} L.")
                appendLine("Basis: resting energy ${t.bmr} kcal, estimated expenditure ${t.tdee} kcal including planned training, deficit ${t.deficit} kcal. Reason: ${t.reason}.")
                appendLine("The target already includes planned training. Watch calories are NOT added to the food budget.")
            } ?: appendLine("No targets yet.")
            appendLine("Safety limits: at most 1% of body weight per week, deficit at most a quarter of expenditure, never under ${Goals.calorieFloor(p.sexEnum())} kcal.")
            appendLine()

            appendLine("WEIGHT (kg; trend = smoothed line)")
            appendLine("Trend now ${f1(s.currentKg)}; 7 days ago ${s.trendOn(s.day - 7)?.let { f1(it) } ?: "?"}; 28 days ago ${s.trendOn(s.day - 28)?.let { f1(it) } ?: "?"}; rate over 3 weeks ${Trend.weeklyRate(s.trend)?.let { "${f1(it)} kg/week" } ?: "not enough data"}.")
            val recentW = s.weights.filter { it.day > s.day - 21 }
            if (recentW.isNotEmpty()) appendLine("Weigh-ins: " + recentW.joinToString("; ") { "${d(it.day)} ${f1(it.kg)}${if (it.source != "manual") " (${it.source})" else ""}" })
            appendLine()

            appendLine("FOOD TODAY (logged so far)")
            if (s.logsToday.isEmpty()) appendLine("Nothing logged yet today.")
            Meal.entries.forEach { m ->
                val items = s.logsToday.filter { it.meal == m.name }
                if (items.isNotEmpty()) appendLine("${m.label}: " + items.joinToString("; ") {
                    "${it.name} ${it.grams.roundToInt()} g = ${it.kcal.roundToInt()} kcal, P ${f1(it.protein)} C ${f1(it.carbs)} F ${f1(it.fat)}${if (it.estimated) " (estimate)" else ""}"
                })
            }
            appendLine("Totals: ${n(s.today.kcal)} kcal, P ${s.today.protein.roundToInt()} g, C ${s.today.carbs.roundToInt()} g, F ${s.today.fat.roundToInt()} g, fibre ${s.today.fibre.roundToInt()} g. Water ${f1(s.waterToday / 1000.0)} L.")
            s.target?.let { appendLine("Left today: ${n(it.calories - s.today.kcal)} kcal, protein ${(it.proteinG - s.today.protein).roundToInt()} g.") }
            appendLine()

            appendLine("FOOD, LAST 14 DAYS (logged totals)")
            val totals = db.foodLog().observeTotals(s.day - 14, s.day - 1).first().associateBy { it.day }
            appendLine((s.day - 14 until s.day).joinToString("; ") { day ->
                totals[day]?.takeIf { it.kcal > 0 }?.let { "${d(day)} ${n(it.kcal)} kcal P ${it.protein.roundToInt()}" } ?: "${d(day)} not logged"
            })
            appendLine()

            appendLine("TRAINING TODAY")
            if (s.gymToday.isNotEmpty()) {
                appendLine("Gym: ${s.gymToday.first().dayName}${if (s.gymDoneToday != null) " (done)" else ""}")
                val okRecovery = s.recovery.readiness == com.abeernch.fitcoach.domain.Readiness.NORMAL || s.recovery.readiness == com.abeernch.fitcoach.domain.Readiness.UNKNOWN
                s.gymToday.forEach { slot ->
                    val ex = exercise(slot.exerciseId)
                    val (last, prev) = app.gymRepo.lastTwo(slot.exerciseId)
                    val hint = if (ex != null) Progression.suggest(ex, slot.repMin, slot.repMax, last, prev, okRecovery).text else ""
                    appendLine("- ${ex?.name ?: slot.exerciseId}: ${slot.sets} x ${slot.repMin}-${slot.repMax}, rest ${slot.restSec}s. Last: ${fmtSets(last)}. $hint")
                }
            } else appendLine("Gym: not a gym day.")
            s.runToday?.let { appendLine("Run: ${it.type.label} ${f1(it.km)} km. ${it.detail}${if (it.pace.fast > 0) " Pace ${it.pace.text()}." else ""}${s.runNote?.let { n -> " ($n)" } ?: ""}") }
                ?: appendLine("Run: none planned today.")
            appendLine("Tomorrow: ${s.gymTomorrow.firstOrNull()?.dayName ?: "no gym"}${s.runTomorrow?.let { ", ${it.type.label.lowercase()} ${f1(it.km)} km" } ?: ""}.")
            appendLine()

            appendLine("RECOVERY (rule-based, not medical)")
            appendLine("${s.recovery.readiness.label}: ${s.recovery.readiness.advice} Reasons: ${s.recovery.reasons.joinToString(" ").ifEmpty { "none" }}")
            appendLine()

            appendLine("WATCH DATA, LAST 7 DAYS (Amazfit/Zepp via Health Connect)")
            if (s.activity.none { it.day > s.day - 7 }) appendLine("No watch data imported in the last 7 days.")
            (s.day - 6..s.day).forEach { day ->
                val a = s.activity.firstOrNull { it.day == day }
                val sl = s.sleep.filter { it.day == day }.sumOf { it.asleepMin }
                if (a != null || sl > 0) appendLine("${d(day)}: steps ${a?.steps ?: "?"}, sleep ${if (sl > 0) "${sl / 60} h ${sl % 60} min" else "?"}, resting HR ${a?.restingHr ?: "?"}, watch active kcal ${a?.activeKcal?.roundToInt() ?: "?"}")
            }
            appendLine("Step target ${s.stepTarget}.")
            if (s.workouts.isNotEmpty()) appendLine("Watch workouts (14 days): " + s.workouts.joinToString("; ") {
                "${d(it.day)} ${ExerciseNames.name(it.type)} ${it.durationMin} min" + (it.distanceM?.let { m -> " ${f1(m / 1000)} km" } ?: "") + (it.avgHr?.let { h -> " avg HR $h" } ?: "")
            })
            appendLine()

            appendLine("GYM LOG (recent sessions)")
            if (s.recentSessions.isEmpty()) appendLine("No gym sessions logged yet.")
            s.recentSessions.take(5).forEach { g ->
                val sets = db.gym().sets(g.id)
                val byEx = sets.groupBy { it.exerciseId }.entries.joinToString("; ") { (id, l) -> "${exercise(id)?.name ?: id} ${fmtSets(l.map { SetResult(it.weightKg, it.reps) })}" }
                appendLine("${d(g.day)} ${g.title}${g.rpe?.let { ", effort $it/10" } ?: ""}: $byEx")
            }
            appendLine()

            val m = db.measurement().all()
            if (m.isNotEmpty()) {
                appendLine("MEASUREMENTS (cm)")
                listOfNotNull(m.first(), m.last().takeIf { m.size > 1 }).forEach {
                    appendLine("${d(it.day)}: " + listOfNotNull(it.waist?.let { v -> "waist ${f1(v)}" }, it.chest?.let { v -> "chest ${f1(v)}" }, it.hips?.let { v -> "hips ${f1(v)}" }, it.neck?.let { v -> "neck ${f1(v)}" }, it.bodyFatPct?.let { v -> "body fat ${f1(v)}%" }).joinToString(", "))
                }
                appendLine()
            }

            appendLine("TARGET CHECK")
            val a = s.adaptive
            if (a.proposal != null) appendLine("Suggested change to ${a.proposal.calories} kcal (${if (a.proposal.change > 0) "+" else ""}${a.proposal.change}), waiting for his decision. " + a.proposal.reasons.joinToString(" "))
            else appendLine(a.note)
            appendLine()
            appendLine("Gym sessions planned per week: ${p.gymDays.dayCount()}.")
        }
    }

    private fun fmtSets(l: List<SetResult>): String =
        if (l.isEmpty()) "none" else l.joinToString(", ") { if (it.weightKg > 0) "${Progression.fmt(it.weightKg)}x${it.reps}" else "${it.reps}" }
}
