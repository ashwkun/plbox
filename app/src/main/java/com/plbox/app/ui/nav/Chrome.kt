package com.plbox.app.ui.nav

import android.app.Activity
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.plbox.app.R
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.theme.Backdrop
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.LocalBackdrop
import com.plbox.app.ui.theme.PlMotion
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ---- Shell-provided values --------------------------------------------------------------------

/**
 * Bottom padding root screens must leave for the bottom bar (bar height + navigation inset). Lists add
 * [Space.listEnd] on top: `contentPadding = PaddingValues(bottom = LocalBottomBarPadding.current + Space.listEnd)`.
 * Zero on detail routes and outside the shell.
 */
val LocalBottomBarPadding = staticCompositionLocalOf { 0.dp }

/**
 * Tab reselects (design.md 2.5). Root screens read `LocalReselect.current.count(Tab.X)` and, when it changes,
 * scroll to the top — or, when already at the top, return to their default state (Matches: the current matchweek).
 */
@Stable
class ReselectSignal {
    private val counts = mutableStateMapOf<Tab, Int>()
    fun count(tab: Tab): Int = counts[tab] ?: 0
    fun bump(tab: Tab) { counts[tab] = count(tab) + 1 }
}

val LocalReselect = staticCompositionLocalOf { ReselectSignal() }

/** Calls [onReselect] each time [tab] is reselected in the bottom bar (not on first composition). */
@Composable
fun OnReselect(tab: Tab, onReselect: suspend () -> Unit) {
    val count = LocalReselect.current.count(tab)
    val first = remember { intArrayOf(count) }
    LaunchedEffect(count) { if (count != first[0]) onReselect() }
}

// ---- Root screens -----------------------------------------------------------------------------

/**
 * The root-tab scaffold (design.md 2.2): a `LargeFlexibleTopAppBar` with exit-until-collapsed scrolling —
 * expanded [subtitle] (labelLarge onSurfaceVariant) over [title]; collapsed 64 dp on navBar. [actions] go right
 * to left as the spec lists them (use [AlertsAction], [SearchAction]). [content] gets the padding for the top
 * bar; add [LocalBottomBarPadding] + [Space.listEnd] at the bottom of lists. [banner] (e.g. a StaleBanner) sits
 * under the bar.
 */
@Composable
fun RootScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    banner: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val colors = PlTheme.colors
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(behavior.nestedScrollConnection),
        containerColor = colors.surface,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            Column {
                LargeFlexibleTopAppBar(
                    title = { Text(title) },
                    subtitle = subtitle?.let { { Text(it, color = colors.onSurfaceVariant) } },
                    actions = actions,
                    scrollBehavior = behavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.surface,
                        scrolledContainerColor = colors.navBar,
                        titleContentColor = colors.onSurface,
                        actionIconContentColor = colors.onSurface,
                    ),
                )
                if (banner != null) {
                    Box(Modifier.fillMaxWidth().background(colors.surface).padding(bottom = Space.s), contentAlignment = Alignment.Center) { banner() }
                }
            }
        },
    ) { padding -> content(padding) }
}

/** `notifications` → Alerts, with a 6 dp live-red badge while notification permission is off. */
@Composable
fun AlertsAction() {
    val context = LocalContext.current
    val nav = LocalNavigator.current
    var allowed by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }
    IconButton(onClick = { nav.openAlerts() }, modifier = Modifier.testTag("alerts")) {
        BadgedBox(badge = { if (!allowed) Badge(containerColor = PlTheme.colors.live, modifier = Modifier.size(6.dp)) }) {
            PlIcon(PlIcons.notifications, if (allowed) "Alerts" else "Alerts, notifications are off")
        }
    }
}

/** `search` → Search (tagged `search`). */
@Composable
fun SearchAction() {
    val nav = LocalNavigator.current
    IconButton(onClick = { nav.openSearch() }, modifier = Modifier.testTag("search")) {
        PlIcon(PlIcons.search, "Search")
    }
}

// ---- Detail screens ---------------------------------------------------------------------------

/** One page of a detail screen, switched by the [SectionToolbar]. [key] is the `section` route argument. */
data class DetailSection(
    val key: String,
    val label: String,
    @param:DrawableRes val icon: Int,
    @param:DrawableRes val iconSelected: Int,
)

/** The detail sections of design.md 3.6 and 3.8. */
object Sections {
    val preview = DetailSection("preview", "Preview", R.drawable.ic_info, R.drawable.ic_info_fill)
    val lineups = DetailSection("lineups", "Line-ups", R.drawable.ic_groups, R.drawable.ic_groups_fill)
    val live = DetailSection("live", "Live", R.drawable.ic_bolt, R.drawable.ic_bolt_fill)
    val summary = DetailSection("summary", "Summary", R.drawable.ic_summarize, R.drawable.ic_summarize_fill)
    val stats = DetailSection("stats", "Stats", R.drawable.ic_bar_chart, R.drawable.ic_bar_chart_fill)
    val commentary = DetailSection("commentary", "Commentary", R.drawable.ic_chat, R.drawable.ic_chat_fill)

    val overview = DetailSection("overview", "Overview", R.drawable.ic_dashboard, R.drawable.ic_dashboard_fill)
    val matches = DetailSection("matches", "Matches", R.drawable.ic_sports_soccer, R.drawable.ic_sports_soccer_fill)
    val squad = DetailSection("squad", "Squad", R.drawable.ic_groups, R.drawable.ic_groups_fill)
    val news = DetailSection("news", "News", R.drawable.ic_newspaper, R.drawable.ic_newspaper_fill)

    /** Match centre sections by state (3.8); the first is the default. */
    fun forMatch(m: Match): List<DetailSection> = when (m.state) {
        MatchState.Scheduled -> listOf(preview, lineups)
        MatchState.Live, MatchState.HalfTime -> listOf(live, stats, lineups, commentary)
        MatchState.FullTime -> listOf(summary, stats, lineups, commentary)
        MatchState.Postponed -> listOf(preview)
    }

    val club = listOf(overview, matches, squad, news)
}

/**
 * The floating back button (design.md 2.2): a 40 dp Circle in a 48 dp target, tagged `back`.
 * On colour: ink 24 % with a white arrow; on neutral: well with an onSurface arrow.
 */
@Composable
fun FloatingBackButton(onColour: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    Box(
        modifier
            .size(48.dp)
            .testTag("back")
            .semantics { role = Role.Button; contentDescription = "Back" }
            .clickable(onClickLabel = "Back") { (onClick ?: nav::back)() },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(if (onColour) colors.ink.copy(alpha = 0.24f) else colors.well),
            contentAlignment = Alignment.Center,
        ) {
            PlIcon(PlIcons.back, null, tint = if (onColour) Color.White else colors.onSurface)
        }
    }
}

/**
 * The edge-to-edge header of a detail screen (design.md 2.2, 4.4): [background] fills it (a ClubPanel, the
 * Match split panels, …) under the status bar; a 40 dp ink 30 % → 0 % scrim keeps status icons legible; the
 * bottom corners are 32. [content] starts below the status bar; its first row is the 56 dp top row, whose first
 * 64 dp belong to the [FloatingBackButton] the scaffold draws.
 */
@Composable
fun ImmersiveHeader(
    modifier: Modifier = Modifier,
    background: @Composable BoxScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val ink = PlTheme.colors.ink
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = Radii.hero, bottomEnd = Radii.hero))) {
        Box(Modifier.matchParentSize()) { background() }
        Box(
            Modifier
                .fillMaxWidth()
                .height(maxOf(40.dp, top + 8.dp))
                .background(Brush.verticalGradient(listOf(ink.copy(alpha = 0.3f), ink.copy(alpha = 0f)))),
        )
        CompositionLocalProvider(LocalBackdrop provides Backdrop.Colour) {
            Column(Modifier.fillMaxWidth().padding(top = top)) { content() }
        }
    }
}

/**
 * Light or dark status-bar icons while composed (design.md 1.2: light icons over panels with luminance < 0.5).
 * Restores the theme default on dispose.
 */
@Composable
fun StatusBarIcons(light: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val dark = PlTheme.colors.isDark
    DisposableEffect(light, dark) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = !light
        onDispose { controller?.isAppearanceLightStatusBars = !dark }
    }
}

/**
 * The section switcher (design.md 2.3): a vibrant ink `HorizontalFloatingToolbar` with connected ToggleButtons —
 * selected: volt with icon + labelMedium label; unselected: icon only, 48 dp, onInkVariant — each tagged
 * `section-<key>`. [fab] (Match centre only: the BellToggle) goes in the FAB slot and stays when collapsed.
 */
@Composable
fun SectionToolbar(
    sections: List<DetailSection>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = true,
    fab: (@Composable () -> Unit)? = null,
) {
    val colors = PlTheme.colors
    val toolbarColors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(
        toolbarContainerColor = colors.ink,
        toolbarContentColor = colors.onInk,
        fabContainerColor = colors.ink,
        fabContentColor = colors.onInk,
    )
    val buttons: @Composable RowScope.() -> Unit = {
        CompositionLocalProvider(LocalBackdrop provides Backdrop.Colour) {
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                sections.forEachIndexed { i, s ->
                    val on = i == selected
                    ToggleButton(
                        checked = on,
                        onCheckedChange = { onSelect(i) },
                        modifier = Modifier
                            .height(48.dp)
                            .then(if (on) Modifier else Modifier.width(48.dp))
                            .testTag("section-${s.key}")
                            .semantics { contentDescription = s.label },
                        shapes = when (i) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            sections.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        colors = ToggleButtonDefaults.colors(
                            containerColor = colors.inkRaised,
                            contentColor = colors.onInkVariant,
                            checkedContainerColor = colors.volt,
                            checkedContentColor = colors.onVolt,
                        ),
                        contentPadding = if (on) PaddingValues(horizontal = 16.dp) else PaddingValues(0.dp),
                    ) {
                        PlIcon(if (on) s.iconSelected else s.icon, null, size = 20.dp, tint = LocalContentColor.current)
                        if (on) {
                            Spacer(Modifier.width(8.dp))
                            Text(s.label, style = PlTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
    if (fab != null) {
        HorizontalFloatingToolbar(
            expanded = expanded,
            floatingActionButton = { CompositionLocalProvider(LocalBackdrop provides Backdrop.Colour) { fab() } },
            modifier = modifier,
            colors = toolbarColors,
            content = buttons,
        )
    } else {
        AnimatedVisibility(
            visible = expanded,
            modifier = modifier,
            enter = slideInVertically(PlTheme.motion.defaultSpatialSpec()) { it * 2 } + fadeIn(PlTheme.motion.defaultEffectsSpec()),
            exit = slideOutVertically(PlTheme.motion.defaultSpatialSpec()) { it * 2 } + fadeOut(PlTheme.motion.defaultEffectsSpec()),
        ) {
            HorizontalFloatingToolbar(expanded = true, colors = toolbarColors, content = buttons)
        }
    }
}

/** What the [DetailScaffold] tells its pages: padding to clear the toolbar and the navigation bar. */
object DetailInsets {
    val toolbar = 64.dp
    @Composable
    fun bottom(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + toolbar + 16.dp + Space.listEnd
}

/**
 * The detail-screen frame (design.md 2.2–2.3) for Match, Club and Player:
 *
 * - [header] (an [ImmersiveHeader]) scrolls away first as any page scrolls up, and comes back when the page is
 *   back at its top (nested scroll; the pager keeps a fixed height and is only translated).
 * - When 70 % of the header has gone, the pinned 64 dp [compactBar] fades in on [compactBarFill].
 * - The [FloatingBackButton] stays at the top-left (on colour while the header or compact bar shows).
 * - [sections] are pages of a `HorizontalPager` switched by the [SectionToolbar] (swipe switches too, and no
 *   back-stack entries are added). [section] picks the page (route argument; first when null) and is followed
 *   when it changes. With a single section the toolbar is hidden. [fab] goes in the toolbar's FAB slot.
 * - [page] gets the section and the bottom padding its list must leave.
 *
 * [headerLuminanceLight]: whether status icons over the header should be light (`ClubColors.lightStatusIcons`).
 */
@Composable
fun DetailScaffold(
    sections: List<DetailSection>,
    section: String?,
    header: @Composable () -> Unit,
    compactBarFill: Color,
    compactBar: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    headerOnColour: Boolean = true,
    headerLuminanceLight: Boolean = true,
    fab: (@Composable () -> Unit)? = null,
    page: @Composable (section: DetailSection, contentPadding: PaddingValues) -> Unit,
) {
    val colors = PlTheme.colors
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val barPx = with(density) { (statusTop + 64.dp).toPx() }
    var headerPx by remember { mutableIntStateOf(0) }
    var offset by remember { mutableFloatStateOf(0f) }
    var toolbarExpanded by remember { mutableStateOf(true) }
    val maxCollapse = (headerPx - barPx).coerceAtLeast(0f)
    val connection = remember(maxCollapse) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy < -1f) toolbarExpanded = false else if (dy > 1f) toolbarExpanded = true
                if (dy >= 0f) return Offset.Zero
                val next = (offset + dy).coerceAtLeast(-maxCollapse)
                val used = next - offset
                offset = next
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy <= 0f) return Offset.Zero
                val next = (offset + dy).coerceAtMost(0f)
                val used = next - offset
                offset = next
                return Offset(0f, used)
            }
        }
    }
    val start = sections.indexOfFirst { it.key == section }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { sections.size }
    val scope = rememberCoroutineScope()
    LaunchedEffect(section, sections) {
        val i = sections.indexOfFirst { it.key == section }
        if (i >= 0 && i != pager.currentPage) pager.animateScrollToPage(i)
    }
    val collapsed = maxCollapse > 0f && -offset >= PlMotion.COMPACT_BAR_AT * maxCollapse
    val barAlpha by animateFloatAsState(if (collapsed) 1f else 0f, PlTheme.motion.defaultEffectsSpec(), label = "compact")
    StatusBarIcons(light = if (collapsed) ClubColors.lightStatusIcons(compactBarFill) else headerLuminanceLight)

    BoxWithConstraints(modifier.fillMaxSize().background(colors.surface).nestedScroll(connection)) {
        val pagerHeight = maxHeight - statusTop - 64.dp
        val bottom = DetailInsets.bottom()
        HorizontalPager(
            state = pager,
            key = { sections[it].key },
            beyondViewportPageCount = 0,
            modifier = Modifier
                .fillMaxWidth()
                .height(pagerHeight)
                .offset { IntOffset(0, (headerPx + offset).roundToInt()) },
        ) { i -> page(sections[i], PaddingValues(bottom = if (sections.size > 1 || fab != null) bottom else Space.listEnd + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) }

        Box(
            Modifier
                .fillMaxWidth()
                .offset { IntOffset(0, offset.roundToInt()) }
                .onSizeChanged { headerPx = it.height },
        ) { header() }

        if (barAlpha > 0f) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(statusTop + 64.dp)
                    .graphicsLayer { alpha = barAlpha }
                    .background(compactBarFill),
            ) {
                CompositionLocalProvider(
                    LocalContentColor provides ClubColors.bestOn(compactBarFill),
                    LocalBackdrop provides Backdrop.Colour,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = statusTop, start = 64.dp, end = 16.dp).height(64.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        content = compactBar,
                    )
                }
            }
        }

        FloatingBackButton(
            onColour = headerOnColour || collapsed,
            modifier = Modifier.padding(top = statusTop + 8.dp, start = 8.dp),
        )

        if (sections.size > 1 || fab != null) {
            SectionToolbar(
                sections = sections,
                selected = pager.currentPage,
                onSelect = { scope.launch { pager.animateScrollToPage(it) } },
                expanded = toolbarExpanded,
                fab = fab,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp),
            )
        }
    }
}
