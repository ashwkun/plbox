package com.plbox.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.officialMatchweek
import com.plbox.app.data.teams
import com.plbox.app.model.AppClock
import com.plbox.app.model.Award
import com.plbox.app.model.ClubProfile
import com.plbox.app.model.Leader
import com.plbox.app.model.LeaderStat
import com.plbox.app.model.Match
import com.plbox.app.model.MatchDetail
import com.plbox.app.model.NewsItem
import com.plbox.app.model.PlayerProfile
import com.plbox.app.model.Table
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.time.Duration
import java.time.Instant

/** How often to re-poll a set of matches: fast while any is live or about to start. */
fun pollFor(matches: List<Match>, now: Instant = AppClock.now()): Duration = when {
    matches.any { it.isLive } -> Duration.ofSeconds(20)
    matches.any { it.isUpcoming && Duration.between(now, it.kickoff) < Duration.ofMinutes(30) } -> Duration.ofSeconds(45)
    else -> Duration.ofMinutes(3)
}

/** A screen's view-model: start polling on resume, stop on pause. */
abstract class FeedViewModel : ViewModel() {
    protected abstract val feeds: List<Feed<*>>
    /** Load each feed once, without polling (called on first composition by `feedViewModel`). */
    fun prime() = feeds.forEach { it.prime() }
    fun resume() = feeds.forEach { it.start() }
    fun pause() = feeds.forEach { it.stop() }
    fun refresh() = feeds.forEach { it.refresh() }
}

// ---- Home -------------------------------------------------------------------------------------

data class HomeData(
    val schedule: List<Match>,
    val matchweek: Int,
    /** This matchweek, fresh. */
    val week: List<Match>,
    val table: Table?,
)

data class HomeExtras(
    val scorers: List<Leader>,
    val assists: List<Leader>,
    val awards: List<Award>,
    val news: List<NewsItem>,
    val videos: List<NewsItem>,
)

class HomeViewModel(private val app: PlboxApp) : FeedViewModel() {
    val main = Feed(viewModelScope, every = { d: HomeData -> pollFor(d.week) }) { force ->
        val league = app.league
        coroutineScope {
            val table = async { runCatching { league.table(force) }.getOrNull() }
            val schedule = league.schedule()
            val n = league.currentMatchweek(schedule)
            val week = runCatching { league.matchweek(n, force) }.getOrElse { schedule.filter { it.matchweek == n } }
            HomeData(schedule, n, week, table.await())
        }
    }
    val extras = Feed(viewModelScope) { force ->
        val league = app.league
        coroutineScope {
            val scorers = async { runCatching { league.leaders(LeaderStat.Goals, 10, force) }.getOrDefault(emptyList()) }
            val assists = async { runCatching { league.leaders(LeaderStat.Assists, 10, force) }.getOrDefault(emptyList()) }
            val awards = async { runCatching { league.awards(force) }.getOrDefault(emptyList()) }
            val news = async { runCatching { league.news(12, force = force) }.getOrDefault(emptyList()) }
            val videos = async { runCatching { league.videos(8, force) }.getOrDefault(emptyList()) }
            HomeExtras(scorers.await(), assists.await(), awards.await(), news.await(), videos.await())
        }
    }
    override val feeds = listOf(main, extras)
}

// ---- Matches ----------------------------------------------------------------------------------

class MatchesViewModel(private val app: PlboxApp) : FeedViewModel() {
    private val _week = MutableStateFlow<Int?>(null)
    /** The matchweek on screen; null until the schedule is known. */
    val week: StateFlow<Int?> = _week

    val schedule = Feed(viewModelScope) { force ->
        app.league.schedule(force).also { all -> _week.update { it ?: app.league.currentMatchweek(all) } }
    }
    val matches = Feed(viewModelScope, every = { ms: List<Match> -> pollFor(ms) }) { force ->
        val n = _week.value ?: app.league.currentMatchweek(app.league.schedule()).also { _week.value = it }
        app.league.matchweek(n, force)
    }
    override val feeds = listOf(schedule, matches)

    fun show(n: Int) {
        if (n !in 1..38 || n == _week.value) return
        _week.value = n
        matches.stop()
        matches.start()
    }
}

// ---- Table ------------------------------------------------------------------------------------

class TableViewModel(private val app: PlboxApp) : FeedViewModel() {
    val table = Feed(viewModelScope, every = { _: Table -> Duration.ofMinutes(2) }) { force -> app.league.table(force) }
    override val feeds = listOf(table)
}

// ---- Stats ------------------------------------------------------------------------------------

data class StatsData(val boards: Map<LeaderStat, List<Leader>>, val awards: List<Award>)

class StatsViewModel(private val app: PlboxApp) : FeedViewModel() {
    val stats = Feed(viewModelScope) { force ->
        coroutineScope {
            val boards = LeaderStat.entries.map { s -> s to async { runCatching { app.league.leaders(s, 20, force) }.getOrDefault(emptyList()) } }
            val awards = async { runCatching { app.league.awards(force) }.getOrDefault(emptyList()) }
            StatsData(boards.associate { (s, d) -> s to d.await() }.filterValues { it.isNotEmpty() }, awards.await())
        }
    }
    override val feeds = listOf(stats)
}

// ---- Club -------------------------------------------------------------------------------------

data class ClubData(val profile: ClubProfile, val table: Table?, val news: List<NewsItem>)

class ClubViewModel(private val app: PlboxApp, val clubId: String) : FeedViewModel() {
    val club = Feed(viewModelScope, every = { d: ClubData -> if (d.profile.fixtures.any { it.isLive }) Duration.ofSeconds(30) else null }) { force ->
        coroutineScope {
            val table = async { runCatching { app.league.table(force) }.getOrNull() }
            val news = async { runCatching { app.league.news(8, clubId = clubId, force = force) }.getOrDefault(emptyList()) }
            ClubData(app.league.club(clubId, force), table.await(), news.await())
        }
    }
    override val feeds = listOf(club)
}

// ---- Player -----------------------------------------------------------------------------------

class PlayerViewModel(private val app: PlboxApp, val playerId: String) : FeedViewModel() {
    val player = Feed(viewModelScope) { force -> app.league.player(playerId, force) }
    override val feeds = listOf(player)
}

// ---- Match centre -----------------------------------------------------------------------------

class MatchViewModel(private val app: PlboxApp, val matchId: String) : FeedViewModel() {
    val detail = Feed(viewModelScope, every = { d: MatchDetail ->
        when {
            d.match.isLive -> Duration.ofSeconds(20)
            d.match.isUpcoming && Duration.between(AppClock.now(), d.match.kickoff) < Duration.ofMinutes(90) -> Duration.ofMinutes(1)
            d.match.isFinished && Duration.between(d.match.kickoff, AppClock.now()) < Duration.ofHours(3) -> Duration.ofMinutes(2)
            else -> null
        }
    }) { force -> app.league.detail(matchId, force) }
    val news = Feed(viewModelScope) { force -> app.league.news(6, matchId = matchId, force = force) }
    /** STANDINGS, for the header's position line once the match has kicked off (PREVIEW is pre-match only). */
    val table = Feed(viewModelScope, every = { _: Table ->
        if (detail.state.value.value?.match?.isLive == true) Duration.ofMinutes(2) else null
    }) { force -> app.league.table(force) }
    override val feeds = listOf(detail, news, table)

    /** Header for an instant first frame, from whatever list the user tapped in. */
    val cached: Match? = app.league.cachedMatch(matchId)
}

// ---- News -------------------------------------------------------------------------------------

data class NewsData(val articles: List<NewsItem>, val videos: List<NewsItem>)

class NewsViewModel(private val app: PlboxApp) : FeedViewModel() {
    val news = Feed(viewModelScope, every = { _: NewsData -> Duration.ofMinutes(10) }) { force ->
        coroutineScope {
            val videos = async { runCatching { app.league.videos(12, force) }.getOrDefault(emptyList()) }
            NewsData(app.league.news(30, force = force), videos.await())
        }
    }
    override val feeds = listOf(news)
}

// ---- Shell ------------------------------------------------------------------------------------

/** What the app shell needs everywhere: the current matchweek and its matches (for nav badges). */
data class ShellData(
    /** CURRENT_MW, or the computed current matchweek when that call fails. */
    val matchweek: Int,
    val week: List<Match>,
) {
    val liveCount: Int get() = week.count { it.isLive }
    fun liveFor(clubs: Set<String>): Boolean = week.any { it.isLive && (it.home.club.id in clubs || it.away.club.id in clubs) }
}

/**
 * Shell view-model: polls the current matchweek (30 s while live) for the Matches live badge and the
 * Today followed-club dot, and warms TEAMS and the SeasonIndex in the background.
 */
class ShellViewModel(private val app: PlboxApp) : FeedViewModel() {
    val shell = Feed(viewModelScope, every = { d: ShellData -> if (d.week.any { it.isLive }) Duration.ofSeconds(30) else Duration.ofMinutes(5) }) { force ->
        val league = app.league
        coroutineScope {
            async { runCatching { league.teams() } }
            val n = runCatching { league.officialMatchweek(force) }.getOrElse {
                league.currentMatchweek(league.season.all())
            }
            ShellData(n, league.overlay(league.season.week(n, force)))
        }
    }
    override val feeds = listOf(shell)
}
