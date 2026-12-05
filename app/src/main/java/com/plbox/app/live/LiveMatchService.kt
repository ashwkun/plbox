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
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.ui.Format
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration

/**
 * Runs while a match you care about is close or in play. Polls the Premier League API, hands each watched match
 * to [AlertRunner] (which alerts per content.md 6.3) and keeps up to two Live Updates pinned (6.4). Started by an
 * exact alarm before kick-off; stops itself once every watched match has finished, leaving any after-FT work
 * (silent table rewrites, highlights) to [FollowUpWorker].
 */
class LiveMatchService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null
    private lateinit var notifier: MatchNotifier
    private lateinit var runner: AlertRunner
    private val wake = Channel<Unit>(Channel.CONFLATED)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        notifier = MatchNotifier(this)
        runner = AlertRunner(this, notifier)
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
        } else if (intent?.getBooleanExtra(EXTRA_POKE, false) == true) {
            wake.trySend(Unit)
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
            // A notification action (mute, unpin) wakes the loop early.
            withTimeoutOrNull(wait.toMillis()) { wake.receive() }
        }
        // The match is over: no watchdog, and plan the next matches now rather than at the next 6-hour run.
        Watchdog.cancel(this)
        runCatching { ScheduleWorker.runNow(this) }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** One poll. Returns how long to wait before the next, or null to stop. */
    private suspend fun step(tick: Int): Duration? {
        val app = applicationContext.app
        val settings = app.prefs.current()
        val now = com.plbox.app.model.AppClock.now()
        val zone = Format.zone()
        val matches = app.league.between(now.minus(Duration.ofHours(4)), now.plus(LEAD), force = true)

        // Followed clubs' matches (muted ones too: Live score and the silent FT still apply) and belled matches.
        val watched = matches.filter { (settings.followsEither(it) || it.id in settings.belled) }
        val polled = watched.mapNotNull { m -> runCatching { runner.poll(m, settings, now, tick, zone) }.getOrNull() }

        val active = watched.filter { it.isLive || (it.state == MatchState.Scheduled && it.kickoff.isBefore(now.plus(LEAD))) }
        if (active.isEmpty()) {
            notifier.cancelLive()
            if (polled.any { it.match.isFinished }) FollowUpWorker.schedule(this)
            return null
        }
        // Alive and needed: push the watchdog forward (it only ever fires if this service has been killed).
        Watchdog.arm(this)
        pin(polled, settings.liveUpdates, zone, active)
        if (polled.any { it.match.isFinished }) FollowUpWorker.schedule(this)

        val soon = active.any { it.state == MatchState.Scheduled && it.kickoff.isBefore(now.plus(Duration.ofMinutes(10))) }
        return when {
            active.any { it.isLive } || soon -> Duration.ofSeconds(30)
            else -> Duration.ofMinutes(2)
        }
    }

    /**
     * At most two Live Updates (content.md 6.4): the main club's match first, then another followed club's, then
     * belled (earliest kick-off). Further live matches go into a subText. A swiped-away one stays away until the next
     * kick-off, goal, red card or half-time ([MatchAlertState.liveHidden]); an unpinned one until the match is opened.
     */
    private suspend fun pin(polled: List<AlertRunner.Polled>, enabled: Boolean, zone: java.time.ZoneId, active: List<Match>) {
        val candidates = polled.filter { enabled && !it.state.liveHidden && LiveUpdates.phase(it.match, it.snap.now) != null }
            .sortedWith(
                compareByDescending<AlertRunner.Polled> { it.scope.main != null && it.match.involves(it.scope.main) }
                    .thenByDescending { AlertEngine.focusClub(it.match, it.scope) != null }
                    .thenBy { it.match.kickoff },
            )
        val pinned = candidates.take(MatchNotifier.LIVE_SLOTS)
        val pinnedIds = pinned.map { it.match.id }.toSet()
        val others = polled.map { it.match }.filter { it.isLive && it.id !in pinnedIds }
        pinned.forEachIndexed { slot, p ->
            val model = LiveUpdates.build(p.snap, p.state, AlertEngine.focusClub(p.match, p.scope), others, p.scope.muted, zone)
            if (model != null) {
                runner.store.update(p.match.id) { it.copy(progress = maxOf(it.progress, model.progress)) }
                notifier.postLive(slot, notifier.live(model, promote = true))
            } else {
                notifier.cancelLive(slot)
            }
        }
        for (slot in pinned.size until MatchNotifier.LIVE_SLOTS) notifier.cancelLive(slot)
        // The service must keep a foreground notification: name the match being watched when nothing is pinned.
        if (pinned.isEmpty()) {
            val m = active.sortedBy { it.kickoff }.first()
            notifier.postLive(0, notifier.watching(AlertCopy.fixture(m), m.id))
        }
    }

    companion object {
        /** How far ahead of kick-off a match counts as "on". */
        val LEAD: Duration = Duration.ofMinutes(80)
        private val RETRY: Duration = Duration.ofSeconds(45)
        private const val EXTRA_POKE = "poke"

        fun start(context: Context, poke: Boolean = false) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, LiveMatchService::class.java).putExtra(EXTRA_POKE, poke))
            }
        }
    }
}
