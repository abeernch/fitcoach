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
