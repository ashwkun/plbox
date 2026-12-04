package com.plbox.app.ui.alerts

import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.momentumInfo
import com.plbox.app.data.nextFixture
import com.plbox.app.model.AppClock
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchPeriod
import com.plbox.app.ui.Feed
import com.plbox.app.ui.FeedViewModel
import java.time.Duration

/** What Alerts shows beyond the settings: the main club's match for the Live Update preview, and belled matches. */
data class AlertsData(
    /** The main club's live match, else NEXT(main) (design.md 3.10: a real fixture, never an invented score). */
    val preview: Match?,
    /** EVENTS for [preview] once it has started (goal points and the latest scorer). */
    val previewEvents: List<MatchEvent>,
    /** MOMENTUM periods once it has started (the first half's real length, the restart time at half-time). */
    val previewPeriods: List<MatchPeriod>,
    /** The matches that were belled when the screen opened, by kick-off; the screen filters by the live bell set. */
    val belled: List<Match>,
)

/**
 * Keyed by the main club (see [AlertsScreen]): picking another main club reloads the preview. [belled] is the bell
 * set at open; un-belling here only filters the list, so nothing reloads.
 */
class AlertsViewModel(private val app: PlboxApp, private val main: String?, private val belled: Set<String>) : FeedViewModel() {
    val data = Feed(
        viewModelScope,
        every = { d: AlertsData -> if (d.preview?.isLive == true || d.belled.any { it.isLive }) LIVE_POLL else null },
    ) { force ->
        val league = app.league
        val schedule = runCatching { league.schedule() }.getOrDefault(emptyList())
        val now = AppClock.now()
        // The coming fortnight with each matchweek's fresh copy, so a match on now reads live.
        val window = runCatching { league.between(now.minus(Duration.ofHours(3)), now.plus(Duration.ofDays(14)), force) }
            .getOrDefault(emptyList())
        val live = main?.let { c -> window.firstOrNull { it.involves(c) && it.isLive } }
            ?.let { m -> league.match(m.id, force = true) ?: m }
        val preview = live ?: main?.let { c ->
            // NEXT(main): the season list's copy (it carries the matchweek), else the club's next-fixture endpoint.
            window.firstOrNull { it.involves(c) && !it.started && it.state != com.plbox.app.model.MatchState.Postponed }
                ?: runCatching { league.nextFixture(c, force) }.getOrNull()?.let { n -> schedule.firstOrNull { it.id == n.id } ?: n }
                ?: if (schedule.isEmpty()) error("Couldn't load the fixtures") else null
        }
        val started = preview != null && preview.started
        val events = if (started) runCatching { league.events(preview!!) }.getOrDefault(emptyList()) else emptyList()
        val periods = if (started) runCatching { league.momentumInfo(preview!!.id, force).periods }.getOrDefault(emptyList()) else emptyList()
        val fresh = window.associateBy { it.id }
        val bells = schedule.filter { it.id in belled }
            .map { m -> fresh[m.id] ?: m }
            .map { m -> if (m.isLive) league.match(m.id, force = true) ?: m else m }
            .sortedBy { it.kickoff }
        AlertsData(preview, events, periods, bells)
    }
    override val feeds = listOf(data)

    private companion object {
        val LIVE_POLL: Duration = Duration.ofSeconds(30)
    }
}
