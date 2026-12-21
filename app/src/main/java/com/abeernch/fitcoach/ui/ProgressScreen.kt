package com.abeernch.fitcoach.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.collectAsState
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
    app: com.abeernch.fitcoach.FitApp,
    repo: Repository,
    profile: Profile,
    weights: List<WeightEntry>,
    measurements: List<Measurement>,
    onSettings: () -> Unit,
    onAddMeasurement: () -> Unit,
    onPhotos: () -> Unit,
    onCompare: () -> Unit,
    onReport: (com.abeernch.fitcoach.domain.ReportKind) -> Unit,
) {
    val photos by app.db.photos().observeAll().collectAsState(initial = emptyList())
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

        SectionLabel("Reports")
        FitCard(Modifier.testTag("reports_card")) {
            Note("What went well, what to work on, and the numbers behind it: weight, food, training, steps and sleep, against the period before.")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { onReport(com.abeernch.fitcoach.domain.ReportKind.WEEK) }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).testTag("open_week_report")) { Text("This week") }
                OutlinedButton(onClick = { onReport(com.abeernch.fitcoach.domain.ReportKind.MONTH) }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).testTag("open_month_report")) { Text("This month") }
            }
        }

        SectionLabel("Body photos")
        FitCard(Modifier.testTag("photos_card")) {
            if (photos.isEmpty()) {
                Note("Photos show changes the scale misses. They stay encrypted on this phone and are never uploaded.")
            } else {
                val lastDay = photos.maxOf { it.day }
                Text("Latest: ${dayLabel(lastDay)} · ${photos.map { it.day }.distinct().size} date(s)", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val latest = photos.filter { it.day == lastDay }
                    latest.take(3).forEach { ph ->
                        com.abeernch.fitcoach.ui.progress.StoredPhoto(app, ph.file, 300, Modifier.weight(1f).aspectRatio(0.75f))
                    }
                    repeat(3 - latest.take(3).size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onPhotos, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).testTag("open_photos")) { Text(if (photos.isEmpty()) "Add photos" else "Photos") }
                OutlinedButton(onClick = onCompare, enabled = photos.map { it.day }.distinct().size >= 2, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).testTag("open_compare_p")) { Text("Compare") }
            }
        }

        SectionLabel("Body measurements")
        FitCard(Modifier.testTag("measure_card")) {
            if (measurements.isEmpty()) {
                Note("No measurements yet. Every one or two weeks is enough: waist is the most useful.")
            } else {
                MeasurementComparison(measurements, profile)
            }
        }
        if (measurements.isNotEmpty()) {
            FitCard(padding = 8.dp) {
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

private class Measure(val label: String, val key: String, val pct: Boolean, val get: (Measurement) -> Double?)

private val MEASURES = listOf(
    Measure("Waist", "waist", false) { it.waist }, Measure("Chest", "chest", false) { it.chest }, Measure("Hips", "hips", false) { it.hips },
    Measure("Neck", "neck", false) { it.neck }, Measure("Arm L", "arml", false) { it.armLeft }, Measure("Arm R", "armr", false) { it.armRight },
    Measure("Thigh L", "thighl", false) { it.thighLeft }, Measure("Thigh R", "thighr", false) { it.thighRight },
    Measure("Body fat", "bf", true) { it.bodyFatPct },
)

/** First, latest and change for every measurement taken, and a chart of the one picked. */
@Composable
private fun MeasurementComparison(measurements: List<Measurement>, profile: Profile) {
    val metric = profile.metric
    val navy = measurements.mapNotNull { m ->
        if (m.waist != null && m.neck != null) Energy.navyBodyFat(profile.sexEnum(), profile.heightCm, m.neck, m.waist, m.hips)?.let { m.day to it } else null
    }
    val rows = MEASURES.mapNotNull { ms ->
        val pts = measurements.mapNotNull { m -> ms.get(m)?.let { m.day to it } }
        if (pts.isEmpty()) null else Triple(ms, pts.first(), pts.last()) to pts
    } + (if (navy.isNotEmpty()) listOf(Triple(Measure("Tape body fat", "navy", true) { null }, navy.first(), navy.last()) to navy) else emptyList())
    var picked by remember { mutableStateOf(rows.firstOrNull { it.second.size >= 2 }?.first?.first?.key ?: "") }
    fun fmt(v: Double, pct: Boolean) = if (pct) "${Units.round1(v)}%" else Units.round1(Units.cmToDisplay(v, metric))
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        listOf("", "First", "Latest", "Change").forEachIndexed { i, h ->
            Text(h, style = MaterialTheme.typography.labelMedium, color = LocalExtra.current.subtle, modifier = Modifier.weight(if (i == 0) 1.3f else 1f))
        }
    }
    rows.forEach { (t, _) ->
        val (ms, first, last) = t
        val d = last.second - first.second
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).testTag("mrow_${ms.key}")) {
            Text(ms.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1.3f))
            Text(fmt(first.second, ms.pct), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(fmt(last.second, ms.pct), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                if (first.first == last.first) "–" else if (abs(d) < 0.05) "0" else (if (d < 0) "−" else "+") + fmt(abs(d), ms.pct),
                style = MaterialTheme.typography.titleSmall,
                color = if (first.first == last.first || abs(d) < 0.05) LocalExtra.current.subtle else if (d < 0) Palette.Accent else Palette.Warning,
                modifier = Modifier.weight(1f),
            )
        }
    }
    Note("Lengths in ${Units.lengthUnit(metric)}. First is ${dayLabel(measurements.first().day)}, latest ${dayLabel(measurements.last().day)}. Tape body fat is the US Navy estimate, usually within 3 to 4 points.")
    val chartable = rows.filter { it.second.size >= 2 }
    if (chartable.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        PillChoice(chartable.map { it.first.first.key to it.first.first.label }, setOf(picked), "mchart") { picked = it }
        chartable.firstOrNull { it.first.first.key == picked }?.let { (t, pts) ->
            LineChart(
                line = pts.map { it.first to if (t.first.pct) it.second else Units.cmToDisplay(it.second, metric) },
                raw = emptyList(), color = Palette.Trend, modifier = Modifier.testTag("measure_chart"), height = 120.dp,
            )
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
