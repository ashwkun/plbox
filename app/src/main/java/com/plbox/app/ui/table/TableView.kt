package com.plbox.app.ui.table

import com.plbox.app.data.Rounds
import com.plbox.app.data.Split
import com.plbox.app.data.TableModes
import com.plbox.app.data.record
import com.plbox.app.model.Club
import com.plbox.app.model.LeagueRules
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.Record
import com.plbox.app.model.Result
import com.plbox.app.model.Table
import com.plbox.app.model.Zone
import com.plbox.app.ui.Format
import java.time.Instant

/** Which table the screen shows (content.md 5.2). */
enum class TableMode {
    /** Outside a day window: STANDINGS, arrows since the round's first kick-off. */
    Official,
    /** Inside a day window, "Live": AsItStands, arrows vs Baseline. */
    AsItStands,
    /** Inside a day window, "Before today": Baseline, no arrows. */
    BeforeToday,
    /** MW_STANDINGS(N), arrows vs N−1. */
    Machine,
}

/** One TableRow, ready to draw (design.md 3.3). */
data class TableLine(
    val club: Club,
    /** Position in this view's split. */
    val position: Int,
    /** "5", or "=5" for a full tie. */
    val label: String,
    /** The split's record (P, GD, Pts columns). */
    val record: Record,
    val overall: Record,
    val home: Record,
    val away: Record,
    /** Places moved vs the reference (positive = up); null when the view has no arrows. */
    val movement: Int?,
    /** Oldest first. */
    val form: List<Result>,
    /** The club's live match (its chip replaces the form). */
    val playing: Match?,
    val next: Match?,
    /** Zone bar (Overall only). */
    val zone: Zone,
    /** Overall points behind the leader; for the leader, its lead over second as a negative number. */
    val gap: Int,
)

data class TableView(
    val mode: TableMode,
    val split: Split,
    val lines: List<TableLine>,
    /** "since Tue 1 Dec", "today", "vs matchweek 8"; null without arrows. */
    val arrowsLabel: String?,
    val preSeason: Boolean,
) {
    fun index(clubId: String) = lines.indexOfFirst { it.club.id == clubId }
}

object TableViews {
    /**
     * The table for [mode] and [split]: rows by the split's own positions, arrows against [reference] in the same
     * split, form from STANDINGS (TEAMFORM), the next fixture from SeasonIndex.
     */
    fun build(
        mode: TableMode,
        split: Split,
        table: Table,
        reference: Table?,
        arrowsLabel: String?,
        formFrom: Table,
        all: List<Match>,
        playing: Map<String, Match>,
        now: Instant,
        /** Form computed from results (the time machine, where MW_STANDINGS carries none). */
        formOf: Map<String, List<Result>>? = null,
    ): TableView {
        val preSeason = TableModes.preSeason(table)
        val formById = formFrom.rows.associateBy { it.club.id }
        val refPos = reference?.takeIf { !preSeason }?.rows?.associate { it.club.id to it.record(split).position }
        val sorted = if (preSeason) table.rows.sortedBy { it.club.shortName }
        else table.rows.sortedBy { it.record(split).position }
        val labels = TableModes.positionLabels(sorted, split)
        val leader = table.rows.minByOrNull { it.position }
        val second = table.rows.filter { it !== leader }.minByOrNull { it.position }
        val lines = sorted.map { r ->
            val pos = r.record(split).position
            val id = r.club.id
            TableLine(
                club = r.club,
                position = pos,
                label = if (preSeason) "" else labels[id] ?: "$pos",
                record = r.record(split),
                overall = r.overall,
                home = r.home,
                away = r.away,
                movement = refPos?.get(id)?.let { it - pos },
                form = formOf?.get(id) ?: formById[id]?.form ?: r.form,
                playing = if (mode == TableMode.AsItStands) playing[id] else null,
                next = nextFixture(id, all, now) ?: formById[id]?.next?.takeIf { it.state == MatchState.Scheduled },
                zone = if (split == Split.Overall && !preSeason) LeagueRules.zoneOf(pos) else Zone.None,
                gap = when {
                    leader == null -> 0
                    r === leader -> -((leader.overall.points - (second?.overall?.points ?: leader.overall.points)))
                    else -> leader.overall.points - r.overall.points
                },
            )
        }
        return TableView(mode, split, lines, if (preSeason) null else arrowsLabel, preSeason)
    }

    /** Each club's last five results (oldest first) from matchweeks 1..[matchweek], for MW_STANDINGS(N). */
    fun formAfter(all: List<Match>, matchweek: Int): Map<String, List<Result>> {
        val done = all.filter { it.matchweek <= matchweek && it.isFinished }.sortedBy { it.kickoff }
        val form = HashMap<String, ArrayDeque<Result>>()
        for (m in done) for (id in listOf(m.home.club.id, m.away.club.id)) {
            val r = m.resultFor(id) ?: continue
            val q = form.getOrPut(id) { ArrayDeque() }
            q.addLast(r)
            if (q.size > 5) q.removeFirst()
        }
        return form.mapValues { it.value.toList() }
    }

    /** The club's next unplayed match (SeasonIndex). */
    fun nextFixture(clubId: String, all: List<Match>, now: Instant): Match? =
        all.filter { it.involves(clubId) && it.state == MatchState.Scheduled && it.kickoff.isAfter(now) }.minByOrNull { it.kickoff }

    /** "since Tue 1 Dec" (London date of the round's first kick-off). */
    fun since(at: Instant): String = "since ${Format.shortDate(Rounds.londonDate(at))}"
}
