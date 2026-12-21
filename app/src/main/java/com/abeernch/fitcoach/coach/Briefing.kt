package com.abeernch.fitcoach.coach

import com.abeernch.fitcoach.domain.Readiness
import com.abeernch.fitcoach.domain.RunPlan
import com.abeernch.fitcoach.domain.Units
import com.abeernch.fitcoach.gym.exercise
import com.abeernch.fitcoach.data.ProgrammeSlot
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The morning briefing and evening review, worked out on the phone from logged and imported data.
 * They need no internet and no API key. Every line comes from a number the app holds; when data is
 * missing the line says so instead of guessing.
 */
object Briefing {
    fun morning(s: Snapshot): List<String> {
        val out = mutableListOf<String>()
        val p = s.profile
        val metric = p.metric
        val weekAgo = s.trendOn(s.day - 7)
        val weighedToday = s.weights.any { it.day == s.day }
        out += if (s.trend.isEmpty()) "No weigh-ins yet." else buildString {
            append("Weight trend ${Units.weight(s.currentKg, metric)}")
            if (weekAgo != null && s.trend.first().day <= s.day - 7) {
                val d = s.currentKg - weekAgo
                append(if (d <= 0) ", down ${Units.weight(abs(d), metric)} this week" else ", up ${Units.weight(d, metric)} this week")
            }
            append(if (weighedToday) "." else ". Weigh in before breakfast.")
        }
        s.target?.let { t ->
            out += "Today's targets: ${Units.thousands(t.calories)} kcal, ${t.proteinG} g protein, ${Units.round1(t.waterMl / 1000.0)} L water."
        }
        out += training(s.gymToday, s.runToday, s.runNote, s.recovery.readiness, today = true)
        val sleep = s.lastSleepMin
        val r = s.recovery
        out += if (r.readiness == Readiness.UNKNOWN) "Recovery: no sleep or heart-rate data yet. Tell the app how you feel on the Activity tab."
        else "Recovery: ${r.readiness.label.lowercase()}." + (r.reasons.firstOrNull()?.let { " $it" } ?: "")
        if (sleep == null && r.readiness != Readiness.UNKNOWN) out += "No sleep recorded for last night."
        out += "Step target ${Units.thousands(s.stepTarget)}."
        s.target?.let { t ->
            out += if (!s.yesterdayLogged) "Yesterday has no food logged. Add it now if you remember it: the reports and targets depend on it."
            else {
                val y = s.yesterday
                val pShort = t.proteinG - y.protein
                "Yesterday: ${Units.thousands(y.kcal.roundToInt())} of ${Units.thousands(t.calories)} kcal" +
                    (if (pShort > 15) ", protein ${y.protein.roundToInt()} of ${t.proteinG} g: start today with a protein breakfast." else ", protein ${y.protein.roundToInt()} g.")
            }
        }
        s.adaptive.proposal?.let { out += "A calorie target change is suggested (${Units.thousands(it.calories)} kcal). See the Coach tab." }
        return out
    }

    fun evening(s: Snapshot): List<String> {
        val out = mutableListOf<String>()
        val t = s.target
        val d = s.today
        if (t != null) {
            if (s.logsToday.isEmpty()) out += "Nothing logged today. Add what you ate while you remember it."
            else {
                val left = t.calories - d.kcal
                out += if (left >= 0) "Eaten ${Units.thousands(d.kcal.roundToInt())} of ${Units.thousands(t.calories)} kcal: ${Units.thousands(left.roundToInt())} left."
                else "Eaten ${Units.thousands(d.kcal.roundToInt())} kcal, ${Units.thousands((-left).roundToInt())} over the ${Units.thousands(t.calories)} target. One day does not change the trend: carry on as planned tomorrow."
                val pLeft = t.proteinG - d.protein
                out += if (pLeft > 10) "Protein ${d.protein.roundToInt()} of ${t.proteinG} g: ${pLeft.roundToInt()} g left, about ${proteinFood(pLeft)}."
                else "Protein ${d.protein.roundToInt()} g: target reached."
                out += "Fibre ${d.fibre.roundToInt()} of ${t.fibreG} g. Water ${Units.round1(s.waterToday / 1000.0)} of ${Units.round1(t.waterMl / 1000.0)} L."
            }
        }
        val done = s.gymDoneToday
        when {
            done != null -> out += "Gym done: ${done.title}" + (done.rpe?.let { ", effort $it/10." } ?: ".")
            s.gymToday.isNotEmpty() -> out += "Planned gym session (${s.gymToday.first().dayName}) not logged today."
        }
        val runs = s.runsToday
        if (runs.isNotEmpty()) {
            val km = runs.sumOf { (it.distanceM ?: 0.0) / 1000.0 }
            out += "Run recorded by the watch: ${fmt(km)} km in ${runs.sumOf { it.durationMin }} min."
        } else if (s.runToday != null && s.runToday.km > 0) out += "Planned ${s.runToday.type.label.lowercase()} (${fmt(s.runToday.km)} km) not recorded yet."
        s.todayActivity?.steps?.let { out += "Steps ${Units.thousands(it.toInt())} of ${Units.thousands(s.stepTarget)}." }
        out += "Tomorrow: " + training(s.gymTomorrow, s.runTomorrow, null, null, today = false).removePrefix("Today: ")
        out += "Weigh in tomorrow morning, before eating."
        return out
    }

    private fun training(gym: List<ProgrammeSlot>, run: RunPlan?, runNote: String?, readiness: Readiness?, today: Boolean): String {
        val parts = mutableListOf<String>()
        if (gym.isNotEmpty()) {
            var g = "${gym.first().dayName} (${gym.size} exercises, starting with ${exercise(gym.first().exerciseId)?.name ?: "the first exercise"})"
            if (today && (readiness == Readiness.REDUCED)) g += ", one set fewer per exercise"
            if (today && (readiness == Readiness.REST || readiness == Readiness.ACTIVE_RECOVERY)) g += ": recovery says move it to another day"
            parts += g
        }
        if (run != null) {
            parts += if (run.km <= 0) run.detail.trimEnd('.')
            else "${run.type.label.lowercase()} ${fmt(run.km)} km" + if (run.pace.fast > 0) " at ${run.pace.text()}" else ""
        }
        val body = if (parts.isEmpty()) "rest day. Walk to your step target." else parts.joinToString(", then ") + "."
        val head = if (today) "Today: " else ""
        return head + body.replaceFirstChar { it.uppercase() } + (if (today && runNote != null) " $runNote" else "")
    }

    /** Rough amounts of common foods that cover the protein left. */
    private fun proteinFood(grams: Double): String {
        val chicken = (grams / 0.31 / 10).roundToInt() * 10
        val eggs = (grams / 6.3).roundToInt().coerceAtLeast(1)
        return "$chicken g cooked chicken breast or $eggs eggs"
    }

    private fun fmt(km: Double) = if (km % 1.0 == 0.0) km.roundToInt().toString() else "%.1f".format(Locale.US, km)
}
