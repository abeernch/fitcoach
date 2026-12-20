package com.abeernch.fitcoach.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.abeernch.fitcoach.data.Measurement
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.Repository
import com.abeernch.fitcoach.data.WeightEntry
import com.abeernch.fitcoach.data.sexEnum
import com.abeernch.fitcoach.data.today
import com.abeernch.fitcoach.domain.Energy
import com.abeernch.fitcoach.domain.Trend
import com.abeernch.fitcoach.domain.Units
import com.abeernch.fitcoach.ui.theme.LocalExtra
import com.abeernch.fitcoach.ui.theme.Palette
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ceil

@Composable
fun ProgressScreen(
    repo: Repository,
    profile: Profile,
    weights: List<WeightEntry>,
    measurements: List<Measurement>,
    onSettings: () -> Unit,
    onAddMeasurement: () -> Unit,
) {
    val metric = profile.metric
    val scope = rememberCoroutineScope()
    var logging by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<WeightEntry?>(null) }
    var deletingM by remember { mutableStateOf<Measurement?>(null) }
    var range by remember { mutableIntStateOf(90) }
    val trend = remember(weights) { repo.trendOf(weights) }
    val rate = remember(trend) { Trend.weeklyRate(trend) }
    val current = trend.lastOrNull()?.trend ?: profile.startWeightKg

    TabPage("Progress", onSettings = onSettings) {
        FitCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat("Start", Units.round1(Units.kgToDisplay(profile.startWeightKg, metric)), Units.weightUnit(metric))
                Stat("Now (trend)", Units.round1(Units.kgToDisplay(current, metric)), Units.weightUnit(metric), Palette.Accent)
                Stat("Target", Units.round1(Units.kgToDisplay(profile.targetWeightKg, metric)), Units.weightUnit(metric))
            }
            Spacer(Modifier.height(14.dp))
            PillChoice(listOf("30" to "30 days", "90" to "90 days", "3650" to "All"), setOf(range.toString()), "range") { range = it.toInt() }
            val cut = today() - range
            val shown = trend.filter { it.day >= cut }
            if (shown.size >= 2) {
                LineChart(
                    line = shown.map { it.day to Units.kgToDisplay(it.trend, metric) },
                    raw = shown.mapNotNull { p -> p.raw?.let { p.day to Units.kgToDisplay(it, metric) } },
                    color = Palette.Trend,
                    target = Units.kgToDisplay(profile.targetWeightKg, metric),
                    modifier = Modifier.testTag("weight_chart"),
                )
                Spacer(Modifier.height(6.dp))
                Note("Dots are weigh-ins. The line is the smoothed trend, so one salty meal or a heavy workout does not move it much. Dashes mark the target.")
            } else {
                Note("Two or more weigh-ins on different days draw the chart.")
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = LocalExtra.current.faint)
            Spacer(Modifier.height(10.dp))
            if (rate == null) {
                Note("The weekly rate needs at least a week of weigh-ins.")
            } else {
                val remaining = current - profile.targetWeightKg
                Text(
                    if (rate < 0) "Losing ${Units.weight(abs(rate), metric, 2)} per week (last 3 weeks)" else "Gaining ${Units.weight(rate, metric, 2)} per week (last 3 weeks)",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (rate < -0.05 && remaining > 0) {
                    val weeks = ceil(remaining / abs(rate)).toInt()
                    Note("At this rate you reach ${Units.weight(profile.targetWeightKg, metric)} around ${dayLabel(LocalDate.now().plusWeeks(weeks.toLong()).toEpochDay())}.")
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { logging = true }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).testTag("progress_log_weight")) { Text("Log weight") }
                OutlinedButton(onClick = onAddMeasurement, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).testTag("add_measurement")) { Text("Measurements") }
            }
        }

        SectionLabel("Body measurements")
        FitCard {
            if (measurements.isEmpty()) {
                Note("No measurements yet. Every one or two weeks is enough: waist is the most useful.")
            } else {
                val first = measurements.first()
                val last = measurements.last()
                if (measurements.size >= 2 && first.waist != null && last.waist != null) {
                    val d = last.waist - first.waist
                    Text("Waist ${if (d <= 0) "down" else "up"} ${Units.length(abs(d), metric)} since ${dayLabel(first.day)}", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                }
                measurements.reversed().forEach { m ->
                    MeasurementRow(m, profile, metric) { deletingM = m }
                }
            }
        }

        SectionLabel("Weigh-ins")
        FitCard(padding = 8.dp) {
            if (weights.isEmpty()) Note("No weigh-ins yet.", Modifier.padding(10.dp))
            weights.reversed().take(60).forEach { w ->
                Row(Modifier.fillMaxWidth().padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Units.weight(w.kg, metric), style = MaterialTheme.typography.bodyLarge)
                        val extra = listOfNotNull(w.note.takeIf { it.isNotBlank() }, if (w.source != "manual") w.source else null).joinToString(" · ")
                        Text(dayLabel(w.day) + if (extra.isNotEmpty()) " · $extra" else "", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle)
                    }
                    IconButton(onClick = { deleting = w }) { Icon(Icons.Outlined.Delete, contentDescription = "Delete weigh-in", tint = LocalExtra.current.subtle) }
                }
            }
        }
    }

    if (logging) {
        WeightDialog(metric, onDismiss = { logging = false }) { kg -> logging = false; scope.launch { repo.addWeight(kg) } }
    }
    deleting?.let { w ->
        ConfirmDialog("Delete weigh-in?", "${Units.weight(w.kg, metric)} on ${dayLabel(w.day)} will be removed.", "Delete", { deleting = null }) {
            deleting = null; scope.launch { repo.deleteWeight(w) }
        }
    }
    deletingM?.let { m ->
        ConfirmDialog("Delete measurements?", "The measurements from ${dayLabel(m.day)} will be removed.", "Delete", { deletingM = null }) {
            deletingM = null; scope.launch { repo.deleteMeasurement(m) }
        }
    }
}

@Composable
private fun MeasurementRow(m: Measurement, profile: Profile, metric: Boolean, onDelete: () -> Unit) {
    fun f(label: String, v: Double?) = v?.let { "$label ${Units.length(it, metric)}" }
    val parts = listOfNotNull(
        f("Waist", m.waist), f("Chest", m.chest), f("Neck", m.neck), f("Hips", m.hips),
        f("Arm L", m.armLeft), f("Arm R", m.armRight), f("Thigh L", m.thighLeft), f("Thigh R", m.thighRight),
    )
    val navy = if (m.waist != null && m.neck != null) Energy.navyBodyFat(profile.sexEnum(), profile.heightCm, m.neck, m.waist, m.hips) else null
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(dayLabel(m.day), style = MaterialTheme.typography.titleSmall)
            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            val bf = listOfNotNull(
                m.bodyFatPct?.let { "Body fat ${Units.round1(it)}% (measured)" },
                navy?.let { "≈${Units.round1(it)}% (tape estimate)" },
            )
            if (bf.isNotEmpty()) Text(bf.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle)
        }
        IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = "Delete measurements", tint = LocalExtra.current.subtle) }
    }
}

/** Full-screen form for a new set of tape measurements. */
@Composable
fun MeasurementScreen(repo: Repository, profile: Profile, onDone: () -> Unit) {
    val metric = profile.metric
    val lu = Units.lengthUnit(metric)
    val scope = rememberCoroutineScope()
    val v = remember { mutableStateOf(List(9) { "" }) }
    var error by remember { mutableStateOf<String?>(null) }
    fun setAt(i: Int, s: String) { v.value = v.value.toMutableList().also { it[i] = s } }
    val labels = listOf("Waist (at the navel)", "Neck", "Chest", "Hips", "Left arm", "Right arm", "Left thigh", "Right thigh", "Body fat, if measured")
    val tags = listOf("m_waist", "m_neck", "m_chest", "m_hips", "m_arml", "m_armr", "m_thighl", "m_thighr", "m_bf")

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(16.dp))
            Text("New measurements", style = MaterialTheme.typography.headlineMedium)
            Note("Morning, before eating, tape level and snug. Fill in any you have.")
            Spacer(Modifier.height(8.dp))
            labels.forEachIndexed { i, label ->
                Field(label, v.value[i], { setAt(i, it) }, tags[i], suffix = if (i == 8) "%" else lu)
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(20.dp))
        }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onDone, modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(16.dp)) { Text("Cancel") }
            Button(
                onClick = {
                    val n = v.value.map { Units.parse(it) }
                    if (n.all { it == null }) {
                        error = "Fill in at least one measurement."
                    } else {
                        fun cm(i: Int) = n[i]?.let { Units.displayToCm(it, metric) }
                        val m = Measurement(
                            day = today(), waist = cm(0), neck = cm(1), chest = cm(2), hips = cm(3), armLeft = cm(4), armRight = cm(5),
                            thighLeft = cm(6), thighRight = cm(7), bodyFatPct = n[8],
                        )
                        scope.launch { repo.addMeasurement(m); onDone() }
                    }
                },
                modifier = Modifier.weight(1f).height(50.dp).testTag("save_measurement"),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Save") }
        }
    }
}
