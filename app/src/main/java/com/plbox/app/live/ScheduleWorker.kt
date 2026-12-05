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
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Looks ten days ahead and sets exact alarms that start live polling before each watched kick-off (the
 * pre-match reminder is gone: the line-ups alert and the Live Update replace it, content.md 6.1). Also diffs the
 * season schedule for fixture changes and checks the monthly awards (6.3). Runs every few hours, at boot, and
 * whenever you follow a club or bell a match.
 */
class ScheduleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext.app
        val settings = app.prefs.current()
        val now = com.plbox.app.model.AppClock.now()
        val matches = runCatching { app.league.between(now.minus(Duration.ofHours(3)), now.plus(Duration.ofDays(10))) }
            .getOrElse { return Result.retry() }
        if (matches.isEmpty()) return Result.success()
        AlarmPlanner(applicationContext).plan(matches, settings)
        app.prefs.clearSeen(except = matches.map { it.id }.toSet())
        Muted.retain(applicationContext, matches.filter { it.isLive }.map { it.id }.toSet())
        AlertStore(applicationContext).retain(
            matches.filter { Duration.between(it.kickoff, now) < Duration.ofHours(12) }.map { it.id }.toSet(),
        )
        runCatching { FixtureWatch(applicationContext).check(settings, now) }
        runCatching { TeamNewsWorker.plan(applicationContext, settings, matches, now) }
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
        val now = com.plbox.app.model.AppClock.now()
        val wanted = mutableMapOf<String, Pair<Instant, Match>>()
        for (m in matches) {
            if (!settings.followsEither(m) && m.id !in settings.belled) continue
            when {
                m.isLive -> wanted["${AlarmReceiver.ACTION_START}|${m.id}"] = now.plusSeconds(2) to m
                m.state == MatchState.Scheduled && m.kickoff.isAfter(now.minus(Duration.ofHours(1))) -> {
                    // Line-ups land about 65 min before kick-off; the Live Update's Pre phase starts at 15.
                    val lead = if (settings.alert(Alert.Lineups)) LiveMatchService.LEAD else Duration.ofMinutes(20)
                    val start = m.kickoff.minus(lead).let { if (it.isBefore(now)) now.plusSeconds(2) else it }
                    wanted["${AlarmReceiver.ACTION_START}|${m.id}"] = start to m
                    // Backstop: a second start a minute after kick-off, in case the first
                    // alarm was dropped or the watcher was killed before the match. If the watcher is already
                    // running it costs nothing: the service just carries on.
                    if (m.kickoff.isAfter(now)) wanted["${AlarmReceiver.ACTION_START}|${m.id}-ko"] = m.kickoff.plusSeconds(60) to m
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

    @Suppress("UNUSED_PARAMETER")
    private fun pending(action: String, id: String, match: Match?): PendingIntent {
        val intent = AlarmReceiver.intent(context, action, id)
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


/**
 * The watcher's dead man's switch: while a match is on, every poll pushes one exact alarm
 * [AFTER] into the future, so it never fires while the watcher is alive. If the phone kills the watcher (HyperOS
 * does), the alarm fires and starts it again. Cancelled when the watcher stops at the end of the match.
 */
object Watchdog {
    val AFTER: Duration = Duration.ofMinutes(4)

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 0, AlarmReceiver.intent(context, AlarmReceiver.ACTION_START, "watchdog"),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun arm(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val at = System.currentTimeMillis() + AFTER.toMillis()
        runCatching {
            if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context))
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context))
        }
    }

    fun cancel(context: Context) {
        runCatching { context.getSystemService(AlarmManager::class.java).cancel(pending(context)) }
    }
}
