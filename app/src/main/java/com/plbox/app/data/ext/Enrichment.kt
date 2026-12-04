package com.plbox.app.data.ext

import com.plbox.app.model.Lineup
import com.plbox.app.model.PlayerRef
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * The optional match enrichments E1–E3 (content.md "Fourth update"): player ratings, UK TV and the shot map.
 * Like FPL (principle 10) each is labelled with its source, cached, and simply absent when its source fails.
 * The model is source-neutral; the clients in this package (one file per source) map onto it.
 */
data class MatchExtras(
    val ratings: Ratings? = null,
    val tv: TvListing? = null,
    val shots: ShotMap? = null,
) {
    companion object {
        val None = MatchExtras()
    }
}

// ---- E1 Player ratings ----------------------------------------------------------------------------------

/** One player's rating. [rating] is null while it is empty (365Scores sends -1.0). */
data class PlayerRating(
    val home: Boolean,
    val shirt: Int?,
    /** The PL player id, when the shirt number maps onto the PL line-up (sources.md §0). */
    val plId: String?,
    /** Surname as the app shows it (the PL name when mapped). */
    val name: String,
    val rating: Double?,
    val starter: Boolean,
    /** The minute he came on, for a substitute who did. */
    val cameOn: Int?,
    /** 365Scores `hasHighestRanking`: his side's best. */
    val best: Boolean,
    /** "1 goal · 3 key passes", from his match stats; null when nothing stands out. */
    val reason: String?,
)

data class Ratings(
    /** The match is over (365Scores `statusGroup` 4): "Ratings", else "Live ratings". */
    val final: Boolean,
    val players: List<PlayerRating>,
    val source: String = SOURCE_365,
) {
    private val byId: Map<String, PlayerRating> = players.mapNotNull { p -> p.plId?.let { it to p } }.toMap()

    /** The rating for PL player [plId], when it has one. */
    operator fun get(plId: String?): PlayerRating? = plId?.let(byId::get)?.takeIf { it.rating != null }

    /** A side's top-rated player: its `hasHighestRanking` player, else its highest rating. */
    fun top(home: Boolean): PlayerRating? {
        val side = players.filter { it.home == home && it.rating != null }
        return side.firstOrNull { it.best } ?: side.maxByOrNull { it.rating!! }
    }

    /** The player who gets the star: the higher of the two sides' best (both on a tie). */
    val starred: Set<PlayerRating> by lazy {
        val tops = listOfNotNull(top(true), top(false))
        val max = tops.maxOfOrNull { it.rating!! } ?: return@lazy emptySet()
        tops.filter { it.rating == max }.toSet()
    }

    fun isStarred(plId: String?): Boolean = plId != null && starred.any { it.plId == plId }

    val caption: String get() = if (final) "Ratings · $source" else "Live ratings · $source"
}

enum class RatingBand { DeepGreen, Green, Neutral, Amber }

object RatingRules {
    /** Read ratings only for a live or finished game: a scheduled game's `ranking` is a probable-XI value. */
    fun readable(statusGroup: Int): Boolean = statusGroup == 3 || statusGroup == 4

    /** Ratings show from 15' (any time once finished) and only when at least one isn't empty. */
    fun visible(statusGroup: Int, gameTime: Double?, ratings: List<Double?>): Boolean {
        if (!readable(statusGroup)) return false
        if (statusGroup == 3 && (gameTime ?: 0.0) < MIN_MINUTE) return false
        return ratings.any { it != null }
    }

    /** -1.0 (and anything not positive) is "no rating yet". */
    fun value(ranking: Double?): Double? = ranking?.takeIf { it > 0.0 }

    fun band(r: Double): RatingBand = when {
        r >= 8.0 -> RatingBand.DeepGreen
        r >= 7.0 -> RatingBand.Green
        r >= 6.0 -> RatingBand.Neutral
        else -> RatingBand.Amber
    }

    /** One decimal: "7.5". */
    fun format(r: Double): String = String.format(Locale.UK, "%.1f", r)

    /**
     * The reason a player rates highly, from his match stats (up to two, most telling first): "1 goal · 3 key
     * passes", "4 saves". Zero counts are skipped; null when nothing counts.
     */
    fun reason(stats: Map<StatKind, Int>): String? {
        val parts = StatKind.entries.mapNotNull { k ->
            val n = stats[k] ?: 0
            if (n <= 0) null else "$n ${if (n == 1) k.one else k.many}"
        }.take(2)
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    private const val MIN_MINUTE = 15.0
}

/** Match stats a rating reason may cite, in the order they are told. */
enum class StatKind(val one: String, val many: String) {
    Goals("goal", "goals"),
    Assists("assist", "assists"),
    Saves("save", "saves"),
    KeyPasses("key pass", "key passes"),
    BigChances("big chance created", "big chances created"),
    Dribbles("dribble", "dribbles"),
    Tackles("tackle won", "tackles won"),
    Interceptions("interception", "interceptions"),
    Clearances("clearance", "clearances"),
}

// ---- E2 UK TV --------------------------------------------------------------------------------------------

/** Where a UK fan can watch: the primary channel, one more, and the broadcaster for tight rows. */
data class TvListing(val primary: String, val also: String?, val broadcaster: String) {
    /** Preview block 8's first row: "On Sky Sports Main Event · also Sky Sports Premier League". */
    val line: String get() = if (also != null) "On $primary · also $also" else "On $primary"
}

object TvRules {
    private val LONDON: ZoneId = ZoneId.of("Europe/London")

    /** Sky channels that carry Premier League football; anything else under "Sky Sports" is a listing error. */
    private val SKY = setOf("main event", "premier league", "football", "+", "plus", "ultra hdr", "mix", "red button", "box office")

    /** The broadcaster for a UK channel, or null for a channel we don't know (shown nowhere). */
    fun broadcaster(channel: String): String? {
        val c = channel.trim()
        val l = c.lowercase(Locale.UK)
        return when {
            l.startsWith("sky sports") -> "Sky Sports".takeIf { l.removePrefix("sky sports").trim() in SKY }
            l.startsWith("tnt sports") -> "TNT Sports".takeIf {
                val rest = l.removePrefix("tnt sports").trim()
                rest.isEmpty() || rest.all(Char::isDigit) || rest == "ultimate" || rest == "box office"
            }
            l == "prime video" || l == "amazon prime video" || l == "amazon prime" -> "Prime Video"
            l == "bbc one" || l == "bbc two" || l == "bbc iplayer" || l == "bbc" -> "BBC"
            l == "itv" || l == "itv1" || l == "itvx" -> "ITV"
            else -> null
        }
    }

    /** Lower is more primary; 9 marks a channel that is never the "also" (red button, box office, UHD, mix). */
    internal fun rank(channel: String): Int {
        val l = channel.lowercase(Locale.UK)
        return when {
            "main event" in l || l == "tnt sports 1" || l == "tnt sports" || "prime video" in l || l == "amazon prime" ||
                l == "bbc one" || l == "itv1" || l == "itv" -> 0
            "premier league" in l -> 1
            l.startsWith("tnt sports") && l.last().isDigit() -> 2
            "football" in l || "ultimate" in l || l == "bbc two" -> 3
            l.endsWith("+") || l.endsWith("plus") || "iplayer" in l || l == "itvx" -> 4
            else -> 9
        }
    }

    /** The 15:00 Saturday blackout: no UK broadcast, so nothing is shown (never "No TV"). */
    fun blackout(kickoff: Instant): Boolean {
        val t = kickoff.atZone(LONDON)
        return t.dayOfWeek == DayOfWeek.SATURDAY && t.hour == 15 && t.minute == 0
    }

    /** UK channels → a listing, or null for a blackout or when none is a channel we know. */
    fun listing(channels: List<String>, kickoff: Instant): TvListing? {
        if (blackout(kickoff)) return null
        val known = channels.map(String::trim).filter { broadcaster(it) != null }.distinct().sortedBy(::rank)
        val primary = known.firstOrNull() ?: return null
        val also = known.drop(1).firstOrNull { rank(it) < 9 }
        return TvListing(primary, also, broadcaster(primary)!!)
    }
}

// ---- E3 Shot map -----------------------------------------------------------------------------------------

enum class ShotOutcome(val label: String) { Goal("Goal"), OnTarget("Saved"), OffTarget("Off target"), Blocked("Blocked") }

/**
 * One shot. [x] runs from the shooter's own goal line (0) to the goal he attacks (1) and [y] across the pitch
 * (0–1), whatever the source, so a side's shots are always plotted toward the goal it attacks.
 */
data class Shot(
    val home: Boolean,
    val name: String,
    val plId: String?,
    /** "21'", "45+2'". */
    val minute: String,
    /** Sort key in match time (45+2' sorts after 45' and before 46'). */
    val order: Double,
    val xg: Double?,
    val outcome: ShotOutcome,
    /** "right foot", "left foot", "header". */
    val body: String?,
    val x: Float,
    val y: Float,
)

data class ShotMap(val shots: List<Shot>, val source: String) {
    fun xg(home: Boolean): Double = shots.filter { it.home == home }.sumOf { it.xg ?: 0.0 }

    /** The tap chip: "Muniz 21' · xG 0.29 · Goal · right foot". */
    fun describe(s: Shot): String = listOfNotNull(
        "${s.name} ${s.minute}",
        s.xg?.let { "xG " + String.format(Locale.UK, "%.2f", it) },
        s.outcome.label,
        s.body,
    ).joinToString(" · ")

    val caption: String get() = "Shots · $source"
}

object ShotRules {
    /** "45 + 2'" / "45'+2'" → "45+2'"; the sort key is minute + added / 100. */
    fun minute(raw: String?): Pair<String, Double>? {
        val digits = Regex("\\d+").findAll(raw ?: return null).map { it.value.toInt() }.toList()
        val base = digits.firstOrNull() ?: return null
        val added = digits.getOrNull(1)
        val label = if (added != null && added > 0) "$base+$added'" else "$base'"
        return label to base + (added ?: 0) / 100.0
    }

    /** "Right Foot" → "right foot", "Header" → "header". */
    fun body(raw: String?): String? = raw?.trim()?.lowercase(Locale.UK)?.takeIf { it.isNotEmpty() && it != "unknown" && it != "other" }
}

// ---- Players by shirt number ---------------------------------------------------------------------------

/**
 * Maps another source's (side, shirt number) onto the PL line-up (sources.md §0: players by shirt number via
 * LINEUPS). Built from the match's PL line-ups; empty when they aren't out.
 */
class ShirtMap(home: Lineup?, away: Lineup?) {
    private val homes = refs(home)
    private val aways = refs(away)

    operator fun get(home: Boolean, shirt: Int?): PlayerRef? = shirt?.let { (if (home) homes else aways)[it] }

    private fun refs(l: Lineup?): Map<Int, PlayerRef> =
        l?.let { (it.starters + it.bench).mapNotNull { p -> p.ref.shirt?.let { s -> s to p.ref } }.toMap() }.orEmpty()

    companion object {
        val Empty = ShirtMap(null, null)
    }
}

const val SOURCE_365 = "365Scores"
const val SOURCE_ESPN = "ESPN"
