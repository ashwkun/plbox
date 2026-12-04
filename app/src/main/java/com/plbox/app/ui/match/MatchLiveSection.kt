package com.plbox.app.ui.match

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.data.matchcentre.CentreBuilder
import com.plbox.app.data.matchcentre.CentreModel
import com.plbox.app.data.matchcentre.ElsewhereRow
import com.plbox.app.data.matchcentre.KeyMoments
import com.plbox.app.data.matchcentre.LiveLayout
import com.plbox.app.data.matchcentre.LiveModel
import com.plbox.app.data.matchcentre.LiveSlot
import com.plbox.app.data.matchcentre.Moment
import com.plbox.app.data.matchcentre.SummaryLayout
import com.plbox.app.data.matchcentre.SummaryModel
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.InkPanel
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.ScoreLineRow
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.rememberEntrance
import com.plbox.app.ui.components.revealed
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape

/** Key events in a live layout: the latest 12, then "All" (content.md 4.5 block 5). */
private const val LIVE_MOMENTS = 12

/**
 * Live (S4–S6) and Summary (S7–S9 Abandoned) (content.md 4.5, 4.6; design.md 3.8). One list in a fixed block order
 * per layout; blocks enter and leave in their own slot, so nothing moves. [model] is null while the centre builds.
 * [keptLive]: the screen was open at the whistle, so the live order stays (4.5 "Full time with the screen open").
 */
@Composable
internal fun MatchLiveSection(
    model: CentreModel?,
    contentPadding: PaddingValues,
    keptLive: Boolean,
    onSection: (String) -> Unit,
) {
    val state = rememberLazyListState()
    val stagger = rememberStagger()
    var allMoments by rememberSaveable { mutableStateOf(false) }
    // E1: Summary block 4 leads with Top rated once ratings are final (content.md "Fourth update").
    val rated = LocalMatchExtras.current.ratings?.takeIf { it.final && it.hasTopRated() }
    val media = com.plbox.app.ui.media.LocalMatchMedia.current
    // After the whistle with the screen open, highlights animate in only when the reader is at the top (within
    // 24 dp of it), read the moment they arrive, before the list inserts them; otherwise they slot in silently.
    val topSlop = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.toPx() }
    val highlightsAtTop = remember(model?.summary?.highlights != null) {
        state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset < topSlop
    }
    CentreList(contentPadding, state) {
        if (model == null) {
            sectionSkeleton(listOf(152, 228, 160))
            return@CentreList
        }
        val live = model.live
        val summary = model.summary
        when {
            live != null -> liveBlocks(model, live, stagger, allMoments, { allMoments = true }, onSection)
            summary != null && keptLive -> afterWhistleBlocks(model, summary, state, stagger, onSection, rated, media, highlightsAtTop)
            summary != null -> summaryBlocks(model, summary, stagger, allMoments, { allMoments = true }, onSection, rated, media)
            else -> item(key = "none") {
                EmptyState(R.drawable.ic_bolt, "Goals, cards and changes will appear here as they happen.")
            }
        }
    }
}

// ---- Live (4.5) ----------------------------------------------------------------------------------------

private fun LazyListScope.liveBlocks(
    model: CentreModel,
    live: LiveModel,
    stagger: Stagger,
    allMoments: Boolean,
    onAll: () -> Unit,
    onSection: (String) -> Unit,
) {
    // Fixed slots in the 4.5 order. A slot whose source hasn't answered holds a final-size skeleton under its own
    // key, and the content crossfades in inside it: nothing is ever inserted above what the reader is looking at.
    val m = model.match
    val pending = live.pending
    if (live.layout == LiveLayout.HalfTime) {
        live.ht?.let { ht ->
            block("ht", stagger) {
                SectionHeader("Half-time", top = 0.dp)
                HtCardView(ht, m)
            }
        }
    } else if (live.now.isNotEmpty() || LiveSlot.Now in pending) {
        block("now", stagger) {
            SectionHeader("Now", top = 0.dp)
            Slot(LiveSlot.Now in pending, NOW_SKELETON) { NowBlock(live.now, m) }
        }
    }
    if (live.xi.isNotEmpty()) {
        block("xi", stagger) {
            SectionHeader("Starting XIs", action = "Line-ups", onAction = { onSection(CentreBuilder.LINEUPS) })
            XiBlock(live.xi, m) { onSection(CentreBuilder.LINEUPS) }
        }
    }
    if (live.momentum != null || LiveSlot.Momentum in pending) {
        block("momentum", stagger) {
            Slot(LiveSlot.Momentum in pending, MOMENTUM_SKELETON, Modifier.padding(top = Space.sectionAbove)) {
                live.momentum?.let { mb ->
                    MomentumCard(m, mb, model.names::surname, Modifier.padding(start = Space.screen, end = Space.screen, top = Space.sectionAbove), added = model.header.added)
                }
            }
        }
    }
    if (live.asItStands != null || LiveSlot.AsItStands in pending) {
        block("asItStands", stagger) {
            Slot(LiveSlot.AsItStands in pending, AS_IT_STANDS_SKELETON, Modifier.padding(top = Space.sectionAbove)) {
                live.asItStands?.let { AsItStandsCard(it) }
            }
        }
    }
    if (live.moments.isNotEmpty()) {
        val shown = if (allMoments) live.moments else live.moments.take(LIVE_MOMENTS)
        val more = live.moments.size - shown.size
        block("momentsHead", stagger) {
            SectionHeader("Key events", action = if (more > 0) "All" else null, onAction = onAll)
        }
        momentItems(momentRows(shown), m, model.names, model.focusClubId, stagger = stagger)
        if (more > 0) moreRow("momentsAll", "All key events (${live.moments.size})", onAll)
    }
    if (live.keyStats != null || LiveSlot.KeyStats in pending) {
        block("keyStats", stagger) {
            SectionHeader("Key stats", action = "All stats", onAction = { onSection(CentreBuilder.STATS) })
            Slot(LiveSlot.KeyStats in pending, KEY_STATS_SKELETON) { live.keyStats?.let { KeyStatsCard(it, m) } }
        }
    }
    elsewhere(model.elsewhere)
}

/** Final-size skeleton heights (dp) of the live slots that load on their own. */
private const val NOW_SKELETON = 168
private const val MOMENTUM_SKELETON = 236
private const val AS_IT_STANDS_SKELETON = 340
private const val KEY_STATS_SKELETON = 264

/**
 * One slot's content, or its final-size skeleton while [pending]: a crossfade inside the slot (defaultEffects),
 * so the slot keeps its key and its place in the list.
 */
@Composable
private fun Slot(pending: Boolean, skeletonHeight: Int, skeletonModifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.animation.Crossfade(pending, animationSpec = PlTheme.motion.defaultEffectsSpec(), label = "slot") { wait ->
        if (wait) {
            Skeleton(
                skeletonModifier.padding(horizontal = Space.screen).fillMaxWidth().height(skeletonHeight.dp),
                RoundedCornerShape(com.plbox.app.ui.theme.Radii.card),
            )
        } else {
            androidx.compose.foundation.layout.Column { content() }
        }
    }
}

// ---- Summary (4.6) ---------------------------------------------------------------------------------------

private fun LazyListScope.summaryBlocks(
    model: CentreModel,
    s: SummaryModel,
    stagger: Stagger,
    allMoments: Boolean,
    onAll: () -> Unit,
    onSection: (String) -> Unit,
    rated: com.plbox.app.data.ext.Ratings? = null,
    media: com.plbox.app.ui.media.MatchMedia? = null,
) {
    val m = model.match
    s.banner?.let { b -> block("banner", stagger) { BannerCard(b) } }
    s.highlights?.let { h -> block("highlights", stagger) { HighlightsTile(h, m) } }
    val archived = s.layout == SummaryLayout.Archived
    if (!archived) s.whatItMeans?.let { w -> whatItMeans(model, w, stagger) }
    moments(model, s.moments, stagger, allMoments, onAll)
    photosBlock(media, stagger)
    topPerformers(model, s.top, stagger, rated)
    s.momentum?.let { mb ->
        block("momentum", stagger) {
            MomentumCard(m, mb, model.names::surname, Modifier.padding(start = Space.screen, end = Space.screen, top = Space.sectionAbove))
        }
    }
    s.keyStats?.let { ks ->
        block("keyStats", stagger) {
            SectionHeader("Key stats", action = "All stats", onAction = { onSection(CentreBuilder.STATS) })
            KeyStatsCard(ks, m)
        }
    }
    if (archived) s.whatItMeans?.let { w -> whatItMeans(model, w, stagger) }
    if (s.reading.isNotEmpty()) {
        block("reading", stagger) {
            SectionHeader("Report and reaction")
            ReadingList(s.reading, m)
            ReactionVideos(com.plbox.app.ui.media.LocalMatchMedia.current?.reactions.orEmpty())
        }
    }
    elsewhere(model.elsewhere)
    if (!s.info.isEmpty) {
        block("info", stagger) {
            SectionHeader("Match info")
            MatchInfoCard(s.info, m)
        }
    }
}

/**
 * Full time with the screen open (4.5): Now leaves, As it stands is swapped in place for What it means, key events
 * keep newest first. Highlights join at the top only while the list is at the top; the rest of the Summary joins
 * below, so nothing above the reader moves.
 */
private fun LazyListScope.afterWhistleBlocks(
    model: CentreModel,
    s: SummaryModel,
    state: LazyListState,
    stagger: Stagger,
    onSection: (String) -> Unit,
    rated: com.plbox.app.data.ext.Ratings? = null,
    media: com.plbox.app.ui.media.MatchMedia? = null,
    highlightsAtTop: Boolean = false,
) {
    val m = model.match
    s.highlights?.let { h ->
        item(key = "highlights") {
            if (highlightsAtTop) {
                // At the top: the tile grows in above Momentum and the list keeps showing it.
                val shown = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
                androidx.compose.animation.AnimatedVisibility(
                    shown,
                    enter = androidx.compose.animation.expandVertically(PlTheme.motion.defaultSpatialSpec()) +
                        androidx.compose.animation.fadeIn(PlTheme.motion.defaultEffectsSpec()),
                ) { HighlightsTile(h, m) }
                androidx.compose.runtime.LaunchedEffect(Unit) { state.requestScrollToItem(0) }
            } else {
                // Scrolled away: inserted above the reader without a movement (the list holds its anchor).
                HighlightsTile(h, m)
            }
        }
    }
    s.momentum?.let { mb ->
        block("momentum", stagger) {
            MomentumCard(m, mb, model.names::surname, Modifier.padding(start = Space.screen, end = Space.screen, top = Space.sectionAbove))
        }
    }
    s.whatItMeans?.let { w -> whatItMeans(model, w, stagger) }
    if (s.moments.isNotEmpty()) {
        block("momentsHead", stagger) { SectionHeader("Key events") }
        momentItems(momentRows(s.moments.asReversed()), m, model.names, model.focusClubId, stagger = stagger)
    }
    photosBlock(media, stagger)
    s.keyStats?.let { ks ->
        block("keyStats", stagger) {
            SectionHeader("Key stats", action = "All stats", onAction = { onSection(CentreBuilder.STATS) })
            KeyStatsCard(ks, m)
        }
    }
    elsewhere(model.elsewhere)
    topPerformers(model, s.top, stagger, rated)
    if (s.reading.isNotEmpty()) {
        block("reading", stagger) {
            SectionHeader("Report and reaction")
            ReadingList(s.reading, m)
            ReactionVideos(com.plbox.app.ui.media.LocalMatchMedia.current?.reactions.orEmpty())
        }
    }
    if (!s.info.isEmpty) {
        block("info", stagger) {
            SectionHeader("Match info")
            MatchInfoCard(s.info, m)
        }
    }
}

// ---- Shared blocks --------------------------------------------------------------------------------------

private fun LazyListScope.whatItMeans(model: CentreModel, w: com.plbox.app.data.matchcentre.WhatItMeans, stagger: Stagger) {
    block("whatItMeans", stagger) {
        SectionHeader("What it means")
        WhatItMeansCard(w, model.match)
    }
}

/** Chronological key events, with other subs and yellows folded under "Show all (n)" (4.6 block 3). */
private fun LazyListScope.moments(model: CentreModel, all: List<Moment>, stagger: Stagger, expanded: Boolean, onAll: () -> Unit) {
    if (all.isEmpty()) return
    val folded = all.count(KeyMoments::folded)
    val shown = if (expanded || folded == 0) all else all.filterNot(KeyMoments::folded)
    block("momentsHead", stagger) { SectionHeader("Key events") }
    momentItems(momentRows(shown), model.match, model.names, model.focusClubId, stagger = stagger)
    if (shown.size < all.size) moreRow("momentsAll", "Show all (${all.size})", onAll)
}

private fun LazyListScope.topPerformers(model: CentreModel, t: com.plbox.app.data.matchcentre.TopPerformers?, stagger: Stagger, rated: com.plbox.app.data.ext.Ratings?) {
    val fpl = t?.takeIf { it.players.isNotEmpty() }
    if (rated != null) {
        // E1: Top rated (both sides' top-rated players), then the FPL bonus card underneath as before.
        block("top", stagger) {
            SectionHeader("Top rated", subtitle = rated.caption)
            TopRatedCard(model.match, rated)
            if (fpl != null) {
                FplBonusLabel(fpl.provisional)
                TopPerformersCard(fpl, model.match, model.names)
            }
        }
        return
    }
    if (fpl == null) return
    block("top", stagger) {
        SectionHeader("Top performers", subtitle = if (fpl.provisional) "FPL bonus · provisional" else "FPL bonus")
        TopPerformersCard(fpl, model.match, model.names)
    }
}

private fun LazyListScope.elsewhere(rows: List<ElsewhereRow>) {
    if (rows.isEmpty()) return
    item(key = "elsewhereHead") { SectionHeader("Elsewhere", modifier = motionItem()) }
    rows.forEachIndexed { i, r ->
        item(key = "elsewhere:${r.match.id}") {
            ScoreLineRow(
                r.match,
                motionItem()
                    .padding(horizontal = Space.screen)
                    .padding(top = if (i == 0) 0.dp else Space.groupGap),
                shape = groupShape(i, rows.size),
                sharedFrom = "match-elsewhere",
                tag = r.tag,
            )
        }
    }
}

/** A list block keyed [key], with the first-load stagger and `animateItem`. */
private fun LazyListScope.block(key: String, stagger: Stagger, content: @Composable LazyItemScope.() -> Unit) {
    item(key = key, contentType = key) {
        val order = remember(key) { stagger.orderFor(key) }
        val entrance = if (order != null) Modifier.revealed(rememberEntrance(order, key = key)) else Modifier
        androidx.compose.foundation.layout.Column(motionItem().then(entrance)) {
            androidx.compose.runtime.CompositionLocalProvider(LocalEntranceOrder provides order) { content() }
        }
    }
}

/** "All key events (14)" / "Show all (18)": a full-width text action under the list. */
private fun LazyListScope.moreRow(key: String, label: String, onClick: () -> Unit) {
    item(key = key) {
        val colors = PlTheme.colors
        Box(
            motionItem()
                .padding(horizontal = Space.screen)
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(50))
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = PlTheme.typography.labelLarge, color = colors.primary)
                PlIcon(R.drawable.ic_expand_more, null, size = 20.dp, tint = colors.primary)
            }
        }
    }
}

/** "Abandoned after 67' · awaiting a decision" (4.6 S9 Abandoned): an ink banner over the list. */
@Composable
private fun BannerCard(text: String) {
    val colors = PlTheme.colors
    InkPanel(
        Modifier.padding(horizontal = Space.screen, vertical = Space.s).fillMaxWidth().heightIn(min = 56.dp),
        shape = RoundedCornerShape(com.plbox.app.ui.theme.Radii.groupOuter),
    ) {
        Row(
            Modifier.align(Alignment.CenterStart).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PlIcon(R.drawable.ic_error, null, size = 20.dp, tint = colors.volt)
            Text(text, style = PlTheme.typography.titleSmall, color = colors.onInk)
        }
    }
}
