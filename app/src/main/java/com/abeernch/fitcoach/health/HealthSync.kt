package com.abeernch.fitcoach.health

import android.content.Context
import android.content.pm.PackageManager
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.abeernch.fitcoach.FitApp
import com.abeernch.fitcoach.data.DailyActivity
import com.abeernch.fitcoach.data.SleepNight
import com.abeernch.fitcoach.data.SyncState
import com.abeernch.fitcoach.data.WeightEntry
import com.abeernch.fitcoach.data.Workout
import com.abeernch.fitcoach.data.ageYears
import com.abeernch.fitcoach.data.today
import com.abeernch.fitcoach.domain.HeartZones
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import kotlin.reflect.KClass

/** What the app can and cannot do with Health Connect right now. */
data class HealthStatus(
    /** HealthConnectClient.SDK_AVAILABLE, SDK_UNAVAILABLE or SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED. */
    val sdk: Int,
    val granted: Set<String>,
    val backgroundAvailable: Boolean,
    val historyAvailable: Boolean,
) {
    val installed get() = sdk == HealthConnectClient.SDK_AVAILABLE
    val connected get() = installed && granted.any { it in Health.READ_PERMISSIONS }
    val missing get() = Health.READ_PERMISSIONS - granted
    val background get() = Health.BACKGROUND in granted
}

data class SyncResult(val ok: Boolean, val message: String, val records: Int)

/**
 * Reads the watch's data from Health Connect, where the Zepp app writes it after each watch sync.
 * Zepp has no public API for personal apps, so this is the supported route on Android.
 *
 * Each run re-reads the last few days (the watch fills days in late) plus everything since the last
 * successful run, up to 90 days, so a missed run loses nothing. Rows are keyed by day or by Health
 * Connect's record id, so reading the same data twice never makes duplicates.
 */
object Health {
    const val PROVIDER = "com.google.android.apps.healthdata"

    val READ_TYPES: List<KClass<out Record>> = listOf(
        StepsRecord::class, DistanceRecord::class, ActiveCaloriesBurnedRecord::class, TotalCaloriesBurnedRecord::class,
        HeartRateRecord::class, RestingHeartRateRecord::class, ExerciseSessionRecord::class, SleepSessionRecord::class,
        OxygenSaturationRecord::class, WeightRecord::class,
    )
    val READ_PERMISSIONS: Set<String> = READ_TYPES.map { HealthPermission.getReadPermission(it) }.toSet()
    const val BACKGROUND = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND
    const val HISTORY = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY

    private val lock = Mutex()

    fun sdk(context: Context): Int = HealthConnectClient.getSdkStatus(context)

    suspend fun status(context: Context): HealthStatus {
        val sdk = sdk(context)
        if (sdk != HealthConnectClient.SDK_AVAILABLE) return HealthStatus(sdk, emptySet(), false, false)
        val c = HealthConnectClient.getOrCreate(context)
        val granted = runCatching { c.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        val bg = runCatching { c.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE }.getOrDefault(false)
        val hist = runCatching { c.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE }.getOrDefault(false)
        return HealthStatus(sdk, granted, bg, hist)
    }

    /** The permissions to ask for: every read type, plus background and history reading where offered. */
    fun permissionsToRequest(s: HealthStatus): Set<String> =
        READ_PERMISSIONS + (if (s.backgroundAvailable) setOf(BACKGROUND) else emptySet()) + (if (s.historyAvailable) setOf(HISTORY) else emptySet())

    private fun has(granted: Set<String>, type: KClass<out Record>) = HealthPermission.getReadPermission(type) in granted

    private fun appName(context: Context, pkg: String): String = when (pkg) {
        "com.huami.watch.hmwatchmanager", "com.zepp.health", "com.huami.midong" -> "Zepp"
        context.packageName -> "FitCoach test data"
        else -> runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, PackageManager.GET_META_DATA)).toString()
        }.getOrDefault(pkg)
    }

    private suspend fun <T : Record> readAll(c: HealthConnectClient, type: KClass<T>, filter: TimeRangeFilter): List<T> {
        val out = ArrayList<T>()
        var token: String? = null
        do {
            val r = c.readRecords(ReadRecordsRequest(recordType = type, timeRangeFilter = filter, pageSize = 1000, pageToken = token))
            out += r.records
            token = r.pageToken
        } while (token != null)
        return out
    }

    /** One import run. Never runs twice at once. Writes the outcome to the sync state shown in the app. */
    suspend fun sync(context: Context): SyncResult = lock.withLock {
        val app = context.applicationContext as FitApp
        val dao = app.db.health()
        val prev = dao.sync() ?: SyncState()
        val now = System.currentTimeMillis()
        val result = try {
            runSync(app, prev)
        } catch (e: SecurityException) {
            SyncResult(false, "Health Connect refused access. Open Activity and connect again.", 0)
        } catch (e: Exception) {
            SyncResult(false, "Sync failed: ${e.message ?: e.javaClass.simpleName}", 0)
        }
        val after = dao.sync() ?: prev
        dao.saveSync(
            if (result.ok) after.copy(lastAttempt = now, lastSuccess = now, lastError = "", lastCount = result.records)
            else after.copy(lastAttempt = now, lastError = result.message)
        )
        result
    }

    private suspend fun runSync(app: FitApp, prev: SyncState): SyncResult {
        val s = status(app)
        if (!s.installed) return SyncResult(false, "Health Connect is not available on this phone.", 0)
        if (!s.connected) return SyncResult(false, "Not connected to Health Connect.", 0)
        val c = HealthConnectClient.getOrCreate(app)
        val dao = app.db.health()
        val zone = ZoneId.systemDefault()
        val end = today()
        val maxBack = if (HISTORY in s.granted) 89L else 29L
        // Normally the last 4 days plus anything since the last success. Once a day, and on the first run,
        // the whole window: Zepp can fill in older days after it is first linked, or after the watch was off.
        val full = prev.lastSuccess == 0L || System.currentTimeMillis() - prev.lastFull > 24 * 3600_000L
        val from = if (full) end - maxBack else minOf(end - 3, prev.lastDataDay - 1).coerceAtLeast(end - maxBack)
        val startLdt = LocalDate.ofEpochDay(from).atStartOfDay()
        val endLdt = LocalDate.ofEpochDay(end + 1).atStartOfDay()
        val startInstant = startLdt.atZone(zone).toInstant()
        val nowInstant = Instant.now()
        var count = 0
        var lastDataDay = prev.lastDataDay

        // 1. Daily totals, one request for the whole range. Only the metrics this app may read.
        val g = s.granted
        val metrics = buildSet<AggregateMetric<*>> {
            if (has(g, StepsRecord::class)) add(StepsRecord.COUNT_TOTAL)
            if (has(g, DistanceRecord::class)) add(DistanceRecord.DISTANCE_TOTAL)
            if (has(g, ActiveCaloriesBurnedRecord::class)) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            if (has(g, TotalCaloriesBurnedRecord::class)) add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
            if (has(g, HeartRateRecord::class)) { add(HeartRateRecord.BPM_AVG); add(HeartRateRecord.BPM_MIN); add(HeartRateRecord.BPM_MAX) }
            if (has(g, RestingHeartRateRecord::class)) add(RestingHeartRateRecord.BPM_AVG)
            if (has(g, ExerciseSessionRecord::class)) add(ExerciseSessionRecord.EXERCISE_DURATION_TOTAL)
        }
        val spo2ByDay = if (has(g, OxygenSaturationRecord::class)) {
            readAll(c, OxygenSaturationRecord::class, TimeRangeFilter.between(startInstant, nowInstant))
                .groupBy { it.time.atZone(zone).toLocalDate().toEpochDay() }
                .mapValues { (_, v) -> v.map { it.percentage.value }.average() }
        } else emptyMap()

        val days = ArrayList<DailyActivity>()
        if (metrics.isNotEmpty()) {
            val groups = c.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(metrics = metrics, timeRangeFilter = TimeRangeFilter.between(startLdt, endLdt), timeRangeSlicer = Period.ofDays(1))
            )
            for (gr in groups) {
                val r = gr.result
                val day = gr.startTime.toLocalDate().toEpochDay()
                val d = DailyActivity(
                    day = day,
                    steps = r[StepsRecord.COUNT_TOTAL],
                    distanceM = r[DistanceRecord.DISTANCE_TOTAL]?.inMeters,
                    activeKcal = r[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories,
                    totalKcal = r[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories,
                    restingHr = r[RestingHeartRateRecord.BPM_AVG]?.toInt(),
                    avgHr = r[HeartRateRecord.BPM_AVG]?.toInt(),
                    minHr = r[HeartRateRecord.BPM_MIN]?.toInt(),
                    maxHr = r[HeartRateRecord.BPM_MAX]?.toInt(),
                    exerciseMin = r[ExerciseSessionRecord.EXERCISE_DURATION_TOTAL]?.toMinutes()?.toInt(),
                    spo2 = spo2ByDay[day],
                    sources = r.dataOrigins.map { appName(app, it.packageName) }.distinct().joinToString(", "),
                    updatedAt = System.currentTimeMillis(),
                )
                val any = d.steps != null || d.activeKcal != null || d.restingHr != null || d.avgHr != null || d.spo2 != null
                if (any) { days += d; lastDataDay = maxOf(lastDataDay, day) }
            }
        }
        // Days with only SpO2 (no aggregate group) still get a row.
        spo2ByDay.keys.filter { k -> days.none { it.day == k } }.forEach { k ->
            days += DailyActivity(day = k, spo2 = spo2ByDay[k], updatedAt = System.currentTimeMillis())
        }
        dao.saveDays(days); count += days.size

        // 2. Sleep, from the evening before the first day.
        if (has(g, SleepSessionRecord::class)) {
            val sessions = readAll(c, SleepSessionRecord::class, TimeRangeFilter.between(startInstant.minusSeconds(18 * 3600), nowInstant))
            val nights = sessions.map { sleepNight(it, zone, appName(app, it.metadata.dataOrigin.packageName)) }
            dao.saveSleep(nights); count += nights.size
            nights.maxOfOrNull { it.day }?.let { lastDataDay = maxOf(lastDataDay, it) }
        }

        // 3. Workouts, with heart-rate zones. New ones, and recent ones again in case the watch added data late.
        if (has(g, ExerciseSessionRecord::class)) {
            val sessions = readAll(c, ExerciseSessionRecord::class, TimeRangeFilter.between(startInstant, nowInstant))
            val known = if (sessions.isEmpty()) emptySet() else dao.existingWorkoutIds(sessions.map { it.metadata.id }).toSet()
            val maxHr = app.db.profile().get()?.let { HeartZones.estimatedMax(it.ageYears()) } ?: 190
            val list = ArrayList<Workout>()
            for (w in sessions) {
                val day = w.endTime.atZone(zone).toLocalDate().toEpochDay()
                if (w.metadata.id in known && day < end - 2) continue
                val window = TimeRangeFilter.between(w.startTime, w.endTime)
                val agg = runCatching {
                    c.aggregate(AggregateRequest(metrics = buildSet<AggregateMetric<*>> {
                        if (has(g, ActiveCaloriesBurnedRecord::class)) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
                        if (has(g, DistanceRecord::class)) add(DistanceRecord.DISTANCE_TOTAL)
                        if (has(g, HeartRateRecord::class)) { add(HeartRateRecord.BPM_AVG); add(HeartRateRecord.BPM_MAX) }
                    }, timeRangeFilter = window))
                }.getOrNull()
                val samples = if (has(g, HeartRateRecord::class)) {
                    readAll(c, HeartRateRecord::class, window).flatMap { r -> r.samples.map { it.time.epochSecond to it.beatsPerMinute.toInt() } }
                        .filter { it.first >= w.startTime.epochSecond && it.first <= w.endTime.epochSecond }
                } else emptyList()
                val zones = if (samples.size >= 2) HeartZones.minutes(samples, maxHr) else emptyList()
                list += Workout(
                    id = w.metadata.id,
                    day = day,
                    start = w.startTime.toEpochMilli(),
                    end = w.endTime.toEpochMilli(),
                    type = w.exerciseType,
                    title = w.title?.takeIf { it.isNotBlank() } ?: ExerciseNames.name(w.exerciseType),
                    durationMin = ((w.endTime.epochSecond - w.startTime.epochSecond) / 60).toInt(),
                    activeKcal = agg?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories,
                    distanceM = agg?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters,
                    avgHr = agg?.get(HeartRateRecord.BPM_AVG)?.toInt(),
                    maxHr = agg?.get(HeartRateRecord.BPM_MAX)?.toInt(),
                    zoneMinutes = zones.joinToString("|") { "%.1f".format(java.util.Locale.US, it) },
                    source = appName(app, w.metadata.dataOrigin.packageName),
                )
            }
            dao.saveWorkouts(list); count += list.size
        }

        // 4. Weigh-ins from the watch app (if logged there), kept apart from typed weigh-ins.
        if (has(g, WeightRecord::class)) {
            val ws = readAll(c, WeightRecord::class, TimeRangeFilter.between(startInstant, nowInstant))
            app.db.weight().insertAll(ws.map {
                WeightEntry(
                    day = it.time.atZone(zone).toLocalDate().toEpochDay(), kg = it.weight.inKilograms, at = it.time.toEpochMilli(),
                    source = "health_connect", externalId = it.metadata.id, note = appName(app, it.metadata.dataOrigin.packageName),
                )
            })
            count += ws.size
        }

        val st = app.db.health().sync() ?: SyncState()
        app.db.health().saveSync(st.copy(lastDataDay = lastDataDay, lastFull = if (full) System.currentTimeMillis() else st.lastFull))
        val msg = if (count == 0) "Connected, but Health Connect has no data yet. Check that Zepp shares data with it." else "Imported or refreshed $count records."
        return SyncResult(true, msg, count)
    }

    /** Turns a sleep session into minutes asleep and per stage. Without stages, the whole session counts as asleep. */
    fun sleepNight(s: SleepSessionRecord, zone: ZoneId, source: String): SleepNight {
        var deep = 0L; var light = 0L; var rem = 0L; var awake = 0L; var asleepOther = 0L
        for (st in s.stages) {
            val sec = st.endTime.epochSecond - st.startTime.epochSecond
            when (st.stage) {
                SleepSessionRecord.STAGE_TYPE_DEEP -> deep += sec
                SleepSessionRecord.STAGE_TYPE_LIGHT -> light += sec
                SleepSessionRecord.STAGE_TYPE_REM -> rem += sec
                SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> awake += sec
                else -> asleepOther += sec
            }
        }
        val total = s.endTime.epochSecond - s.startTime.epochSecond
        val asleep = if (s.stages.isEmpty()) total else (deep + light + rem + asleepOther)
        return SleepNight(
            id = s.metadata.id,
            day = s.endTime.atZone(zone).toLocalDate().toEpochDay(),
            start = s.startTime.toEpochMilli(),
            end = s.endTime.toEpochMilli(),
            asleepMin = (asleep / 60).toInt(),
            deepMin = (deep / 60).toInt(),
            lightMin = (light / 60).toInt(),
            remMin = (rem / 60).toInt(),
            awakeMin = (awake / 60).toInt(),
            source = source,
        )
    }
}

/** Names for the exercise types a running and gym watch records. */
object ExerciseNames {
    fun name(type: Int): String = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Run"
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Treadmill run"
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Walk"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Hike"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Cycling"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Stationary bike"
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING -> "Strength training"
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Weightlifting"
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
        ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "Elliptical"
        ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> "Rowing machine"
        ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE -> "Stair machine"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL -> "Pool swim"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
        ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING -> "Stretching"
        else -> "Workout"
    }

    fun isRun(type: Int) = type == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING || type == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL
}
