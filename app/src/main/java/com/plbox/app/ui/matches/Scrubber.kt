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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plbox.app.model.LeagueRules
import com.plbox.app.ui.components.LiveDot
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.rememberReducedMotion

/** How a scrubber token reads (design.md 3.2 MatchweekScrubber). */
enum class TokenState { Past, Current, Future }

/** Every token sits in a fixed slot (A27): only the drawing changes with the selection, never the layout. */
private val SlotWidth = 56.dp
private val TokenWidth = 44.dp
private val TokenHeight = 48.dp
private val TokenGap = 6.dp

/**
 * MatchweekScrubber (design.md 3.2): a 64 dp `LazyRow` of the 38 rounds. Past tokens sit on the well with a
 * caption numeral, the current one is volt, future ones are rings; the selected token is ink, 56 dp wide, and is
 * kept centred (animated with the spatial spec; a cut with reduced motion). A live round carries a 6 dp live dot
 * above its numeral. Tapping a token calls [onSelect] (the screen scrolls its pager).
 *
 * Layout never moves under the finger (A27): every token has a fixed 56 dp slot, a token draws 44 dp wide in it,
 * and the selection is an ink indicator that slides from slot to slot (animateDpAsState, fastSpatial) under a
 * numeral that scales up in its graphics layer.
 */
@Composable
fun MatchweekScrubber(
    selected: Int,
    stateOf: (Int) -> TokenState,
    live: Set<Int>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    position: (() -> Float)? = null,
    /** Under the selected number: the round's dates, "5–7 Dec", so the page needs no subtitle. */
    caption: (Int) -> String? = { null },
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
            val token = with(density) { SlotWidth.roundToPx() }
            val step = with(density) { (SlotWidth + TokenGap).roundToPx() }
            val base = kotlin.math.floor(p).toInt().coerceIn(0, LeagueRules.MATCHWEEKS - 1)
            val frac = (p - base).coerceIn(0f, 1f)
            list.scrollToItem(base, -((viewport - token) / 2).coerceAtLeast(0) + (frac * step).toInt())
        }
    }
    LaunchedEffect(selected) {
        if (position != null && list.layoutInfo.viewportSize.width > 0) return@LaunchedEffect
        val viewport = list.layoutInfo.viewportSize.width
        val token = with(density) { SlotWidth.roundToPx() }
        val offset = -((viewport - token) / 2).coerceAtLeast(0)
        val index = (selected - 1).coerceIn(0, LeagueRules.MATCHWEEKS - 1)
        if (reduced || viewport == 0) list.scrollToItem(index, offset) else list.animateScrollToItem(index, offset)
    }
    // The sliding selection: its x in content coordinates, drawn behind the row at x minus the scroll (slots are all
    // one width, so the scroll in pixels is exact).
    val ink = PlTheme.colors.ink
    val indicatorX by animateDpAsState(
        (SlotWidth + TokenGap) * (selected - 1).coerceAtLeast(0),
        if (reduced) androidx.compose.animation.core.snap() else PlTheme.motion.fastSpatialSpec(),
        label = "scrubberIndicator",
    )
    LazyRow(
        state = list,
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .drawBehind {
                val step = (SlotWidth + TokenGap).toPx()
                val scroll = list.firstVisibleItemIndex * step + list.firstVisibleItemScrollOffset
                val x = Space.screen.toPx() + indicatorX.toPx() - scroll
                val h = TokenHeight.toPx()
                drawRoundRect(
                    ink, topLeft = Offset(x, (size.height - h) / 2f), size = Size(SlotWidth.toPx(), h),
                    cornerRadius = CornerRadius(Radii.smallTile.toPx()),
                )
            }
            .testTag("scrubber"),
        contentPadding = PaddingValues(horizontal = Space.screen),
        horizontalArrangement = Arrangement.spacedBy(TokenGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(List(LeagueRules.MATCHWEEKS) { it + 1 }, key = { _, n -> n }) { _, n ->
            Token(n, n == selected, stateOf(n), n in live, onSelect, if (n == selected) caption(n) else null)
        }
    }
}

@Composable
private fun Token(n: Int, selected: Boolean, state: TokenState, live: Boolean, onSelect: (Int) -> Unit, caption: String? = null) {
    val colors = PlTheme.colors
    val shape = RoundedCornerShape(Radii.smallTile)
    val (fill, on) = when {
        // The sliding indicator is the selected token's fill.
        selected -> Color.Transparent to colors.onInk
        state == TokenState.Current -> colors.volt to colors.onVolt
        state == TokenState.Past -> colors.well to colors.caption
        else -> Color.Transparent to colors.onSurfaceVariant
    }
    val scale by androidx.compose.animation.core.animateFloatAsState(if (selected) 1.12f else 1f, PlTheme.motion.fastSpatialSpec(), label = "token")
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
            .width(SlotWidth)
            .height(TokenHeight)
            .clip(shape)
            .clickable { onSelect(n) }
            .semantics {
                role = Role.Tab
                this.selected = selected
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(TokenWidth)
                .height(TokenHeight)
                .clip(shape)
                .background(bg)
                .then(if (ring) Modifier.border(1.dp, colors.outlineVariant, shape) else Modifier),
        )
        if (caption != null) {
            androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$n", style = PlType.scoreS, color = fg, maxLines = 1)
                Text(caption, style = PlTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp), color = fg.copy(alpha = 0.8f), maxLines = 1, softWrap = false)
            }
        } else {
            Text("$n", style = PlType.scoreS, color = fg, modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
        }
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
