package com.abeernch.fitcoach.ui.train

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.abeernch.fitcoach.FitApp
import com.abeernch.fitcoach.data.GymSession
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.ProgrammeSlot
import com.abeernch.fitcoach.data.SetLog
import com.abeernch.fitcoach.data.splitList
import com.abeernch.fitcoach.data.today
import com.abeernch.fitcoach.domain.Readiness
import com.abeernch.fitcoach.domain.Units
import com.abeernch.fitcoach.gym.EXERCISE_BY_ID
import com.abeernch.fitcoach.gym.Exercise
import com.abeernch.fitcoach.gym.LoadSuggestion
import com.abeernch.fitcoach.gym.Progression
import com.abeernch.fitcoach.gym.alternatives
import com.abeernch.fitcoach.gym.available
import com.abeernch.fitcoach.gym.stressesFrom
import com.abeernch.fitcoach.ui.FitCard
import com.abeernch.fitcoach.ui.Note
import com.abeernch.fitcoach.ui.PillChoice
import com.abeernch.fitcoach.ui.activity.recoveryFrom
import com.abeernch.fitcoach.ui.theme.LocalExtra
import com.abeernch.fitcoach.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private fun vibrate(context: Context) {
    runCatching {
        val v: Vibrator = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java).defaultVibrator
        else context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), -1))
    }
}

/** A live gym session: each exercise with its target, suggested load, last time, and the sets logged so far. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SessionScreen(app: FitApp, sessionId: Long, profile: Profile, onDone: () -> Unit, onExercise: (String) -> Unit) {
    val gym = app.gymRepo
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val metric = profile.metric
    var session by remember { mutableStateOf<GymSession?>(null) }
    var slots by remember { mutableStateOf<List<ProgrammeSlot>>(emptyList()) }
    val sets by remember(sessionId) { gym.sessionSets(sessionId) }.collectAsState(initial = emptyList())
    val overrides = remember { mutableStateMapOf<Int, String>() }
    val extraSets = remember { mutableStateMapOf<Int, Int>() }
    var restUntil by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var swapping by remember { mutableStateOf<ProgrammeSlot?>(null) }
    var finishing by remember { mutableStateOf(false) }
    val t = today()
    val hd = app.db.health()
    val days by remember(t) { hd.observeDays(t - 30, t) }.collectAsState(initial = emptyList())
    val sleep by remember(t) { hd.observeSleep(t - 30, t) }.collectAsState(initial = emptyList())
    val check by remember(t) { hd.observeCheckIn(t) }.collectAsState(initial = null)
    val readiness = recoveryFrom(days, sleep, check).readiness
    val reduced = readiness == Readiness.REDUCED || readiness == Readiness.ACTIVE_RECOVERY || readiness == Readiness.REST
    val equipment = profile.equipment.splitList().toSet()
    val avoid = stressesFrom(profile.injuries + " " + profile.limitations)

    LaunchedEffect(sessionId) {
        val s = app.db.gym().session(sessionId)
        session = s
        if (s != null) slots = app.db.gym().slots(s.programmeId).filter { it.dayIndex == s.dayIndex }
        // Swaps already made in this session, if it was reopened.
        app.db.gym().sets(sessionId).filter { it.substitutedFrom != null }.forEach { overrides[it.position] = it.exerciseId }
    }
    // Rest timer tick, and a buzz when it ends.
    LaunchedEffect(restUntil) {
        while (restUntil > 0) {
            now = System.currentTimeMillis()
            if (now >= restUntil) { vibrate(context); restUntil = 0; break }
            delay(250)
        }
    }
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    BackHandler { onDone() }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.padding(start = 4.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDone, modifier = Modifier.testTag("session_back")) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back (the workout stays open)") }
            Column(Modifier.weight(1f)) {
                Text(session?.title ?: "Workout", style = MaterialTheme.typography.headlineSmall)
                Text("${sets.size} sets logged", style = MaterialTheme.typography.labelMedium, color = LocalExtra.current.subtle)
            }
            Button(onClick = { finishing = true }, shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("finish_session")) { Text("Finish") }
        }
        if (restUntil > 0) {
            val left = ((restUntil - now) / 1000).coerceAtLeast(0)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(12.dp).testTag("rest_timer"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Rest ${left / 60}:${"%02d".format(left % 60)}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { restUntil += 30_000 }) { Text("+30 s") }
                TextButton(onClick = { restUntil = 0 }, modifier = Modifier.testTag("skip_rest")) { Text("Skip") }
            }
        }
        if (reduced) {
            Text(
                when (readiness) {
                    Readiness.REDUCED -> "Recovery is down today: one set fewer per exercise, and loads stay where they were."
                    else -> "Recovery is low today. Keep it light and stop if anything feels wrong. One set fewer per exercise."
                },
                style = MaterialTheme.typography.bodySmall, color = Palette.Warning, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            items(slots, key = { it.id }) { slot ->
                val exId = overrides[slot.position] ?: slot.exerciseId
                val ex = EXERCISE_BY_ID[exId]
                if (ex != null) {
                    val target = (if (reduced) (slot.sets - 1).coerceAtLeast(2) else slot.sets) + (extraSets[slot.position] ?: 0)
                    ExerciseBlock(
                        app, ex, slot, target, sets.filter { it.position == slot.position }, metric, recoveryOk = !reduced,
                        swapped = exId != slot.exerciseId,
                        onLog = { setIndex, kg, reps ->
                            scope.launch {
                                gym.logSet(sessionId, ex.id, slot.position, setIndex, kg, reps, if (exId != slot.exerciseId) slot.exerciseId else null)
                                restUntil = System.currentTimeMillis() + slot.restSec * 1000L
                                now = System.currentTimeMillis()
                            }
                        },
                        onEdit = { s, kg, reps -> scope.launch { gym.updateSet(s.copy(weightKg = kg, reps = reps)) } },
                        onDelete = { s -> scope.launch { gym.deleteSet(s) } },
                        onAddSet = { extraSets[slot.position] = (extraSets[slot.position] ?: 0) + 1 },
                        onSwap = { swapping = slot },
                        onInfo = { onExercise(ex.id) },
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }
            item { Spacer(Modifier.height(30.dp)) }
        }
    }

    swapping?.let { slot ->
        val current = EXERCISE_BY_ID[overrides[slot.position] ?: slot.exerciseId]
        if (current != null) SwapDialog(current, equipment, avoid, onDismiss = { swapping = null }) { newId, always ->
            swapping = null
            overrides[slot.position] = newId
            scope.launch { gym.swap(slot, newId, always); if (always) { overrides.remove(slot.position); slots = app.db.gym().slots(slot.programmeId).filter { it.dayIndex == slot.dayIndex } } }
        }
    }
    if (finishing) {
        FinishDialog(sets, metric, onDismiss = { finishing = false }, onDiscard = { finishing = false; scope.launch { gym.discard(sessionId); onDone() } }) { rpe, notes ->
            finishing = false
            scope.launch { gym.finish(sessionId, rpe, notes); onDone() }
        }
    }
}

@Composable
private fun ExerciseBlock(
    app: FitApp, ex: Exercise, slot: ProgrammeSlot, target: Int, logged: List<SetLog>, metric: Boolean, recoveryOk: Boolean, swapped: Boolean,
    onLog: (Int, Double, Int) -> Unit, onEdit: (SetLog, Double, Int) -> Unit, onDelete: (SetLog) -> Unit,
    onAddSet: () -> Unit, onSwap: () -> Unit, onInfo: () -> Unit,
) {
    var suggestion by remember(ex.id) { mutableStateOf<LoadSuggestion?>(null) }
    var lastText by remember(ex.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(ex.id, recoveryOk) {
        val (last, prev) = app.gymRepo.lastTwo(ex.id)
        suggestion = Progression.suggest(ex, slot.repMin, slot.repMax, last, prev, recoveryOk)
        lastText = if (last.isEmpty()) null else "Last time: " + last.joinToString(", ") { s -> if (s.weightKg > 0) "${w(s.weightKg, metric)} × ${s.reps}" else "${s.reps}" }
    }
    val bodyweight = ex.increment == 0.0
    val unit = repUnit(ex.id)
    FitCard(padding = 14.dp, modifier = Modifier.testTag("block_${slot.position}")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable(onClick = onInfo)) {
                Text(ex.name, style = MaterialTheme.typography.titleMedium)
                Note("${slot.sets} × ${slot.repMin}–${slot.repMax}$unit · rest ${slot.restSec / 60}:${"%02d".format(slot.restSec % 60)} · ${ex.primary}" + if (swapped) " · swapped for today" else "")
            }
            IconButton(onClick = onInfo) { Icon(Icons.Outlined.Info, contentDescription = "How to do it") }
            IconButton(onClick = onSwap, modifier = Modifier.testTag("swap_${slot.position}")) { Icon(Icons.Outlined.SwapHoriz, contentDescription = "Swap exercise") }
        }
        suggestion?.let { Text(it.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("suggest_${slot.position}")) }
        lastText?.let { Note(it) }
        Spacer(Modifier.height(6.dp))
        val rows = maxOf(target, (logged.maxOfOrNull { it.setIndex } ?: -1) + 1)
        for (i in 0 until rows) {
            val done = logged.firstOrNull { it.setIndex == i }
            val defaultKg = done?.weightKg ?: logged.lastOrNull()?.weightKg ?: suggestion?.weightKg
            SetRow(i, done, defaultKg, slot.repMax, bodyweight, unit, metric, "set_${slot.position}_$i",
                onLog = { kg, reps -> onLog(i, kg, reps) }, onEdit = onEdit, onDelete = onDelete)
        }
        TextButton(onClick = onAddSet) { Text("+ Add a set") }
    }
}

private fun w(kg: Double, metric: Boolean) = Units.round1(Units.kgToDisplay(kg, metric)).removeSuffix(".0") + if (metric) " kg" else " lb"

@Composable
private fun SetRow(
    index: Int, done: SetLog?, defaultKg: Double?, repHint: Int, bodyweight: Boolean, unit: String, metric: Boolean, tag: String,
    onLog: (Double, Int) -> Unit, onEdit: (SetLog, Double, Int) -> Unit, onDelete: (SetLog) -> Unit,
) {
    var kg by remember(done?.id, defaultKg) { mutableStateOf(defaultKg?.let { Units.round1(Units.kgToDisplay(it, metric)).removeSuffix(".0") } ?: "") }
    var reps by remember(done?.id) { mutableStateOf(done?.reps?.toString() ?: "") }
    var editing by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${index + 1}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(22.dp))
        if (done != null && !editing) {
            Text(
                (if (done.weightKg > 0) "${w(done.weightKg, metric)} × " else "") + "${done.reps}$unit",
                style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).clickable { editing = true }.testTag("${tag}_done"),
            )
            Icon(Icons.Outlined.Check, contentDescription = "Done", tint = Palette.Accent, modifier = Modifier.size(28.dp).clip(CircleShape))
        } else {
            if (!bodyweight) {
                SmallField(kg, { kg = it }, if (metric) "kg" else "lb", "${tag}_kg", Modifier.weight(1f))
                Spacer(Modifier.width(6.dp))
            }
            SmallField(reps, { reps = it }, if (unit.isBlank()) "reps ($repHint)" else unit.trim(), "${tag}_reps", Modifier.weight(1f))
            Spacer(Modifier.width(6.dp))
            val r = reps.toIntOrNull()
            val k = if (bodyweight) 0.0 else Units.parse(kg)?.let { Units.displayToKg(it, metric) }
            IconButton(
                onClick = {
                    if (r != null && r > 0 && k != null) {
                        if (done != null) { onEdit(done, k, r); editing = false } else onLog(k, r)
                    }
                },
                enabled = r != null && r > 0 && k != null,
                modifier = Modifier.testTag("${tag}_ok"),
            ) { Icon(Icons.Outlined.Check, contentDescription = "Log set") }
            if (done != null) TextButton(onClick = { onDelete(done); editing = false }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun SmallField(value: String, onChange: (String) -> Unit, label: String, tag: String, modifier: Modifier) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(12.dp), modifier = modifier.testTag(tag),
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SwapDialog(current: Exercise, equipment: Set<String>, avoid: Set<com.abeernch.fitcoach.gym.Stress>, onDismiss: () -> Unit, onPick: (String, Boolean) -> Unit) {
    var picked by remember { mutableStateOf<String?>(null) }
    var always by remember { mutableStateOf(false) }
    val options = alternatives(current, equipment, avoid)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        title = { Text("Swap ${current.name}") },
        text = {
            Column {
                Note("Same movement (${current.pattern.label.lowercase()}). Machine taken, or not in this gym? Pick another.")
                LazyColumn(Modifier.height(280.dp)) {
                    items(options, key = { it.id }) { e ->
                        val ok = e.available(equipment)
                        Row(
                            Modifier.fillMaxWidth().clickable { picked = e.id }.padding(vertical = 8.dp).testTag("alt_${e.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(e.name, style = MaterialTheme.typography.bodyLarge, color = if (picked == e.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                Note(listOfNotNull(if (ok) null else "needs equipment you did not list", if ((e.stress intersect avoid).isNotEmpty()) "loads a joint you listed" else null).joinToString(" · ").ifEmpty { e.primary })
                            }
                            if (picked == e.id) Icon(Icons.Outlined.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                        HorizontalDivider(color = LocalExtra.current.faint)
                    }
                }
                Spacer(Modifier.height(6.dp))
                PillChoice(listOf("today" to "Just today", "always" to "Always use it"), setOf(if (always) "always" else "today"), "swapmode") { always = it == "always" }
                Note("Either way the app remembers which exercises you prefer.")
            }
        },
        confirmButton = { TextButton(onClick = { picked?.let { onPick(it, always) } }, enabled = picked != null, modifier = Modifier.testTag("swap_confirm")) { Text("Swap") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun FinishDialog(sets: List<SetLog>, metric: Boolean, onDismiss: () -> Unit, onDiscard: () -> Unit, onFinish: (Int?, String) -> Unit) {
    var rpe by remember { mutableStateOf<Int?>(null) }
    var notes by remember { mutableStateOf("") }
    val volume = sets.sumOf { it.weightKg * it.reps }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        title = { Text(if (sets.isEmpty()) "Nothing logged" else "Finish workout") },
        text = {
            Column {
                if (sets.isEmpty()) {
                    Note("No sets were logged. Discard this workout?")
                } else {
                    Text("${sets.size} sets · ${sets.map { it.exerciseId }.distinct().size} exercises" + if (volume > 0) " · ${Units.thousands(Units.kgToDisplay(volume, metric).roundToInt())} ${if (metric) "kg" else "lb"} lifted" else "", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(8.dp))
                    Note("How hard was it overall? (1 easy, 10 maximal)")
                    PillChoice((1..10).map { it.toString() to it.toString() }, rpe?.let { setOf(it.toString()) } ?: emptySet(), "rpe") { rpe = it.toInt() }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().testTag("f_session_notes"))
                }
            }
        },
        confirmButton = {
            if (sets.isEmpty()) TextButton(onClick = onDiscard, modifier = Modifier.testTag("discard_session")) { Text("Discard", color = MaterialTheme.colorScheme.error) }
            else TextButton(onClick = { onFinish(rpe, notes) }, modifier = Modifier.testTag("finish_confirm")) { Text("Save workout") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep going") } },
    )
}

