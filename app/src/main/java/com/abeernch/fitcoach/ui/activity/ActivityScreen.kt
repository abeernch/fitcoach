package com.abeernch.fitcoach.ui.activity

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.abeernch.fitcoach.FitApp
import com.abeernch.fitcoach.data.CheckIn
import com.abeernch.fitcoach.data.DailyActivity
import com.abeernch.fitcoach.data.Planner
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.SleepNight
import com.abeernch.fitcoach.data.SyncState
import com.abeernch.fitcoach.data.Workout
import com.abeernch.fitcoach.data.today
import com.abeernch.fitcoach.domain.Readiness
import com.abeernch.fitcoach.domain.Recovery
import com.abeernch.fitcoach.domain.RecoveryInputs
import com.abeernch.fitcoach.domain.RecoveryResult
import com.abeernch.fitcoach.domain.Steps
import com.abeernch.fitcoach.domain.Units
import com.abeernch.fitcoach.health.Health
import com.abeernch.fitcoach.health.HealthStatus
import com.abeernch.fitcoach.ui.FitCard
import com.abeernch.fitcoach.ui.Line
import com.abeernch.fitcoach.ui.LineChart
import com.abeernch.fitcoach.ui.Note
import com.abeernch.fitcoach.ui.PillChoice
import com.abeernch.fitcoach.ui.Ring
import com.abeernch.fitcoach.ui.SectionLabel
import com.abeernch.fitcoach.ui.Stat
import com.abeernch.fitcoach.ui.TabPage
import com.abeernch.fitcoach.ui.dayLabel
import com.abeernch.fitcoach.ui.theme.LocalExtra
import com.abeernch.fitcoach.ui.theme.Palette
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/** Builds the recovery advice from what is stored. Shared by the Activity and Home tabs. */
fun recoveryFrom(days: List<DailyActivity>, sleep: List<SleepNight>, checkIn: CheckIn?): RecoveryResult {
    val t = today()
    val byDay = sleep.groupBy { it.day }.mapValues { (_, v) -> v.sumOf { it.asleepMin } }
    val zone = ZoneId.systemDefault()
    val bedtimes = sleep.filter { it.day > t - 8 }.map {
        val st = Instant.ofEpochMilli(it.start).atZone(zone)
        ((st.hour * 60 + st.minute) - 18 * 60 + 1440) % 1440
    }
    val dayMap = days.associateBy { it.day }
    return Recovery.assess(
        RecoveryInputs(
            lastSleepMin = byDay[t],
            priorSleepMin = (t - 7 until t).mapNotNull { byDay[it] },
            bedtimesMin = bedtimes,
            restingHrToday = dayMap[t]?.restingHr,
            restingHrHistory = (t - 14 until t).mapNotNull { dayMap[it]?.restingHr },
            exerciseMinByDay = (t - 30..t).map { dayMap[it]?.exerciseMin ?: 0 },
            energy = checkIn?.energy, soreness = checkIn?.soreness, stress = checkIn?.stress,
        )
    )
}

fun readinessColor(r: Readiness): Color = when (r) {
    Readiness.NORMAL -> Palette.Accent
    Readiness.REDUCED -> Palette.Warning
    Readiness.ACTIVE_RECOVERY -> Palette.Calories
    Readiness.REST -> Palette.Danger
    Readiness.UNKNOWN -> Color.Gray
}

fun ago(ms: Long): String {
    if (ms == 0L) return "never"
    val min = (System.currentTimeMillis() - ms) / 60_000
    return when {
        min < 1 -> "just now"
        min < 60 -> "$min min ago"
        min < 48 * 60 -> "${min / 60} h ago"
        else -> "${min / 1440} days ago"
    }
}

@Composable
fun ActivityScreen(app: FitApp, profile: Profile, currentKg: Double, onSettings: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = app.db.health()
    val t = today()
    var status by remember { mutableStateOf<HealthStatus?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val sync by remember { dao.observeSync() }.collectAsState(initial = null)
    val days by remember(t) { dao.observeDays(t - 30, t) }.collectAsState(initial = emptyList())
    val sleep by remember(t) { dao.observeSleep(t - 30, t) }.collectAsState(initial = emptyList())
    val workouts by remember(t) { dao.observeWorkouts(t - 30, t) }.collectAsState(initial = emptyList())
    val checkIn by remember(t) { dao.observeCheckIn(t) }.collectAsState(initial = null)

    fun runSync() {
        syncing = true; message = null
        scope.launch {
            val r = Health.sync(app)
            message = r.message
            syncing = false
            status = Health.status(app)
        }
    }

    val permissions = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        scope.launch {
            status = Health.status(app)
            if (status?.connected == true) runSync()
        }
    }

    // Each time the tab comes into view: check access, and import if the last run is over 15 minutes old.
    LifecycleResumeEffect(Unit) {
        scope.launch {
            val s = Health.status(app)
            status = s
            val last = dao.sync()?.lastSuccess ?: 0L
            if (s.connected && System.currentTimeMillis() - last > 15 * 60_000) runSync()
        }
        onPauseOrDispose { }
    }

    TabPage("Activity", subtitle = dayLabel(t), onSettings = onSettings) {
        ConnectionCard(status, sync, syncing, message,
            onConnect = { status?.let { permissions.launch(Health.permissionsToRequest(it)) } },
            onSync = { runSync() },
            onInstall = {
                val i = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${Health.PROVIDER}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(i) }
            },
        )

        val today = days.firstOrNull { it.day == t }
        val recovery = recoveryFrom(days, sleep, checkIn)
        SectionLabel("Training today")
        RecoveryCard(recovery, checkIn) { c -> scope.launch { dao.saveCheckIn(c) } }

        SectionLabel("Today")
        val recentSteps = days.filter { it.day in (t - 14) until t }.mapNotNull { it.steps }
        val target = Steps.target(recentSteps, profile.avgSteps)
        FitCard(Modifier.testTag("activity_today")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val steps = today?.steps ?: 0L
                Ring(steps.toFloat() / target, Palette.Accent, size = 110.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Units.thousands(steps.toInt()), style = MaterialTheme.typography.titleLarge)
                        Text("of ${Units.thousands(target)}", style = MaterialTheme.typography.labelSmall, color = LocalExtra.current.subtle)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Stat("Active energy", today?.activeKcal?.roundToInt()?.let { Units.thousands(it) } ?: "–", "kcal", Palette.Calories)
                    Spacer(Modifier.height(6.dp))
                    Stat("Distance", today?.distanceM?.let { Units.round1(it / 1000) } ?: "–", "km")
                }
            }
            Spacer(Modifier.height(10.dp))
            Row {
                Stat("Resting HR", today?.restingHr?.toString() ?: "–", "bpm", modifier = Modifier.weight(1f))
                Stat("Average HR", today?.avgHr?.toString() ?: "–", "bpm", modifier = Modifier.weight(1f))
                Stat("Blood O₂", today?.spo2?.let { "${it.roundToInt()}" } ?: "–", "%", modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Note("Step target ${Units.thousands(target)}: 10% above your recent average, between 7,000 and 12,000." +
                (today?.sources?.takeIf { it.isNotBlank() }?.let { " Data from $it." } ?: ""))
        }

        // Planned training energy (already in the food budget) against what the watch measured.
        val measured = days.filter { it.day in (t - 7) until t }.mapNotNull { it.activeKcal }
        if (measured.size >= 3) {
            val plan = Planner.plan(profile, currentKg)
            SectionLabel("Energy: plan against watch")
            FitCard {
                Line("Training in your food budget", "${plan.energy.trainingPerDay} kcal / day")
                Line("Watch active energy, 7-day average", "${measured.average().roundToInt()} kcal / day")
                Spacer(Modifier.height(6.dp))
                Note(
                    "The watch's active energy includes all movement, not only workouts, and wrist estimates often run 10 to 30% high. " +
                        "It is not added to your food budget (that would count exercise twice). The weekly review compares your weight trend " +
                        "with what you eat, which shows your real expenditure."
                )
            }
        }

        SectionLabel("Sleep")
        SleepCard(sleep, t)

        SectionLabel("Trends")
        TrendsCard(days, sleep, t, target)

        SectionLabel("Recent workouts")
        FitCard(padding = 12.dp) {
            if (workouts.isEmpty()) Note("Workouts recorded on the watch appear here after they reach Health Connect.")
            workouts.take(12).forEach { WorkoutRow(it) }
        }
    }
}

@Composable
private fun ConnectionCard(
    s: HealthStatus?, sync: SyncState?, syncing: Boolean, message: String?,
    onConnect: () -> Unit, onSync: () -> Unit, onInstall: () -> Unit,
) {
    FitCard(Modifier.testTag("hc_card")) {
        val (dot, title) = when {
            s == null -> LocalExtra.current.track to "Checking Health Connect…"
            s.sdk == HealthConnectClient.SDK_UNAVAILABLE -> Palette.Danger to "Health Connect is not available"
            s.sdk == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Palette.Warning to "Health Connect needs installing or updating"
            !s.connected -> Palette.Warning to "Watch not connected"
            sync?.lastError?.isNotBlank() == true -> Palette.Warning to "Connected, last sync had a problem"
            else -> Palette.Accent to "Connected to Health Connect"
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("hc_title"))
        }
        Spacer(Modifier.height(6.dp))
        when {
            s == null -> Unit
            s.sdk == HealthConnectClient.SDK_UNAVAILABLE -> Note("This phone cannot run Health Connect (it needs Android 9 or later with Google Play).")
            s.sdk == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> {
                Note("Install or update Health Connect from the Play Store, then come back.")
                OutlinedButton(onClick = onInstall, shape = RoundedCornerShape(14.dp)) { Text("Open Play Store") }
            }
            !s.connected -> {
                Note("Your T-Rex 2 syncs to the Zepp app, Zepp writes to Health Connect, and FitCoach reads from there. Zepp has no public API for personal apps, so this is the supported route.")
                Spacer(Modifier.height(6.dp))
                Note("1. In Zepp: Profile > Add accounts (third-party) > Health Connect, and allow all data types.\n2. Here: tap Connect and allow everything.")
                Spacer(Modifier.height(8.dp))
                Button(onClick = onConnect, shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("hc_connect")) { Text("Connect") }
            }
            else -> {
                Note("Last successful sync: ${ago(sync?.lastSuccess ?: 0)}" + (sync?.takeIf { it.lastSuccess > 0 }?.let { " (${it.lastCount} records)" } ?: "") + ".")
                sync?.lastError?.takeIf { it.isNotBlank() }?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("hc_error")) }
                message?.let { Note(it, Modifier.testTag("hc_message")) }
                if (s.missing.isNotEmpty()) {
                    Note("${s.missing.size} data types not allowed. Some numbers will be missing.")
                }
                when {
                    s.backgroundAvailable && !s.background -> Note("Background import is off. Allow \"Access data in the background\" to import hourly without opening the app.")
                    !s.backgroundAvailable -> Note("Health Connect on this phone cannot be read in the background. FitCoach imports each time you open it.")
                    else -> Note("Imports hourly in the background, and whenever you open this tab.")
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = onSync, enabled = !syncing, shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("hc_sync")) { Text(if (syncing) "Syncing…" else "Sync now") }
                    if (s.missing.isNotEmpty() || (s.backgroundAvailable && !s.background)) {
                        OutlinedButton(onClick = onConnect, shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("hc_grant")) { Text("Allow more") }
                    }
                    if (syncing) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                }
                Spacer(Modifier.height(6.dp))
                Note("Zepp writes to Health Connect after the watch syncs with the Zepp app, so new data can take a while to appear.")
            }
        }
    }
}

@Composable
private fun RecoveryCard(r: RecoveryResult, checkIn: CheckIn?, onCheckIn: (CheckIn) -> Unit) {
    var energy by remember(checkIn) { mutableIntStateOf(checkIn?.energy ?: 0) }
    var soreness by remember(checkIn) { mutableIntStateOf(checkIn?.soreness ?: 0) }
    var stress by remember(checkIn) { mutableIntStateOf(checkIn?.stress ?: 0) }
    var open by remember { mutableStateOf(false) }
    FitCard(Modifier.testTag("recovery_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(readinessColor(r.readiness)))
            Spacer(Modifier.width(10.dp))
            Text(r.readiness.label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("readiness"))
        }
        Spacer(Modifier.height(4.dp))
        Text(r.readiness.advice, style = MaterialTheme.typography.bodyMedium)
        if (r.reasons.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            r.reasons.forEach { Note("• $it") }
        }
        Spacer(Modifier.height(8.dp))
        if (r.askHowYouFeel || open || checkIn != null) {
            HorizontalDivider(color = LocalExtra.current.faint)
            Spacer(Modifier.height(8.dp))
            Text(if (checkIn == null) "How do you feel today?" else "Today's check-in", style = MaterialTheme.typography.titleSmall)
            Scale("Energy", "drained", "fresh", energy, "ci_energy") { energy = it }
            Scale("Soreness", "none", "very sore", soreness, "ci_sore") { soreness = it }
            Scale("Stress", "calm", "very stressed", stress, "ci_stress") { stress = it }
            Button(
                onClick = { onCheckIn(CheckIn(today(), energy, soreness, stress, System.currentTimeMillis())); open = false },
                enabled = energy > 0 && soreness > 0 && stress > 0,
                shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("ci_save"),
            ) { Text(if (checkIn == null) "Save" else "Update") }
        } else {
            OutlinedButton(onClick = { open = true }, shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("ci_open")) { Text("Add how I feel") }
        }
        Spacer(Modifier.height(6.dp))
        Note("A guide from sleep, resting heart rate, recent training and how you feel. Watch sleep and recovery figures are estimates, not a medical assessment.")
    }
}

@Composable
private fun Scale(label: String, low: String, high: String, value: Int, tag: String, onChange: (Int) -> Unit) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text("$label (1 $low, 5 $high)", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle)
        PillChoice((1..5).map { it.toString() to it.toString() }, if (value > 0) setOf(value.toString()) else emptySet(), tag) { onChange(it.toInt()) }
    }
}

@Composable
private fun SleepCard(sleep: List<SleepNight>, t: Long) {
    FitCard(Modifier.testTag("sleep_card")) {
        val last = sleep.filter { it.day == t }
        if (last.isEmpty()) {
            Note("No sleep recorded for last night yet. Wear the watch to bed and let it sync with Zepp in the morning.")
        } else {
            val asleep = last.sumOf { it.asleepMin }
            Text("${asleep / 60} h ${asleep % 60} min asleep", style = MaterialTheme.typography.headlineSmall)
            val main = last.maxBy { it.asleepMin }
            val zone = ZoneId.systemDefault()
            val f = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
            Note("${Instant.ofEpochMilli(main.start).atZone(zone).format(f)} to ${Instant.ofEpochMilli(main.end).atZone(zone).format(f)}")
            val deep = last.sumOf { it.deepMin }; val light = last.sumOf { it.lightMin }; val rem = last.sumOf { it.remMin }; val awake = last.sumOf { it.awakeMin }
            if (deep + light + rem > 0) {
                Spacer(Modifier.height(8.dp))
                StackBar(listOf(deep to Color(0xFF4338CA), light to Color(0xFF60A5FA), rem to Color(0xFFA78BFA), awake to Color(0xFFFBBF24)))
                Spacer(Modifier.height(4.dp))
                Note("Deep $deep min · Light $light min · REM $rem min · Awake $awake min")
            }
        }
        val week = (t - 6..t).mapNotNull { d -> sleep.filter { it.day == d }.takeIf { it.isNotEmpty() }?.sumOf { it.asleepMin } }
        if (week.size >= 3) {
            Spacer(Modifier.height(8.dp))
            val avg = week.average().roundToInt()
            Line("7-night average", "${avg / 60} h ${avg % 60} min")
        }
    }
}

@Composable
private fun StackBar(parts: List<Pair<Int, Color>>) {
    val total = parts.sumOf { it.first }.coerceAtLeast(1)
    Canvas(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp))) {
        var x = 0f
        parts.forEach { (v, c) -> val w = v.toFloat() / total * size.width; drawRect(c, Offset(x, 0f), Size(w, size.height)); x += w }
    }
}

@Composable
private fun TrendsCard(days: List<DailyActivity>, sleep: List<SleepNight>, t: Long, stepTarget: Int) {
    var span by remember { mutableIntStateOf(7) }
    FitCard(Modifier.testTag("trends")) {
        PillChoice(listOf("7" to "7 days", "30" to "30 days"), setOf(span.toString()), "trend") { span = it.toInt() }
        val range = (t - span + 1..t).toList()
        val byDay = days.associateBy { it.day }
        Text("Steps", style = MaterialTheme.typography.titleSmall)
        Bars(range.map { (byDay[it]?.steps ?: 0L).toDouble() }, stepTarget.toDouble(), Palette.Accent)
        val stepDays = range.mapNotNull { byDay[it]?.steps }
        if (stepDays.isNotEmpty()) Note("Average ${Units.thousands(stepDays.average().roundToInt())} a day over ${stepDays.size} days with data.")
        Spacer(Modifier.height(12.dp))
        Text("Sleep (hours)", style = MaterialTheme.typography.titleSmall)
        val sleepH = range.map { d -> sleep.filter { it.day == d }.sumOf { it.asleepMin } / 60.0 }
        Bars(sleepH, 7.0, Color(0xFF6366F1))
        Spacer(Modifier.height(12.dp))
        val rhr = range.mapNotNull { d -> byDay[d]?.restingHr?.let { d to it.toDouble() } }
        if (rhr.size >= 2) {
            Text("Resting heart rate", style = MaterialTheme.typography.titleSmall)
            LineChart(line = rhr, color = Palette.Danger, height = 110.dp)
            Note("A rise of 5 or more above your usual can mean poor recovery, illness or stress.")
        }
        val active = range.mapNotNull { byDay[it]?.activeKcal }
        if (active.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Line("Average active energy", "${active.average().roundToInt()} kcal / day")
        }
    }
}

/** Daily bars with a dashed target line. */
@Composable
private fun Bars(values: List<Double>, target: Double, color: Color, height: Dp = 90.dp) {
    val track = LocalExtra.current.track
    val subtle = LocalExtra.current.subtle
    Canvas(Modifier.fillMaxWidth().height(height).padding(vertical = 4.dp)) {
        val maxV = maxOf(target * 1.2, values.maxOrNull() ?: 0.0, 1.0)
        val bw = size.width / values.size.coerceAtLeast(1)
        values.forEachIndexed { i, v ->
            val h = (v / maxV).toFloat() * size.height
            drawRect(if (v <= 0) track else color, Offset(i * bw + bw * 0.15f, size.height - h.coerceAtLeast(2f)), Size(bw * 0.7f, h.coerceAtLeast(2f)))
        }
        val y = size.height - (target / maxV).toFloat() * size.height
        var x = 0f
        while (x < size.width) { drawLine(subtle, Offset(x, y), Offset(minOf(x + 10f, size.width), y), 2f); x += 18f }
    }
}

@Composable
private fun WorkoutRow(w: Workout) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(w.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(dayLabel(w.day), style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle)
        }
        val parts = listOfNotNull(
            "${w.durationMin} min",
            w.distanceM?.takeIf { it > 0 }?.let { "${Units.round1(it / 1000)} km" },
            w.activeKcal?.let { "${it.roundToInt()} kcal" },
            w.avgHr?.let { "avg $it bpm" },
            w.maxHr?.let { "max $it" },
        )
        Note(parts.joinToString(" · ") + " · ${w.source}")
        val zones = w.zoneMinutes.split("|").mapNotNull { it.toDoubleOrNull() }
        if (zones.size == 5 && zones.sum() > 0) {
            Spacer(Modifier.height(4.dp))
            StackBar(zones.mapIndexed { i, z -> z.roundToInt() to ZONE_COLORS[i] })
            Note("Zones 1 to 5: " + zones.joinToString(" · ") { "${it.roundToInt()} min" })
        }
        HorizontalDivider(color = LocalExtra.current.faint, modifier = Modifier.padding(top = 8.dp))
    }
}

private val ZONE_COLORS = listOf(Color(0xFF94A3B8), Color(0xFF60A5FA), Color(0xFF34D399), Color(0xFFF59E0B), Color(0xFFEF4444))
