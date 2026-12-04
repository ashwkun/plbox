package com.plbox.app.ui.matches

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.plbox.app.PlboxApp
import com.plbox.app.data.ext.MatchEnrich
import com.plbox.app.data.ext.TvListing
import com.plbox.app.model.Match

/** E2 on the Matches rows: UK TV by PL match id for the unplayed matches of the current and next round. */
internal val LocalMatchesTv = compositionLocalOf { emptyMap<String, TvListing>() }

/**
 * Loads the UK channels for [season]'s current and next round (one LiveScore call for all of them, cached for hours;
 * a 365Scores payload already cached wins). Empty until it lands or when it fails: rows simply have no channel.
 */
@Composable
internal fun rememberMatchesTv(app: PlboxApp, season: SeasonRounds?): Map<String, TvListing> {
    val matches = remember(season) {
        season?.let { s -> (s.page(s.defaultRound).matches + s.page(s.defaultRound + 1).matches).distinctBy(Match::id) }.orEmpty()
    }
    val key = remember(matches) { matches.filter { it.isUpcoming }.joinToString(",") { "${it.id}@${it.kickoff}" } }
    return produceState(emptyMap(), key) {
        if (key.isNotEmpty()) value = MatchEnrich.tvFor(app.http, matches)
    }.value
}

/** The row's sub-line with the broadcaster ("Sky Sports") for an unplayed match: "in 2 h · Sky Sports". */
internal fun withTv(subLine: String?, m: Match, tv: Map<String, TvListing>): String? {
    val b = tv[m.id]?.broadcaster?.takeIf { m.isUpcoming } ?: return subLine
    return if (subLine == null) b else "$subLine · $b"
}
