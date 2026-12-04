package com.plbox.app.ui.match

import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.Fpl
import com.plbox.app.data.League
import com.plbox.app.data.MatchCentre
import com.plbox.app.data.clubForm
import com.plbox.app.data.clubLeaders
import com.plbox.app.data.clubNews
import com.plbox.app.data.headToHead
import com.plbox.app.data.momentumInfo
import com.plbox.app.data.pl.SideStatsDto
import com.plbox.app.data.squad
import com.plbox.app.model.AllTimeH2H
import com.plbox.app.model.ClubForm
import com.plbox.app.model.ClubLeader
import com.plbox.app.model.Leader
import com.plbox.app.model.LeaderStat
import com.plbox.app.model.Match
import com.plbox.app.model.NewsItem
import com.plbox.app.model.PlayerRef
import com.plbox.app.model.Table
import com.plbox.app.ui.Feed
import com.plbox.app.ui.FeedViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.io.IOException
import java.time.Duration

/*
 * View-models for the Match centre's Stats, Line-ups and Preview sections. Each section creates its own (keyed by
 * match id) so opening Live never loads Preview's extras. Every extra is optional: a part that fails is left
 * empty and its block hides, and FPL has its own feed so the PL data never waits for it.
 */

/** MSTATS raw, re-polled every 60 s while live (design.md 3.8 "Stats"). Mapped in the section with live events. */
class MatchStatsViewModel(private val app: PlboxApp, private val matchId: String) : FeedViewModel() {
    val stats = Feed(viewModelScope, every = { _: List<SideStatsDto> ->
        if (app.league.cachedMatch(matchId)?.isLive == true) Duration.ofSeconds(60) else null
    }) { _ -> app.league.api.stats(matchId) }
    override val feeds = listOf(stats)
}

/** A club's last PL starting XI before [m] (A.2 LastXI): CLUB_FORM → that match's LINEUPS. */
internal suspend fun League.lastXi(clubId: String, m: Match, force: Boolean = false): MatchCentre.LastXi? {
    val prev = MatchCentre.lastMatchBefore(clubForm(clubId, force), m) ?: return null
    val (h, a) = lineups(prev)
    val lineup = (if (prev.isHome(clubId)) h else a) ?: return null
    return MatchCentre.LastXi(clubId, prev, lineup)
}

private suspend fun League.squadRefs(clubId: String): Map<String, PlayerRef> =
    runCatching { squad(clubId).associate { it.ref.id to it.ref } }.getOrDefault(emptyMap())

/** FPL_BOOT as a feed: fails (so the blocks hide) when FPL is unreachable. */
private fun fplFeed(vm: FeedViewModel, app: PlboxApp) = Feed(vm.viewModelScope, every = { _: Fpl.Boot -> Duration.ofMinutes(30) }) { force ->
    Fpl.get(app.http).boot(force) ?: throw IOException("Fantasy Premier League isn't answering")
}

/** The S4–S8 pitch's inputs per club id: the first shape seen, and MOMENTUM's formation ("433") without one. */
data class PitchShapes(
    val first: Map<String, com.plbox.app.data.matchcentre.StartingXi.Shape>,
    val momentum: Map<String, String>,
)

data class LineupExtras(
    val lastXi: Map<String, MatchCentre.LastXi>,
    val table: Table?,
    val forms: Map<String, ClubForm>,
    /** PL squad refs per club (names and shirt numbers for FPL-only players). */
    val squads: Map<String, Map<String, PlayerRef>>,
)

class MatchLineupsViewModel(private val app: PlboxApp, private val match: Match) : FeedViewModel() {
    private val ids = listOf(match.home.club.id, match.away.club.id)

    val extras = Feed(viewModelScope) { force ->
        val league = app.league
        coroutineScope {
            val last = ids.map { id -> async { runCatching { league.lastXi(id, match, force) }.getOrNull() } }
            val table = async { runCatching { league.table(force) }.getOrNull() }
            val forms = async { runCatching { league.forms(force) }.getOrDefault(emptyMap()) }
            val squads = ids.map { id -> async { id to league.squadRefs(id) } }
            LineupExtras(
                lastXi = last.awaitAll().filterNotNull().associateBy { it.clubId },
                table = table.await(),
                forms = forms.await(),
                squads = squads.awaitAll().toMap(),
            )
        }
    }

    val fpl = fplFeed(this, app)

    /** FPL bonus once the match is over; re-polled every 5 min until FPL calls it final. */
    val bonus = Feed(viewModelScope, every = { b: Fpl.Bonus? ->
        if (b?.final == true) null else Duration.ofMinutes(5)
    }) { force ->
        val m = app.league.cachedMatch(match.id) ?: match
        if (!m.isFinished) null else Fpl.get(app.http).bonus(match.id, force)
    }

    /**
     * Each club's shape as first seen before kick-off ([FirstXiStore]), for the S4–S8 pitch, and MOMENTUM's
     * `formationUsed` per club for its label when no shape was noted (replays, or the app closed before kick-off).
     */
    val first = Feed(viewModelScope) { force ->
        val store = com.plbox.app.data.matchcentre.FirstXiStore(app)
        val shapes = ids.mapNotNull { id -> store.get(match.id, id)?.let { id to it } }.toMap()
        val m = app.league.cachedMatch(match.id) ?: match
        val formations = if (!m.started || shapes.size == ids.size) emptyMap() else runCatching {
            app.league.momentumInfo(match.id, force).formations.mapNotNull { f -> f.formationUsed?.let { f.clubId to it } }.toMap()
        }.getOrDefault(emptyMap())
        PitchShapes(shapes, formations)
    }

    override val feeds = listOf(extras, fpl, bonus, first)
}

data class PreviewExtras(
    val table: Table?,
    val forms: Map<String, ClubForm>,
    val round: List<Match>,
    val h2h: AllTimeH2H?,
    val clubLeaders: List<ClubLeader>,
    val scorers: List<Leader>?,
    val assisters: List<Leader>?,
    /** Season xG per player id, from PSTATS, for the top scorers. */
    val xg: Map<String, Double>,
    val lastXi: Map<String, MatchCentre.LastXi>,
    val squads: Map<String, Map<String, PlayerRef>>,
    val news: List<NewsItem>,
    /** Each club's newest team-news article (A.3 Team news, within 7 days before kick-off), for §4.3 block 1's link. */
    val teamNews: Map<String, NewsItem> = emptyMap(),
)

/**
 * The club's newest A.3 Team-news item (tag ClubTeamNews / franchise:injury-news, or "team news" in the title) from
 * its own feed or the match's references, published within 7 days before kick-off and not after [now].
 */
internal fun teamNewsArticle(items: List<com.plbox.app.data.TaggedNews>, club: com.plbox.app.model.Club, m: Match, now: java.time.Instant): NewsItem? {
    val from = m.kickoff.minus(Duration.ofDays(7))
    val until = minOf(m.kickoff, now)
    fun mine(n: com.plbox.app.data.TaggedNews) = club.id in n.item.clubIds || "OptaID_t${club.id}" in n.tags ||
        n.item.title.startsWith(club.shortName, ignoreCase = true) || n.item.title.startsWith(club.name, ignoreCase = true)
    return items.asSequence()
        .filterNot(com.plbox.app.data.NewsLogic::dropped)
        .filter { com.plbox.app.data.NewsLogic.classOf(it, null) == com.plbox.app.data.NewsClass.TeamNews && mine(it) }
        .filter { !it.item.published.isBefore(from) && !it.item.published.isAfter(until) }
        .maxByOrNull { it.item.published }?.item
}

class MatchPreviewViewModel(private val app: PlboxApp, private val match: Match) : FeedViewModel() {
    private val ids = listOf(match.home.club.id, match.away.club.id)

    val extras = Feed(viewModelScope) { force ->
        val league = app.league
        coroutineScope {
            val table = async { runCatching { league.table(force) }.getOrNull() }
            val forms = async { runCatching { league.forms(force) }.getOrDefault(emptyMap()) }
            val round = async { runCatching { league.matchweek(match.matchweek, force) }.getOrDefault(emptyList()) }
            val h2h = async { runCatching { league.headToHead(match.home.club.id, match.away.club.id, force) }.getOrNull() }
            val leaders = async { runCatching { league.clubLeaders(force) }.getOrDefault(emptyList()) }
            val scorers = async { runCatching { league.leaders(LeaderStat.Goals, 100, force) }.getOrNull() }
            val assisters = async { runCatching { league.leaders(LeaderStat.Assists, 100, force) }.getOrNull() }
            val last = ids.map { id -> async { runCatching { league.lastXi(id, match, force) }.getOrNull() } }
            val squads = ids.map { id -> async { id to league.squadRefs(id) } }
            val news = async { runCatching { league.news(12, matchId = match.id, force = force) }.getOrDefault(emptyList()) }
            val articles = listOf(match.home.club, match.away.club).map { club ->
                async {
                    runCatching { league.clubNews(club.id, match.id, force) }.getOrNull()
                        ?.let { teamNewsArticle(it, club, match, league.clock()) }?.let { club.id to it }
                }
            }
            val top = scorers.await()
            val xg = ids.mapNotNull { id -> MatchCentre.leaderOf(top.orEmpty(), id)?.ref?.id }.map { pid ->
                async { runCatching { league.api.playerStats(pid).numbers["expectedGoals"]?.let { pid to it } }.getOrNull() }
            }
            PreviewExtras(
                table = table.await(),
                forms = forms.await(),
                round = round.await(),
                h2h = h2h.await(),
                clubLeaders = leaders.await(),
                scorers = top,
                assisters = assisters.await(),
                xg = xg.awaitAll().filterNotNull().toMap(),
                lastXi = last.awaitAll().filterNotNull().associateBy { it.clubId },
                squads = squads.awaitAll().toMap(),
                news = news.await(),
                teamNews = articles.awaitAll().filterNotNull().toMap(),
            )
        }
    }

    val fpl = fplFeed(this, app)

    override val feeds = listOf(extras, fpl)
}
