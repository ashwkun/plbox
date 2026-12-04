package com.plbox.app.data

import com.plbox.app.data.pl.ContentDto
import com.plbox.app.data.pl.ContentExtrasDto
import com.plbox.app.data.pl.LeaderDto
import com.plbox.app.data.pl.ManagerRowDto
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.Club
import com.plbox.app.model.Clubs
import com.plbox.app.model.Country
import com.plbox.app.model.Leader
import com.plbox.app.model.LeaderStat
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.NewsItem
import com.plbox.app.model.NewsKind
import com.plbox.app.model.PersonName
import com.plbox.app.model.Result
import com.plbox.app.model.Table
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonObject
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

/*
 * Club page data (content.md 2.1, 2.4, 5.3 and A.2, A.3, A.6). Pure derivations live in [ClubLogic] and
 * [NewsLogic] (unit-tested); the League extensions below fetch what they need and cache it in [PageCaches], kept
 * per League so League.kt itself is untouched.
 */

/** A club's state is its focus match's state (content.md 2.1). */
enum class ClubState(val code: String) {
    Quiet("S0"), Next("S1"), MatchDay("S2"), LineupsOut("S3"),
    FirstHalf("S4"), HalfTime("S5"), SecondHalf("S6"),
    JustFinished("S7"), Finished("S8"), Off("S9"),
    /** S0 Close season: no next Premier League match. */
    SeasonOver("S0-close");

    val live get() = this == FirstHalf || this == HalfTime || this == SecondHalf
    val result get() = this == JustFinished || this == Finished
    val matchDay get() = this == MatchDay || this == LineupsOut
}

/**
 * The club's focus (content.md 2.4): the match its page leads with, its state, the bridging matches and an S9 row.
 * [last] is the latest finished match, [next] the next match not called off (null when [match] is it).
 */
data class ClubFocus(
    val match: Match?,
    val state: ClubState,
    val last: Match?,
    val next: Match?,
    val offRow: Match?,
)

/** One table line: STANDINGS overall plus anything derived on top (results removed or added). */
data class TableLine(
    val club: Club,
    val played: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val points: Int,
    val position: Int = 0,
) {
    val goalDifference get() = goalsFor - goalsAgainst

    fun plus(gf: Int, ga: Int, sign: Int = 1): TableLine = copy(
        played = played + sign,
        won = won + if (gf > ga) sign else 0,
        drawn = drawn + if (gf == ga) sign else 0,
        lost = lost + if (gf < ga) sign else 0,
        goalsFor = goalsFor + sign * gf,
        goalsAgainst = goalsAgainst + sign * ga,
        points = points + sign * when { gf > ga -> 3; gf == ga -> 1; else -> 0 },
    )
}

/** The final TableImpact of a result (A.2), worded by [ClubLogic.impactText]. */
data class TableImpact(
    val before: Int,
    val after: Int,
    val points: Int,
    /** Another match that London day is live or still to play. */
    val asItStands: Boolean,
    /** The match day is over (London date passed): the line is dated. */
    val dayEnded: Boolean,
    val date: LocalDate,
)

/** S3 (content.md 5.3): who came into the starting XI and who dropped out since the club's previous match. */
data class XiChanges(val ins: List<com.plbox.app.model.PlayerRef>, val outs: List<com.plbox.app.model.PlayerRef>)

/** Stakes (A.2): positions after a win, draw and defeat, with the qualifier. */
data class Stakes(val win: Int, val draw: Int, val defeat: Int, val qualifier: String?)

object ClubLogic {
    val LONDON: ZoneId = ZoneId.of("Europe/London")

    /**
     * Matches on a placeholder kick-off (content.md 2.2 Time TBC, B31): in any matchweek but 38, the most common
     * kick-off instant while at least 6 of its matches share it. MATCH `tbc` is 0 on these, so it can't be used.
     */
    fun placeholders(season: List<Match>): Set<String> = season.groupBy { it.matchweek }
        .filterKeys { it != 38 }
        .values.flatMap { ms ->
            val shared = ms.groupBy { it.kickoff }.values.maxByOrNull { it.size }
            if (shared != null && shared.size >= 6) shared.filter { it.isUpcoming }.map { it.id } else emptyList()
        }
        .toSet()

    /** XI changes from [before] (the previous match's line-up) to [now], in line order (keeper first). */
    fun xiChanges(now: com.plbox.app.model.Lineup, before: com.plbox.app.model.Lineup): XiChanges {
        val was = before.starters.map { it.ref.id }.toSet()
        val isNow = now.starters.map { it.ref.id }.toSet()
        return XiChanges(
            ins = now.starters.filter { it.ref.id !in was }.map { it.ref },
            outs = before.starters.filter { it.ref.id !in isNow }.map { it.ref },
        )
    }

    /** MATCH carries no full-time instant: a match ends about 115 minutes after kick-off. */
    private val FT_AFTER: Duration = Duration.ofMinutes(115)

    fun ftAt(m: Match): Instant = m.kickoff.plus(FT_AFTER)

    /** The per-match state (content.md 2.1), [lineupsOut] when either side's LINEUPS has 11 players. */
    fun stateOf(m: Match, now: Instant, zone: ZoneId = LONDON, lineupsOut: Boolean = false): ClubState {
        if (m.abandoned) return ClubState.Off
        return when (m.state) {
            MatchState.Live -> if (m.half == com.plbox.app.model.Half.Second) ClubState.SecondHalf else ClubState.FirstHalf
            MatchState.HalfTime -> ClubState.HalfTime
            MatchState.FullTime ->
                if (now.isBefore(ftAt(m).plus(Duration.ofHours(3)))) ClubState.JustFinished else ClubState.Finished
            MatchState.Postponed -> ClubState.Off
            MatchState.Scheduled -> {
                val until = Duration.between(now, m.kickoff)
                val matchDay = m.kickoff.atZone(zone).toLocalDate() == now.atZone(zone).toLocalDate() || until < Duration.ofHours(12)
                when {
                    !now.isBefore(m.kickoff.plus(Duration.ofHours(3))) -> ClubState.Off
                    matchDay && lineupsOut -> ClubState.LineupsOut
                    matchDay -> ClubState.MatchDay
                    until <= Duration.ofDays(7) -> ClubState.Next
                    else -> ClubState.Quiet
                }
            }
        }
    }

    /** Hold end (2.4 rule 3): later of 08:00 the morning after FT and the earlier of FT + 24 h and next KO − 24 h. */
    fun holdEnd(last: Match, next: Match?, zone: ZoneId = LONDON): Instant {
        val ft = ftAt(last)
        val morning = ft.atZone(zone).toLocalDate().plusDays(1).atTime(8, 0).atZone(zone).toInstant()
        val day = ft.plus(Duration.ofHours(24))
        val beforeNext = next?.kickoff?.minus(Duration.ofHours(24))
        val earlier = if (beforeNext != null && beforeNext.isBefore(day)) beforeNext else day
        return if (morning.isAfter(earlier)) morning else earlier
    }

    /** The focus match and the club's state (content.md 2.4), from the club's matches in SeasonIndex. */
    fun focus(
        matches: List<Match>,
        clubId: String,
        now: Instant,
        zone: ZoneId = LONDON,
        lineupsOut: (Match) -> Boolean = { false },
    ): ClubFocus {
        val ms = matches.filter { it.involves(clubId) }.sortedBy { it.kickoff }
        val states = ms.associate { it.id to stateOf(it, now, zone, lineupsOut(it)) }
        fun st(m: Match) = states.getValue(m.id)
        val last = ms.filter { it.isFinished && !it.abandoned }.maxByOrNull { it.kickoff }
        val upcoming = ms.filter { it.isUpcoming && st(it) != ClubState.Off && it.kickoff.isAfter(now.minus(Duration.ofHours(3))) }
        val next = upcoming.firstOrNull()
        val offs = ms.filter {
            st(it) == ClubState.Off && it.kickoff.isAfter(now.minus(Duration.ofHours(24))) &&
                it.kickoff.isBefore(now.plus(Duration.ofDays(7)))
        }
        val offFocus = offs.firstOrNull { o -> next == null || o.kickoff.isBefore(next.kickoff) }

        val rank = listOf(ClubState.SecondHalf, ClubState.HalfTime, ClubState.FirstHalf, ClubState.LineupsOut, ClubState.JustFinished)
        val active = ms.filter { st(it) in rank }.minByOrNull { rank.indexOf(st(it)) }
        val (match, state) = when {
            active != null -> active to st(active)
            next != null && st(next) == ClubState.MatchDay -> next to ClubState.MatchDay
            last != null && st(last) == ClubState.Finished && now.isBefore(holdEnd(last, next, zone)) -> last to ClubState.Finished
            offFocus != null -> offFocus to ClubState.Off
            next != null -> next to st(next)
            else -> null to ClubState.SeasonOver
        }
        return ClubFocus(
            match = match,
            state = state,
            last = last,
            // The match after the focus (the bridge line), never the focus itself.
            next = upcoming.firstOrNull { it.id != match?.id && (match == null || !it.kickoff.isBefore(match.kickoff)) },
            offRow = offs.firstOrNull { it.id != match?.id },
        )
    }

    // ---- Tables (A.2) ----------------------------------------------------------------------------

    fun lines(table: Table): List<TableLine> = table.rows.map {
        val o = it.overall
        TableLine(it.club, o.played, o.won, o.drawn, o.lost, o.goalsFor, o.goalsAgainst, o.points, it.position)
    }

    /** Ranked by points, goal difference, goals for (then name, for a stable order). */
    fun rank(lines: List<TableLine>): List<TableLine> =
        lines.sortedWith(
            compareByDescending<TableLine> { it.points }.thenByDescending { it.goalDifference }
                .thenByDescending { it.goalsFor }.thenBy { it.club.shortName },
        ).mapIndexed { i, l -> l.copy(position = i + 1) }

    /** Per club, the finished matches STANDINGS already counts: its first `played` results by kick-off. */
    fun counted(table: Table, matches: List<Match>): Map<String, Set<String>> = table.rows.associate { row ->
        val done = matches.filter { it.involves(row.club.id) && it.isFinished && !it.abandoned }.sortedBy { it.kickoff }
        row.club.id to done.take(row.overall.played).map { it.id }.toSet()
    }

    private fun score(m: Match, clubId: String): Pair<Int, Int> {
        val h = m.home.score ?: 0
        val a = m.away.score ?: 0
        return if (m.isHome(clubId)) h to a else a to h
    }

    /** TableAt(t): STANDINGS with every counted result of a match that kicked off at or after [t] removed. */
    fun tableAt(table: Table, matches: List<Match>, t: Instant): List<TableLine> {
        val counted = counted(table, matches)
        val byId = matches.associateBy { it.id }
        return rank(lines(table).map { line ->
            counted[line.club.id].orEmpty().mapNotNull(byId::get).filter { !it.kickoff.isBefore(t) }
                .fold(line) { acc, m -> score(m, line.club.id).let { (f, a) -> acc.plus(f, a, -1) } }
        })
    }

    /**
     * TableAt([t]) with every live or finished result that kicked off before [t] and isn't counted yet added at its
     * current score: AsItStands when [t] is far ahead, DayTable when it is the end of a day.
     */
    fun tableThrough(table: Table, matches: List<Match>, t: Instant): List<TableLine> {
        val counted = counted(table, matches)
        val base = tableAt(table, matches, t)
        val extra = matches.filter { (it.isLive || it.isFinished) && !it.abandoned && it.kickoff.isBefore(t) }
        return rank(base.map { line ->
            extra.filter { it.involves(line.club.id) && it.id !in counted[line.club.id].orEmpty() }
                .fold(line) { acc, m -> score(m, line.club.id).let { (f, a) -> acc.plus(f, a) } }
        })
    }

    fun asItStands(table: Table, matches: List<Match>): List<TableLine> = tableThrough(table, matches, Instant.MAX)

    /** The day window's London date (5.2): today, or yesterday until 06:00 when yesterday had matches. */
    fun windowDate(matches: List<Match>, now: Instant, zone: ZoneId = LONDON): LocalDate {
        val local = now.atZone(zone)
        val today = local.toLocalDate()
        val yesterday = today.minusDays(1)
        return if (local.toLocalTime().isBefore(LocalTime.of(6, 0)) && matches.any { it.kickoff.atZone(zone).toLocalDate() == yesterday }) yesterday else today
    }

    fun firstKickoff(matches: List<Match>, date: LocalDate, zone: ZoneId = LONDON): Instant? =
        matches.filter { it.kickoff.atZone(zone).toLocalDate() == date && it.state != MatchState.Postponed }.minOfOrNull { it.kickoff }

    /** Baseline for [date]: TableAt(its first kick-off), or the table as it stood at the end of the day before. */
    fun baseline(table: Table, matches: List<Match>, date: LocalDate, zone: ZoneId = LONDON): List<TableLine> =
        tableAt(table, matches, firstKickoff(matches, date, zone) ?: date.atStartOfDay(zone).toInstant())

    /** Whether [date]'s matches are all over (none live or still to play). */
    fun dayOver(matches: List<Match>, date: LocalDate, zone: ZoneId = LONDON): Boolean =
        matches.none { it.kickoff.atZone(zone).toLocalDate() == date && (it.isLive || it.isUpcoming) }

    /** TableImpact (A.2) of [result] for [clubId]. */
    fun impact(table: Table, matches: List<Match>, result: Match, clubId: String, now: Instant, zone: ZoneId = LONDON): TableImpact? {
        val date = result.kickoff.atZone(zone).toLocalDate()
        val before = baseline(table, matches, date, zone).firstOrNull { it.club.id == clubId } ?: return null
        val end = date.plusDays(1).atStartOfDay(zone).toInstant()
        val after = tableThrough(table, matches, end).firstOrNull { it.club.id == clubId } ?: return null
        val pending = matches.any { it.id != result.id && it.kickoff.atZone(zone).toLocalDate() == date && (it.isLive || it.isUpcoming) }
        val ended = !pending && now.atZone(zone).toLocalDate().isAfter(date)
        return TableImpact(before.position, after.position, after.points, pending, ended, date)
    }

    /** "Up to 7th ▲4 · 21 pts", "· as it stands" while the day goes on, "After Thu 3 Dec: …" once it has ended. */
    fun impactText(i: TableImpact, shortDate: (LocalDate) -> String): String {
        val move = when {
            i.after < i.before -> "Up to ${ordinal(i.after)} ▲${i.before - i.after}"
            i.after > i.before -> "Down to ${ordinal(i.after)} ▼${i.after - i.before}"
            else -> "Stay ${ordinal(i.after)}"
        }
        val line = "$move · ${i.points} pts"
        return when {
            i.dayEnded -> "After ${shortDate(i.date)}: ${line.replaceFirstChar { it.lowercase() }}"
            i.asItStands -> "$line · as it stands"
            else -> line
        }
    }

    /** Stakes (A.2): AsItStands with [focus] set to 1–0, 0–0 and 0–1 from the club's side. Null when all equal. */
    fun stakes(table: Table, matches: List<Match>, focus: Match, clubId: String, now: Instant, zone: ZoneId = LONDON): Stakes? {
        fun position(gf: Int, ga: Int): Int? {
            val home = focus.isHome(clubId)
            val done = focus.copy(
                state = MatchState.FullTime,
                home = focus.home.copy(score = if (home) gf else ga),
                away = focus.away.copy(score = if (home) ga else gf),
            )
            return asItStands(table, matches.map { if (it.id == focus.id) done else it }).firstOrNull { it.club.id == clubId }?.position
        }
        val w = position(1, 0) ?: return null
        val d = position(0, 0) ?: return null
        val l = position(0, 1) ?: return null
        if (w == d && d == l) return null
        val today = now.atZone(zone).toLocalDate()
        val others = matches.filter { it.matchweek == focus.matchweek && it.id != focus.id && it.state != MatchState.Postponed }
        val qualifier = when {
            others.any { it.isUpcoming && it.kickoff.atZone(zone).toLocalDate() == today && !it.kickoff.isBefore(focus.kickoff) } -> "before today's other games"
            others.any { it.isLive } && others.none { it.isUpcoming && !it.kickoff.isBefore(focus.kickoff) } -> "if other results stand"
            others.none { it.isUpcoming || it.isLive } -> null
            else -> "on today's table"
        }
        return Stakes(w, d, l, qualifier)
    }

    fun stakesText(s: Stakes): String =
        "Win → ${ordinal(s.win)} · Draw → ${ordinal(s.draw)} · Defeat → ${ordinal(s.defeat)}" + (s.qualifier?.let { " · $it" } ?: "")

    /** The ±[radius] window around [clubId] (five rows, clamped at the top and bottom of the table). */
    fun around(lines: List<TableLine>, clubId: String, radius: Int = 2): List<TableLine> {
        val i = lines.indexOfFirst { it.club.id == clubId }
        if (i < 0) return emptyList()
        val size = radius * 2 + 1
        val start = (i - radius).coerceIn(0, (lines.size - size).coerceAtLeast(0))
        return lines.subList(start, (start + size).coerceAtMost(lines.size))
    }

    /** The club's last [n] results, oldest first (FormTiles put the newest on the right). */
    fun form(matches: List<Match>, clubId: String, n: Int = 5): List<Match> =
        matches.filter { it.involves(clubId) && it.isFinished && !it.abandoned }.sortedBy { it.kickoff }.takeLast(n)

    fun results(matches: List<Match>, clubId: String): List<Result> = form(matches, clubId).mapNotNull { it.resultFor(clubId) }

    /** "As it stands: 12th ▼1", only when it differs from Baseline. */
    fun asItStandsText(now: Int, baseline: Int): String? = when {
        now < baseline -> "As it stands: ${ordinal(now)} ▲${baseline - now}"
        now > baseline -> "As it stands: ${ordinal(now)} ▼${now - baseline}"
        else -> null
    }

    fun ordinal(n: Int): String {
        val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
        return "$n$suffix"
    }

    /** Manager of [clubId]: the spell with `activelyManaging` = club, else the latest spell at the club. */
    fun manager(rows: List<ManagerRowDto>, clubId: String): Manager? {
        val row = rows.firstOrNull { it.activelyManaging == clubId }
            ?: rows.filter { it.teamManaged?.id == clubId && it.activelyManaging == null }.maxByOrNull { it.dates?.joinedClub.orEmpty() }
            ?: return null
        val name = PlMappers.name(row.name?.first, row.name?.last, row.name?.display)
        return Manager(
            id = row.id,
            name = name,
            since = row.dates?.joinedClub?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() },
            country = row.country?.isoCode?.takeIf { it.isNotBlank() }?.let { Country(it, row.country.country.orEmpty(), row.country.demonym) },
        )
    }
}

data class Manager(val id: String?, val name: PersonName, val since: LocalDate?, val country: Country?)

// ---- News (A.3) ------------------------------------------------------------------------------------

/** A.3 classes. [LineupArticle]: match-specific, published within 10 min of the line-ups (ranks and reads as Team news). */
enum class NewsClass { Highlights, TeamNews, Preview, Report, Reaction, Other, LineupArticle }

/** A CONTENT item with what classification needs. */
data class TaggedNews(
    val item: NewsItem,
    val tags: Set<String>,
    val hasBody: Boolean,
    val hasSummary: Boolean,
    val hotlink: String?,
    val hasLeadMedia: Boolean,
)

data class ClassedNews(
    val item: NewsItem,
    val cls: NewsClass,
    /**
     * Where the row's age counts from: a Highlights or Report item never reads older than the final whistle
     * (max of its date and the match's full time), so a clip dated 21:26 doesn't sit before a 21:52 FT.
     */
    val ageFrom: Instant = item.published,
)

object NewsLogic {
    private val dropTags = setOf(
        "content-type:game", "label:Gaming", "series:gaming", "label:Giveaways", "series:fantasy",
        "label:Fantasy Premier League", "SubtitleTheme - FPL",
    )

    fun read(raw: JsonObject): TaggedNews? {
        val dto = runCatching { PlApi.json.decodeFromJsonElement(ContentDto.serializer(), raw) }.getOrNull() ?: return null
        val extras = runCatching { PlApi.json.decodeFromJsonElement(ContentExtrasDto.serializer(), raw) }.getOrNull()
        val item = PlMappers.news(dto) ?: return null
        return TaggedNews(
            item = item,
            tags = extras?.tags.orEmpty().mapNotNull { it.label }.toSet(),
            hasBody = !extras?.body.isNullOrBlank(),
            hasSummary = !dto.summary.isNullOrBlank() || !dto.description.isNullOrBlank(),
            hotlink = dto.hotlinkUrl,
            hasLeadMedia = dto.leadMedia != null,
        )
    }

    /** Always-drop rules of A.3 (promotions, games, giveaways, FPL, votes, blank titles, shells, test posts). */
    fun dropped(n: TaggedNews): Boolean {
        val title = n.item.title.trim()
        val link = n.hotlink.orEmpty()
        return when {
            title.isBlank() -> true
            n.tags.isEmpty() && (link.contains("utm_campaign=app") || link.contains("play.google.com") || link.contains("apps.apple.com")) -> true
            title.startsWith("Download") -> true
            n.tags.any { it in dropTags } -> true
            title.startsWith("Win ") -> true
            n.tags.any { it.endsWith("-award") } && listOf("Vote", "Pick", "Choose", "Select").any { title.startsWith(it, ignoreCase = true) } -> true
            // Club fan votes ("Vote for your November Goal of the Month") link out to a poll: not news.
            title.startsWith("Vote for", ignoreCase = true) || title.startsWith("Vote:", ignoreCase = true) -> true
            // Test posts that leak into club feeds ("JR testing").
            Regex("^(\\w{1,3} )?test(ing)?$", RegexOption.IGNORE_CASE).matches(title) -> true
            // Live blogs are offered only as the Match centre's own link (A.3).
            title.startsWith("LIVE") || link.endsWith("/blog") -> true
            n.item.kind == NewsKind.Article && !n.hasSummary && link.isBlank() && !n.hasLeadMedia && !n.hasBody -> true
            else -> false
        }
    }

    private fun matchSpecific(n: TaggedNews, m: Match): Boolean =
        m.id in n.item.matchIds && n.item.matchIds.size <= 2 &&
            !n.item.published.isBefore(m.kickoff.minus(Duration.ofDays(7))) && !n.item.published.isAfter(m.kickoff.plus(Duration.ofDays(2)))

    /**
     * When the line-ups first appear, for the Line-up article rule: [lineupsAt] when the caller holds it (COMMENTARY's
     * "lineup" entry), else when the app says they are due (KO − 65 min, the line-ups banner and Today's line).
     */
    fun lineupsAt(match: Match, held: Instant? = null): Instant = held ?: match.kickoff.minus(Duration.ofMinutes(65))

    fun classOf(n: TaggedNews, match: Match?, lineupsAt: Instant? = null): NewsClass {
        val title = n.item.title.lowercase()
        val teamNews = "ClubTeamNews" in n.tags || "franchise:injury-news" in n.tags || "team news" in title
        if (match == null) return if (teamNews) NewsClass.TeamNews else NewsClass.Other
        val specific = matchSpecific(n, match)
        val ft = ClubLogic.ftAt(match)
        // Club-produced reports carry no match reference, only a ".../spurs-vs-fulham-match-report" hotlink; the first
        // copy can land before the estimated FT (21:39 for a 20:00 kick-off), so the window opens at KO + 90.
        val reportLink = n.hotlink?.contains("match-report", ignoreCase = true) == true &&
            !n.item.published.isBefore(match.kickoff.plus(Duration.ofMinutes(90))) && n.item.published.isBefore(ft.plus(Duration.ofHours(6)))
        val xiAt = lineupsAt(match, lineupsAt)
        return when {
            ("Highlights" in n.tags || "label:Match highlights" in n.tags) && match.id in n.item.matchIds -> NewsClass.Highlights
            teamNews -> NewsClass.TeamNews
            match.isFinished && reportLink -> NewsClass.Report
            !specific -> NewsClass.Other
            // A.3 Line-up article ("De Zerbi makes FIVE changes … See Spurs' line-up", 18:54 for line-ups at 18:55).
            Duration.between(xiAt, n.item.published).abs() <= Duration.ofMinutes(10) -> NewsClass.LineupArticle
            n.item.published.isBefore(match.kickoff) -> NewsClass.Preview
            match.isFinished && !n.item.published.isBefore(ft) && n.item.published.isBefore(ft.plus(Duration.ofHours(6))) &&
                ("Match Report" in n.tags || "report" in title) -> NewsClass.Report
            match.isFinished && !n.item.published.isBefore(ft) -> NewsClass.Reaction
            else -> NewsClass.Other
        }
    }

    /**
     * Classify, drop and order a club's news for [state] (5.3): S7/S8 report and reaction first; S2/S3 team news and
     * previews first; otherwise newest first. Duplicate titles keep the newest. Highlights stay classed so the result
     * card can lead with them.
     */
    fun order(
        items: List<TaggedNews>,
        focus: Match?,
        state: ClubState,
        now: Instant? = null,
        /** The focus match's real full time (MOMENTUM period 2's end), else [ClubLogic.ftAt]. */
        fullTime: Instant? = null,
        /** When the focus match's line-ups first appeared, when the caller holds it. */
        lineupsAt: Instant? = null,
    ): List<ClassedNews> {
        // Items dated after the clock (a replay scene, or a feed's scheduled post) are held back until then.
        val titled = items.filterNot(::dropped).filter { now == null || !it.item.published.isAfter(now) }
            .sortedByDescending { it.item.published }
            .distinctBy { it.item.id }
            .distinctBy { it.item.title.lowercase().replace(Regex("[^a-z0-9]"), "") }
            .map { ClassedNews(it.item, classOf(it, focus, lineupsAt)) }
        val ft = focus?.takeIf { it.isFinished }?.let { fullTime ?: ClubLogic.ftAt(it) }
        val kept = sameStory(titled).map { c ->
            if (ft != null && (c.cls == NewsClass.Highlights || c.cls == NewsClass.Report) && c.item.published.isBefore(ft)) c.copy(ageFrom = ft) else c
        }
        val lead: (ClassedNews) -> Int = when {
            state.result -> { c -> when (c.cls) { NewsClass.Highlights -> 0; NewsClass.Report -> 1; NewsClass.Reaction -> 2; else -> 9 } }
            state.matchDay -> { c -> when (c.cls) { NewsClass.TeamNews, NewsClass.LineupArticle -> 0; NewsClass.Preview -> 1; else -> 9 } }
            else -> { _ -> 9 }
        }
        return kept.sortedWith(compareBy<ClassedNews>(lead).thenByDescending { it.item.published })
    }

    /** Capitalised words that are never a story's subject (the competition, awards, all-caps shouting). */
    private val generic = setOf(
        "Premier", "League", "League's", "Matchweek", "Player", "Month", "Goal", "Season", "Cup", "Highlights", "Report", "The", "A",
    )

    /** Club names and their words ("Spurs", "Tottenham", "Hotspur", "Fulham"), never a name token. */
    private val clubWords: Set<String> by lazy {
        Clubs.current.flatMap { c -> (c.name.split(' ') + c.shortName.split(' ')) }.map { it.trim().lowercase() }.filter { it.length > 2 }.toSet() +
            setOf("spurs", "cottagers", "gunners", "toffees", "hammers", "villans", "magpies", "reds", "blues", "wolves", "saints", "hornets")
    }

    /** The capitalised name tokens after a title's first word ("De Zerbi on James Maddison absence" → Zerbi, James, Maddison). */
    internal fun nameTokens(title: String): Set<String> =
        title.split(Regex("[^\\p{L}'’]+")).drop(1)
            .map { it.trim('\'', '’').removeSuffix("'s").removeSuffix("’s") }
            .filter { t ->
                t.length > 1 && t.first().isUpperCase() && t.drop(1).any { it.isLowerCase() } &&
                    t !in generic && t.lowercase() !in clubWords
            }
            .toSet()

    /**
     * One story told twice by two feeds ("De Zerbi on why Maddison missed out" 19:49 and "De Zerbi on James Maddison
     * absence" 19:22): items within 60 min of each other sharing at least 2 name tokens beyond the first word collapse
     * into one, keeping the one with a class, else with an image, else the newer. [items] are newest first.
     */
    internal fun sameStory(items: List<ClassedNews>): List<ClassedNews> {
        val out = ArrayList<ClassedNews>()
        val tokens = HashMap<Long, Set<String>>()
        fun names(c: ClassedNews) = tokens.getOrPut(c.item.id) { nameTokens(c.item.title) }
        fun rank(c: ClassedNews) = (if (c.cls != NewsClass.Other) 2 else 0) + (if (c.item.image != null) 1 else 0)
        items.forEach { c ->
            val twin = out.indexOfFirst { o ->
                Duration.between(o.item.published, c.item.published).abs() <= Duration.ofMinutes(60) &&
                    (names(o) intersect names(c)).size >= 2
            }
            when {
                twin < 0 -> out += c
                // Newest first, so the one already kept is the newer: it stays unless the later one ranks higher.
                rank(c) > rank(out[twin]) -> out[twin] = c
            }
        }
        return out
    }
}

// ---- Fetching -------------------------------------------------------------------------------------

/** One PLAYER_LB sort fetched page by page as far as a caller needed (ClubLeaders, rank chips). */
internal class BoardPages(val rows: List<LeaderDto>, val next: String?, val at: Instant)

internal class PageCaches(clock: () -> Instant) {
    val managers = TtlCache<Unit, List<ManagerRowDto>>(clock) { Duration.ofHours(12) }
    val clubNews = TtlCache<String, List<TaggedNews>>(clock) { Duration.ofMinutes(10) }
    val boards = ConcurrentHashMap<String, BoardPages>()
    val boardLocks = ConcurrentHashMap<String, Mutex>()
    val sheets = TtlCache<String, MatchSheet>(clock) { s -> if (s.final) null else Duration.ofMinutes(2) }
    val careers = TtlCache<String, List<CareerRow>>(clock) { Duration.ofDays(1) }
    val profiles = TtlCache<String, PlayerCore>(clock) { Duration.ofHours(1) }
}

private val pageCaches = WeakHashMap<League, PageCaches>()

internal val League.pages: PageCaches
    get() = synchronized(pageCaches) { pageCaches.getOrPut(this) { PageCaches(clock) } }

/** This season's manager of [clubId] (MANAGERS), or null when the list has none. */
suspend fun League.managerOf(clubId: String, force: Boolean = false): Manager? =
    ClubLogic.manager(pages.managers.get(Unit, force) { api.managers().data }, clubId)

/**
 * PLAYER_LB for [stat] paged with `_next` (100 a page) until [until] holds for the rows so far, or [maxPages] pages.
 * Pages are kept for 30 minutes and shared by every caller, so a second club or player costs nothing.
 */
suspend fun League.board(stat: LeaderStat, maxPages: Int = 6, until: (List<Leader>) -> Boolean): List<Leader> {
    val key = stat.sort
    val lock = pages.boardLocks.getOrPut(key) { Mutex() }
    return lock.withLock {
        var b = pages.boards[key]?.takeIf { Duration.between(it.at, clock()) < Duration.ofMinutes(30) }
        if (b == null) {
            val p = api.leadersPage(stat.sort, 100)
            b = BoardPages(p.data, p.pagination?.next, clock())
        }
        var leaders = PlMappers.leaders(b.rows, stat.key)
        var n = (b.rows.size + 99) / 100
        while (!until(leaders) && b!!.next != null && n < maxPages) {
            val p = runCatching { api.leadersPage(stat.sort, 100, b.next) }.getOrNull() ?: break
            b = BoardPages(b.rows + p.data, p.pagination?.next, b.at)
            leaders = PlMappers.leaders(b.rows, stat.key)
            n++
        }
        pages.boards[key] = b!!
        leaders
    }
}

/** The club's leader for [stat] (ClubLeaders, A.2): its first row in PLAYER_LB; null when on 0 or not found. */
suspend fun League.clubLeader(clubId: String, stat: LeaderStat): Leader? =
    board(stat) { rows -> rows.any { it.player.clubId == clubId } || rows.lastOrNull()?.value == 0.0 }
        .firstOrNull { it.player.clubId == clubId }?.takeIf { it.value > 0.0 }

/** A player's rank for [stat] within the top [within] (rank chips, 3.7). */
suspend fun League.playerRank(playerId: String, stat: LeaderStat, within: Int = 100): Leader? =
    board(stat, maxPages = (within + 99) / 100) { rows -> rows.any { it.player.id == playerId } }
        .firstOrNull { it.player.id == playerId }?.takeIf { it.value > 0.0 && it.rank <= within }

/**
 * News for a club page: the club's text feed (club-produced, newest first), its video feed and, while a match is the
 * focus, that match's feed (reports, reaction, highlights). Raw; order with [NewsLogic.order].
 */
suspend fun League.clubNews(clubId: String, matchId: String?, force: Boolean = false): List<TaggedNews> = coroutineScope {
    val text = async { runCatching { pages.clubNews.get("text|$clubId", force) { api.content(20, "SDP_FOOTBALL_TEAM:$clubId").content.mapNotNull(NewsLogic::read) } } }
    val video = async { runCatching { pages.clubNews.get("video|$clubId", force) { api.content(10, "SDP_FOOTBALL_TEAM:$clubId", "video").content.mapNotNull(NewsLogic::read) } } }
    val match = async {
        if (matchId == null) kotlin.Result.success(emptyList<TaggedNews>())
        else runCatching { pages.clubNews.get("match|$matchId", force) { api.content(12, "SDP_FOOTBALL_MATCH:$matchId").content.mapNotNull(NewsLogic::read) } }
    }
    val t = text.await()
    val v = video.await()
    // Both club feeds failing is an error the section shows; a missing match feed is not.
    if (t.isFailure && v.isFailure) throw t.exceptionOrNull()!!
    t.getOrDefault(emptyList()) + v.getOrDefault(emptyList()) + match.await().getOrDefault(emptyList())
}

/** Season path (3.6): the club's position after each settled matchweek, from MW_STANDINGS(1…N). */
suspend fun League.seasonPath(clubId: String, settledThrough: Int): List<Pair<Int, Int>> = coroutineScope {
    val gate = Semaphore(4)
    (1..settledThrough).map { n ->
        async {
            gate.withPermit {
                runCatching { standingsAfter(n) }.getOrNull()?.rows?.firstOrNull { it.club.id == clubId }?.let { n to it.position }
            }
        }
    }.awaitAll().filterNotNull()
}

/** The matchweeks whose every match is finished (or off), in order: the Season path's x axis. */
fun settledThrough(matches: List<Match>): Int {
    val byWeek = matches.filter { it.matchweek > 0 }.groupBy { it.matchweek }
    var n = 0
    for (w in byWeek.keys.sorted()) {
        if (byWeek.getValue(w).all { it.isFinished || it.state == MatchState.Postponed || it.abandoned }) n = w else break
    }
    return n
}

/** Clubs.get for a PL team id only (career rows and leaderboards can name non-PL ids). */
fun plClub(id: String?): Club? = id?.let { i -> Clubs.current.firstOrNull { it.id == i } }

/** CLUB_STATS: the club's season numbers (goals, possession, pass accuracy, shots…). */
suspend fun League.clubStats(clubId: String): com.plbox.app.model.SeasonStats? =
    api.teamStats(clubId).numbers.takeIf { it.isNotEmpty() }?.let { com.plbox.app.model.SeasonStats(it) }
