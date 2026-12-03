package com.plbox.app.live

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.plbox.app.app
import com.plbox.app.data.Alert
import com.plbox.app.data.Settings
import com.plbox.app.data.model.EventKind
import com.plbox.app.data.model.Match
import com.plbox.app.data.model.MatchState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/**
 * Runs while a match you care about is close or in play. Polls ESPN's
 * scoreboard, turns new events into alerts, and keeps the pinned live score
 * up to date. Started by an exact alarm shortly before kick-off and stops
 * itself once every watched match has finished.
 */
class LiveMatchService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null
    private lateinit var notifier: MatchNotifier

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        notifier = MatchNotifier(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val started = runCatching {
            ServiceCompat.startForeground(
                this,
                MatchNotifier.LIVE_ID,
                notifier.starting(),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
            )
        }.isSuccess
        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (loop?.isActive != true) {
            loop = scope.launch { runLoop() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun runLoop() {
        var tick = 0
        while (scope.isActive) {
            val wait = runCatching { step(tick++) }.getOrElse { RETRY }
            if (wait == null) break
            delay(wait.toMillis())
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** One poll. Returns how long to wait before the next, or null to stop. */
    private suspend fun step(tick: Int): Duration? {
        val app = applicationContext.app
        val settings = app.prefs.current()
        val now = Instant.now()
        val repo = app.repository
        val today = repo.feedToday()
        val matches = repo.day(today, force = true)

        val watched = matches.filter {
            settings.watches(it.id, it.home.club.id, it.away.club.id) &&
                it.state != MatchState.Postponed &&
                it.kickoff.isAfter(now.minus(Duration.ofHours(4))) &&
                it.kickoff.isBefore(now.plus(LEAD))
        }
        val muted = Muted.get(this)
        for (match in watched) process(match, settings, tick, now, match.id in muted)

        val active = watched.filter { it.isLive || it.state == MatchState.Scheduled }
        if (active.isEmpty()) {
            notifier.cancelLive()
            return null
        }
        val focus = settings.followed
        val primary = active.sortedWith(
            compareByDescending<Match> { it.isLive }
                .thenByDescending { it.home.club.id in focus || it.away.club.id in focus }
                .thenBy { it.kickoff },
        ).first()
        val others = active.filter { it.id != primary.id && it.isLive }
        notifier.postLive(notifier.live(primary, others, settings.liveUpdates, primary.id in muted))

        val soon = active.any { it.state == MatchState.Scheduled && it.kickoff.isBefore(now.plus(Duration.ofMinutes(10))) }
        return when {
            active.any { it.isLive } || soon -> Duration.ofSeconds(30)
            else -> Duration.ofMinutes(2)
        }
    }

    private suspend fun process(match: Match, settings: Settings, tick: Int, now: Instant, muted: Boolean) {
        val prefs = applicationContext.app.prefs
        val seen = prefs.seen(match.id)
        val fresh = mutableListOf<String>()
        val loud = !muted

        // First sight of a match that's already under way: catch up quietly.
        if (seen.isEmpty() && match.state != MatchState.Scheduled) {
            fresh += "attached"
            fresh += "ko"
            if (match.state == MatchState.HalfTime || match.state == MatchState.FullTime || match.minute > 46) fresh += "ht"
            if (match.state == MatchState.FullTime) fresh += "ft"
            fresh += match.events.map { it.key }
            prefs.markSeen(match.id, fresh)
            return
        }
        if (seen.isEmpty()) fresh += "attached"

        // Line-ups land roughly an hour before kick-off; check every few polls.
        if (match.state == MatchState.Scheduled && settings.alert(Alert.Lineups) && "xi" !in seen && tick % 2 == 0 &&
            now.isAfter(match.kickoff.minus(Duration.ofMinutes(80)))
        ) {
            val detail = runCatching { applicationContext.app.repository.detail(match.id, force = true) }.getOrNull()
            val side = listOf(match.home, match.away).firstOrNull { it.club.id in settings.followed } ?: match.home
            val lineup = if (side === match.home) detail?.homeLineup else detail?.awayLineup
            if (lineup != null && lineup.starters.size >= 11) {
                if (loud) notifier.lineups(match, lineup, side.club)
                fresh += "xi"
            }
        }

        if (match.state != MatchState.Scheduled && "ko" !in seen) {
            if (loud && settings.alert(Alert.Kickoff)) notifier.kickoff(match)
            fresh += "ko"
        }
        for (event in match.events) {
            if (event.key in seen) continue
            when {
                event.isGoal -> if (loud && settings.alert(Alert.Goals)) notifier.goal(match, event)
                event.kind == EventKind.RedCard -> if (loud && settings.alert(Alert.Cards)) notifier.redCard(match, event)
            }
            fresh += event.key
        }
        if (match.state == MatchState.HalfTime && "ht" !in seen) {
            if (loud && settings.alert(Alert.Results)) notifier.halfTime(match)
            fresh += "ht"
        } else if (match.state == MatchState.Live && match.minute > 46 && "ht" !in seen) {
            fresh += "ht"
        }
        if (match.state == MatchState.FullTime && "ft" !in seen) {
            if (settings.alert(Alert.Results)) notifier.fullTime(match, settings.followed)
            fresh += "ft"
        }
        if (fresh.isNotEmpty()) prefs.markSeen(match.id, fresh)
    }

    companion object {
        /** How far ahead of kick-off a match counts as "on". */
        val LEAD: Duration = Duration.ofMinutes(80)
        private val RETRY: Duration = Duration.ofSeconds(45)

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, LiveMatchService::class.java)) }
        }
    }
}
