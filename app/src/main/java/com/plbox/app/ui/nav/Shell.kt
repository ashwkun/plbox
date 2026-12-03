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
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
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
import com.plbox.app.live.ScheduleWorker
import com.plbox.app.ui.Load
import com.plbox.app.ui.ShellData
import com.plbox.app.ui.ShellViewModel
import com.plbox.app.ui.alerts.AlertsScreen
import com.plbox.app.ui.club.ClubScreen
import com.plbox.app.ui.debug.Gallery
import com.plbox.app.ui.match.MatchScreen
import com.plbox.app.ui.matches.MatchesScreen
import com.plbox.app.ui.news.NewsScreen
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

            override fun toggleBell(matchId: String) {
                ensureNotifications()
                scope.launch {
                    app.prefs.toggleBell(matchId)
                    runCatching { ScheduleWorker.runNow(context) }
                }
            }

            override fun toggleFollow(clubId: String) {
                ensureNotifications()
                scope.launch {
                    app.prefs.toggleFollow(clubId)
                    runCatching { ScheduleWorker.runNow(context) }
                }
            }
        }
    }

    LaunchedEffect(start) { start?.let { navigator.open(it, synthetic = true) } }
    LaunchedEffect(links) { links.collect { navigator.open(it, synthetic = true) } }

    val entry by nav.currentBackStackEntryAsState()
    val currentTab = entry?.destination.tab()
    val showBar = entry == null || currentTab != null
    val barPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 64.dp

    CompositionLocalProvider(
        LocalNavigator provides navigator,
        LocalAppActions provides actions,
        LocalSettings provides settings,
        LocalReselect provides reselect,
        LocalShellData provides shell,
        LocalShellRefresh provides shellVm::refresh,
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
                        enterTransition = { enter() },
                        exitTransition = { exit() },
                        popEnterTransition = { enter() },
                        popExitTransition = { exit() },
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
                            MatchScreen(matchId = r.id, section = section)
                        }
                        detail<ClubRoute> { e ->
                            val r = e.toRoute<ClubRoute>()
                            val section by e.savedStateHandle.getStateFlow(SECTION_KEY, r.section).collectAsStateWithLifecycle()
                            ClubScreen(teamId = r.teamId, section = section)
                        }
                        detail<PlayerRoute> { PlayerScreen(playerId = it.toRoute<PlayerRoute>().playerId) }
                        detail<GalleryRoute> { Gallery() }
                    }
                    AnimatedVisibility(
                        visible = showBar,
                        modifier = Modifier.align(Alignment.BottomCenter).aboveSharedElements(),
                        enter = slideInVertically(PlTheme.motion.defaultSpatialSpec()) { it },
                        exit = slideOutVertically(PlTheme.motion.defaultSpatialSpec()) { it },
                    ) {
                        BottomBar(currentTab, settings, shell.value, onSelect = navigator::openTab)
                    }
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
    CompositionLocalProvider(LocalNavAnimatedScope provides this, LocalBottomBarPadding provides barPadding) { content(e) }
}

private inline fun <reified T : Any> NavGraphBuilder.detail(noinline content: @Composable (NavBackStackEntry) -> Unit) =
    composable<T> { e -> CompositionLocalProvider(LocalNavAnimatedScope provides this) { content(e) } }

/** Fade-through between tab roots (M3: 90 ms out, 210 ms in from 92 %); a plain fade on push and pop. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.enter(): EnterTransition =
    if (initialState.destination.tab() != null && targetState.destination.tab() != null) {
        fadeIn(tween(210, delayMillis = 90)) + scaleIn(tween(210, delayMillis = 90), initialScale = 0.92f)
    } else fadeIn(tween(300))

private fun AnimatedContentTransitionScope<NavBackStackEntry>.exit(): ExitTransition =
    if (initialState.destination.tab() != null && targetState.destination.tab() != null) fadeOut(tween(90))
    else fadeOut(tween(300))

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
 */
class ShellNavigator(
    private val nav: NavHostController,
    private val reselect: ReselectSignal,
    private val exit: () -> Unit,
) : AppNavigator {

    override fun openMatch(id: String, section: String?) =
        openDetail(MatchRoute(id, section), section) { it.destination.hasRoute<MatchRoute>() && it.toRoute<MatchRoute>().id == id }

    override fun openClub(id: String, section: String?) =
        openDetail(ClubRoute(id, section), section) { it.destination.hasRoute<ClubRoute>() && it.toRoute<ClubRoute>().teamId == id }

    override fun openPlayer(id: String) =
        openDetail(PlayerRoute(id), null) { it.destination.hasRoute<PlayerRoute>() && it.toRoute<PlayerRoute>().playerId == id }

    override fun openAlerts() = openDetail(AlertsRoute, null) { it.destination.hasRoute<AlertsRoute>() }

    override fun openSearch() = openDetail(SearchRoute, null) { it.destination.hasRoute<SearchRoute>() }

    override fun openTable(after: Int?) = switchTo(TableRoute(after), restore = after == null)

    override fun openMatches(mw: Int?) = switchTo(MatchesRoute(mw), restore = mw == null)

    override fun openStats(board: String?) = switchTo(StatsRoute(board), restore = board == null)

    override fun openTab(tab: Tab) {
        if (nav.currentBackStackEntry?.destination.tab() == tab) {
            reselect.bump(tab)
            return
        }
        switchTo(tab.route(), restore = true)
    }

    override fun back() {
        if (!nav.popBackStack()) exit()
    }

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

    private fun switchTo(route: Any, restore: Boolean) {
        nav.navigate(route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = restore
        }
    }

    private fun openDetail(route: Any, section: String?, same: (NavBackStackEntry) -> Boolean) {
        val existing = nav.currentBackStack.value.lastOrNull(same)
        if (existing == null) {
            nav.navigate(route)
            return
        }
        while (nav.currentBackStackEntry != existing && nav.popBackStack()) Unit
        if (section != null) existing.savedStateHandle[SECTION_KEY] = section
    }
}
