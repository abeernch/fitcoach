package com.abeernch.fitcoach.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.abeernch.fitcoach.BuildConfig
import com.abeernch.fitcoach.FitApp
import com.abeernch.fitcoach.backup.Backup
import com.abeernch.fitcoach.backup.BackupData
import com.abeernch.fitcoach.backup.BackupError
import com.abeernch.fitcoach.data.FoodRepo
import com.abeernch.fitcoach.data.Meal
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.Reminder
import com.abeernch.fitcoach.data.Secrets
import com.abeernch.fitcoach.net.Claude
import com.abeernch.fitcoach.net.NetError
import com.abeernch.fitcoach.reminders.Reminders
import com.abeernch.fitcoach.ui.onboarding.Draft
import com.abeernch.fitcoach.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** A full-screen settings page with a back arrow. */
@Composable
fun SubPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("page_back")) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
            Text(title, style = MaterialTheme.typography.headlineSmall)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            content()
            Spacer(Modifier.height(28.dp))
        }
    }
}

private val REMINDER_LABELS = mapOf(
    Meal.BREAKFAST.name to "Breakfast", Meal.LUNCH.name to "Lunch", Meal.SNACK.name to "Afternoon snack", Meal.DINNER.name to "Dinner",
    FoodRepo.KEY_WATER to "Water", FoodRepo.KEY_WEIGH_IN to "Morning weigh-in", FoodRepo.KEY_EVENING to "Evening review",
    FoodRepo.KEY_MORNING to "Morning briefing", FoodRepo.KEY_WEEKLY to "Weekly report (Mondays)",
)
private val ORDER = listOf(FoodRepo.KEY_MORNING, Meal.BREAKFAST.name, Meal.LUNCH.name, Meal.SNACK.name, Meal.DINNER.name, FoodRepo.KEY_WATER, FoodRepo.KEY_WEIGH_IN, FoodRepo.KEY_EVENING, FoodRepo.KEY_WEEKLY)

@Composable
fun RemindersScreen(food: FoodRepo, profile: Profile, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var allowed by remember { mutableStateOf(Reminders.canNotify(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = Reminders.canNotify(context) }
    LaunchedEffect(Unit) { food.ensureReminders(profile) }
    val list by food.reminders.collectAsState(initial = emptyList())

    fun save(r: Reminder) {
        scope.launch { food.saveReminder(r); Reminders.schedule(context, r) }
    }

    SubPage("Reminders", onBack) {
        FitCard {
            if (allowed) {
                Text("Notifications are on", style = MaterialTheme.typography.titleMedium)
                Note("Reminders arrive even when the app is closed. Times can be a few minutes late: Android groups alarms to save battery.")
            } else {
                Text("Notifications are off", style = MaterialTheme.typography.titleMedium, color = Palette.Warning)
                Note("Allow notifications for reminders to work.")
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("allow_notifications"),
                ) { Text("Allow notifications") }
            }
        }
        Note("Meal and weigh-in reminders only appear if you have not logged it yet. One follow-up comes later if it is still missing.", Modifier.padding(4.dp))
        ORDER.mapNotNull { k -> list.firstOrNull { it.key == k } }.forEach { r -> ReminderCard(r, ::save) }
    }
}

@Composable
private fun ReminderCard(r: Reminder, onSave: (Reminder) -> Unit) {
    var time by remember(r.key) { mutableStateOf(Draft.clock(r.minute)) }
    var end by remember(r.key) { mutableStateOf(Draft.clock(r.endMinute)) }
    var follow by remember(r.key) { mutableStateOf(r.followUpMin.toString()) }
    var snooze by remember(r.key) { mutableStateOf(r.snoozeMin.toString()) }
    var every by remember(r.key) { mutableStateOf((r.intervalMin / 60.0).let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }) }
    val water = r.key == FoodRepo.KEY_WATER
    val canFollow = r.key !in setOf(FoodRepo.KEY_WATER, FoodRepo.KEY_EVENING, FoodRepo.KEY_MORNING, FoodRepo.KEY_WEEKLY)

    fun commit() {
        val m = Draft.parseClock(time)?.takeIf { it < 24 * 60 } ?: return
        var n = r.copy(minute = m, snoozeMin = snooze.toIntOrNull()?.coerceIn(5, 240) ?: r.snoozeMin)
        if (canFollow) n = n.copy(followUpMin = follow.toIntOrNull()?.coerceIn(0, 600) ?: r.followUpMin)
        if (water) {
            val e = Draft.parseClock(end)?.takeIf { it < 24 * 60 } ?: r.endMinute
            val h = every.replace(",", ".").toDoubleOrNull()?.coerceIn(0.5, 6.0) ?: (r.intervalMin / 60.0)
            n = n.copy(endMinute = e, intervalMin = (h * 60).toInt())
        }
        if (n != r) onSave(n)
    }

    SectionLabel(REMINDER_LABELS[r.key] ?: r.key)
    FitCard(padding = 12.dp, modifier = Modifier.testTag("rem_${r.key}")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (r.enabled) "On" else "Off", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Switch(checked = r.enabled, onCheckedChange = { onSave(r.copy(enabled = it)) }, modifier = Modifier.testTag("rem_switch_${r.key}"))
        }
        if (r.enabled) {
            Row {
                Field(if (water) "From" else "Time", time, { time = it; commit() }, "rem_time_${r.key}", Modifier.weight(1f), number = false)
                if (water) {
                    Spacer(Modifier.width(8.dp)); Field("Until", end, { end = it; commit() }, "rem_end_${r.key}", Modifier.weight(1f), number = false)
                }
            }
            Row {
                if (water) { Field("Every", every, { every = it; commit() }, "rem_every_${r.key}", Modifier.weight(1f), "hours"); Spacer(Modifier.width(8.dp)) }
                if (canFollow) { Field("Follow-up after", follow, { follow = it; commit() }, "rem_follow_${r.key}", Modifier.weight(1f), "min"); Spacer(Modifier.width(8.dp)) }
                Field("Snooze", snooze, { snooze = it; commit() }, "rem_snooze_${r.key}", Modifier.weight(1f), "min")
            }
            if (water) Note("Only reminds when you are behind the day's water target for that time.")
            if (canFollow) Note("Follow-up 0 turns it off.")
        }
    }
}

/** Claude and USDA keys, stored encrypted in the phone's keystore. */
@Composable
fun AiSettingsScreen(food: FoodRepo, onBack: () -> Unit) {
    val secrets = food.secrets
    val scope = rememberCoroutineScope()
    var claudeKey by remember { mutableStateOf("") }
    var usdaKey by remember { mutableStateOf("") }
    var claudeHint by remember { mutableStateOf(secrets.hint(Secrets.CLAUDE)) }
    var usdaHint by remember { mutableStateOf(secrets.hint(Secrets.USDA)) }
    var model by remember { mutableStateOf(secrets.claudeModel) }
    var status by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }

    SubPage("Food and AI", onBack) {
        SectionLabel("Claude (meal photos, and later the coach)")
        FitCard {
            Text(if (claudeHint != null) "Key saved, ending …$claudeHint" else "No key saved", style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("claude_key_state"))
            Note("Create a key at console.anthropic.com under API keys. Usage is billed to that account. The key is encrypted with a key held by this phone's keystore and is never in backups.")
            SecretField("Claude API key", claudeKey, { claudeKey = it }, "f_claude_key")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { secrets.put(Secrets.CLAUDE, claudeKey); claudeHint = secrets.hint(Secrets.CLAUDE); claudeKey = ""; status = "Claude key saved." },
                    enabled = claudeKey.isNotBlank(), shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("save_claude_key")) { Text("Save") }
                OutlinedButton(
                    onClick = {
                        val k = secrets.get(Secrets.CLAUDE)
                        if (k != null) {
                            testing = true; status = null
                            scope.launch {
                                status = try { Claude.test(k, model); "The key works with ${Claude.MODELS.first { it.first == model }.second}." } catch (e: NetError) { e.message } finally { testing = false }
                            }
                        }
                    },
                    enabled = claudeHint != null && !testing, shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("test_claude_key"),
                ) { Text(if (testing) "Testing…" else "Test") }
                if (claudeHint != null) OutlinedButton(onClick = { secrets.put(Secrets.CLAUDE, null); claudeHint = null; status = "Claude key removed." }, shape = RoundedCornerShape(14.dp)) { Text("Remove") }
            }
            Spacer(Modifier.height(8.dp))
            Note("Model")
            PillChoice(Claude.MODELS, setOf(model), "model") { model = it; secrets.claudeModel = it }
        }
        SectionLabel("USDA FoodData Central (food search)")
        FitCard {
            Text(if (usdaHint != null) "Your key saved, ending …$usdaHint" else "No key: USDA search is off", style = MaterialTheme.typography.titleMedium)
            Note("USDA no longer accepts its shared demo key for searches. Get a free personal key at fdc.nal.usda.gov/api-key-signup (name and email, sent at once). It allows 1,000 searches an hour. The 85 built-in foods, barcodes and photos work without it.")
            SecretField("USDA API key", usdaKey, { usdaKey = it }, "f_usda_key")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { secrets.put(Secrets.USDA, usdaKey); usdaHint = secrets.hint(Secrets.USDA); usdaKey = ""; status = "USDA key saved." },
                    enabled = usdaKey.isNotBlank(), shape = RoundedCornerShape(14.dp)) { Text("Save") }
                if (usdaHint != null) OutlinedButton(onClick = { secrets.put(Secrets.USDA, null); usdaHint = null; status = "USDA key removed." }, shape = RoundedCornerShape(14.dp)) { Text("Remove") }
            }
        }
        status?.let { Spacer(Modifier.height(10.dp)); Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ai_status")) }
        Spacer(Modifier.height(10.dp))
        Note("Barcode lookups use Open Food Facts, which needs no key. MyFitnessPal has no public API, so it is not used.")
    }
}

@Composable
private fun SecretField(label: String, value: String, onChange: (String) -> Unit, tag: String) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag(tag),
    )
}

/** Encrypted export to a file the person chooses, and restore from one. */
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as FitApp
    val scope = rememberCoroutineScope()
    var pass by remember { mutableStateOf("") }
    var pass2 by remember { mutableStateOf("") }
    var restorePass by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var pendingFile by remember { mutableStateOf<ByteArray?>(null) }
    var readyToRestore by remember { mutableStateOf<BackupData?>(null) }
    var busy by remember { mutableStateOf(false) }
    var withPhotos by remember { mutableStateOf(true) }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            status = try {
                val bytes = Backup.export(app.db, pass.toCharArray(), BuildConfig.VERSION_NAME, if (withPhotos) app.photos else null)
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } }
                pass = ""; pass2 = ""
                "Backup saved (${bytes.size / 1024} KB). Keep the password: without it the file cannot be opened."
            } catch (e: Exception) { "Backup failed: ${e.message}" } finally { busy = false }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            pendingFile = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
            status = if (pendingFile == null) "Could not read that file." else "File chosen. Enter its password."
        }
    }

    SubPage("Backup and restore", onBack) {
        SectionLabel("Make a backup")
        FitCard {
            Note("Saves everything (profile, weigh-ins, measurements, food log, watch data, gym log, coach chat, reminders) into one encrypted file. Save it to Google Drive or send it to yourself. API keys are not included.")
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Include body photos", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                androidx.compose.material3.Switch(checked = withPhotos, onCheckedChange = { withPhotos = it }, modifier = Modifier.testTag("include_photos"))
            }
            SecretField("Password (8 or more characters)", pass, { pass = it }, "f_backup_pass")
            SecretField("Password again", pass2, { pass2 = it }, "f_backup_pass2")
            val ok = pass.length >= 8 && pass == pass2
            if (pass2.isNotEmpty() && pass != pass2) Text("The passwords do not match.", color = MaterialTheme.colorScheme.error)
            Button(onClick = { create.launch("fitcoach-backup-${LocalDate.now()}.fcbk") }, enabled = ok && !busy, shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("make_backup")) { Text("Save backup file") }
        }
        SectionLabel("Restore")
        FitCard {
            Note("Replaces everything on this phone with the backup's contents.")
            OutlinedButton(onClick = { open.launch(arrayOf("*/*")) }, shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("choose_backup")) { Text("Choose backup file") }
            if (pendingFile != null) {
                SecretField("Backup password", restorePass, { restorePass = it }, "f_restore_pass")
                Button(
                    onClick = {
                        val file = pendingFile
                        if (file != null) busy = true
                        if (file != null) scope.launch {
                            try {
                                val d = Backup.read(file, restorePass.toCharArray())
                                readyToRestore = d
                                status = "Backup from ${d.exportedAt.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }}: " +
                                    "${d.weights.size} weigh-ins, ${d.foodLogs.size} food entries, ${d.photos.size} photos."
                            } catch (e: BackupError) { status = e.message } finally { busy = false }
                        }
                    },
                    enabled = restorePass.isNotEmpty() && !busy, shape = RoundedCornerShape(14.dp), modifier = Modifier.testTag("read_backup"),
                ) { Text("Open backup") }
            }
        }
        status?.let { Spacer(Modifier.height(10.dp)); Text(it, modifier = Modifier.testTag("backup_status")) }
        Spacer(Modifier.height(10.dp))
        Note("Body photos stay encrypted inside the backup file and are restored to this app only, never to the gallery.", Modifier.padding(start = 4.dp))
    }

    readyToRestore?.let { d ->
        ConfirmDialog(
            "Replace all data?",
            "Everything on this phone will be replaced by the backup (${d.weights.size} weigh-ins, ${d.foodLogs.size} food entries). This cannot be undone.",
            "Restore",
            onDismiss = { readyToRestore = null },
        ) {
            readyToRestore = null
            scope.launch {
                Backup.restore(app.db, d, app.photos)
                Reminders.scheduleAll(context)
                pendingFile = null; restorePass = ""
                status = "Restored."
            }
        }
    }
}

