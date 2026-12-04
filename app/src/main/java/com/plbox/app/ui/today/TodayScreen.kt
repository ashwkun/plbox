package com.plbox.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.app
import com.plbox.app.model.AppClock
import com.plbox.app.model.Clubs
import com.plbox.app.model.NewsItem
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.SkeletonLine
import com.plbox.app.ui.components.StaleBanner
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.nav.AlertsAction
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.LocalShellData
import com.plbox.app.ui.nav.OnReselect
import com.plbox.app.ui.nav.RootScaffold
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.nav.Tab
import com.plbox.app.ui.nav.rememberRootScroll
import com.plbox.app.ui.nav.rootPadding
import com.plbox.app.ui.news.LocalStories
import com.plbox.app.ui.news.rememberNewsOpener
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape
import kotlinx.coroutines.delay

/**
 * The Today tab (content.md §3, design.md 3.1), route `today`. Fixed signature (the shell calls it).
 *
 * [TodayViewModel] polls the round and builds [TodayUi] off the main thread: focus cards per match state, then
 * the sections in the order of the first card's state (§3.3). Until it has data the shell's current matchweek
 * gives the subtitle; the list shows final-size skeletons.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen() {
    val context = LocalContext.current
    val vm = feedViewModel { TodayViewModel(context.app) }
    val state by vm.state.collectAsStateWithLifecycle()
    val shell = LocalShellData.current
    val settings = LocalSettings.current
    val nav = LocalNavigator.current
    val scroll = rememberRootScroll()
    OnReselect(Tab.Today) { scroll.toTop() }

    // A new followed or main club changes the focus matches: reload (bells apply at once through the state).
    val followKey = settings.followed to settings.main
    val lastKey = remember { arrayOf<Any?>(followKey) }
    LaunchedEffect(followKey) {
        if (lastKey[0] != followKey) {
            lastKey[0] = followKey
            vm.refresh()
        }
    }

    val ui = state.ui
    val main = ui?.mainClub ?: settings.main?.let { Clubs.get(it) }
    var comingOpen by rememberSaveable { mutableStateOf(false) }
    // Stories open in the shell's native reader (News' StorySheet); the local sheet is the fallback outside it.
    var story by remember { mutableStateOf<NewsItem?>(null) }
    val stories = LocalStories.current
    val openNews = com.plbox.app.ui.news.rememberNewsOpenerFrom()
    // The entrance plays once, on the first frame with content; later list changes animate per item.
    var entered by rememberSaveable { mutableStateOf(false) }
    // The entrance window, stretched by the animator duration scale like the animations it waits for (A27).
    val motion = com.plbox.app.ui.theme.motionScale()
    LaunchedEffect(ui != null) {
        if (ui != null && !entered) {
            delay((ENTRANCE_WINDOW_MS * motion).toLong())
            entered = true
        }
    }

    RootScaffold(
        scroll = scroll,
        title = "Today",
        subtitle = ui?.subtitle ?: todaySubtitle(shell.value?.matchweek, shell.value?.liveCount ?: 0),
        actions = {
            if (main != null) {
                IconButton(onClick = { nav.openClub(main.id, from = FROM_BAR) }, modifier = Modifier.size(48.dp).testTag("club-row")) {
                    // design.md 1.6 / quality bar 8: bare on the light surface; the light Circle plate only on dark (A24).
                    ClubCrest(
                        main, 28.dp, plate = if (PlTheme.colors.isDark) CrestPlate.Circle else CrestPlate.None, clickable = false,
                        sharedKey = SharedKeys.clubCrest(main.id, FROM_BAR),
                        contentDescription = "Open ${main.shortName}",
                    )
                }
            }
            AlertsAction()
        },
        banner = if (state.stale && ui != null) ({ StaleBanner(state.updatedAt) }) else null,
    ) { padding ->
        com.plbox.app.ui.components.PlPullToRefresh(
            refreshing = state.refreshing,
            onRefresh = { vm.refresh() },
            topInset = padding.calculateTopPadding(),
        ) {
            LazyColumn(Modifier.fillMaxSize().testTag("today-list"), state = scroll.list, contentPadding = rootPadding(padding)) {
                when {
                    ui != null -> todayItems(
                        ui.sections,
                        TodayListCallbacks(
                            comingOpen = comingOpen,
                            onComingToggle = { comingOpen = !comingOpen },
                            onStory = { item, from -> if (stories != null) openNews(item, from) else story = item },
                            entrance = !entered,
                        ),
                    )
                    state.failed -> item(key = "error") {
                        if (shell.value == null) {
                            EmptyState(
                                R.drawable.ic_cloud_off, "Can't reach the Premier League",
                                Modifier.padding(top = 96.dp), actionLabel = "Retry", onAction = { vm.refresh() },
                            )
                        } else {
                            ErrorCard(state.error ?: "Couldn't load Today", { vm.refresh() }, Modifier.padding(Space.screen))
                        }
                    }
                    // The skeleton fades out under the incoming cards (A27) instead of vanishing in one frame.
                    else -> item(key = "skeleton") {
                        TodaySkeleton(
                            Modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = PlTheme.motion.defaultEffectsSpec()),
                        )
                    }
                }
            }
        }
    }
    story?.let { TodayStorySheet(it) { story = null } }
}

/** Shared-element origins on Today (see SharedKeys): the top-bar crest and the matchweek list. */
internal const val FROM_BAR = "today-bar"
private const val ENTRANCE_WINDOW_MS = 900L
internal const val FROM_WEEK = "today-week"

/** content.md 3.1 default, used until the view-model's own subtitle arrives. */
internal fun todaySubtitle(matchweek: Int?, live: Int): String =
    listOfNotNull(
        Format.longDate(AppClock.today(Format.zone())),
        if (live > 0) "$live live" else matchweek?.let(Format::matchweek),
    ).joinToString(" · ")

/** First load (design.md 3.1 States): the hero skeleton (ink strip and two tinted panels), then section rows. */
@Composable
private fun TodaySkeleton(modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val main = LocalSettings.current.main?.let { Clubs.get(it) }
    val tint = main?.let { Color(it.palette.field).copy(alpha = 0.18f) } ?: colors.well
    Column(modifier.fillMaxWidth().padding(horizontal = Space.screen).padding(top = Space.s)) {
        Skeleton(Modifier.fillMaxWidth().height(72.dp), RoundedCornerShape(32.dp, 32.dp, 8.dp, 8.dp))
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(RoundedCornerShape(8.dp, 8.dp, 8.dp, 32.dp), RoundedCornerShape(8.dp, 8.dp, 32.dp, 8.dp)).forEach { shape ->
                Box(Modifier.weight(1f).height(288.dp)) {
                    Skeleton(Modifier.fillMaxSize(), shape)
                    Box(Modifier.padding(16.dp).size(56.dp).background(tint, PlTheme.shapes.club))
                }
            }
        }
        Spacer(Modifier.height(Space.sectionAbove))
        SkeletonLine(140.dp, height = 22.dp)
        Spacer(Modifier.height(Space.sectionBelow))
        repeat(4) { i ->
            Skeleton(Modifier.fillMaxWidth().height(64.dp), groupShape(i, 4))
            Spacer(Modifier.height(Space.groupGap))
        }
        Spacer(Modifier.height(Space.sectionAbove))
        SkeletonLine(120.dp, height = 22.dp)
        Spacer(Modifier.height(Space.sectionBelow))
        Skeleton(Modifier.fillMaxWidth().height(236.dp), RoundedCornerShape(Radii.card))
    }
}
