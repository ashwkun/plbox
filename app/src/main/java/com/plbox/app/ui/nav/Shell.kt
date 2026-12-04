package com.plbox.app.ui.nav

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.plbox.app.app
import com.plbox.app.data.Settings
import com.plbox.app.data.ThemePref
import com.plbox.app.model.Match
import com.plbox.app.live.ScheduleWorker
import com.plbox.app.ui.Load
import com.plbox.app.ui.ShellData
import com.plbox.app.ui.ShellViewModel
import com.plbox.app.ui.alerts.AlertsScreen
import com.plbox.app.ui.components.LocalSkeletonPhase
import com.plbox.app.ui.components.rememberSkeletonPhase
import com.plbox.app.ui.club.ClubScreen
import com.plbox.app.ui.debug.Gallery
import com.plbox.app.ui.match.MatchScreen
import com.plbox.app.ui.matches.MatchesScreen
import com.plbox.app.ui.news.LocalStories
import com.plbox.app.ui.news.NewsScreen
import com.plbox.app.ui.news.StorySheetHost
import com.plbox.app.ui.news.rememberStorySheetState
import com.plbox.app.ui.player.PlayerScreen
import com.plbox.app.ui.search.SearchScreen
import com.plbox.app.ui.stats.StatsScreen
import com.plbox.app.ui.table.TableScreen
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.today.TodayScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

/** The shell's current-matchweek feed (badges, Today subtitle); screens may read it for an instant first frame. */
val LocalShellData = compositionLocalOf { Load<ShellData>() }

/** Re-fetch the shell feed (Retry on errors that come from [LocalShellData]). */
val LocalShellRefresh = androidx.compose.runtime.staticCompositionLocalOf<() -> Unit> { {} }

/**
 * The real app shell: theme-agnostic (wrap it in `PlTheme`), used by MainActivity and by ShotsTest.
 *
 * - `SharedTransitionLayout` around a type-safe `NavHost` whose start is Today; each destination provides its
 *   `AnimatedVisibilityScope` through [LocalNavAnimatedScope] (see `Modifier.sharedCrest` etc.).
 * - Fade-through between tab roots; fade plus shared elements on push; predictive back from the manifest.
 * - A `ShortNavigationBar` (tags `nav-<tab>`, live badges) that slides away on detail routes.
 * - [start]: an initial deep link (tabs switch, details build the synthetic stack [Today, X]).
 * - [links]: further deep links while running (notifications, adb).
 */
@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalComposeUiApi::class)
@Composable
fun AppShell(
    modifier: Modifier = Modifier,
    start: DeepLink? = null,
    links: Flow<DeepLink> = emptyFlow(),
    onExit: () -> Unit = {},
) {
    val context = LocalContext.current
    val app = context.app
    val colors = PlTheme.colors
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val reselect = remember { ReselectSignal() }
    val navigator = remember(nav) { ShellNavigator(nav, reselect, onExit) }
    val settings by app.prefs.settings.collectAsStateWithLifecycle(initialValue = Settings())

    val shellVm = viewModel { ShellViewModel(app) }
    LifecycleResumeEffect(shellVm) {
        shellVm.resume()
        runCatching { ScheduleWorker.runNow(context) }
        onPauseOrDispose { shellVm.pause() }
    }
    val shell by shellVm.shell.state.collectAsStateWithLifecycle()

    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val actions = remember(app) {
        object : AppActions {
            private fun ensureNotifications() {
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) runCatching { askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }

            /** Write, then let the scheduler pick the change up (alarms, the live service). */
            private fun write(ask: Boolean, block: suspend () -> Unit) {
                if (ask) ensureNotifications()
                scope.launch {
                    block()
                    runCatching { ScheduleWorker.runNow(context) }
                }
            }

            override fun setMatchAlerts(match: Match, on: Boolean) =
                write(on) { app.prefs.setMatchAlerts(match.id, match.home.club.id, match.away.club.id, on) }

            override fun toggleFollow(clubId: String) = write(clubId !in settings.followed) { app.prefs.toggleFollow(clubId) }

            override fun setMainClub(clubId: String) = write(true) { app.prefs.setMainClub(clubId) }

            override fun setTheme(theme: ThemePref) {
                scope.launch { app.prefs.setTheme(theme) }
            }
        }
    }

    LaunchedEffect(start) { start?.let { navigator.open(it, synthetic = true) } }
    LaunchedEffect(links) { links.collect { navigator.open(it, synthetic = true) } }

    val entry by nav.currentBackStackEntryAsState()
    val currentTab = entry?.destination.tab()
    val showBar = entry == null || currentTab != null
    val barPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 64.dp
    val motion = MaterialTheme.motionScheme
    val skeleton = rememberSkeletonPhase()
    val stories = rememberStorySheetState()
    val media = remember { com.plbox.app.ui.media.MediaOverlayState() }
    androidx.compose.runtime.SideEffect { stories.player = media::playStory }
    val motionScale by com.plbox.app.ui.theme.rememberMotionScale()
    val liveDot = com.plbox.app.ui.components.rememberLiveDotPhase()
    val goalHaptics = remember { com.plbox.app.ui.components.GoalHaptics() }

    CompositionLocalProvider(
        LocalNavigator provides navigator,
        LocalAppActions provides actions,
        LocalSettings provides settings,
        LocalReselect provides reselect,
        LocalShellData provides shell,
        LocalShellRefresh provides shellVm::refresh,
        LocalSkeletonPhase provides skeleton,
        com.plbox.app.ui.theme.LocalMotionScale provides motionScale,
        com.plbox.app.ui.components.LocalLiveDotPhase provides liveDot,
        com.plbox.app.ui.components.LocalGoalHaptics provides goalHaptics,
        LocalStories provides stories,
        com.plbox.app.ui.components.LocalPhotoInSheet provides { key -> stories.showsPhoto(key) || media.showsPhoto(key) },
        com.plbox.app.ui.media.LocalMediaOverlay provides media,
        // Screens draw straight on the shell's surface (no M3 Surface per screen), so default text to onSurface.
        LocalContentColor provides colors.onSurface,
    ) {
        SharedTransitionLayout(modifier.fillMaxSize().background(colors.surface).semantics { testTagsAsResourceId = true }) {
            CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                Box(Modifier.fillMaxSize()) {
                    NavHost(
                        navController = nav,
                        startDestination = TodayRoute,
                        modifier = Modifier.fillMaxSize(),
                        enterTransition = { enter(motion) },
                        exitTransition = { exit(motion) },
                        popEnterTransition = { popEnter(motion) },
                        popExitTransition = { popExit(motion) },
                    ) {
                        root<TodayRoute>(barPadding) { TodayScreen() }
                        root<MatchesRoute>(barPadding) { MatchesScreen(matchweek = it.toRoute<MatchesRoute>().mw) }
                        root<TableRoute>(barPadding) { TableScreen(after = it.toRoute<TableRoute>().after) }
                        root<StatsRoute>(barPadding) { StatsScreen(board = it.toRoute<StatsRoute>().board) }
                        root<NewsRoute>(barPadding) { NewsScreen() }
                        detail<AlertsRoute> { AlertsScreen() }
                        detail<SearchRoute> { SearchScreen() }
                        detail<MatchRoute> { e ->
                            val r = e.toRoute<MatchRoute>()
                            val section by e.savedStateHandle.getStateFlow(SECTION_KEY, r.section).collectAsStateWithLifecycle()
                            MatchScreen(matchId = r.id, section = section, from = r.from)
                        }
                        detail<ClubRoute> { e ->
                            val r = e.toRoute<ClubRoute>()
                            val section by e.savedStateHandle.getStateFlow(SECTION_KEY, r.section).collectAsStateWithLifecycle()
                            ClubScreen(teamId = r.teamId, section = section, from = r.from)
                        }
                        detail<PlayerRoute> { e ->
                            val r = e.toRoute<PlayerRoute>()
                            PlayerScreen(playerId = r.playerId, from = r.from, hint = PlayerHint(r.clubId, r.shirt, r.name))
                        }
                        detail<GalleryRoute> { Gallery() }
                    }
                    AnimatedVisibility(
                        visible = showBar && !media.isOpen,
                        modifier = Modifier.align(Alignment.BottomCenter).aboveSharedElements(),
                        enter = slideInVertically(PlTheme.motion.defaultSpatialSpec()) { it },
                        exit = slideOutVertically(PlTheme.motion.defaultSpatialSpec()) { it },
                    ) {
                        BottomBar(currentTab, settings, shell.value, onSelect = navigator::openTab)
                    }
                    // One native story reader for every screen (Today, Club, Match centre); News keeps its own.
                    StorySheetHost(stories)
                    // The full-screen player and photo pager (content.md E4, E6), above the story sheet.
                    com.plbox.app.ui.media.MediaOverlayHost(media)
                }
            }
        }
    }
}

internal const val SECTION_KEY = "section"

private inline fun <reified T : Any> NavGraphBuilder.root(
    barPadding: androidx.compose.ui.unit.Dp,
    noinline content: @Composable (NavBackStackEntry) -> Unit,
) = composable<T> { e ->
    val statusBar = remember { StatusBarRequest() }
    StatusBarHost(statusBar)
    CompositionLocalProvider(
        LocalNavAnimatedScope provides this,
        LocalBottomBarPadding provides barPadding,
        LocalStatusBarRequest provides statusBar,
    ) { content(e) }
}

@OptIn(androidx.compose.animation.ExperimentalAnimationApi::class)
private inline fun <reified T : Any> NavGraphBuilder.detail(noinline content: @Composable (NavBackStackEntry) -> Unit) =
    composable<T> { e ->
        val statusBar = remember { StatusBarRequest() }
        StatusBarHost(statusBar)
        // Leaving (pop or predictive back), the page becomes a card: its corners round as it shrinks (A6).
        val corner = transition.animateDp(
            transitionSpec = { MaterialTheme.motionScheme.defaultSpatialSpec() },
            label = "popCorner",
        ) { if (it == androidx.compose.animation.EnterExitState.PostExit) POP_CORNER else 0.dp }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val r = corner.value
                    if (r > 0.dp) {
                        clip = true
                        shape = RoundedCornerShape(r)
                    }
                },
        ) {
            CompositionLocalProvider(LocalNavAnimatedScope provides this@composable, LocalStatusBarRequest provides statusBar) { content(e) }
        }
    }

/** The corner a detail page grows as it is popped. */
private val POP_CORNER = 28.dp

private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabSwitch(): Boolean =
    initialState.destination.tab() != null && targetState.destination.tab() != null

/** Tab ↔ tab is a true fade-through: the old root is gone (90 ms) before the new one fades in and scales up. */
private val fadeThroughIn: EnterTransition =
    fadeIn(tween(210, delayMillis = 90, easing = LinearOutSlowInEasing)) +
        scaleIn(tween(210, delayMillis = 90, easing = LinearOutSlowInEasing), initialScale = 0.92f)
private val fadeThroughOut: ExitTransition = fadeOut(tween(90, easing = FastOutLinearInEasing))

/**
 * Push (A6): the new page fades in and grows from 94 %; the covered page recedes to 96 % and fades a beat later,
 * so no frame shows both at partial alpha without scale. Shared elements fly on top in the SharedTransitionLayout.
 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.enter(m: MotionScheme): EnterTransition =
    if (tabSwitch()) fadeThroughIn
    else fadeIn(m.defaultEffectsSpec()) + scaleIn(m.defaultSpatialSpec(), initialScale = 0.94f)

private fun AnimatedContentTransitionScope<NavBackStackEntry>.exit(m: MotionScheme): ExitTransition =
    if (tabSwitch()) fadeThroughOut
    else scaleOut(m.defaultSpatialSpec(), targetScale = 0.96f) + fadeOut(tween(150, delayMillis = 60))

/**
 * Pop and predictive back (A6): the page underneath comes forward from 96 %; the leaving page shrinks to 90 % as a
 * rounded card ([detail]) and fades, so a back gesture scrubs a card over the previous screen.
 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.popEnter(m: MotionScheme): EnterTransition =
    if (tabSwitch()) fadeThroughIn
    else scaleIn(m.defaultSpatialSpec(), initialScale = 0.96f) + fadeIn(m.defaultEffectsSpec())

private fun AnimatedContentTransitionScope<NavBackStackEntry>.popExit(m: MotionScheme): ExitTransition =
    if (tabSwitch()) fadeThroughOut
    else scaleOut(m.defaultSpatialSpec(), targetScale = 0.9f) + fadeOut(m.fastEffectsSpec())

@Composable
private fun BottomBar(current: Tab?, settings: Settings, shell: ShellData?, onSelect: (Tab) -> Unit) {
    val colors = PlTheme.colors
    ShortNavigationBar(containerColor = colors.navBar) {
        Tab.entries.forEach { tab ->
            val selected = tab == current
            ShortNavigationBarItem(
                selected = selected,
                onClick = { onSelect(tab) },
                modifier = Modifier.testTag("nav-${tab.key}"),
                icon = {
                    val live = shell?.liveCount ?: 0
                    BadgedBox(
                        badge = {
                            when {
                                tab == Tab.Today && shell?.liveFor(settings.followed) == true ->
                                    Badge(containerColor = colors.live, modifier = Modifier.size(6.dp))
                                tab == Tab.Matches && live > 0 ->
                                    Badge(containerColor = colors.liveContainer, contentColor = colors.onLiveContainer) { Text("$live") }
                            }
                        },
                    ) {
                        com.plbox.app.ui.components.PlIcon(if (selected) tab.iconSelected else tab.icon, null)
                    }
                },
                label = { Text(tab.label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium) },
                colors = ShortNavigationBarItemDefaults.colors(
                    selectedIndicatorColor = colors.volt,
                    selectedIconColor = colors.onVolt,
                    selectedTextColorTopIconPosition = colors.onSurface,
                    unselectedIconColor = colors.onSurfaceVariant,
                    unselectedTextColor = colors.onSurfaceVariant,
                ),
            )
        }
    }
}

/**
 * [AppNavigator] on the NavController (design.md 2.5): per-tab stacks with saveState/restoreState, reselect →
 * [ReselectSignal], single-top by id for Match, Club and Player, and back past Today exits.
 *
 * Tapping the tab that owns the current stack (a Match opened from Table, then Table) pops to that tab's root;
 * tapping it again on the root is a reselect. `openTable(after)` and friends do the same and then replace the
 * root when the arguments differ.
 */
class ShellNavigator(
    private val nav: NavHostController,
    private val reselect: ReselectSignal,
    private val exit: () -> Unit,
) : AppNavigator {

    override fun openMatch(id: String, section: String?, from: String?) =
        openDetail(MatchRoute(id, section, from), section) { it.destination.hasRoute<MatchRoute>() && it.toRoute<MatchRoute>().id == id }

    override fun openClub(id: String, section: String?, from: String?) =
        openDetail(ClubRoute(id, section, from), section) { it.destination.hasRoute<ClubRoute>() && it.toRoute<ClubRoute>().teamId == id }

    override fun openPlayer(id: String, from: String?, hint: PlayerHint?) =
        openDetail(PlayerRoute(id, from, hint?.clubId, hint?.shirt, hint?.name), null) {
            it.destination.hasRoute<PlayerRoute>() && it.toRoute<PlayerRoute>().playerId == id
        }

    override fun openAlerts() = openDetail(AlertsRoute, null) { it.destination.hasRoute<AlertsRoute>() }

    override fun openSearch() = openDetail(SearchRoute, null) { it.destination.hasRoute<SearchRoute>() }

    override fun openTable(after: Int?) = switchTo(Tab.Table, TableRoute(after), plain = after == null)

    override fun openMatches(mw: Int?) = switchTo(Tab.Matches, MatchesRoute(mw), plain = mw == null)

    override fun openStats(board: String?) = switchTo(Tab.Stats, StatsRoute(board), plain = board == null)

    override fun openTab(tab: Tab) {
        if (nav.currentBackStackEntry?.destination.tab() == tab) {
            reselect.bump(tab)
            return
        }
        switchTo(tab, tab.route(), plain = true)
    }

    override fun back() {
        if (!nav.popBackStack()) exit()
    }

    /** The tab whose stack is on screen: the nearest tab root at or below the current entry. */
    fun ownerTab(): Tab? = ownerRoot()?.destination.tab()

    private fun ownerRoot(): NavBackStackEntry? = nav.currentBackStack.value.lastOrNull { it.destination.tab() != null }

    /** Handle a deep link; with [synthetic], details are opened on a fresh [Today, X] stack (notifications). */
    fun open(link: DeepLink, synthetic: Boolean = false) {
        when (link) {
            is DeepLink.OpenTab -> openTab(link.tab)
            is DeepLink.OpenTable -> openTable(link.after)
            is DeepLink.OpenMatches -> openMatches(link.mw)
            is DeepLink.OpenStats -> openStats(link.board)
            is DeepLink.OpenMatch -> if (synthetic) fresh(MatchRoute(link.id, link.section)) else openMatch(link.id, link.section)
            is DeepLink.OpenClub -> if (synthetic) fresh(ClubRoute(link.id, link.section)) else openClub(link.id, link.section)
            is DeepLink.OpenPlayer -> if (synthetic) fresh(PlayerRoute(link.id)) else openPlayer(link.id)
            DeepLink.OpenAlerts -> openAlerts()
            DeepLink.OpenSearch -> openSearch()
            DeepLink.OpenGallery -> fresh(GalleryRoute)
            is DeepLink.Debug -> Unit
        }
    }

    private fun fresh(route: Any) {
        nav.navigate(route) {
            popUpTo(nav.graph.findStartDestination().id) { inclusive = false }
            launchSingleTop = true
        }
    }

    /**
     * Go to [tab] showing [route]. [plain]: the route carries no arguments, so the tab's saved stack is restored.
     * When [tab] already owns the stack on screen: pop to its root, then replace the root if [route] has arguments.
     */
    private fun switchTo(tab: Tab, route: Any, plain: Boolean) {
        val root = ownerRoot()
        if (root != null && root.destination.tab() == tab) {
            if (nav.currentBackStackEntry != root) nav.popBackStack(root.destination.id, inclusive = false)
            if (!plain) {
                nav.navigate(route) {
                    popUpTo(root.destination.id) { inclusive = true }
                    launchSingleTop = true
                }
            }
            return
        }
        nav.navigate(route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = plain
        }
    }

    private fun openDetail(route: Any, section: String?, same: (NavBackStackEntry) -> Boolean) {
        val existing = nav.currentBackStack.value.lastOrNull(same)
        if (existing == null) {
            nav.navigate(route)
            return
        }
        while (nav.currentBackStackEntry != existing && nav.popBackStack()) { }
        if (section != null) existing.savedStateHandle[SECTION_KEY] = section
    }
}
