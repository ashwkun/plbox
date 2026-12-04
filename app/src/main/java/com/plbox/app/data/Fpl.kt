package com.plbox.app.data

import com.plbox.app.data.pl.PlApi
import com.plbox.app.model.AppClock
import com.plbox.app.model.PersonName
import com.plbox.app.model.PlayerRef
import com.plbox.app.model.Position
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
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Fantasy Premier League, the optional source for availability, penalty order, starts and bonus (content.md A.1,
 * sources.md 1a and 2a). Every call is cached, time-limited and **never throws**: a failure is null, and the
 * screens then hide what FPL would have added. FPL is never replayed (debug scenes read it live).
 *
 * Ids: an element's `code` is the PL player id and a team's `code` is the PL club id (verified on 3 Dec 2026 for
 * all 20 clubs and all 40 players in 2645324's line-ups). FPL's own ids change every season and are only used
 * inside this file.
 */
class Fpl internal constructor(
    private val http: OkHttpClient,
    private val clock: () -> Instant = AppClock::now,
    private val base: String = BASE,
) {
    private val boots = TtlCache<Unit, Boot>(clock) { BOOT_TTL }
    private val fixtures = TtlCache<Unit, List<FixtureDto>>(clock) { FIXTURES_TTL }

    /** FPL_BOOT, or null when FPL can't be reached in time. */
    suspend fun boot(force: Boolean = false): Boot? = attempt { boots.get(Unit, force) { parseBoot(fetch<BootDto>("bootstrap-static/"), clock()) } }

    /** The last good FPL_BOOT without a network call. */
    fun cachedBoot(): Boot? = boots.peek(Unit)

    /**
     * FPL bonus for PL match [matchId] (FPL_FIX ⋈ FPL_BOOT), keyed by PL player id, or null when FPL has no
     * fixture for it or can't be reached.
     */
    suspend fun bonus(matchId: String, force: Boolean = false): Bonus? = attempt {
        val boot = boot(force) ?: return@attempt null
        val all = fixtures.get(Unit, force) { fetch<List<FixtureDto>>("fixtures/") }
        bonusOf(all, matchId, boot)
    }

    private suspend fun <T> attempt(block: suspend () -> T?): T? = try {
        withTimeoutOrNull(TIMEOUT_MS) { block() }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private suspend inline fun <reified T> fetch(path: String): T = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$base$path").header("Accept", "application/json").build()
        http.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("FPL ${r.code} for $path")
            PlApi.json.decodeFromString<T>(r.body.string())
        }
    }

    // ---- Model ------------------------------------------------------------------------------------

    /** FPL `status`: a, d, i, s, n, u. */
    enum class Status { Available, Doubtful, Injured, Suspended, NotEligible, Unavailable;
        companion object {
            fun of(s: String?): Status = when (s) {
                "d" -> Doubtful
                "i" -> Injured
                "s" -> Suspended
                "n" -> NotEligible
                "u" -> Unavailable
                else -> Available
            }
        }
    }

    /** One FPL element, by PL ids. */
    data class Player(
        val plId: String,
        val fplId: Int,
        val clubId: String,
        val name: PersonName,
        val position: Position,
        val status: Status,
        /** `chance_of_playing_next_round` (0/25/50/75/100), null when unset. */
        val chance: Int?,
        val news: String,
        val newsAdded: Instant?,
        val goals: Int,
        val assists: Int,
        val yellowCards: Int,
        val redCards: Int,
        val starts: Int,
        val minutes: Int,
        val penaltiesOrder: Int?,
        val expectedGoals: Double?,
    ) {
        /** content.md A.1 status filter: i, d, s, n always; u only when the news is not a transfer or loan. */
        val flagged: Boolean get() = when (status) {
            Status.Available -> false
            Status.Unavailable -> news.isNotBlank() && !isTransfer(news)
            else -> true
        }

        /** Left the club (transfer or loan out): not part of this squad any more. */
        val departed: Boolean get() = status == Status.Unavailable && isTransfer(news)

        fun ref(): PlayerRef = PlayerRef(id = plId, name = name, position = position, clubId = clubId)
    }

    /** FPL_BOOT, reduced to what plbox reads. */
    data class Boot(
        val players: Map<String, Player>,
        /** FPL's current gameweek (`events[].is_current`), null before the season. */
        val currentEvent: Int?,
        /** Gameweeks FPL has data-checked (bonus final). */
        val checkedEvents: Set<Int>,
        val fetchedAt: Instant,
        internal val byFplId: Map<Int, String>,
    ) {
        operator fun get(plId: String?): Player? = plId?.let(players::get)
        fun club(clubId: String): List<Player> = players.values.filter { it.clubId == clubId }
        /** The club's first-choice penalty taker (`penalties_order` = 1). */
        fun penaltyTaker(clubId: String): Player? = club(clubId).firstOrNull { it.penaltiesOrder == 1 && !it.departed }
    }

    /** FPL bonus for one match. [final] once FPL has checked the gameweek (content.md A.1 "Bonus is final"). */
    data class Bonus(val byPlayer: Map<String, Int>, val final: Boolean, val bps: Map<String, Int>)

    /** A parsed `news` line (sources.md 1a: one regular format). */
    data class News(
        /** "Knee", "Hamstring", "Not included in squad"; null for suspensions. */
        val reason: String?,
        val chance: Int?,
        /** "Expected back 6 Dec". */
        val back: LocalDate?,
        /** "Suspended until 13 Dec". */
        val suspendedUntil: LocalDate?,
        val unknownReturn: Boolean,
    )

    // ---- DTOs (nested: Today's sources declare top-level Fpl* names) ------------------------------

    @Serializable
    internal class BootDto(
        val elements: List<ElementDto> = emptyList(),
        val teams: List<TeamDto> = emptyList(),
        val events: List<EventDto> = emptyList(),
    )

    @Serializable
    internal class ElementDto(
        val id: Int = 0,
        val code: Long = 0,
        @SerialName("team_code") val teamCode: Int = 0,
        @SerialName("web_name") val webName: String = "",
        @SerialName("first_name") val firstName: String = "",
        @SerialName("second_name") val secondName: String = "",
        @SerialName("element_type") val elementType: Int = 0,
        val status: String = "a",
        @SerialName("chance_of_playing_next_round") val chanceNext: Int? = null,
        val news: String = "",
        @SerialName("news_added") val newsAdded: String? = null,
        @SerialName("goals_scored") val goals: Int = 0,
        val assists: Int = 0,
        @SerialName("yellow_cards") val yellowCards: Int = 0,
        @SerialName("red_cards") val redCards: Int = 0,
        val starts: Int = 0,
        val minutes: Int = 0,
        @SerialName("penalties_order") val penaltiesOrder: Int? = null,
        @SerialName("expected_goals") val expectedGoals: String? = null,
    )

    @Serializable
    internal class TeamDto(val id: Int = 0, val code: Int = 0)

    @Serializable
    internal class EventDto(
        val id: Int = 0,
        @SerialName("is_current") val isCurrent: Boolean = false,
        val finished: Boolean = false,
        @SerialName("data_checked") val dataChecked: Boolean = false,
    )

    @Serializable
    internal class FixtureDto(
        val id: Int = 0,
        val code: Long = 0,
        val event: Int? = null,
        val finished: Boolean = false,
        @SerialName("finished_provisional") val finishedProvisional: Boolean = false,
        val stats: List<FixtureStatDto> = emptyList(),
    )

    @Serializable
    internal class FixtureStatDto(val identifier: String = "", val h: List<ValueDto> = emptyList(), val a: List<ValueDto> = emptyList())

    @Serializable
    internal class ValueDto(val element: Int = 0, val value: Int = 0)

    companion object {
        const val BASE = "https://fantasy.premierleague.com/api/"
        private val BOOT_TTL: Duration = Duration.ofHours(1)
        private val FIXTURES_TTL: Duration = Duration.ofMinutes(15)
        private const val TIMEOUT_MS = 12_000L
        private val LONDON: ZoneId = ZoneId.of("Europe/London")

        @Volatile private var shared: Fpl? = null

        /**
         * The process-wide client for [http] (its cache outlives screens and replay scenes, which all share one FPL snapshot).
         * A new HTTP client (a new Application in tests) gets a new instance.
         */
        fun get(http: OkHttpClient): Fpl = shared?.takeIf { it.http === http }
            ?: synchronized(this) { shared?.takeIf { it.http === http } ?: Fpl(http).also { shared = it } }

        private val transfer = Regex("has joined|loan|permanently|left the club", RegexOption.IGNORE_CASE)
        fun isTransfer(news: String): Boolean = transfer.containsMatchIn(news) || isDeparture(news)

        internal fun parseBoot(dto: BootDto, now: Instant): Boot {
            val players = dto.elements.mapNotNull { e ->
                if (e.code <= 0 || e.teamCode <= 0) return@mapNotNull null
                val display = e.webName.ifBlank { "${e.firstName} ${e.secondName}".trim() }
                Player(
                    plId = e.code.toString(),
                    fplId = e.id,
                    clubId = e.teamCode.toString(),
                    name = PersonName(e.firstName, e.secondName, display),
                    position = when (e.elementType) {
                        1 -> Position.Goalkeeper
                        2 -> Position.Defender
                        3 -> Position.Midfielder
                        4 -> Position.Forward
                        else -> Position.Unknown
                    },
                    status = Status.of(e.status),
                    chance = e.chanceNext,
                    news = e.news.trim(),
                    newsAdded = e.newsAdded?.let { runCatching { Instant.parse(it) }.getOrNull() },
                    goals = e.goals,
                    assists = e.assists,
                    yellowCards = e.yellowCards,
                    redCards = e.redCards,
                    starts = e.starts,
                    minutes = e.minutes,
                    penaltiesOrder = e.penaltiesOrder,
                    expectedGoals = e.expectedGoals?.toDoubleOrNull(),
                )
            }
            return Boot(
                players = players.associateBy { it.plId },
                currentEvent = dto.events.firstOrNull { it.isCurrent }?.id,
                checkedEvents = dto.events.filter { it.dataChecked }.mapTo(mutableSetOf()) { it.id },
                fetchedAt = now,
                byFplId = players.associate { it.fplId to it.plId },
            )
        }

        internal fun bonusOf(all: List<FixtureDto>, matchId: String, boot: Boot): Bonus? {
            val f = all.firstOrNull { it.code.toString() == matchId } ?: return null
            fun stat(id: String): Map<String, Int> = f.stats.firstOrNull { it.identifier == id }
                ?.let { it.h + it.a }.orEmpty()
                .mapNotNull { v -> boot.byFplId[v.element]?.let { it to v.value } }
                .toMap()
            val final = f.finished || (f.event != null && (f.event in boot.checkedEvents || (boot.currentEvent != null && f.event < boot.currentEvent)))
            return Bonus(byPlayer = stat("bonus").filterValues { it > 0 }, final = final, bps = stat("bps"))
        }

        private val chanceRe = Regex("^(.+?) - (\\d+)% chance of playing\\.?$", RegexOption.IGNORE_CASE)
        private val backRe = Regex("^(.+?) - Expected back (\\d{1,2} [A-Za-z]{3})\\.?$", RegexOption.IGNORE_CASE)
        private val unknownRe = Regex("^(.+?) - Unknown return date\\.?$", RegexOption.IGNORE_CASE)
        private val suspendedRe = Regex("^Suspended until (\\d{1,2} [A-Za-z]{3})\\.?$", RegexOption.IGNORE_CASE)
        private val dayMonth = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)

        /**
         * Parse an FPL `news` line. Dates carry no year: the next occurrence on or after [added] (London date) is
         * taken (sources.md 1a).
         */
        fun parseNews(news: String, added: Instant?, now: Instant): News {
            val text = news.trim()
            val from = (added ?: now).atZone(LONDON).toLocalDate()
            fun date(s: String): LocalDate? = runCatching {
                val d = LocalDate.parse("$s ${from.year}", dayMonth)
                if (d.isBefore(from)) d.plusYears(1) else d
            }.getOrNull()
            suspendedRe.find(text)?.let { return News(null, null, null, date(it.groupValues[1]), false) }
            chanceRe.find(text)?.let { return News(shortReason(it.groupValues[1]), it.groupValues[2].toIntOrNull(), null, null, false) }
            backRe.find(text)?.let { return News(shortReason(it.groupValues[1]), null, date(it.groupValues[2]), null, false) }
            unknownRe.find(text)?.let { return News(shortReason(it.groupValues[1]), null, null, null, true) }
            return News(text.trimEnd('.').takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercaseChar() }, null, null, null, false)
        }

        /** "Knee injury" → "Knee"; "Unspecified injury" → "Injury"; "Illness" stays. */
        fun shortReason(s: String): String {
            val t = s.trim()
            if (t.equals("Unspecified injury", ignoreCase = true) || t.equals("Unknown injury", ignoreCase = true)) return "Injury"
            val stripped = t.removeSuffix(" injury").removeSuffix(" Injury").trim()
            return stripped.ifBlank { t }.replaceFirstChar { it.uppercaseChar() }
        }
    }
}
