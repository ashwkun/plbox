package com.plbox.app.live

import com.plbox.app.model.Award
import com.plbox.app.model.AwardKind
import com.plbox.app.model.Clubs
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** What the last schedule diff knew about a watched match. */
@Serializable
data class FixtureMark(val kickoff: Long, val tbc: Boolean, val postponed: Boolean)

/**
 * The fixture-change and award alerts (content.md 6.3: Kick-off moved, Time confirmed, Postponed, Rearranged;
 * Player/Manager of the Month), from a diff of the season schedule keyed by matchId, pure. The first diff only
 * records; a new matchweek alone (same instant) is silent.
 */
object FixtureAlerts {

    class Result(val specs: List<AlertSpec>, val marks: Map<String, FixtureMark>)

    fun mark(m: Match) = FixtureMark(m.kickoff.toEpochMilli(), m.tbc, m.state == MatchState.Postponed && !m.abandoned)

    /**
     * [season] is every match of the season (SeasonIndex); [watched] decides which ones alert ([focus] gives the
     * club whose fixtures they are, for the batched "3 Spurs fixtures confirmed").
     */
    fun diff(
        prev: Map<String, FixtureMark>,
        season: List<Match>,
        watched: (Match) -> Boolean,
        focus: (Match) -> String?,
        now: Instant,
        zone: ZoneId,
    ): Result {
        val marks = season.associate { it.id to mark(it) }
        if (prev.isEmpty()) return Result(emptyList(), marks)
        val out = mutableListOf<AlertSpec>()
        val confirmed = mutableListOf<Match>()
        for (m in season) {
            if (!watched(m) || m.started) continue
            val was = prev[m.id] ?: continue
            val wasAt = Instant.ofEpochMilli(was.kickoff)
            val link = "plbox://match/${m.id}"
            val club = focus(m)
            val postponedNow = m.state == MatchState.Postponed && !m.abandoned
            when {
                postponedNow && !was.postponed -> out += AlertSpec(
                    tag = "off:${m.id}", channel = Channels.PREMATCH, title = AlertCopy.postponedTitle(m),
                    text = AlertCopy.postponedText(wasAt, null, zone), matchId = m.id, link = "$link?section=info",
                    icon = club?.let { LargeIcon(it) }, colourClub = club,
                )
                was.postponed && !postponedNow && !m.tbc && m.kickoff.isAfter(now) -> out += AlertSpec(
                    tag = "off:${m.id}", channel = Channels.PREMATCH, title = AlertCopy.rearrangedTitle(m),
                    text = AlertCopy.when_(m.kickoff, false, zone), matchId = m.id, link = "$link?section=preview",
                    icon = club?.let { LargeIcon(it) }, colourClub = club,
                )
                was.tbc && !m.tbc && m.kickoff.isAfter(now) -> confirmed += m
                !was.tbc && !m.tbc && was.kickoff != m.kickoff.toEpochMilli() && m.kickoff.isAfter(now) -> {
                    val close = Duration.between(now, wasAt) <= Duration.ofDays(7)
                    val far = Duration.between(wasAt, m.kickoff) > Duration.ofDays(7)
                    out += if (close && far) {
                        AlertSpec(
                            tag = "off:${m.id}", channel = Channels.PREMATCH, title = AlertCopy.postponedTitle(m),
                            text = AlertCopy.postponedText(wasAt, m.kickoff, zone), matchId = m.id, link = "$link?section=info",
                            icon = club?.let { LargeIcon(it) }, colourClub = club,
                        )
                    } else {
                        AlertSpec(
                            tag = "fx:${m.id}", channel = Channels.PREMATCH, title = AlertCopy.kickoffMovedTitle(m),
                            text = AlertCopy.kickoffMovedText(m.kickoff, wasAt, zone), matchId = m.id, link = "$link?section=preview",
                            icon = club?.let { LargeIcon(it) }, colourClub = club,
                        )
                    }
                }
            }
        }
        if (confirmed.size == 1) {
            val m = confirmed.single()
            val club = focus(m)
            out += AlertSpec(
                tag = "fx:${m.id}", channel = Channels.PREMATCH, title = AlertCopy.timeConfirmedTitle(m),
                text = AlertCopy.when_(m.kickoff, false, zone), matchId = m.id, link = "plbox://match/${m.id}?section=preview",
                icon = club?.let { LargeIcon(it) }, colourClub = club,
            )
        } else if (confirmed.size > 1) {
            val club = confirmed.mapNotNull(focus).groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            val name = club?.let { AlertCopy.name(Clubs.get(it)) }
            val lines = confirmed.sortedBy { it.kickoff }.map { "${AlertCopy.fixture(it)} · ${AlertCopy.when_(it.kickoff, false, zone)}" }
            out += AlertSpec(
                tag = "fx:batch", channel = Channels.PREMATCH,
                title = if (name != null) AlertCopy.timeConfirmedBatch(name, confirmed.size) else "${confirmed.size} fixtures confirmed",
                text = lines.first(), lines = lines, link = club?.let { "plbox://club/$it?section=matches" } ?: "plbox://matches",
                colourClub = club, group = null,
            )
        }
        return Result(out, marks)
    }

    /**
     * New Player/Manager of the Month entries for followed clubs: "Player of the Month · Marmoush" /
     * "Spurs · November". [seen] holds the award keys already known; the first run records them silently.
     */
    fun awards(awards: List<Award>, seen: Set<String>, followed: Set<String>): Pair<List<AlertSpec>, Set<String>> {
        val keys = awards.map(::key).toSet()
        if (seen.isEmpty()) return emptyList<AlertSpec>() to keys
        val fresh = awards.filter { key(it) !in seen && it.clubId != null && it.clubId in followed }
        return fresh.map { a ->
            val kind = if (a.kind == AwardKind.PlayerOfTheMonth) "Player of the Month" else "Manager of the Month"
            val month = a.month.month.getDisplayName(TextStyle.FULL, Locale.UK)
            AlertSpec(
                tag = "award:${a.month}:${a.kind.name}", channel = Channels.NEWS,
                title = AlertCopy.awardTitle(kind, AlertCopy.player(a.name) ?: a.name.display),
                text = AlertCopy.awardText(AlertCopy.name(Clubs.get(a.clubId!!)), month),
                link = if (a.kind == AwardKind.PlayerOfTheMonth) "plbox://player/${a.personId}" else "plbox://club/${a.clubId}",
                icon = LargeIcon(a.clubId, a.personId.takeIf { a.kind == AwardKind.PlayerOfTheMonth }), colourClub = a.clubId, silent = true,
            )
        } to (seen + keys)
    }

    private fun key(a: Award) = "${a.month}:${a.kind.name}:${a.personId}"
}
