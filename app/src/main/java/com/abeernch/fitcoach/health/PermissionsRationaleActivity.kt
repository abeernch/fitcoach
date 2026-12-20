package com.abeernch.fitcoach.health

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.abeernch.fitcoach.ui.theme.FitTheme

/**
 * Health Connect shows this page when someone asks why FitCoach wants health data. Android 14 and later
 * refuse to grant the permissions to an app without it.
 */
class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FitTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.statusBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
                        Text("How FitCoach uses your health data", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(12.dp))
                        listOf(
                            "FitCoach is a personal app with one user. It reads steps, distance, calories burned, heart rate, resting heart rate, workouts, sleep, blood oxygen and weight that your watch app (Zepp) writes to Health Connect.",
                            "It uses them to show your activity and sleep, to suggest how hard to train each day, and to plan food and training around what you actually did.",
                            "The data is stored only on this phone, in the app's private storage. It is never sent to a server or shared with anyone. If you use the AI coach, the numbers it needs for your question are sent to Claude with your own API key, only when you ask.",
                            "FitCoach does not write anything to Health Connect. You can remove its access at any time in Health Connect's settings, and delete everything it stored in FitCoach's Settings.",
                        ).forEach { Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = 12.dp)) }
                        Button(onClick = { finish() }) { Text("Close") }
                    }
                }
            }
        }
    }
}
