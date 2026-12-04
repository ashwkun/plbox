package com.plbox.app.ui.player

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.CareerRow
import com.plbox.app.data.ClubFocus
import com.plbox.app.data.ClubLogic
import com.plbox.app.data.ClubState
import com.plbox.app.data.Discipline
import com.plbox.app.data.Involvement
import com.plbox.app.data.NewsLogic
import com.plbox.app.data.PlayerCore
import com.plbox.app.data.PlayerLogic
import com.plbox.app.data.careerRows
import com.plbox.app.data.pages
import com.plbox.app.data.playerCore
import com.plbox.app.data.playerRank
import com.plbox.app.data.playerSeason
import com.plbox.app.data.sheet
import com.plbox.app.model.LeaderStat
import com.plbox.app.model.Match
import com.plbox.app.model.NewsItem
import com.plbox.app.model.Position
import com.plbox.app.model.SeasonStats
import com.plbox.app.ui.Feed
import com.plbox.app.ui.FeedViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.Duration

/** "2nd in the Golden Boot race" (3.7 rank chips). */
@Immutable
data class RankChip(val rank: Int, val text: String, val board: String)

/** One "Recent matches" row: the club's result and, when LINEUPS/EVENTS answered, his part in it. */
@Immutable
data class RecentRow(
    val match: Match,
    val inv: Involvement?,
    /** E1: his 365Scores rating, only when that match's payload is already cached (content.md "Fourth update"). */
    val rating: com.plbox.app.data.ext.PlayerRating? = null,
)

@Immutable
data class PlayerSeasonData(
    val core: PlayerCore,
    val stats: SeasonStats?,
    val ranks: List<RankChip>,
    val discipline: Discipline?,
    /** The club's PL matches played (BanWatch thresholds). */
    val clubPlayed: Int,
)

@Immutable
data class PlayerMatchesData(
    val focus: ClubFocus?,
    /** "This match" (5.4 block 3), from S3 to the hold end. */
    val thisMatch: Involvement?,
    /** His club's last five finished PL matches, newest first, without [thisMatch]. */
    val recent: List<RecentRow>,
)

class PlayerPageViewModel(private val app: PlboxApp, val playerId: String) : FeedViewModel() {

    val season = Feed(viewModelScope) { force -> loadSeason(force) }

    val matches = Feed(viewModelScope, every = { d: PlayerMatchesData ->
        when {
            d.focus?.state?.live == true -> Duration.ofSeconds(30)
            d.focus?.state?.matchDay == true -> Duration.ofMinutes(1)
            else -> null
        }
    }) { force -> loadMatches(force) }

    val career = Feed(viewModelScope) { force -> app.league.careerRows(playerId, force) }

    val news = Feed(viewModelScope) { force -> loadNews(force) }

    /** FPL availability for the banner (content.md 5.4 block 2); FPL is optional, so a failure shows nothing. */
    val availability = Feed(viewModelScope, every = { _: PlayerAvailability -> Duration.ofHours(1) }) { force ->
        val league = app.league
        PlayerAvailability.of(com.plbox.app.data.Fpl.get(app.http).boot(force), playerId, league.season.all(), league.clock())
    }

    override val feeds = listOf(season, matches, career, news, availability)

    private suspend fun loadSeason(force: Boolean): PlayerSeasonData = coroutineScope {
        val league = app.league
        val core = league.playerCore(playerId, force)
        val stats = async { if (core.club != null) league.playerSeason(playerId) else null }
        val keeper = core.player.ref.position == Position.Goalkeeper
        val boards = if (keeper) {
            listOf(LeaderStat.CleanSheets to "for clean sheets", LeaderStat.Saves to "for saves")
        } else {
            listOf(LeaderStat.Goals to "in the Golden Boot race", LeaderStat.Assists to "for assists")
        }
        val ranks = boards.map { (stat, words) ->
            async {
                runCatching { league.playerRank(playerId, stat) }.getOrNull()
                    ?.takeIf { PlayerLogic.rankWorthAChip(it.rank) }
                    ?.let { RankChip(it.rank, "${ClubLogic.ordinal(it.rank)} $words", stat.sort) }
            }
        }
        val played = core.club?.let { c -> league.season.all().count { it.involves(c.id) && it.isFinished && !it.abandoned } } ?: 0
        val s = stats.await()?.takeIf { (it["appearances"] ?: 0.0) > 0.0 || (it["timePlayed"] ?: 0.0) > 0.0 }
        PlayerSeasonData(
            core = core,
            stats = s,
            ranks = ranks.awaitAll().filterNotNull(),
            discipline = s?.let { PlayerLogic.discipline(it, played) },
            clubPlayed = played,
        )
    }

    private suspend fun loadMatches(force: Boolean): PlayerMatchesData = coroutineScope {
        val league = app.league
        val core = league.playerCore(playerId)
        val club = core.club ?: return@coroutineScope PlayerMatchesData(null, null, emptyList())
        val now = league.clock()
        var season = league.season.all()
        val hot = season.filter { it.involves(club.id) && Duration.between(it.kickoff, now).abs() < Duration.ofHours(36) }.map { it.matchweek }.distinct()
        val fresh = hot.map { n -> async { runCatching { league.matchweek(n, force) }.getOrNull() } }.awaitAll().filterNotNull().flatten().associateBy { it.id }
        season = season.map { fresh[it.id] ?: it }
        var focus = ClubLogic.focus(season, club.id, now)
        val fm = focus.match
        val showThis = fm != null && (focus.state.matchDay || focus.state.live || focus.state.result)
        val thisSheet = if (showThis) runCatching { league.sheet(fm, force = force) }.getOrNull() else null
        if (fm != null && thisSheet != null && focus.state == ClubState.MatchDay &&
            ((thisSheet.home?.starters?.size ?: 0) >= 11 || (thisSheet.away?.starters?.size ?: 0) >= 11)
        ) focus = ClubLogic.focus(season, club.id, now) { it.id == fm.id }
        // Block 3 shows from S3 (his side's XI out) to the hold end.
        val thisMatch = thisSheet?.takeIf { focus.state != ClubState.MatchDay && it.lineupOf(club.id) != null }?.let {
            PlayerLogic.involvement(it, playerId, club.id, now = if (it.match.isLive) it.match.minute else null)
        }
        val recentMatches = season.filter { it.involves(club.id) && it.isFinished && !it.abandoned && it.id != thisMatch?.match?.id }
            .sortedByDescending { it.kickoff }.take(5)
        val recent = recentMatches.map { m ->
            async {
                val sheet = runCatching { league.sheet(m) }.getOrNull()
                RecentRow(
                    m,
                    sheet?.let { runCatching { PlayerLogic.involvement(it, playerId, club.id) }.getOrNull() },
                    sheet?.let { com.plbox.app.data.ext.MatchEnrich.cachedRating(app.http, m, it.home, it.away, playerId) },
                )
            }
        }.awaitAll()
        PlayerMatchesData(focus, thisMatch, recent)
    }

    private suspend fun loadNews(force: Boolean): List<NewsItem> {
        val league = app.league
        val cutoff = league.clock().minus(Duration.ofDays(60))
        val raw = league.pages.clubNews.get("player|$playerId", force) {
            league.api.content(40, "SDP_FOOTBALL_PLAYER:$playerId").content.mapNotNull(NewsLogic::read)
        }
        return raw.filterNot(NewsLogic::dropped)
            .filter { !it.item.published.isBefore(cutoff) && !it.item.published.isAfter(league.clock()) }
            .sortedByDescending { it.item.published }
            .distinctBy { it.item.title.lowercase() }
            .map { it.item }
            .take(6)
    }
}
