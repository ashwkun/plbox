package com.plbox.app.live

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.plbox.app.app
import com.plbox.app.data.Alert
import com.plbox.app.data.AlertSources
import com.plbox.app.data.Settings
import com.plbox.app.model.AppClock
import com.plbox.app.model.Clubs
import com.plbox.app.model.Match
import com.plbox.app.ui.Format
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Posts the main club's team-news digest at its slot ([TeamNews.nextSlot]) and schedules the next one. FPL is
 * read once per run; the per-player snapshot lives in SharedPreferences `team_news`, so a digest only carries what
 * changed since the last one. Planned from [ScheduleWorker] and after every run.
 */
class TeamNewsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext.app
        val settings = app.prefs.current()
        val now = AppClock.now()
        val main = settings.main ?: return Result.success()
        if (!settings.alert(Alert.TeamNews)) return Result.success()
        val matches = runCatching { app.league.between(now.minus(Duration.ofHours(3)), now.plus(Duration.ofDays(8))) }
            .getOrElse { return Result.retry() }
            .filter { it.involves(main) }
        val fpl = runCatching { AlertSources(app.http).fpl() }.getOrElse { return Result.retry() }
        val sp = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = Format.date(now).toString()
        val prev = sp.getStringSet("snap:$main", null)?.let(::decode)
        val lines = TeamNews.lines(prev, fpl, main)
        val postedToday = sp.getString("day:$main", null) == today
        val post = lines.isNotEmpty() && !postedToday && !TeamNews.quiet(now, matches)
        if (post) {
            val next = matches.firstOrNull { !it.started && it.kickoff.isAfter(now) }
            MatchNotifier(applicationContext).apply(listOf(AlertOp.Post(TeamNews.spec(Clubs.get(main), lines, next, now))))
        }
        // The snapshot moves on only when this run's changes reached the shade (or it is the first run), so a
        // suppressed digest still carries them next time.
        if (post || prev == null) {
            val edit = sp.edit().putStringSet("snap:$main", encode(fpl.values.filter { it.clubId == main }))
            if (post) edit.putString("day:$main", today)
            edit.apply()
        }
        // Queued behind this run (REPLACE would cancel the run that is enqueuing it).
        plan(applicationContext, settings, matches, now.plusSeconds(60), ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }

    companion object {
        private const val PREFS = "team_news"
        private const val WORK = "team-news"
        private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        private fun encode(notes: List<FplNote>): Set<String> = notes.map { "${it.playerId}=${TeamNews.Seen.of(it).key()}" }.toSet()

        private fun decode(set: Set<String>): Map<String, TeamNews.Seen> = set.mapNotNull { e ->
            val id = e.substringBefore('=')
            TeamNews.Seen.parse(e.substringAfter('='))?.let { id to it }
        }.toMap()

        /** Schedules the next digest run for the main club, or cancels it when there is nothing to send. */
        fun plan(
            context: Context,
            settings: Settings,
            matches: List<Match>,
            now: Instant = AppClock.now(),
            policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE,
        ) {
            val wm = WorkManager.getInstance(context)
            val main = settings.main
            if (main == null || !settings.alert(Alert.TeamNews)) {
                wm.cancelUniqueWork(WORK)
                return
            }
            val slot = TeamNews.nextSlot(now, Format.zone(), matches.filter { it.involves(main) }) ?: return
            val delay = Duration.between(now, slot).toMillis().coerceAtLeast(0)
            val request = OneTimeWorkRequestBuilder<TeamNewsWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setConstraints(network)
                .build()
            wm.enqueueUniqueWork(WORK, policy, request)
        }
    }
}
