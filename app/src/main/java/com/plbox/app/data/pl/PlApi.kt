package com.plbox.app.data.pl

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * The Premier League's own data API, as premierleague.com uses it. No key; it only wants the site's
 * Origin header. Paths and shapes are catalogued in docs/api.md.
 */
class PlApi(private val client: OkHttpClient, val season: Int = SEASON) {

    private val comp = "competitions/$COMPETITION/seasons/$season"

    suspend fun matchPage(next: String?): Page<MatchDto> =
        get("v2/matches", "competition" to "$COMPETITION", "season" to "$season", "_limit" to "100", "_next" to next)

    suspend fun matchweek(n: Int): Page<MatchDto> =
        get("v2/matches", "competition" to "$COMPETITION", "season" to "$season", "matchweek" to "$n", "_limit" to "20")

    suspend fun clubMatches(teamId: String): Page<MatchDto> =
        get("v2/matches", "competition" to "$COMPETITION", "season" to "$season", "team" to teamId, "_limit" to "60")

    suspend fun match(id: String): MatchDto = get("v2/matches/$id")
    suspend fun events(id: String): EventsDto = get("v1/matches/$id/events")
    suspend fun lineups(id: String): LineupsDto = get("v3/matches/$id/lineups")
    suspend fun stats(id: String): List<SideStatsDto> = get("v3/matches/$id/stats")
    suspend fun momentum(id: String): MomentumDto = get("v1/matches/$id/momentum")
    suspend fun officials(id: String): OfficialsDto = get("v1/matches/$id/officials")
    suspend fun preview(id: String): PreviewDto = get("v2/matches/$id/preview")
    suspend fun commentary(id: String, limit: Int = 60): Page<CommentaryDto> =
        get("v2/matches/$id/commentary", "lang" to "en", "_limit" to "$limit")

    suspend fun standings(): StandingsDto = get("v5/$comp/standings")
    suspend fun teamForm(): List<TeamFormDto> = get("v1/$comp/teamform")
    suspend fun squad(teamId: String): SquadDto = get("v2/$comp/teams/$teamId/squad")
    suspend fun teamStats(teamId: String): StatsDto = get("v2/$comp/teams/$teamId/stats")

    suspend fun player(id: String): List<PersonDto> = get("v2/players/$id")
    suspend fun playerStats(id: String): StatsDto = get("v2/$comp/players/$id/stats")
    suspend fun playerMatches(id: String): PlayerMatchesDto = get("v1/$comp/players/$id/matches/all")

    suspend fun leaders(sort: String, limit: Int): Page<LeaderDto> =
        get("v3/$comp/players/stats/leaderboard", "_sort" to "$sort:desc", "_limit" to "$limit")

    suspend fun awards(): AwardsDto = get("v1/$comp/awards")

    suspend fun news(pageSize: Int, reference: String? = null, type: String = "text"): ContentPageDto =
        getUrl(
            "$CONTENT/$type/EN/",
            "pageSize" to "$pageSize", "tagNames" to (if (reference == null && type == "text") "News" else null),
            "references" to reference,
        )

    // ---- Redesign additions (design.md 0.1) ----------------------------------------------------

    /** TEAMS: the 20 clubs with abbr. */
    suspend fun teams(): Page<TeamDto> = get("v1/$comp/teams", "_limit" to "30")

    /** CURRENT_MW: the matchweek the PL site treats as current. */
    suspend fun currentGameweek(): GameweekDto = getUrl(CURRENT_GAMEWEEK)

    /** MW_STANDINGS(N): the table as it stood after matchweek [n]. */
    suspend fun standingsAfter(n: Int): StandingsDto = get("v5/$comp/matchweeks/$n/standings")

    /** CLUB_LB: all clubs with the full season stats map. */
    suspend fun clubLeaders(limit: Int = 20): Page<ClubLeaderDto> =
        get("v2/competitions/$COMPETITION/teams/stats/leaderboard", "season" to "$season", "_sort" to "goals:desc", "_limit" to "$limit")

    /** H2H(a, b): all-time Premier League record. */
    suspend fun headToHead(a: String, b: String): H2hDto = get("v2/competitions/$COMPETITION/teams/$a/headtohead/$b")

    /** CLUB_FORM(t): recent matches, newest first. */
    suspend fun clubForm(teamId: String): List<MatchDto> = get("v1/$comp/teams/$teamId/form")

    /** NEXT(t): the club's next match (no kickoffTimezoneString; London time). */
    suspend fun nextFixture(teamId: String): MatchDto = get("v1/$comp/teams/$teamId/nextfixture")

    /** PLAYER_BASIC(p). */
    suspend fun playerBasic(id: String): PlayerBasicDto = get("v1/players/$id/basic")

    /** CAREER(p), unmapped (the Player page maps what it needs). */
    suspend fun career(id: String): kotlinx.serialization.json.JsonObject = get("v1/players/$id/career")

    /** TIMELINE(id): ordered events with exact seconds. */
    suspend fun timeline(id: String): List<TimelineDto> = get("v1/matches/$id/timeline")

    /** MOMENTUM(id) with period starts and formation places. */
    suspend fun momentumFull(id: String): MomentumFullDto = get("v1/matches/$id/momentum")

    /** COMMENTARY(id), one page; pass the previous page's `_next` to page back in time. */
    suspend fun commentaryPage(id: String, next: String? = null, limit: Int = 60): Page<CommentaryDto> =
        get("v2/matches/$id/commentary", "lang" to "en", "_limit" to "$limit", "_next" to next)

    // ---- Club and Player pages (ClubPlayerDtos.kt) ---------------------------------------------

    /** PLAYER(p) raw: one profile per competition and season, in no useful order (pick with `id`). */
    suspend fun playerProfiles(id: String): List<kotlinx.serialization.json.JsonObject> = get("v2/players/$id")

    /** MANAGERS: this season's managers, one row per spell. */
    suspend fun managers(): Page<ManagerRowDto> = get("v1/$comp/managers", "_limit" to "100")

    /** PLAYER_LB one page; pass the previous page's `_next` for the next 100. */
    suspend fun leadersPage(sort: String, limit: Int = 100, next: String? = null): Page<LeaderDto> =
        get("v3/$comp/players/stats/leaderboard", "_sort" to "$sort:desc", "_limit" to "$limit", "_next" to next)

    /** CONTENT with tags and body kept (a [RawContentPageDto]). */
    suspend fun content(pageSize: Int, reference: String?, type: String = "text"): RawContentPageDto =
        getUrl("$CONTENT/$type/EN/", "pageSize" to "$pageSize", "references" to reference)

    /** MOMENTUM(id) for sub and card reasons and the managers (`teamOfficial`). */
    suspend fun momentumReasons(id: String): MomentumReasonsDto = get("v1/matches/$id/momentum")

    private suspend inline fun <reified T> get(path: String, vararg params: Pair<String, String?>): T =
        getUrl("$BASE/$path", *params)

    private suspend inline fun <reified T> getUrl(url: String, vararg params: Pair<String, String?>): T =
        withContext(Dispatchers.IO) {
            val built = url.toHttpUrl().newBuilder().apply {
                params.forEach { (k, v) -> if (v != null) addQueryParameter(k, v) }
            }.build()
            val request = Request.Builder().url(built)
                .header("Origin", ORIGIN)
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("PL ${response.code} for ${built.encodedPath}")
                json.decodeFromString<T>(response.body.string())
            }
        }

    companion object {
        const val BASE = "https://sdp-prem-prod.premier-league-prod.pulselive.com/api"
        const val CONTENT = "https://footballapi.pulselive.com/content/premierleague"
        const val CURRENT_GAMEWEEK = "https://resources.premierleague.com/premierleague25/config/current-gameweek.json"
        const val ORIGIN = "https://www.premierleague.com"
        const val COMPETITION = 8
        const val SEASON = 2026

        val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            explicitNulls = false
        }
    }
}
