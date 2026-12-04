package com.plbox.app.live

import com.plbox.app.data.Alert
import com.plbox.app.model.Clubs
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchState
import com.plbox.app.model.PersonName
import com.plbox.app.model.Side
import java.time.Instant
import java.time.ZoneId

/** Builders for the pure notification tests: Spurs v Fulham, Thu 3 Dec 2026, 20:00 (the recorded match). */
object AlertFixtures {
    val LONDON: ZoneId = ZoneId.of("Europe/London")
    val KICKOFF: Instant = Instant.parse("2026-12-03T20:00:00Z")
    const val SPURS = "6"
    const val FULHAM = "54"

    fun match(
        state: MatchState = MatchState.Live,
        home: Int? = 0,
        away: Int? = 0,
        clock: Int? = 30,
        half: Half? = Half.First,
        homeReds: Int = 0,
        awayReds: Int = 0,
        id: String = "2645324",
        homeId: String = SPURS,
        awayId: String = FULHAM,
        kickoff: Instant = KICKOFF,
        abandoned: Boolean = false,
        suspended: Boolean = false,
    ) = Match(
        id = id, matchweek = 13, kickoff = kickoff, tbc = false, state = state, clockMinutes = clock,
        home = Side(Clubs.get(homeId), home, null, homeReds), away = Side(Clubs.get(awayId), away, null, awayReds),
        venue = "Tottenham Hotspur Stadium", attendance = null, half = half, abandoned = abandoned, suspended = suspended,
    )

    fun name(display: String) = PersonName("", display, display)

    fun goal(club: String, player: String, minute: Int, half: Half = if (minute > 45) Half.Second else Half.First, kind: EventKind = EventKind.Goal, assist: String? = null, id: String = player) =
        MatchEvent("goal:$club:$id:$minute", kind, half, minute, club, id, assist?.let { "a$it" }, player = name(player), other = assist?.let(::name))

    fun card(club: String, player: String?, minute: Int, kind: EventKind, half: Half = if (minute > 45) Half.Second else Half.First) =
        MatchEvent("${kind.name.lowercase()}:$club:$player:$minute", kind, half, minute, club, player, null, player = player?.let(::name))

    fun scope(
        followed: Set<String> = setOf(SPURS),
        main: String? = SPURS,
        belled: Boolean = false,
        muted: Boolean = false,
        rows: Map<Alert, Boolean> = emptyMap(),
    ) = AlertScope(followed, main, belled, muted, rows)
}
