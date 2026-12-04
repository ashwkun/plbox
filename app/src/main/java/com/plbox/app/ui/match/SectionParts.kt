package com.plbox.app.ui.match

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space

/** Every section page's content starts this far under the header (design.md 3.8), the same on every tab. */
internal val SECTION_TOP = 24.dp

/** A section page's list: [contentPadding] from the DetailScaffold plus [SECTION_TOP] on top. */
@Composable
internal fun SectionList(contentPadding: PaddingValues, content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = SECTION_TOP, bottom = contentPadding.calculateBottomPadding()),
        content = content,
    )
}

/**
 * The match's two data colours (home, away), resolved once per match with [ClubColors.dataPair] on the card surface,
 * for every data drawing on every tab: stat bars, momentum bars, legend dots, goal markers, H2H and possession.
 */
@Composable
internal fun rememberMatchColors(match: com.plbox.app.model.Match): Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color> {
    val colors = com.plbox.app.ui.theme.PlTheme.colors
    return androidx.compose.runtime.remember(match.home.club.id, match.away.club.id, colors.card, colors.isDark) {
        com.plbox.app.ui.theme.ClubColors.dataPair(match.home.club.palette, match.away.club.palette, colors.card, colors.isDark, colors.onSurfaceVariant)
    }
}

/**
 * [content] with ScoreLineRow's follow tint and edge bars off: the row sees no followed club, while the match keeps
 * exactly the alerts state it has (belled stands in for followed, muted stays muted). For lists where every row is
 * a followed club's (previous meetings).
 */
@Composable
internal fun NoFollowTint(m: com.plbox.app.model.Match, content: @Composable () -> Unit) {
    val settings = com.plbox.app.ui.nav.LocalSettings.current
    if (!settings.followsEither(m)) return content()
    val watching = settings.alertsOn(m)
    val plain = settings.copy(followed = emptySet(), belled = if (watching) settings.belled + m.id else settings.belled - m.id)
    androidx.compose.runtime.CompositionLocalProvider(com.plbox.app.ui.nav.LocalSettings provides plain, content = content)
}

/** Final-size card skeletons while MatchDetail loads. */
internal fun LazyListScope.sectionSkeleton(heights: List<Int> = listOf(228, 160, 160)) {
    item(key = "skeleton") {
        Column(Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.l), verticalArrangement = Arrangement.spacedBy(Space.cardGap)) {
            heights.forEach { h -> Skeleton(Modifier.fillMaxWidth().height(h.dp), androidx.compose.foundation.shape.RoundedCornerShape(Radii.card)) }
        }
    }
}
