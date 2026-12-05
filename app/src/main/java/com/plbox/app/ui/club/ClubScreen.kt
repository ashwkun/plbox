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
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.offset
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
import com.plbox.app.ui.components.HeaderBottomEdge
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
    val fill = com.plbox.app.ui.components.liftedFill(club.palette, Color(club.palette.field))
    // In-page links ("More" news, Fixtures) move the pager through the route the scaffold already follows.
    var route by rememberSaveable { mutableStateOf(section) }
    // B9: GD rides the header's numbers row when it fits there, else it moves to Season numbers.
    var gdInHeader by remember { mutableStateOf(true) }
    LaunchedEffect(section) { if (section != null) route = section }
    // Pull to refresh: every feed of the page, forced (B16).
    PageRefreshBox(refreshing = core.refreshing || extras.refreshing, onRefresh = vm::refresh) {
    DetailScaffold(
        sections = Sections.club,
        section = route,
        onSectionChange = { route = it },
        header = { ClubHeader(club, core.value, extras.value, from, onGdShown = { gdInHeader = it }) },
        compactBarFill = fill,
        compactBar = { ClubCompactBar(club, fill) },
        headerLuminanceLight = ClubColors.lightStatusIcons(fill),
    ) { s, padding ->
        CompositionLocalProvider(LocalEntranceWindow provides rememberEntranceWindow()) {
            when (s.key) {
                Sections.matches.key -> ClubMatchesSection(vm, padding)
                Sections.squad.key -> ClubSquadSection(vm, padding)
                Sections.news.key -> ClubNewsSection(vm, padding)
                else -> ClubOverviewSection(vm, padding, gdInHeader = gdInHeader) { route = it }
            }
        }
    }
    }
}

/**
 * Header (3.6 + content.md 5.3), at most 300 dp under the status bar: field, stripes and the crest watermark (TopEnd,
 * 200 dp, −8°, bleeding off the top and the right; it fades as the header collapses); Follow and the status chip on
 * the top row; crest plate, the full name (one line when it fits at 22 sp), the manager; the numbers row "11th ·
 * 18 pts · [GD] · form 5" (GD only when it fits, else it moves to Season numbers); the ground on the bottom line. The
 * top scorer's cut-out stands bottom-right on an Arch halo with "Top scorer · Son 7" over its shoulders (hidden while
 * no club player has scored). While the club's match is live the numbers are the As-it-stands line (B15).
 */
@Composable
private fun ClubHeader(club: Club, core: ClubCore?, extras: ClubExtras?, from: String?, onGdShown: (Boolean) -> Unit = {}) {
    val ground = core?.matches?.firstOrNull { it.isHome(club.id) }?.venue
    val scorer = extras?.leaders?.firstOrNull { it.label == "Top scorer" }?.leader
    val fill = Color(club.palette.field)
    val on = ClubColors.onPanel(club.palette, com.plbox.app.ui.components.liftedFill(club.palette, fill))
    // Collapse from the header's own position (as the match header does): the watermark fades out, never removed.
    var collapsed by remember { mutableStateOf(false) }
    val mark = animateFloatAsState(if (collapsed) 0f else 1f, PlTheme.motion.defaultEffectsSpec(), label = "club-watermark")
    ImmersiveHeader(
        background = {
            ClubPanel(club.palette, Modifier.matchParentSize(), stroke = false) {
                com.plbox.app.ui.components.CrestWatermark(
                    club, on,
                    // The component bleeds 30 % right and down by itself; this lifts it into the top-right quadrant.
                    Modifier.align(Alignment.TopEnd).offset(x = (-20).dp, y = (-100).dp).graphicsLayer { alpha = mark.value },
                    size = WATERMARK,
                )
            }
            HeaderBottomEdge(fill, on)
        },
    ) {
        CompositionLocalProvider(LocalPanelFill provides fill, LocalContentColor provides on) {
            androidx.compose.foundation.layout.BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { c ->
                        val h = c.size.height.takeIf { it > 0 } ?: return@onGloballyPositioned
                        val now = -c.positionInRoot().y > h * 0.4f
                        if (now != collapsed) collapsed = now
                    },
            ) {
                val w = maxWidth
                // The cut-out's halo is 1.2 × its 96 dp width, 16 dp from the edge; text keeps 12 dp clear of it.
                val beside = if (scorer != null) w - 20.dp - (16.dp + HALO_W + 12.dp) else w - 40.dp
                // The plate is at most 180 dp wide at 16 dp from the edge; the ground line keeps 12 dp clear of it.
                val under = if (scorer != null) w - 20.dp - (16.dp + PLATE_MAX + 12.dp) else w - 40.dp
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
                            Box(Modifier.width(16.dp + PLATE_MAX).height(CutoutSize.XL.height)) {
                                PlayerCutout(
                                    scorer.player.id, CutoutSize.XL, name = scorer.player.name, shirt = scorer.player.shirt,
                                    sharedFrom = "club-header", clubId = club.id,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp),
                                )
                                // Over the shoulders, 8 dp off the bottom, at most 180 dp wide, opaque (the shirt's
                                // print never shows through): an opaque scrim under the plate's own 96 % fill.
                                LowerThirdPlate(
                                    "Top scorer · ${scorer.player.name.surname}",
                                    ring = Color(club.palette.ring),
                                    value = scorer.value.toInt().toString(),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 16.dp, bottom = 8.dp)
                                        .widthIn(max = PLATE_MAX)
                                        .background(PlTheme.colors.scrim, PLATE_SHAPE),
                                )
                            }
                        }
                    }
                    Column(Modifier.padding(start = 20.dp, top = 56.dp, bottom = 14.dp)) {
                        ClubCrest(club, 50.dp, plate = CrestPlate.Club, reservePlate = true, clickable = false, sharedKey = SharedKeys.clubCrest(club.id, from))
                        Spacer(Modifier.height(4.dp))
                        ClubName(club.name, on, w - 40.dp)
                        LateLine(core?.manager) { m ->
                            Row(Modifier.padding(top = 6.dp).widthIn(max = beside), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PlayerAvatar(m.id, 24.dp, club.palette, name = m.name, clickable = false, contentDescription = null)
                                Text("Manager · ${Format.full(m.name)}", style = PlTheme.typography.bodyMedium, color = on.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        // While the club's match is live: the As-it-stands line, the same as its row in the Table ±2.
                        val stats = core?.view?.let { v ->
                            val live = v.liveLine
                            val r = v.row
                            when {
                                live != null -> HeaderNumbers(live.position, live.points, live.goalDifference)
                                r != null -> HeaderNumbers(r.position, r.overall.points, r.overall.goalDifference)
                                else -> null
                            }?.let { it to v.form.mapNotNull { m -> m.resultFor(club.id) } }
                        }
                        LateLine(stats) { (n, results) ->
                            NumbersRow(n, results, on, beside, Modifier.padding(top = 6.dp), onGdShown)
                        }
                        // The bottom line, level with the plate and 12 dp clear of it: the ground (autoSize 15 → 12 sp;
                        // the only line here that may ellipsize, and only past that).
                        LateLine(Format.ground(ground)) {
                            Text(
                                it, style = PlTheme.typography.bodyMedium, color = on.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(12.sp, 15.sp, 0.5.sp),
                                modifier = Modifier.padding(top = 14.dp).widthIn(max = under),
                            )
                        }
                    }
                }
            }
        }
    }
}

private val WATERMARK = 200.dp
private val HALO_W = CutoutSize.XL.width * 1.2f
private val PLATE_MAX = 180.dp
private val PLATE_SHAPE = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 17.dp, bottomEnd = 17.dp)

private data class HeaderNumbers(val position: Int, val points: Int, val goalDifference: Int)

/** The full name: one line whenever it fits at 22 sp or more (autoSize 28 → 22), else two lines. */
@Composable
private fun ClubName(name: String, on: Color, width: androidx.compose.ui.unit.Dp) {
    val style = PlTheme.typography.headlineMedium
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val oneLine = remember(name, width, style, density) {
        val px = with(density) { width.roundToPx() }
        !measurer.measure(
            name, style.copy(fontSize = 22.sp), maxLines = 1, softWrap = false,
            constraints = androidx.compose.ui.unit.Constraints(maxWidth = px),
        ).hasVisualOverflow
    }
    Text(
        name,
        style = style,
        color = on,
        maxLines = if (oneLine) 1 else 2,
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(22.sp, 28.sp, 1.sp),
        modifier = Modifier.widthIn(max = width),
    )
}

/**
 * The 3.6 numbers row on one line: position | points | GD | FormPills 18. GD is placed only when the whole row fits
 * in [maxWidth] (beside the cut-out it usually does not); [onGdShown] reports it so Season numbers can carry it.
 */
@Composable
private fun NumbersRow(
    n: HeaderNumbers,
    results: List<com.plbox.app.model.Result>,
    on: Color,
    maxWidth: androidx.compose.ui.unit.Dp,
    modifier: Modifier,
    onGdShown: (Boolean) -> Unit,
) {
    val gap = 14.dp
    val shown = remember { mutableStateOf<Boolean?>(null) }
    shown.value?.let { v -> LaunchedEffect(v) { onGdShown(v) } }
    androidx.compose.ui.layout.Layout(
        content = {
            Number(n.position.toString(), Format.ordinal(n.position).dropWhile(Char::isDigit), on, "${Format.ordinal(n.position)} in the table")
            Number(n.points.toString(), "pts", on, "${n.points} points")
            Number(Format.signed(n.goalDifference), "GD", on, "goal difference ${Format.signed(n.goalDifference)}")
            if (results.isNotEmpty()) FormPills(results, size = 18.dp) else Spacer(Modifier)
        },
        modifier = modifier.widthIn(max = maxWidth),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val ps = measurables.map { it.measure(loose) }
        val (pos, pts, gd, pills) = ps
        val g = gap.roundToPx()
        val base = pos.width + g + pts.width + (if (pills.width > 0) g + pills.width else 0)
        val withGd = base + g + gd.width <= constraints.maxWidth
        if (shown.value != withGd) shown.value = withGd
        val row = if (withGd) listOf(pos, pts, gd, pills) else listOf(pos, pts, pills)
        val h = row.maxOf { it.height }
        val width = (if (withGd) base + g + gd.width else base).coerceAtMost(constraints.maxWidth)
        layout(width, h) {
            var x = 0
            row.forEach { p ->
                if (p.width == 0) return@forEach
                // Numbers sit on the row's bottom; the pills are centred on the digits.
                val y = if (p === pills) (h - p.height) / 2 else h - p.height
                p.place(x, y)
                x += p.width + g
            }
        }
    }
}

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
    // Swaps at KO, HT, the restart and FT (PhaseSwitch); inside a phase the text updates in place, and while live
    // the score rolls and the minute ticks digit by digit (LiveChip's rolling minute).
    com.plbox.app.ui.components.PhaseSwitch(m) { pm ->
        val live = pm.isLive
        val bg = if (live) PlTheme.colors.live else Color.Black.copy(alpha = 0.22f)
        val fg = if (live) Color.White else on
        Row(
            Modifier
                .minimumInteractiveComponentSize()
                .height(32.dp)
                .clip(RoundedCornerShape(50))
                .background(bg)
                .clickable(onClickLabel = "Open the match") { nav.openMatch(pm.id, from = FROM_FOCUS) }
                .animateContentSize(PlTheme.motion.fastSpatialSpec())
                .padding(horizontal = 12.dp)
                .semantics(mergeDescendants = true) { contentDescription = statusText(pm, clubId) }
                .testTag("match-row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (live) LiveDot(size = 6.dp, color = Color.White)
            if (pm.state == MatchState.Live && !pm.abandoned) {
                Text("Live ${ClubCopy.score(pm)}", style = PlTheme.typography.labelLarge, color = fg, maxLines = 1)
                RollingMinute(pm.clockLabel, fg)
            } else {
                Text(statusText(pm, clubId), style = PlTheme.typography.labelLarge, color = fg, maxLines = 1)
            }
        }
    }
}

/** The chip's words: "HT 1–0", "FT 2–1 · W", "Next · Sun 16:30", "Postponed", "Abandoned 67'" (and live, whole). */
private fun statusText(m: com.plbox.app.model.Match, clubId: String): String = when {
    m.abandoned -> "Abandoned ${m.stoppedAt ?: ""}".trim()
    m.state == MatchState.Postponed -> "Postponed"
    m.state == MatchState.HalfTime -> "HT ${ClubCopy.score(m)}"
    m.isLive -> "Live ${ClubCopy.score(m)} ${m.clockLabel ?: ""}".trim()
    m.isFinished -> "FT ${ClubCopy.score(m)}" + (m.resultFor(clubId)?.let { " · ${it.letter}" } ?: "")
    else -> "Next · ${day(m)} ${if (m.tbc) "TBC" else Format.time(m.kickoff)}"
}

/** "67'" / "45+2'" with each number rolling to the next (the Live chip's minute), plain text otherwise. */
@Composable
private fun RollingMinute(label: String?, color: Color) {
    val parts = label?.let { Regex("(\\d+)(?:\\+(\\d+))?'").matchEntire(it) }
    val style = PlTheme.typography.labelLarge
    if (parts == null) {
        if (label != null) Text(label, style = style, color = color, maxLines = 1)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        com.plbox.app.ui.components.RollingNumber(parts.groupValues[1].toInt(), style, color = color)
        if (parts.groupValues[2].isNotEmpty()) {
            Text("+", style = style, color = color)
            com.plbox.app.ui.components.RollingNumber(parts.groupValues[2].toInt(), style, color = color)
        }
        Text("'", style = style, color = color)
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
    // White on a dark club header, dark on a light one (Fulham's lifted off-white).
    val onHeader = com.plbox.app.ui.theme.ClubColors.onPanel(club.palette, com.plbox.app.ui.components.liftedFill(club.palette, Color(club.palette.field)))
    val colors = PlTheme.colors
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    val haptics = LocalHapticFeedback.current
    val reduced = rememberReducedMotion()
    // The toggle flips the moment it is tapped, then the setting is written; a change from elsewhere resets it.
    val saved = club.id in settings.followed
    var on by remember(saved) { mutableStateOf(saved) }
    val bg by animateColorAsState(if (on) colors.volt else onHeader.copy(alpha = 0.2f), PlTheme.motion.fastEffectsSpec(), label = "follow")
    val morph by animateFloatAsState(if (on) 1f else 0f, if (reduced) androidx.compose.animation.core.snap() else PlTheme.motion.fastSpatialSpec(), label = "follow-morph")
    val fg = if (on) colors.onVolt else onHeader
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
                on = !on
                actions.toggleFollow(club.id)
            }
            .animateContentSize(PlTheme.motion.fastSpatialSpec())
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
                .background(if (on) colors.onVolt.copy(alpha = 0.12f) else onHeader.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            val enter = PlTheme.motion.defaultEffectsSpec<Float>()
            val exit = PlTheme.motion.fastEffectsSpec<Float>()
            AnimatedContent(on, transitionSpec = { fadeIn(enter) togetherWith fadeOut(exit) }, label = "follow-icon") { o ->
                PlIcon(if (o) R.drawable.ic_check else R.drawable.ic_notifications, null, size = 18.dp, tint = if (o) colors.onVolt else onHeader)
            }
        }
        val enter = PlTheme.motion.defaultEffectsSpec<Float>()
        val exit = PlTheme.motion.fastEffectsSpec<Float>()
        AnimatedContent(
            on,
            transitionSpec = { fadeIn(enter) togetherWith fadeOut(exit) using androidx.compose.animation.SizeTransform(clip = false) },
            label = "follow-label",
        ) { o ->
            Text(if (o) "Following" else "Follow", style = PlTheme.typography.labelLarge, color = if (o) colors.onVolt else onHeader)
        }
    }
}

private val followMorph = androidx.graphics.shapes.Morph(
    com.plbox.app.ui.theme.PlShapes.offPolygon,
    com.plbox.app.ui.theme.PlShapes.onPolygon,
)
