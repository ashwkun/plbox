package com.plbox.app.ui.match

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.data.ext.MatchEnrich
import com.plbox.app.data.ext.TvListing
import com.plbox.app.data.matchcentre.Phase
import com.plbox.app.model.Match
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.theme.PlTheme

/** The TV glyph (Material Symbols Rounded "tv"). */
internal val TV_ICON = R.drawable.ic_tv

/**
 * E2 in the header's info band (S1–S6): the TV glyph and the primary UK channel ("Sky Sports Main Event"), as the
 * band's last part. Nothing for S0, from full time on, for a blackout or an unknown channel (never "No TV").
 */
@Composable
internal fun TvInfoPart(tv: TvListing) {
    val colors = PlTheme.colors
    Row(
        Modifier.clearAndSetSemantics { contentDescription = "On TV: ${tv.primary}" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PlIcon(TV_ICON, null, size = 16.dp, tint = colors.onInkVariant)
        Text(tv.primary, style = PlTheme.typography.labelMedium, color = colors.onInkVariant, maxLines = 1)
    }
}

/** The header's TV listing for [m] in [phase] (S1–S6 only), from LocalMatchExtras. */
@Composable
internal fun headerTv(m: Match, phase: Phase?): TvListing? {
    val tv = LocalMatchExtras.current.tv ?: return null
    if (phase == Phase.Quiet || !MatchEnrich.tvShown(m)) return null
    return tv
}

/**
 * Preview block 8's first row (content.md E2): the TV glyph and "On Sky Sports Main Event · also Sky Sports Premier
 * League", above the officials and managers. The "also" channel takes its own quieter line, so a channel name never
 * breaks across two.
 */
@Composable
internal fun TvRow(tv: TvListing, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .padding(bottom = 12.dp)
            .clearAndSetSemantics { contentDescription = tv.line },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlIcon(TV_ICON, null, size = 20.dp, tint = colors.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Column {
            Text("On ${tv.primary}", style = PlTheme.typography.bodyMedium, color = colors.onSurface)
            tv.also?.let { Text("also $it", style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
        }
    }
}
