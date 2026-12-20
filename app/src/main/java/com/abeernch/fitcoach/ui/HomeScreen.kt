package com.abeernch.fitcoach.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.abeernch.fitcoach.Tab
import com.abeernch.fitcoach.data.FoodRepo
import com.abeernch.fitcoach.data.HealthDao
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.Repository
import com.abeernch.fitcoach.data.WeightEntry
import com.abeernch.fitcoach.data.today
import com.abeernch.fitcoach.data.totals
import com.abeernch.fitcoach.domain.Steps
import com.abeernch.fitcoach.domain.Trend
import com.abeernch.fitcoach.ui.activity.readinessColor
import com.abeernch.fitcoach.ui.activity.recoveryFrom
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import com.abeernch.fitcoach.domain.Units
import com.abeernch.fitcoach.ui.theme.LocalExtra
import com.abeernch.fitcoach.ui.theme.Palette
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun HomeScreen(repo: Repository, food: FoodRepo, health: HealthDao, profile: Profile, weights: List<WeightEntry>, onSettings: () -> Unit, onOpen: (Tab) -> Unit) {
    val hDays by remember { health.observeDays(today() - 30, today()) }.collectAsState(initial = emptyList())
    val hSleep by remember { health.observeSleep(today() - 30, today()) }.collectAsState(initial = emptyList())
    val hCheck by remember { health.observeCheckIn(today()) }.collectAsState(initial = null)
    val target by repo.currentTarget.collectAsState(initial = null)
    val day = today()
    val logs by remember(day) { food.dayLogs(day) }.collectAsState(initial = emptyList())
    val water by remember(day) { food.dayWater(day) }.collectAsState(initial = 0)
    val eaten = logs.totals()
    val scope = rememberCoroutineScope()
    var logging by remember { mutableStateOf(false) }
    val metric = profile.metric

    val trend = remember(weights) { repo.trendOf(weights) }
    val current = trend.lastOrNull()?.trend ?: profile.startWeightKg
    val toLose = (profile.startWeightKg - profile.targetWeightKg).coerceAtLeast(0.01)
    val lost = profile.startWeightKg - current
    val remaining = (current - profile.targetWeightKg).coerceAtLeast(0.0)
    val fraction = (lost / toLose).toFloat()
    val rate = remember(trend) { Trend.weeklyRate(trend) }

    val hour = LocalTime.now().hour
    val greeting = when { hour < 12 -> "Good morning"; hour < 17 -> "Good afternoon"; else -> "Good evening" }
    val who = profile.name.takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""

    TabPage(title = "$greeting$who", subtitle = dayLabel(today()), onSettings = onSettings) {
        // Weight progress
        FitCard(Modifier.testTag("card_weight")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ring(fraction, Palette.Accent, size = 118.dp, stroke = 11.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${(fraction.coerceIn(0f, 1f) * 100).toInt()}%", style = MaterialTheme.typography.headlineSmall)
                        Text("of goal", style = MaterialTheme.typography.labelSmall, color = LocalExtra.current.subtle)
                    }
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Stat("Current (trend)", Units.round1(Units.kgToDisplay(current, metric)), Units.weightUnit(metric))
                    Spacer(Modifier.height(8.dp))
                    Row {
                        if (lost >= 0) Stat("Lost", Units.round1(Units.kgToDisplay(lost, metric)), Units.weightUnit(metric), Palette.Accent, Modifier.weight(1f))
                        else Stat("Gained", Units.round1(Units.kgToDisplay(-lost, metric)), Units.weightUnit(metric), Palette.Warning, Modifier.weight(1f))
                        Stat("To go", Units.round1(Units.kgToDisplay(remaining, metric)), Units.weightUnit(metric), modifier = Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Note(
                when {
                    rate == null -> "Weigh in daily for a week to see your weekly rate. Target ${Units.weight(profile.targetWeightKg, metric)}."
                    rate < 0 -> "Losing ${Units.weight(abs(rate), metric, 2)} a week on the trend. Target ${Units.weight(profile.targetWeightKg, metric)}."
                    else -> "Trend is up ${Units.weight(rate, metric, 2)} a week. Target ${Units.weight(profile.targetWeightKg, metric)}."
                }
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = { logging = true }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().testTag("log_weight")) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Log weight")
            }
        }

        // Today's food targets
        SectionLabel("Today's food")
        FitCard(Modifier.clickable { onOpen(Tab.FOOD) }.testTag("card_food")) {
            val t = target
            if (t == null) {
                Note("Working out your targets…")
            } else {
                val left = t.calories - eaten.kcal
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring((eaten.kcal / t.calories).toFloat(), if (left < 0) Palette.Danger else Palette.Calories, size = 92.dp, stroke = 9.dp) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(Units.thousands(abs(left).roundToInt()), style = MaterialTheme.typography.titleMedium)
                            Text(if (left >= 0) "kcal left" else "kcal over", style = MaterialTheme.typography.labelSmall, color = LocalExtra.current.subtle)
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Stat("Target", Units.thousands(t.calories), "kcal", Palette.Calories)
                            Stat("Eaten", Units.thousands(eaten.kcal.roundToInt()), "kcal", modifier = Modifier.testTag("home_eaten"))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                TargetBar("Protein", eaten.protein.roundToInt(), t.proteinG, "g", Palette.Protein)
                TargetBar("Carbs", eaten.carbs.roundToInt(), t.carbsG, "g", Palette.Carbs)
                TargetBar("Fat", eaten.fat.roundToInt(), t.fatG, "g", Palette.Fat)
                TargetBar("Water", water, t.waterMl, "ml", Palette.Water)
                if (logs.isEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Note("Nothing logged yet today. Tap to add food.")
                }
            }
        }

        // Today's training from the weekly plan
        SectionLabel("Today's training")
        FitCard(Modifier.clickable { onOpen(Tab.TRAIN) }) {
            val dow = LocalDate.now().dayOfWeek.value - 1
            val gym = profile.gymDays and (1 shl dow) != 0
            val run = profile.runDays and (1 shl dow) != 0
            Text(
                when {
                    gym && run -> "Gym and run day"
                    gym -> "Gym day · ${profile.gymMinutes} min"
                    run -> "Run day"
                    else -> "Rest day"
                },
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(4.dp))
            Note("Gym: ${daysText(profile.gymDays)}. Runs: ${daysText(profile.runDays)}.")
            Note("The full programme with exercises and paces arrives with the gym and running build.")
        }

        // Watch data and today's recovery advice
        SectionLabel("Steps, sleep and recovery")
        FitCard(Modifier.clickable { onOpen(Tab.ACTIVITY) }.testTag("card_activity")) {
            val td = hDays.firstOrNull { it.day == day }
            val slept = hSleep.filter { it.day == day }.sumOf { it.asleepMin }
            val target = Steps.target(hDays.filter { it.day in (day - 14) until day }.mapNotNull { it.steps }, profile.avgSteps)
            Row {
                Stat("Steps", td?.steps?.let { Units.thousands(it.toInt()) } ?: "–", "/ ${Units.thousands(target)}", modifier = Modifier.weight(1.3f))
                Stat("Active", td?.activeKcal?.roundToInt()?.toString() ?: "–", "kcal", modifier = Modifier.weight(1f))
                Stat("Sleep", if (slept > 0) "${slept / 60}h ${slept % 60}m" else "–", modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            val rec = recoveryFrom(hDays, hSleep, hCheck)
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Box(Modifier.size(10.dp).clip(androidx.compose.foundation.shape.CircleShape).background(readinessColor(rec.readiness)))
                Spacer(Modifier.width(8.dp))
                Text(rec.readiness.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("home_readiness"))
            }
            Note(rec.readiness.advice)
            if (hDays.isEmpty()) Note("Connect the watch on the Activity tab to fill these in.")
        }

        // Weight trend chart
        if (trend.size >= 2) {
            SectionLabel("Weight, last 30 days")
            FitCard(Modifier.clickable { onOpen(Tab.PROGRESS) }) {
                val cut = today() - 30
                val shown = trend.filter { it.day >= cut }
                LineChart(
                    line = shown.map { it.day to Units.kgToDisplay(it.trend, metric) },
                    raw = shown.mapNotNull { p -> p.raw?.let { p.day to Units.kgToDisplay(it, metric) } },
                    color = Palette.Trend,
                    height = 130.dp,
                )
                if (weights.any { it.source == "demo" }) {
                    Spacer(Modifier.height(6.dp))
                    Text("Includes demo data (test build only)", style = MaterialTheme.typography.labelSmall, color = Palette.Warning)
                }
            }
        }
    }

    if (logging) {
        WeightDialog(metric, onDismiss = { logging = false }) { kg ->
            logging = false
            scope.launch { repo.addWeight(kg) }
        }
    }
}
