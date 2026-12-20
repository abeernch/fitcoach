package com.abeernch.fitcoach.health

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.abeernch.fitcoach.FitApp
import com.abeernch.fitcoach.R
import com.abeernch.fitcoach.reminders.Reminders
import java.util.concurrent.TimeUnit

/**
 * Hourly background import. Android decides the exact time (it batches work to save battery), and the
 * phone must allow Health Connect reads in the background. Without that permission the app still
 * imports every time it is opened, and this worker reminds the person when data stops arriving.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FitApp
        val st = Health.status(app)
        if (st.connected && st.background) Health.sync(app)
        warnIfStale(app, st)
        return Result.success()
    }

    companion object {
        private const val NAME = "health_sync"
        private const val STALE_MS = 36 * 3600_000L
        private const val NOTIF_ID = 7_001

        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        /** At most once a day: tells the person when watch data has stopped arriving, and why if known. */
        private suspend fun warnIfStale(app: FitApp, st: HealthStatus) {
            val profile = app.db.profile().get() ?: return
            if (!profile.onboarded) return
            val sync = app.db.health().sync() ?: return // never connected: nothing to warn about
            if (sync.lastSuccess == 0L && !st.connected) return
            val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            if (now - prefs.getLong("stale_warned", 0) < 24 * 3600_000L) return
            val text = when {
                !st.installed -> null
                !st.connected -> "FitCoach lost access to Health Connect. Open Activity and connect again."
                now - sync.lastSuccess > STALE_MS && !st.background -> "No watch data for over a day. Open FitCoach to import, or allow background reading."
                now - sync.lastSuccess > STALE_MS -> "No watch data for over a day. Check that the watch synced with Zepp."
                else -> null
            } ?: return
            if (!Reminders.canNotify(app)) return
            Reminders.ensureChannel(app)
            val b = NotificationCompat.Builder(app, Reminders.CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_fitcoach)
                .setContentTitle("Watch sync")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(Reminders.openIntent(app, "activity", null, NOTIF_ID))
                .setAutoCancel(true)
            try { NotificationManagerCompat.from(app).notify(NOTIF_ID, b.build()) } catch (_: SecurityException) { }
            prefs.edit().putLong("stale_warned", now).apply()
        }
    }
}
