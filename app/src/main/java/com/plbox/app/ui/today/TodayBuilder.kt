package com.plbox.app.ui.today

import com.plbox.app.model.Clubs
import com.plbox.app.model.Half
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchPeriod
import com.plbox.app.model.MatchState
import com.plbox.app.model.Result
import com.plbox.app.model.StandingRow
import com.plbox.app.model.Table
import com.plbox.app.model.atLeastMinute
import com.plbox.app.ui.Format
import com.plbox.app.ui.today.TodayRules.Sec
import com.plbox.app.data.TableModes
import com.plbox.app.data.frame
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Picks each followed club's focus match, the card order and the no-club hero (content.md §2.4). */
internal class FocusPicker(
    private val all: List<Match>,
    table: Table?,
    private val now: Instant,
    private val zone: ZoneId,
    private val xi: Map<String, XiOut>,
    private val periods: Map<String, List<MatchPeriod>>,
) {
    private val positions = table?.rows.orEmpty().associate { it.club.id to it.position }

    fun ftAt(m: Match): Instant = TodayRules.fullTimeAt(m, periods[m.id]?.filter { it.id >= 2 }?.mapNotNull { it.end }?.maxOrNull())

    fun phase(m: Match): Phase = TodayRules.phaseOf(m, now, xi[m.id], if (m.isFinished) ftAt(m) else null, zone)

    /** The club's next match that isn't called off, from now (a delayed match still counts until KO + 3 h). */
    fun next(clubId: String): Match? = all.filter { it.involves(clubId) && !it.started && it.state != MatchState.Postponed }
        .filter { phase(it) != Phase.NotPlayed }.minByOrNull { it.kickoff }

    fun last(clubId: String): Match? = all.filter { it.involves(clubId) && it.isFinished }.maxByOrNull { it.kickoff }

    fun focus(clubId: String): Focus? {
        val ms = all.filter { it.involves(clubId) }.sortedBy { it.kickoff }
        val phases = ms.associateWith(::phase)
        phases.entries.firstOrNull { it.value in setOf(Phase.S3, Phase.S4, Phase.S5, Phase.S6, Phase.S7) }?.let { return Focus(clubId, it.key, it.value) }
        phases.entries.firstOrNull { it.value == Phase.S2 }?.let { return Focus(clubId, it.key, it.value) }
        val next = next(clubId)
        val last = last(clubId)
        if (last != null && now.isBefore(TodayRules.holdEnd(ftAt(last), next?.kickoff, zone))) return Focus(clubId, last, Phase.S8)
        phases.entries.firstOrNull { (m, p) ->
            (p == Phase.Postponed || p == Phase.Abandoned) && m.kickoff.isAfter(now.minus(Duration.ofHours(24))) &&
                m.kickoff.isBefore(now.plus(Duration.ofDays(7))) && (next == null || m.kickoff.isBefore(next.kickoff))
        }?.let { return Focus(clubId, it.key, it.value) }
        return next?.let { Focus(clubId, it, phases[it] ?: phase(it)) }
    }

    /** Several followed clubs: main first in S2–S7/S9; others by tier then kick-off; one may go above the main club. */
    fun ordered(byClub: Map<String, Focus?>, main: String?): List<Focus> {
        val list = byClub.values.filterNotNull().groupBy { it.match.id }.map { (_, fs) ->
            fs.firstOrNull { it.clubId == main } ?: fs.firstOrNull { it.clubId == it.match.home.club.id } ?: fs.first()
        }
        val mine = list.firstOrNull { it.clubId == main }
        val others = list.filter { it !== mine }.sortedWith(compareBy({ it.phase.tier }, { it.match.kickoff }))
        if (mine == null) return others
        if (mine.phase.matchDay) return listOf(mine) + others
        val above = others.firstOrNull()?.takeIf { it.phase.tier < mine.phase.tier }
        return listOfNotNull(above, mine) + others.filter { it !== above }
    }

    private fun combined(m: Match) = (positions[m.home.club.id] ?: 20) + (positions[m.away.club.id] ?: 20)

    /** No followed club: live lowest combined position; finished under 3 h; else the next round's unplayed. */
    fun hero(): Focus? {
        all.filter { it.isLive }.minByOrNull(::combined)?.let { return Focus(null, it, phase(it)) }
        all.filter { it.isFinished && phase(it) == Phase.S7 }.minByOrNull(::combined)?.let { return Focus(null, it, Phase.S7) }
        val rounds = TodayRules.rounds(all)
        val round = TodayRules.nextRound(rounds, now.atZone(LONDON).toLocalDate()) ?: return null
        val pick = round.matches.filter { !it.started && it.state != MatchState.Postponed && phase(it) != Phase.NotPlayed }
            .minWithOrNull(compareBy<Match>({ if (positions.isEmpty()) 0 else combined(it) }, { it.kickoff }, { it.home.club.shortName }))
            ?: return null
        return Focus(null, pick, phase(pick))
    }
}

/** Assembles [TodayUi] from the loaded data (content.md §3). Pure apart from reading [now]. */
internal class TodayBuilder(private val c: TodayCore, extras: TodayExtras?, private val now: Instant, private val zone: ZoneId) {
    /** Extras without CONTENT items dated after now (a replay scene reads today's live feeds; a clock skew). */
    private val e = extras?.let { x ->
        val past = { t: com.plbox.app.data.TaggedItem -> !t.item.published.isAfter(now.plusSeconds(300)) }
        x.copy(clubNews = x.clubNews.filter(past), matchNews = x.matchNews.mapValues { it.value.filter(past) }, highlights = x.highlights.filterValues(past))
    }
    /**
     * A5: each live focus match with its clock moved up to the newest minute of the current half the card already
     * shows (the Now line, scorers and cards, key events): MATCH's clock lags COMMENTARY and EVENTS by up to a
     * minute, and the header must never read earlier than an event under it (Principle 9). The same objects go
     * into [all], so the strip's chip and the A/T live chips read one minute. HT and FT are untouched.
     */
    private val clocked: Map<String, Match> =
        c.focus.map { it.match }.filter { it.state == MatchState.Live }.associate { it.id to clocked(it) }
    private val all = c.all.map { clocked[it.id] ?: it }
    private val rows = c.table?.rows.orEmpty()
    private val settings = c.settings
    private val followed = settings.followed
    private val main = settings.main
    private val noFollow = followed.isEmpty()
    private val picker = FocusPicker(all, c.table, now, zone, c.xi, c.periods)
    private val rounds = TodayRules.rounds(all)
    private val londonToday = now.atZone(LONDON).toLocalDate()
    private val windowDate = TodayRules.windowDate(all, now)
    private val rowOf = rows.associateBy { it.club.id }
    private val seasonStart = rows.isEmpty() || rows.all { it.overall.played == 0 }
    private val baseline by lazy { TodayRules.baseline(rows, all, now) }
    private val ais by lazy { TodayRules.asItStands(rows, all) }
    private val phases = HashMap<String, Phase>()
    private fun phase(m: Match) = phases.getOrPut(m.id) { picker.phase(m) }
    private fun london(m: Match) = Format.date(m.kickoff, LONDON)

    fun build(updatedAt: Instant?): TodayUi {
        val focus = c.focus.map { f -> clocked[f.match.id]?.let { f.copy(match = it) } ?: f }
        val full = focus.filter { noFollow || it.clubId == main || it.phase.matchDay }
        val fIds = full.map { it.match.id }.toSet()
        val live = liveRows(fIds, focus.filter { it !in full }.map { it.match.id }.toSet())
        val window = TodayRules.windowOpen(all, now, live.isNotEmpty())
        val first = full.firstOrNull()?.phase
        val mainFocus = focus.firstOrNull { it.clubId == main }
        val closeSeason = !noFollow && main != null && mainFocus == null
        val compact = live.isNotEmpty() && first in setOf(Phase.S0, Phase.S1, Phase.S8)

        val cards = full.mapIndexed { i, f ->
            val above = full.getOrNull(i - 1)
            val form = when {
                f.phase.live && i > 0 && (above?.phase?.live == true || (above?.clubId == main && above?.phase in setOf(Phase.S2, Phase.S3))) -> CardForm.LiveCompact
                compact && i == 0 -> CardForm.Strip
                f.phase in setOf(Phase.S0, Phase.S1, Phase.S8) && live.isNotEmpty() && i > 0 -> CardForm.Strip
                else -> CardForm.Full
            }
            card(f, form)
        }
        val offRows = full.mapNotNull { f -> f.clubId?.let { offRow(it, f.match) } }

        val sections = ArrayList<TodaySection>()
        val order = TodayRules.order(first, window, closeSeason).toMutableList()
        val award = awardSection()
        if (award != null && award.second && first in setOf(Phase.S0, Phase.S1, Phase.S8, Phase.Postponed, Phase.Abandoned) && Sec.P in order) {
            order.remove(Sec.P)
            order.add(order.indexOf(Sec.O) + 1, Sec.P)
        }
        val aSection = if (noFollow) null else asItStandsSection(fIds)
        val shown = HashSet(fIds).apply { if (Sec.L in order) addAll(live.map { it.match.id }) }
        rail()?.let { sections += it }
        for (s in order) {
            when (s) {
                Sec.F -> sections += FocusSection(cards, offRows, chooseClub = noFollow)
                Sec.O -> otherClubs(focus.filter { it !in full }).takeIf { it.rows.isNotEmpty() }?.let { sections += it; shown += it.rows.mapNotNull { r -> r.matchId } }
                Sec.B -> bigGames(shown)?.let { sections += it; shown += it.items.map { b -> b.match.id } }
                Sec.Y -> todayMatches(shown)?.let { sections += it; shown += it.matches.map { m -> m.id } }
                Sec.L -> if (live.isNotEmpty()) sections += LiveSection(live.take(6 + live.count { it.tag == FOLLOWED }), (live.size - 6 - live.count { it.tag == FOLLOWED }).coerceAtLeast(0))
                Sec.A -> aSection?.let { sections += it }
                Sec.D -> results(shown, first)?.let { sections += it; shown += it.groups.flatMap { g -> g.rows.map { r -> r.match.id } } }
                Sec.C -> coming(first, full.firstOrNull(), window, shown)?.let { sections += it }
                Sec.T -> if (aSection == null) tableSnapshot(mainFocus)?.let { sections += it }
                Sec.N -> if (!noFollow) clubNews(first, mainFocus)?.let { sections += it }
                Sec.M -> matchReading(first, full.firstOrNull())?.let { sections += it }
                Sec.W -> if (!noFollow && first == Phase.S0 && !closeSeason) squadWatch()?.let { sections += it }
                Sec.P -> award?.first?.let { sections += it }
                Sec.G -> boot()?.let { sections += it }
            }
        }
        sections += FooterSection(listOfNotNull(updatedAt?.let { "Updated ${Format.time(it, zone)}" }, "Data: Premier League").joinToString(" · "))
        return TodayUi(sections, updatedAt, main?.let(Clubs::get))
    }

    // ---- B: big games ----------------------------------------------------------------------------------

    /**
     * This matchweek's big games (the round containing today, else the next): not shown above, not postponed,
     * finished ones only on their own day; live first, then to come by kick-off, then today's results; three at most.
     */
    private fun bigGames(shown: Set<String>): BigGamesSection? {
        val today = Format.date(now, zone)
        val round = TodayRules.roundFor(rounds, londonToday)?.takeIf { it.contains(londonToday) }
            ?: TodayRules.nextRound(rounds, londonToday) ?: return null
        fun pos(id: String): Int? = if (seasonStart) null else rowOf[id]?.position
        fun caption(id: String): String? = if (seasonStart) null else rowOf[id]?.let { "${Format.ordinal(it.position)} · ${it.overall.points} pts" }
        val items = round.matches
            .filter { it.id !in shown && it.state != MatchState.Postponed }
            .filter { !(it.isFinished || it.abandoned) || Format.date(it.kickoff, zone) == today }
            .mapNotNull { m -> com.plbox.app.ui.components.BigGames.label(m, ::pos)?.let { BigGameItem(m, it, caption(m.home.club.id), caption(m.away.club.id)) } }
            .sortedWith(compareBy({ b -> if (b.match.isLive || b.match.state == MatchState.HalfTime) 0 else if (b.match.isFinished || b.match.abandoned) 2 else 1 }, { b -> b.match.kickoff }))
            .take(3)
        return items.takeIf { it.isNotEmpty() }?.let { BigGamesSection(it) }
    }

    // ---- Y: today's matches -----------------------------------------------------------------------

    /** Every match on today's date in the device zone (live, to come, finished), kick-off order, none shown above. */
    private fun todayMatches(shown: Set<String>): TodayMatchesSection? {
        val today = Format.date(now, zone)
        val list = all.filter { Format.date(it.kickoff, zone) == today && it.id !in shown }.sortedBy { it.kickoff }
        return if (list.isEmpty()) null else TodayMatchesSection(list)
    }

    // ---- R: the games row (§3.1) ------------------------------------------------------------------

    /**
     * The round containing today, else the next round with unplayed matches, else the last round; with the
     * previous round in front while the current one has not started, so the left of the row holds the latest
     * results. Notices go straight after the latest result. Where the row opens:
     * - no live match: on the latest finished match, so the first card is the last result;
     * - one live match: on it;
     * - several: on the latest three (the first of them, or the third from the last live one), since about 2.9
     *   cards fit on the screen.
     */
    private fun rail(): RailSection? {
        val current = TodayRules.roundFor(rounds, londonToday)?.takeIf { it.contains(londonToday) }
            ?: TodayRules.nextRound(rounds, londonToday) ?: rounds.lastOrNull() ?: return null
        val previous = rounds.getOrNull(rounds.indexOf(current) - 1)?.takeIf { current.matches.none { it.started } }
        val matches = (previous?.matches.orEmpty() + current.matches).sortedBy { it.kickoff }
        if (matches.isEmpty()) return null
        val today = Format.date(now, zone)
        val tiles = matches.map { m -> RailMatch(m, railStatus(m, today), followed = followed.any(m::involves)) }
        val notices = buildList {
            TodayRules.breakUntil(all, londonToday)?.let { add(RailNotice("International break", "Back ${Format.shortDate(it)}", "N:break")) }
            if (TodayRules.nextRound(rounds, londonToday) == null) add(RailNotice("Season over", "New fixtures to come", "N:season"))
        }
        val lastDone = tiles.indexOfLast { it.match.isFinished }
        val split = lastDone + 1
        val items = tiles.subList(0, split) + notices + tiles.subList(split, tiles.size)
        val live = tiles.indices.filter { tiles[it].match.isLive }
        val anchorTile = when {
            live.size == 1 -> live.first()
            live.size > 1 -> maxOf(live.first(), live.last() - 2)
            else -> lastDone.coerceAtLeast(0)
        }
        val anchor = if (anchorTile >= split) anchorTile + notices.size else anchorTile
        return RailSection(current.matchweek, items, anchor)
    }

    /** "FT", "67'", "HT", "Stopped 67'", "Postponed", "Abandoned"; before kick-off "15:00" today, "Sat 15:00" this week, else "Sat 5 Dec". */
    private fun railStatus(m: Match, today: LocalDate): String = when {
        m.abandoned -> "Abandoned"
        m.state == MatchState.Postponed -> "Postponed"
        m.suspended -> m.stoppedAt?.let { "Stopped $it" } ?: "Stopped"
        m.isLive -> m.clockLabel ?: "Live"
        m.isFinished -> "FT"
        else -> {
            val day = Format.date(m.kickoff, zone)
            val days = java.time.temporal.ChronoUnit.DAYS.between(today, day)
            when {
                days !in 0..6 -> Format.shortDate(day)
                m.tbc -> "${Format.weekday(day)} · TBC"
                days == 0L -> Format.time(m.kickoff, zone)
                else -> "${Format.weekday(day)} ${Format.time(m.kickoff, zone)}"
            }
        }
    }

    // ---- F ---------------------------------------------------------------------------------------

    private fun posLine(r: StandingRow?): String? =
        if (r == null || seasonStart || r.overall.played == 0) null else "${Format.ordinal(r.position)} · ${r.overall.points} pts"

    private fun formOf(clubId: String): List<Result> = if (seasonStart) emptyList() else rowOf[clubId]?.form.orEmpty().takeLast(5)

    private fun events(m: Match): List<MatchEvent> = (c.details[m.id]?.events ?: c.events[m.id]).orEmpty()

    /** [m] moved up to the newest minute of its current half among its events and its Now line's entry (A5). */
    private fun clocked(m: Match): Match {
        val half = TodayRules.half(m)
        val ev = events(m)
        val com = (c.commentary[m.id] ?: c.details[m.id]?.commentary).orEmpty()
        val entry = TodayFacts.nowEntry(m, ev, com, c.periods[m.id].orEmpty(), now, TodayRules.lateAndClose(m))
        val newest = listOfNotNull(
            ev.filter { it.half == half }.maxOfOrNull { it.minute },
            entry?.let { TodayFacts.minuteOf(it.time) }?.takeIf { it.first == half }?.second,
        ).maxOrNull() ?: return m
        return m.atLeastMinute(half, newest)
    }

    private fun scorerLine(m: Match, clubId: String, ev: List<MatchEvent>): String? =
        (listOfNotNull(TodayFacts.scorers(ev, clubId)) + TodayFacts.reds(ev, clubId)).joinToString(" · ").ifEmpty { null }

    /** A results row's scorer entries, then its reds, for the row to fit as "+n" (A10). */
    private fun scorerEntries(clubId: String, ev: List<MatchEvent>): List<String> =
        TodayFacts.scorerEntries(ev, clubId) + TodayFacts.reds(ev, clubId)

    /** The club's top scorer for the key-player zone (pre-match), hidden while he has 0 goals. */
    private fun topScorer(clubId: String): KeyPlayer? {
        val l = e?.scorers?.byClub?.get(clubId)?.takeIf { it.value > 0 } ?: return null
        val fpl = e.fpl?.byPl?.get(l.player.id)
        val caption = when (fpl?.status) {
            "i" -> "Injured"
            "s" -> "Suspended"
            "d" -> fpl.chance?.let { "Doubtful $it%" } ?: "Doubtful"
            else -> null
        }
        return KeyPlayer(l.player.id, l.player.name.brief, l.value.toInt().toString(), Glyph.Ball, caption, l.player.shirt)
    }

    /**
     * S1/S2 key-player line (§3.4, A2): "Top scorer · Maddison · 3 goals", plus " · doubtful 75%" or " · out" when
     * FPL flags him, with his face. Hidden while his total is 0.
     */
    private fun keyPlayerLine(clubId: String): FactLine? {
        val l = e?.scorers?.byClub?.get(clubId)?.takeIf { it.value > 0 } ?: return null
        val n = l.value.toInt()
        val fpl = e.fpl?.byPl?.get(l.player.id)
        val mark = when (fpl?.status) {
            "i", "s", "n" -> " · out"
            "d" -> fpl.chance?.let { " · doubtful $it%" } ?: " · doubtful"
            else -> ""
        }
        val name = l.player.name.surname
        val text = "Top scorer · $name · $n goal${if (n == 1) "" else "s"}$mark"
        return FactLine(LineKind.KeyPlayer, text, faces = listOf(Face(l.player.id, clubId, l.player.shirt, text)))
    }

    /** The no-club pre-match hero's key players (A2): "Top scorers · Schade 4 · Haaland 11", home first; hidden at 0. */
    private fun keyPlayersLine(m: Match): FactLine? {
        val ls = listOf(m.home.club.id, m.away.club.id).mapNotNull { id -> e?.scorers?.byClub?.get(id)?.takeIf { it.value > 0 }?.let { id to it } }
        if (ls.isEmpty()) return null
        val faces = ls.map { (id, l) -> Face(l.player.id, id, l.player.shirt, "${l.player.name.surname} ${l.value.toInt()}") }
        val label = if (faces.size == 1) "Top scorer" else "Top scorers"
        return FactLine(LineKind.KeyPlayer, (listOf(label) + faces.map { it.label }).joinToString(" · "), faces = faces)
    }

    private fun latestScorer(ev: List<MatchEvent>, clubId: String): KeyPlayer? =
        ev.filter { it.isGoal && it.kind != com.plbox.app.model.EventKind.OwnGoal && it.clubId == clubId && it.playerId != null }
            .sortedWith(compareBy({ it.half }, { it.minute })).lastOrNull()
            ?.let { KeyPlayer(it.playerId!!, it.player?.brief ?: return null) }

    /**
     * Live and half-time key-player zones (§3.4): the followed side's latest scorer, with the opponent's latest
     * scorer beside him so the two panels stay balanced. Until the followed side scores, the zone collapses on
     * both panels (no lone opponent cut-out over an empty panel). The no-club hero shows whichever side scored.
     */
    private fun liveScorers(ev: List<MatchEvent>, homeId: String, awayId: String, club: String?): Pair<KeyPlayer?, KeyPlayer?> {
        if (club != null) return (if (club == homeId) latestScorer(ev, homeId) else null) to (if (club == awayId) latestScorer(ev, awayId) else null)
        return latestScorer(ev, homeId) to latestScorer(ev, awayId)
    }

    private fun card(f: Focus, form: CardForm): FocusCardUi {
        val m = f.match
        val club = f.clubId
        val p = f.phase
        val d = c.details[m.id]
        val ev = events(m)
        val home = m.home.club
        val away = m.away.club
        val us = club?.let { m.sideOf(it)?.club }
        val them = club?.let { m.opponentOf(it).club }
        val lines = ArrayList<FactLine>()
        var lead = Lead.None
        var status: String? = null
        var detail: String? = null
        var eyebrow: String? = null
        var hLine = posLine(rowOf[home.id])
        var aLine = posLine(rowOf[away.id])
        var hForm = formOf(home.id)
        var aForm = formOf(away.id)
        // Key-player zones show the followed side only (§3.4): the opponent's zone is always empty on a followed
        // club's card. The no-club hero keeps both sides.
        var hPlayer: KeyPlayer? = if (club == null || club == home.id) topScorer(home.id) else null
        var aPlayer: KeyPlayer? = if (club == null || club == away.id) topScorer(away.id) else null
        var highlights: HighlightsUi? = null
        var added: String? = null
        var pre: PreMatchUi? = null
        var playerTile: PlayerTileUi? = null
        var impactParts: TodayRules.Impact? = null
        val fpl = e?.fpl
        val matchNo = club?.let { id -> all.count { it.involves(id) && !it.kickoff.isAfter(m.kickoff) } } ?: 0

        // S1: team news, the key player, the ban line. S2: ours, theirs, then the key player (before Stakes). The
        // no-club hero has no team news: its "Top scorers" line sits after the kick-off and ground lines (A2).
        fun clubLines(includeBan: Boolean) {
            if (club == null) {
                if (p.preMatch) keyPlayersLine(m)?.let { lines += it }
                return
            }
            if (us == null || them == null) return
            val names = e?.names.orEmpty()
            val ours = fpl?.let { TodayFacts.teamNews(it, club, matchNo) }
            if (fpl != null && ours != null) {
                lines += FactLine(LineKind.TeamNews, (if (p == Phase.S2 || p == Phase.S3) "${us.shortName} · " else "") + TodayFacts.teamNewsLine(ours, ban = includeBan, names = names))
                if (p == Phase.S2 || p == Phase.S3) {
                    val theirs = TodayFacts.teamNews(fpl, them.id, matchNo)
                    val line = TodayFacts.teamNewsLine(theirs, ban = false, outAndSuspendedOnly = true, names = names)
                    lines += FactLine(LineKind.TheirNews, "${them.shortName} · $line")
                }
            }
            if (p == Phase.S1 || p == Phase.S2) keyPlayerLine(club)?.let { lines += it }
            if (p == Phase.S1 && ours != null) TodayFacts.banWarnings(ours, names).forEach { lines += FactLine(LineKind.Ban, it) }
        }
        fun stakes() {
            if (club == null || seasonStart) return
            val round = rounds.firstOrNull { r -> r.matches.any { it.id == m.id } }?.matches ?: all.filter { it.matchweek == m.matchweek }
            TodayRules.stakes(rows, all, m, club, round, now)?.let { lines += FactLine(LineKind.Stakes, it) }
        }
        fun nextLine() {
            if (club == null) return
            picker.next(club)?.takeIf { it.id != m.id }?.let { lines += FactLine(LineKind.Next, TodayRules.nextLine(it, club, zone)) }
        }
        fun impact() {
            if (club == null) return
            val day = london(m)
            val dayMatches = all.filter { london(it) == day && it.state != MatchState.Postponed }
            val dayOpen = dayMatches.any { !it.isFinished && !it.abandoned }
            val first = dayMatches.minOfOrNull { it.kickoff } ?: m.kickoff
            val base = TodayRules.tableAt(rows, all, first)
            val after = if (!dayOpen && day.isBefore(windowDate)) TodayRules.tableAt(rows, all, day.plusDays(1).atStartOfDay(LONDON).toInstant()) else ais
            val ended = if (!dayOpen && p == Phase.S8 && day.isBefore(londonToday)) day else null
            TodayRules.tableImpact(after, base, club, dayOpen, ended)?.let { lines += FactLine(LineKind.Impact, it, strong = true) }
            impactParts = TodayRules.tableImpactParts(after, base, club, dayOpen, ended)
        }
        fun resultLines() {
            highlights = e?.highlights?.get(m.id)?.let { HighlightsUi("Highlights · ${home.shortName} ${Format.score(m)} ${away.shortName}", it.link ?: it.item.url, it.item.image) }
            hLine = scorerLine(m, home.id, ev)
            aLine = scorerLine(m, away.id, ev)
            hForm = emptyList(); aForm = emptyList()
            // Key player: the followed side's top performer (FPL), else its scorer with most goals.
            val side = club ?: listOf(m.home, m.away).maxByOrNull { it.score ?: 0 }?.club?.id
            val fix = e?.fixtures?.firstOrNull { it.matchId == m.id }
            val perf = if (fix != null && fpl != null && side != null) {
                val sheet = (m.opponentOf(side).score ?: 1) == 0
                TodayFacts.topPerformer(fix, fpl, side, sheet)
            } else null
            // E1: in S7 the followed side's top-rated player leads line 7 ("Top rated: Bergvall 7.5 · 365Scores").
            val rated = if (p == Phase.S7 && club != null) e?.enrich?.get(m.id)?.ratings?.top(club == home.id) else null
            val player = rated?.let { ratedPlate(it) } ?: perf?.let { performerPlate(it, fix, ev, m) } ?: side?.let { mostGoals(ev, it) }
            // The other panel: on the no-club hero that side's scorer with most goals, surname only (its scorer
            // line has the minutes); a followed club's card never shows the opponent's player.
            val other = side?.let { if (it == home.id) away.id else home.id }
            val otherPlayer = if (club == null) other?.let { mostGoals(ev, it) } else null
            hPlayer = if (side == home.id) player else otherPlayer
            aPlayer = if (side == away.id) player else otherPlayer
            // §3.4 S7 line 7 (A4): "Top performer · 1 goal · FPL bonus 1 (provisional)", after TableImpact, the ban
            // and Off injured lines, before xG; the name only when the plate above doesn't carry it. E1's rated path
            // is unchanged: its plate keeps "Top rated · 7.5 · 365Scores", and the FPL line still shows below it,
            // unless E1 itself takes line 7 (a rated player without a PL id).
            val perfLine = if (perf != null) FactLine(LineKind.Performer, performerLine(perf, fix, named = player?.id != perf.plId)) else null
            playerTile = when {
                rated?.plId != null -> PlayerTileUi(rated.plId, side, rated.shirt, "Top rated", rated.name, TodayEnrich.ratingDetail(rated))
                perf != null -> PlayerTileUi(
                    perf.plId, side, null, "Top performer", surnameFor(perf.plId, perf.name, ev, m),
                    listOfNotNull(
                        perf.reason.takeIf { it.isNotBlank() },
                        perf.bonus?.takeIf { it > 0 }?.let { "FPL bonus $it" + if (fix?.finished != true) " (provisional)" else "" },
                    ).joinToString(" · ").ifEmpty { null },
                )
                player != null -> PlayerTileUi(player.id, side, player.shirt, "Top scorer", player.surname, null)
                else -> null
            }
            if (club != null) {
                impact()
                TodayFacts.banLines(ev, club, fpl, matchNo, picker.next(club), ev.filter { it.isRed }).forEach { lines += FactLine(LineKind.Ban, it) }
                injuries(d, club)?.let { lines += FactLine(LineKind.Injury, it) }
                if (rated != null && rated.plId == null) lines += FactLine(LineKind.Performer, TodayEnrich.topRatedLine(rated))
                else perfLine?.let { lines += it }
            } else perfLine?.let { lines += it }
            if (p == Phase.S7) xg(d)?.let { lines += FactLine(LineKind.Stats, it) }
            nextLine()
        }

        when (p) {
            Phase.S0 -> {
                if (club == null) keyPlayersLine(m)?.let { lines += it }
                eyebrow = when {
                    TodayRules.breakUntil(all, londonToday) != null -> "International break"
                    club != null && noMatchThisRound(club) -> "No Premier League match this round"
                    else -> null
                }
                status = TodayRules.when_(m, zone)
                detail = if (m.tbc) null else TodayRules.inDays(m.kickoff, now, zone)
                if (club != null) {
                    gapLine(club)?.let { lines += FactLine(LineKind.Info, it) }
                    picker.last(club)?.let { last -> TodayRules.lastShort(last, club)?.let { lines += FactLine(LineKind.Last, it) } }
                }
            }
            Phase.S1 -> {
                eyebrow = if (club != null && noMatchThisRound(club)) "No Premier League match this round" else null
                status = TodayRules.s1When(m, now, zone)
                detail = club?.let { "v ${TodayRules.opponent(m, it)} · ${Format.matchweek(m.matchweek)}" }
                clubLines(includeBan = false)
                lastMet(m, d)?.let { lines += FactLine(LineKind.LastMet, it) }
                if (club != null) picker.last(club)?.takeIf { Duration.between(it.kickoff, now) < Duration.ofHours(72) }
                    ?.let { last -> TodayRules.lastShort(last, club)?.let { lines += FactLine(LineKind.Last, it) } }
            }
            Phase.S2, Phase.S3 -> {
                lead = Lead.Time
                status = TodayRules.kickoffStatus(m, now) ?: TodayRules.countdown(m.kickoff, now)
                val xi = c.xi[m.id]
                val ourXi = xi != null && (if (club == null) xi.any else xi.of(m, club))
                if (p == Phase.S3 && ourXi) {
                    val hx = d?.homeLineup
                    val ax = d?.awayLineup
                    detail = listOfNotNull(hx?.formation, ax?.formation).takeIf { it.size == 2 }?.joinToString(" v ")
                    hForm = emptyList(); aForm = emptyList(); hPlayer = null; aPlayer = null
                    val sides = if (club == null) listOfNotNull(hx, ax) else listOfNotNull(d?.lineupOf(club))
                    sides.forEach { x ->
                        val name = Clubs.get(x.clubId).shortName
                        val top = e?.scorers?.byClub?.get(x.clubId)?.player?.id
                        val ch = TodayFacts.xiChanges(x, e?.lastXi?.get(x.clubId), fpl, headline = setOfNotNull(top))
                        val head = "$name XI" + (ch.count?.let { n -> " · $n change" + if (n == 1) "" else "s" } ?: "")
                        lines += FactLine(LineKind.Xi, head, strong = true)
                        lines += FactLine(LineKind.Xi, TodayFacts.xiText(x), emphasis = ch.ins)
                        if (x.clubId == club) {
                            val outs = ch.outs.map { (n, r) -> "$n ($r)" }
                            if (outs.isNotEmpty()) lines += FactLine(LineKind.NotStarting, "Not starting: " + outs.joinToString(", "))
                        }
                    }
                    if (club != null && them != null) {
                        val theirs = d?.lineupOf(them.id)
                        lines += FactLine(
                            LineKind.Opponent,
                            if (theirs == null) "${them.shortName} XI not out yet"
                            else listOfNotNull("${them.shortName} ${theirs.formation.orEmpty()}".trim(), opponentChanges(theirs, fpl)).joinToString(" · "),
                        )
                    }
                    stakes()
                } else {
                    detail = Format.ground(m.venue)
                    d?.referee?.let { lines += FactLine(LineKind.Referee, "Ref $it") }
                    if (now.isBefore(m.kickoff)) {
                        val due = m.kickoff.minus(Duration.ofMinutes(65))
                        lines += FactLine(
                            LineKind.LineupsDue,
                            if (now.isBefore(due)) "Line-ups due about ${Format.time(due, zone)}" else "${us?.shortName ?: "Line-ups"}${if (us != null) " XI" else ""} not out yet",
                        )
                    }
                    clubLines(includeBan = true)
                    if (club != null && them != null && xi?.of(m, them.id) == true) {
                        d?.lineupOf(them.id)?.let { lines += FactLine(LineKind.Opponent, "${them.shortName} XI out" + (it.formation?.let { f -> " · $f" } ?: "")) }
                    }
                    stakes()
                }
            }
            Phase.S4, Phase.S6 -> {
                lead = Lead.Score
                val early = TodayRules.early(m)
                val late = TodayRules.lateAndClose(m)
                val com = (c.commentary[m.id] ?: d?.commentary).orEmpty()
                val periods = c.periods[m.id].orEmpty()
                val now0 = TodayFacts.nowLine(m, ev, com, periods, now, late)
                // The strip carries the Now line (§3.4 line 3); without one, the kick-off line while Early, else the
                // latest event. The momentum caption is never in that slot: it is its own fact line (line 5).
                val mom = if (!early) momentum(m, d) else null
                detail = now0 ?: (if (early) kickedOff(m, d, periods) else null) ?: latestEvent(ev)
                hLine = scorerLine(m, home.id, ev); aLine = scorerLine(m, away.id, ev)
                hForm = emptyList(); aForm = emptyList()
                // Each panel: that side's latest scorer, surname only; both collapse in Late and close (§3.4).
                if (!late) liveScorers(ev, home.id, away.id, club).let { (h, a) -> hPlayer = h; aPlayer = a }
                else { hPlayer = null; aPlayer = null }
                added = addedTime(m, com, periods)
                if (club != null) {
                    val swing = if (late && us != null && them != null) TodayRules.swing(rows, all, m, club, baseline, us.shortName, them.shortName) else null
                    (swing ?: TodayRules.asItStandsLine(ais, baseline, club))?.let { lines += FactLine(LineKind.AsItStands, it, strong = true) }
                }
                if (mom != null) lines += FactLine(LineKind.Momentum, mom)
            }
            Phase.S5 -> {
                lead = Lead.Score
                val periods = c.periods[m.id].orEmpty()
                val end = periods.firstOrNull { it.id == 1 }?.end
                detail = end?.let { "Back about ${Format.time(it.plus(Duration.ofMinutes(15)), zone)}" }
                hLine = scorerLine(m, home.id, ev); aLine = scorerLine(m, away.id, ev)
                hForm = emptyList(); aForm = emptyList()
                liveScorers(ev, home.id, away.id, club).let { (h, a) -> hPlayer = h; aPlayer = a }
                if (club != null) injuries(d, club)?.let { lines += FactLine(LineKind.Injury, it) }
                htStats(d)?.let { lines += FactLine(LineKind.Stats, it) }
                if (club != null) TodayRules.asItStandsLine(ais, baseline, club)?.let { lines += FactLine(LineKind.AsItStands, it, strong = true) }
            }
            Phase.S7, Phase.S8 -> {
                lead = Lead.Score
                status = if (p == Phase.S7) "Full time" else TodayRules.ftDay(m.kickoff, now, zone)
                detail = listOfNotNull(
                    club?.let { m.resultFor(it) }?.let(TodayRules::resultWord),
                    if (p == Phase.S7) Format.halfTime(m) else null,
                ).joinToString(" · ").ifEmpty { null }
                resultLines()
            }
            Phase.Postponed -> {
                status = "Postponed"
                detail = "Was ${TodayRules.when_(m, zone)} · new date to be confirmed"
                hPlayer = null; aPlayer = null
                e?.matchNews?.get(m.id)?.firstOrNull { TodayFacts.classify(it, m, null) == TodayFacts.Kind.Postponement }
                    ?.let { lines += FactLine(LineKind.Why, it.item.title) }
            }
            Phase.Abandoned -> {
                lead = Lead.Score
                status = listOfNotNull("Abandoned", m.stoppedAt?.let { "after $it" }).joinToString(" ")
                detail = "Awaiting a decision"
                hLine = scorerLine(m, home.id, ev); aLine = scorerLine(m, away.id, ev)
                hPlayer = null; aPlayer = null
            }
            Phase.NotPlayed -> status = "Not played · awaiting update"
        }

        // Every state before the first whistle (and postponed) draws the "Next for" layout from parts.
        val usesPre = p == Phase.S0 || p == Phase.S1 || p == Phase.S2 || p == Phase.S3 || p == Phase.Postponed
        if (usesPre) {
            pre = preCard(m, d, club, p, matchNo, eyebrow)
            hPlayer = null; aPlayer = null; hForm = emptyList(); aForm = emptyList()
        }
        // S1–S3 compact panels and the no-club pre-match hero: no cut-out (the panels are only as tall as their
        // text); the key player is a fact line with his face instead (A2).
        if (p == Phase.S1 || p == Phase.S2 || p == Phase.S3 || (club == null && p.preMatch)) { hPlayer = null; aPlayer = null }
        // S1 and S2 (and S3 before our XI): compact panels without pills; the two form rows are one line — directly
        // after the panels in S1 (line 3, A18), the card's last line in S2/S3 (line 6).
        if ((p == Phase.S1 || p == Phase.S2 || p == Phase.S3) && (hForm.isNotEmpty() || aForm.isNotEmpty())) {
            val form = FactLine(LineKind.Form, "Form", forms = hForm to aForm)
            if (p == Phase.S1) lines.add(0, form) else lines += form
            hForm = emptyList(); aForm = emptyList()
        }
        val stripText = when {
            p.result && club != null -> listOfNotNull(
                m.resultFor(club)?.letter?.let { "$it ${m.sideOf(club)?.score}${Format.DASH}${m.opponentOf(club).score}" },
                "v ${m.opponentOf(club).club.shortName}",
                TodayRules.ftDay(m.kickoff, now, zone),
            ).joinToString(" · ")
            club != null -> "v ${TodayRules.opponent(m, club)} · ${TodayRules.when_(m, zone)}"
            else -> "${home.shortName} v ${away.shortName} · ${TodayRules.when_(m, zone)}"
        }
        val stripPosition = club?.let { id ->
            if (TableModes.dayWindow(now, all) != null) TodayRules.asItStandsLine(ais, baseline, id) ?: rowOf[id]?.position?.let(Format::ordinal)
            else rowOf[id]?.position?.let(Format::ordinal)
        }
        val bell = club == null && (p.preMatch || p.live)
        return FocusCardUi(
            match = m, clubId = club, phase = p, form = form, eyebrow = eyebrow, lead = lead, status = status, detail = detail,
            home = PanelUi(
                home, hLine, hForm, hPlayer, m.home.redCards,
                scorers = if (m.started) TodayFacts.scorerEntries(ev, home.id) else emptyList(),
                sentOff = if (m.started) TodayFacts.reds(ev, home.id).map { it.removePrefix("Red: ") } else emptyList(),
            ),
            away = PanelUi(
                away, aLine, aForm, aPlayer, m.away.redCards,
                scorers = if (m.started) TodayFacts.scorerEntries(ev, away.id) else emptyList(),
                sentOff = if (m.started) TodayFacts.reds(ev, away.id).map { it.removePrefix("Red: ") } else emptyList(),
            ),
            lines = lines, highlights = highlights, bell = bell, stripText = stripText, stripPosition = stripPosition,
            added = added, stopped = m.suspended, pre = pre,
            inMatch = if (p.live || p.result || p == Phase.Abandoned) inMatch(m, d, club, us, p, status, detail, playerTile, impactParts) else null,
        )
    }

    /** S4–S8 as parts for the D2 card (design.md 3.1): the bar under the scoreboard and the facts as tiles. */
    private fun inMatch(
        m: Match, d: com.plbox.app.model.MatchDetail?, club: String?, us: com.plbox.app.model.Club?, p: Phase,
        status: String?, detail: String?, player: PlayerTileUi?, impact: TodayRules.Impact?,
    ): InMatchUi {
        val word = club?.let { m.resultFor(it) }?.let(TodayRules::resultWord)
        val bar = when (p) {
            // Full time has no bar: the score says the result, the table tile says the rest.
            Phase.S7, Phase.S8 -> null
            Phase.Abandoned -> listOfNotNull(status, "awaiting a decision").joinToString(" · ")
            else -> detail
        }
        var outcomes = emptyList<Outcome>()
        val name = us?.shortName
        val standing = when {
            club == null || name == null -> null
            p.live -> {
                val swing = if (p != Phase.S5 && TodayRules.lateAndClose(m)) TodayRules.swingParts(rows, all, m, club, baseline) else null
                if (swing != null) {
                    val (pos, change) = swing.first
                    outcomes = swing.second.map { (id, q) -> Outcome(Clubs.get(id), q, pos - q) }
                    StandingTile("As it stands", standingHeadline(name, pos, change), pos, change, null)
                } else {
                    TodayRules.asItStandsParts(ais, baseline, club)?.let { (pos, change) -> StandingTile("As it stands", standingHeadline(name, pos, change), pos, change, null) }
                }
            }
            else -> impact?.let { StandingTile("Table", null, it.position, it.change, listOfNotNull("${it.points} pts", it.qualifier).joinToString(" · ")) }
        }
        val momentum = if ((p == Phase.S4 || p == Phase.S6) && !TodayRules.early(m)) momentum(m, d)?.let { caption ->
            MomentumUi(caption.substringBefore(" · "), d?.momentum.orEmpty().takeLast(10).map { v -> if (v.value > 0) 1 else if (v.value < 0) -1 else 0 })
        } else null
        val stats = when (p) {
            Phase.S5 -> htStatPairs(d)
            Phase.S7 -> stat(d, "expectedGoals")?.let { listOf(StatPair("xG", Format.xgMatch(it.home), Format.xgMatch(it.away), share(it.home, it.away))) }.orEmpty()
            else -> emptyList()
        }
        val next = if (p.result && club != null) picker.next(club)?.takeIf { it.id != m.id }?.let { n ->
            NextUi(n.id, n.opponentOf(club).club, n.isHome(club), TodayRules.when_(n, zone))
        } else null
        // Lean card: the scoreboard, its bar and where it leaves you; momentum, stats, the top
        // performer and the next match live in the Match centre.
        return InMatchUi(bar, word.takeIf { p.result }, standing, outcomes, null, emptyList(), null, null)
    }

    /** "Man City go top", "Man City up to 3rd", "Man City down to 12th", "Still 2nd". */
    private fun standingHeadline(name: String, pos: Int, change: Int): String = when {
        change > 0 && pos == 1 -> "$name go top"
        change > 0 -> "$name up to ${Format.ordinal(pos)}"
        change < 0 -> "$name down to ${Format.ordinal(pos)}"
        else -> "Still ${Format.ordinal(pos)}"
    }

    private fun share(home: Double, away: Double): Float = if (home + away <= 0.0) 0.5f else (home / (home + away)).toFloat()

    /** S5 line 4 as three bars: xG, on target, possession (missing reads as 0). */
    private fun htStatPairs(d: com.plbox.app.model.MatchDetail?): List<StatPair> {
        if (d == null || d.stats.isEmpty()) return emptyList()
        val xg = stat(d, "expectedGoals")
        val on = stat(d, "ontargetScoringAtt")
        val poss = stat(d, "possessionPercentage")
        return listOfNotNull(
            StatPair("xG", Format.xgMatch(xg?.home ?: 0.0), Format.xgMatch(xg?.away ?: 0.0), share(xg?.home ?: 0.0, xg?.away ?: 0.0)),
            StatPair("On target", "${(on?.home ?: 0.0).toInt()}", "${(on?.away ?: 0.0).toInt()}", share(on?.home ?: 0.0, on?.away ?: 0.0)),
            poss?.let { StatPair("Possession", "${Math.round(it.home)}%", "${Math.round(it.away)}%", share(it.home, it.away)) },
        )
    }

    /**
     * S1 on a followed club's card, as parts for the feature + pair layout (design.md 3.1): the same facts as the
     * S1 lines (§3.4), structured so the card can draw crests, scores and a face instead of sentences.
     */
    /** A club's top scorer as a tile, with "Out" / "Doubtful 75%" when FPL flags him. */
    private fun scorerTile(clubId: String): ScorerTile? = e?.scorers?.byClub?.get(clubId)?.takeIf { it.value > 0 }?.let { l ->
        val f = e.fpl?.byPl?.get(l.player.id)
        val mark = when (f?.status) {
            "i", "s", "n" -> "Out"
            "d" -> f.chance?.let { "Doubtful $it%" } ?: "Doubtful"
            else -> null
        }
        ScorerTile(l.player.id, clubId, l.player.shirt, l.player.name.surname, l.value.toInt(), mark)
    }

    /** "Gap to the top · 4 pts · behind Arsenal", or "Lead at the top · 3 pts · over Arsenal". */
    private fun gapTile(clubId: String): PreTile? {
        val r = rowOf[clubId] ?: return null
        if (seasonStart) return null
        val leader = rows.firstOrNull { it.position == 1 } ?: return null
        return if (r.position == 1) {
            val second = rows.firstOrNull { it.position == 2 } ?: return null
            PreTile.Info("Lead at the top", "${r.overall.points - second.overall.points} pts", "over ${second.club.shortName}")
        } else PreTile.Info("Gap to the top", "${leader.overall.points - r.overall.points} pts", "behind ${leader.club.shortName}")
    }

    /**
     * The "Next for" card's parts for every state before the first whistle (content.md §3.4, design.md 3.1):
     * S0 form · scorer · gap + last game; S1 form · scorer · last met + last game · team news; S2 stakes · referee +
     * line-ups · both team news · scorer · form; S3 the XI · not starting · their XI · stakes; postponed the old date
     * and why. The no-club hero ("Top match") has both scorers and no "your club" blocks.
     */
    private fun preCard(m: Match, d: com.plbox.app.model.MatchDetail?, club: String?, p: Phase, matchNo: Int, eyebrow0: String?): PreMatchUi {
        val home = m.home.club
        val away = m.away.club
        val us = club?.let { m.sideOf(it)?.club }
        val them = club?.let { m.opponentOf(it).club }
        val fpl = e?.fpl
        val names = e?.names.orEmpty()
        val blocks = ArrayList<PreBlock>()
        fun pair(a: PreTile?, b: PreTile?) { if (a != null || b != null) blocks += PreBlock.Pair(a ?: b!!, if (a != null) b else null) }
        fun form() {
            val h = formOf(home.id)
            val a = formOf(away.id)
            if (h.isNotEmpty() || a.isNotEmpty()) blocks += PreBlock.Form(h, a)
        }
        fun scorer() {
            if (club != null) scorerTile(club)?.let { blocks += PreBlock.Scorer(it) }
            else {
                val h = scorerTile(home.id)
                val a = scorerTile(away.id)
                if (h != null || a != null) blocks += PreBlock.Scorers(h, a)
            }
        }
        fun lastGame(within72h: Boolean): PreTile? {
            val id = club ?: return null
            val g = picker.last(id)?.takeIf { !within72h || Duration.between(it.kickoff, now) < Duration.ofHours(72) } ?: return null
            val r = g.resultFor(id) ?: return null
            return PreTile.Score(MiniResult(g.home.club, g.away.club, g.home.score ?: 0, g.away.score ?: 0, "Last game", Format.shortDate(g.kickoff, zone), r))
        }
        fun lastMet(): PreTile? {
            if (d?.preview == null) return null
            val prev = d.preview.previousMeetings.filter { it.id != m.id && it.isFinished }.maxByOrNull { it.kickoff } ?: return PreTile.FirstMeeting
            val season = all.any { it.id == prev.id }
            val date = java.time.format.DateTimeFormatter.ofPattern(if (season) "MMM" else "MMM yyyy", java.util.Locale.UK).format(prev.kickoff.atZone(zone))
            return PreTile.Score(MiniResult(prev.home.club, prev.away.club, prev.home.score ?: 0, prev.away.score ?: 0, if (season) "Reverse fixture" else "Last met", date))
        }
        fun news(theirsToo: Boolean) {
            if (club == null || us == null || them == null || fpl == null) return
            val ours = TodayFacts.teamNews(fpl, club, matchNo)
            val clear = ours.out.isEmpty() && ours.suspended.isEmpty() && ours.doubtful.isEmpty()
            blocks += PreBlock.News(us, TodayFacts.teamNewsLine(ours, ban = false, names = names), clear)
            if (theirsToo) {
                val theirs = TodayFacts.teamNews(fpl, them.id, matchNo)
                val line = TodayFacts.teamNewsLine(theirs, ban = false, outAndSuspendedOnly = true, names = names)
                blocks += PreBlock.News(them, line, theirs.out.isEmpty() && theirs.suspended.isEmpty())
            }
            if (p == Phase.S1) TodayFacts.banWarnings(ours, names).forEach { blocks += PreBlock.Row(null, LineKind.Ban, it) }
        }
        fun stakes() {
            if (club == null || seasonStart) return
            val round = rounds.firstOrNull { r -> r.matches.any { it.id == m.id } }?.matches ?: all.filter { it.matchweek == m.matchweek }
            TodayRules.stakesParts(rows, all, m, club, round, now)?.let { blocks += PreBlock.Stakes(it.win, it.draw, it.defeat, it.qualifier) }
        }
        val days = TodayRules.daysTo(m.kickoff, now, zone)
        val dayTime = when {
            m.tbc -> TodayRules.when_(m, zone)
            days <= 0L -> "Today · ${Format.time(m.kickoff, zone)}"
            days == 1L -> "Tomorrow · ${Format.time(m.kickoff, zone)}"
            else -> TodayRules.when_(m, zone)
        }
        val bigEyebrow = if (club == null) {
            val hp = rowOf[home.id]?.position
            val ap = rowOf[away.id]?.position
            val known = hp != null && ap != null && !seasonStart
            com.plbox.app.ui.components.BigGames.label(m) { id -> if (seasonStart) null else rowOf[id]?.position }
                ?: if (known) "${Format.ordinal(hp!!)} v ${Format.ordinal(ap!!)}" else null
        } else null
        var eyebrow = eyebrow0 ?: bigEyebrow
        var title = dayTime
        var sub: String? = club?.let { TodayRules.opponent(m, it) } ?: Format.ground(m.venue)
        var countdown: String? = null
        var dimmed = false
        // Lean card: the strip and the panels, then at most one fact; everything else is one tap
        // away in the Match centre.
        when (p) {
            Phase.S0, Phase.S1 -> {
                countdown = when {
                    m.tbc -> null
                    p == Phase.S0 -> TodayRules.inDays(m.kickoff, now, zone)
                    days >= 2L -> "in $days days"
                    else -> null
                }
                sub = null
                form()
            }
            Phase.S2, Phase.S3 -> {
                countdown = TodayRules.kickoffStatus(m, now) ?: TodayRules.countdown(m.kickoff, now)
                val xi = c.xi[m.id]
                val ourXi = xi != null && (if (club == null) xi.any else xi.of(m, club))
                if (p == Phase.S3 && ourXi) {
                    val hx = d?.homeLineup
                    val ax = d?.awayLineup
                    title = "Kick-off ${Format.time(m.kickoff, zone)}"
                    sub = listOfNotNull(hx?.formation, ax?.formation).takeIf { it.size == 2 }?.joinToString(" v ") ?: sub
                    val sides = if (club == null) listOfNotNull(hx, ax) else listOfNotNull(d?.lineupOf(club))
                    sides.forEach { x ->
                        val c0 = Clubs.get(x.clubId)
                        val top = e?.scorers?.byClub?.get(x.clubId)?.player?.id
                        val ch = TodayFacts.xiChanges(x, e?.lastXi?.get(x.clubId), fpl, headline = setOfNotNull(top))
                        val changes = ch.count?.let { n -> if (n == 0) "Unchanged" else "$n change" + if (n == 1) "" else "s" }
                        blocks += PreBlock.XiSummary(c0, "${c0.shortName} XI", changes)
                    }
                } else {
                    sub = Format.ground(m.venue)
                    stakes()
                    if (blocks.isEmpty()) form()
                }
            }
            Phase.Postponed -> {
                eyebrow = "Postponed"
                title = "Was ${TodayRules.when_(m, zone)}"
                sub = "New date to be confirmed"
                dimmed = true
                e?.matchNews?.get(m.id)?.firstOrNull { TodayFacts.classify(it, m, null) == TodayFacts.Kind.Postponement }
                    ?.let { blocks += PreBlock.Row(null, LineKind.Why, it.item.title) }
            }
            else -> Unit
        }
        return PreMatchUi(eyebrow, title, sub, countdown, dimmed, blocks)
    }

    /**
     * S7/S8 key player (content.md §3.4): his surname on the plate, nothing else — line 3 already has "Bergvall 60'"
     * and the reason is line 7 ([performerLine]), so the panel carries no caption (A4).
     */
    private fun performerPlate(perf: TodayFacts.Performer, fix: com.plbox.app.data.FplFixture?, ev: List<MatchEvent>, m: Match): KeyPlayer =
        KeyPlayer(perf.plId, surnameFor(perf.plId, perf.name, ev, m))

    /**
     * Line 7 (A4), in ClubCopy.topPerformer's order and words (A.6): "Top performer · 1 goal · FPL bonus 1
     * (provisional)" — the reason even when it is goals; the name ("Top performer: Bergvall · …") only when
     * [named] (no plate above carries it).
     */
    private fun performerLine(perf: TodayFacts.Performer, fix: com.plbox.app.data.FplFixture?, named: Boolean): String {
        val bonus = perf.bonus?.takeIf { it > 0 }?.let { "FPL bonus $it" + if (fix?.finished != true) " (provisional)" else "" }
        val head = if (named) "Top performer: ${perf.name}" else "Top performer"
        return listOfNotNull(head, perf.reason.takeIf { it.isNotBlank() }, bonus).joinToString(" · ")
    }

    /** E1: the S7 key player from ratings, captioned "Top rated · 7.5 · 365Scores" (needs his PL id for the cut-out). */
    private fun ratedPlate(r: com.plbox.app.data.ext.PlayerRating): KeyPlayer? =
        r.plId?.let { KeyPlayer(it, r.name, caption = TodayEnrich.topRatedCaption(r), shirt = r.shirt) }

    /** A side's scorer with most goals (latest on a tie), surname only; own goals don't count. */
    private fun mostGoals(ev: List<MatchEvent>, clubId: String): KeyPlayer? =
        ev.filter { it.isGoal && it.clubId == clubId && it.playerId != null && it.kind != com.plbox.app.model.EventKind.OwnGoal }
            .groupBy { it.playerId }
            .maxWithOrNull(compareBy({ it.value.size }, { g -> g.value.maxOf { it.half.ordinal * 1000 + it.minute } }))
            ?.let { (id, gs) -> KeyPlayer(id!!, gs.first().player?.brief ?: return null) }

    /** The strip's second line while live, when there is no Now line: the latest goal or card. */
    private fun latestEvent(ev: List<MatchEvent>): String? {
        val last = ev.filter { it.isGoal || it.isCard }.sortedWith(compareBy({ it.half }, { it.minute })).lastOrNull() ?: return null
        val who = last.player?.brief ?: return null
        val what = when {
            last.isGoal -> if (last.kind == com.plbox.app.model.EventKind.OwnGoal) "Own goal" else "Goal"
            last.isRed -> "Red card"
            else -> "Yellow card"
        }
        return "$what · $who ${last.label}"
    }

    /** S3 opponent line: "1 change: Iwobi in" against its last XI (A.2 LastXI); null without one. */
    private fun opponentChanges(xi: com.plbox.app.model.Lineup, fpl: com.plbox.app.data.FplBoot?): String? {
        val last = e?.lastXi?.get(xi.clubId) ?: return null
        val ch = TodayFacts.xiChanges(xi, last, fpl)
        val n = ch.count ?: return null
        if (n == 0) return "unchanged"
        val names = ch.ins.take(3).joinToString(", ") + if (ch.ins.size > 3) " +${ch.ins.size - 3}" else ""
        return "$n change${if (n == 1) "" else "s"}: $names in"
    }

    private fun surnameFor(plId: String, fallback: String, ev: List<MatchEvent>, m: Match): String =
        ev.firstOrNull { it.playerId == plId }?.player?.brief
            ?: c.details[m.id]?.let { d -> (d.homeLineup?.find(plId) ?: d.awayLineup?.find(plId))?.ref?.name?.brief }
            ?: fallback

    private fun noMatchThisRound(clubId: String): Boolean {
        val round = TodayRules.roundFor(rounds, londonToday) ?: return false
        return round.matches.none { it.involves(clubId) }
    }

    private fun gapLine(clubId: String): String? {
        val r = rowOf[clubId] ?: return null
        if (seasonStart) return null
        val leader = rows.firstOrNull { it.position == 1 } ?: return null
        return if (r.position == 1) {
            val second = rows.firstOrNull { it.position == 2 } ?: return null
            "${r.overall.points - second.overall.points} pts clear at the top"
        } else "${leader.overall.points - r.overall.points} pts behind ${leader.club.shortName} in 1st"
    }

    /** "Last met: Spurs 3–1 Fulham · Apr 2026", "Reverse fixture: …", or "First Premier League meeting". */
    private fun lastMet(m: Match, d: com.plbox.app.model.MatchDetail?): String? {
        val prev = d?.preview?.previousMeetings?.filter { it.id != m.id && it.isFinished }?.maxByOrNull { it.kickoff }
        if (d?.preview == null) return null
        if (prev == null) return "First Premier League meeting"
        val season = all.any { it.id == prev.id }
        val label = if (season) "Reverse fixture" else "Last met"
        val date = prev.kickoff.atZone(zone).let { java.time.format.DateTimeFormatter.ofPattern(if (season) "MMM" else "MMM yyyy", java.util.Locale.UK).format(it) }
        return "$label: ${prev.home.club.shortName} ${Format.score(prev)} ${prev.away.club.shortName} · $date"
    }

    private fun kickedOff(m: Match, d: com.plbox.app.model.MatchDetail?, periods: List<MatchPeriod>): String {
        val start = periods.firstOrNull { it.id == 1 }?.start ?: m.kickoff
        val forms = listOfNotNull(d?.homeLineup?.formation, d?.awayLineup?.formation).takeIf { it.size == 2 }?.joinToString(" v ")
        return listOfNotNull("Kicked off ${Format.time(start, zone)}", forms).joinToString(" · ")
    }

    /** "+4" from the commentary's added-time entry in this half, else MOMENTUM's announced injury time. */
    private fun addedTime(m: Match, com: List<com.plbox.app.model.Commentary>, periods: List<MatchPeriod>): String? {
        val half = TodayRules.half(m)
        val clock = m.clockMinutes ?: return null
        if (half == Half.First && clock < 45 || half == Half.Second && clock < 90) return null
        val start = periods.firstOrNull { it.id == if (half == Half.First) 1 else 2 }?.start
        com.filter { it.type.equals("added time", true) && (start == null || it.at?.isAfter(start) == true) }.maxByOrNull { it.at ?: Instant.MIN }
            ?.let { Regex("""(\d+) minute""").find(it.text)?.groupValues?.get(1) }?.let { return "+$it" }
        return periods.firstOrNull { it.id == if (half == Half.First) 1 else 2 }?.injuryMinutes?.takeIf { it > 0 }?.let { "+$it" }
    }

    /** Momentum rule (A.2): "Fulham on top · last 10 min" when 7 of the last 10 entries favour one side. */
    private fun momentum(m: Match, d: com.plbox.app.model.MatchDetail?): String? {
        val pts = d?.momentum.orEmpty()
        if (pts.size < 10) return null
        val last = pts.takeLast(10)
        val home = last.count { it.value > 0 }
        val away = last.count { it.value < 0 }
        return when {
            home >= 7 -> "${m.home.club.shortName} on top · last 10 min"
            away >= 7 -> "${m.away.club.shortName} on top · last 10 min"
            else -> null
        }
    }

    /** "Off injured: Odobert 34'" from the commentary's substitutions "because of an injury". */
    private fun injuries(d: com.plbox.app.model.MatchDetail?, clubId: String): String? {
        val club = Clubs.get(clubId)
        val subs = d?.commentary.orEmpty().filter { it.type.equals("substitution", true) && "injury" in it.text.lowercase() }
            .mapNotNull { c ->
                val r = Regex("""Substitution, (.+?)\. (.+?) replaces (.+?)\.""").find(c.text) ?: return@mapNotNull null
                val team = r.groupValues[1]
                if (!team.equals(club.name, true) && !team.equals(club.shortName, true)) return@mapNotNull null
                "${TodayFacts.surname(r.groupValues[3])} ${TodayFacts.minute(c.time).orEmpty()}".trim()
            }
        return subs.takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = "Off injured: ")
    }

    private fun stat(d: com.plbox.app.model.MatchDetail?, key: String) = d?.stats?.firstOrNull { it.key == key }

    private fun xg(d: com.plbox.app.model.MatchDetail?): String? =
        stat(d, "expectedGoals")?.let { "xG ${Format.xgMatch(it.home)}${Format.DASH}${Format.xgMatch(it.away)}" }

    /** "xG 1.24–0.31 · on target 4–1 · possession 58–42" (S5 line 4; missing reads as 0). */
    private fun htStats(d: com.plbox.app.model.MatchDetail?): String? {
        if (d == null || d.stats.isEmpty()) return null
        val xg = stat(d, "expectedGoals")
        val on = stat(d, "ontargetScoringAtt")
        val poss = stat(d, "possessionPercentage")
        return listOfNotNull(
            "xG ${Format.xgMatch(xg?.home ?: 0.0)}${Format.DASH}${Format.xgMatch(xg?.away ?: 0.0)}",
            "on target ${(on?.home ?: 0.0).toInt()}${Format.DASH}${(on?.away ?: 0.0).toInt()}",
            poss?.let { "possession ${Math.round(it.home)}${Format.DASH}${Math.round(it.away)}" },
        ).joinToString(" · ")
    }

    /** The S9 one-line row for a called-off match inside its window that isn't the focus. */
    private fun offRow(clubId: String, focus: Match): String? {
        val m = all.filter { it.involves(clubId) && it.id != focus.id }.firstOrNull { o ->
            val p = phase(o)
            (p == Phase.Postponed || p == Phase.Abandoned || p == Phase.NotPlayed) &&
                o.kickoff.isAfter(now.minus(Duration.ofHours(24))) && o.kickoff.isBefore(now.plus(Duration.ofDays(7)))
        } ?: return null
        val day = m.kickoff.atZone(zone).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.UK)
        val opp = m.opponentOf(clubId).club.shortName
        return when (phase(m)) {
            Phase.Postponed -> "$day v $opp postponed · new date TBC"
            Phase.Abandoned -> "$day v $opp abandoned · awaiting a decision"
            else -> "$day v $opp · not played · awaiting update"
        }
    }

    // ---- O ---------------------------------------------------------------------------------------

    private fun otherClubs(rest: List<Focus>): OtherClubsSection {
        val list = rest.mapNotNull { f ->
            val id = f.clubId ?: return@mapNotNull null
            val club = Clubs.get(id)
            val m = f.match
            val text = if (m.isFinished) TodayRules.lastShort(m, id)?.removePrefix("Last · ") ?: return@mapNotNull null
            else "${TodayRules.when_(m, zone)} · ${TodayRules.opponent(m, id)}"
            OtherRow(club, "${club.shortName} · $text", m.id, m)
        }
        val season = followed.filter { id -> c.focusByClub[id] == null && id != main }.map { id -> OtherRow(Clubs.get(id), "${Clubs.get(id).shortName} · season over", null) }
        return OtherClubsSection(list + season)
    }

    // ---- L ---------------------------------------------------------------------------------------

    private fun affectsYou(m: Match): Boolean {
        val id = main ?: return false
        val p = TodayRules.pos(baseline, id) ?: return false
        val near = baseline.filter { kotlin.math.abs(it.position - p) <= 3 && it.clubId != id }.map { it.clubId }.toSet()
        val nextOpp = picker.next(id)?.opponentOf(id)?.club?.id
        return m.home.club.id in near || m.away.club.id in near || (nextOpp != null && m.involves(nextOpp))
    }

    private fun race(m: Match): Boolean {
        fun r(id: String) = rowOf[id]?.position?.let { it in 3..6 || it in 16..19 } == true
        return r(m.home.club.id) || r(m.away.club.id)
    }

    /** "Goal · Saka 71'" / "Red card · Rice 58'" for 3 minutes after it (§3.5). */
    private fun subLine(m: Match): String? {
        val ev = events(m)
        val key = ev.filter { it.isGoal || it.isRed }.sortedWith(compareBy({ it.half }, { it.minute })).lastOrNull()
        if (key == null) {
            return null
        }
        val at = TodayFacts.wallTime(key.half, key.minute, c.periods[m.id].orEmpty(), m.kickoff)
        if (Duration.between(at, now) >= Duration.ofMinutes(3) || at.isAfter(now.plusSeconds(60))) return null
        val who = key.player?.brief ?: Clubs.get(key.clubId).shortName
        return (if (key.isRed) "Red card · " else "Goal · ") + "$who ${key.label}"
    }

    private fun liveRows(fIds: Set<String>, followedNoCard: Set<String>): List<MatchRowUi> {
        val live = all.filter { it.isLive && it.id !in fIds }
        val held = all.filter { m -> m.isFinished && m.id !in fIds && live.any { it.kickoff == m.kickoff } }
        return (live + held).groupBy { it.kickoff }.toSortedMap().values.flatMap { slot ->
            slot.sortedWith(
                compareBy<Match>(
                    { m ->
                        when {
                            m.id in followedNoCard || followed.any { m.involves(it) } -> 0
                            m.id in settings.belled -> 1
                            !noFollow && affectsYou(m) -> 2
                            race(m) -> 3
                            else -> 4
                        }
                    },
                    { it.home.club.shortName },
                ),
            ).map { m ->
                val tag = when {
                    followed.any { m.involves(it) } -> FOLLOWED
                    m.id in settings.belled -> null
                    !noFollow && affectsYou(m) -> "Affects you"
                    else -> null
                }
                MatchRowUi(m, tag = tag, subLine = subLine(m), belled = m.id in settings.belled)
            }
        }
    }

    // ---- A / T -------------------------------------------------------------------------------------

    private fun liveChip(id: String): String? = all.firstOrNull { it.isLive && it.involves(id) }?.let { m ->
        listOfNotNull(Format.score(m), m.clockLabel).joinToString(" ")
    }

    private fun tableRows(lines: List<TodayRules.Line>, against: List<TodayRules.Line>?, range: IntRange, live: Boolean): List<TableRowUi> =
        lines.filter { it.position in range }.map { l ->
            TableRowUi(
                position = l.position, club = Clubs.get(l.clubId),
                arrow = against?.let { TodayRules.arrow(l.position, TodayRules.pos(it, l.clubId)) }.orEmpty(),
                played = l.played, gd = l.gd, points = l.points,
                form = if (live && liveChip(l.clubId) != null) emptyList() else formOf(l.clubId),
                live = if (live) liveChip(l.clubId) else null,
                followed = l.clubId in followed,
            )
        }

    private fun around(p: Int): IntRange = if (p <= 3) 1..5 else if (p >= 19) 16..20 else (p - 2)..(p + 2)

    private fun asItStandsSection(fIds: Set<String>): TableSection? {
        val id = main ?: return null
        val p = TodayRules.pos(baseline, id) ?: return null
        val relevant = all.any { m ->
            m.isLive && followed.none { m.involves(it) } && m.id !in fIds &&
                listOf(m.home.club.id, m.away.club.id).any { cid -> TodayRules.pos(baseline, cid)?.let { kotlin.math.abs(it - p) <= 3 } == true }
        }
        if (!relevant) return null
        val now = TodayRules.pos(ais, id) ?: return null
        val range = around(now)
        val rowsUi = tableRows(ais, baseline, range, live = true)
        if (rowsUi.none { it.arrow.isNotEmpty() }) return null
        val liveCount = all.count { it.isLive }
        return TableSection("As it stands", "$liveCount live", null, rowsUi, asItStands = true, key = "A")
    }

    /**
     * T (content.md §3.2, §5.2): the Table screen's mode at this moment (TableModes.frame, the one rule the Table
     * screen uses too): inside a day window AsItStands with arrows vs Baseline, headed like the Table ("As it stands
     * · 1 live", "Final for today"); outside it, while the main club's result is still its focus (S8 before the hold
     * end), the current table vs that match day's Baseline ("Since Thu 3 Dec", so Spurs' arrow equals the card's
     * TableImpact); otherwise vs RoundStart ("Since Tue 1 Dec").
     */
    private fun tableSnapshot(mainFocus: Focus?): TableSection? {
        if (rows.isEmpty()) return null
        val mainPos = main?.let { rowOf[it]?.position }
        val title = if (main == null || (mainPos ?: 99) <= 5) "Title race" else "Around ${Clubs.get(main).shortName}"
        val held = mainFocus?.takeIf { it.phase == Phase.S8 }?.match
        val frame = TableModes.frame(now, all, heldResult = held)
        val inWindow = frame.window != null
        val table = if (inWindow) ais else TodayRules.asItStands(rows, emptyList())
        val against = frame.referenceAt?.let { TodayRules.tableAt(rows, all, it) }
        val p = main?.let { TodayRules.pos(table, it) }
        return if (title == "Title race") {
            val list = tableRows(table, against, 1..4, live = inWindow)
            TableSection(title, frame.header, list.firstOrNull(), list.drop(1), asItStands = inWindow, key = "T")
        } else {
            val range = around(p ?: 10)
            TableSection(title, frame.header, null, tableRows(table, against, range, live = inWindow), asItStands = inWindow, key = "T")
        }
    }

    // ---- D -------------------------------------------------------------------------------------------

    private fun results(shown: Set<String>, first: Phase?): ResultsSection? {
        val done = all.filter { m ->
            m.isFinished && m.id !in shown && Duration.between(picker.ftAt(m), now) < Duration.ofHours(36) && !picker.ftAt(m).isAfter(now)
        }
        if (done.isEmpty()) return null
        val groups = done.groupBy(::london).toSortedMap(compareByDescending { it }).map { (date, ms) ->
            // A followed club's result lands here once F has moved on to its next match: first, per Principle 2.
            val sorted = ms.sortedWith(order())
            DayGroup(date, dayLabel(date, ms), sorted.map { m ->
                val ev = events(m)
                MatchRowUi(
                    m, homeScorers = scorerEntries(m.home.club.id, ev), awayScorers = scorerEntries(m.away.club.id, ev),
                    highlights = e?.highlights?.get(m.id)?.let { it.link ?: it.item.url }, belled = m.id in settings.belled,
                    tag = if (!noFollow && affectsYou(m)) "Affects you" else null,
                )
            })
        }
        val subtitle = if (first == Phase.S8) {
            val round = rounds.firstOrNull { r -> r.matches.any { it.id == done.first().id } }
            round?.let { r -> "${Format.matchweek(r.matchweek)} · ${r.matches.filter { it.isFinished }.sumOf { (it.home.score ?: 0) + (it.away.score ?: 0) }} goals" }
        } else null
        return ResultsSection(subtitle, groups)
    }

    /**
     * "Today", "Yesterday", "Tomorrow", else the date. Yesterday's group reads "Last night" only in the morning and
     * afternoon after an evening round (now before 17:00 London, every match of the group kicked off at 17:00 or
     * later); by this evening it is "Yesterday".
     */
    private fun dayLabel(date: LocalDate, ms: List<Match> = emptyList()): String = when (date) {
        londonToday -> "Today"
        londonToday.minusDays(1) -> {
            val evening = ms.isNotEmpty() && ms.all { it.kickoff.atZone(LONDON).hour >= 17 }
            if (now.atZone(LONDON).hour < 17 && evening) "Last night" else "Yesterday"
        }
        londonToday.plusDays(1) -> "Tomorrow"
        else -> Format.dayHeader(date)
    }

    // ---- C -------------------------------------------------------------------------------------------

    private fun coming(first: Phase?, lead: Focus?, window: Boolean, shown: Set<String>): ComingSection? {
        val upcoming = { m: Match -> m.isUpcoming && m.id !in shown && phase(m) != Phase.NotPlayed }
        val focusRound = lead?.match?.let { m -> rounds.firstOrNull { r -> r.matches.any { it.id == m.id } } }
        val todayRound = TodayRules.roundFor(rounds, londonToday)?.takeIf { it.contains(londonToday) }
        val next = TodayRules.nextRound(rounds, londonToday)
        val today = all.filter { upcoming(it) && london(it) == londonToday }
        fun groups(ms: List<Match>): List<DayGroup> = ms.sortedWith(order()).groupBy(::london).toSortedMap().map { (d, l) ->
            DayGroup(d, dayLabel(d), l.sortedWith(order()).map { MatchRowUi(it, tag = tagFor(it), belled = it.id in settings.belled) })
        }
        fun rest(r: TodayRules.Round?, except: Set<String>) = r?.matches.orEmpty().filter { upcoming(it) && it.id !in except }
        val p = first ?: return null
        val section = when {
            p == Phase.S0 -> {
                val r = next ?: return null
                if (Duration.between(now, r.matches.minOf { it.kickoff }) > Duration.ofDays(4)) return null
                val ms = rest(r, emptySet()) + if (window) today else emptyList()
                ComingSection(if (window) "Coming up" else Format.matchweek(r.matchweek), null, groups(ms.distinctBy { it.id }), null, emptyList(), r.matchweek)
            }
            p == Phase.S1 || p == Phase.Postponed || p == Phase.Abandoned -> {
                val r = focusRound ?: next ?: return null
                if (window) {
                    val restMs = rest(r, today.map { it.id }.toSet())
                    ComingSection("Coming up", null, groups(today), label(restMs.size), groups(restMs), r.matchweek)
                } else {
                    val big = bigGame(r.matches.filter(upcoming))
                    val restMs = rest(r, setOfNotNull(big?.match?.id))
                    // The next match day open as the grid (design.md 3.1), the rest of the round behind the expander.
                    val days = groups(restMs)
                    val later = days.drop(1)
                    val more = later.sumOf { it.rows.size }.takeIf { it > 0 }?.let { "$it more this matchweek" }
                    ComingSection(Format.matchweek(r.matchweek), big, days.take(1), more, later, r.matchweek)
                }
            }
            p == Phase.S2 || p == Phase.S3 -> {
                val r = focusRound ?: todayRound
                val restMs = rest(r, today.map { it.id }.toSet())
                ComingSection("Later today", null, groups(today), restMs.size.takeIf { it > 0 }?.let { "$it more this matchweek" }, groups(restMs), r?.matchweek)
            }
            p.live || p == Phase.S7 -> ComingSection("Later today", null, groups(today), null, emptyList(), todayRound?.matchweek)
            p == Phase.S8 -> {
                val r = todayRound ?: next
                if (window) {
                    val restMs = rest(r, today.map { it.id }.toSet())
                    ComingSection("Coming up", null, groups(today), label(restMs.size), groups(restMs), r?.matchweek)
                } else {
                    // The rest of the round; once it has all been played, the next round (headed with its own number).
                    val own = rest(r, emptySet())
                    val shown = if (own.isNotEmpty()) r else next
                    val pool = own.ifEmpty { rest(next, emptySet()) }
                    val big = bigGame(pool)
                    val ms = pool.filter { it.id != big?.match?.id }
                    ComingSection(shown?.matchweek?.let(Format::matchweek) ?: "Coming up", big, groups(ms), null, emptyList(), shown?.matchweek)
                }
            }
            else -> return null
        }
        return section.takeIf { it.big != null || it.groups.isNotEmpty() || it.collapsed.isNotEmpty() }
    }

    private fun label(n: Int) = n.takeIf { it > 0 }?.let { "This matchweek · $it match" + if (it == 1) "" else "es" }

    /** Principle 2: followed clubs, then belled, then AffectsYou, then kick-off and home name. */
    private fun order(): Comparator<Match> = compareBy<Match>(
        { if (followed.any(it::involves)) 0 else 1 }, { if (it.id in settings.belled) 0 else 1 }, { if (!noFollow && affectsYou(it)) 0 else 1 }, { it.kickoff }, { it.home.club.shortName },
    )

    private fun tagFor(m: Match): String? = when {
        followed.any { m.involves(it) } -> null
        !noFollow && affectsYou(m) -> "Affects you"
        else -> null
    }

    private fun bigGame(pool: List<Match>): BigGameUi? {
        if (seasonStart) return null
        val m = TodayBuilder.pickBig(pool, rowOf) ?: return null
        return BigGameUi(
            m, rowOf[m.home.club.id]!!.position, rowOf[m.away.club.id]!!.position,
            rowOf[m.home.club.id]!!.overall.points, rowOf[m.away.club.id]!!.overall.points, formOf(m.home.club.id), formOf(m.away.club.id),
            e?.h2h?.get(m.id),
        )
    }

    // ---- N / M / W / P / G ------------------------------------------------------------------------------

    private fun clubNews(first: Phase?, f: Focus?): NewsSection? {
        val items = e?.clubNews.orEmpty()
        if (items.isEmpty()) return null
        val m = f?.match
        val ft = m?.takeIf { it.isFinished }?.let(picker::ftAt)
        val (lead, count) = when (first) {
            Phase.S1 -> listOf(TodayFacts.Kind.TeamNews, TodayFacts.Kind.Preview) to 3
            Phase.S8 -> listOf(TodayFacts.Kind.Report, TodayFacts.Kind.Reaction) to 3
            Phase.Postponed, Phase.Abandoned -> listOf(TodayFacts.Kind.Postponement) to 3
            else -> emptyList<TodayFacts.Kind>() to 5
        }
        val list = TodayFacts.clubNews(items, m, ft, lead, count).map { com.plbox.app.data.NewsPresent.item(it, m, ft) }
        return list.takeIf { it.isNotEmpty() }?.let { NewsSection("${main?.let { Clubs.get(it).shortName } ?: "Club"} news", it, more = true, key = "N", matches = matchesOf(it)) }
    }

    /**
     * The filled "Report" item keeps its bare title and the date its shell was made (a week before kick-off):
     * show it as "Match report · Spurs 1–1 Fulham", dated at the whistle.
     */

    private fun matchReading(first: Phase?, f: Focus?): NewsSection? {
        val m = f?.match ?: return null
        val items = e?.matchNews?.get(m.id).orEmpty()
        val order = when (first) {
            Phase.S2 -> listOf(TodayFacts.Kind.TeamNews, TodayFacts.Kind.Preview)
            Phase.S7 -> listOf(TodayFacts.Kind.Report, TodayFacts.Kind.Reaction)
            else -> return null
        }
        val ft = m.takeIf { it.isFinished }?.let(picker::ftAt)
        val list = TodayFacts.matchReading(items, m, ft, order).map { com.plbox.app.data.NewsPresent.item(it, m, ft) }
        return list.takeIf { it.isNotEmpty() }?.let { NewsSection(if (first == Phase.S2) "Match reading" else "Report and reaction", it, more = false, key = "M", matches = matchesOf(it)) }
    }

    /** The matches a news list is about (items with one or two match references), for the fallback tile (A7). */
    private fun matchesOf(items: List<com.plbox.app.model.NewsItem>): Map<String, Match> {
        val ids = items.filter { it.matchIds.size in 1..2 }.flatMap { it.matchIds }.toSet()
        return all.filter { it.id in ids }.associateBy { it.id }
    }

    private fun squadWatch(): SquadSection? {
        val id = main ?: return null
        val fpl = e?.fpl ?: return null
        val matchNo = all.count { it.involves(id) && it.isFinished } + 1
        val n = TodayFacts.teamNews(fpl, id, matchNo)
        fun upd(p: com.plbox.app.data.FplPlayer) = p.newsAdded?.let { "updated ${Format.ago(it, now, zone).lowercase()}" }
        val names = e.names
        val list = n.suspended.map { SquadRow(it.plId, TodayFacts.nameOf(it, names), "Suspended", it.news.ifBlank { "Suspended" }, upd(it)) } +
            n.out.map { SquadRow(it.plId, TodayFacts.nameOf(it, names), "Out", it.news.ifBlank { "Out" }, upd(it)) } +
            n.doubtful.map { SquadRow(it.plId, TodayFacts.nameOf(it, names), "Doubtful", it.news.ifBlank { "${it.chance}% chance of playing" }, upd(it)) } +
            n.oneFromBan.map { SquadRow(it.plId, TodayFacts.nameOf(it, names), "One booking from a ban", "${it.yellows} yellow cards", null) }
        return SquadSection(Clubs.get(id), list)
    }

    /** P with whether it is promoted (the winner plays for a followed club, first 3 days). */
    private fun awardSection(): Pair<AwardSection?, Boolean>? {
        val awards = e?.awards.orEmpty()
        val potm = awards.filter { it.kind == com.plbox.app.model.AwardKind.PlayerOfTheMonth }.maxByOrNull { it.month } ?: return null
        // A new award is last month's, first seen under 10 days ago (a fresh install counts it from now).
        val lastMonth = java.time.YearMonth.from(londonToday).minusMonths(1)
        if (potm.month < lastMonth) return null
        val seen = e?.awardSeen?.get("award:${potm.kind}:${potm.month}") ?: now
        val age = Duration.between(seen, now)
        if (age > Duration.ofDays(10)) return null
        val manager = awards.firstOrNull { it.kind == com.plbox.app.model.AwardKind.ManagerOfTheMonth && it.month == potm.month }
        val ours = potm.clubId in followed || manager?.clubId in followed
        return AwardSection(potm, manager) to (ours && age < Duration.ofDays(3))
    }

    private fun boot(): BootSection? {
        val board = e?.scorers
        if (board != null && board.leaders.isNotEmpty()) {
            val top = board.leaders.take(3)
            if ((top.firstOrNull()?.value ?: 0.0) <= 0.0) return null
            val ours = main?.let { board.byClub[it] }?.takeIf { l -> top.none { it.player.id == l.player.id } }
            return BootSection(top, ours)
        }
        return null
    }

    companion object {
        const val FOLLOWED = "followed"

        /** The Big game: both clubs in the top 8, lowest combined position. */
        fun pickBig(pool: List<Match>, rowOf: Map<String, StandingRow>): Match? = pool.filter { m ->
            val h = rowOf[m.home.club.id]?.position ?: 99
            val a = rowOf[m.away.club.id]?.position ?: 99
            h <= 8 && a <= 8
        }.minWithOrNull(compareBy({ (rowOf[it.home.club.id]?.position ?: 0) + (rowOf[it.away.club.id]?.position ?: 0) }, { it.kickoff }))

        /** The match the Big game card would show, for loading its H2H with the extras. */
        fun bigGameCandidate(c: TodayCore, now: Instant): Match? {
            val rowOf = c.table?.rows.orEmpty().associateBy { it.club.id }
            val rounds = TodayRules.rounds(c.all)
            val today = now.atZone(LONDON).toLocalDate()
            val pool = (TodayRules.roundFor(rounds, today)?.matches.orEmpty() + TodayRules.nextRound(rounds, today)?.matches.orEmpty())
                .filter { it.isUpcoming }
            return pickBig(pool, rowOf)
        }
    }
}
