package com.plbox.app.ui.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.ext.KickoffForecast
import com.plbox.app.data.ext.MatchPhoto
import com.plbox.app.data.ext.MetNo
import com.plbox.app.data.ext.PhotoRules
import com.plbox.app.data.ext.PlPhotos
import com.plbox.app.data.ext.PlVideo
import com.plbox.app.data.ext.PlVideos
import com.plbox.app.data.ext.SportsDb
import com.plbox.app.data.ext.Venue
import com.plbox.app.data.ext.VideoRules
import com.plbox.app.data.ext.WeatherRules
import com.plbox.app.data.matchcentre.CentreBuilder
import com.plbox.app.data.matchcentre.CentreModel
import com.plbox.app.data.matchcentre.GoalMoment
import com.plbox.app.data.matchcentre.MatchNames
import com.plbox.app.data.matchcentre.Phase
import com.plbox.app.model.AppClock
import com.plbox.app.model.EventKind
import com.plbox.app.model.Match
import com.plbox.app.model.PersonName
import com.plbox.app.ui.Feed
import com.plbox.app.ui.FeedViewModel
import com.plbox.app.ui.feedViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import java.time.Duration

/**
 * What the media enrichments add to one match (content.md "Fourth update"): E4 photos, E5 venue, E6 videos and E7
 * weather. Each part is null while loading and stays null when its source fails, so its block is simply absent.
 */
@Immutable
data class MatchMedia(
    val matchId: String,
    /** Agency photos, newest first; null until loaded or when the PL content API fails. */
    val photos: List<MatchPhoto>? = null,
    val photosLoading: Boolean = false,
    /** Summary S7/S8: up to 2 reaction videos. */
    val reactions: List<PlVideo> = emptyList(),
    /** Preview S0–S3: the press conference tile. */
    val pressConference: PlVideo? = null,
    val venue: Venue? = null,
    val venueLoading: Boolean = false,
    /** Info S1–S3 within 48 h of kick-off. */
    val forecast: KickoffForecast? = null,
    /** The model's goals and names (set by MatchScreen), for the Now line's goal card. */
    val goals: List<GoalMoment> = emptyList(),
    val names: MatchNames? = null,
) {
    /** The Now line's latest-goal card photo for [scorerId] (E4, S4–S6), once it exists. */
    fun nowGoalPhoto(scorerId: String?): MatchPhoto? = names?.let { latestGoalPhoto(scorerId, goals, it) }

    /** The Photos carousel: newest 8. */
    val carousel: List<MatchPhoto> get() = photos?.let(PhotoRules::carousel).orEmpty()

    /** A goal's photo (Key events row, the Now goal card), or null; never for an own goal. */
    fun goalPhoto(g: GoalMoment, names: MatchNames): MatchPhoto? {
        if (g.kind == EventKind.OwnGoal || g.ruledOut) return null
        val all = photos ?: return null
        val name = names.person(g.scorerId) ?: g.scorer.takeIf { it.isNotBlank() }?.let { PersonName("", it, it) } ?: return null
        return PhotoRules.goalPhoto(all, name, g.at)
    }

    /** The photo of [scorerId]'s latest goal in [goals] (the Now line's goal card), or null. */
    fun latestGoalPhoto(scorerId: String?, goals: List<GoalMoment>, names: MatchNames): MatchPhoto? {
        val g = goals.filter { it.scorerId != null && it.scorerId == scorerId && !it.ruledOut }.maxByOrNull { it.at ?: java.time.Instant.MIN }
            ?: return null
        return goalPhoto(g, names)
    }
}

/** The Match centre's media, provided by MatchScreen; null outside it. */
val LocalMatchMedia = staticCompositionLocalOf<MatchMedia?> { null }

/** The goal moments a Match centre model holds (live or summary), for goal photos. */
val CentreModel.goalMoments: List<GoalMoment>
    get() = (live?.moments ?: summary?.moments).orEmpty().filterIsInstance<GoalMoment>()

/** The Info tab in S0–S8 (E5, E7): appended last to this season's tab rows, so no tab the state has moves. */
object MediaTabs {
    fun withInfo(model: CentreModel, tabs: List<String>): List<String> {
        val s = model.situation
        val add = s.phase != Phase.Abandoned && !s.phase.calledOff && !s.otherSeason && CentreBuilder.INFO !in tabs
        return if (add) tabs + CentreBuilder.INFO else tabs
    }
}

/**
 * Loads [MatchMedia] for the match on screen. Photos only from kick-off (their slots are S4–S8), polled every 90 s
 * while live; videos per state (press conferences before, reactions after); the venue once, and the weather only
 * within 48 h of kick-off.
 */
class MatchMediaViewModel(private val app: PlboxApp, private val matchId: String) : FeedViewModel() {
    private val bound = MutableStateFlow<Match?>(null)

    /** Called with the latest Match (state and kick-off move the rules). */
    fun bind(match: Match) {
        if (match.id == matchId) bound.value = match
    }

    private suspend fun match(): Match = bound.filterNotNull().first()

    data class Photos(val list: List<MatchPhoto>?, val live: Boolean)
    data class Videos(val reactions: List<PlVideo>, val press: PlVideo?)
    data class Ground(val venue: Venue?, val forecast: KickoffForecast?)

    val photos = Feed(viewModelScope, every = { p: Photos -> if (p.live) POLL_LIVE else null }) { force ->
        val m = match()
        if (m.isUpcoming && !m.isLive) Photos(null, live = false)
        else Photos(PlPhotos.get(app.http).forMatch(matchId, deep = true, force = force), live = m.isLive)
    }

    val videos = Feed(viewModelScope) { force ->
        val m = match()
        val now = AppClock.now()
        val v = PlVideos.get(app.http)
        when {
            m.isFinished -> Videos(VideoRules.reactions(v.forMatch(matchId, force).orEmpty(), matchId, m.kickoff, now), null)
            m.isUpcoming && !m.isLive -> coroutineScope {
                val clubs = listOf(m.home.club.id, m.away.club.id)
                val lists = clubs.map { id -> async { v.forClub(id, force).orEmpty() } }.flatMap { it.await() }
                Videos(emptyList(), VideoRules.pressConference(lists, clubs.toSet(), now))
            }
            else -> Videos(emptyList(), null)
        }
    }

    val ground = Feed(viewModelScope) { force ->
        val m = match()
        val venue = SportsDb.get(app.http).venueOfClub(m.home.club.id, force)
        val now = AppClock.now()
        val forecast = if (venue?.lat != null && venue.lon != null && WeatherRules.shows(now, m.kickoff)) {
            MetNo.get(app.http).atKickoff(venue.lat, venue.lon, m.kickoff, force)
        } else null
        Ground(venue, forecast)
    }

    override val feeds: List<Feed<*>> = listOf(photos, videos, ground)

    companion object {
        val POLL_LIVE: Duration = Duration.ofSeconds(90)
    }
}

/** [MatchMedia] for [match], loading while the screen shows it. */
@Composable
fun rememberMatchMedia(app: PlboxApp, match: Match): MatchMedia {
    val vm = feedViewModel(key = "media:${match.id}") { MatchMediaViewModel(app, match.id) }
    LaunchedEffect(match) { vm.bind(match) }
    val photos by vm.photos.state.collectAsStateWithLifecycle()
    val videos by vm.videos.state.collectAsStateWithLifecycle()
    val ground by vm.ground.state.collectAsStateWithLifecycle()
    return remember(match.id, photos, videos, ground) {
        MatchMedia(
            matchId = match.id,
            photos = photos.value?.list,
            photosLoading = photos.loading,
            reactions = videos.value?.reactions.orEmpty(),
            pressConference = videos.value?.press,
            venue = ground.value?.venue,
            venueLoading = ground.loading,
            forecast = ground.value?.forecast,
        )
    }
}
