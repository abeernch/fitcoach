package com.abeernch.fitcoach.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.abeernch.fitcoach.BuildConfig
import com.abeernch.fitcoach.Page
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.Repository
import com.abeernch.fitcoach.data.ageYears
import com.abeernch.fitcoach.domain.Units
import com.abeernch.fitcoach.ui.theme.LocalExtra
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(repo: Repository, profile: Profile, onBack: () -> Unit, onPage: (Page) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    var recalculated by remember { mutableStateOf<String?>(null) }
    val metric = profile.metric

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back")) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
            Text("Settings", style = MaterialTheme.typography.headlineSmall)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            SectionLabel("Profile and goals")
            FitCard(padding = 6.dp) {
                Column(Modifier.padding(12.dp)) {
                    Text(profile.name.ifBlank { "You" }, style = MaterialTheme.typography.titleLarge)
                    Note(
                        "${profile.ageYears()} years · ${Units.heightLabel(profile.heightCm, metric)} · " +
                            "start ${Units.weight(profile.startWeightKg, metric)} · target ${Units.weight(profile.targetWeightKg, metric)} in ${profile.timelineWeeks} weeks"
                    )
                }
                SettingRow("Edit profile, training, food and goals", "Targets are worked out again when you save", "edit_profile") { onPage(Page.EDIT_PROFILE) }
                SettingRow("Work out targets again", recalculated ?: "Uses your latest weight trend", "recalculate") {
                    scope.launch {
                        val t = repo.recalculate(profile, "Recalculated from Settings")
                        recalculated = "Now ${Units.thousands(t.calories)} kcal and ${t.proteinG} g protein"
                    }
                }
            }

            SectionLabel("Units")
            FitCard(padding = 12.dp) {
                PillChoice(listOf("metric" to "kg and cm", "imperial" to "lb and inches"), setOf(if (metric) "metric" else "imperial"), "set_units") {
                    scope.launch { repo.setMetric(it == "metric") }
                }
            }

            SectionLabel("Reminders and connections")
            FitCard(padding = 6.dp) {
                SettingRow("Reminders", "Meals, water, weigh-in, evening review", "open_reminders") { onPage(Page.REMINDERS) }
                SettingRow("Food and AI", "Claude API key for meal photos, USDA food search key", "open_ai") { onPage(Page.AI) }
                Column(Modifier.padding(12.dp)) {
                    Text("Watch (Zepp via Health Connect)", style = MaterialTheme.typography.titleMedium)
                    Note("Connect, sync and check the status on the Activity tab.")
                }
            }

            SectionLabel("Your data")
            FitCard(padding = 6.dp) {
                Column(Modifier.padding(12.dp)) {
                    Note("Everything is stored only on this phone. Online services get only what you ask for: a food search, a barcode, or a meal photo you send for an estimate.")
                }
                SettingRow("Backup and restore", "Encrypted file you keep in Drive or anywhere", "open_backup") { onPage(Page.BACKUP) }
                SettingRow("Delete all data", "Profile, weigh-ins, measurements, food log, watch data and targets", "delete_all", danger = true) { confirmDelete = true }
            }

            Spacer(Modifier.height(16.dp))
            Note("FitCoach ${BuildConfig.VERSION_NAME}" + if (BuildConfig.TEST_HOOKS) " · test build" else "", Modifier.padding(start = 4.dp))
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            "Delete all data?",
            "Your profile, every weigh-in, measurement, food entry, target, body photo and coach message will be deleted from this phone. This cannot be undone. A backup file you made earlier can still restore it.",
            "Delete everything",
            onDismiss = { confirmDelete = false },
        ) {
            confirmDelete = false
            scope.launch {
                repo.deleteEverything()
                (context.applicationContext as com.abeernch.fitcoach.FitApp).photos.deleteAll()
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, detail: String, tag: String, onClick: () -> Unit) = SettingRow(title, detail, tag, false, onClick)

@Composable
private fun SettingRow(title: String, detail: String, tag: String, danger: Boolean, onClick: () -> Unit) {
    HorizontalDivider(color = LocalExtra.current.faint)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(tag).padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.subtle)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = LocalExtra.current.subtle)
    }
}
