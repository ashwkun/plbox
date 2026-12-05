package com.plbox.app.live

import android.content.Context
import com.plbox.app.app
import com.plbox.app.data.AlertSources
import com.plbox.app.data.Fpl
import com.plbox.app.data.League
import com.plbox.app.data.Settings
import com.plbox.app.data.clubForm
import com.plbox.app.data.momentumInfo
import com.plbox.app.data.nextFixture
import com.plbox.app.data.squad
import com.plbox.app.model.Lineup
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.ui.Format
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * One poll of one watched match, end to end: fetch what the engine needs ([snapshot]), run [AlertEngine], apply
 * its operations through [MatchNotifier] and store the new [MatchAlertState]. Shared by [LiveMatchService]
 * (every 30 s while a match is on) and [FollowUpWorker] (after full time: silent table rewrites, highlights).
 */
class AlertRunner(private val context: Context, private val notifier: MatchNotifier = MatchNotifier(context)) {
    private val app = context.app
    private val league: League get() = app.league
    private val sources by lazy { AlertSources(app.http) }
    val store = AlertStore(context)
    private val firstXi by lazy { com.plbox.app.data.matchcentre.FirstXiStore(context) }

    class Polled(val match: Match, val snap: MatchSnapshot, val state: MatchAlertState, val scope: AlertScope)

    fun scope(m: Match, settings: Settings): AlertScope = AlertScope(
        followed = settings.followed,
        main = settings.main,
        belled = m.id in settings.belled,
        muted = m.id in settings.muted || m.id in Muted.get(context),
        rows = settings.alerts,
        visible = VisibleMatch.shows(m.id),
    )

    /** Runs one poll for [m]; null when the poll couldn't be read well enough to judge (try again next poll). */
    suspend fun poll(m: Match, settings: Settings, now: Instant, tick: Int, zone: ZoneId = Format.zone()): Polled? {
        val prev = store.get(m.id)
        val snap = snapshot(m, settings, now, tick, prev) ?: return null
        val scope = scope(m, settings)
        val result = AlertEngine.step(prev, snap, scope, zone)
        notifier.apply(result.ops)
        // Swipes, Unpin and opening the match write liveHiddenUntil from other places while this poll runs: keep
        // the stored value rather than the one read before the poll.
        val state = result.state.copy(liveHiddenUntil = store.get(m.id).liveHiddenUntil)
        store.put(m.id, state)
        return Polled(m, snap, state, scope)
    }

    /** Everything one poll knows about [m]. Null when EVENTS failed for a started match. */
    suspend fun snapshot(m: Match, settings: Settings, now: Instant, tick: Int, prev: MatchAlertState): MatchSnapshot? {
        val started = m.started
        val events = if (started) runCatching { league.events(m) }.getOrNull() ?: return null else null
        val soon = Duration.between(now, m.kickoff) < Duration.ofMinutes(80)
        val lineups = if (soon || started) runCatching { league.lineups(m, force = !started && tick % 2 == 0) }.getOrNull() else null
        // The shape each side starts in, for the Line-ups pitch once MATCH follows a change of shape (StartingXi).
        lineups?.let { (h, a) -> runCatching { firstXi.note(m, h); firstXi.note(m, a) } }
        val followedSides = listOf(m.home.club.id, m.away.club.id).filter { it in settings.followed }
        val lastXi = if (lineups != null && !started) listOf(m.home.club.id, m.away.club.id)
            .associateWith { runCatching { lastXi(it, m) }.getOrNull() } else emptyMap()
        val live = m.state == MatchState.Live || m.state == MatchState.HalfTime
        val calls = if (live) runCatching { sources.calls(m.id) }.getOrNull() else null
        val notes = if (started && (live || !prev.has("ft") || prev.ftCopy == null)) runCatching { sources.notes(m.id) }.getOrNull() else null
        val periods = if (started) runCatching { league.momentumInfo(m.id).periods }.getOrDefault(emptyList()) else emptyList()
        val needDetail = (m.state == MatchState.HalfTime && !prev.has("ht")) || (m.state == MatchState.Live && !prev.has("ko"))
        val detail = if (needDetail) runCatching { league.detail(m.id, force = true) }.getOrNull() else null
        val table = runCatching { table(m, now) }.getOrNull()
        val next = followedSides.associateWith { c -> runCatching { league.nextFixture(c) }.getOrNull() }
            .filterValues { it != null && it.id != m.id }.mapValues { it.value!! }
        val season = runCatching { league.schedule() }.getOrDefault(emptyList())
        val number = listOf(m.home.club.id, m.away.club.id).associateWith { c ->
            season.count { it.involves(c) && !it.kickoff.isAfter(m.kickoff) }
        }
        val fpl = if (prev.preYellows.isEmpty() && lineups != null && !started) runCatching { fpl(now) }.getOrNull() else null
        // "Not in squad" reads the same inputs as the Line-ups section: FPL_BOOT (cached by Fpl) and the PL squads.
        val boot = if (lineups != null && !started && followedSides.isNotEmpty()) runCatching { Fpl.get(app.http).boot() }.getOrNull() else null
        val squads = if (boot != null) followedSides.associateWith { c ->
            runCatching { league.squad(c).associate { it.ref.id to it.ref } }.getOrDefault(emptyMap())
        } else emptyMap()
        val highlights = if (m.isFinished && !prev.has("hl") && tick % 10 == 0) runCatching { sources.highlights(m.id) }.getOrNull() else null
        return MatchSnapshot(
            match = m, now = now, events = events,
            homeLineup = lineups?.first ?: detail?.homeLineup, awayLineup = lineups?.second ?: detail?.awayLineup,
            homeLastXi = lastXi[m.home.club.id], awayLastXi = lastXi[m.away.club.id],
            calls = calls, stats = detail?.stats, notes = notes, periods = periods, referee = detail?.referee,
            table = table, next = next, clubMatchNumber = number, fpl = fpl, highlights = highlights,
            boot = boot, squads = squads,
        )
    }

    /** LastXI (content.md A.2): LINEUPS of CLUB_FORM's newest finished match before this one. */
    private suspend fun lastXi(clubId: String, m: Match): Lineup? {
        lastXis[clubId to m.id]?.let { return it }
        val last = league.clubForm(clubId).firstOrNull { it.id != m.id && it.kickoff.isBefore(m.kickoff) && it.isFinished } ?: return null
        val (h, a) = league.lineups(last)
        val xi = if (last.home.club.id == clubId) h else a
        if (xi != null) lastXis[clubId to m.id] = xi
        return xi
    }

    /** STANDINGS with the London day window's matches (content.md A.2 Baseline / AsItStands). */
    private suspend fun table(m: Match, now: Instant): TableContext {
        val london = ZoneId.of("Europe/London")
        val day = m.kickoff.atZone(london).toLocalDate()
        val from = day.atStartOfDay(london).toInstant()
        val to = day.plusDays(1).atStartOfDay(london).toInstant()
        val finishedToday = m.isFinished
        val rows = AlertTable.lines(league.table(force = finishedToday && Duration.between(tableAt, now) > Duration.ofMinutes(5)))
        if (finishedToday) tableAt = now
        val today = league.between(from, to)
        val season = league.schedule().map { s -> today.firstOrNull { it.id == s.id } ?: s }
        return TableContext(rows, today, AlertTable.counted(rows, today, season))
    }

    private suspend fun fpl(now: Instant): Map<String, FplNote> {
        val cached = fplCache
        if (cached != null && Duration.between(cached.first, now) < Duration.ofHours(1)) return cached.second
        return sources.fpl().also { fplCache = now to it }
    }

    companion object {
        private val lastXis = HashMap<Pair<String, String>, Lineup>()
        @Volatile private var fplCache: Pair<Instant, Map<String, FplNote>>? = null
        @Volatile private var tableAt: Instant = Instant.EPOCH
    }
}
