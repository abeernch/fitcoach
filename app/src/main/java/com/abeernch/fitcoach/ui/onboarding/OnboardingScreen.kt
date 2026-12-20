package com.abeernch.fitcoach.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.abeernch.fitcoach.data.Measurement
import com.abeernch.fitcoach.data.Planner
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.Repository
import com.abeernch.fitcoach.data.lifestyleEnum
import com.abeernch.fitcoach.domain.Energy
import com.abeernch.fitcoach.domain.Lifestyle
import com.abeernch.fitcoach.domain.Sex
import com.abeernch.fitcoach.domain.Units
import com.abeernch.fitcoach.ui.DayPicker
import com.abeernch.fitcoach.ui.Field
import com.abeernch.fitcoach.ui.FitCard
import com.abeernch.fitcoach.ui.Note
import com.abeernch.fitcoach.ui.PillChoice
import com.abeernch.fitcoach.ui.SectionLabel
import com.abeernch.fitcoach.ui.theme.LocalExtra
import com.abeernch.fitcoach.ui.theme.Palette
import kotlinx.coroutines.launch

private enum class Step(val title: String, val subtitle: String) {
    WELCOME("Welcome", "A few questions so the plan fits you. Everything stays on this phone."),
    ABOUT("About you", "Used for your energy needs and timeline."),
    BODY("Body measurements", "Optional, but they show progress the scale misses."),
    TRAINING("Training and running", "How you train now and how you want to train."),
    HEALTH("Health and limitations", "Optional. Used only to choose and adjust exercises."),
    EQUIPMENT("Gym equipment", "Pick what your gym has. Exercises will only use these."),
    FOOD("Food", "For meal suggestions and reminders."),
    GOALS("Goals", "What matters most over the next months."),
    PLAN("Your starting plan", "Worked out from your answers. It adapts as real data comes in."),
}

/**
 * First-run questions, and the same screens for editing later ([existing] set, [onDone] called after save).
 */
@Composable
fun OnboardingScreen(
    repo: Repository,
    existing: Profile?,
    existingMeasurement: Measurement?,
    currentKg: Double?,
    onDone: () -> Unit,
    onCancel: (() -> Unit)? = null,
) {
    val editing = existing?.onboarded == true
    val draft = remember { Draft(existing ?: Profile(), existingMeasurement) }
    val steps = remember { Step.entries.filter { !(editing && (it == Step.WELCOME || it == Step.BODY)) } }
    var index by remember { mutableIntStateOf(0) }
    var showErrors by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val step = steps[index]

    fun stepErrors(s: Step): List<String> = when (s) {
        Step.ABOUT -> draft.personalErrors()
        Step.TRAINING -> draft.trainingErrors()
        Step.FOOD -> draft.foodErrors()
        else -> emptyList()
    }

    fun go(delta: Int) {
        if (delta > 0 && stepErrors(step).isNotEmpty()) {
            showErrors = true
            return
        }
        showErrors = false
        index = (index + delta).coerceIn(0, steps.lastIndex)
    }
    // Read every recomposition, so a fixed field removes its message straight away.
    val errors = if (showErrors) stepErrors(step) else emptyList()

    BackHandler(enabled = index > 0 || onCancel != null) { if (index > 0) go(-1) else onCancel?.invoke() }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${index + 1} of ${steps.size}", style = MaterialTheme.typography.labelMedium, color = LocalExtra.current.subtle, modifier = Modifier.weight(1f))
                if (onCancel != null) TextButton(onClick = onCancel, modifier = Modifier.testTag("cancel_edit")) { Text("Cancel") }
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { (index + 1f) / steps.size },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = LocalExtra.current.track,
            )
            Spacer(Modifier.height(18.dp))
            Text(step.title, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            Text(step.subtitle, style = MaterialTheme.typography.bodyMedium, color = LocalExtra.current.subtle)
        }

        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                (slideInHorizontally { if (forward) it / 4 else -it / 4 } + fadeIn()) togetherWith
                    (slideOutHorizontally { if (forward) -it / 4 else it / 4 } + fadeOut())
            },
            modifier = Modifier.weight(1f),
            label = "step",
        ) { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                when (s) {
                    Step.WELCOME -> WelcomeStep(draft)
                    Step.ABOUT -> AboutStep(draft, editing)
                    Step.BODY -> BodyStep(draft)
                    Step.TRAINING -> TrainingStep(draft)
                    Step.HEALTH -> HealthStep(draft)
                    Step.EQUIPMENT -> EquipmentStep(draft)
                    Step.FOOD -> FoodStep(draft)
                    Step.GOALS -> GoalsStep(draft)
                    Step.PLAN -> PlanStep(draft, if (editing) currentKg else null)
                }
                if (errors.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    errors.forEach { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("error")) }
                }
                Spacer(Modifier.height(24.dp))
            }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (index > 0) {
                OutlinedButton(onClick = { go(-1) }, modifier = Modifier.weight(1f).height(52.dp).testTag("back"), shape = RoundedCornerShape(16.dp)) { Text("Back") }
            }
            if (step != Step.PLAN) {
                Button(onClick = { go(1) }, modifier = Modifier.weight(1f).height(52.dp).testTag("next"), shape = RoundedCornerShape(16.dp)) {
                    Text(if (step == Step.WELCOME) "Get started" else "Next")
                }
            } else {
                Button(
                    enabled = !saving,
                    onClick = {
                        saving = true
                        scope.launch {
                            val p = draft.toProfile()
                            if (editing) repo.updateProfile(p) else repo.completeOnboarding(p, draft.measurement())
                            onDone()
                        }
                    },
                    modifier = Modifier.weight(1f).height(52.dp).testTag("finish"),
                    shape = RoundedCornerShape(16.dp),
                ) { Text(if (editing) "Save changes" else "Start my plan") }
            }
        }
    }
}

@Composable
private fun WelcomeStep(d: Draft) {
    FitCard {
        Text("FitCoach", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        Text(
            "Your coach for fat loss while keeping muscle: food, gym, running, sleep and progress in one place. " +
                "It works from what you actually log and what your watch records, and says when a number is an estimate.",
            style = MaterialTheme.typography.bodyLarge,
        )
    }
    SectionLabel("Your name (optional)")
    Field("Name", d.name, { d.name = it }, "f_name", number = false)
    SectionLabel("Units")
    PillChoice(listOf("metric" to "kg and cm", "imperial" to "lb and inches"), setOf(if (d.metric) "metric" else "imperial"), "units") {
        d.switchUnits(it == "metric")
    }
}

@Composable
private fun AboutStep(d: Draft, editing: Boolean) {
    val wu = Units.weightUnit(d.metric)
    val lu = Units.lengthUnit(d.metric)
    SectionLabel("Sex (for the energy formula)")
    PillChoice(Sex.entries.map { it.name to it.label }, setOf(d.sex), "sex") { d.sex = it }
    Field("Age", d.age, { d.age = it }, "f_age", suffix = "years")
    Field("Height", d.height, { d.height = it }, "f_height", suffix = lu)
    if (!editing) {
        Field("Current weight", d.weight, { d.weight = it }, "f_weight", suffix = wu)
    } else {
        Note("Your starting weight stays as it was. Log new weigh-ins from Progress.", Modifier.padding(vertical = 8.dp))
    }
    Field("Target weight", d.target, { d.target = it }, "f_target", suffix = wu)
    Field("Timeline", d.weeks, { d.weeks = it }, "f_weeks", suffix = "weeks", supporting = "16 weeks is about four months.")
    val w = d.weightKg()
    val t = d.targetKg()
    val wk = d.weeks.toIntOrNull()
    if (!editing && w != null && t != null && wk != null && wk > 0 && t < w) {
        val rate = (w - t) / wk
        val pct = rate / w * 100
        Spacer(Modifier.height(8.dp))
        FitCard {
            Text("That is ${Units.weight(rate, d.metric, 2)} per week (${Units.round1(pct)}% of body weight).", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            Note(
                if (pct > 1.0) "Faster than 1% a week. The plan will cap the rate to protect muscle and show the realistic finish date."
                else "Within the 0.5 to 1% per week range that keeps most muscle."
            )
        }
    }
}

@Composable
private fun BodyStep(d: Draft) {
    val lu = Units.lengthUnit(d.metric)
    Note("Measure in the morning, before eating, tape level and snug but not tight.")
    Field("Waist (at the navel)", d.waist, { d.waist = it }, "f_waist", suffix = lu)
    Field("Neck (below the larynx)", d.neck, { d.neck = it }, "f_neck", suffix = lu)
    Field("Chest", d.chest, { d.chest = it }, "f_chest", suffix = lu)
    Field("Hips (widest point)", d.hips, { d.hips = it }, "f_hips", suffix = lu)
    Row { Field("Left arm", d.armL, { d.armL = it }, "f_arml", Modifier.weight(1f), lu); Spacer(Modifier.width(10.dp)); Field("Right arm", d.armR, { d.armR = it }, "f_armr", Modifier.weight(1f), lu) }
    Row { Field("Left thigh", d.thighL, { d.thighL = it }, "f_thighl", Modifier.weight(1f), lu); Spacer(Modifier.width(10.dp)); Field("Right thigh", d.thighR, { d.thighR = it }, "f_thighr", Modifier.weight(1f), lu) }
    Field("Body fat, if measured", d.bodyFat, { d.bodyFat = it }, "f_bodyfat", suffix = "%", supporting = "From a DEXA scan, calipers or a smart scale. Leave empty if unknown.")
    val h = d.heightCm()
    val m = d.measurement()
    val waistCm = m?.waist
    val neckCm = m?.neck
    if (h != null && waistCm != null && neckCm != null) {
        val bf = Energy.navyBodyFat(runCatching { Sex.valueOf(d.sex) }.getOrDefault(Sex.MALE), h, neckCm, waistCm, m?.hips)
        if (bf != null) {
            FitCard {
                Text("Estimated body fat: ${Units.round1(bf)}%", style = MaterialTheme.typography.titleMedium)
                Note("US Navy tape method. An estimate, usually within 3 to 4 points of a scan. Useful for the trend more than the exact value.")
            }
        }
    }
}

@Composable
private fun TrainingStep(d: Draft) {
    SectionLabel("Gym experience")
    PillChoice(listOf("BEGINNER" to "Beginner", "INTERMEDIATE" to "Intermediate", "ADVANCED" to "Advanced"), setOf(d.experience), "exp") { d.experience = it }
    Field("Previous gym experience", d.gymHistory, { d.gymHistory = it }, "f_gymhistory", number = false, singleLine = false, supporting = "For example: trained 3 years, stopped in 2024, restarted September.")
    Field("Current routine", d.routine, { d.routine = it }, "f_routine", number = false, singleLine = false)
    SectionLabel("Daily life outside training")
    PillChoice(Lifestyle.entries.map { it.name to it.label }, setOf(d.lifestyle), "life") { d.lifestyle = it }
    Note(Lifestyle.entries.firstOrNull { it.name == d.lifestyle }?.detail ?: "")
    Field("Average daily steps", d.steps, { d.steps = it }, "f_steps", supporting = "Your watch's weekly average is best. It replaces this once connected.")
    SectionLabel("Gym days")
    DayPicker(d.gymDays, "gym") { d.gymDays = it }
    Field("Session length", d.gymMinutes, { d.gymMinutes = it }, "f_gymmin", suffix = "min")
    SectionLabel("Run days")
    DayPicker(d.runDays, "run") { d.runDays = it }
    Field("Weekly running distance now", d.runKm, { d.runKm = it }, "f_runkm", suffix = "km")
    Field("Recent 5K time", d.best5k, { d.best5k = it }, "f_5k", number = false, supporting = "minutes:seconds, for example 32:30. Sets your easy and quality paces.")
    Field("Running goal", d.runningGoal, { d.runningGoal = it }, "f_rungoal", number = false, singleLine = false, supporting = "For example: 5K back to 25:00, then a marathon.")
}

@Composable
private fun HealthStep(d: Draft) {
    Field("Injuries", d.injuries, { d.injuries = it }, "f_injuries", number = false, singleLine = false, supporting = "For example: left knee pain on deep squats.")
    Field("Physical limitations", d.limitations, { d.limitations = it }, "f_limits", number = false, singleLine = false)
    Field("Medical conditions that affect exercise", d.conditions, { d.conditions = it }, "f_conditions", number = false, singleLine = false)
    Field("Medications that affect exercise", d.medications, { d.medications = it }, "f_meds", number = false, singleLine = false)
    Spacer(Modifier.height(8.dp))
    Note("This app is not a medical service. If you have a heart, blood pressure or other condition, check the plan with your doctor.")
}

@Composable
private fun EquipmentStep(d: Draft) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = { d.equipment = EQUIPMENT.map { it.first }.toSet() }, modifier = Modifier.testTag("eq_all")) { Text("Select all") }
        TextButton(onClick = { d.equipment = emptySet() }, modifier = Modifier.testTag("eq_none")) { Text("Clear") }
    }
    PillChoice(EQUIPMENT, d.equipment, "eq") { k -> d.equipment = if (k in d.equipment) d.equipment - k else d.equipment + k }
    Note("${d.equipment.size} selected. Every exercise will come with alternatives from this list.")
}

@Composable
private fun FoodStep(d: Draft) {
    SectionLabel("Cuisines you eat")
    PillChoice(CUISINES, d.cuisines, "cu") { k -> d.cuisines = if (k in d.cuisines) d.cuisines - k else d.cuisines + k }
    SectionLabel("Dietary rules")
    PillChoice(listOf("halal" to "Halal only"), if (d.halal) setOf("halal") else emptySet(), "diet") { d.halal = !d.halal }
    Field("Diet style or preferences", d.dietStyle, { d.dietStyle = it }, "f_dietstyle", number = false, supporting = "For example: high protein, desi breakfast.")
    Field("Allergies", d.allergies, { d.allergies = it }, "f_allergies", number = false)
    Field("Foods you dislike", d.dislikes, { d.dislikes = it }, "f_dislikes", number = false)
    Field("Other restrictions", d.restrictions, { d.restrictions = it }, "f_restrictions", number = false)
    SectionLabel("Usual meal times (24-hour)")
    Row { Field("Breakfast", d.breakfast, { d.breakfast = it }, "f_breakfast", Modifier.weight(1f), number = false); Spacer(Modifier.width(10.dp)); Field("Lunch", d.lunch, { d.lunch = it }, "f_lunch", Modifier.weight(1f), number = false) }
    Row { Field("Snack", d.snack, { d.snack = it }, "f_snack", Modifier.weight(1f), number = false); Spacer(Modifier.width(10.dp)); Field("Dinner", d.dinner, { d.dinner = it }, "f_dinner", Modifier.weight(1f), number = false) }
}

@Composable
private fun GoalsStep(d: Draft) {
    SectionLabel("Main goal")
    PillChoice(GOALS, setOf(d.primaryGoal), "goal") { d.primaryGoal = it }
    SectionLabel("Also important")
    PillChoice(GOALS, d.priorities, "prio") { k -> d.priorities = if (k in d.priorities) d.priorities - k else d.priorities + k }
}

@Composable
private fun PlanStep(d: Draft, editingCurrentKg: Double?) {
    val profile = d.toProfile()
    val current = editingCurrentKg ?: d.weightKg() ?: 0.0
    if (profile.heightCm <= 0 || current <= 0) {
        Note("Fill in About you first.")
        return
    }
    val plan = Planner.plan(profile, current)
    val metric = d.metric
    FitCard {
        Text("Daily calories", style = MaterialTheme.typography.labelMedium, color = LocalExtra.current.subtle)
        Text("${Units.thousands(plan.macros.calories)} kcal", style = MaterialTheme.typography.displaySmall, color = Palette.Calories, modifier = Modifier.testTag("plan_kcal"))
        Spacer(Modifier.height(6.dp))
        Text("Protein ${plan.macros.proteinG} g · Carbs ${plan.macros.carbsG} g · Fat ${plan.macros.fatG} g", style = MaterialTheme.typography.bodyLarge)
        Text("Fibre ${plan.macros.fibreG} g · Water ${Units.round1(plan.macros.waterMl / 1000.0)} L", style = MaterialTheme.typography.bodyMedium, color = LocalExtra.current.subtle)
    }
    SectionLabel("How it was worked out")
    FitCard {
        Line("Resting energy (Mifflin-St Jeor)", "${Units.thousands(plan.energy.bmr)} kcal")
        Line("Daily life (× ${profile.lifestyleEnum().factor})", "${Units.thousands(plan.energy.baseline)} kcal")
        Line("Planned gym and running, per day", "+${plan.energy.trainingPerDay} kcal")
        Line("Estimated expenditure", "${Units.thousands(plan.energy.tdee)} kcal", bold = true)
        Line("Deficit", "−${plan.energy.tdee - plan.macros.calories} kcal")
        Spacer(Modifier.height(8.dp))
        Note("Training is counted once, from your plan. When your watch is connected, its measured activity replaces this estimate rather than being added on top.")
    }
    SectionLabel("Timeline")
    FitCard {
        Line("You asked for", "${Units.weight(plan.goal.requestedKgPerWeek, metric, 2)} / week")
        Line("Plan uses", "${Units.weight(plan.goal.plannedKgPerWeek, metric, 2)} / week", bold = true)
        Line("Weeks to target at this rate", if (plan.goal.weeksNeeded == Int.MAX_VALUE) "–" else "${plan.goal.weeksNeeded}")
        plan.goal.limits.forEach { Spacer(Modifier.height(6.dp)); Text("• $it", style = MaterialTheme.typography.bodySmall, color = Palette.Warning) }
        Spacer(Modifier.height(8.dp))
        Note("Targets are reviewed weekly against your weight trend and food log. They are not cut just because one week stalls.")
    }
    SectionLabel("Why these macros")
    FitCard { plan.macros.basis.forEach { Note("• $it", Modifier.padding(vertical = 2.dp)) } }
}

@Composable
private fun Line(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Box { Text(value, style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium) }
    }
}
