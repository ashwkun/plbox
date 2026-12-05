package com.plbox.app.ui.nav

import android.app.Activity
import android.view.View
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.unit.Velocity
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandHorizontally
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.plbox.app.R
import com.plbox.app.model.Club
import com.plbox.app.model.ClubPalette
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.PersonName
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.BugText
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.LiveChip
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.components.StatusChip
import com.plbox.app.ui.theme.Backdrop
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.LocalBackdrop
import com.plbox.app.ui.theme.PlMotion
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import kotlinx.coroutines.coroutineScope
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
 * A root screen's scroll state: its main list and its top-bar scroll behaviour, hoisted together so a tab
 * reselect scrolls to the top **and** re-expands the bar ([toTop]). Build it with [rememberRootScroll], pass it to
 * [RootScaffold], give [list] to the screen's LazyColumn, and call `OnReselect(Tab.X) { scroll.toTop() }`.
 */
@Stable
class RootScroll internal constructor(
    val list: LazyListState,
    val bar: TopAppBarScrollBehavior,
    private val spec: FiniteAnimationSpec<Float>,
) {
    /** True when the list shows its first item at its top. */
    val atTop: Boolean get() = list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0

    /** Scroll the list to its top and expand the top bar. */
    suspend fun toTop() = coroutineScope {
        launch { list.animateScrollToItem(0) }
        launch {
            val state = bar.state
            animate(state.heightOffset, 0f, animationSpec = spec) { v, _ -> state.heightOffset = v }
            state.contentOffset = 0f
        }
    }
}

/** A [RootScroll] for one root screen (survives configuration changes and tab switches). */
@Composable
fun rememberRootScroll(list: LazyListState = rememberLazyListState()): RootScroll {
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val spec = PlTheme.motion.defaultSpatialSpec<Float>()
    return remember(list, bar, spec) { RootScroll(list, bar, spec) }
}

/**
 * The root-tab scaffold: the compact [RootTopBar] with exit-until-collapsed scrolling —
 * expanded [subtitle] (labelLarge onSurfaceVariant) over [title] beside the actions; collapsed 64 dp on navBar. [actions] go right
 * to left as the spec lists them (use [AlertsAction], [SearchAction]). [content] gets the padding for the top
 * bar; add [LocalBottomBarPadding] + [Space.listEnd] at the bottom of lists. [banner] (e.g. a StaleBanner) sits
 * under the bar. [scroll] is the hoisted scroll state (see [RootScroll]).
 */
@Composable
fun RootScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    banner: (@Composable () -> Unit)? = null,
    scroll: RootScroll = rememberRootScroll(),
    titleContent: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val colors = PlTheme.colors
    val type = PlTheme.typography
    val behavior = scroll.bar
    Scaffold(
        modifier = modifier,
        containerColor = colors.surface,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            Column {
                RootTopBar(title, subtitle, titleContent, actions, behavior)
                if (banner != null) {
                    Box(Modifier.fillMaxWidth().background(colors.surface).padding(bottom = Space.s), contentAlignment = Alignment.Center) { banner() }
                }
            }
        },
    ) { padding ->
        // The bar's connection is applied by the pull to refresh *inside* it (PlPullToRefresh), not on the
        // Scaffold: from out here the refresh would take the list's leftover scroll first and the bar, once
        // collapsed, would never re-expand.
        CompositionLocalProvider(LocalRootBarScroll provides behavior.nestedScrollConnection) { content(padding) }
    }
}

/**
 * The compact root top bar: one row that holds the [subtitle] over the title (left) and the [actions] (right),
 * 88 dp expanded. Scrolling folds it to 64 dp: the subtitle fades out, the title eases from headlineMedium to
 * titleLarge and the fill moves from surface to navBar. It shares the exit-until-collapsed [behavior], so the
 * nested-scroll, fling settling and [RootScroll.toTop] all drive it.
 */
@Composable
private fun RootTopBar(
    title: String,
    subtitle: String?,
    titleContent: (@Composable () -> Unit)?,
    actions: @Composable RowScope.() -> Unit,
    behavior: TopAppBarScrollBehavior,
) {
    val colors = PlTheme.colors
    val type = PlTheme.typography
    val state = behavior.state
    // One bar height on every root page: no line over the title.
    val expanded = RootBarExpandedNoSubtitle
    val limit = with(LocalDensity.current) { (RootBarCollapsed - expanded).toPx() }
    SideEffect { if (state.heightOffsetLimit != limit) state.heightOffsetLimit = limit }
    val fraction = state.collapsedFraction
    val height = with(LocalDensity.current) { expanded + state.heightOffset.coerceIn(limit, 0f).toDp() }
    Box(
        Modifier
            .fillMaxWidth()
            .background(androidx.compose.ui.graphics.lerp(colors.surface, colors.navBar, fraction))
            .windowInsetsPadding(TopAppBarDefaults.windowInsets)
            .height(height)
            .clipToBounds(),
    ) {
        Row(
            Modifier.fillMaxSize().padding(start = Space.screen, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                if (subtitle != null && fraction < 0f) {
                    // Folds away with the bar: fades out over the first half and gives its height back as it goes.
                    val fade = (1f - fraction * 2f).coerceIn(0f, 1f)
                    Text(
                        subtitle,
                        style = type.labelLarge,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer { alpha = fade },
                    )
                }
                val style = androidx.compose.ui.text.lerp(type.headlineMedium, type.titleLarge, fraction)
                androidx.compose.material3.ProvideTextStyle(style) {
                    CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
                        if (titleContent != null) titleContent() else Text(title, maxLines = 1)
                    }
                }
            }
            CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
                Row(verticalAlignment = Alignment.CenterVertically, content = actions)
            }
        }
    }
}

private val RootBarExpanded = 88.dp
private val RootBarExpandedNoSubtitle = 72.dp
private val RootBarCollapsed = 64.dp

/**
 * The root top bar's nested-scroll connection, for the root screen's scrolling content. [PlPullToRefresh] applies
 * it between itself and the list; content without a pull to refresh applies it with `Modifier.nestedScroll`.
 */
val LocalRootBarScroll = staticCompositionLocalOf<NestedScrollConnection?> { null }

/**
 * `settings` → Settings (alerts, clubs, live score and appearance live there), with a 6 dp
 * dot while something stops alerts arriving: notifications off, exact alarms off or the battery restricted.
 */
@Composable
fun AlertsAction() {
    val context = LocalContext.current
    val nav = LocalNavigator.current
    var ok by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        ok = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (android.os.Build.VERSION.SDK_INT < 31 || context.getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()) &&
            context.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
        onPauseOrDispose { }
    }
    IconButton(onClick = { nav.openAlerts() }, modifier = Modifier.testTag("alerts")) {
        BadgedBox(badge = { if (!ok) Badge(containerColor = PlTheme.colors.live, modifier = Modifier.size(6.dp)) }) {
            PlIcon(com.plbox.app.R.drawable.ic_settings, if (ok) "Settings" else "Settings, alerts may not arrive")
        }
    }
}

/** `search` → Search (tagged `search`). */
@Composable
fun SearchAction() {
    val nav = LocalNavigator.current
    // The button grows into the Search field (shared bounds, re-measured, circle → pill) and back (A37).
    IconButton(
        onClick = { nav.openSearch() },
        modifier = Modifier
            .sharedBounds(SharedKeys.SEARCH, resize = SharedResize.Remeasure, clip = androidx.compose.foundation.shape.CircleShape)
            .testTag("search"),
    ) {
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

    /** Match centre sections by state (3.8, content.md 6); the first is the default. */
    fun forMatch(m: Match): List<DetailSection> = when {
        m.abandoned -> listOf(summary, stats, lineups, commentary)
        m.state == MatchState.Scheduled -> listOf(preview, lineups)
        m.state == MatchState.Live || m.state == MatchState.HalfTime -> listOf(live, stats, lineups, commentary)
        m.state == MatchState.FullTime -> listOf(summary, stats, lineups, commentary)
        else -> listOf(preview)
    }

    val club = listOf(overview, matches, squad, news)
}

/**
 * The floating back button (design.md 2.2): a 40 dp Circle in a 48 dp target, tagged `back`.
 * On colour: ink 24 % with a white arrow; on neutral: well with an onSurface arrow.
 */
@Composable
fun FloatingBackButton(onColour: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, lightIcons: Boolean = true) {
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
            Modifier.size(40.dp).clip(CircleShape).background(
                when {
                    !onColour -> colors.well
                    lightIcons -> colors.ink.copy(alpha = 0.24f)
                    // A light header (Fulham's off-white): a faint ink disc with an ink arrow.
                    else -> colors.ink.copy(alpha = 0.10f)
                },
            ),
            contentAlignment = Alignment.Center,
        ) {
            PlIcon(PlIcons.back, null, tint = if (!onColour) colors.onSurface else if (lightIcons) Color.White else colors.ink)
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
 * What the destination on screen wants from the status bar: light icons (true), dark icons (false), or the
 * theme default (null). The shell gives each destination its own request and applies the one of the
 * destination that is resumed, so pushes, pops and predictive back always end with the right icons.
 */
@Stable
class StatusBarRequest {
    var light: Boolean? by mutableStateOf(null)
}

/** The current destination's [StatusBarRequest]; null outside the shell. */
val LocalStatusBarRequest = staticCompositionLocalOf<StatusBarRequest?> { null }

/**
 * Light or dark status-bar icons while composed (design.md 1.2: light icons over panels with luminance < 0.5).
 * Inside the shell it writes the destination's [StatusBarRequest] (cleared on dispose); outside (gallery, tests)
 * it sets the window directly and restores the theme default on dispose.
 */
@Composable
fun StatusBarIcons(light: Boolean) {
    val request = LocalStatusBarRequest.current
    if (request != null) {
        SideEffect { request.light = light }
        DisposableEffect(request) { onDispose { request.light = null } }
        return
    }
    val view = LocalView.current
    if (view.isInEditMode) return
    val dark = PlTheme.colors.isDark
    DisposableEffect(light, dark) {
        applyStatusBarIcons(view, light)
        onDispose { applyStatusBarIcons(view, dark) }
    }
}

/** Set the window's status-bar icons: light icons when [light]. */
internal fun applyStatusBarIcons(view: View, light: Boolean) {
    val window = (view.context as? Activity)?.window ?: return
    WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !light
}

/**
 * Navigation-bar icons (gesture handle, 3-button scrim) follow the app theme, not the system setting that
 * `enableEdgeToEdge` read at start-up, so a Light or Dark theme picked in Settings keeps the handle visible.
 */
internal fun applyNavigationBarIcons(view: View, dark: Boolean) {
    val window = (view.context as? Activity)?.window ?: return
    WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !dark
}

/**
 * Applies [request] (or the theme default) to the window whenever the enclosing NavBackStackEntry is resumed,
 * and again whenever the request changes while it is. Also sets the navigation-bar icons for the theme.
 */
@Composable
internal fun StatusBarHost(request: StatusBarRequest) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val dark = PlTheme.colors.isDark
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(request, dark, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            applyNavigationBarIcons(view, dark)
            snapshotFlow { request.light ?: dark }.collect { applyStatusBarIcons(view, it) }
        }
    }
}

/**
 * The section switcher (design.md 2.3): a vibrant ink `HorizontalFloatingToolbar` (level-3 shadow) with
 * connected ToggleButtons — selected: volt with icon + labelMedium label; unselected: icon only, 48 dp,
 * onInkVariant on the toolbar's own ink — each tagged `section-<key>`; the selected button grows and shrinks with
 * the spatial spec. [fab] (Match centre only: [com.plbox.app.ui.components.BellFab]) goes in the FAB slot and
 * stays when collapsed. Without a FAB the toolbar slides away while [expanded] is false.
 */
@Composable
fun SectionToolbar(
    sections: List<DetailSection>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = true,
    fab: (@Composable () -> Unit)? = null,
    newKeys: Set<String> = emptySet(),
    liveKeys: Set<String> = emptySet(),
    tagPrefix: String = "section",
) {
    val colors = PlTheme.colors
    val toolbarColors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(
        toolbarContainerColor = colors.ink,
        toolbarContentColor = colors.onInk,
        fabContainerColor = colors.ink,
        fabContentColor = colors.onInk,
    )
    // The selected item names its section only when the whole bar (its longest label, the FAB and a 16 dp margin
    // each side) fits the window; on a narrow phone every item is an icon, the selected one still in volt.
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val labelStyle = PlTheme.typography.labelMedium
    val density = androidx.compose.ui.platform.LocalDensity.current
    val windowWidth = with(density) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp() }
    val labelWidths = remember(sections, labelStyle) {
        with(density) { sections.map { measurer.measure(it.label, labelStyle, maxLines = 1).size.width.toDp() } }
    }
    val longestLabel = labelWidths.maxOrNull() ?: 0.dp
    val n = sections.size
    val barWidth = ItemWidth * (n - 1) + (ItemPad * 2 + IconSize + LabelGap + longestLabel) +
        ButtonGroupDefaults.ConnectedSpaceBetween * (n - 1) + ToolbarPadding * 2 + (if (fab != null) FabWidth else 0.dp)
    val showLabels = barWidth + Space.screen * 2 <= windowWidth
    val buttons: @Composable RowScope.() -> Unit = {
        CompositionLocalProvider(LocalBackdrop provides Backdrop.Colour) {
            Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                sections.forEachIndexed { i, s ->
                    val on = i == selected
                    // The bar never changes width (it is centred, so a change would slide it): the selected pill
                    // is always as wide as the longest label needs, its icon and label centred in it, and the pill
                    // that grows and the one that shrinks share one unbouncy spring, so their widths always sum
                    // to the same total.
                    val shown by androidx.compose.animation.core.animateFloatAsState(
                        if (on && showLabels) 1f else 0f, PillSpring, label = "sectionLabel",
                    )
                    val spare = (longestLabel - labelWidths[i]) / 2
                    // Unselected items are icon-only: a long press shows the section's name (A16 f).
                    androidx.compose.material3.TooltipBox(
                        positionProvider = androidx.compose.material3.TooltipDefaults.rememberTooltipPositionProvider(
                            androidx.compose.material3.TooltipAnchorPosition.Above,
                        ),
                        tooltip = { PlainTooltip { Text(s.label) } },
                        state = androidx.compose.material3.rememberTooltipState(),
                    ) {
                    ToggleButton(
                        checked = on,
                        onCheckedChange = { onSelect(i) },
                        modifier = Modifier
                            .height(48.dp)
                            .widthIn(min = 48.dp)
                            .testTag("$tagPrefix-${s.key}")
                            .semantics { contentDescription = s.label },
                        shapes = when (i) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            sections.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        colors = ToggleButtonDefaults.colors(
                            containerColor = Color.Transparent,
                            contentColor = colors.onInkVariant,
                            checkedContainerColor = colors.volt,
                            checkedContentColor = colors.onVolt,
                        ),
                        contentPadding = PaddingValues(horizontal = ItemPad),
                    ) {
                        Spacer(Modifier.width(spare * shown))
                        Box {
                            PlIcon(if (on) s.iconSelected else s.icon, null, size = 20.dp, tint = LocalContentColor.current)
                            // A tab that appeared on an open screen (Principle 8, content.md 4.2): a 6 dp volt dot
                            // with a 1.5 dp ring in the toolbar's ink at the icon's top-end, until it is visited.
                            // Live: a 6 dp live-red dot with the same ink ring (the root nav's Today and Matches).
                            if (s.key in liveKeys) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 3.dp, y = (-3).dp)
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(if (on) colors.volt else colors.ink)
                                        .padding(1.5.dp)
                                        .clip(CircleShape)
                                        .background(colors.live),
                                )
                            } else if (!on && s.key in newKeys) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 3.dp, y = (-3).dp)
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(colors.ink)
                                        .padding(1.5.dp)
                                        .clip(CircleShape)
                                        .background(colors.volt)
                                        .testTag("section-new-${s.key}"),
                                )
                            }
                        }
                        // The label is revealed from the icon as the pill widens, and faded with it.
                        Box(Modifier.width((LabelGap + labelWidths[i] + spare) * shown).clipToBounds()) {
                            Text(
                                s.label,
                                style = PlTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .wrapContentWidth(Alignment.Start, unbounded = true)
                                    .padding(start = LabelGap)
                                    .graphicsLayer { alpha = shown },
                            )
                        }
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
            expandedShadowElevation = ToolbarShadow,
            collapsedShadowElevation = ToolbarShadow,
            content = buttons,
        )
    } else {
        AnimatedVisibility(
            visible = expanded,
            modifier = modifier,
            enter = slideInVertically(PlTheme.motion.defaultSpatialSpec()) { it * 2 } + fadeIn(PlTheme.motion.defaultEffectsSpec()),
            exit = slideOutVertically(PlTheme.motion.defaultSpatialSpec()) { it * 2 } + fadeOut(PlTheme.motion.defaultEffectsSpec()),
        ) {
            HorizontalFloatingToolbar(
                expanded = true,
                colors = toolbarColors,
                expandedShadowElevation = ToolbarShadow,
                collapsedShadowElevation = ToolbarShadow,
                content = buttons,
            )
        }
    }
}

/** Elevation level 3, on both toolbar variants. */
private val ToolbarShadow = 6.dp

/** The toolbar's measures, for deciding whether the selected item can show its label. */
private val ItemWidth = 48.dp
private val ItemPad = 14.dp
/** No bounce: an overshoot would make the bar's width wobble. */
private val PillSpring = androidx.compose.animation.core.spring<Float>(dampingRatio = 1f, stiffness = 500f)
private val IconSize = 20.dp
private val LabelGap = 8.dp
private val ToolbarPadding = 8.dp
/** The FAB (56 dp) and its gap to the toolbar. */
private val FabWidth = 64.dp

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
 * - When 70 % of the header has gone, the pinned 64 dp [compactBar] fades in on [compactBarFill]
 *   ([MatchCompactBar], [ClubCompactBar], [PlayerCompactBar]).
 * - The [FloatingBackButton] stays at the top-left (on colour while the header or compact bar shows).
 * - [sections] are pages of a `HorizontalPager` switched by the [SectionToolbar] (swipe switches too, and no
 *   back-stack entries are added). Pages are tracked by **key**: [section] (the route argument; the first when
 *   null) picks the first page, a later change of [section] (a notification re-opening the match) moves to it, and
 *   when [sections] change (a match kicks off: Preview · Line-ups → Live · Stats · Line-ups · Commentary) the page
 *   with the same key stays selected, else the first. [onSectionChange] hears every settled change. With a single
 *   section and no [fab] the toolbar is hidden. [fab] goes in the toolbar's FAB slot.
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
    onSectionChange: ((String) -> Unit)? = null,
    /** Section keys that appeared while the screen was open: their toolbar items carry a "new" dot (A16 e). */
    newKeys: Set<String> = emptySet(),
    page: @Composable (section: DetailSection, contentPadding: PaddingValues) -> Unit,
) {
    val colors = PlTheme.colors
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val barPx = with(density) { (statusTop + 64.dp).toPx() }
    var headerPx by remember { mutableIntStateOf(0) }
    val offset = remember { mutableFloatStateOf(0f) }
    var toolbarExpanded by remember { mutableStateOf(true) }
    val maxCollapse = (headerPx - barPx).coerceAtLeast(0f)
    val settle = PlTheme.motion.defaultSpatialSpec<Float>()
    val connection = remember(maxCollapse, settle) {
        object : NestedScrollConnection {
            /**
             * After a drag or fling, a half-collapsed header never rests: it goes to the end the fling points at,
             * or the nearer end (a header part-way implies the page is at its top, so expanding is safe).
             */
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val at = -offset.floatValue
                if (at <= 0.5f || at >= maxCollapse - 0.5f) return Velocity.Zero
                val v = consumed.y + available.y
                val end = when {
                    v < -SETTLE_VELOCITY -> -maxCollapse
                    v > SETTLE_VELOCITY -> 0f
                    at > maxCollapse / 2f -> -maxCollapse
                    else -> 0f
                }
                androidx.compose.animation.core.animate(offset.floatValue, end, animationSpec = settle) { value, _ ->
                    offset.floatValue = value.coerceIn(-maxCollapse, 0f)
                }
                return available
            }

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy < -1f) toolbarExpanded = false else if (dy > 1f) toolbarExpanded = true
                if (dy >= 0f) return Offset.Zero
                val next = (offset.floatValue + dy).coerceAtLeast(-maxCollapse)
                val used = next - offset.floatValue
                offset.floatValue = next
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy <= 0f) return Offset.Zero
                val next = (offset.floatValue + dy).coerceAtMost(0f)
                val used = next - offset.floatValue
                offset.floatValue = next
                return Offset(0f, used)
            }
        }
    }

    // Key-based paging: the selected key survives section-list changes and configuration changes.
    val keys = remember(sections) { sections.map { it.key } }
    var currentKey by rememberSaveable { mutableStateOf(section?.takeIf { it in keys } ?: keys.first()) }
    var appliedRoute by rememberSaveable { mutableStateOf(section) }
    val pager = rememberPagerState(initialPage = keys.indexOf(currentKey).coerceAtLeast(0)) { sections.size }
    val scope = rememberCoroutineScope()
    val onChange by rememberUpdatedState(onSectionChange)
    // A tapped section moves the pill on the next frame (A16 a); cleared once the pager settles there.
    var pending by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(keys) {
        val want = keys.indexOf(currentKey).takeIf { it >= 0 } ?: 0
        if (pager.currentPage != want) pager.scrollToPage(want)
        snapshotFlow { pager.settledPage }.collect { p ->
            if (pending == p) pending = null
            val k = keys.getOrNull(p) ?: return@collect
            if (k != currentKey) {
                currentKey = k
                onChange?.invoke(k)
            }
        }
    }
    LaunchedEffect(section, keys) {
        if (section == appliedRoute) return@LaunchedEffect
        appliedRoute = section
        val i = section?.let(keys::indexOf) ?: -1
        if (i >= 0 && i != pager.currentPage) pager.animateScrollToPage(i)
    }

    val collapsed by remember(maxCollapse) {
        derivedStateOf { maxCollapse > 0f && -offset.floatValue >= PlMotion.COMPACT_BAR_AT * maxCollapse }
    }
    val barAlpha = animateFloatAsState(if (collapsed) 1f else 0f, PlTheme.motion.defaultEffectsSpec(), label = "compact")
    StatusBarIcons(light = if (collapsed) ClubColors.lightStatusIcons(compactBarFill) else headerLuminanceLight)

    BoxWithConstraints(modifier.fillMaxSize().background(colors.surface).nestedScroll(connection)) {
        val pagerHeight = maxHeight - statusTop - 64.dp
        val bottom = DetailInsets.bottom()
        val hasToolbar = sections.size > 1 || fab != null
        val padding = PaddingValues(
            bottom = if (hasToolbar) bottom else Space.listEnd + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
        )
        HorizontalPager(
            state = pager,
            key = { sections.getOrNull(it)?.key ?: it },
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxWidth()
                .height(pagerHeight)
                .offset { IntOffset(0, (headerPx + offset.floatValue).roundToInt()) },
        ) { i ->
            // Neighbours are composed ahead (no blank first frame on a swipe); their entrances, reveals and
            // count-ups wait until the page is settled or being swiped into view.
            val active by remember(i) { derivedStateOf { pageInView(pager, i) } }
            CompositionLocalProvider(com.plbox.app.ui.components.LocalPageActive provides active) { page(sections[i], padding) }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .offset { IntOffset(0, offset.floatValue.roundToInt()) }
                .onSizeChanged { headerPx = it.height },
        ) { header() }

        if (collapsed || barAlpha.value > 0f) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(statusTop + 64.dp)
                    .graphicsLayer { alpha = barAlpha.value }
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
            lightIcons = if (collapsed) ClubColors.lightStatusIcons(compactBarFill) else headerLuminanceLight,
        )

        // The toolbar belongs to its page (A16 d): it enters with the destination's own enter transition and is drawn
        // in the page's layer, never in the shared-element overlay over the screen being left.
        val navScope = LocalNavAnimatedScope.current
        val spatial = PlTheme.motion.defaultSpatialSpec<IntOffset>()
        val effects = PlTheme.motion.defaultEffectsSpec<Float>()
        val withPage = if (navScope != null) with(navScope) {
            Modifier.animateEnterExit(
                enter = slideInVertically(spatial) { it / 2 } + fadeIn(effects),
                exit = fadeOut(PlTheme.motion.fastEffectsSpec()),
            )
        } else Modifier
        // A critically damped page spring (A16 c): no overshoot, so the next page's edge never flashes.
        val pageSpec = androidx.compose.animation.core.spring<Float>(dampingRatio = 1f, stiffness = 380f)
        AnimatedVisibility(
            visible = hasToolbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp)
                .then(withPage),
            enter = slideInVertically(spatial) { it / 2 } + fadeIn(effects),
            exit = slideOutVertically(spatial) { it / 2 } + fadeOut(PlTheme.motion.fastEffectsSpec()),
        ) {
            SectionToolbar(
                sections = sections,
                // The pill answers a tap on the next frame and follows a swipe's target page (A16 a).
                selected = (pending ?: if (pager.isScrollInProgress) pager.targetPage else pager.currentPage).coerceIn(0, sections.lastIndex),
                onSelect = { target ->
                    pending = target
                    // Any distance scrolls through at the same spring (A16 b): no hard cut on a jump of 2 or more.
                    scope.launch { pager.animateScrollToPage(target, animationSpec = pageSpec) }
                },
                expanded = toolbarExpanded,
                fab = fab,
                newKeys = newKeys,
            )
        }
    }
}

/** True when page [i] is settled or partly in view during a swipe. */
private fun pageInView(pager: androidx.compose.foundation.pager.PagerState, i: Int): Boolean {
    if (!pager.isScrollInProgress) return pager.settledPage == i
    val at = pager.currentPage + pager.currentPageOffsetFraction
    return kotlin.math.abs(at - i) < 1f
}

/** Fling speed (px/s) past which a half-collapsed header follows the fling's direction. */
private const val SETTLE_VELOCITY = 600f

// ---- Compact bars ------------------------------------------------------------------------------

/**
 * The Match centre's 64 dp compact bar (on ink): crest 24, abbr, score (or kick-off time), abbr, crest 24, then
 * the status chip at the end ("67'", "Play stopped", "HT", "FT", "P–P", "Abandoned" or the time).
 */
@Composable
fun RowScope.MatchCompactBar(match: Match) {
    val colors = PlTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ClubCrest(match.home.club, 24.dp, clickable = false, contentDescription = null)
        Text(match.home.club.abbr, style = PlType.scoreXS, color = colors.onInk)
        Text(
            if (match.hasScore || match.abandonedScore != null) Format.score(match).orEmpty() else BugText.time(match),
            style = PlType.scoreS,
            color = if (match.abandoned) colors.onInkVariant else colors.onInk,
        )
        Text(match.away.club.abbr, style = PlType.scoreXS, color = colors.onInk)
        ClubCrest(match.away.club, 24.dp, clickable = false, contentDescription = null)
    }
    Spacer(Modifier.weight(1f))
    when {
        match.abandoned -> StatusChip("Abandoned")
        match.state == MatchState.Live -> LiveChip(match.clockLabel, stopped = match.suspended)
        match.state == MatchState.HalfTime -> StatusChip("HT")
        match.state == MatchState.FullTime -> StatusChip("FT")
        match.state == MatchState.Postponed -> StatusChip("P–P")
        else -> StatusChip(BugText.time(match))
    }
}

/** The Club page's compact bar (on the club field): crest on its plate, short name in titleMedium onPanel. */
@Composable
fun RowScope.ClubCompactBar(club: Club, fill: Color = Color(club.palette.field)) {
    ClubCrest(club, 22.dp, plate = CrestPlate.Club, reservePlate = true, clickable = false, contentDescription = null)
    Spacer(Modifier.width(12.dp))
    Text(club.shortName, style = PlTheme.typography.titleMedium, color = ClubColors.onPanel(club.palette, com.plbox.app.ui.components.liftedFill(club.palette, fill)), maxLines = 1)
}

/** The Player page's compact bar (on the club field): a 32 dp avatar and the full name in titleMedium onPanel. */
@Composable
fun RowScope.PlayerCompactBar(
    playerId: String,
    name: String?,
    palette: ClubPalette,
    fill: Color = Color(palette.field),
    shirt: Int? = null,
    personName: PersonName? = null,
) {
    PlayerAvatar(playerId, 32.dp, palette, shirt = shirt, name = personName, clickable = false, sharedKey = null)
    Spacer(Modifier.width(12.dp))
    Text(name.orEmpty(), style = PlTheme.typography.titleMedium, color = ClubColors.onPanel(palette, com.plbox.app.ui.components.liftedFill(palette, fill)), maxLines = 1)
}
