package com.plbox.app.ui.matches

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.plbox.app.model.LeagueRules
import com.plbox.app.ui.components.LiveDot
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.rememberReducedMotion

/** How a scrubber token reads (design.md 3.2 MatchweekScrubber). */
enum class TokenState { Past, Current, Future }

private val TokenWidth = 44.dp
private val SelectedWidth = 56.dp
private val TokenHeight = 48.dp
private val TokenGap = 6.dp

/**
 * MatchweekScrubber (design.md 3.2): a 64 dp `LazyRow` of the 38 rounds. Past tokens sit on the well with a
 * caption numeral, the current one is volt, future ones are rings; the selected token is ink, 56 dp wide, and is
 * kept centred (animated with the spatial spec; a cut with reduced motion). A live round carries a 6 dp live dot
 * above its numeral. Tapping a token calls [onSelect] (the screen scrolls its pager).
 */
@Composable
fun MatchweekScrubber(
    selected: Int,
    stateOf: (Int) -> TokenState,
    live: Set<Int>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    position: (() -> Float)? = null,
) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (selected - 4).coerceAtLeast(0))
    val density = LocalDensity.current
    val reduced = rememberReducedMotion()
    // With [position] (the pager's currentPage + currentPageOffsetFraction) the row tracks the pager continuously,
    // so a swipe or a far tap glides the tokens with the pages instead of jumping once the page settles.
    if (position != null) LaunchedEffect(list) {
        androidx.compose.runtime.snapshotFlow { position() }.collect { p ->
            val viewport = list.layoutInfo.viewportSize.width
            if (viewport == 0) return@collect
            val token = with(density) { SelectedWidth.roundToPx() }
            val step = with(density) { (TokenWidth + TokenGap).roundToPx() }
            val base = kotlin.math.floor(p).toInt().coerceIn(0, LeagueRules.MATCHWEEKS - 1)
            val frac = (p - base).coerceIn(0f, 1f)
            list.scrollToItem(base, -((viewport - token) / 2).coerceAtLeast(0) + (frac * step).toInt())
        }
    }
    LaunchedEffect(selected) {
        if (position != null && list.layoutInfo.viewportSize.width > 0) return@LaunchedEffect
        val viewport = list.layoutInfo.viewportSize.width
        val token = with(density) { SelectedWidth.roundToPx() }
        val offset = -((viewport - token) / 2).coerceAtLeast(0)
        val index = (selected - 1).coerceIn(0, LeagueRules.MATCHWEEKS - 1)
        if (reduced || viewport == 0) list.scrollToItem(index, offset) else list.animateScrollToItem(index, offset)
    }
    LazyRow(
        state = list,
        modifier = modifier.fillMaxWidth().height(64.dp).testTag("scrubber"),
        contentPadding = PaddingValues(horizontal = Space.screen),
        horizontalArrangement = Arrangement.spacedBy(TokenGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(List(LeagueRules.MATCHWEEKS) { it + 1 }, key = { _, n -> n }) { _, n ->
            Token(n, n == selected, stateOf(n), n in live, onSelect)
        }
    }
}

@Composable
private fun Token(n: Int, selected: Boolean, state: TokenState, live: Boolean, onSelect: (Int) -> Unit) {
    val colors = PlTheme.colors
    val shape = RoundedCornerShape(Radii.smallTile)
    val (fill, on) = when {
        selected -> colors.ink to colors.onInk
        state == TokenState.Current -> colors.volt to colors.onVolt
        state == TokenState.Past -> colors.well to colors.caption
        else -> Color.Transparent to colors.onSurfaceVariant
    }
    val width by animateDpAsState(if (selected) SelectedWidth else TokenWidth, PlTheme.motion.fastSpatialSpec(), label = "token")
    val bg by animateColorAsState(fill, PlTheme.motion.fastEffectsSpec(), label = "tokenFill")
    val fg by animateColorAsState(on, PlTheme.motion.fastEffectsSpec(), label = "tokenText")
    val ring = !selected && state == TokenState.Future
    val description = buildString {
        append("Matchweek $n")
        if (state == TokenState.Current) append(", current")
        if (live) append(", live")
    }
    Box(
        Modifier
            .width(width)
            .height(TokenHeight)
            .clip(shape)
            .background(bg)
            .then(if (ring) Modifier.border(1.dp, colors.outlineVariant, shape) else Modifier)
            .clickable { onSelect(n) }
            .semantics {
                role = Role.Tab
                this.selected = selected
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        Text("$n", style = PlType.scoreS, color = fg)
        if (live) {
            LiveDot(
                Modifier.align(Alignment.TopCenter).padding(top = 5.dp).offset(y = 0.dp).size(6.dp),
                size = 6.dp,
                color = colors.live,
                pulse = false,
            )
        }
    }
}
