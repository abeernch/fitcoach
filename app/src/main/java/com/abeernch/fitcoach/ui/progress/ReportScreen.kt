package com.abeernch.fitcoach.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.abeernch.fitcoach.FitApp
import com.abeernch.fitcoach.coach.Report
import com.abeernch.fitcoach.coach.ReportBuilder
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.domain.ReportKind
import com.abeernch.fitcoach.domain.ReportStats
import com.abeernch.fitcoach.domain.Units
import com.abeernch.fitcoach.ui.FitCard
import com.abeernch.fitcoach.ui.Line
import com.abeernch.fitcoach.ui.Note
import com.abeernch.fitcoach.ui.PillChoice
import com.abeernch.fitcoach.ui.SectionLabel
import com.abeernch.fitcoach.ui.SubPage
import com.abeernch.fitcoach.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private fun n(v: Double) = Units.thousands(v.roundToInt())
private fun f1(v: Double) = "%.1f".format(Locale.US, v)

/** "now (previous)" so each line can be read against the period before. */
private fun vs(now: Double?, prev: Double?, fmt: (Double) -> String): String =
    if (now == null) "no data" else fmt(now) + (prev?.let { " (before ${fmt(it)})" } ?: "")

@Composable
fun ReportScreen(app: FitApp, profile: Profile, startKind: ReportKind, startOffset: Int, onBack: () -> Unit, onAsk: (String) -> Unit) {
    var kind by remember { mutableStateOf(startKind) }
    var offset by remember { mutableIntStateOf(startOffset) }
    val report by produceState<Report?>(null, kind, offset) {
        value = null
        value = withContext(Dispatchers.IO) { ReportBuilder.build(app.db, profile, kind, offset) }
    }
    val metric = profile.metric

    SubPage("${kind.label} report", onBack) {
        PillChoice(ReportKind.entries.map { it.name to it.label }, setOf(kind.name), "rkind") { kind = ReportKind.valueOf(it); offset = 0 }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { offset -= 1 }, modifier = Modifier.testTag("report_prev")) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Earlier") }
            val r = report
            Text(
                r?.period?.let { it.label + if (it.complete) "" else " (so far)" } ?: "",
                style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).testTag("report_period"),
            )
            IconButton(onClick = { offset += 1 }, enabled = offset < 0, modifier = Modifier.testTag("report_next")) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Later") }
        }
        val r = report
        if (r == null) {
            CircularProgressIndicator(Modifier.padding(20.dp))
            return@SubPage
        }
        val s = r.stats
        val p = r.previous

        FitCard(Modifier.testTag("report_summary")) {
            if (r.highlights.isEmpty() && r.focus.isEmpty()) Note("Not enough logged in this period for a summary yet.")
            if (r.highlights.isNotEmpty()) {
                Text("Went well", style = MaterialTheme.typography.titleMedium, color = Palette.Accent)
                r.highlights.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) }
                Spacer(Modifier.height(8.dp))
            }
            if (r.focus.isNotEmpty()) {
                Text("To work on", style = MaterialTheme.typography.titleMedium, color = Palette.Warning)
                r.focus.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) }
            }
        }

        SectionLabel("Weight")
        FitCard(Modifier.testTag("report_weight")) {
            if (s.weightStart != null && s.weightEnd != null) {
                Line("Trend", "${Units.weight(s.weightStart, metric)} → ${Units.weight(s.weightEnd, metric)}")
                val c = s.weightChange!!
                Line("Change", (if (c <= 0) "−" else "+") + Units.weight(abs(c), metric) + (p.weightChange?.let { " (before ${if (it <= 0) "−" else "+"}${Units.weight(abs(it), metric)})" } ?: ""), bold = true)
                if (s.days >= 7) Line("Per week", (if (c <= 0) "−" else "+") + Units.weight(abs(c) / s.days * 7, metric, 2) + " (plan ${Units.weight(r.plannedKgPerWeek, metric, 2)})")
                else Line("Plan", "${Units.weight(r.plannedKgPerWeek, metric, 2)} a week (rate shown from 7 days)")
            } else Note("Needs weigh-ins on at least two days.")
            Line("Weigh-ins", "${s.weighIns} of ${s.days} days")
        }

        SectionLabel("Nutrition")
        FitCard(Modifier.testTag("report_nutrition")) {
            Line("Days logged", "${s.loggedDays} of ${s.days}")
            if (s.avgKcal != null) {
                Line("Average calories", "${n(s.avgKcal)} of ${s.targetKcal?.let { Units.thousands(it) } ?: "?"}" + (p.avgKcal?.let { " (before ${n(it)})" } ?: ""), bold = true)
                Line("Days within 10% of target", "${s.kcalOnTargetDays} of ${s.loggedDays}")
                Line("Average protein", "${s.avgProtein?.roundToInt() ?: 0} of ${s.targetProtein ?: "?"} g")
                Line("Protein target reached", "${s.proteinHitDays} of ${s.loggedDays} days")
                Line("Average fibre", "${s.avgFibre?.roundToInt() ?: 0} of ${s.targetFibre ?: "?"} g")
            } else Note("No food logged in this period.")
            Line("Average water", s.avgWaterMl?.let { "${f1(it / 1000)} of ${f1((s.targetWaterMl ?: 0) / 1000.0)} L" } ?: "not logged")
            s.impliedTdee?.let {
                Line("Implied expenditure", "≈${n(it)} kcal")
                Note("Average intake plus the energy the weight change stands for (7,700 kcal per kg). The target check uses this over 3 weeks.")
            }
        }

        SectionLabel("Training")
        FitCard(Modifier.testTag("report_training")) {
            Line("Gym sessions", "${s.gymDone} of ${s.gymPlanned} planned" + if (p.gymDone > 0) " (before ${p.gymDone})" else "")
            if (s.sets > 0) {
                Line("Sets", "${s.sets}")
                Line("Volume (weight × reps)", "${n(s.volumeKg)} kg" + if (p.volumeKg > 0) " (before ${n(p.volumeKg)})" else "")
            }
            s.bests.take(5).forEach { Line("Best: ${it.name}", "${f1(it.now)} kg (was ${f1(it.before)})", color = Palette.Accent) }
            Line("Runs (from the watch)", if (s.runs == 0) "none of ${s.runsPlanned} planned" else "${s.runs} of ${s.runsPlanned} planned, ${f1(s.runKm)} km, ${s.runMin} min")
            if (s.bests.isNotEmpty()) Note("Bests are estimated 1-rep max (Epley) against every session before this period.")
        }

        SectionLabel("Activity and sleep")
        FitCard(Modifier.testTag("report_activity")) {
            Line("Steps a day", vs(s.avgSteps, p.avgSteps) { n(it) })
            Line("Sleep a night", vs(s.avgSleepH, p.avgSleepH) { "${f1(it)} h" })
            Line("Resting heart rate", vs(s.avgRestingHr, p.avgRestingHr) { "${it.roundToInt()}" })
            if (s.stepDays == 0 && s.sleepNights == 0) Note("No watch data in this period. It comes from Zepp through Health Connect.")
        }

        if (s.waistStart != null && s.waistEnd != null) {
            SectionLabel("Body")
            FitCard {
                Line("Waist", "${Units.length(s.waistStart, metric)} → ${Units.length(s.waistEnd, metric)}")
            }
        }

        Spacer(Modifier.height(12.dp))
        Button(onClick = { onAsk(ReportBuilder.asText(r)) }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().testTag("report_ask")) {
            Text("Discuss with the coach")
        }
        Note("Figures in brackets are the ${if (kind == ReportKind.WEEK) "week" else "month"} before. Days with nothing logged are left out of the averages, not counted as zero.", Modifier.padding(top = 6.dp))
    }
}
