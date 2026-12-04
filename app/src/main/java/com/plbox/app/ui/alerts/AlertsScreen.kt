package com.plbox.app.ui.alerts

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.app
import com.plbox.app.data.Alert
import com.plbox.app.data.ThemePref
import com.plbox.app.live.AlertCopy
import com.plbox.app.live.LivePhase
import com.plbox.app.live.LiveUpdates
import com.plbox.app.live.MatchNotifier
import com.plbox.app.live.ScheduleWorker
import com.plbox.app.live.TestAlert
import com.plbox.app.model.AppClock
import com.plbox.app.model.Clubs
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.BugText
import com.plbox.app.ui.components.CardColour
import com.plbox.app.ui.components.CardGlyph
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.ScoreLineRow
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.nav.LocalAppActions
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape
import com.plbox.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration

/**
 * Alerts and settings (design.md 3.10), route `alerts`, pushed from every root top bar. Fixed signature: the shell
 * calls it with no arguments.
 *
 * Order: permission card (notifications off) → Live Updates card (promotion off) → Your clubs (ClubTile grid; the
 * main club wears "Main") → What to send (the content.md 6.1 rows, one independent switch each, grouped by the
 * channel they post on) → Live score (the Live Update switch and its NotificationPreview for the main club's real
 * match) → Belled matches → Appearance → Test alert → footer.
 *
 * Motion: a first-load entrance (sections fade and rise in turn, once per visit); tiles morph and pop; switches,
 * the theme ButtonGroup and buttons use their expressive shape and press feedback; the preview's values roll and
 * its bar fills; belled rows animate out when un-belled; the top bar collapses with the scroll. With the animator
 * duration scale at 0 everything is static.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AlertsScreen() {
    val context = LocalContext.current
    val app = context.app
    val prefs = app.prefs
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val colors = PlTheme.colors
    val reduced = rememberReducedMotion()
    val main = settings.main
    val vm = feedViewModel(key = "alerts:${main.orEmpty()}") { AlertsViewModel(app, main, settings.belled) }
    val load by vm.data.state.collectAsStateWithLifecycle()
    val clubs = remember { Clubs.current.sortedBy { it.shortName } }

    var notificationsOn by remember { mutableStateOf(notificationsAllowed(context)) }
    var promotedOn by remember { mutableStateOf(promotedAllowed(context)) }
    LifecycleResumeEffect(Unit) {
        notificationsOn = notificationsAllowed(context)
        promotedOn = promotedAllowed(context)
        onPauseOrDispose { }
    }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsOn = granted
        if (granted) runCatching { ScheduleWorker.runNow(context) } else context.startActivity(appNotificationSettings(context))
    }

    // First-load entrance: on for the first moments of a visit only, so rows scrolled into view later never replay.
    var entering by rememberSaveable { mutableStateOf(!reduced) }
    LaunchedEffect(Unit) {
        delay(ENTRANCE_WINDOW_MS)
        entering = false
    }

    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + Space.listEnd
    val now = AppClock.now()
    val data = load.value
    val belled = remember(data, settings.belled, settings.followed) {
        data?.belled.orEmpty().filter { m ->
            m.id in settings.belled && !settings.followsEither(m) &&
                !(m.state == MatchState.FullTime && m.kickoff.isBefore(now.minus(Duration.ofHours(14))))
        }
    }
    val preview = remember(data, main) {
        data?.preview?.let { m -> LiveUpdates.preview(m, data.previewEvents, now, Format.zone(), main, data.previewPeriods) }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
        containerColor = colors.surface,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text("Alerts") },
                subtitle = { Text("Matches you follow buzz your phone", style = PlTheme.typography.labelLarge) },
                navigationIcon = {
                    IconButton(onClick = nav::back, modifier = Modifier.testTag("back")) { PlIcon(PlIcons.back, "Back") }
                },
                scrollBehavior = behavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.surface,
                    scrolledContainerColor = colors.navBar,
                    titleContentColor = colors.onSurface,
                    subtitleContentColor = colors.onSurfaceVariant,
                    navigationIconContentColor = colors.onSurface,
                ),
            )
        },
    ) { padding ->
        var section = 0
        LazyColumn(
            Modifier.fillMaxSize().testTag("alerts-list"),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = bottom),
        ) {
            if (!notificationsOn) {
                val i = section++
                item(key = "permission") {
                    PermissionCard(
                        onTurnOn = {
                            if (Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else context.startActivity(appNotificationSettings(context))
                        },
                        modifier = Modifier.animateItem().entrance(i, entering).padding(top = Space.s),
                    )
                }
            }
            if (notificationsOn && settings.liveUpdates && MatchNotifier.promotionSupported && !promotedOn) {
                val i = section++
                item(key = "promotion") {
                    PromotionCard(
                        onOpen = { context.startActivity(promotionSettings(context)) },
                        modifier = Modifier.animateItem().entrance(i, entering).padding(top = Space.s),
                    )
                }
            }

            val firstHeader = section == 0
            val clubsAt = section++
            item(key = "clubs-header") {
                SectionHeader(
                    "Your clubs",
                    Modifier.entrance(clubsAt, entering),
                    subtitle = "Every match they play gets alerts. Long-press a club to make it your main club.",
                    top = if (firstHeader) Space.s else Space.sectionAbove,
                )
            }
            clubs.chunked(4).forEachIndexed { r, row ->
                val i = section++
                item(key = "clubs-$r") {
                    Row(
                        Modifier
                            .entrance(i, entering)
                            .padding(horizontal = Space.screen)
                            .padding(top = if (r > 0) 8.dp else 0.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { club ->
                            ClubTile(
                                club,
                                selected = club.id in settings.followed,
                                main = club.id == main,
                                onToggle = { actions.toggleFollow(club.id) },
                                onMakeMain = { actions.setMainClub(club.id) },
                                onOpen = { nav.openClub(club.id, from = ALERTS_FROM) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            val sendAt = section++
            item(key = "send-header") {
                SectionHeader(
                    "What to send",
                    Modifier.entrance(sendAt, entering),
                    subtitle = "For your clubs' matches. A belled match gets goals, red cards, fixture changes and the result.",
                )
            }
            CHANNELS.forEachIndexed { g, (label, rows) ->
                val i = section++
                item(key = "channel-$g") {
                    Column(Modifier.entrance(i, entering).padding(horizontal = Space.screen)) {
                        ChannelLabel(label, first = g == 0)
                        rows.forEachIndexed { k, a ->
                            if (k > 0) Spacer(Modifier.height(2.dp))
                            SwitchRow(
                                title = a.title,
                                caption = a.subtitle,
                                checked = settings.alert(a),
                                onChange = { on ->
                                    scope.launch {
                                        prefs.setAlert(a, on)
                                        runCatching { ScheduleWorker.runNow(context) }
                                    }
                                },
                                shape = groupShape(k, rows.size),
                                icon = { AlertIcon(a) },
                                enabled = true,
                                tag = "alert-${a.name.lowercase()}",
                            )
                        }
                    }
                }
            }

            val liveAt = section++
            item(key = "live-header") { SectionHeader("Live score", Modifier.entrance(liveAt, entering)) }
            val liveRowAt = section++
            item(key = "live") {
                Column(Modifier.entrance(liveRowAt, entering).padding(horizontal = Space.screen)) {
                    SwitchRow(
                        title = "Live Update",
                        caption = if (MatchNotifier.promotionSupported) "Pin the score to your status bar and lock screen while your match is on"
                        else "Keep the score in a pinned notification while your match is on",
                        checked = settings.liveUpdates,
                        onChange = { on -> scope.launch { prefs.setLiveUpdates(on) } },
                        shape = if (settings.liveUpdates) groupShape(0, 2) else groupShape(0, 1),
                        icon = { PlIcon(R.drawable.ic_bolt, null, size = 20.dp, tint = colors.onSurfaceVariant) },
                        enabled = true,
                        tag = "alert-live",
                    )
                    AnimatedVisibility(
                        visible = settings.liveUpdates,
                        enter = if (reduced) EnterTransition.None else expandVertically(PlTheme.motion.defaultSpatialSpec()) + fadeIn(PlTheme.motion.defaultEffectsSpec()),
                        exit = if (reduced) ExitTransition.None else shrinkVertically(PlTheme.motion.defaultSpatialSpec()) + fadeOut(PlTheme.motion.fastEffectsSpec()),
                    ) {
                        PreviewPanel(
                            load = load,
                            preview = preview,
                            hasMain = main != null,
                            onRetry = vm::refresh,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }

            if (belled.isNotEmpty()) {
                item(key = "belled-header") {
                    SectionHeader(
                        "Belled matches",
                        Modifier.animateItem(),
                        subtitle = "Goals, red cards, fixture changes, the result and the live score",
                    )
                }
                itemsIndexed(belled, key = { _, m -> "belled-${m.id}" }) { k, m ->
                    BelledRow(
                        m,
                        shape = groupShape(k, belled.size),
                        onRemove = { actions.setMatchAlerts(m, false) },
                        modifier = Modifier
                            .animateItem()
                            .padding(horizontal = Space.screen)
                            .padding(top = if (k > 0) 2.dp else 0.dp),
                    )
                }
            }

            val appearanceAt = section++
            item(key = "appearance-header") { SectionHeader("Appearance", Modifier.animateItem().entrance(appearanceAt, entering)) }
            item(key = "appearance") {
                ThemeChooser(
                    settings.theme,
                    onPick = actions::setTheme,
                    modifier = Modifier.animateItem().entrance(appearanceAt, entering).padding(horizontal = Space.screen),
                )
            }

            val testAt = section++
            item(key = "test-header") {
                SectionHeader(
                    "Test alert",
                    Modifier.animateItem().entrance(testAt, entering),
                    subtitle = when {
                        main == null -> "Follow a club first: the test replays its latest goal"
                        !notificationsOn -> "Turn on notifications to send one"
                        else -> "Replays ${possessive(AlertCopy.name(Clubs.get(main)))} latest goal as a notification, marked Test"
                    },
                )
            }
            item(key = "test") {
                TestButton(
                    enabled = notificationsOn && main != null,
                    onSend = { TestAlert.send(context, settings) },
                    modifier = Modifier.animateItem().entrance(testAt, entering).padding(horizontal = Space.screen),
                )
            }
            item(key = "footer") {
                Text(
                    "Data: Premier League. Live scores can lag the broadcast by up to a minute." +
                        (load.updatedAt?.let { " Updated ${Format.time(it)}." } ?: ""),
                    style = PlTheme.typography.bodySmall,
                    color = colors.caption,
                    modifier = Modifier.animateItem().fillMaxWidth().padding(start = Space.screen, end = Space.screen, top = Space.xxl),
                )
            }
        }
    }
}

/** content.md 6.1: each switch under the channel its events post on. Live score has its own section. */
private val CHANNELS: List<Pair<String, List<Alert>>> = listOf(
    "Goals and red cards" to listOf(Alert.Goals, Alert.Cards, Alert.Penalties),
    "Match status" to listOf(Alert.Kickoff, Alert.Results),
    "Line-ups and fixtures" to listOf(Alert.Lineups, Alert.Fixtures),
    "Team news and highlights" to listOf(Alert.TeamNews, Alert.Highlights, Alert.Awards),
)

private const val ENTRANCE_WINDOW_MS = 900L
private const val ENTRANCE_STEP_MS = 40L
private const val ENTRANCE_MAX_STEPS = 8
private const val ENTRANCE_MS = 320

/**
 * First-load entrance: fade in and rise 16 dp, [index] steps of 40 ms after the first (capped at 8 steps), while
 * [play] (the screen's first moments, never with reduced motion). Drawn in the layer phase.
 */
private fun Modifier.entrance(index: Int, play: Boolean): Modifier = if (!play) this else composed {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(ENTRANCE_STEP_MS * index.coerceAtMost(ENTRANCE_MAX_STEPS))
        a.animateTo(1f, androidx.compose.animation.core.tween(ENTRANCE_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * 16.dp.toPx()
    }
}

@Composable
private fun ChannelLabel(label: String, first: Boolean) {
    Text(
        label,
        style = PlTheme.typography.labelLarge,
        color = PlTheme.colors.onSurfaceVariant,
        modifier = Modifier
            .semantics { heading() }
            .padding(start = 4.dp, top = if (first) 0.dp else Space.l, bottom = Space.s),
    )
}

@Composable
private fun AlertIcon(a: Alert) {
    val res = when (a) {
        Alert.Cards -> null
        Alert.Goals -> R.drawable.ic_sports_soccer
        Alert.Penalties -> R.drawable.ic_penalty
        Alert.Kickoff -> PlIcons.referee
        Alert.Results -> PlIcons.schedule
        Alert.Lineups -> R.drawable.ic_groups
        Alert.Fixtures -> PlIcons.today
        Alert.TeamNews -> R.drawable.ic_newspaper
        Alert.Highlights -> PlIcons.play
        Alert.Awards -> PlIcons.trophy
    }
    if (res == null) CardGlyph(CardColour.Red, height = 16.dp)
    else PlIcon(res, null, size = 20.dp, tint = PlTheme.colors.onSurfaceVariant)
}

/** Ink, radius 28, padding 20: "Notifications are off" with the volt "Turn on notifications" button. */
@Composable
private fun PermissionCard(onTurnOn: () -> Unit, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Column(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.card))
            .background(colors.ink)
            .padding(Space.heroPadding)
            .testTag("permission-card"),
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Text("Notifications are off", style = PlTheme.typography.titleLarge, color = colors.onInk)
        Text(
            "Turn them on to get goals, red cards and results for your clubs.",
            style = PlTheme.typography.bodyMedium,
            color = colors.onInkVariant,
        )
        Button(
            onClick = onTurnOn,
            colors = ButtonDefaults.buttonColors(containerColor = colors.volt, contentColor = colors.onVolt),
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text("Turn on notifications", style = PlTheme.typography.labelLarge) }
    }
}

/** The tonal "Allow Live Updates" card: Android has promoted notifications off for plbox. */
@Composable
private fun PromotionCard(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Column(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.card))
            .background(colors.primaryContainer)
            .padding(start = Space.heroPadding, end = Space.s, top = Space.heroPadding, bottom = Space.s),
    ) {
        Text("Allow Live Updates", style = PlTheme.typography.titleMedium, color = colors.onPrimaryContainer)
        Spacer(Modifier.height(Space.xs))
        Text(
            "Android needs your OK to pin the live score to your status bar and lock screen.",
            style = PlTheme.typography.bodyMedium,
            color = colors.onPrimaryContainer,
            modifier = Modifier.padding(end = Space.m),
        )
        TextButton(onClick = onOpen, modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp), shapes = ButtonDefaults.shapes()) {
            Text("Open settings", style = PlTheme.typography.labelLarge, color = colors.onPrimaryContainer)
        }
    }
}

/**
 * The preview under the Live Update switch, in the switch's group: the NotificationPreview for the main club's
 * live match or NEXT, with when it will appear; a final-size skeleton while loading; the error with Retry; a line
 * when there is no main club or no fixture.
 */
@Composable
private fun PreviewPanel(
    load: com.plbox.app.ui.Load<AlertsData>,
    preview: com.plbox.app.live.LiveUpdateModel?,
    hasMain: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PlTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .clip(groupShape(1, 2))
            .background(colors.card)
            .padding(Space.s),
    ) {
        when {
            !hasMain -> Note("Follow a club to see how its Live Update will look.")
            preview != null -> {
                NotificationPreview(preview, Modifier.testTag("notification-preview"))
                Note(appearsAt(preview, load.value?.preview))
            }
            load.loading -> {
                Skeleton(Modifier.fillMaxWidth().height(PREVIEW_HEIGHT), RoundedCornerShape(Radii.thumbnail))
                Note(" ")
            }
            load.error != null -> ErrorCard("Couldn't load your next match", onRetry)
            else -> Note("No fixture to preview: the next one isn't scheduled yet.")
        }
    }
}

private val PREVIEW_HEIGHT = 168.dp

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = PlTheme.typography.bodySmall,
        color = PlTheme.colors.onSurfaceVariant,
        modifier = Modifier.padding(start = Space.s, end = Space.s, top = Space.s, bottom = Space.xs),
    )
}

/** "On your status bar now", or "Appears Sun 6 Dec at 16:15, 15 min before kick-off". */
private fun appearsAt(model: com.plbox.app.live.LiveUpdateModel, m: Match?): String {
    if (m == null) return ""
    if (model.phase != LivePhase.Pre || m.isLive) return "On your status bar now"
    if (m.tbc) return "Appears 15 min before kick-off, once the time is confirmed"
    val at = m.kickoff.minus(Duration.ofMinutes(15))
    if (!at.isAfter(AppClock.now())) return "On your status bar now"
    val day = Format.relativeDay(Format.date(at))
    return "Appears ${if (day == "Today" || day == "Tomorrow") day.lowercase() else day} at ${Format.time(at)}, 15 min before kick-off"
}

/** A belled match: its ScoreLineRow with a trailing `notifications_off` button that removes the bell. */
@Composable
private fun BelledRow(m: Match, shape: androidx.compose.ui.graphics.Shape, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Row(
        modifier.fillMaxWidth().clip(shape).background(colors.card),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ScoreLineRow(
            m, Modifier.weight(1f), shape = RectangleShape, container = colors.card, sharedFrom = ALERTS_FROM,
            // A belled match can be days away: name the day under the kick-off time.
            subLine = if (m.state == MatchState.Scheduled) Format.relativeDay(Format.date(m.kickoff)) else BugText.subLine(m),
        )
        IconButton(onClick = onRemove, modifier = Modifier.padding(end = Space.xs).testTag("unbell-${m.id}")) {
            PlIcon(PlIcons.notificationsOff, "Stop alerts for ${AlertCopy.fixture(m)}", size = 20.dp, tint = colors.onSurfaceVariant)
        }
    }
}

/** Appearance: the connected ButtonGroup "System" | "Light" | "Dark" (ToggleButtons morph their corners). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ThemeChooser(current: ThemePref, onPick: (ThemePref) -> Unit, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val options = ThemePref.entries
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, t ->
            ToggleButton(
                checked = t == current,
                onCheckedChange = { if (it) onPick(t) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("theme-${t.key}"),
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    containerColor = colors.card,
                    contentColor = colors.onSurface,
                    checkedContainerColor = colors.primary,
                    checkedContentColor = colors.onPrimary,
                ),
            ) {
                AnimatedVisibility(t == current) {
                    Row {
                        PlIcon(R.drawable.ic_check, null, size = 18.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                }
                Text(t.label, style = PlTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * "Send a test goal": an OutlinedButton, enabled only with notifications on and a main club. While it works the
 * label reads "Sending…"; then the result line rolls in under it (what was sent, or why nothing was).
 */
@Composable
private fun TestButton(enabled: Boolean, onSend: suspend () -> TestAlert.Outcome, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    var sending by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<TestAlert.Outcome?>(null) }
    val fadeInSpec = PlTheme.motion.defaultEffectsSpec<Float>()
    val fadeOutSpec = PlTheme.motion.fastEffectsSpec<Float>()
    Column(modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = {
                sending = true
                scope.launch {
                    outcome = onSend()
                    sending = false
                }
            },
            enabled = enabled && !sending,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth().height(56.dp).testTag("test-goal"),
        ) {
            PlIcon(PlIcons.notificationsActive, null, size = 20.dp)
            Spacer(Modifier.width(10.dp))
            Text(if (sending) "Sending…" else "Send a test goal", style = PlTheme.typography.labelLarge)
        }
        AnimatedContent(
            targetState = outcome,
            transitionSpec = {
                if (reduced) ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)
                else fadeIn(fadeInSpec) togetherWith fadeOut(fadeOutSpec) using SizeTransform(clip = false)
            },
            label = "testOutcome",
        ) { o ->
            val text = when (o) {
                null -> null
                is TestAlert.Outcome.Sent -> "Sent: ${o.spec.title} · ${o.spec.text}"
                TestAlert.Outcome.NoGoal -> "No goal to replay: your main club hasn't scored in its last six matches."
                TestAlert.Outcome.Failed -> "Couldn't reach the Premier League. Try again in a moment."
            }
            if (text != null) {
                Text(
                    text,
                    style = PlTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(top = Space.s, start = Space.xs, end = Space.xs).testTag("test-result"),
                )
            } else {
                Box(Modifier.size(0.dp))
            }
        }
    }
}

private fun notificationsAllowed(context: Context): Boolean {
    val runtime = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    return runtime && context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
}

private fun promotedAllowed(context: Context): Boolean =
    Build.VERSION.SDK_INT < 36 || context.getSystemService(NotificationManager::class.java).canPostPromotedNotifications()

private fun appNotificationSettings(context: Context) = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
    .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

private fun promotionSettings(context: Context): Intent =
    if (Build.VERSION.SDK_INT >= 36) {
        Intent(AndroidSettings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
            .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } else {
        appNotificationSettings(context)
    }

/** "Spurs'", "Arsenal's". */
private fun possessive(name: String) = if (name.endsWith("s")) "$name'" else "$name's"
