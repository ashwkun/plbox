package com.plbox.app.data.matchcentre

import com.plbox.app.data.pl.EventsDto
import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.data.pl.StandingsDto
import com.plbox.app.model.Match
import java.time.Instant

/**
 * Recorded Spurs v Fulham (2645324, Thu 3 Dec 2026, 1–1) under `test/resources/matchcentre/`: the replay's `pre`
 * (19:54) and `ft` (22:01) scenes, the match's CONTENT and FPL's fixture and players, trimmed.
 */
object CentreFixtures {
    inline fun <reified T> load(name: String): T =
        PlApi.json.decodeFromString(CentreFixtures::class.java.getResource("/matchcentre/$name")!!.readText())

    const val SPURS = "6"
    const val FULHAM = "54"
    val PRE_NOW: Instant = Instant.parse("2026-12-03T19:54:29Z")
    val FT_NOW: Instant = Instant.parse("2026-12-03T22:01:53Z")

    val matchFt: Match by lazy { PlMappers.match(load<MatchDto>("match_ft.json"))!! }
    val matchPre: Match by lazy { PlMappers.match(load<MatchDto>("match_pre.json"))!! }
    val weekFt: List<Match> by lazy { load<Page<MatchDto>>("mw13_ft.json").data.mapNotNull(PlMappers::match) }
    val weekPre: List<Match> by lazy { load<Page<MatchDto>>("mw13_pre.json").data.mapNotNull(PlMappers::match) }
    val tablesFt: CentreTables by lazy { CentreTables(PlMappers.table(load<StandingsDto>("standings_ft.json")), weekFt) }
    val tablesPre: CentreTables by lazy { CentreTables(PlMappers.table(load<StandingsDto>("standings_pre.json")), weekPre) }
    val commentaryFt: List<CommentaryLine> by lazy { CentreMappers.commentary(load<CommentaryPageDto>("commentary_ft.json").data) }
    val momentumFt: MomentumFacts by lazy { CentreMappers.momentum(load<MomentumCentreDto>("momentum_ft.json")) }
    val eventsFt by lazy { PlMappers.events(load<EventsDto>("events_ft.json"), SPURS, FULHAM) }
}
