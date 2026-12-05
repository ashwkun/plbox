package com.plbox.app.ui.club

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.model.Match
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.ScoreLineRow
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape
import java.time.YearMonth

private const val FROM_MATCHES = "club-matches"

/**
 * Club Matches (3.6): a ButtonGroup Fixtures | Results (Results by default once the season is over), the club's
 * season grouped by month. Live matches sit at the top of Fixtures; the next match reads "Sun 6 Dec · Next" under its bug; result rows
 * carry a 4 dp W/D/L bar on the club's side. Switching animates the rows in place.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ClubMatchesSection(vm: ClubPageViewModel, contentPadding: PaddingValues) {
    val load by vm.core.state.collectAsStateWithLifecycle()
    val core = load.value
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val haptics = LocalHapticFeedback.current
    val seasonOver = core != null && core.matches.isNotEmpty() && core.matches.none { it.isUpcoming || it.isLive }
    var results by rememberSaveable(seasonOver) { mutableStateOf(seasonOver) }
    val clubId = vm.clubId
    val groups = remember(core?.matches, results) {
        val ms = core?.matches.orEmpty()
        val list = if (results) ms.filter { it.isFinished || it.abandoned }.sortedByDescending { it.kickoff }
        else ms.filter { it.isLive } + ms.filter { !it.isLive && !it.isFinished && !it.abandoned }.sortedBy { it.kickoff }
        list.groupBy { YearMonth.from(it.kickoff.atZone(Format.zone())) }.toList()
    }
    val nextId = core?.matches?.filter { it.isUpcoming }?.minByOrNull { it.kickoff }?.id
    val tbc = remember(core?.season) { core?.season?.let(com.plbox.app.data.ClubLogic::placeholders).orEmpty() }
    LazyColumn(
        Modifier.fillMaxSize().testTag("club-matches"),
        state = rememberLazyListState(),
        contentPadding = PaddingValues(top = Space.l, bottom = contentPadding.calculateBottomPadding()),
    ) {
        item("toggle") {
            Row(Modifier.padding(horizontal = Space.screen).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                listOf(false to "Fixtures", true to "Results").forEachIndexed { i, (value, label) ->
                    ToggleButton(
                        checked = results == value,
                        onCheckedChange = {
                            if (results != value) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            results = value
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("toggle-${label.lowercase()}"),
                        shapes = if (i == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                        colors = ToggleButtonDefaults.colors(
                            // ink / onInk when selected, chip when not (the same control as Line-ups Pitch | List).
                            containerColor = colors.chip,
                            contentColor = colors.onSurface,
                            checkedContainerColor = colors.ink,
                            checkedContentColor = colors.onInk,
                        ),
                    ) { Text(label, style = PlTheme.typography.labelLarge) }
                }
            }
        }
        if (core == null) {
            if (load.failed) item("error") { ErrorCard(load.error ?: "Couldn't load the fixtures", onRetry = vm::refresh, Modifier.padding(Space.screen)) }
            else items(6) { i -> Skeleton(Modifier.padding(start = Space.screen, end = Space.screen, top = if (i == 0) Space.xxl else Space.groupGap).fillMaxWidth().height(64.dp), groupShape(i, 6)) }
            return@LazyColumn
        }
        if (groups.isEmpty()) {
            item("empty") {
                EmptyState(
                    if (results) R.drawable.ic_sports_soccer else R.drawable.ic_emoji_events,
                    if (results) "No results yet: the season starts soon" else "Season complete",
                    Modifier.animateItem(),
                )
            }
        }
        groups.forEach { (month, ms) ->
            item("m-$month-$results") {
                Text(
                    Format.month(month),
                    style = PlTheme.typography.titleSmall,
                    color = colors.onSurface,
                    modifier = Modifier.animateItem().padding(start = Space.screen + 4.dp, end = Space.screen, top = Space.sectionAbove, bottom = Space.s).semantics { heading() },
                )
            }
            ms.forEachIndexed { i, m ->
                item(m.id) {
                    Column(Modifier.animateItem()) {
                        if (i > 0) Spacer(Modifier.height(Space.groupGap))
                        // Only the next fixture and a live row carry the follow tint (every row here is ours).
                        FollowTint(m, on = m.id == nextId || m.isLive) {
                            MatchRow(m, clubId, groupShape(i, ms.size), next = m.id == nextId, tbc = m.id in tbc) { nav.openMatch(m.id, from = FROM_MATCHES) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchRow(m: Match, clubId: String, shape: androidx.compose.ui.graphics.Shape, next: Boolean, tbc: Boolean, onClick: () -> Unit) {
    val colors = PlTheme.colors
    val bar = resultColor(m, clubId)
    ScoreLineRow(
        // A placeholder kick-off reads "TBC" in the bug; the date under it stays (it is the matchweek's).
        if (tbc && !m.tbc) m.copy(tbc = true) else m,
        Modifier
            .padding(horizontal = Space.screen)
            .clip(shape)
            .drawWithContent {
                drawContent()
                // The result bar always on the leading edge, so a column of results reads straight down.
                if (bar != null) drawRect(bar, size = Size(4.dp.toPx(), size.height))
            },
        shape = shape,
        container = colors.card,
        sharedFrom = FROM_MATCHES,
        // Every row carries its date ("Sun 6 Dec"), the next match "Sun 6 Dec · Next" (no tag under the name, which
        // would uncentre the row); live rows keep their clock and S9 rows their status.
        subLine = com.plbox.app.ui.components.BugText.subLine(m)
            ?: if (m.isLive) null else Format.shortDate(m.kickoff) + if (next) " · Next" else "",
        onClick = onClick,
    )
}

/**
 * [content] with the follow tint and edge bars of ScoreLineRow switched off unless [on]: the row sees no followed club,
 * while the match keeps exactly the alerts state it has (belled stands in for followed, muted stays muted), so the
 * long-press menu says the same thing.
 */
@Composable
internal fun FollowTint(m: Match, on: Boolean, content: @Composable () -> Unit) {
    val settings = com.plbox.app.ui.nav.LocalSettings.current
    if (on || !settings.followsEither(m)) return content()
    val watching = settings.alertsOn(m)
    val plain = settings.copy(followed = emptySet(), belled = if (watching) settings.belled + m.id else settings.belled - m.id)
    androidx.compose.runtime.CompositionLocalProvider(com.plbox.app.ui.nav.LocalSettings provides plain, content = content)
}
