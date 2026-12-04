package com.plbox.app.data.ext

import com.plbox.app.data.TtlCache
import com.plbox.app.data.pl.PlApi
import com.plbox.app.model.AppClock
import com.plbox.app.model.Match
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * ESPN (sources.md §5a): the fallback for the shot map (E3) when 365Scores has none. The event id comes from the
 * day's scoreboard (by UTC date and the two clubs, sources.md §0); shots are the core API plays that carry
 * `expectedGoals` and a field position. Cached; never throws (a failure is null and the block stays hidden).
 */
class EspnShots internal constructor(
    private val http: OkHttpClient,
    private val clock: () -> Instant = AppClock::now,
    private val site: String = SITE,
    private val core: String = CORE,
) {
    private val boards = TtlCache<String, List<BoardEventDto>>(clock) { BOARD_TTL }
    private val plays = TtlCache<String, PlaysPage>(clock) { p -> if (p.final) Duration.ofHours(6) else Duration.ofSeconds(60) }
    private val ids = ConcurrentHashMap<String, String>()

    /** The shot map for PL match [m] from ESPN, or null when there is none or ESPN can't be reached. */
    suspend fun shots(m: Match, shirts: ShirtMap, force: Boolean = false): ShotMap? = attempt {
        val id = eventId(m) ?: return@attempt null
        val page = plays.get(id, force) {
            val first = fetch<PlaysDto>("events/$id/competitions/$id/plays?limit=$LIMIT&page=1")
            val rest = (2..first.pageCount.coerceAtMost(MAX_PAGES)).flatMap { n ->
                fetch<PlaysDto>("events/$id/competitions/$id/plays?limit=$LIMIT&page=$n").items
            }
            PlaysPage(first.items + rest, final = m.isFinished)
        }
        map(page.items, m, shirts)
    }

    private suspend fun eventId(m: Match): String? {
        ids[m.id]?.let { return it }
        val home = CLUBS[m.home.club.id] ?: return null
        val away = CLUBS[m.away.club.id] ?: return null
        val day = DAY.format(m.kickoff.atOffset(ZoneOffset.UTC))
        val events = boards.get(day) { fetchSite<BoardDto>("scoreboard?dates=$day").events }
        val id = events.firstOrNull { e ->
            val cs = e.competitions.firstOrNull()?.competitors.orEmpty()
            cs.any { it.homeAway == "home" && it.team.id == home } && cs.any { it.homeAway == "away" && it.team.id == away }
        }?.id ?: return null
        ids[m.id] = id
        return id
    }

    class PlaysPage(val items: List<PlayDto>, val final: Boolean)

    private suspend fun <T> attempt(block: suspend () -> T?): T? = try {
        withTimeoutOrNull(TIMEOUT_MS) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private suspend inline fun <reified T> fetch(path: String): T = get("$core$path")
    private suspend inline fun <reified T> fetchSite(path: String): T = get("$site$path")

    private suspend inline fun <reified T> get(url: String): T = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()
        http.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("ESPN ${r.code}")
            PlApi.json.decodeFromString<T>(r.body.string())
        }
    }

    // ---- DTOs -----------------------------------------------------------------------------------------

    @Serializable
    class BoardDto(val events: List<BoardEventDto> = emptyList())

    @Serializable
    class BoardEventDto(val id: String = "", val competitions: List<CompetitionDto> = emptyList())

    @Serializable
    class CompetitionDto(val competitors: List<CompetitorDto> = emptyList())

    @Serializable
    class CompetitorDto(val homeAway: String? = null, val team: TeamDto = TeamDto())

    @Serializable
    class TeamDto(val id: String = "")

    @Serializable
    class PlaysDto(val pageCount: Int = 1, val items: List<PlayDto> = emptyList())

    @Serializable
    class PlayDto(
        val type: TypeDto? = null,
        val text: String? = null,
        val clock: ClockDto? = null,
        val scoringPlay: Boolean = false,
        val ownGoal: Boolean = false,
        val fieldPositionX: Double? = null,
        val fieldPositionY: Double? = null,
        val expectedGoals: Double? = null,
        val team: RefDto? = null,
        val participants: List<ParticipantDto> = emptyList(),
    )

    @Serializable
    class TypeDto(val text: String? = null)

    @Serializable
    class ClockDto(val displayValue: String? = null)

    @Serializable
    class RefDto(@SerialName("\$ref") val ref: String? = null)

    @Serializable
    class ParticipantDto(val type: String? = null, val jersey: String? = null, val order: Int? = null)

    companion object {
        const val SITE = "https://site.api.espn.com/apis/site/v2/sports/soccer/eng.1/"
        const val CORE = "https://sports.core.api.espn.com/v2/sports/soccer/leagues/eng.1/"
        private const val LIMIT = 1000
        private const val MAX_PAGES = 3
        private const val TIMEOUT_MS = 15_000L
        private val BOARD_TTL: Duration = Duration.ofHours(6)
        private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14; Mobile)"

        /** PL club id → ESPN team id (sources.md §0, verified 3 Dec 2026). */
        val CLUBS: Map<String, String> = mapOf(
            "3" to "359", "7" to "362", "91" to "349", "94" to "337", "36" to "331", "8" to "363", "9" to "388",
            "31" to "384", "11" to "368", "54" to "370", "88" to "306", "40" to "373", "2" to "357", "14" to "364",
            "43" to "382", "1" to "360", "4" to "361", "17" to "393", "56" to "366", "6" to "367",
        )

        @Volatile private var shared: EspnShots? = null

        fun get(http: OkHttpClient): EspnShots = shared?.takeIf { it.http === http }
            ?: synchronized(this) { shared?.takeIf { it.http === http } ?: EspnShots(http).also { shared = it } }

        private val TEAM = Regex("/teams/(\\d+)")
        /** "Attempt saved. Bryan Mbeumo (Manchester United) right footed…" → "Bryan Mbeumo". */
        private val SHOOTER = Regex("(?:^|[.!] )([^.!()]+?) \\(")

        /** ESPN plays → the shot map (only plays with xG and a field position; own goals aren't shots). */
        fun map(plays: List<PlayDto>, m: Match, shirts: ShirtMap): ShotMap? {
            val homeId = CLUBS[m.home.club.id] ?: return null
            val shots = plays.mapNotNull { p ->
                val type = p.type?.text.orEmpty()
                if (p.expectedGoals == null || p.fieldPositionX == null || p.fieldPositionY == null || p.ownGoal) return@mapNotNull null
                if (type.startsWith("Goal Kick")) return@mapNotNull null
                val team = p.team?.ref?.let { TEAM.find(it)?.groupValues?.get(1) } ?: return@mapNotNull null
                val home = team == homeId
                val (label, order) = ShotRules.minute(p.clock?.displayValue) ?: return@mapNotNull null
                val shooter = p.participants.firstOrNull { it.type == "shooter" || it.type == "scorer" } ?: p.participants.firstOrNull()
                val ref = shirts[home, shooter?.jersey?.toIntOrNull()]
                val text = p.text.orEmpty()
                Shot(
                    home = home,
                    name = ref?.name?.surname ?: SHOOTER.find(text)?.groupValues?.get(1)?.trim()?.substringAfterLast(' ') ?: "",
                    plId = ref?.id,
                    minute = label,
                    order = order,
                    xg = p.expectedGoals,
                    outcome = outcome(type, p.scoringPlay),
                    body = body(text),
                    x = (p.fieldPositionX / 100.0).coerceIn(0.0, 1.0).toFloat(),
                    y = (p.fieldPositionY / 100.0).coerceIn(0.0, 1.0).toFloat(),
                )
            }.sortedBy { it.order }
            return shots.takeIf { it.isNotEmpty() }?.let { ShotMap(it, SOURCE_ESPN) }
        }

        internal fun outcome(type: String, scoring: Boolean): ShotOutcome {
            val t = type.lowercase(Locale.UK)
            return when {
                scoring || t.startsWith("goal") || "scored" in t -> ShotOutcome.Goal
                "on target" in t || "saved" in t -> ShotOutcome.OnTarget
                "blocked" in t -> ShotOutcome.Blocked
                else -> ShotOutcome.OffTarget
            }
        }

        internal fun body(text: String): String? {
            val t = text.lowercase(Locale.UK)
            return when {
                "right footed" in t -> "right foot"
                "left footed" in t -> "left foot"
                "header" in t -> "header"
                else -> null
            }
        }
    }
}
