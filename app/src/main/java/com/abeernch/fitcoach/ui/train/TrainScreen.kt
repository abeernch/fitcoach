package com.abeernch.fitcoach.ui.train

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.abeernch.fitcoach.FitApp
import com.abeernch.fitcoach.data.GymSession
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.ProgrammeSlot
import com.abeernch.fitcoach.data.SetLog
import com.abeernch.fitcoach.data.today
import com.abeernch.fitcoach.domain.Readiness
import com.abeernch.fitcoach.domain.RunPlan
import com.abeernch.fitcoach.domain.RunType
import com.abeernch.fitcoach.domain.Running
import com.abeernch.fitcoach.domain.Steps
import com.abeernch.fitcoach.gym.EXERCISE_BY_ID
import com.abeernch.fitcoach.gym.ProgrammeBuilder
import com.abeernch.fitcoach.gym.Progression
import com.abeernch.fitcoach.health.ExerciseNames
import com.abeernch.fitcoach.ui.ConfirmDialog
import com.abeernch.fitcoach.ui.DAY_NAMES
import com.abeernch.fitcoach.ui.FitCard
import com.abeernch.fitcoach.ui.Line
import com.abeernch.fitcoach.ui.Note
import com.abeernch.fitcoach.ui.SectionLabel
import com.abeernch.fitcoach.ui.TabPage
import com.abeernch.fitcoach.ui.activity.readinessColor
import com.abeernch.fitcoach.ui.activity.recoveryFrom
import com.abeernch.fitcoach.ui.dayLabel
import com.abeernch.fitcoach.ui.theme.LocalExtra
import com.abeernch.fitcoach.ui.theme.Palette
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

/** The week number of the running plan, counted from the day the plan started (week 1). */
fun runWeek(profile: Profile): Int = (((today() - profile.startDay).coerceAtLeast(0)) / 7 + 1).toInt()

fun runDays(profile: Profile): List<Int> = (0..6).filter { profile.runDays and (1 shl it) != 0 }

@Composable
fun TrainScreen(
    app: FitApp,
    profile: Profile,
    onSettings: () -> Unit,
    onStart: (Long) -> Unit,
    onOpenSession: (Long) -> Unit,
    onExercise: (String) -> Unit,
    onLibrary: () -> Unit,
) {
    val gym = app.gymRepo
    val scope = rememberCoroutineScope()
    val t = today()
    val weekday = LocalDate.now().dayOfWeek.value - 1
    val weekStart = t - weekday
    val programme by gym.activeProgramme.collectAsState(initial = null)
    val pid = programme?.id ?: -1L
    val slots by remember(pid) { gym.slots(pid) }.collectAsState(initial = emptyList())
    val open by gym.openSession.collectAsState(initial = null)
    val weekSessions by remember(weekStart) { gym.sessions(weekStart, weekStart + 6) }.collectAsState(initial = emptyList())
    val recent by remember { gym.recentSessions(30) }.collectAsState(initial = emptyList())
    val sets by remember(t) { gym.setsBetween(t - 84, t) }.collectAsState(initial = emptyList())
    val hd = app.db.health()
    val days by remember(t) { hd.observeDays(t - 30, t) }.collectAsState(initial = emptyList())
    val sleep by remember(t) { hd.observeSleep(t - 30, t) }.collectAsState(initial = emptyList())
    val check by remember(t) { hd.observeCheckIn(t) }.collectAsState(initial = null)
    val workouts by remember(weekStart) { hd.observeWorkouts(weekStart, weekStart + 6) }.collectAsState(initial = emptyList())
    var confirmRebuild by remember { mutableStateOf(false) }
    var expanded by remember { mutableIntStateOf(-1) }

    LaunchedEffect(profile.updatedAt) { gym.ensure(profile) }

    val readiness = recoveryFrom(days, sleep, check)
    val byDay = slots.groupBy { it.dayIndex }
    val todaySession = byDay.entries.firstOrNull { it.value.firstOrNull()?.weekday == weekday }
    val doneToday = weekSessions.any { it.day == t }
    val stepsToday = days.firstOrNull { it.day == t }?.steps
    val stepTarget = Steps.target(days.filter { it.day in (t - 14) until t }.mapNotNull { it.steps }, profile.avgSteps)
    val fiveK = profile.best5kSeconds
    val paces = fiveK?.let { Running.paces(it) }
    val runWeek = runWeek(profile)
    val plannedRuns = if (fiveK != null) Running.week(fiveK, profile.runKmPerWeek, runWeek, runDays(profile)).runs
    else runDays(profile).map { RunPlan(it, RunType.EASY, 0.0, "Easy, conversational pace.", com.abeernch.fitcoach.domain.PaceRange(0, 0)) }

    TabPage("Training", subtitle = dayLabel(t), onSettings = onSettings) {
        open?.let { s ->
            FitCard(Modifier.testTag("open_session_card")) {
                Text("Workout in progress", style = MaterialTheme.typography.titleMedium)
                Note("${s.title}, started ${((System.currentTimeMillis() - s.start) / 60000)} min ago.")
                Spacer(Modifier.height(8.dp))
                Button(onClick = { onOpenSession(s.id) }, shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("continue_session")) { Text("Continue") }
            }
            Spacer(Modifier.height(10.dp))
        }

        // Today
        FitCard(Modifier.testTag("today_training")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(readinessColor(readiness.readiness)))
                Spacer(Modifier.width(8.dp))
                Text("Recovery: ${readiness.readiness.label.lowercase()}", style = MaterialTheme.typography.labelLarge, color = LocalExtra.current.subtle)
            }
            Spacer(Modifier.height(8.dp))
            if (todaySession != null) {
                val list = todaySession.value
                val mins = 8 + list.sumOf { ProgrammeBuilder.estimateMinutes(it.sets, it.restSec) }
                Text(list.first().dayName, style = MaterialTheme.typography.headlineSmall)
                Note("${list.size} exercises · about $mins min · ${list.joinToString(", ") { EXERCISE_BY_ID[it.exerciseId]?.name ?: it.exerciseId }}")
                Spacer(Modifier.height(6.dp))
                when (readiness.readiness) {
                    Readiness.REDUCED -> Note("Recovery is down: one set fewer per exercise and no weight increases today.")
                    Readiness.ACTIVE_RECOVERY -> Note("Recovery is low: a 30 to 40 minute walk or mobility is the better choice today. Train only if you feel fine once warmed up.")
                    Readiness.REST -> Note("Recovery says rest. Skip the session or move it to tomorrow.")
                    else -> Unit
                }
                Spacer(Modifier.height(8.dp))
                if (doneToday) Text("Done today ✓", color = Palette.Accent, style = MaterialTheme.typography.titleMedium)
                else if (open == null) Button(
                    onClick = { scope.launch { val id = gym.startSession(pid, todaySession.key, list.first().dayName); onStart(id) } },
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().testTag("start_session"),
                ) { Text("Start ${list.first().dayName}") }
            } else {
                Text(if (slots.isEmpty()) "No programme yet" else "No gym session today", style = MaterialTheme.typography.titleLarge)
                if (slots.isNotEmpty()) Note("Next: " + (byDay.values.map { it.first() }.firstOrNull { it.weekday > weekday } ?: byDay.values.first().first()).let { "${DAY_NAMES[it.weekday]}, ${it.dayName}" })
            }
            val run = plannedRuns.firstOrNull { it.weekday == weekday }
            if (run != null) {
                Spacer(Modifier.height(10.dp)); HorizontalDivider(color = LocalExtra.current.faint); Spacer(Modifier.height(10.dp))
                val (adj, why) = if (paces != null) Running.adjust(run, readiness.readiness, stepsToday, stepTarget, paces) else run to null
                Text(if (adj.km > 0) "${adj.type.label}: ${fmtKm(adj.km)}" else adj.type.label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("today_run"))
                Note(adj.detail + if (paces != null && adj.km > 0) " Pace ${adj.pace.text()}." else "")
                why?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Warning) }
                if (fiveK == null) Note("Add a recent 5K time in your profile to get distances and paces.")
            }
        }

        // The week
        SectionLabel("This week")
        FitCard(Modifier.testTag("week_plan")) {
            for (d in 0..6) {
                val gymDay = byDay.values.firstOrNull { it.first().weekday == d }?.first()
                val run = plannedRuns.firstOrNull { it.weekday == d }
                val done = weekSessions.any { (it.day - weekStart).toInt() == d }
                val ranOnWatch = workouts.any { ExerciseNames.isRun(it.type) && (it.day - weekStart).toInt() == d }
                val parts = listOfNotNull(gymDay?.dayName?.let { it + if (done) " ✓" else "" }, run?.let { r -> (if (r.km > 0) "${r.type.label} ${fmtKm(r.km)}" else r.type.label) + if (ranOnWatch) " ✓" else "" })
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(DAY_NAMES[d], style = if (d == weekday) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium, modifier = Modifier.width(48.dp))
                    Text(parts.joinToString(" + ").ifEmpty { "Rest" }, style = MaterialTheme.typography.bodyMedium, color = if (parts.isEmpty()) LocalExtra.current.subtle else MaterialTheme.colorScheme.onSurface)
                }
            }
            if (fiveK != null && plannedRuns.isNotEmpty()) {
                val wk = Running.week(fiveK, profile.runKmPerWeek, runWeek, runDays(profile))
                Note("Running week $runWeek: ${fmtKm(wk.totalKm)}" + if (wk.cutBack) ", a lighter week to recover." else ". Distance grows about 10% a week, with every 4th week lighter.")
            }
            Note("✓ marks a logged gym session or a run recorded by the watch.")
        }

        // Programme
        SectionLabel("Programme")
        FitCard(Modifier.testTag("programme_card")) {
            val p = programme
            if (p == null) {
                Note(if (profile.gymDays == 0) "Choose gym days in your profile to get a programme." else "Building your programme…")
            } else {
                Text(p.split, style = MaterialTheme.typography.titleLarge)
                Note("Built ${dayLabel(p.startDay)} from your gym days, ${profile.gymMinutes}-minute sessions, equipment and injuries.")
                p.notes.takeIf { it.isNotBlank() }?.let { Spacer(Modifier.height(4.dp)); Note(it) }
                byDay.entries.sortedBy { it.key }.forEach { (di, list) ->
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().clickable { expanded = if (expanded == di) -1 else di }.padding(vertical = 6.dp).testTag("prog_day_$di")) {
                        Text("${DAY_NAMES[list.first().weekday]} · ${list.first().dayName}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(if (expanded == di) "Hide" else "${list.size} exercises", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    if (expanded == di) list.forEach { s -> SlotRow(s) { onExercise(s.exerciseId) } }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onLibrary, shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("open_library")) { Text("Exercise library") }
                    TextButton(onClick = { confirmRebuild = true }, modifier = Modifier.testTag("rebuild")) { Text("Rebuild") }
                }
            }
        }

        // Running
        if (runDays(profile).isNotEmpty()) {
            SectionLabel("Running")
            FitCard(Modifier.testTag("running_card")) {
                if (fiveK == null || paces == null) {
                    Note("Add a recent 5K time in your profile (Settings > Edit) for training paces and race predictions.")
                } else {
                    Line("Recent 5K", Running.clock(fiveK))
                    Line("Easy and long runs", paces.easy.text())
                    Line("Tempo (comfortably hard)", paces.threshold.text())
                    Line("Intervals (800 m repeats)", paces.interval.text())
                    Spacer(Modifier.height(8.dp))
                    Text("Predicted now", style = MaterialTheme.typography.titleSmall)
                    Line("10K", Running.clock(Running.predict(fiveK, 10.0)))
                    Line("Half marathon", Running.clock(Running.predict(fiveK, 21.0975)))
                    Line("Marathon", Running.clock(Running.predict(fiveK, 42.195)))
                    Note("Predictions assume training for that distance. The marathon one is optimistic until long runs reach 28 to 32 km. Update the 5K time when you race or time-trial one.")
                }
                val runsThisWeek = workouts.filter { ExerciseNames.isRun(it.type) }
                if (runsThisWeek.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Line("Run this week (watch)", fmtKm(runsThisWeek.sumOf { it.distanceM ?: 0.0 } / 1000))
                }
            }
        }

        // Progress
        SectionLabel("Strength progress")
        StrengthCard(recent, sets, t, onExercise)
    }

    if (confirmRebuild) {
        ConfirmDialog(
            "Rebuild the programme?",
            "A new programme is made from your current profile, equipment and swap choices. Your logged workouts are kept.",
            "Rebuild",
            onDismiss = { confirmRebuild = false },
        ) {
            confirmRebuild = false
            scope.launch { gym.rebuild(profile, "Rebuilt from the Training tab") }
        }
    }
}

fun fmtKm(km: Double): String = if (km % 1.0 == 0.0) "${km.roundToInt()} km" else "%.1f km".format(java.util.Locale.US, km)

@Composable
private fun SlotRow(s: ProgrammeSlot, onClick: () -> Unit) {
    val ex = EXERCISE_BY_ID[s.exerciseId]
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 8.dp, top = 6.dp, bottom = 6.dp)) {
        Text(ex?.name ?: s.exerciseId, style = MaterialTheme.typography.bodyLarge)
        Note("${s.sets} × ${s.repMin}–${s.repMax}${repUnit(s.exerciseId)} · rest ${s.restSec / 60}:${"%02d".format(s.restSec % 60)}" + if (s.note.isNotBlank()) " · ${s.note}" else "")
    }
}

/** What "reps" means for an exercise: reps, seconds, minutes or metres. */
fun repUnit(exerciseId: String): String {
    val e = EXERCISE_BY_ID[exerciseId] ?: return ""
    return when {
        e.pattern == com.abeernch.fitcoach.gym.Pattern.CARDIO -> " min"
        e.pattern == com.abeernch.fitcoach.gym.Pattern.CARRY -> " m"
        e.pattern == com.abeernch.fitcoach.gym.Pattern.CORE_STABLE && e.kind == com.abeernch.fitcoach.gym.Kind.BODYWEIGHT -> " s"
        else -> ""
    }
}

/**
 * Sessions per week and, per exercise, the best estimated one-rep max in the last 4 weeks against the
 * 8 weeks before, which shows whether strength is being kept during the diet.
 */
@Composable
private fun StrengthCard(recent: List<GymSession>, sets: List<SetLog>, t: Long, onExercise: (String) -> Unit) {
    FitCard(Modifier.testTag("strength_card")) {
        if (recent.isEmpty()) Note("Log workouts to see sessions per week, personal records and whether strength is holding.")
        else StrengthBody(recent, sets, t, onExercise)
    }
}

@Composable
private fun StrengthBody(recent: List<GymSession>, sets: List<SetLog>, t: Long, onExercise: (String) -> Unit) {
    Column {
        val weeks = (0 until 8).map { w -> recent.count { it.day in (t - 7 * (w + 1) + 1)..(t - 7 * w) } }.reversed()
        Text("Sessions per week, last 8 weeks", style = MaterialTheme.typography.titleSmall)
        val track = LocalExtra.current.track
        Canvas(Modifier.fillMaxWidth().height(70.dp).padding(vertical = 4.dp)) {
            val maxV = maxOf(4, weeks.maxOrNull() ?: 0).toFloat()
            val bw = size.width / weeks.size
            weeks.forEachIndexed { i, v ->
                val h = (v / maxV) * size.height
                drawRect(if (v == 0) track else Palette.Protein, Offset(i * bw + bw * 0.2f, size.height - h.coerceAtLeast(2f)), Size(bw * 0.6f, h.coerceAtLeast(2f)))
            }
        }
        val sessionDay = recent.associate { it.id to it.day }
        val withDay = sets.mapNotNull { s -> sessionDay[s.sessionId]?.let { s to it } }
        val changes = withDay.groupBy { it.first.exerciseId }.mapNotNull { (id, list) ->
            val now = list.filter { it.second > t - 28 }.maxOfOrNull { Progression.e1rm(it.first.weightKg, it.first.reps) } ?: return@mapNotNull null
            val before = list.filter { it.second <= t - 28 }.maxOfOrNull { Progression.e1rm(it.first.weightKg, it.first.reps) }
            if (now <= 0) null else Triple(id, now, before)
        }.sortedByDescending { it.second }
        if (changes.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Estimated 1-rep max (last 4 weeks vs before)", style = MaterialTheme.typography.titleSmall)
            changes.take(8).forEach { (id, now, before) ->
                Row(Modifier.fillMaxWidth().clickable { onExercise(id) }.padding(vertical = 5.dp)) {
                    Text(EXERCISE_BY_ID[id]?.name ?: id, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    val delta = before?.let { now - it }
                    Text(
                        "${Progression.fmt((now * 2).roundToInt() / 2.0)} kg" + (delta?.let { " (${if (it >= 0) "+" else ""}${Progression.fmt((it * 2).roundToInt() / 2.0)})" } ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = when { delta == null -> MaterialTheme.colorScheme.onSurface; delta >= 0 -> Palette.Accent; else -> Palette.Warning },
                    )
                }
            }
            Note("Estimated from your best set with the Epley formula. Holding these while weight drops means muscle is being kept.")
        }
    }
}
