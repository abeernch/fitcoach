package com.abeernch.fitcoach.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.abeernch.fitcoach.domain.Units
import com.abeernch.fitcoach.ui.theme.LocalExtra
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A scrolling tab page with a large title and the settings button. */
@Composable
fun TabPage(title: String, subtitle: String? = null, onSettings: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelMedium, color = LocalExtra.current.subtle)
                Text(title, style = MaterialTheme.typography.headlineMedium)
            }
            if (onSettings != null) {
                IconButton(onClick = onSettings, modifier = Modifier.testTag("open_settings")) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        content()
        Spacer(Modifier.height(28.dp))
    }
}

val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.US)

fun dayLabel(day: Long): String = LocalDate.ofEpochDay(day).format(DAY_FORMAT)

/** Asks for a weight in the person's units and returns it in kg. */
// Dialogs are separate windows, so they expose their test tags themselves.
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WeightDialog(metric: Boolean, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        title = { Text("Log weight") },
        text = {
            Column {
                Note("Same time each day is best: morning, after the toilet, before eating.")
                Spacer(Modifier.height(8.dp))
                Field("Weight", text, { text = it; error = null }, "f_logweight", suffix = Units.weightUnit(metric), supporting = error)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val kg = Units.parse(text)?.let { Units.displayToKg(it, metric) }
                    if (kg == null || kg !in 35.0..300.0) error = "Enter a weight between 35 and 300 kg." else onSave(kg)
                },
                modifier = Modifier.testTag("save_weight"),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm, modifier = Modifier.testTag("confirm")) { Text(confirm, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
