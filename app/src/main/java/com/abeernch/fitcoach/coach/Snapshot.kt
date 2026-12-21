package com.abeernch.fitcoach.coach

import com.abeernch.fitcoach.FitApp
import com.abeernch.fitcoach.data.DailyActivity
import com.abeernch.fitcoach.data.FoodLog
import com.abeernch.fitcoach.data.GymSession
import com.abeernch.fitcoach.data.NutritionTarget
import com.abeernch.fitcoach.data.Planner
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.ProgrammeSlot
import com.abeernch.fitcoach.data.SleepNight
import com.abeernch.fitcoach.data.Totals
import com.abeernch.fitcoach.data.WeightEntry
import com.abeernch.fitcoach.data.Workout
import com.abeernch.fitcoach.data.sexEnum
import com.abeernch.fitcoach.data.today
import com.abeernch.fitcoach.data.totals
import com.abeernch.fitcoach.domain.Adaptive
import com.abeernch.fitcoach.domain.AdaptiveInputs
import com.abeernch.fitcoach.domain.AdaptiveProposal
import com.abeernch.fitcoach.domain.DayWeight
import com.abeernch.fitcoach.domain.RecoveryResult
import com.abeernch.fitcoach.domain.RunPlan
import com.abeernch.fitcoach.domain.Running
import com.abeernch.fitcoach.domain.Steps
import com.abeernch.fitcoach.domain.Trend
import com.abeernch.fitcoach.domain.TrendPoint
import com.abeernch.fitcoach.health.ExerciseNames
import com.abeernch.fitcoach.ui.activity.recoveryFrom
import com.abeernch.fitcoach.ui.train.runDays
import com.abeernch.fitcoach.ui.train.runWeek
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/** Everything known about today and the days just before it, read once for briefings and the coach. */
class Snapshot(
    val profile: Profile,
    val day: Long,
    val target: NutritionTarget?,
    val weights: List<WeightEntry>,
    val trend: List<TrendPoint>,
    val currentKg: Double,
    val logsToday: List<FoodLog>,
    val today: Totals,
    val yesterday: Totals,
    val yesterdayLogged: Boolean,
    val waterToday: Int,
    val activity: List<DailyActivity>,
    val sleep: List<SleepNight>,
    val workouts: List<Workout>,
    val recovery: RecoveryResult,
    val stepTarget: Int,
    val gymToday: List<ProgrammeSlot>,
    val gymDoneToday: GymSession?,
    val gymTomorrow: List<ProgrammeSlot>,
    val runToday: RunPlan?,
    val runNote: String?,
    val runTomorrow: RunPlan?,
    val recentSessions: List<GymSession>,
    val adaptive: AdaptiveStatus,
) {
    val todayActivity: DailyActivity? get() = activity.firstOrNull { it.day == day }
    val lastSleepMin: Int? get() = sleep.filter { it.day == day }.sumOf { it.asleepMin }.takeIf { it > 0 }
    val runsToday: List<Workout> get() = workouts.filter { it.day == day && ExerciseNames.isRun(it.type) }
    fun trendOn(d: Long): Double? = trend.lastOrNull { it.day <= d }?.trend
}

/** The result of the target check: a proposal, or why there is none. */
data class AdaptiveStatus(val proposal: AdaptiveProposal?, val note: String, val dismissed: Boolean)

object Snapshots {
    /** Target checks wait this long after any change, so the weight trend has time to respond. */
    const val SETTLE_DAYS = 7

    suspend fun take(app: FitApp): Snapshot? {
        val db = app.db
        val p = db.profile().get() ?: return null
        val t = today()
        val weekday = LocalDate.now().dayOfWeek.value - 1
        val target = db.target().current()
        val weights = db.weight().all()
        val trend = Trend.smooth(weights.map { DayWeight(it.day, it.kg) })
        val currentKg = trend.lastOrNull()?.trend ?: p.startWeightKg
        val logsToday = db.foodLog().day(t)
        val logsYesterday = db.foodLog().day(t - 1)
        val h = db.health()
        val days = h.days(t - 30, t)
        val sleep = h.sleep(t - 30, t)
        val workouts = h.workouts(t - 14, t)
        val recovery = recoveryFrom(days, sleep, h.checkIn(t))
        val stepTarget = Steps.target(days.filter { it.day in (t - 14) until t }.mapNotNull { it.steps }, p.avgSteps)

        val gym = db.gym()
        val prog = gym.active()
        val slots = if (prog != null) gym.slots(prog.id) else emptyList()
        val gymToday = slots.filter { it.weekday == weekday }
        val gymTomorrow = slots.filter { it.weekday == (weekday + 1) % 7 }
        val recent = gym.observeRecentSessions(10).first()
        val doneToday = recent.firstOrNull { it.day == t }

        val fiveK = p.best5kSeconds
        var runToday: RunPlan? = null
        var runNote: String? = null
        var runTomorrow: RunPlan? = null
        if (fiveK != null && p.runDays != 0) {
            val wk = Running.week(fiveK, p.runKmPerWeek, runWeek(p), runDays(p))
            val paces = Running.paces(fiveK)
            wk.runs.firstOrNull { it.weekday == weekday }?.let { plan ->
                val (adj, note) = Running.adjust(plan, recovery.readiness, days.firstOrNull { it.day == t }?.steps, stepTarget, paces)
                runToday = adj; runNote = note
            }
            val nextWeek = if (weekday == 6) Running.week(fiveK, p.runKmPerWeek, runWeek(p) + 1, runDays(p)) else wk
            runTomorrow = nextWeek.runs.firstOrNull { it.weekday == (weekday + 1) % 7 }
        }

        return Snapshot(
            profile = p, day = t, target = target, weights = weights, trend = trend, currentKg = currentKg,
            logsToday = logsToday, today = logsToday.totals(), yesterday = logsYesterday.totals(), yesterdayLogged = logsYesterday.isNotEmpty(),
            waterToday = db.water().day(t), activity = days, sleep = sleep, workouts = workouts, recovery = recovery, stepTarget = stepTarget,
            gymToday = gymToday, gymDoneToday = doneToday, gymTomorrow = gymTomorrow,
            runToday = runToday, runNote = runNote, runTomorrow = runTomorrow,
            recentSessions = recent, adaptive = adaptive(app, p, target, trend, currentKg),
        )
    }

    /** Runs the target check on the last 21 complete days (today is still being logged, so it is left out). */
    suspend fun adaptive(app: FitApp, p: Profile, target: NutritionTarget?, trend: List<TrendPoint>, currentKg: Double): AdaptiveStatus {
        if (target == null) return AdaptiveStatus(null, "No targets yet.", false)
        val t = today()
        val age = t - target.fromDay
        if (age < SETTLE_DAYS) {
            return AdaptiveStatus(null, "Targets were set ${if (age == 0L) "today" else "$age day${if (age == 1L) "" else "s"} ago"}. The next check is in ${SETTLE_DAYS - age} day${if (SETTLE_DAYS - age == 1L) "" else "s"}, so the weight trend has time to respond.", false)
        }
        val from = t - Adaptive.WINDOW
        val to = t - 1
        val db = app.db
        val totals = db.foodLog().observeTotals(from, to).first().filter { it.kcal > 0 }
        val weighIns = db.weight().all().map { it.day }.toSet().count { it in from..to }
        val window = trend.filter { it.day <= to }
        val plan = Planner.plan(p, currentKg)
        val proposal = Adaptive.evaluate(
            AdaptiveInputs(
                sex = p.sexEnum(),
                currentKg = currentKg, targetKg = p.targetWeightKg, weeksLeft = plan.weeksLeft,
                formulaTdee = plan.energy.tdee, currentCalories = target.calories,
                loggedKcal = totals.map { it.kcal }, windowDays = Adaptive.WINDOW, weighIns = weighIns,
                weeklyRateKg = Trend.weeklyRate(window, Adaptive.WINDOW),
            )
        )
        val dismissedFor = app.secrets.adaptDismissed
        val dismissed = proposal != null && dismissedFor == "${target.id}:${proposal.calories}"
        val note = when {
            proposal == null -> "Checked today: your current target of ${com.abeernch.fitcoach.domain.Units.thousands(target.calories)} kcal still fits your weight trend and plan."
            dismissed -> "You kept the current target. The suggestion comes back if the numbers change."
            else -> ""
        }
        return AdaptiveStatus(if (dismissed) null else proposal, note, dismissed)
    }
}
