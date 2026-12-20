package com.abeernch.fitcoach.ui.food

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.unit.dp
import com.abeernch.fitcoach.data.FoodLog
import com.abeernch.fitcoach.data.FoodRepo
import com.abeernch.fitcoach.data.Meal
import com.abeernch.fitcoach.data.NutritionTarget
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.Repository
import com.abeernch.fitcoach.data.WeightEntry
import com.abeernch.fitcoach.data.mealOf
import com.abeernch.fitcoach.data.today
import com.abeernch.fitcoach.data.totals
import com.abeernch.fitcoach.domain.KCAL_PER_KG
import com.abeernch.fitcoach.domain.Trend
import com.abeernch.fitcoach.domain.Units
import com.abeernch.fitcoach.ui.Field
import com.abeernch.fitcoach.ui.FitCard
import com.abeernch.fitcoach.ui.Line
import com.abeernch.fitcoach.ui.Note
import com.abeernch.fitcoach.ui.PillChoice
import com.abeernch.fitcoach.ui.Ring
import com.abeernch.fitcoach.ui.SectionLabel
import com.abeernch.fitcoach.ui.Stat
import com.abeernch.fitcoach.ui.TabPage
import com.abeernch.fitcoach.ui.TargetBar
import com.abeernch.fitcoach.ui.dayLabel
import com.abeernch.fitcoach.ui.theme.LocalExtra
import com.abeernch.fitcoach.ui.theme.Palette
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun FoodScreen(
    repo: Repository,
    food: FoodRepo,
    profile: Profile,
    weights: List<WeightEntry>,
    day: Long,
    onDay: (Long) -> Unit,
    onAdd: (Meal) -> Unit,
    onSettings: () -> Unit,
) {
    val target by repo.currentTarget.collectAsState(initial = null)
    val history by repo.targetHistory.collectAsState(initial = emptyList())
    val logs by remember(day) { food.dayLogs(day) }.collectAsState(initial = emptyList())
    val water by remember(day) { food.dayWater(day) }.collectAsState(initial = 0)
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<FoodLog?>(null) }
    var savingMeal by remember { mutableStateOf<Meal?>(null) }
    val t = logs.totals()
    val isToday = day == today()

    TabPage("Food", subtitle = if (isToday) "Today" else dayLabel(day), onSettings = onSettings) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = { onDay(day - 1) }, modifier = Modifier.testTag("day_prev")) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous day") }
            Text(dayLabel(day), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            IconButton(onClick = { onDay(day + 1) }, enabled = !isToday, modifier = Modifier.testTag("day_next")) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next day") }
        }

        val tg = target
        if (tg != null) {
            FitCard(Modifier.testTag("food_targets")) {
                val left = tg.calories - t.kcal
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring((t.kcal / tg.calories).toFloat(), if (left < 0) Palette.Danger else Palette.Calories, size = 120.dp) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(Units.thousands(abs(left).roundToInt()), style = MaterialTheme.typography.headlineSmall)
                            Text(if (left >= 0) "kcal left" else "kcal over", style = MaterialTheme.typography.labelSmall, color = LocalExtra.current.subtle)
                        }
                    }
                    Spacer(Modifier.width(18.dp))
                    Column {
                        Stat("Budget", Units.thousands(tg.calories), "kcal", Palette.Calories)
                        Spacer(Modifier.height(6.dp))
                        Stat("Eaten", Units.thousands(t.kcal.roundToInt()), "kcal", modifier = Modifier.testTag("eaten_kcal"))
                    }
                }
                Spacer(Modifier.height(10.dp))
                TargetBar("Protein", t.protein.roundToInt(), tg.proteinG, "g", Palette.Protein)
                TargetBar("Carbohydrate", t.carbs.roundToInt(), tg.carbsG, "g", Palette.Carbs)
                TargetBar("Fat", t.fat.roundToInt(), tg.fatG, "g", Palette.Fat)
                TargetBar("Fibre", t.fibre.roundToInt(), tg.fibreG, "g", Palette.Fibre)
                if (t.kcal > 0) {
                    Spacer(Modifier.height(10.dp))
                    MacroSplit(t.protein, t.carbs, t.fat)
                }
                if (logs.any { it.estimated }) {
                    Spacer(Modifier.height(6.dp))
                    Note("Includes estimates (typical recipes or photo estimates), marked ≈ below.")
                }
            }

            SectionLabel("Water")
            FitCard {
                TargetBar("Water", water, tg.waterMl, "ml", Palette.Water)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { scope.launch { food.addWater(250, day) } }, modifier = Modifier.testTag("water_250")) { Text("+250 ml") }
                    FilledTonalButton(onClick = { scope.launch { food.addWater(500, day) } }, modifier = Modifier.testTag("water_500")) { Text("+500 ml") }
                    TextButton(onClick = { scope.launch { food.undoWater(day) } }, enabled = water > 0) { Text("Undo") }
                }
            }
        }

        Meal.entries.forEach { meal ->
            val items = logs.filter { mealOf(it.meal) == meal }
            val mt = items.totals()
            SectionLabel(meal.label)
            FitCard(padding = 12.dp, modifier = Modifier.testTag("meal_${meal.name}")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(start = 4.dp)) {
                        Text(if (items.isEmpty()) "Nothing logged" else "${Units.thousands(mt.kcal.roundToInt())} kcal · ${mt.protein.roundToInt()} g protein", style = MaterialTheme.typography.titleSmall)
                    }
                    if (items.isNotEmpty()) TextButton(onClick = { savingMeal = meal }, modifier = Modifier.testTag("savemeal_${meal.name}")) { Text("Save meal") }
                    FilledTonalButton(onClick = { onAdd(meal) }, modifier = Modifier.testTag("add_${meal.name}")) {
                        Icon(Icons.Outlined.Add, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("Add")
                    }
                }
                items.forEach { l -> LogRow(l) { editing = l } }
            }
        }

        if (tg != null) Reports(food, tg, weights)

        if (tg != null) {
            SectionLabel("How your budget is set")
            FitCard {
                Line("Resting energy", "${Units.thousands(tg.bmr)} kcal")
                Line("Estimated daily expenditure", "${Units.thousands(tg.tdee)} kcal")
                Line("Deficit", "−${Units.thousands(tg.deficit)} kcal")
                Line("Budget", "${Units.thousands(tg.calories)} kcal", bold = true)
                Spacer(Modifier.height(8.dp))
                Note("A deficit of ${tg.deficit} kcal a day is about ${Units.round1(tg.deficit * 7 / KCAL_PER_KG)} kg a week. Exercise is already in the expenditure, so it is not added to the budget again.")
            }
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

    editing?.let { l ->
        LogItemDialog(l, onDismiss = { editing = null }, onGrams = { g -> editing = null; scope.launch { food.changeGrams(l, g) } },
            onMove = { m -> editing = null; scope.launch { food.moveTo(l, m) } }, onDelete = { editing = null; scope.launch { food.delete(l) } })
    }
    savingMeal?.let { meal ->
        SaveMealDialog(defaultName = "My ${meal.label.lowercase()}", onDismiss = { savingMeal = null }) { name ->
            savingMeal = null
            scope.launch { food.saveMeal(name, logs.filter { mealOf(it.meal) == meal }) }
        }
    }
}

@Composable
private fun LogRow(l: FoodLog, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text((if (l.estimated) "≈ " else "") + l.name, style = MaterialTheme.typography.bodyLarge)
            Text("${l.grams.roundToInt()} g · P ${Units.round1(l.protein)} · C ${Units.round1(l.carbs)} · F ${Units.round1(l.fat)}", style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle)
        }
        Text("${l.kcal.roundToInt()} kcal", style = MaterialTheme.typography.bodyMedium)
    }
}

/** Share of calories from protein, carbohydrate and fat as one stacked bar. */
@Composable
private fun MacroSplit(protein: Double, carbs: Double, fat: Double) {
    val p = protein * 4; val c = carbs * 4; val f = fat * 9
    val total = (p + c + f).coerceAtLeast(1.0)
    val track = LocalExtra.current.track
    Canvas(Modifier.fillMaxWidth().height(10.dp)) {
        drawRect(track, size = size)
        var x = 0f
        listOf(p to Palette.Protein, c to Palette.Carbs, f to Palette.Fat).forEach { (v, col) ->
            val w = (v / total).toFloat() * size.width
            drawRect(col, topLeft = Offset(x, 0f), size = Size(w, size.height)); x += w
        }
    }
    Spacer(Modifier.height(4.dp))
    Note("Calories from protein ${(p / total * 100).roundToInt()}% · carbs ${(c / total * 100).roundToInt()}% · fat ${(f / total * 100).roundToInt()}%")
}

/** Weekly or monthly intake, set against the weight trend over the same days. */
@Composable
private fun Reports(food: FoodRepo, tg: NutritionTarget, weights: List<WeightEntry>) {
    var span by remember { mutableIntStateOf(7) }
    val end = today()
    val start = end - span + 1
    val totals by remember(span, end) { food.totals(start, end) }.collectAsState(initial = emptyList())
    SectionLabel("Intake report")
    FitCard(Modifier.testTag("report")) {
        PillChoice(listOf("7" to "7 days", "30" to "30 days"), setOf(span.toString()), "report") { span = it.toInt() }
        val byDay = totals.associateBy { it.day }
        val track = LocalExtra.current.track
        val subtle = LocalExtra.current.subtle
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val maxV = maxOf(tg.calories * 1.3, totals.maxOfOrNull { it.kcal } ?: 0.0)
            val bw = size.width / span
            for (i in 0 until span) {
                val v = byDay[start + i]?.kcal ?: 0.0
                val h = (v / maxV).toFloat() * size.height
                val col = if (v == 0.0) track else if (v > tg.calories) Palette.Danger else Palette.Calories
                drawRect(col, topLeft = Offset(i * bw + bw * 0.15f, size.height - h.coerceAtLeast(2f)), size = Size(bw * 0.7f, h.coerceAtLeast(2f)))
            }
            val y = size.height - (tg.calories / maxV).toFloat() * size.height
            var x = 0f
            while (x < size.width) { drawLine(subtle, Offset(x, y), Offset(minOf(x + 10f, size.width), y), 2f); x += 18f }
        }
        Spacer(Modifier.height(4.dp))
        Note("Bars are daily calories; the dashed line is your budget. Grey days have nothing logged.")
        Spacer(Modifier.height(8.dp))
        val logged = totals.filter { it.kcal > 0 }
        if (logged.isEmpty()) {
            Note("Log food for a few days to see averages.")
        } else {
            val avgK = logged.map { it.kcal }.average()
            val avgP = logged.map { it.protein }.average()
            Line("Days logged", "${logged.size} of $span")
            Line("Average intake (logged days)", "${Units.thousands(avgK.roundToInt())} kcal")
            Line("Average protein", "${avgP.roundToInt()} g of ${tg.proteinG} g")
            val trend = Trend.smooth(weights.filter { it.day in start..end }.map { com.abeernch.fitcoach.domain.DayWeight(it.day, it.kg) })
            val rate = Trend.weeklyRate(trend, span)
            if (rate != null) {
                Line("Weight trend", "${if (rate <= 0) "−" else "+"}${Units.round1(abs(rate))} kg / week")
                if (logged.size >= 10) {
                    // Energy balance: what you ate plus what the weight change says you burned on top.
                    val implied = avgK - rate * KCAL_PER_KG / 7.0
                    Line("Implied expenditure", "≈${Units.thousands(implied.roundToInt())} kcal")
                    Note("Worked out from your intake and weight trend. Most useful with full logging; it becomes the basis for adapting your targets.")
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun LogItemDialog(l: FoodLog, onDismiss: () -> Unit, onGrams: (Double) -> Unit, onMove: (Meal) -> Unit, onDelete: () -> Unit) {
    var grams by remember { mutableStateOf(l.grams.roundToInt().toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        title = { Text(l.name) },
        text = {
            Column {
                Note("${l.kcal.roundToInt()} kcal for ${l.grams.roundToInt()} g" + if (l.estimated) " (estimate)" else "")
                Field("Amount", grams, { grams = it }, "f_editgrams", suffix = "g")
                Spacer(Modifier.height(6.dp))
                Note("Move to")
                PillChoice(Meal.entries.map { it.name to it.label }, setOf(l.meal), "move") { onMove(mealOf(it)) }
                Spacer(Modifier.height(4.dp))
                OutlinedButton(onClick = onDelete, shape = RoundedCornerShape(12.dp), modifier = Modifier.testTag("delete_log")) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { Units.parse(grams)?.takeIf { it > 0 }?.let(onGrams) ?: onDismiss() }, modifier = Modifier.testTag("save_grams")) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SaveMealDialog(defaultName: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(defaultName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        title = { Text("Save as a meal") },
        text = {
            Column {
                Note("Saves these items together, so next time they go in with one tap.")
                Field("Name", name, { name = it }, "f_mealname", number = false)
            }
        },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onSave(name) }, modifier = Modifier.testTag("save_meal_confirm")) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
