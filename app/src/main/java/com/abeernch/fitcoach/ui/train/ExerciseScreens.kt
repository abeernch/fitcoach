package com.abeernch.fitcoach.ui.train

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.abeernch.fitcoach.FitApp
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.SetLog
import com.abeernch.fitcoach.data.splitList
import com.abeernch.fitcoach.gym.EXERCISES
import com.abeernch.fitcoach.gym.EXERCISE_BY_ID
import com.abeernch.fitcoach.gym.Group
import com.abeernch.fitcoach.gym.Progression
import com.abeernch.fitcoach.gym.alternatives
import com.abeernch.fitcoach.gym.available
import com.abeernch.fitcoach.gym.stressesFrom
import com.abeernch.fitcoach.ui.FitCard
import com.abeernch.fitcoach.ui.LineChart
import com.abeernch.fitcoach.ui.Note
import com.abeernch.fitcoach.ui.PillChoice
import com.abeernch.fitcoach.ui.SectionLabel
import com.abeernch.fitcoach.ui.SubPage
import com.abeernch.fitcoach.ui.theme.LocalExtra
import com.abeernch.fitcoach.ui.theme.Palette
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ExerciseScreen(app: FitApp, id: String, profile: Profile, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val ex = EXERCISE_BY_ID[id]
    val context = LocalContext.current
    var history by remember(id) { mutableStateOf<List<List<SetLog>>>(emptyList()) }
    LaunchedEffect(id) { history = app.gymRepo.history(id) }
    val equipment = profile.equipment.splitList().toSet()
    val avoid = stressesFrom(profile.injuries + " " + profile.limitations)
    SubPage(ex?.name ?: id, onBack) {
        if (ex == null) Note("Unknown exercise.") else {
        FitCard {
            Text(ex.primary, style = MaterialTheme.typography.titleMedium)
            Note("${ex.group.label} · ${ex.pattern.label}" + if (ex.unilateral) " · one side at a time (log one side's reps)" else "")
            if (!ex.available(equipment)) Text("Needs equipment you did not list in your profile.", color = Palette.Warning, style = MaterialTheme.typography.bodySmall)
            if ((ex.stress intersect avoid).isNotEmpty()) Text("Loads a joint you listed (${(ex.stress intersect avoid).joinToString { it.name.lowercase() }}). Go light and stop if it hurts.", color = Palette.Warning, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    val q = Uri.encode("${ex.name} exercise proper form")
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$q")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                },
                shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("watch_demo"),
            ) { Icon(Icons.Outlined.PlayCircle, contentDescription = null); Text("  Watch a demonstration") }
            Note("Opens a YouTube search for this exercise. The app has no videos of its own.")
        }
        SectionLabel("How to do it")
        FitCard { Text(ex.steps, style = MaterialTheme.typography.bodyLarge) }
        SectionLabel("Form cues")
        FitCard { ex.cues.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) } }
        SectionLabel("Common mistakes")
        FitCard { ex.mistakes.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) } }

        SectionLabel("Your history")
        FitCard(Modifier.testTag("exercise_history")) {
            if (history.isEmpty()) Note("Not done yet.")
            else {
                val zone = ZoneId.systemDefault()
                val fmt = DateTimeFormatter.ofPattern("d MMM", Locale.US)
                val points = history.reversed().mapNotNull { l -> l.maxOfOrNull { Progression.e1rm(it.weightKg, it.reps) }?.takeIf { it > 0 }?.let { l.first().at / 86_400_000L to it } }
                if (points.size >= 2) {
                    Text("Estimated 1-rep max", style = MaterialTheme.typography.titleSmall)
                    LineChart(line = points.map { it.first to it.second }, color = Palette.Protein, height = 110.dp)
                }
                val best = history.flatten().maxByOrNull { Progression.e1rm(it.weightKg, it.reps) }
                if (best != null && best.weightKg > 0) Note("Best set: ${Progression.fmt(best.weightKg)} kg × ${best.reps} (≈${Progression.fmt(Progression.e1rm(best.weightKg, best.reps).toInt().toDouble())} kg 1-rep max)")
                Spacer(Modifier.height(6.dp))
                history.take(8).forEach { l ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(Instant.ofEpochMilli(l.first().at).atZone(zone).format(fmt), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 12.dp))
                        Text(l.joinToString(", ") { s -> if (s.weightKg > 0) "${Progression.fmt(s.weightKg)} × ${s.reps}" else "${s.reps}" }, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        SectionLabel("Alternatives")
        FitCard(padding = 10.dp) {
            alternatives(ex, equipment, avoid).take(8).forEach { a ->
                Column(Modifier.fillMaxWidth().clickable { onOpen(a.id) }.padding(8.dp)) {
                    Text(a.name, style = MaterialTheme.typography.bodyLarge)
                    Note(if (a.available(equipment)) a.primary else "Needs equipment you did not list")
                }
                HorizontalDivider(color = LocalExtra.current.faint)
            }
        }
        }
    }
}

@Composable
fun LibraryScreen(profile: Profile, onBack: () -> Unit, onOpen: (String) -> Unit) {
    var group by remember { mutableStateOf(Group.CHEST) }
    var q by remember { mutableStateOf("") }
    val equipment = profile.equipment.splitList().toSet()
    val list = EXERCISES.filter { if (q.isBlank()) it.group == group else it.name.contains(q.trim(), ignoreCase = true) || it.primary.contains(q.trim(), ignoreCase = true) }
        .sortedBy { !it.available(equipment) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("library_back")) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
            Text("Exercise library", style = MaterialTheme.typography.headlineSmall)
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            OutlinedTextField(value = q, onValueChange = { q = it }, singleLine = true, placeholder = { Text("Search exercises or muscles") },
                shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().testTag("library_search"))
            Spacer(Modifier.height(8.dp))
            if (q.isBlank()) PillChoice(Group.entries.map { it.name to it.label }, setOf(group.name), "grp") { group = Group.valueOf(it) }
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            items(list, key = { it.id }) { e ->
                Column(Modifier.fillMaxWidth().clickable { onOpen(e.id) }.padding(vertical = 10.dp).testTag("lib_${e.id}")) {
                    Text(e.name, style = MaterialTheme.typography.bodyLarge, color = if (e.available(equipment)) MaterialTheme.colorScheme.onSurface else LocalExtra.current.subtle)
                    Note(e.primary + if (e.available(equipment)) "" else " · needs equipment you did not list")
                }
                HorizontalDivider(color = LocalExtra.current.faint)
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}
