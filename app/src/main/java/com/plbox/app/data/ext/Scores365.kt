package com.plbox.app.data.ext

import com.plbox.app.data.TtlCache
import com.plbox.app.data.pl.PlApi
import com.plbox.app.model.AppClock
import com.plbox.app.model.Match
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap

/**
 * 365Scores (sources.md §2d, §5d): the source for player ratings (E1), UK TV (E2, `userCountryId=166`) and the shot
 * map (E3). Every call goes through the app's OkHttp (so replay scenes can record it), is cached, time-limited and
 * **never throws**: a failure is null and the block it would fill is simply absent.
 *
 * Ids (sources.md §0): clubs by the table below; a match by its UTC date and the two clubs (one games-list call per
 * day, kept for the session); players by side and shirt number onto the PL line-up ([ShirtMap]).
 */
class Scores365 internal constructor(
    private val http: OkHttpClient,
    private val clock: () -> Instant = AppClock::now,
    private val base: String = BASE,
) {
    private val days = TtlCache<String, List<GameRefDto>>(clock) { DAY_TTL }
    private val games = TtlCache<Long, GameDto>(clock) { g -> ttl(g) }
    private val ids = ConcurrentHashMap<String, Long>()

    /** The 365Scores game for PL match [m], or null when it can't be found or reached in time. */
    suspend fun game(m: Match, force: Boolean = false): GameDto? = attempt {
        val id = gameId(m) ?: return@attempt null
        games.get(id, force) { fetch<GameEnvelope>("game/?$COMMON&gameId=$id").game ?: throw IOException("365Scores: no game $id") }
    }

    /** The last 365Scores payload fetched for PL match [matchId], without a network call (Player page chips). */
    fun cached(matchId: String): GameDto? = ids[matchId]?.let(games::peek)

    private suspend fun gameId(m: Match): Long? {
        ids[m.id]?.let { return it }
        val home = CLUBS[m.home.club.id] ?: return null
        val away = CLUBS[m.away.club.id] ?: return null
        val day = DAY.format(m.kickoff.atOffset(ZoneOffset.UTC))
        val list = days.get(day) {
            fetch<GamesDto>("games/?$COMMON&competitions=$COMPETITION&startDate=$day&endDate=$day").games
        }
        val id = findGame(list, home, away) ?: return null
        ids[m.id] = id
        return id
    }

    private suspend fun <T> attempt(block: suspend () -> T?): T? = try {
        withTimeoutOrNull(TIMEOUT_MS) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private suspend inline fun <reified T> fetch(path: String): T = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$base$path")
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()
        http.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("365Scores ${r.code}")
            PlApi.json.decodeFromString<T>(r.body.string())
        }
    }

    // ---- DTOs -----------------------------------------------------------------------------------------

    @Serializable
    class GameEnvelope(val game: GameDto? = null)

    @Serializable
    class GamesDto(val games: List<GameRefDto> = emptyList())

    @Serializable
    class GameRefDto(
        val id: Long = 0,
        val statusGroup: Int = 0,
        val homeCompetitor: CompetitorRefDto = CompetitorRefDto(),
        val awayCompetitor: CompetitorRefDto = CompetitorRefDto(),
    )

    @Serializable
    class CompetitorRefDto(val id: Int = 0)

    @Serializable
    class GameDto(
        val id: Long = 0,
        val statusGroup: Int = 0,
        val gameTime: Double? = null,
        val homeCompetitor: CompetitorDto = CompetitorDto(),
        val awayCompetitor: CompetitorDto = CompetitorDto(),
        val tvNetworks: List<TvDto> = emptyList(),
        val members: List<MemberDto> = emptyList(),
        val chartEvents: ChartDto? = null,
    )

    @Serializable
    class CompetitorDto(val id: Int = 0, val lineups: LineupsDto? = null)

    @Serializable
    class LineupsDto(val members: List<LineupMemberDto> = emptyList())

    @Serializable
    class LineupMemberDto(
        val id: Long? = null,
        /** 1 starting, 2 substitute, 3 missing, 4 management. */
        val status: Int = 0,
        val ranking: Double? = null,
        val hasHighestRanking: Boolean = false,
        val stats: List<StatDto> = emptyList(),
        val substitution: SubDto? = null,
    )

    @Serializable
    class StatDto(val type: Int = 0, val value: String? = null)

    @Serializable
    class SubDto(val time: Double? = null)

    @Serializable
    class MemberDto(
        val competitorId: Int = 0,
        val id: Long? = null,
        val name: String? = null,
        val shortName: String? = null,
        val jerseyNumber: Int? = null,
    )

    @Serializable
    class TvDto(val name: String = "", val countryId: Int? = null)

    @Serializable
    class ChartDto(val events: List<ShotDto> = emptyList())

    @Serializable
    class ShotDto(
        val xg: String? = null,
        val bodyPart: String? = null,
        /** 1 home, 2 away (as 365Scores lists the sides). */
        val competitorNum: Int = 0,
        val time: String? = null,
        val playerId: Long? = null,
        /** Across the pitch, 0–100. */
        val line: Double? = null,
        /** Along the pitch toward the goal the shooter attacks, 0–100. */
        val side: Double? = null,
        val outcome: OutcomeDto? = null,
    )

    @Serializable
    class OutcomeDto(val id: Int? = null, val name: String? = null)

    companion object {
        const val BASE = "https://webws.365scores.com/web/"
        /** English, UTC times, UK viewer (country 166) so `tvNetworks` lists UK channels. */
        private const val COMMON = "appTypeId=5&langId=1&timezoneName=UTC&userCountryId=166"
        private const val COMPETITION = 7
        const val UK = 166
        private const val TIMEOUT_MS = 12_000L
        private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        private val DAY_TTL: Duration = Duration.ofHours(6)

        /** The game payload's life: 30 s live, 10 min before kick-off, 6 h once over. */
        internal fun ttl(g: GameDto): Duration = when (g.statusGroup) {
            3 -> Duration.ofSeconds(30)
            4 -> Duration.ofHours(6)
            else -> Duration.ofMinutes(10)
        }

        /** PL club id → 365Scores competitor id (sources.md §0, verified 3 Dec 2026). */
        val CLUBS: Map<String, Int> = mapOf(
            "3" to 104, "7" to 109, "91" to 50, "94" to 63, "36" to 38, "8" to 106, "9" to 24, "31" to 10,
            "11" to 107, "54" to 120, "88" to 11, "40" to 9, "2" to 36, "14" to 108, "43" to 110, "1" to 105,
            "4" to 116, "17" to 29, "56" to 117, "6" to 114,
        )

        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14; Mobile)"

        @Volatile private var shared: Scores365? = null

        /** One client per app (its caches are process-wide), keyed by the app's OkHttp client. */
        fun get(http: OkHttpClient): Scores365 = shared?.takeIf { it.http === http }
            ?: synchronized(this) { shared?.takeIf { it.http === http } ?: Scores365(http).also { shared = it } }

        /** The game whose two competitors are [home] and [away] (either way round). */
        fun findGame(list: List<GameRefDto>, home: Int, away: Int): Long? = list.firstOrNull {
            (it.homeCompetitor.id == home && it.awayCompetitor.id == away) ||
                (it.homeCompetitor.id == away && it.awayCompetitor.id == home)
        }?.id

        /** True when 365Scores lists PL match [m]'s home side as its home competitor. */
        private fun sameWay(g: GameDto, m: Match): Boolean =
            CLUBS[m.home.club.id]?.let { it == g.homeCompetitor.id } ?: true

        // ---- Mappers ------------------------------------------------------------------------------------

        /** E1: ratings, or null before they are readable or visible (content.md E1 rules). */
        fun ratings(g: GameDto, m: Match, shirts: ShirtMap): Ratings? {
            if (!RatingRules.readable(g.statusGroup)) return null
            val members = g.members.mapNotNull { mb -> mb.id?.let { it to mb } }.toMap()
            val straight = sameWay(g, m)
            fun side(c: CompetitorDto, home365: Boolean): List<PlayerRating> {
                val home = home365 == straight
                return c.lineups?.members.orEmpty().filter { it.status == 1 || it.status == 2 }.mapNotNull { lm ->
                    val mb = lm.id?.let(members::get) ?: return@mapNotNull null
                    val cameOn = lm.substitution?.time?.toInt()?.takeIf { lm.status == 2 }
                    if (lm.status == 2 && cameOn == null) return@mapNotNull null
                    val ref = shirts[home, mb.jerseyNumber]
                    PlayerRating(
                        home = home,
                        shirt = mb.jerseyNumber,
                        plId = ref?.id,
                        name = ref?.name?.surname ?: mb.shortName ?: mb.name?.substringAfterLast(' ') ?: return@mapNotNull null,
                        rating = RatingRules.value(lm.ranking),
                        starter = lm.status == 1,
                        cameOn = cameOn,
                        best = lm.hasHighestRanking,
                        reason = RatingRules.reason(statKinds(lm.stats)),
                    )
                }
            }
            val players = side(g.homeCompetitor, true) + side(g.awayCompetitor, false)
            if (!RatingRules.visible(g.statusGroup, g.gameTime, players.map { it.rating })) return null
            return Ratings(final = g.statusGroup == 4, players = players)
        }

        /** 365Scores stat type ids (`lineups.members[].stats[].type`) the rating reason reads. */
        internal fun statKinds(stats: List<StatDto>): Map<StatKind, Int> {
            fun n(v: String?): Int = v?.let { Regex("\\d+").find(it)?.value?.toIntOrNull() } ?: 0
            val out = HashMap<StatKind, Int>()
            for (s in stats) {
                val k = when (s.type) {
                    27 -> StatKind.Goals
                    26 -> StatKind.Assists
                    23 -> StatKind.Saves
                    46 -> StatKind.KeyPasses
                    24 -> StatKind.BigChances
                    54 -> StatKind.Dribbles
                    39 -> StatKind.Tackles
                    41 -> StatKind.Interceptions
                    40 -> StatKind.Clearances
                    else -> null
                } ?: continue
                out[k] = n(s.value)
            }
            return out
        }

        /** E2: the UK channels (`countryId` 166), as listed. */
        fun ukChannels(g: GameDto): List<String> =
            g.tvNetworks.filter { it.countryId == UK }.map { it.name.trim() }.filter { it.isNotEmpty() }

        /** E3: the shot map, or null while neither side has a shot. */
        fun shots(g: GameDto, m: Match, shirts: ShirtMap): ShotMap? {
            val members = g.members.mapNotNull { mb -> mb.id?.let { it to mb } }.toMap()
            val straight = sameWay(g, m)
            val shots = g.chartEvents?.events.orEmpty().mapNotNull { e ->
                val home365 = when (e.competitorNum) { 1 -> true; 2 -> false; else -> return@mapNotNull null }
                val home = home365 == straight
                val (label, order) = ShotRules.minute(e.time) ?: return@mapNotNull null
                val along = e.side ?: return@mapNotNull null
                val across = e.line ?: return@mapNotNull null
                val mb = e.playerId?.let(members::get)
                val ref = shirts[home, mb?.jerseyNumber]
                Shot(
                    home = home,
                    name = ref?.name?.surname ?: mb?.shortName ?: mb?.name?.substringAfterLast(' ') ?: "",
                    plId = ref?.id,
                    minute = label,
                    order = order,
                    xg = e.xg?.toDoubleOrNull(),
                    outcome = outcome(e.outcome),
                    body = ShotRules.body(e.bodyPart),
                    x = (along / 100.0).coerceIn(0.0, 1.0).toFloat(),
                    y = (across / 100.0).coerceIn(0.0, 1.0).toFloat(),
                )
            }.sortedBy { it.order }
            return shots.takeIf { it.isNotEmpty() }?.let { ShotMap(it, SOURCE_365) }
        }

        /** 365Scores outcome ids: 0 goal, 1 missed, 2 saved, 3 woodwork, 4 blocked. */
        internal fun outcome(o: OutcomeDto?): ShotOutcome {
            val name = o?.name?.lowercase().orEmpty()
            return when {
                o?.id == 0 || name == "goal" -> ShotOutcome.Goal
                o?.id == 2 || "saved" in name -> ShotOutcome.OnTarget
                o?.id == 4 || "blocked" in name -> ShotOutcome.Blocked
                else -> ShotOutcome.OffTarget
            }
        }
    }
}
