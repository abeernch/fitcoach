package com.abeernch.fitcoach.ui

import androidx.compose.foundation.background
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.abeernch.fitcoach.data.NutritionTarget
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.Repository
import com.abeernch.fitcoach.data.splitList
import com.abeernch.fitcoach.domain.Units
import com.abeernch.fitcoach.ui.onboarding.EQUIPMENT
import com.abeernch.fitcoach.ui.theme.LocalExtra
import com.abeernch.fitcoach.ui.theme.Palette
import java.time.LocalDate

@Composable
fun NutritionScreen(repo: Repository, profile: Profile, onSettings: () -> Unit) {
    val target by repo.currentTarget.collectAsState(initial = null)
    val history by repo.targetHistory.collectAsState(initial = emptyList())
    TabPage("Food", subtitle = dayLabel(LocalDate.now().toEpochDay()), onSettings = onSettings) {
        val t = target
        if (t == null) Note("Working out your targets…") else NutritionBody(t, history, profile)
    }
}

@Composable
private fun NutritionBody(t: NutritionTarget, history: List<NutritionTarget>, profile: Profile) {
    Column {
        FitCard(Modifier.testTag("food_targets")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ring(0f, Palette.Calories, size = 120.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Units.thousands(t.calories), style = MaterialTheme.typography.headlineSmall)
                        Text("kcal left", style = MaterialTheme.typography.labelSmall, color = LocalExtra.current.subtle)
                    }
                }
                Spacer(Modifier.width(18.dp))
                Column {
                    Stat("Budget", Units.thousands(t.calories), "kcal", Palette.Calories)
                    Spacer(Modifier.height(6.dp))
                    Stat("Eaten", "–", "kcal")
                }
            }
            Spacer(Modifier.height(10.dp))
            TargetBar("Protein", null, t.proteinG, "g", Palette.Protein)
            TargetBar("Carbohydrate", null, t.carbsG, "g", Palette.Carbs)
            TargetBar("Fat", null, t.fatG, "g", Palette.Fat)
            TargetBar("Fibre", null, t.fibreG, "g", Palette.Fibre)
            TargetBar("Water", null, t.waterMl, "ml", Palette.Water)
        }

        SectionLabel("Meals")
        FitCard {
            listOf("Breakfast" to profile.breakfastMin, "Lunch" to profile.lunchMin, "Snack" to profile.snackMin, "Dinner" to profile.dinnerMin).forEach { (name, min) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text("%02d:%02d".format(min / 60, min % 60), color = LocalExtra.current.subtle)
                }
            }
            Note("Search, meal photos, barcode scanning, saved meals and reminders are the next build.")
        }

        SectionLabel("How your budget is set")
        FitCard {
            Line("Resting energy", "${Units.thousands(t.bmr)} kcal")
            Line("Estimated daily expenditure", "${Units.thousands(t.tdee)} kcal")
            Line("Deficit", "−${Units.thousands(t.deficit)} kcal")
            Line("Budget", "${Units.thousands(t.calories)} kcal", bold = true)
            Spacer(Modifier.height(8.dp))
            Note("A deficit of ${t.deficit} kcal a day is about ${Units.round1(t.deficit * 7 / 7700.0)} kg a week. Exercise is already in the expenditure, so it is not added to the budget again.")
        }

        if (history.size > 1) {
            SectionLabel("Target changes")
            FitCard {
                history.forEach { h ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(dayLabel(h.fromDay), style = MaterialTheme.typography.titleSmall)
                            Text(h.reason, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle)
                        }
                        Text("${Units.thousands(h.calories)} kcal")
                    }
                }
            }
        }
    }
}

@Composable
fun WorkoutsScreen(profile: Profile, onSettings: () -> Unit) {
    TabPage("Training", onSettings = onSettings) {
        SectionLabel("Your week")
        FitCard {
            val todayIndex = LocalDate.now().dayOfWeek.value - 1
            DAY_NAMES.forEachIndexed { i, d ->
                val gym = profile.gymDays and (1 shl i) != 0
                val run = profile.runDays and (1 shl i) != 0
                val text = when {
                    gym && run -> "Gym + run"
                    gym -> "Gym · ${profile.gymMinutes} min"
                    run -> "Run"
                    else -> "Rest"
                }
                val color = when { gym -> Palette.Protein; run -> Palette.Accent; else -> LocalExtra.current.track }
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                    Spacer(Modifier.width(12.dp))
                    Text(d, style = if (i == todayIndex) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge, modifier = Modifier.width(52.dp))
                    Text(text, style = MaterialTheme.typography.bodyLarge, color = if (gym || run) MaterialTheme.colorScheme.onSurface else LocalExtra.current.subtle)
                    if (i == todayIndex) {
                        Spacer(Modifier.weight(1f))
                        Text("Today", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        SectionLabel("Running")
        FitCard {
            Line("Runs per week", "${Integer.bitCount(profile.runDays)}")
            Line("Weekly distance now", if (profile.runKmPerWeek > 0) "${Units.round1(profile.runKmPerWeek)} km" else "–")
            Line("Recent 5K", profile.best5kSeconds?.let { "%d:%02d".format(it / 60, it % 60) } ?: "–")
            if (profile.runningGoal.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Note("Goal: ${profile.runningGoal}")
            }
        }
        SectionLabel("Equipment")
        FitCard {
            val have = profile.equipment.splitList().toSet()
            Text(EQUIPMENT.filter { it.first in have }.joinToString(", ") { it.second }.ifEmpty { "None selected" }, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(12.dp))
        Note("The programme itself (exercises with sets, reps, loads, form notes and alternatives, run paces, workout logging and progressive overload) is the gym and running build.")
    }
}

@Composable
fun ActivityScreen(profile: Profile, onSettings: () -> Unit) {
    TabPage("Activity", onSettings = onSettings) {
        FitCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(LocalExtra.current.track))
                Spacer(Modifier.width(10.dp))
                Text("Watch not connected", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            Note("Route: Amazfit T-Rex 2 → Zepp app → Health Connect → FitCoach. Zepp has no public API for personal apps, so Health Connect is the supported path. Zepp writes new data there after each watch sync.")
        }
        SectionLabel("What will come in")
        FitCard {
            listOf(
                "Steps and distance", "Active and total calories", "Resting and average heart rate", "Workouts with heart-rate data",
                "Sleep duration and stages", "Blood oxygen", "Weight, if logged in Zepp",
            ).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) }
            Spacer(Modifier.height(6.dp))
            Note("Zepp's stress score is not a Health Connect data type, so it cannot come through this route. Your average of ${Units.thousands(profile.avgSteps)} steps from onboarding is used until real data arrives.")
        }
    }
}

@Composable
fun CoachScreen(onSettings: () -> Unit) {
    TabPage("Coach", onSettings = onSettings) {
        FitCard {
            Text("Your AI coach", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Note(
                "The coach will answer questions like \"how much protein is left today?\" or \"should I train today?\" from your logged food, " +
                    "workouts, weigh-ins and watch data, and explain its reasoning. It runs on Claude with your own API key, entered in Settings and kept encrypted on this phone."
            )
            Spacer(Modifier.height(6.dp))
            Note("It is built after food, watch and training data exist, so it has real data to work from.")
        }
    }
}

@Composable
fun Line(label: String, value: String, bold: Boolean = false, color: Color = Color.Unspecified) {
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(value, style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium, color = color)
        }
        HorizontalDivider(color = LocalExtra.current.faint)
    }
}
