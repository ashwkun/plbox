package com.plbox.app.ui.search

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.plbox.app.ui.nav.sharedBounds
import kotlinx.coroutines.flow.first
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.app
import com.plbox.app.data.RecentSearch
import com.plbox.app.data.SearchPlayer
import com.plbox.app.data.SearchResults
import com.plbox.app.model.Club
import com.plbox.app.model.Clubs
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.AutoName
import com.plbox.app.ui.components.AvatarSize
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.NameFloor
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.SkeletonLine
import com.plbox.app.ui.components.pressScale
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.PlayerHint
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape

/** Shared-element origins (one per list). */
private object From {
    const val GRID = "search-grid"
    const val CLUBS = "search-clubs"
    const val PLAYERS = "search-players"
}

/**
 * Search (design.md 3.5), route `search`: a full-screen expanded `SearchBar` over clubs and the 20 squads, filtered
 * as you type (diacritics-insensitive). Empty query: recent searches as AssistChips and the 20 crests in a 5-column
 * grid. A query: clubs (crest 32 + name), then players (avatar 48, full name, crest 16 + short name + position).
 * The bar's leading back button is tagged `back`.
 *
 * Fixed signature (the shell calls it with no arguments); [initialQuery] is for previews and render tests.
 */
@Composable
fun SearchScreen(initialQuery: String = "") {
    val context = LocalContext.current
    val nav = LocalNavigator.current
    val vm = feedViewModel { SearchViewModel(context.app, initialQuery) }
    val query by vm.query.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val clubs by vm.clubs.state.collectAsStateWithLifecycle()
    val index by vm.index.state.collectAsStateWithLifecycle()
    val colors = PlTheme.colors
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val list = rememberLazyListState()
    // Focus (and the keyboard) once the field has finished growing out of the search button.
    val enter = com.plbox.app.ui.nav.LocalNavAnimatedScope.current
    LaunchedEffect(Unit) {
        if (initialQuery.isNotEmpty()) return@LaunchedEffect
        if (enter != null) {
            androidx.compose.runtime.snapshotFlow {
                enter.transition.currentState == androidx.compose.animation.EnterExitState.Visible && !enter.transition.isRunning
            }.first { it }
        }
        runCatching { focus.requestFocus() }
    }
    // A new query starts at the top of its results.
    LaunchedEffect(results?.query) { if (list.firstVisibleItemIndex > 0) list.scrollToItem(0) }

    fun openClub(c: Club, from: String) {
        vm.opened(RecentSearch(RecentSearch.Kind.Club, c.id, c.shortName, c.id))
        nav.openClub(c.id, from = from)
    }
    fun openPlayer(p: SearchPlayer) {
        val ref = p.player.ref
        vm.opened(RecentSearch(RecentSearch.Kind.Player, ref.id, Format.full(ref.name), p.club.id))
        nav.openPlayer(ref.id, from = From.PLAYERS, hint = PlayerHint(p.club.id, ref.shirt, ref.name.display))
    }

    // The full-screen search layout (design.md 3.5), drawn in the screen's own window: the M3 search input under
    // the status bar, a divider, then the list.
    Column(Modifier.fillMaxSize().background(colors.surface).imePadding()) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
        SearchBarDefaults.InputField(
            query = query,
            onQueryChange = { vm.query.value = it },
            onSearch = { focusManager.clearFocus() },
            expanded = true,
            onExpandedChange = { if (!it) nav.back() },
            placeholder = { Text("Clubs and players") },
            leadingIcon = {
                IconButton(onClick = nav::back, modifier = Modifier.testTag("back")) { PlIcon(PlIcons.back, "Back") }
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { vm.query.value = ""; runCatching { focus.requestFocus() } }) { PlIcon(R.drawable.ic_close, "Clear") }
                }
            },
            modifier = Modifier
                .sharedBounds(
                    com.plbox.app.ui.nav.SharedKeys.SEARCH,
                    resize = com.plbox.app.ui.nav.SharedResize.Remeasure,
                    clip = androidx.compose.foundation.shape.RoundedCornerShape(50),
                )
                .fillMaxWidth()
                .height(72.dp)
                .focusRequester(focus)
                .testTag("search-field"),
        )
        HorizontalDivider(color = colors.outlineVariant)
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = Space.listEnd),
        ) {
            val q = query.trim()
            when {
                q.isEmpty() -> start(recent, clubs.value, clubs.failed, clubs.error, onRecent = { r ->
                    when (r.kind) {
                        RecentSearch.Kind.Club -> nav.openClub(r.id, from = null)
                        RecentSearch.Kind.Player -> nav.openPlayer(r.id, from = null, hint = PlayerHint(r.clubId, null, r.label))
                    }
                    vm.opened(r)
                }, onClear = vm::clearRecent, onClub = { openClub(it, From.GRID) }, onRetry = { vm.clubs.refresh() })
                index.value == null && index.failed -> item("error", contentType = "error") {
                    ErrorCard(index.error ?: "Couldn't load the squads", { vm.index.refresh() }, Modifier.padding(Space.screen))
                }
                results == null -> loading()
                results!!.isEmpty -> item("none", contentType = "empty") {
                    EmptyState(PlIcons.search, "No club or player matches “$q”")
                }
                else -> results(results!!, onClub = { openClub(it, From.CLUBS) }, onPlayer = ::openPlayer)
            }
            item("nav-space", contentType = "space") { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.start(
    recent: List<RecentSearch>,
    clubs: List<Club>?,
    failed: Boolean,
    error: String?,
    onRecent: (RecentSearch) -> Unit,
    onClear: () -> Unit,
    onClub: (Club) -> Unit,
    onRetry: () -> Unit,
) {
    if (recent.isNotEmpty()) {
        item("recent-header", contentType = "header") {
            SectionHeader("Recent", top = Space.l, action = "Clear", onAction = onClear)
        }
        item("recent", contentType = "recent") {
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = Space.screen).animateItem(),
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                recent.forEach { r -> RecentChip(r, onRecent) }
            }
        }
    }
    item("clubs-header", contentType = "header") { SectionHeader("Clubs", top = if (recent.isEmpty()) Space.l else Space.sectionAbove) }
    when {
        clubs != null -> item("grid", contentType = "grid") { CrestGrid(clubs, onClub) }
        failed -> item("grid-error", contentType = "error") { ErrorCard(error ?: "Couldn't load the clubs", onRetry, Modifier.padding(horizontal = Space.screen)) }
        else -> item("grid-skeleton", contentType = "grid") { CrestGridSkeleton() }
    }
}

@Composable
private fun RecentChip(r: RecentSearch, onClick: (RecentSearch) -> Unit) {
    val club = remember(r.clubId) { r.clubId?.let { Clubs.get(it) } }
    AssistChip(
        onClick = { onClick(r) },
        label = { Text(r.label, maxLines = 1) },
        leadingIcon = {
            when {
                r.kind == RecentSearch.Kind.Player -> PlayerAvatar(r.id, AvatarSize.XS, club?.palette, clickable = false, contentDescription = null)
                club != null -> ClubCrest(club, 18.dp, clickable = false, contentDescription = null)
                else -> PlIcon(PlIcons.history, null, size = 18.dp)
            }
        },
        modifier = Modifier.height(32.dp).testTag(if (r.kind == RecentSearch.Kind.Club) "club-row" else "player-row"),
        colors = AssistChipDefaults.assistChipColors(containerColor = PlTheme.colors.surface),
    )
}

/** The 20 crests, 5 to a row, each with its short name; tapping opens the club (the crest flies). */
@Composable
private fun CrestGrid(clubs: List<Club>, onClub: (Club) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.screen - 4.dp), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        clubs.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { c -> CrestCell(c, onClub, Modifier.weight(1f)) }
                repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CrestCell(c: Club, onClub: (Club) -> Unit, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .clip(RoundedCornerShape(Radii.tile))
            .pressScale(interaction, 0.92f)
            .clickable(interaction, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = "Open club") { onClub(c) }
            .semantics(mergeDescendants = true) { contentDescription = c.name }
            .testTag("club-row")
            .padding(vertical = Space.s, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ClubCrest(c, 40.dp, clickable = false, sharedFrom = From.GRID, sharedKey = com.plbox.app.ui.nav.SharedKeys.clubCrest(c.id, From.GRID), contentDescription = null)
        AutoName(
            c.shortName,
            modifier = Modifier.padding(top = 6.dp),
            style = PlTheme.typography.labelMedium,
            min = 11.sp,
            color = PlTheme.colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CrestGridSkeleton() {
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.screen - 4.dp), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        repeat(4) {
            Row(Modifier.fillMaxWidth()) {
                repeat(5) {
                    Column(Modifier.weight(1f).padding(vertical = Space.s), horizontalAlignment = Alignment.CenterHorizontally) {
                        Skeleton(Modifier.size(40.dp), CircleShape)
                        SkeletonLine(44.dp, Modifier.padding(top = 8.dp), height = 10.dp)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.loading() {
    item("loading-header", contentType = "header") { SectionHeader("Players", top = Space.l) }
    val n = 6
    items(n) { i ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.screen).padding(bottom = Space.groupGap).height(64.dp)
                .background(PlTheme.colors.card, groupShape(i, n)).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Skeleton(Modifier.size(48.dp), CircleShape)
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SkeletonLine(150.dp)
                SkeletonLine(100.dp, height = 10.dp)
            }
        }
    }
}

private fun LazyListScope.results(r: SearchResults, onClub: (Club) -> Unit, onPlayer: (SearchPlayer) -> Unit) {
    if (r.clubs.isNotEmpty()) {
        item("clubs-header", contentType = "header") { SectionHeader("Clubs", top = Space.l, modifier = Modifier.animateItem()) }
        itemsIndexed(r.clubs, key = { _, c -> "c:${c.id}" }, contentType = { _, _ -> "club" }) { i, c ->
            ClubResult(c, groupShape(i, r.clubs.size), onClub, Modifier.animateItem())
        }
    }
    if (r.players.isNotEmpty()) {
        item("players-header", contentType = "header") {
            SectionHeader("Players", top = if (r.clubs.isEmpty()) Space.l else Space.sectionAbove, modifier = Modifier.animateItem())
        }
        itemsIndexed(r.players, key = { _, p -> "p:${p.player.id}" }, contentType = { _, _ -> "player" }) { i, p ->
            PlayerResult(p, groupShape(i, r.players.size), onPlayer, Modifier.animateItem())
        }
    }
}

@Composable
private fun ClubResult(c: Club, shape: Shape, onClub: (Club) -> Unit, modifier: Modifier) {
    val colors = PlTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Space.screen)
            .padding(bottom = Space.groupGap)
            .height(56.dp)
            .clip(shape)
            .background(colors.card)
            .clickable(role = Role.Button, onClickLabel = "Open club") { onClub(c) }
            .semantics(mergeDescendants = true) { contentDescription = c.name }
            .testTag("club-row")
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ClubCrest(c, 32.dp, clickable = false, sharedFrom = From.CLUBS, sharedKey = com.plbox.app.ui.nav.SharedKeys.clubCrest(c.id, From.CLUBS), contentDescription = null)
        Spacer(Modifier.width(12.dp))
        AutoName(c.name, Modifier.weight(1f), style = PlTheme.typography.bodyLarge, color = colors.onSurface)
        PlIcon(PlIcons.chevronRight, null, size = 20.dp, tint = colors.caption)
    }
}

@Composable
private fun PlayerResult(p: SearchPlayer, shape: Shape, onPlayer: (SearchPlayer) -> Unit, modifier: Modifier) {
    val colors = PlTheme.colors
    val ref = p.player.ref
    val line = remember(p) { listOfNotNull(p.club.shortName, ref.position.label.takeIf { it.isNotEmpty() }).joinToString(" · ") }
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Space.screen)
            .padding(bottom = Space.groupGap)
            .height(64.dp)
            .clip(shape)
            .background(colors.card)
            .clickable(role = Role.Button, onClickLabel = "Open player") { onPlayer(p) }
            .semantics(mergeDescendants = true) { contentDescription = "${Format.full(ref.name)}, $line" }
            .testTag("player-row")
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerAvatar(ref.id, AvatarSize.XL, p.club.palette, shirt = ref.shirt, name = ref.name, clickable = false, sharedFrom = From.PLAYERS, clubId = p.club.id)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            AutoName(Format.full(ref.name), style = PlTheme.typography.titleSmall, min = NameFloor.row, color = colors.onSurface)
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                ClubCrest(p.club, 16.dp, clickable = false, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(line, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
            }
        }
        ref.shirt?.let { Text("$it", style = PlType.scoreXS, color = colors.caption, modifier = Modifier.padding(start = 8.dp)) }
    }
}
