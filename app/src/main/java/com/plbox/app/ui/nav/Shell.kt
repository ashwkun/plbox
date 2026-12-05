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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.setValue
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
import com.plbox.app.ui.table.TableScreen
import com.plbox.app.ui.theme.PlMotion
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.delayed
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

    // Lists clear the floating nav: 64 dp toolbar + 16 dp above the gesture inset.
    val barPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 80.dp
    val motion = MaterialTheme.motionScheme
    // Demand-driven loops (A12): they post frames only while a skeleton or a live dot is composed.
    val skeleton = remember { com.plbox.app.ui.components.skeletonLoop() }
    com.plbox.app.ui.components.RunLoop(skeleton)
    val stories = rememberStorySheetState()
    val media = remember { com.plbox.app.ui.media.MediaOverlayState() }
    androidx.compose.runtime.SideEffect { stories.player = media::playStory }
    val motionScale by com.plbox.app.ui.theme.rememberMotionScale()
    val liveDot = remember { com.plbox.app.ui.components.liveDotLoop() }
    com.plbox.app.ui.components.RunLoop(liveDot)
    val navMotion = remember { NavMotion() }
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
        LocalNavMotion provides navMotion,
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
                        enterTransition = { navMotion.note(pop = false, tab = tabSwitch()); enter(motion, motionScale) },
                        exitTransition = { navMotion.note(pop = false, tab = tabSwitch()); exit(motion, motionScale) },
                        popEnterTransition = { navMotion.note(pop = true, tab = tabSwitch()); popEnter(motion, motionScale) },
                        popExitTransition = { navMotion.note(pop = true, tab = tabSwitch()); popExit(motion, motionScale) },
                    ) {
                        root<TodayRoute>(barPadding) { TodayScreen() }
                        root<MatchesRoute>(barPadding) { MatchesScreen(matchweek = it.toRoute<MatchesRoute>().mw) }
                        root<TableRoute>(barPadding) { it.toRoute<TableRoute>().let { r -> TableScreen(after = r.after, board = r.board) } }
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
                    // One floating nav for the whole app: drawn once over the NavHost, so a tab switch never
                    // redraws, fades or scales it; it slides away while a detail page (with its own toolbar) is on top.
                    val entry by nav.currentBackStackEntryAsState()
                    val currentTab = entry?.destination.tab()
                    ShellNav(
                        current = currentTab,
                        visible = currentTab != null && !media.isOpen,
                        settings = settings,
                        shell = shell.value,
                        onSelect = navigator::openTab,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp),
                    )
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
    val scrim = underScrim()
    Box(Modifier.fillMaxSize().underScrim(scrim)) {
        CompositionLocalProvider(
            LocalNavAnimatedScope provides this@composable,
            LocalBottomBarPadding provides barPadding,
            LocalStatusBarRequest provides statusBar,
        ) { content(e) }
    }
}

/**
 * The nav transition in flight, noted by the NavHost's transition lambdas (A3, A11): whether it is a pop and
 * whether it is a tab ↔ tab fade-through. Destinations read it to pick their scrim and the bottom bar's motion.
 */
@androidx.compose.runtime.Stable
internal class NavMotion {
    var pop by androidx.compose.runtime.mutableStateOf(false)
        private set
    var tab by androidx.compose.runtime.mutableStateOf(true)
        private set

    fun note(pop: Boolean, tab: Boolean) {
        if (this.pop != pop) this.pop = pop
        if (this.tab != tab) this.tab = tab
    }
}

internal val LocalNavMotion = androidx.compose.runtime.staticCompositionLocalOf { NavMotion() }

/**
 * The scrim over the page underneath a detail (A3): 0 → [PlMotion.UNDER_SCRIM_ALPHA] as a push covers it, and back
 * to 0 as a pop (or a predictive back scrub, frame by frame) brings it forward, so the leaving card reads as a layer.
 */
@Composable
private fun androidx.compose.animation.AnimatedVisibilityScope.underScrim(): androidx.compose.runtime.State<Float> {
    val nav = LocalNavMotion.current
    return transition.animateFloat(
        transitionSpec = { MaterialTheme.motionScheme.defaultEffectsSpec() },
        label = "underScrim",
    ) { state ->
        when (state) {
            androidx.compose.animation.EnterExitState.Visible -> 0f
            androidx.compose.animation.EnterExitState.PreEnter -> if (nav.pop && !nav.tab) PlMotion.UNDER_SCRIM_ALPHA else 0f
            androidx.compose.animation.EnterExitState.PostExit -> if (!nav.pop && !nav.tab) PlMotion.UNDER_SCRIM_ALPHA else 0f
        }
    }
}

private fun Modifier.underScrim(alpha: androidx.compose.runtime.State<Float>): Modifier = drawWithContent {
    drawContent()
    val a = alpha.value
    if (a > 0.001f) drawRect(androidx.compose.ui.graphics.Color.Black.copy(alpha = a))
}

/** The tabs as toolbar sections, so the nav and every detail page's switcher are one component. */
private val TAB_SECTIONS = Tab.entries.map { DetailSection(it.key, it.label, it.icon, it.iconSelected) }

/**
 * The floating nav (design.md 2.1): the same ink [SectionToolbar] the detail pages use, 16 dp above the
 * gesture inset — selected tab volt with icon and label, the others icon only; a live-red dot on Today while a
 * followed club plays and on Matches while any match is live. It keeps its selection while hidden, so it slides
 * back exactly as it left.
 */
@Composable
private fun ShellNav(current: Tab?, visible: Boolean, settings: Settings, shell: ShellData?, onSelect: (Tab) -> Unit, modifier: Modifier) {
    var last by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(Tab.Today) }
    if (current != null && current != last) last = current
    // The live dot marks a tab you are not on: on the tab itself its rows already say it.
    val live = buildSet {
        if (shell?.liveFor(settings.followed) == true) add(Tab.Today.key)
        if ((shell?.liveCount ?: 0) > 0) add(Tab.Matches.key)
    } - last.key
    SectionToolbar(
        sections = TAB_SECTIONS,
        selected = last.ordinal,
        onSelect = { onSelect(Tab.entries[it]) },
        modifier = modifier,
        expanded = visible,
        liveKeys = live,
        tagPrefix = "nav",
    )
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
        val scrim = underScrim()
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val r = corner.value
                    if (r > 0.dp) {
                        clip = true
                        shape = RoundedCornerShape(r)
                    }
                }
                .underScrim(scrim),
        ) {
            CompositionLocalProvider(LocalNavAnimatedScope provides this@composable, LocalStatusBarRequest provides statusBar) { content(e) }
        }
    }

/** The corner a detail page grows as it is popped. */
private val POP_CORNER = 28.dp

private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabSwitch(): Boolean =
    initialState.destination.tab() != null && targetState.destination.tab() != null

/**
 * Navigation motion: short and direct, so a page is never held back. Tab ↔ tab is a quick cross-fade
 * (no delay, no scale). A push slides the new page in from 1/8 of the width on emphasized-decelerate while it
 * fades in; the covered page fades under the scrim. A pop (and a predictive-back scrub) shrinks the leaving page
 * to 90 % as a rounded card and fades it; the page underneath fades back in. At animator scale 0 every switch cuts.
 */
private val EmphasizedDecelerate = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val EmphasizedAccelerate = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

@Suppress("UNUSED_PARAMETER")
private fun AnimatedContentTransitionScope<NavBackStackEntry>.enter(m: MotionScheme, scale: Float): EnterTransition = when {
    scale == 0f -> EnterTransition.None
    tabSwitch() -> fadeIn(tween(150, easing = LinearOutSlowInEasing))
    else -> fadeIn(tween(180, easing = LinearOutSlowInEasing)) +
        androidx.compose.animation.slideInHorizontally(tween(300, easing = EmphasizedDecelerate)) { it / 8 }
}

@Suppress("UNUSED_PARAMETER")
private fun AnimatedContentTransitionScope<NavBackStackEntry>.exit(m: MotionScheme, scale: Float): ExitTransition = when {
    scale == 0f -> ExitTransition.None
    tabSwitch() -> fadeOut(tween(90, easing = FastOutLinearInEasing))
    else -> fadeOut(tween(150, delayMillis = 60, easing = FastOutLinearInEasing))
}

@Suppress("UNUSED_PARAMETER")
private fun AnimatedContentTransitionScope<NavBackStackEntry>.popEnter(m: MotionScheme, scale: Float): EnterTransition = when {
    scale == 0f -> EnterTransition.None
    tabSwitch() -> fadeIn(tween(150, easing = LinearOutSlowInEasing))
    else -> fadeIn(tween(200, easing = LinearOutSlowInEasing))
}

@Suppress("UNUSED_PARAMETER")
private fun AnimatedContentTransitionScope<NavBackStackEntry>.popExit(m: MotionScheme, scale: Float): ExitTransition = when {
    scale == 0f -> ExitTransition.None
    tabSwitch() -> fadeOut(tween(90, easing = FastOutLinearInEasing))
    else -> scaleOut(tween(250, easing = EmphasizedAccelerate), targetScale = 0.9f) +
        fadeOut(tween(160, delayMillis = 90, easing = FastOutLinearInEasing))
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

    override fun openStats(board: String?) = switchTo(Tab.Table, TableRoute(board = board ?: "goals"), plain = false)

    override fun openNews() = openTab(Tab.News)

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
            DeepLink.OpenNews -> openNews()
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
