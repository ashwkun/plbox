package com.plbox.app.ui.matches

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import com.plbox.app.ui.components.plAnimateItem
import com.plbox.app.ui.nav.sharedScoreBug
import com.plbox.app.ui.components.Entrance
import com.plbox.app.ui.components.rememberEntrance
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.data.Settings
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.BugText
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.CountUpNumber
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.LiveDot
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.ScoreLineRow
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.SkeletonLine
import com.plbox.app.ui.components.rememberReveal
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Shared-element origin of the Matches rows (see `SharedKeys`). */
internal const val FROM_MATCHES = "matches"
/** Origins for the round's "biggest win" tile and its moved-match rows (A7). */
internal const val FROM_MW_NUMBERS = "matches-numbers"
internal const val FROM_MOVED = "matches-moved"

/** What "My clubs" shows when the page has none of them: the next one and its round. */
data class NextForMine(val clubName: String?, val date: LocalDate?, val round: Int?)

/**
 * One page of the Matches pager (design.md 3.2, content.md 5.1): the round summary, day groups of ScoreLineRows,
 * pointers for matches moved elsewhere and, on a finished page, the link to the table after it. [view] null is
 * the loading state (final-size skeletons).
 */
@Composable
fun RoundPageList(
    view: PageView?,
    error: String?,
    onRetry: () -> Unit,
    live: PageLive?,
    highlights: Set<String>,
    filter: MatchFilter,
    state: LazyListState,
    contentPadding: PaddingValues,
    now: Instant,
    mineNext: NextForMine?,
    onGoTo: (Int) -> Unit,
    onShowAll: () -> Unit,
    onOpened: () -> Unit,
    opened: Boolean,
    positions: Map<String, com.plbox.app.model.StandingRow> = emptyMap(),
) {
    val settings = LocalSettings.current
    val today = remember(now) { Format.date(now) }
    val opening = remember(view?.number, view != null) { view?.openingGroup(today) ?: 0 }
    // Opening position (content.md 5.1, A27), once per page and before its first layout: the list is asked for the
    // opening group's day header in composition (requestScrollToItem), so the first frame is already there and
    // nothing jumps. The tail spacer below is sized in the same measure from the heights of the items from that
    // header to the end, so the header reaches the top even when it is the page's last group (live2).
    val heights = remember(view?.number) { HashMap<Any, Int>() }
    val tailKeys = remember(view, opening, filter) { view?.let { tailKeys(it, opening, filter) }.orEmpty() }
    if (view != null && !opened) {
        if (opening > 0 && androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0 }) {
            state.requestScrollToItem(itemIndexOfGroup(view, opening))
        }
        androidx.compose.runtime.SideEffect { onOpened() }
    }
    LazyColumn(Modifier.fillMaxSize().testTag("round-${view?.number ?: 0}"), state = state, contentPadding = contentPadding) {
        when {
            view == null && error != null -> item(key = "error") {
                ErrorCard(error, onRetry, Modifier.padding(horizontal = Space.screen, vertical = Space.l))
            }
            view == null -> skeleton()
            else -> page(view, live, highlights, filter, settings, now, today, mineNext, onGoTo, onShowAll, opening, heights, positions)
        }
        if (view != null && opening > 0) item(key = "tail", contentType = "tail") {
            // Measured after every item from the opening header down (they precede it in the same pass).
            Spacer(
                Modifier
                    .layout { m, c ->
                        val p = m.measure(c)
                        val content = tailKeys.sumOf { heights[it] ?: 0 }
                        val h = (p.height - content).coerceAtLeast(0)
                        layout(p.width, h) {}
                    }
                    .fillParentMaxHeight(),
            )
        }
    }
}

/** The keys of the items from group [g]'s header to the end of the page (the opening tail, A27). */
private fun tailKeys(view: PageView, g: Int, filter: MatchFilter): List<Any> = buildList {
    view.groups.drop(g).forEach { group -> add("day-${group.date}"); group.matches.forEach { add(it.id) } }
    if (view.moved.isNotEmpty() && filter == MatchFilter.All) { add("moved-header"); view.moved.forEach { add("moved-${it.id}") } }
    if (view.complete && filter == MatchFilter.All) add("table-after")
}

/** Records an item's measured height under its [key] for the opening tail (A27). */
private fun Modifier.track(heights: MutableMap<Any, Int>, key: Any): Modifier = layout { m, c ->
    val p = m.measure(c)
    heights[key] = p.height
    layout(p.width, p.height) { p.place(0, 0) }
}

/** LazyColumn index of group [g]'s header (the summary item comes first). */
private fun itemIndexOfGroup(view: PageView, g: Int): Int = 1 + view.groups.take(g).sumOf { 1 + it.matches.size }

private fun LazyListScope.page(
    view: PageView,
    live: PageLive?,
    highlights: Set<String>,
    filter: MatchFilter,
    settings: Settings,
    now: Instant,
    today: LocalDate,
    mineNext: NextForMine?,
    onGoTo: (Int) -> Unit,
    onShowAll: () -> Unit,
    opening: Int = 0,
    heights: MutableMap<Any, Int> = HashMap(),
    positions: Map<String, com.plbox.app.model.StandingRow> = emptyMap(),
) {
    // The entrance (components/Entrance.kt) starts at the opening group (the one scrolled to the top) and steps
    // one order per group after it; groups above the opening one are simply there.
    fun orderFor(g: Int) = (g - opening).coerceAtLeast(0)
    // The day groups carry the round on their own: no summary card above them.
    item(key = "top", contentType = "top") { Spacer(Modifier.height(Space.xs)) }
    if (view.all.isEmpty()) {
        item(key = "nothing") {
            EmptyState(PlIcons.schedule, "No Premier League match this round", plAnimateItem())
        }
        return
    }
    view.groups.forEachIndexed { g, group ->
        item(key = "day-${group.date}", contentType = "day") {
            val reveal = rememberEntrance(orderFor(g), play = g >= opening, step = 40L, key = "mw${view.number}-g$g")
            DayHeader(group, today, plAnimateItem().track(heights, "day-${group.date}").revealed { reveal })
        }
        // Each day's big games lead it as the big game card; the rest are colour rows.
        val bigs = group.matches.mapNotNull { m ->
            com.plbox.app.ui.components.BigGames.label(m) { id -> positions[id]?.position }?.let { m to it }
        }
        bigs.forEach { (m, label) ->
            // Keyed by the match id like its row would be, so the opening scroll's tail measures it (tailKeys).
            item(key = m.id, contentType = "big") {
                fun cap(id: String) = positions[id]?.let { "${Format.ordinal(it.position)} · ${it.overall.points} pts" }
                com.plbox.app.ui.components.BigGameCard(
                    m, label, cap(m.home.club.id), cap(m.away.club.id),
                    plAnimateItem().track(heights, m.id).padding(horizontal = Space.screen).padding(bottom = Space.s).fillMaxWidth(),
                    sharedFrom = FROM_MATCHES, now = now,
                )
            }
        }
        val rest = group.matches.filter { m -> bigs.none { it.first.id == m.id } }
        itemsIndexed(rest, key = { _, m -> m.id }, contentType = { _, _ -> "match" }) { i, m ->
            val reveal = rememberEntrance(orderFor(g), play = g >= opening, step = 40L, key = "mw${view.number}-g$g")
            val watched = settings.alertsOn(m)
            ScoreLineRow(
                match = m,
                modifier = plAnimateItem()
                    .track(heights, m.id)
                    .padding(horizontal = Space.screen)
                    .padding(top = if (i == 0) 0.dp else Space.groupGap)
                    .revealed { reveal },
                shape = groupShape(i, rest.size),
                sharedFrom = FROM_MATCHES,
                tag = tagFor(m, view.number, live),
                subLine = subLineFor(m, now, watched, live?.moments?.get(m.id)),
                highlights = m.isFinished && m.id in highlights,
                bell = true,
            )
        }
    }
    if (view.groups.isEmpty()) {
        item(key = "filtered-empty") {
            when (filter) {
                MatchFilter.Mine -> {
                    val club = mineNext?.clubName
                    val who = if (club != null) "No $club match" else "No match for your clubs"
                    val next = mineNext?.date?.let { " · next: ${Format.shortDate(it)}" }.orEmpty()
                    EmptyState(
                        PlIcons.schedule,
                        "$who in matchweek ${view.number}$next",
                        plAnimateItem(),
                        actionLabel = mineNext?.round?.takeIf { it != view.number }?.let { "Go to matchweek $it" },
                        onAction = mineNext?.round?.let { r -> { onGoTo(r) } },
                    )
                }
                else -> EmptyState(
                    PlIcons.schedule,
                    "No match live in matchweek ${view.number} right now",
                    plAnimateItem(),
                    actionLabel = "Show all",
                    onAction = onShowAll,
                )
            }
        }
    }
    if (view.moved.isNotEmpty() && filter == MatchFilter.All) {
        item(key = "moved-header", contentType = "day") {
            Text(
                "Moved from matchweek ${view.number}",
                style = PlTheme.typography.titleSmall,
                color = PlTheme.colors.onSurface,
                modifier = plAnimateItem().track(heights, "moved-header").padding(start = Space.screen, end = Space.screen, top = Space.sectionAbove, bottom = Space.s).semantics { heading() },
            )
        }
        itemsIndexed(view.moved, key = { _, m -> "moved-${m.id}" }) { i, m ->
            MovedRow(m, groupShape(i, view.moved.size), plAnimateItem().track(heights, "moved-${m.id}").padding(horizontal = Space.screen).padding(top = if (i == 0) 0.dp else Space.groupGap))
        }
    }
    if (view.complete && filter == MatchFilter.All) {
        item(key = "table-after", contentType = "footer") {
            val last = view.all.filter { it.isFinished }.maxOfOrNull { it.kickoff }
            TableAfterLink(view.number, last?.let { "Table after ${Format.shortDate(it)}" } ?: "Table after matchweek ${view.number}", plAnimateItem().track(heights, "table-after").padding(top = Space.xxl))
        }
    }
}

/** First-load entrance: fade and rise 16 dp, driven by [p] (the shared [Entrance]), read in the layer phase only. */
private fun Modifier.revealed(p: () -> Entrance): Modifier = graphicsLayer {
    val e = p()
    alpha = e.alpha
    translationY = (1f - e.progress) * 16.dp.toPx()
}

/**
 * Row tag (content.md 5.1): "MW 29" when filed elsewhere, "XI" once a line-up is out. Highlights are a trailing
 * play glyph on the row, not a tag.
 */
private fun tagFor(m: Match, page: Int, live: PageLive?): String? = when {
    m.matchweek != page -> "MW ${m.matchweek}"
    m.state == MatchState.Scheduled && live?.lineups?.contains(m.id) == true -> "XI"
    else -> null
}

/**
 * Sub-line under the bug (content.md 5.1): S9 lines; the 3-minute goal or red-card line while live; for followed
 * or belled rows under 6 h away "in 2 h" / "in 42 min", then "Kick-off due" up to 5 minutes after the time; after
 * that every still-scheduled row reads "Delayed".
 */
internal fun subLineFor(m: Match, now: Instant, watched: Boolean, moment: String?): String? {
    BugText.subLine(m)?.let { return it }
    if (m.isLive) return moment
    if (m.state != MatchState.Scheduled || m.tbc) return null
    val toKickoff = Duration.between(now, m.kickoff)
    return when {
        !toKickoff.isNegative -> if (watched && toKickoff < Duration.ofHours(6)) Format.relativeTime(m.kickoff, now) else null
        toKickoff > Duration.ofMinutes(-5) -> if (watched) "Kick-off due" else null
        else -> "Delayed"
    }
}

@Composable
private fun DayHeader(group: DayGroup, today: LocalDate, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val title = when (group.date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> Format.longDate(group.date)
    }
    Row(
        modifier.fillMaxWidth().padding(start = Space.screen, end = Space.screen, top = Space.l, bottom = Space.s).semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = PlTheme.typography.titleMedium, color = colors.onSurface, modifier = Modifier.weight(1f))
    }
}

/**
 * Matchweek in numbers (design.md 3.2): the status line ("4 played · 2 live · 4 to come", "Complete") over up to three
 * tiles once a match is finished — goals ("2.2 a game", or "in 9 played" while one is live, A21), biggest win, red
 * cards (left out at 0) — or, before the first kick-off, one tile
 * "Starts Sat 5 Dec, 12:30".
 */
@Composable
private fun RoundSummary(view: PageView, now: Instant, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val s = view.summary
    val postponed = view.all.count { it.state == MatchState.Postponed && !it.abandoned }
    Column(modifier.fillMaxWidth().padding(horizontal = Space.screen).padding(top = Space.s)) {
        val status = when {
            view.all.isEmpty() -> null
            view.complete -> listOfNotNull("Complete", postponed.takeIf { it > 0 }?.let { "$it postponed" }).joinToString(" · ")
            s.played == 0 && s.live == 0 -> null
            else -> listOfNotNull(
                "${s.played} played",
                s.live.takeIf { it > 0 }?.let { "$it live" },
                s.toCome.takeIf { it > 0 }?.let { "$it to come" },
                postponed.takeIf { it > 0 }?.let { "$it postponed" },
            ).joinToString(" · ")
        }
        val enter = PlTheme.motion.defaultEffectsSpec<Float>()
        val exit = PlTheme.motion.fastEffectsSpec<Float>()
        if (status != null) {
            Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                if (s.live > 0) LiveDot(Modifier.padding(end = Space.s))
                AnimatedContent(
                    targetState = status,
                    transitionSpec = { fadeIn(enter) togetherWith fadeOut(exit) },
                    label = "status",
                ) { text -> Text(text, style = PlTheme.typography.titleSmall, color = colors.onSurface) }
            }
            Spacer(Modifier.height(Space.s))
        }
        when {
            s.played > 0 -> NumbersStrip(view)
            view.all.isNotEmpty() && s.live == 0 && view.firstKickoff?.isAfter(now) != false -> StartsTile(view)
        }
    }
}

@Composable
private fun NumbersStrip(view: PageView) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val s = view.summary
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        NumberTile(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                CountUpNumber(s.goals.toDouble(), PlType.scoreL, color = colors.onSurface, modifier = Modifier.alignByBaseline())
                Text(
                    if (s.goals == 1) " goal" else " goals",
                    style = PlTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline(),
                )
            }
            // The total counts finished matches only, so while one is live or at HT it says so (A21).
            Text(
                if (s.live > 0) "in ${s.played} played" else "${"%.1f".format(java.util.Locale.UK, s.goalsPerGame)} a game",
                style = PlTheme.typography.labelSmall,
                color = colors.caption,
                maxLines = 1,
            )
        }
        val big = s.biggestWin
        NumberTile(Modifier.weight(1f), onClick = big?.let { m -> { nav.openMatch(m.id, from = FROM_MW_NUMBERS) } }) {
            if (big != null) {
                Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    ClubCrest(big.home.club, 20.dp, clickable = false, contentDescription = null, sharedKey = com.plbox.app.ui.nav.SharedKeys.matchCrest(big.id, true, FROM_MW_NUMBERS))
                    Text(
                        Format.score(big).orEmpty(), style = PlType.scoreM, color = colors.onSurface, maxLines = 1, softWrap = false,
                        modifier = Modifier.sharedScoreBug(com.plbox.app.ui.nav.SharedKeys.scoreBug(big.id, FROM_MW_NUMBERS)),
                    )
                    ClubCrest(big.away.club, 20.dp, clickable = false, contentDescription = null, sharedKey = com.plbox.app.ui.nav.SharedKeys.matchCrest(big.id, false, FROM_MW_NUMBERS))
                }
                Text("biggest win", style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1)
            } else {
                Text("All level", style = PlTheme.typography.titleMedium, color = colors.onSurface, modifier = Modifier.padding(vertical = 8.dp))
                Text("no winner yet", style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1)
            }
        }
        // No zero stats (Principle 5, A21): a count tile with nothing to count is left out and the others fill the row.
        if (s.redCards > 0) {
            NumberTile(Modifier.weight(1f)) {
                CountUpNumber(s.redCards.toDouble(), PlType.scoreL, color = colors.onSurface)
                Text(if (s.redCards == 1) "red card" else "red cards", style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1)
            }
        }
    }
}

@Composable
private fun NumberTile(modifier: Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Column(
        modifier
            .height(84.dp)
            .clip(RoundedCornerShape(Radii.tile))
            .background(PlTheme.colors.card)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick).testTag("match-row") else Modifier)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

/** Before the first kick-off: "Starts Sat 5 Dec, 12:30" and the number of matches. */
@Composable
private fun StartsTile(view: PageView) {
    val colors = PlTheme.colors
    val first = view.firstKickoff ?: view.all.minOfOrNull { it.kickoff }
    val text = when {
        first == null -> "Dates to be confirmed"
        view.timesTbc -> "${Format.shortDate(first)} · times TBC"
        else -> "${Format.shortDate(first)}, ${Format.time(first)}"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(84.dp)
            .clip(RoundedCornerShape(Radii.tile))
            .background(colors.card)
            .padding(horizontal = Space.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Starts", style = PlTheme.typography.labelMedium, color = colors.caption)
            Text(text, style = PlTheme.typography.titleLarge, color = colors.onSurface, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("${view.all.size}", style = PlType.scoreL, color = colors.onSurface)
            Text(if (view.all.size == 1) "match" else "matches", style = PlTheme.typography.labelSmall, color = colors.caption)
        }
    }
}

/** "Aston Villa v Liverpool · moved to Wed 17 Feb", or once played "played Wed 17 Feb · 2–2". */
@Composable
private fun MovedRow(m: Match, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val line = when {
        m.isFinished -> "played ${Format.shortDate(m.kickoff)} · ${Format.score(m).orEmpty()}"
        m.state == MatchState.Postponed -> "P–P · new date TBC"
        m.isLive -> "live now · ${Format.score(m).orEmpty()}"
        else -> "moved to ${Format.shortDate(m.kickoff)}"
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(colors.card)
            .clickable { nav.openMatch(m.id, from = FROM_MOVED) }
            .testTag("match-row")
            .padding(horizontal = Space.l, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        ClubCrest(m.home.club, 20.dp, clickable = false, contentDescription = null, sharedKey = com.plbox.app.ui.nav.SharedKeys.matchCrest(m.id, true, FROM_MOVED))
        ClubCrest(m.away.club, 20.dp, clickable = false, contentDescription = null, sharedKey = com.plbox.app.ui.nav.SharedKeys.matchCrest(m.id, false, FROM_MOVED))
        Column(Modifier.weight(1f).padding(start = Space.xs)) {
            Text("${m.home.club.shortName} v ${m.away.club.shortName}", style = PlTheme.typography.bodyMedium, color = colors.onSurface, maxLines = 1)
            Text(line, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
        }
        PlIcon(PlIcons.chevronRight, null, size = 20.dp, tint = colors.onSurfaceVariant)
    }
}

/** Past pages: "Table after Thu 3 Dec" (the round's last match day) → the time machine (design.md 3.2). */
@Composable
private fun TableAfterLink(n: Int, label: String, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    Row(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(Radii.tile))
            .background(colors.card)
            .clickable { nav.openTable(after = n) }
            .padding(horizontal = Space.l)
            .testTag("table-after"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlIcon(PlIcons.history, null, size = 20.dp, tint = colors.onSurfaceVariant)
        Spacer(Modifier.width(Space.m))
        Text(label, style = PlTheme.typography.labelLarge, color = colors.onSurface, modifier = Modifier.weight(1f))
        PlIcon(PlIcons.chevronRight, null, size = 20.dp, tint = colors.onSurfaceVariant)
    }
}

/** Final-size skeleton: the summary strip and three day groups of three rows. */
private fun LazyListScope.skeleton() {
    item(key = "sk-summary") {
        Column(Modifier.padding(horizontal = Space.screen).padding(top = Space.s)) {
            SkeletonLine(180.dp, Modifier.padding(vertical = 9.dp))
            Spacer(Modifier.height(Space.s))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                repeat(3) { Skeleton(Modifier.weight(1f).height(84.dp), RoundedCornerShape(Radii.tile)) }
            }
        }
    }
    repeat(3) { g ->
        item(key = "sk-day-$g") {
            Box(Modifier.padding(start = Space.screen, top = Space.sectionAbove, bottom = Space.s)) { SkeletonLine(140.dp, Modifier.padding(vertical = 3.dp)) }
        }
        repeat(3) { i ->
            item(key = "sk-row-$g-$i") {
                Skeleton(
                    Modifier.padding(horizontal = Space.screen).padding(top = if (i == 0) 0.dp else Space.groupGap).fillMaxWidth().height(64.dp),
                    groupShape(i, 3),
                )
            }
        }
    }
}
