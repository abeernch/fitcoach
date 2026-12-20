package com.abeernch.fitcoach

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextOverflow
import com.abeernch.fitcoach.data.AppDatabase
import com.abeernch.fitcoach.data.Measurement
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.WeightEntry
import com.abeernch.fitcoach.data.Repository
import com.abeernch.fitcoach.ui.ActivityScreen
import com.abeernch.fitcoach.ui.CoachScreen
import com.abeernch.fitcoach.ui.HomeScreen
import com.abeernch.fitcoach.ui.MeasurementScreen
import com.abeernch.fitcoach.ui.NutritionScreen
import com.abeernch.fitcoach.ui.ProgressScreen
import com.abeernch.fitcoach.ui.SettingsScreen
import com.abeernch.fitcoach.ui.WorkoutsScreen
import com.abeernch.fitcoach.ui.onboarding.OnboardingScreen
import com.abeernch.fitcoach.ui.theme.FitTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class FitApp : Application() {
    val db: AppDatabase by lazy { AppDatabase.open(this) }
    val repo: Repository by lazy { Repository(db) }
}

enum class Tab(val label: String, val icon: ImageVector, val tag: String) {
    HOME("Home", Icons.Outlined.Home, "tab_home"),
    FOOD("Food", Icons.Outlined.Restaurant, "tab_food"),
    TRAIN("Train", Icons.Outlined.FitnessCenter, "tab_train"),
    ACTIVITY("Activity", Icons.Outlined.DirectionsRun, "tab_activity"),
    PROGRESS("Progress", Icons.Outlined.ShowChart, "tab_progress"),
    COACH("Coach", Icons.Outlined.AutoAwesome, "tab_coach"),
}

/** Full-screen pages opened over the tabs. */
enum class Page { NONE, SETTINGS, EDIT_PROFILE, ADD_MEASUREMENT }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = (application as FitApp).repo
        val seedDemo = BuildConfig.TEST_HOOKS && intent.getBooleanExtra("seed_demo", false)
        setContent { FitTheme { Root(repo, seedDemo) } }
    }
}

/** Holds the profile once loaded: null inside means "no profile yet". */
private class Loaded(val profile: Profile?)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun Root(repo: Repository, seedDemo: Boolean) {
    val loadedFlow = remember { repo.profile.map { Loaded(it) } }
    val loaded by loadedFlow.collectAsState(initial = null)
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .semantics { testTagsAsResourceId = true }
    ) {
        val profile = loaded?.profile
        if (loaded == null) {
            // Still reading the database: show the plain background for a moment.
        } else if (profile == null || !profile.onboarded) {
            OnboardingScreen(repo, null, null, null, onDone = {})
        } else {
            MainShell(repo, profile, seedDemo)
        }
    }
}

@Composable
private fun MainShell(repo: Repository, profile: Profile, seedDemo: Boolean) {
    val weights by repo.weights.collectAsState(initial = emptyList())
    val measurements by repo.measurements.collectAsState(initial = emptyList())
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var page by rememberSaveable { mutableStateOf(Page.NONE) }
    val currentKg = repo.trendOf(weights).lastOrNull()?.trend ?: profile.startWeightKg

    if (seedDemo) {
        LaunchedEffect(Unit) {
            if (repo.weights.first().none { it.source == "demo" }) repo.seedDemoWeights(profile.startWeightKg + 2.5)
        }
    }

    when (page) {
        Page.EDIT_PROFILE -> OnboardingScreen(
            repo, profile, measurements.firstOrNull(), currentKg,
            onDone = { page = Page.SETTINGS }, onCancel = { page = Page.SETTINGS },
        )
        Page.SETTINGS -> {
            BackHandler { page = Page.NONE }
            SettingsScreen(repo, profile, onBack = { page = Page.NONE }, onEditProfile = { page = Page.EDIT_PROFILE })
        }
        Page.ADD_MEASUREMENT -> {
            BackHandler { page = Page.NONE }
            MeasurementScreen(repo, profile, onDone = { page = Page.NONE })
        }
        Page.NONE -> Tabs(repo, profile, weights, measurements, tab, onTab = { tab = it }, onPage = { page = it })
    }
}

@Composable
private fun Tabs(
    repo: Repository,
    profile: Profile,
    weights: List<WeightEntry>,
    measurements: List<Measurement>,
    tab: Tab,
    onTab: (Tab) -> Unit,
    onPage: (Page) -> Unit,
) {
    BackHandler(enabled = tab != Tab.HOME) { onTab(Tab.HOME) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // Each tab page pads for the status bar itself; the navigation bar pads for the gesture bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { onTab(t) },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label, maxLines = 1, overflow = TextOverflow.Clip) },
                        alwaysShowLabel = true,
                        colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer),
                        modifier = Modifier.testTag(t.tag),
                    )
                }
            }
        },
    ) { inner ->
        Box(Modifier.padding(inner)) {
            val openSettings = { onPage(Page.SETTINGS) }
            when (tab) {
                Tab.HOME -> HomeScreen(repo, profile, weights, onSettings = openSettings, onOpen = onTab)
                Tab.FOOD -> NutritionScreen(repo, profile, onSettings = openSettings)
                Tab.TRAIN -> WorkoutsScreen(profile, onSettings = openSettings)
                Tab.ACTIVITY -> ActivityScreen(profile, onSettings = openSettings)
                Tab.PROGRESS -> ProgressScreen(repo, profile, weights, measurements, onSettings = openSettings, onAddMeasurement = { onPage(Page.ADD_MEASUREMENT) })
                Tab.COACH -> CoachScreen(onSettings = openSettings)
            }
        }
    }
}
