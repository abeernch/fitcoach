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
