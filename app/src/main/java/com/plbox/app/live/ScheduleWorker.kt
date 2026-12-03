package com.plbox.app.live

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.plbox.app.app
import com.plbox.app.data.Alert
import com.plbox.app.data.Settings
import com.plbox.app.data.model.Match
import com.plbox.app.data.model.MatchState
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Looks ten days ahead and sets exact alarms for the matches you follow:
 * one to start live polling before kick-off and, optionally, a reminder.
 * Runs every few hours, at boot, and whenever you follow a club or bell a match.
 */
class ScheduleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext.app
        val settings = app.prefs.current()
        val repo = app.repository
        val today = repo.feedToday()
        val window = today.minusDays(1)..today.plusDays(10)
        val days = runCatching { repo.matchDays() }.getOrDefault(emptyList()).filter { it in window }
            .ifEmpty { (0L..3L).map(today::plusDays) }
        val matches = repo.days(days).values.flatten()
        if (matches.isEmpty()) return Result.retry()
        AlarmPlanner(applicationContext).plan(matches, settings)
        app.prefs.clearSeen(except = matches.map { it.id }.toSet())
        Muted.retain(applicationContext, matches.filter { it.isLive }.map { it.id }.toSet())
        return Result.success()
    }

    companion object {
        private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun enqueue(context: Context) {
            val periodic = PeriodicWorkRequestBuilder<ScheduleWorker>(6, TimeUnit.HOURS).setConstraints(network).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("schedule", ExistingPeriodicWorkPolicy.KEEP, periodic)
            runNow(context)
        }

        fun runNow(context: Context) {
            val once = OneTimeWorkRequestBuilder<ScheduleWorker>().setConstraints(network).build()
            WorkManager.getInstance(context).enqueueUniqueWork("schedule-now", ExistingWorkPolicy.REPLACE, once)
        }
    }
}

/** Turns a list of matches into exact alarms, cancelling ones no longer wanted. */
class AlarmPlanner(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val sp = context.getSharedPreferences("alarms", Context.MODE_PRIVATE)

    fun plan(matches: List<Match>, settings: Settings) {
        val now = Instant.now()
        val wanted = mutableMapOf<String, Pair<Instant, Match>>()
        for (m in matches) {
            if (!settings.watches(m.id, m.home.club.id, m.away.club.id)) continue
            when {
                m.isLive -> wanted["${AlarmReceiver.ACTION_START}|${m.id}"] = now.plusSeconds(2) to m
                m.state == MatchState.Scheduled && m.kickoff.isAfter(now.minus(Duration.ofHours(1))) -> {
                    val lead = if (settings.alert(Alert.Lineups)) LiveMatchService.LEAD else Duration.ofMinutes(5)
                    val start = m.kickoff.minus(lead).let { if (it.isBefore(now)) now.plusSeconds(2) else it }
                    wanted["${AlarmReceiver.ACTION_START}|${m.id}"] = start to m
                    val remind = m.kickoff.minus(Duration.ofMinutes(15))
                    if (settings.alert(Alert.Reminder) && remind.isAfter(now)) {
                        wanted["${AlarmReceiver.ACTION_REMINDER}|${m.id}"] = remind to m
                    }
                }
            }
        }
        val previous = sp.getStringSet("keys", emptySet()).orEmpty()
        for (key in previous - wanted.keys) {
            val (action, id) = key.split("|", limit = 2)
            alarms.cancel(pending(action, id, null))
        }
        for ((key, value) in wanted) {
            val (action, id) = key.split("|", limit = 2)
            val (at, match) = value
            set(at, pending(action, id, match))
        }
        sp.edit().putStringSet("keys", wanted.keys).apply()
    }

    private fun pending(action: String, id: String, match: Match?): PendingIntent {
        val intent = AlarmReceiver.intent(context, action, id)
        if (match != null) {
            intent.putExtra(AlarmReceiver.EXTRA_ID, id)
                .putExtra(AlarmReceiver.EXTRA_TITLE, "${match.home.club.name} v ${match.away.club.name}")
                .putExtra(AlarmReceiver.EXTRA_KICKOFF, match.kickoff.toEpochMilli())
        }
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun set(at: Instant, pi: PendingIntent) {
        val ms = at.toEpochMilli()
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        }
    }
}
