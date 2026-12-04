package com.plbox.app.ui.club

import com.plbox.app.ui.components.rememberEntranceWindow
import com.plbox.app.ui.components.LocalEntranceWindow
import androidx.compose.runtime.remember
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.animateContentSize
import com.plbox.app.ui.components.PageRefreshBox
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.app
import com.plbox.app.data.ClubState
import com.plbox.app.model.Club
import com.plbox.app.model.Clubs
import com.plbox.app.model.MatchState
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.CutoutSize
import com.plbox.app.ui.components.FormPills
import com.plbox.app.ui.components.LiveDot
import com.plbox.app.ui.components.LocalPanelFill
import com.plbox.app.ui.components.LowerThirdPlate
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.components.PlayerCutout
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.nav.ClubCompactBar
import com.plbox.app.ui.nav.DetailScaffold
import com.plbox.app.ui.nav.ImmersiveHeader
import com.plbox.app.ui.nav.LocalAppActions
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.Sections
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.rememberReducedMotion

/**
 * Club page (design.md 3.6), route `club/{teamId}?section=`.
 *
 * Fixed signature (the shell calls it): [teamId] is the PL team id; [section] is `overview`, `matches`, `squad`,
 * `news` or null (overview). [from] is the shared-element origin (null for deep links): the header crest's key is
 * `SharedKeys.clubCrest(teamId, from)`. The header renders instantly from `Clubs.get(teamId)` and fills in.
 */
@Composable
fun ClubScreen(teamId: String, section: String?, from: String? = null) {
    val app = LocalContext.current.app
    val vm = feedViewModel(key = "club-page:$teamId") { ClubPageViewModel(app, teamId) }
    val core by vm.core.state.collectAsStateWithLifecycle()
    val extras by vm.extras.state.collectAsStateWithLifecycle()
    val club = core.value?.club ?: Clubs.get(teamId)
    val fill = Color(club.palette.field)
    // In-page links ("More" news, Fixtures) move the pager through the route the scaffold already follows.
    var route by rememberSaveable { mutableStateOf(section) }
    LaunchedEffect(section) { if (section != null) route = section }
    // Pull to refresh: every feed of the page, forced (B16).
    PageRefreshBox(refreshing = core.refreshing || extras.refreshing, onRefresh = vm::refresh) {
    DetailScaffold(
        sections = Sections.club,
        section = route,
        onSectionChange = { route = it },
        header = { ClubHeader(club, core.value, extras.value, from) },
        compactBarFill = fill,
        compactBar = { ClubCompactBar(club, fill) },
        headerLuminanceLight = ClubColors.lightStatusIcons(fill),
    ) { s, padding ->
        CompositionLocalProvider(LocalEntranceWindow provides rememberEntranceWindow()) {
            when (s.key) {
                Sections.matches.key -> ClubMatchesSection(vm, padding)
                Sections.squad.key -> ClubSquadSection(vm, padding)
                Sections.news.key -> ClubNewsSection(vm, padding)
                else -> ClubOverviewSection(vm, padding) { route = it }
            }
        }
    }
    }
}

/**
 * Header (3.6 + content.md 5.3): field, stripes and crest watermark; Follow and the status chip on the top row;
 * crest plate 88, full name, ground and manager; "11th · 18 pts · GD −1" and form 5; the top scorer's cut-out on an
 * Arch halo with "Top scorer · Son 7" (hidden while no club player has scored).
 */
@Composable
private fun ClubHeader(club: Club, core: ClubCore?, extras: ClubExtras?, from: String?) {
    val ground = core?.matches?.firstOrNull { it.isHome(club.id) }?.venue
    val scorer = extras?.leaders?.firstOrNull { it.label == "Top scorer" }?.leader
    val fill = Color(club.palette.field)
    val on = ClubColors.onPanel(club.palette, fill)
    ImmersiveHeader(
        // The crest watermark steps aside while the top scorer's cut-out stands there.
        background = { ClubPanel(club.palette, Modifier.matchParentSize(), watermark = club.takeIf { scorer == null }, stroke = false) {} },
    ) {
        CompositionLocalProvider(LocalPanelFill provides fill, LocalContentColor provides on) {
            // Lines that land after the first frame fade in, and the header grows to them once (defaultSpatial).
            Box(Modifier.fillMaxWidth().heightIn(min = 272.dp).animateContentSize(PlTheme.motion.defaultSpatialSpec())) {
                Row(
                    Modifier.fillMaxWidth().height(56.dp).padding(start = 64.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    if (core != null) StatusPill(core, on)
                    FollowToggle(club)
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = scorer != null,
                    modifier = Modifier.align(Alignment.BottomEnd),
                    enter = fadeIn(PlTheme.motion.defaultEffectsSpec()) + scaleIn(PlTheme.motion.defaultSpatialSpec(), initialScale = 0.92f),
                    exit = fadeOut(PlTheme.motion.fastEffectsSpec()),
                ) {
                    if (scorer != null) {
                        Box(Modifier.width(240.dp).height(150.dp)) {
                            PlayerCutout(
                                scorer.player.id, CutoutSize.XL, name = scorer.player.name, shirt = scorer.player.shirt,
                                sharedFrom = "club-header", clubId = club.id,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp),
                            )
                            // 16 dp clear of the edge, at most 200 dp wide, so it never crowds the stats row.
                            LowerThirdPlate(
                                "Top scorer · ${scorer.player.name.surname}",
                                ring = Color(club.palette.ring),
                                value = scorer.value.toInt().toString(),
                                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 14.dp).widthIn(max = 200.dp),
                            )
                        }
                    }
                }
                // A fixed width from the first frame: the top scorer landing later never reflows the name.
                Column(Modifier.padding(start = 20.dp, top = 64.dp, bottom = 20.dp).width(INFO_W)) {
                    ClubCrest(club, 68.dp, plate = CrestPlate.Club, reservePlate = true, clickable = false, sharedKey = SharedKeys.clubCrest(club.id, from))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        club.name,
                        style = PlTheme.typography.headlineMedium,
                        color = on,
                        maxLines = 2,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(22.sp, 28.sp, 1.sp),
                    )
                    LateLine(Format.ground(ground)) { Text(it, style = PlTheme.typography.bodyMedium, color = on.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    LateLine(core?.manager) { m ->
                        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PlayerAvatar(m.id, 24.dp, club.palette, name = m.name, clickable = false, contentDescription = null)
                            Text("Manager · ${Format.full(m.name)}", style = PlTheme.typography.bodyMedium, color = on.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    val stats = core?.view?.let { v -> v.row?.let { r -> r to v.form.mapNotNull { it.resultFor(club.id) } } }
                    LateLine(stats) { (row, results) ->
                        Column {
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Number(row.position.toString(), Format.ordinal(row.position).dropWhile(Char::isDigit), on, "${Format.ordinal(row.position)} in the table")
                                Number(row.overall.points.toString(), "pts", on, "${row.overall.points} points")
                                Number(Format.signed(row.overall.goalDifference), "GD", on, "goal difference ${Format.signed(row.overall.goalDifference)}")
                            }
                            if (results.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                FormPills(results, size = 18.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

private val INFO_W = 236.dp

/** A header line that may arrive after the first frame: it fades in (defaultEffects) and grows in (defaultSpatial). */
@Composable
private fun <T : Any> LateLine(value: T?, content: @Composable (T) -> Unit) {
    // The last value is kept through the exit, so the line never empties while it fades.
    var last by remember { mutableStateOf(value) }
    if (value != null) last = value
    androidx.compose.animation.AnimatedVisibility(
        visible = value != null,
        enter = fadeIn(PlTheme.motion.defaultEffectsSpec()) + expandVertically(PlTheme.motion.defaultSpatialSpec()),
        exit = fadeOut(PlTheme.motion.fastEffectsSpec()) + shrinkVertically(PlTheme.motion.defaultSpatialSpec()),
    ) {
        last?.let { content(it) }
    }
}

@Composable
private fun Number(value: String, suffix: String, on: Color, description: String) {
    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description }) {
        Text(value, style = PlType.scoreL, color = on)
        Text(suffix, style = PlTheme.typography.labelMedium, color = on, modifier = Modifier.padding(start = 2.dp, bottom = 5.dp))
    }
}

/**
 * The status chip (5.3 header): "Live 1–0 67'", "HT 1–0", "FT 2–1 · W", "Next · Sun 16:30", "Postponed",
 * "Abandoned 67'". Scores read home–away (Principle 11). Tap opens the match.
 */
@Composable
private fun StatusPill(core: ClubCore, on: Color) {
    val nav = LocalNavigator.current
    val m = core.focus.state.let { s -> if (s == ClubState.SeasonOver) null else core.focus.match } ?: return
    val clubId = core.club.id
    val text = when {
        m.abandoned -> "Abandoned ${m.stoppedAt ?: ""}".trim()
        m.state == MatchState.Postponed -> "Postponed"
        m.state == MatchState.HalfTime -> "HT ${ClubCopy.score(m)}"
        m.isLive -> "Live ${ClubCopy.score(m)} ${m.clockLabel ?: ""}".trim()
        m.isFinished -> "FT ${ClubCopy.score(m)}" + (m.resultFor(clubId)?.let { " · ${it.letter}" } ?: "")
        else -> "Next · ${day(m)} ${if (m.tbc) "TBC" else Format.time(m.kickoff)}"
    }
    val live = m.isLive
    val bg = if (live) PlTheme.colors.live else Color.Black.copy(alpha = 0.22f)
    val fade = PlTheme.motion.fastEffectsSpec<Float>()
    AnimatedContent(
        text,
        transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
        label = "status",
    ) { t ->
        Row(
            Modifier
                .minimumInteractiveComponentSize()
                .height(32.dp)
                .clip(RoundedCornerShape(50))
                .background(bg)
                .clickable(onClickLabel = "Open the match") { nav.openMatch(m.id, from = FROM_FOCUS) }
                .padding(horizontal = 12.dp)
                .testTag("match-row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (live) LiveDot(size = 6.dp, color = Color.White)
            Text(t, style = PlTheme.typography.labelLarge, color = if (live) Color.White else on, maxLines = 1)
        }
    }
}

/** "Sun" within a week, else "Sun 13 Dec". */
private fun day(m: com.plbox.app.model.Match): String {
    val d = java.time.temporal.ChronoUnit.DAYS.between(Format.today(), Format.date(m.kickoff))
    return when {
        d == 0L -> "Today"
        d == 1L -> "Tomorrow"
        d in 2..6 -> m.kickoff.atZone(Format.zone()).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.UK)
        else -> Format.shortDate(m.kickoff)
    }
}

/**
 * The header's Follow toggle (3.6): white 20 % + bell + "Follow", or volt + check + "Following"; the icon container
 * morphs Circle → Cookie4Sided when on, with a toggle haptic. 40 dp tall inside a 48 dp touch target.
 */
@Composable
private fun FollowToggle(club: Club) {
    val colors = PlTheme.colors
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    val haptics = LocalHapticFeedback.current
    val reduced = rememberReducedMotion()
    val on = club.id in settings.followed
    val bg by animateColorAsState(if (on) colors.volt else Color.White.copy(alpha = 0.2f), PlTheme.motion.fastEffectsSpec(), label = "follow")
    val morph by animateFloatAsState(if (on) 1f else 0f, if (reduced) androidx.compose.animation.core.snap() else PlTheme.motion.fastSpatialSpec(), label = "follow-morph")
    val fg = if (on) colors.onVolt else Color.White
    Row(
        Modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .semantics { role = Role.Switch; stateDescription = if (on) "Following" else "Not following" }
            .testTag("follow")
            .clickable {
                haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                actions.toggleFollow(club.id)
            }
            .padding(start = 6.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(28.dp)
                .graphicsLayer {
                    shape = com.plbox.app.ui.theme.MorphShape(followMorph, morph)
                    clip = true
                }
                .background(if (on) colors.onVolt.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            PlIcon(if (on) R.drawable.ic_check else R.drawable.ic_notifications, null, size = 18.dp, tint = fg)
        }
        Text(if (on) "Following" else "Follow", style = PlTheme.typography.labelLarge, color = fg)
    }
}

private val followMorph = androidx.graphics.shapes.Morph(
    com.plbox.app.ui.theme.PlShapes.offPolygon,
    com.plbox.app.ui.theme.PlShapes.onPolygon,
)
