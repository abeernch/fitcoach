package com.abeernch.fitcoach

import android.app.Application
import android.content.Intent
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
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.abeernch.fitcoach.data.FoodRepo
import com.abeernch.fitcoach.data.GymRepo
import com.abeernch.fitcoach.data.Meal
import com.abeernch.fitcoach.data.Measurement
import com.abeernch.fitcoach.data.Profile
import com.abeernch.fitcoach.data.Repository
import com.abeernch.fitcoach.data.Secrets
import com.abeernch.fitcoach.data.WeightEntry
import com.abeernch.fitcoach.data.mealOf
import com.abeernch.fitcoach.data.today
import com.abeernch.fitcoach.health.Health
import com.abeernch.fitcoach.health.SyncWorker
import com.abeernch.fitcoach.health.TestHealthData
import com.abeernch.fitcoach.reminders.Reminders
import com.abeernch.fitcoach.ui.activity.ActivityScreen
import com.abeernch.fitcoach.ui.AiSettingsScreen
import com.abeernch.fitcoach.ui.BackupScreen
import com.abeernch.fitcoach.ui.coach.CoachScreen
import com.abeernch.fitcoach.ui.coach.ChatScreen
import com.abeernch.fitcoach.ui.coach.ContextScreen
import com.abeernch.fitcoach.ui.progress.CompareScreen
import com.abeernch.fitcoach.ui.progress.PhotosScreen
import com.abeernch.fitcoach.ui.progress.ReportScreen
import com.abeernch.fitcoach.domain.ReportKind
import com.abeernch.fitcoach.ui.HomeScreen
import com.abeernch.fitcoach.ui.MeasurementScreen
import com.abeernch.fitcoach.ui.ProgressScreen
import com.abeernch.fitcoach.ui.RemindersScreen
import com.abeernch.fitcoach.ui.SettingsScreen
import com.abeernch.fitcoach.ui.train.ExerciseScreen
import com.abeernch.fitcoach.ui.train.LibraryScreen
import com.abeernch.fitcoach.ui.train.SessionScreen
import com.abeernch.fitcoach.ui.train.TrainScreen
import com.abeernch.fitcoach.ui.food.AddFoodScreen
import com.abeernch.fitcoach.ui.food.FoodScreen
import com.abeernch.fitcoach.ui.food.PhotoScreen
import com.abeernch.fitcoach.ui.onboarding.OnboardingScreen
import com.abeernch.fitcoach.ui.theme.FitTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class FitApp : Application() {
    val db: AppDatabase by lazy { AppDatabase.open(this) }
    val repo: Repository by lazy { Repository(db) }
    val secrets: Secrets by lazy { Secrets(this) }
    val foodRepo: FoodRepo by lazy { FoodRepo(db, secrets) }
    val gymRepo: GymRepo by lazy { GymRepo(db) }
    val photos: com.abeernch.fitcoach.data.PhotoStore by lazy { com.abeernch.fitcoach.data.PhotoStore(this) }
    val coach: com.abeernch.fitcoach.coach.Coach by lazy { com.abeernch.fitcoach.coach.Coach(this) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            foodRepo.ensureBuiltins()
            Reminders.scheduleAll(this@FitApp)
        }
        SyncWorker.schedule(this)
    }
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
enum class Page { NONE, SETTINGS, EDIT_PROFILE, ADD_MEASUREMENT, ADD_FOOD, PHOTO, REMINDERS, AI, BACKUP, SESSION, EXERCISE, LIBRARY, PHOTOS, COMPARE, REPORT, CHAT, CONTEXT }

/** Where a notification asked to go: "food" (optionally with a meal) or "weight". */
data class Route(val open: String, val meal: String?)

class MainActivity : ComponentActivity() {
    private val route: MutableState<Route?> = mutableStateOf(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as FitApp
        val seedDemo = BuildConfig.TEST_HOOKS && intent.getBooleanExtra("seed_demo", false)
        if (BuildConfig.TEST_HOOKS) testHooks(app, intent)
        route.value = routeOf(intent)
        setContent { FitTheme { Root(app, seedDemo, route) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (BuildConfig.TEST_HOOKS) testHooks(application as FitApp, intent)
        route.value = routeOf(intent)
    }

    override fun onResume() {
        super.onResume()
        // Notification permission can change outside the app, so alarms are set again on each return.
        (application as FitApp).scope.launch { Reminders.scheduleAll(this@MainActivity) }
    }

    private fun routeOf(i: Intent?): Route? = i?.getStringExtra("open")?.let { Route(it, i.getStringExtra("meal")) }

    /** Emulator test build only: launch options to set a test key or fire a reminder at once. */
    private fun testHooks(app: FitApp, i: Intent) {
        i.getStringExtra("set_claude_key")?.let { app.secrets.put(Secrets.CLAUDE, it) }
        i.getStringExtra("fire_reminder")?.let { key -> app.scope.launch { Reminders.fire(app, key, followUp = false) } }
        if (i.getBooleanExtra("start_test_session", false)) app.scope.launch {
            val p = app.db.profile().get() ?: return@launch
            app.gymRepo.ensure(p)
            val prog = app.db.gym().active() ?: return@launch
            val first = app.db.gym().slots(prog.id).firstOrNull() ?: return@launch
            val id = app.gymRepo.startSession(prog.id, first.dayIndex, first.dayName)
            route.value = Route("session", id.toString())
        }
        if (i.getBooleanExtra("seed_photos", false)) app.scope.launch { TestSeeds.photos(app) }
        if (i.getBooleanExtra("seed_history", false)) app.scope.launch { TestSeeds.history(app) }
        if (i.getBooleanExtra("coach_consent", false)) app.secrets.coachConsent = true
        if (i.getBooleanExtra("backup_roundtrip", false)) app.scope.launch {
            val r = runCatching { TestSeeds.backupRoundTrip(app) }.getOrElse { "backup roundtrip FAILED: $it" }
            android.util.Log.w("FitCoachTest", r)
        }
        if (i.getBooleanExtra("seed_health", false)) app.scope.launch {
            val n = runCatching { TestHealthData.write(app) }.fold({ "wrote $it" }, { "failed: $it" })
            android.util.Log.w("FitCoachTest", "seed_health $n")
            val r = Health.sync(app)
            android.util.Log.w("FitCoachTest", "sync after seed: ${r.message}")
            runCatching { TestHealthData.diagnose(app) }.onFailure { android.util.Log.w("FitCoachDiag", "diagnose failed: $it") }
        }
    }
}

/** Holds the profile once loaded: null inside means "no profile yet". */
private class Loaded(val profile: Profile?)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun Root(app: FitApp, seedDemo: Boolean, route: MutableState<Route?>) {
    val repo = app.repo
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
            OnboardingScreen(repo, null, null, null, onDone = { app.scope.launch { Reminders.scheduleAll(app) } })
        } else {
            MainShell(app, profile, seedDemo, route)
        }
    }
}

@Composable
private fun MainShell(app: FitApp, profile: Profile, seedDemo: Boolean, route: MutableState<Route?>) {
    val repo = app.repo
    val food = app.foodRepo
    val weights by repo.weights.collectAsState(initial = emptyList())
    val measurements by repo.measurements.collectAsState(initial = emptyList())
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var page by rememberSaveable { mutableStateOf(Page.NONE) }
    var foodDay by rememberSaveable { mutableLongStateOf(today()) }
    var addMeal by rememberSaveable { mutableStateOf(Meal.BREAKFAST.name) }
    var cameFrom by rememberSaveable { mutableStateOf(Page.NONE) }
    var sessionId by rememberSaveable { mutableLongStateOf(0L) }
    var exerciseId by rememberSaveable { mutableStateOf("") }
    var exerciseBack by rememberSaveable { mutableStateOf(Page.NONE) }
    var reportKind by rememberSaveable { mutableStateOf(ReportKind.WEEK.name) }
    var reportOffset by rememberSaveable { mutableStateOf(0) }
    var chatPrompt by rememberSaveable { mutableStateOf<String?>(null) }
    var compareBack by rememberSaveable { mutableStateOf(Page.NONE) }
    fun openChat(prompt: String?) { chatPrompt = prompt; page = Page.CHAT }
    fun openExercise(id: String, from: Page) { exerciseId = id; if (page != Page.EXERCISE) exerciseBack = from; page = Page.EXERCISE }
    val currentKg = repo.trendOf(weights).lastOrNull()?.trend ?: profile.startWeightKg

    if (seedDemo) {
        LaunchedEffect(Unit) {
            if (repo.weights.first().none { it.source == "demo" }) repo.seedDemoWeights(profile.startWeightKg + 2.5)
        }
    }

    // A tapped notification opens the matching screen.
    val r = route.value
    LaunchedEffect(r) {
        if (r != null) {
            when (r.open) {
                "food" -> {
                    tab = Tab.FOOD; foodDay = today()
                    if (r.meal != null) { addMeal = mealOf(r.meal).name; page = Page.ADD_FOOD } else page = Page.NONE
                }
                "weight" -> { tab = Tab.PROGRESS; page = Page.NONE }
                "activity" -> { tab = Tab.ACTIVITY; page = Page.NONE }
                "session" -> r.meal?.toLongOrNull()?.let { sessionId = it; page = Page.SESSION }
                "coach" -> { tab = Tab.COACH; page = Page.NONE }
                "report" -> { reportKind = ReportKind.WEEK.name; reportOffset = r.meal?.toIntOrNull() ?: -1; page = Page.REPORT }
            }
            route.value = null
        }
    }

    when (page) {
        Page.EDIT_PROFILE -> OnboardingScreen(
            repo, profile, measurements.firstOrNull(), currentKg,
            onDone = { page = Page.SETTINGS }, onCancel = { page = Page.SETTINGS },
        )
        Page.SETTINGS -> {
            BackHandler { page = Page.NONE }
            SettingsScreen(repo, profile, onBack = { page = Page.NONE }, onPage = { page = it })
        }
        Page.ADD_MEASUREMENT -> {
            BackHandler { page = Page.NONE }
            MeasurementScreen(repo, profile, onDone = { page = Page.NONE })
        }
        Page.ADD_FOOD -> {
            BackHandler { page = Page.NONE }
            AddFoodScreen(food, mealOf(addMeal), foodDay, onPhoto = { m -> addMeal = m.name; page = Page.PHOTO }, onDone = { tab = Tab.FOOD; page = Page.NONE })
        }
        Page.PHOTO -> {
            BackHandler { page = Page.ADD_FOOD }
            PhotoScreen(food, mealOf(addMeal), foodDay, onOpenAiSettings = { cameFrom = Page.PHOTO; page = Page.AI }, onDone = { tab = Tab.FOOD; page = Page.NONE })
        }
        Page.REMINDERS -> {
            BackHandler { page = Page.SETTINGS }
            RemindersScreen(food, profile, onBack = { page = Page.SETTINGS })
        }
        Page.AI -> {
            val ret = when (cameFrom) { Page.PHOTO -> Page.PHOTO; Page.CHAT -> Page.NONE; else -> Page.SETTINGS }
            BackHandler { cameFrom = Page.NONE; page = ret }
            AiSettingsScreen(food, onBack = { cameFrom = Page.NONE; page = ret })
        }
        Page.BACKUP -> {
            BackHandler { page = Page.SETTINGS }
            BackupScreen(onBack = { page = Page.SETTINGS })
        }
        Page.SESSION -> SessionScreen(app, sessionId, profile, onDone = { tab = Tab.TRAIN; page = Page.NONE }, onExercise = { openExercise(it, Page.SESSION) })
        Page.EXERCISE -> {
            BackHandler { page = exerciseBack }
            ExerciseScreen(app, exerciseId, profile, onBack = { page = exerciseBack }, onOpen = { openExercise(it, exerciseBack) })
        }
        Page.LIBRARY -> {
            BackHandler { page = Page.NONE }
            LibraryScreen(profile, onBack = { page = Page.NONE }, onOpen = { openExercise(it, Page.LIBRARY) })
        }
        Page.PHOTOS -> {
            BackHandler { page = Page.NONE }
            PhotosScreen(app, profile, onBack = { page = Page.NONE }, onCompare = { compareBack = Page.PHOTOS; page = Page.COMPARE })
        }
        Page.COMPARE -> {
            BackHandler { page = compareBack }
            CompareScreen(app, profile, onBack = { page = compareBack })
        }
        Page.REPORT -> {
            BackHandler { page = Page.NONE }
            ReportScreen(
                app, profile, ReportKind.valueOf(reportKind), reportOffset, onBack = { page = Page.NONE },
                onAsk = { text -> openChat("Here is my report. What should I focus on next, and why?\n\n$text") },
            )
        }
        Page.CHAT -> {
            BackHandler { page = Page.NONE }
            ChatScreen(app, chatPrompt, onBack = { page = Page.NONE }, onPromptUsed = { chatPrompt = null })
        }
        Page.CONTEXT -> {
            BackHandler { page = Page.NONE }
            ContextScreen(app, onBack = { page = Page.NONE })
        }
        Page.NONE -> Tabs(
            app, profile, weights, measurements, tab, foodDay,
            onTab = { tab = it }, onPage = { page = it }, onFoodDay = { foodDay = it },
            onAddFood = { m -> addMeal = m.name; page = Page.ADD_FOOD },
            onSession = { id -> sessionId = id; page = Page.SESSION },
            onExercise = { openExercise(it, Page.NONE) },
            onReport = { k -> reportKind = k.name; reportOffset = 0; page = Page.REPORT },
            onCompare = { compareBack = Page.NONE; page = Page.COMPARE },
            onChat = { openChat(it) },
            onAiFromCoach = { cameFrom = Page.CHAT; page = Page.AI },
        )
    }
}

@Composable
private fun Tabs(
    app: FitApp,
    profile: Profile,
    weights: List<WeightEntry>,
    measurements: List<Measurement>,
    tab: Tab,
    foodDay: Long,
    onTab: (Tab) -> Unit,
    onPage: (Page) -> Unit,
    onFoodDay: (Long) -> Unit,
    onAddFood: (Meal) -> Unit,
    onSession: (Long) -> Unit,
    onExercise: (String) -> Unit,
    onReport: (ReportKind) -> Unit,
    onCompare: () -> Unit,
    onChat: (String?) -> Unit,
    onAiFromCoach: () -> Unit,
) {
    val repo = app.repo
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
                Tab.HOME -> HomeScreen(repo, app.foodRepo, app.db.health(), profile, weights, onSettings = openSettings, onOpen = onTab)
                Tab.FOOD -> FoodScreen(repo, app.foodRepo, profile, weights, foodDay, onFoodDay, onAddFood, onSettings = openSettings)
                Tab.TRAIN -> TrainScreen(app, profile, onSettings = openSettings, onStart = onSession, onOpenSession = onSession, onExercise = onExercise, onLibrary = { onPage(Page.LIBRARY) })
                Tab.ACTIVITY -> ActivityScreen(app, profile, repo.trendOf(weights).lastOrNull()?.trend ?: profile.startWeightKg, onSettings = openSettings)
                Tab.PROGRESS -> ProgressScreen(
                    app, repo, profile, weights, measurements, onSettings = openSettings, onAddMeasurement = { onPage(Page.ADD_MEASUREMENT) },
                    onPhotos = { onPage(Page.PHOTOS) }, onCompare = onCompare, onReport = onReport,
                )
                Tab.COACH -> CoachScreen(app, onSettings = openSettings, onChat = onChat, onContext = { onPage(Page.CONTEXT) }, onAiSettings = onAiFromCoach)
            }
        }
    }
}
