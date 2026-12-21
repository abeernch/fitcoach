package com.abeernch.fitcoach.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.abeernch.fitcoach.FitApp
import com.abeernch.fitcoach.MainActivity
import com.abeernch.fitcoach.R
import com.abeernch.fitcoach.data.FoodRepo
import com.abeernch.fitcoach.data.Meal
import com.abeernch.fitcoach.data.Reminder
import com.abeernch.fitcoach.data.today
import com.abeernch.fitcoach.data.totals
import com.abeernch.fitcoach.domain.Units
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Time-of-day reminders. Each enabled reminder has one alarm set for its next time. When it fires, the
 * receiver checks whether the thing was already done (meal logged, weight logged) and only then notifies.
 * Alarms are inexact (they can arrive a few minutes late) so no special alarm permission is needed.
 */
object Reminders {
    const val CHANNEL = "reminders"
    const val ACTION_FIRE = "com.abeernch.fitcoach.REMINDER"
    const val ACTION_SNOOZE = "com.abeernch.fitcoach.SNOOZE"
    const val ACTION_WATER = "com.abeernch.fitcoach.ADD_WATER"
    const val EXTRA_KEY = "key"
    const val EXTRA_FOLLOW_UP = "follow_up"

    fun canNotify(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Meal, water, weigh-in and evening review reminders"
            })
        }
    }

    /** Sets (or clears) every reminder's next alarm. Safe to call any time. */
    suspend fun scheduleAll(context: Context) {
        val app = context.applicationContext as FitApp
        val profile = app.db.profile().get() ?: return
        if (!profile.onboarded) return
        app.foodRepo.ensureReminders(profile).forEach { schedule(context, it) }
    }

    fun schedule(context: Context, r: Reminder) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pending(context, r.key, followUp = false, code = requestCode(r.key, 0))
        am.cancel(pi)
        if (!r.enabled) return
        val at = nextTime(r, LocalDateTime.now()) ?: return
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
    }

    /** One extra alarm a set number of minutes from now (follow-up or snooze). */
    fun scheduleIn(context: Context, key: String, minutes: Int, followUp: Boolean) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pending(context, key, followUp = followUp, code = requestCode(key, 1))
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + minutes * 60_000L, pi)
    }

    private fun requestCode(key: String, slot: Int) = key.hashCode() * 4 + slot

    private fun pending(context: Context, key: String, followUp: Boolean, code: Int): PendingIntent {
        val i = Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_KEY, key).putExtra(EXTRA_FOLLOW_UP, followUp)
        return PendingIntent.getBroadcast(context, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /**
     * The next time a reminder is due after [now]. Water repeats every intervalMin from minute to endMinute.
     * Days not in the reminder's day mask are skipped. Public for unit tests.
     */
    fun nextTime(r: Reminder, now: LocalDateTime): LocalDateTime? {
        val times = if (r.intervalMin > 0 && r.endMinute > r.minute) (r.minute..r.endMinute step r.intervalMin).toList() else listOf(r.minute)
        for (d in 0..7) {
            val date = now.toLocalDate().plusDays(d.toLong())
            if (r.days and (1 shl (date.dayOfWeek.value - 1)) == 0) continue
            for (m in times) {
                val t = date.atStartOfDay().plusMinutes(m.toLong())
                if (t.isAfter(now)) return t
            }
        }
        return null
    }

    /** Opens the app on the right screen when a notification is tapped. */
    fun openIntent(context: Context, open: String, meal: String? = null, code: Int): PendingIntent {
        val i = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("open", open)
        if (meal != null) i.putExtra("meal", meal)
        return PendingIntent.getActivity(context, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Works out whether to notify and with what text. Called by the receiver and by the test hook. */
    suspend fun fire(context: Context, key: String, followUp: Boolean) {
        val app = context.applicationContext as FitApp
        val repo = app.foodRepo
        val r = repo.reminder(key) ?: return
        val day = today()
        val target = app.db.target().current()
        val logs = repo.dayLogsNow(day)
        val t = logs.totals()
        val notifId = requestCode(key, 2)
        val meal = runCatching { Meal.valueOf(key) }.getOrNull()

        when {
            meal != null -> {
                if (repo.mealLogged(day, meal)) return
                val left = target?.let { " ${Units.thousands((it.calories - t.kcal).roundToInt().coerceAtLeast(0))} kcal and ${(it.proteinG - t.protein).roundToInt().coerceAtLeast(0)} g protein left today." } ?: ""
                notify(
                    context, notifId,
                    if (followUp) "${meal.label} still not logged" else "${meal.label} time",
                    "Log what you ate.$left",
                    openIntent(context, "food", meal.name, notifId), key,
                )
                if (!followUp && r.followUpMin > 0) scheduleIn(context, key, r.followUpMin, followUp = true)
            }
            key == FoodRepo.KEY_WATER -> {
                val goal = target?.waterMl ?: 3000
                val drunk = repo.waterNow(day)
                val now = LocalDateTime.now()
                val span = (r.endMinute - r.minute).coerceAtLeast(1)
                val elapsed = (now.hour * 60 + now.minute - r.minute).coerceIn(0, span)
                val expected = goal * elapsed / span
                if (drunk >= expected && drunk > 0) return
                notify(
                    context, notifId, "Water",
                    "${Units.round1(drunk / 1000.0)} of ${Units.round1(goal / 1000.0)} L so far today.",
                    openIntent(context, "food", null, notifId), key, water = true,
                )
            }
            key == FoodRepo.KEY_WEIGH_IN -> {
                if (app.db.weight().countDay(day) > 0) return
                notify(context, notifId, "Morning weigh-in", "Before eating, after the toilet. Takes ten seconds.", openIntent(context, "weight", null, notifId), key)
                if (!followUp && r.followUpMin > 0) scheduleIn(context, key, r.followUpMin, followUp = true)
            }
            key == FoodRepo.KEY_EVENING -> {
                val snap = com.abeernch.fitcoach.coach.Snapshots.take(app) ?: return
                val lines = com.abeernch.fitcoach.coach.Briefing.evening(snap)
                notify(context, notifId, "Evening review", lines.joinToString("\n"), openIntent(context, "coach", null, notifId), key)
            }
            key == FoodRepo.KEY_MORNING -> {
                val snap = com.abeernch.fitcoach.coach.Snapshots.take(app) ?: return
                val lines = com.abeernch.fitcoach.coach.Briefing.morning(snap)
                notify(context, notifId, "Morning briefing", lines.joinToString("\n"), openIntent(context, "coach", null, notifId), key)
            }
            key == FoodRepo.KEY_WEEKLY -> {
                val p = app.db.profile().get() ?: return
                val r = com.abeernch.fitcoach.coach.ReportBuilder.build(app.db, p, com.abeernch.fitcoach.domain.ReportKind.WEEK, -1)
                val text = (r.highlights.take(2) + r.focus.take(2)).joinToString("\n").ifEmpty { "Not much was logged last week. Open the report to see what is there." }
                notify(context, notifId, "Weekly report: ${r.period.label}", text, openIntent(context, "report", "-1", notifId), key)
            }
        }
    }

    private fun notify(context: Context, id: Int, title: String, text: String, tap: PendingIntent, key: String, water: Boolean = false) {
        if (!canNotify(context)) return
        ensureChannel(context)
        val snooze = PendingIntent.getBroadcast(
            context, requestCode(key, 3),
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_SNOOZE).putExtra(EXTRA_KEY, key),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_fitcoach)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .addAction(0, "Snooze", snooze)
        if (water) {
            val add = PendingIntent.getBroadcast(
                context, requestCode(key, 4),
                Intent(context, ReminderReceiver::class.java).setAction(ACTION_WATER).putExtra(EXTRA_KEY, key),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            b.addAction(0, "+250 ml", add)
        }
        try {
            NotificationManagerCompat.from(context).notify(id, b.build())
        } catch (_: SecurityException) {
            // Permission was taken away between the check and the call: nothing to show.
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as FitApp
                val key = intent.getStringExtra(Reminders.EXTRA_KEY)
                when (intent.action) {
                    Reminders.ACTION_FIRE -> if (key != null) {
                        val followUp = intent.getBooleanExtra(Reminders.EXTRA_FOLLOW_UP, false)
                        Reminders.fire(context, key, followUp)
                        // The daily alarm is used up: set the next one.
                        if (!followUp) app.foodRepo.reminder(key)?.let { Reminders.schedule(context, it) }
                    }
                    Reminders.ACTION_SNOOZE -> if (key != null) {
                        NotificationManagerCompat.from(context).cancel(key.hashCode() * 4 + 2)
                        val minutes = app.foodRepo.reminder(key)?.snoozeMin ?: 15
                        Reminders.scheduleIn(context, key, minutes, followUp = true)
                    }
                    Reminders.ACTION_WATER -> {
                        app.foodRepo.addWater(250, today())
                        NotificationManagerCompat.from(context).cancel(FoodRepo.KEY_WATER.hashCode() * 4 + 2)
                    }
                    Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
                    "android.intent.action.MY_PACKAGE_REPLACED" -> Reminders.scheduleAll(context)
                }
            } finally {
                pending.finish()
            }
        }
    }
}

/** Day of the week index (Monday = 0), for tests and display. */
fun LocalDate.dayIndex() = dayOfWeek.value - 1
