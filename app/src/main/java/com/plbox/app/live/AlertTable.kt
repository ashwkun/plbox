package com.plbox.app.live

import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.Table

/** A club's place under AsItStands against its Baseline (content.md A.2), plus whether it can still change today. */
data class TableImpact(val position: Int, val baseline: Int, val points: Int, val provisional: Boolean) {
    val moved get() = position != baseline
}

/**
 * The table maths behind "As it stands" and TableImpact (content.md A.2), pure. Inputs are STANDINGS
 * ([TableContext.rows]), the day window's matches and which of their finished results STANDINGS already counts.
 */
object AlertTable {

    /** STANDINGS rows as [TableLine]s, in STANDINGS order (its order breaks ties no rule here settles). */
    fun lines(t: Table): List<TableLine> = t.rows.sortedBy { it.position }.map {
        TableLine(it.club.id, it.overall.played, it.overall.points, it.overall.goalsFor, it.overall.goalsAgainst, it.club.shortName)
    }

    /**
     * Which of [today]'s finished matches STANDINGS already counts: a result is counted when both clubs' `played`
     * reaches their FullTime count in the season ([season], SeasonIndex).
     */
    fun counted(rows: List<TableLine>, today: List<Match>, season: List<Match>): Set<String> {
        val byClub = rows.associateBy { it.clubId }
        fun finished(club: String) = season.count { it.state == MatchState.FullTime && it.involves(club) }
        return today.filter { it.state == MatchState.FullTime }.filter { m ->
            listOf(m.home.club.id, m.away.club.id).all { c -> (byClub[c]?.played ?: 0) >= finished(c) }
        }.map { it.id }.toSet()
    }

    /** Ranked by points, goal difference, goals for; ties keep their STANDINGS order. */
    fun rank(rows: List<TableLine>): List<TableLine> =
        rows.withIndex().sortedWith(
            compareByDescending<IndexedValue<TableLine>> { it.value.points }
                .thenByDescending { it.value.goalsFor - it.value.goalsAgainst }
                .thenByDescending { it.value.goalsFor }
                .thenBy { it.index },
        ).map { it.value }

    private fun apply(rows: List<TableLine>, m: Match, sign: Int): List<TableLine> {
        val h = m.home.score ?: return rows
        val a = m.away.score ?: return rows
        fun pts(f: Int, ag: Int) = if (f > ag) 3 else if (f == ag) 1 else 0
        return rows.map { r ->
            when (r.clubId) {
                m.home.club.id -> r.copy(played = r.played + sign, points = r.points + sign * pts(h, a), goalsFor = r.goalsFor + sign * h, goalsAgainst = r.goalsAgainst + sign * a)
                m.away.club.id -> r.copy(played = r.played + sign, points = r.points + sign * pts(a, h), goalsFor = r.goalsFor + sign * a, goalsAgainst = r.goalsAgainst + sign * h)
                else -> r
            }
        }
    }

    /** Baseline: TableAt(the day's first kick-off) = STANDINGS minus today's counted results. */
    fun baseline(ctx: TableContext): List<TableLine> =
        rank(ctx.today.filter { it.id in ctx.counted }.fold(ctx.rows) { rows, m -> apply(rows, m, -1) })

    /** AsItStands: STANDINGS plus today's live and finished results it doesn't count yet (abandoned excluded). */
    fun asItStands(ctx: TableContext): List<TableLine> =
        rank(
            ctx.today.filter { m ->
                m.id !in ctx.counted && !m.abandoned && (m.state == MatchState.Live || m.state == MatchState.HalfTime || m.state == MatchState.FullTime)
            }.fold(ctx.rows) { rows, m -> apply(rows, m, +1) },
        )

    fun position(rows: List<TableLine>, clubId: String): Int? = rows.indexOfFirst { it.clubId == clubId }.takeIf { it >= 0 }?.plus(1)

    /** [clubId]'s AsItStands place against Baseline; provisional while another match that day is live or to play. */
    fun impact(ctx: TableContext, clubId: String, matchId: String? = null): TableImpact? {
        val now = asItStands(ctx)
        val pos = position(now, clubId) ?: return null
        val base = position(baseline(ctx), clubId) ?: return null
        val pts = now.first { it.clubId == clubId }.points
        val open = ctx.today.any { it.id != matchId && !it.abandoned && (it.state == MatchState.Scheduled || it.isLive) }
        return TableImpact(pos, base, pts, open)
    }
}
