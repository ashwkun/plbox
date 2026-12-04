package com.plbox.app.data.ext

import com.plbox.app.model.Lineup
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import okhttp3.OkHttpClient

/**
 * E1–E3 for a match from their sources, with the fallbacks of content.md "Fourth update": 365Scores first, then
 * LiveScore for TV and ESPN for shots. Never throws; whatever can't be had is null and its block is absent.
 */
object MatchEnrich {
    /** UK TV shows from S1 to S6: before and during the match, never once it is over or called off. */
    fun tvShown(m: Match): Boolean = !m.isFinished && !m.abandoned && m.state != MatchState.Postponed

    /**
     * Everything for one match. [shots] off skips the shot map (Today only needs TV and ratings), so ESPN is never
     * asked for it there.
     */
    suspend fun load(http: OkHttpClient, m: Match, home: Lineup?, away: Lineup?, force: Boolean = false, shots: Boolean = true): MatchExtras {
        if (m.state == MatchState.Postponed && !m.abandoned) return MatchExtras.None
        val shirts = ShirtMap(home, away)
        val g = Scores365.get(http).game(m, force)
        val ratings = g?.let { Scores365.ratings(it, m, shirts) }
        val tv = if (tvShown(m) && !TvRules.blackout(m.kickoff)) {
            val channels = g?.let(Scores365::ukChannels)?.takeIf { it.isNotEmpty() } ?: LiveScoreTv.get(http).channels(m, force)
            channels?.let { TvRules.listing(it, m.kickoff) }
        } else null
        val map = if (!shots || !m.started) null else {
            g?.let { Scores365.shots(it, m, shirts) }
                ?: if (g?.chartEvents == null) EspnShots.get(http).shots(m, shirts, force) else null
        }
        return MatchExtras(ratings, tv, map)
    }

    /**
     * UK TV for the Matches rows (unplayed matches of the current and next round), by PL match id: a 365Scores
     * payload already cached for the match, else LiveScore's season list (one call for every row).
     */
    suspend fun tvFor(http: OkHttpClient, ms: List<Match>, force: Boolean = false): Map<String, TvListing> {
        val wanted = ms.filter { it.isUpcoming && !TvRules.blackout(it.kickoff) }
        if (wanted.isEmpty()) return emptyMap()
        val s365 = Scores365.get(http)
        val cached = wanted.mapNotNull { m -> s365.cached(m.id)?.let(Scores365::ukChannels)?.takeIf { it.isNotEmpty() }?.let { m.id to it } }.toMap()
        val rest = wanted.filter { it.id !in cached }
        val ls = if (rest.isEmpty()) emptyMap() else LiveScoreTv.get(http).channels(rest, force).orEmpty()
        val byId = wanted.associateBy { it.id }
        return (ls + cached).mapNotNull { (id, ch) -> byId[id]?.let { m -> TvRules.listing(ch, m.kickoff) }?.let { id to it } }.toMap()
    }

    /** The Player page chip: [playerId]'s rating in [m], only from a 365Scores payload already cached. */
    fun cachedRating(http: OkHttpClient, m: Match, home: Lineup?, away: Lineup?, playerId: String): PlayerRating? =
        Scores365.get(http).cached(m.id)?.let { Scores365.ratings(it, m, ShirtMap(home, away)) }?.get(playerId)
}
