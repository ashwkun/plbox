package com.plbox.app.ui.match

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.data.matchcentre.CentreModel
import com.plbox.app.data.matchcentre.CommentaryLine
import com.plbox.app.ui.components.BallGlyph
import com.plbox.app.ui.components.CardColour
import com.plbox.app.ui.components.CardGlyph
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.SubGlyph
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/** Commentary types the Key filter keeps (content.md 4.8, Appendix A.4), checked against the recorded feed. */
internal object CommentaryKinds {
    private val KEY = setOf(
        "goal", "own goal", "penalty goal", "penalty won", "penalty lost", "penalty saved", "penalty miss", "penalty missed",
        "red card", "secondyellow card", "yellow card", "substitution", "post", "attempt saved", "added time",
        "start", "end 1", "end 2", "end 14", "contentious referee decisions",
    )
    private val PERIODS = setOf("start", "end 1", "end 2", "end 14", "end 3", "end 4", "end 5", "start delay", "end delay")

    fun isKey(c: CommentaryLine): Boolean = c.type in KEY || c.type.startsWith("penalty") || c.text.contains("VAR")
    fun isPeriod(c: CommentaryLine): Boolean = c.type in PERIODS
    fun isGoal(c: CommentaryLine): Boolean = c.type == "goal" || c.type == "own goal" || c.type == "penalty goal"

    /** What the page lists: everything after kick-off ("lineup" is the pre-match announcement, never shown). */
    fun shown(c: CommentaryLine): Boolean = c.type != "lineup"
}

/**
 * Commentary (content.md 4.8; design.md 3.8): chips Key | All; newest first live, oldest first after FT with a
 * "Latest first" toggle (a screen open at the whistle keeps newest first, [keptLive]); a 52 dp time column; older
 * pages load as the end nears; an "n new" pill while scrolled away from the top; the live blog link S4–S6.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MatchCommentarySection(
    model: CentreModel?,
    contentPadding: PaddingValues,
    keptLive: Boolean,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
) {
    val colors = PlTheme.colors
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var keyOnly by rememberSaveable { mutableStateOf(false) }
    val finished = model?.situation?.phase?.let { it.finished || it == com.plbox.app.data.matchcentre.Phase.Abandoned } == true
    var latestFirst by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val newestFirst = latestFirst ?: (!finished || keptLive)
    val all = model?.commentary
    val lines = remember(all, keyOnly, newestFirst) {
        val shown = all.orEmpty().filter { CommentaryKinds.shown(it) && (!keyOnly || CommentaryKinds.isKey(it)) }
        if (newestFirst) shown else shown.asReversed()
    }
    // "n new": the newest line the reader has seen at the top; lines above it arrived while scrolled away.
    var seenTop by rememberSaveable { mutableStateOf<String?>(null) }
    val atTop by remember { derivedStateOf { state.firstVisibleItemIndex == 0 } }
    LaunchedEffect(lines, atTop, newestFirst) {
        if (atTop || !newestFirst || seenTop == null) seenTop = lines.firstOrNull()?.key
    }
    val fresh = if (!newestFirst || atTop) 0 else lines.indexOfFirst { it.key == seenTop }.coerceAtLeast(0)

    // Older pages: newest first, the archive grows at the bottom as the reader nears it.
    LaunchedEffect(state, newestFirst, model?.commentaryMore) {
        if (!newestFirst || model?.commentaryMore != true) return@LaunchedEffect
        snapshotFlow { state.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 6 } }
            .distinctUntilChanged()
            .filter { it }
            .collect { onLoadMore() }
    }

    Box(Modifier.fillMaxSize()) {
        CentreList(contentPadding, state) {
            if (model == null) {
                sectionSkeleton(listOf(48, 52, 52, 52, 52))
                return@CentreList
            }
            if (!model.match.started) {
                item(key = "none") { EmptyState(R.drawable.ic_chat, "Commentary starts at kick-off.") }
                return@CentreList
            }
            item(key = "controls") {
                Row(
                    Modifier.padding(horizontal = Space.screen).padding(bottom = Space.s).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                        listOf("Key" to true, "All" to false).forEachIndexed { i, (label, key) ->
                            ToggleButton(
                                checked = keyOnly == key,
                                onCheckedChange = { keyOnly = key },
                                modifier = Modifier.height(40.dp),
                                shapes = if (i == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                                colors = ToggleButtonDefaults.colors(
                                    containerColor = colors.chip,
                                    contentColor = colors.onSurface,
                                    checkedContainerColor = colors.ink,
                                    checkedContentColor = colors.onInk,
                                ),
                            ) { Text(label, style = PlTheme.typography.labelLarge) }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (finished && !keptLive) {
                        ToggleButton(
                            checked = newestFirst,
                            onCheckedChange = { latestFirst = it },
                            modifier = Modifier.height(40.dp),
                            colors = ToggleButtonDefaults.colors(
                                containerColor = colors.chip,
                                contentColor = colors.onSurface,
                                checkedContainerColor = colors.ink,
                                checkedContentColor = colors.onInk,
                            ),
                        ) { Text("Latest first", style = PlTheme.typography.labelLarge) }
                    }
                }
            }
            if (lines.isEmpty()) {
                item(key = "empty") {
                    EmptyState(R.drawable.ic_chat, if (keyOnly) "No key moments yet." else "Commentary will appear here as it comes in.")
                }
            }
            items(lines.size, key = { lines[it].key }, contentType = { if (CommentaryKinds.isPeriod(lines[it])) 1 else 0 }) { i ->
                val c = lines[i]
                Box(Modifier.animateItem()) {
                    if (CommentaryKinds.isPeriod(c)) PeriodLine(c) else CommentaryRow(c, i, lines.size)
                }
            }
            if (newestFirst && model.commentaryMore) {
                item(key = "more") {
                    Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
                        if (loadingMore) CircularWavyProgressIndicator(Modifier.size(32.dp))
                        else Text("Earlier commentary", style = PlTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.clickable(role = Role.Button, onClick = onLoadMore).padding(12.dp))
                    }
                }
            }
            model.liveBlog?.let { blog ->
                item(key = "liveBlog") { LiveBlogRow(blog.url) }
            }
        }
        AnimatedVisibility(
            visible = fresh > 0,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = Space.s),
            enter = fadeIn(PlTheme.motion.fastEffectsSpec()) + scaleIn(PlTheme.motion.fastSpatialSpec(), initialScale = 0.8f),
            exit = fadeOut(PlTheme.motion.fastEffectsSpec()) + scaleOut(PlTheme.motion.fastSpatialSpec(), targetScale = 0.8f),
        ) {
            Row(
                Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(50))
                    .background(colors.ink)
                    .clickable(role = Role.Button, onClickLabel = "Show the newest") { scope.launch { state.animateScrollToItem(0) } }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PlIcon(R.drawable.ic_expand_more, null, size = 18.dp, tint = colors.volt, modifier = Modifier.rotate(180f))
                Text(if (fresh == 1) "1 new" else "$fresh new", style = PlTheme.typography.labelLarge, color = colors.onInk)
            }
        }
    }
}

/** A commentary entry: minute, type glyph, text. Goals sit on ink with a volt ball. */
@Composable
private fun CommentaryRow(c: CommentaryLine, index: Int, count: Int) {
    val colors = PlTheme.colors
    val goal = CommentaryKinds.isGoal(c)
    val key = CommentaryKinds.isKey(c)
    val bg = if (goal) colors.ink else colors.card
    val fg = if (goal) colors.onInk else colors.onSurface
    Row(
        Modifier
            .padding(horizontal = Space.screen)
            .padding(bottom = Space.groupGap)
            .fillMaxWidth()
            .clip(groupShape(index, count))
            .background(bg)
            .heightIn(min = 52.dp)
            .padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)
            .clearAndSetSemantics { contentDescription = listOfNotNull(c.minuteLabel?.let { "Minute $it" }, c.text).joinToString(". ") },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            c.minuteLabel ?: "",
            style = PlType.scoreXS,
            color = if (goal) colors.volt else if (key) colors.onSurface else colors.caption,
            modifier = Modifier.width(52.dp - 12.dp),
            textAlign = TextAlign.End,
        )
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { CommentaryGlyph(c, goal) }
        Text(
            c.text,
            style = PlTheme.typography.bodyMedium,
            fontWeight = if (key) FontWeight.Medium else null,
            color = fg,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Type glyphs for the types seen in the feed (goal, cards, substitution, corner, attempts, added time). */
@Composable
private fun CommentaryGlyph(c: CommentaryLine, goal: Boolean) {
    val colors = PlTheme.colors
    val quiet = colors.onSurfaceVariant
    when {
        goal -> BallGlyph(size = 18.dp, tint = colors.volt, contentDescription = null)
        c.type == "yellow card" -> CardGlyph(CardColour.Yellow, height = 14.dp)
        c.type == "secondyellow card" -> CardGlyph(CardColour.SecondYellow, height = 14.dp)
        c.type == "red card" -> CardGlyph(CardColour.Red, height = 14.dp)
        c.type == "substitution" -> SubGlyph(on = true, size = 18.dp)
        c.type == "added time" -> PlIcon(PlIcons.schedule, null, size = 16.dp, tint = quiet)
        c.text.contains("VAR") -> Text("VAR", style = PlType.score2XS, color = quiet)
        c.type == "corner" -> Canvas(Modifier.size(14.dp)) {
            drawRect(quiet, Offset(size.width * 0.2f, 0f), Size(2.dp.toPx(), size.height))
            drawRect(quiet, Offset(size.width * 0.2f, 0f), Size(size.width * 0.6f, size.height * 0.42f))
        }
        c.type.startsWith("attempt") || c.type == "miss" || c.type == "post" || c.type.startsWith("penalty") ->
            BallGlyph(size = 14.dp, tint = quiet, contentDescription = null)
        else -> Box(Modifier.size(5.dp).clip(RoundedCornerShape(50)).background(colors.outlineVariant))
    }
}

/** Kick-off, half-time and full-time entries: a centred well pill. */
@Composable
private fun PeriodLine(c: CommentaryLine) {
    val colors = PlTheme.colors
    Box(Modifier.fillMaxWidth().padding(vertical = Space.s), contentAlignment = Alignment.Center) {
        Text(
            c.text.trimEnd('.'),
            style = PlTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(horizontal = Space.screen + 16.dp)
                .clip(RoundedCornerShape(50))
                .background(colors.chip)
                .heightIn(min = 32.dp)
                .padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

/** The live blog, S4–S6 only, under our own label (its title is rewritten during play). */
@Composable
private fun LiveBlogRow(url: String) {
    val colors = PlTheme.colors
    val uri = LocalUriHandler.current
    Row(
        Modifier
            .padding(horizontal = Space.screen)
            .padding(top = Space.l)
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(com.plbox.app.ui.theme.Radii.groupOuter))
            .background(colors.card)
            .clickable(role = Role.Button, onClickLabel = "Open the live blog") { runCatching { uri.openUri(url) } }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PlIcon(R.drawable.ic_newspaper, null, size = 20.dp, tint = colors.onSurfaceVariant)
        Text("Premier League live blog", style = PlTheme.typography.titleSmall, color = colors.onSurface, modifier = Modifier.weight(1f))
        PlIcon(PlIcons.openInNew, null, size = 20.dp, tint = colors.primary)
    }
}
