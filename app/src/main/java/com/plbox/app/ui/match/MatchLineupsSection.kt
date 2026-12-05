package com.plbox.app.ui.match

import com.plbox.app.ui.nav.LocalNavAnimatedScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.app
import com.plbox.app.data.Alert
import com.plbox.app.data.Fpl
import com.plbox.app.data.MatchCentre
import com.plbox.app.model.AppClock
import com.plbox.app.model.Club
import com.plbox.app.model.Lineup
import com.plbox.app.model.Match
import com.plbox.app.model.MatchDetail
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.AvatarSize
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.nav.LocalAppActions
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape
import com.plbox.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch

/**
 * Line-ups section (content.md 4.4; design.md 3.8 "Line-ups").
 *
 * - Before line-ups (S0–S2): the "about an hour before kick-off" banner with Notify me, each club's last PL
 *   starting XI on a half pitch with FPL overlays (followed side open, the other folded; both open when neutral),
 *   then "Also unavailable".
 * - S3: changes per side, the pitch with both XIs ("new" on changed starters; a side not out yet shows its last XI
 *   ghosted under "Fulham XI not out yet"), benches, not in squad, managers.
 * - S4–S8: the pitch with live marks (goals, assists, cards, the minute subbed off), benches with used subs first,
 *   not in squad folded; after full time FPL bonus 3/2/1 with its legend.
 */
@Composable
fun MatchLineupsSection(detail: MatchDetail?, contentPadding: PaddingValues) {
    if (detail == null) {
        SectionList(contentPadding) { sectionSkeleton(listOf(96, 760, 200)) }
        return
    }
    val app = LocalContext.current.app
    val m = detail.match
    val vm = feedViewModel(key = "match-lineups-${m.id}") { MatchLineupsViewModel(app, m) }
    val extras by vm.extras.state.collectAsStateWithLifecycle()
    val fpl by vm.fpl.state.collectAsStateWithLifecycle()
    val bonus by vm.bonus.state.collectAsStateWithLifecycle()
    val first by vm.first.state.collectAsStateWithLifecycle()
    // S4–S8: the XI and shape each side started with (content.md 4.4), not the shape it has changed to since.
    // Never a substitute on the pitch: he is listed under Substitutes, and the starter he replaced wears "↓46'".
    val shapes = first.value
    val home = detail.homeLineup?.takeIf { it.starters.size >= 11 }
    val away = detail.awayLineup?.takeIf { it.starters.size >= 11 }
    val pitch = remember(detail, shapes) {
        listOfNotNull(home, away).associate { l ->
            l.clubId to if (m.started) {
                com.plbox.app.data.matchcentre.StartingXi.resolve(l, shapes?.first?.get(l.clubId), shapes?.momentum?.get(l.clubId))
            } else l
        }
    }
    when {
        home == null && away == null && !m.started -> BeforeLineups(m, extras.value, extras.loading, fpl.value, contentPadding)
        home == null && away == null -> SectionList(contentPadding) {
            item(key = "none") { EmptyState(R.drawable.ic_groups, "No line-ups were published for this match.") }
        }
        else -> OfficialLineups(detail, home, away, pitch, extras.value, fpl.value, bonus.value, contentPadding)
    }
}

// ---- Before line-ups (S0–S2) -------------------------------------------------------------------

@Composable
private fun BeforeLineups(m: Match, extras: LineupExtras?, loading: Boolean, boot: Fpl.Boot?, contentPadding: PaddingValues) {
    val followed = followedOf(m)
    val sides = listOf(m.home.club, m.away.club).sortedBy { if (it == followed) 0 else 1 }
    val now = AppClock.now()
    SectionList(contentPadding) {
        item(key = "banner") { LineupsBanner(m, Modifier.entrance(0)) }
        if (extras == null && loading) {
            item(key = "xi-skeleton") {
                Column(Modifier.padding(Space.screen), verticalArrangement = Arrangement.spacedBy(Space.cardGap)) {
                    Skeleton(Modifier.fillMaxWidth().height(480.dp), RoundedCornerShape(Radii.card))
                    Skeleton(Modifier.fillMaxWidth().height(76.dp), RoundedCornerShape(Radii.card))
                }
            }
            return@SectionList
        }
        sides.forEachIndexed { i, club ->
            val last = extras?.lastXi?.get(club.id) ?: return@forEachIndexed
            val full = MatchCentre.isNextMatch(m, extras.forms[club.id]?.next, now)
            item(key = "last-${club.id}") {
                LastXiCard(
                    club = club,
                    last = last,
                    boot = boot,
                    full = full,
                    squad = extras.squads[club.id].orEmpty(),
                    startExpanded = followed == null || followed == club,
                    modifier = Modifier.padding(top = Space.cardGap).entrance(1 + i),
                )
            }
        }
        if (boot != null) {
            val rows = sides.map { club ->
                val full = MatchCentre.isNextMatch(m, extras?.forms?.get(club.id)?.next, now)
                club to MatchCentre.alsoUnavailable(club.id, extras?.lastXi?.get(club.id)?.lineup, boot, full, now, extras?.squads?.get(club.id).orEmpty())
            }.filter { it.second.isNotEmpty() }
            if (rows.isNotEmpty()) {
                item(key = "also-header") { SectionHeader("Also unavailable", subtitle = "Not in the last XI · Fantasy Premier League") }
                rows.forEachIndexed { i, (club, list) ->
                    item(key = "also-${club.id}") {
                        DetailCard(Modifier.padding(top = if (i > 0) Space.cardGap else 0.dp).entrance(3 + i), padding = 16.dp) {
                            ClubLabel(club)
                            Spacer(Modifier.height(4.dp))
                            val squad = extras?.squads?.get(club.id).orEmpty()
                            list.forEach { PlayerNewsRow(it, club, sharedFrom = Origins.LINEUPS, name = newsName(it.ref, boot, squad)) }
                        }
                    }
                }
            }
        }
        item(key = "end") { Spacer(Modifier.height(Space.listEnd)) }
    }
}

/** "Official line-ups about an hour before kick-off" (S2: "due about 18:55") with the Notify me switch. */
@Composable
private fun LineupsBanner(m: Match, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    val app = LocalContext.current.app
    val scope = rememberCoroutineScope()
    val on = settings.alertsOn(m) && settings.alert(Alert.Lineups)
    val due = m.kickoff.minusSeconds(65 * 60)
    val title = if (isMatchDay(m)) "Official line-ups due about ${Format.time(due)}" else "Official line-ups about an hour before kick-off"
    DetailCard(modifier, padding = 0.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .clickable(role = Role.Switch) {
                    if (!on) actions.setMatchAlerts(m, true)
                    scope.launch { app.prefs.setAlert(Alert.Lineups, !on) }
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlIcon(R.drawable.ic_groups, null, size = 24.dp, tint = colors.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = PlTheme.typography.titleSmall, color = colors.onSurface)
                Text("Notify me when they're out", style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = on,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(checkedTrackColor = colors.primary),
                modifier = Modifier.clearAndSetSemantics { contentDescription = "Notify me when the line-ups are out" },
            )
        }
    }
}

/**
 * One club's last PL starting XI (A.2 LastXI) on a half pitch, labelled "Last PL starting XI · v Brentford (D 1–1) ·
 * 29 Nov · 4-3-3", with FPL overlays: out, suspended and (for the club's next match only) doubtful %. Folds.
 */
@Composable
private fun LastXiCard(
    club: Club,
    last: MatchCentre.LastXi,
    boot: Fpl.Boot?,
    full: Boolean,
    squad: Map<String, com.plbox.app.model.PlayerRef>,
    startExpanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = PlTheme.colors
    val reduced = rememberReducedMotion()
    var expanded by rememberSaveable(club.id) { mutableStateOf(startExpanded) }
    val now = AppClock.now()
    val flags = remember(boot, last, full) {
        if (boot == null) emptyMap() else last.lineup.starters.mapNotNull { p ->
            boot[p.ref.id]?.let { MatchCentre.newsRow(it, now, squad) }
                ?.takeIf { it.status != MatchCentre.NewsStatus.BanRisk && (full || it.status != MatchCentre.NewsStatus.Doubtful) }
                ?.let { p.ref.id to it }
        }.toMap()
    }
    val label = remember(last) { MatchCentre.lastXiLabel(last).removePrefix("Last PL starting XI · ") }
    Column(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.card))
            .background(colors.card),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .clickable(onClickLabel = if (expanded) "Fold" else "Show") { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ClubCrest(club, 28.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${club.shortName} · last PL starting XI", style = PlTheme.typography.titleSmall, color = colors.onSurface)
                Text(label, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                if (flags.isNotEmpty()) {
                    val out = flags.values.count { it.status != MatchCentre.NewsStatus.Doubtful }
                    val doubt = flags.size - out
                    Text(
                        listOfNotNull(
                            out.takeIf { it > 0 }?.let { "$it unavailable" },
                            doubt.takeIf { it > 0 }?.let { "$it doubtful" },
                        ).joinToString(" · "),
                        style = PlTheme.typography.labelMedium,
                        color = colors.loss,
                    )
                }
            }
            Chevron(expanded)
        }
        AnimatedVisibility(
            visible = expanded,
            enter = if (reduced) EnterTransition.None else expandVertically(PlTheme.motion.defaultSpatialSpec()) + fadeIn(PlTheme.motion.defaultEffectsSpec()),
            exit = if (reduced) ExitTransition.None else shrinkVertically(PlTheme.motion.defaultSpatialSpec()) + fadeOut(PlTheme.motion.fastEffectsSpec()),
        ) {
            PitchView(
                bottom = PitchSide(club, last.lineup),
                top = null,
                decor = { p -> TokenDecor(flag = flags[p.ref.id]) },
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                shape = RoundedCornerShape(Radii.tile),
            )
        }
    }
}

// ---- Official line-ups (S3 onwards) ------------------------------------------------------------

private enum class Mode { Pitch, List }

@Composable
private fun OfficialLineups(
    detail: MatchDetail,
    home: Lineup?,
    away: Lineup?,
    /** The pitch's line-up per club ([com.plbox.app.data.matchcentre.StartingXi]); List mode keeps MATCH's. */
    pitch: Map<String, Lineup>,
    extras: LineupExtras?,
    boot: Fpl.Boot?,
    bonus: Fpl.Bonus?,
    contentPadding: PaddingValues,
) {
    val m = detail.match
    val pre = !m.started
    var mode by rememberSaveable { mutableStateOf(Mode.Pitch) }
    val bonusMap = if (m.isFinished) bonus?.byPlayer.orEmpty() else emptyMap()
    val marks = remember(detail.events, bonusMap) { MatchCentre.marks(detail.events, bonusMap) }
    val changes = remember(home, away, extras, boot) {
        if (!pre) emptyMap() else listOfNotNull(home, away).mapNotNull { l ->
            extras?.lastXi?.get(l.clubId)?.let { l.clubId to MatchCentre.xiChanges(l, it.lineup, boot) }
        }.toMap()
    }
    val newIds = remember(changes) { changes.values.flatMap { it.inIds }.toSet() }
    val now = AppClock.now()
    val missing = remember(home, away, extras, boot) {
        listOfNotNull(home, away).associate { l ->
            val played = extras?.table?.rows?.firstOrNull { it.club.id == l.clubId }?.overall?.played
            l.clubId to MatchCentre.notInSquad(l, extras?.lastXi?.get(l.clubId)?.lineup, boot, played, now, extras?.squads?.get(l.clubId).orEmpty())
        }.filterValues { it.isNotEmpty() }
    }
    val reduced = rememberReducedMotion()
    val fadeInSpec = PlTheme.motion.defaultEffectsSpec<Float>()
    val fadeOutSpec = PlTheme.motion.fastEffectsSpec<Float>()
    val navScope = LocalNavAnimatedScope.current
    val followed = followedOf(m)
    val n = if (pre) 1 else 0
    SectionList(contentPadding) {
        if (pre) {
            item(key = "changes") { ChangesCard(m, home, away, changes, Modifier.entrance(0)) }
        }
        item(key = "mode") {
            ModeToggle(mode, { mode = it }, Modifier.padding(top = if (pre) Space.cardGap else 0.dp).entrance(n))
        }
        item(key = "lineups") {
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    if (reduced) EnterTransition.None togetherWith ExitTransition.None
                    else (fadeIn(fadeInSpec) togetherWith fadeOut(fadeOutSpec)).using(SizeTransform(clip = false))
                },
                label = "lineups-mode",
                modifier = Modifier.padding(top = Space.cardGap).entrance(n + 1),
            ) { md ->
                // While Pitch and List swap, each avatar's shared bounds run on this switch's own scope, so a player
                // moves from his pitch spot to his list row; settled, they run on the screen's (the push to Player).
                val scope = if (transition.isRunning) this else navScope
                CompositionLocalProvider(LocalNavAnimatedScope provides scope) {
                    when (md) {
                        Mode.Pitch -> Column {
                            // The followed club's half on top (its keeper nearest the toggle); a neutral match keeps home at the bottom.
                            val homeTop = followed?.id == m.home.club.id
                            val homePitch = home?.let { pitch[it.clubId] ?: it }
                            val awayPitch = away?.let { pitch[it.clubId] ?: it }
                            val homeSide = side(m.home.club, homePitch, extras)
                            val awaySide = side(m.away.club, awayPitch, extras)
                            PitchView(
                                bottom = if (homeTop) awaySide else homeSide,
                                top = if (homeTop) homeSide else awaySide,
                                decor = { p -> TokenDecor(marks = marks[p.ref.id], isNew = p.ref.id in newIds) },
                                modifier = Modifier.padding(horizontal = Space.screen),
                                animatedScope = scope,
                            )
                            Legend(newIds.isNotEmpty(), bonusMap.isNotEmpty(), bonus?.final == true)
                            RatingsCaption()
                            Benches(m, home, away, marks, Modifier.padding(top = Space.cardGap))
                        }
                        Mode.List -> ListMode(m, home, away, marks)
                    }
                }
            }
        }
        if (missing.isNotEmpty()) {
            item(key = "missing") { NotInSquad(m, missing, startExpanded = pre, modifier = Modifier.entrance(n + 2)) }
        }
        if (pre) {
            val managers = listOf(m.home.club to (home?.manager ?: extras?.lastXi?.get(m.home.club.id)?.lineup?.manager),
                m.away.club to (away?.manager ?: extras?.lastXi?.get(m.away.club.id)?.lineup?.manager))
            if (managers.any { it.second != null }) {
                item(key = "managers") {
                    SectionHeader("Managers")
                    DetailCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            managers.forEach { (club, name) ->
                                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                    ClubCrest(club, 24.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(name?.let(Format::full) ?: "–", style = PlTheme.typography.titleSmall, color = PlTheme.colors.onSurface)
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "end") { Spacer(Modifier.height(Space.listEnd)) }
    }
}

/** A pitch half: the XI, or (S3 Partial) the last XI ghosted under "Fulham XI not out yet". */
private fun side(club: Club, lineup: Lineup?, extras: LineupExtras?): PitchSide =
    if (lineup != null) PitchSide(club, lineup)
    else PitchSide(club, extras?.lastXi?.get(club.id)?.lineup, placeholder = "${club.shortName} XI not out yet", ghost = true)

/**
 * Changes per side (content.md 4.4 S3): per club a header row — crest, "Fulham XI", and "1 change" /
 * "Unchanged" / "Not out yet" at the end — then the changes as player chips on two aligned rows, "In" (win colour)
 * and "Out" (loss colour, the reason after the name), instead of sentences.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ChangesCard(m: Match, home: Lineup?, away: Lineup?, changes: Map<String, MatchCentre.XiChanges>, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val followed = followedOf(m)
    val rows = listOf(m.home.club to home, m.away.club to away).sortedBy { if (it.first == followed) 0 else 1 }
        .filter { (club, l) -> l == null || changes[club.id] != null }
    if (rows.isEmpty()) return
    DetailCard(modifier) {
        rows.forEachIndexed { i, (club, lineup) ->
            if (i > 0) Spacer(Modifier.height(16.dp))
            val c = changes[club.id]
            Row(verticalAlignment = Alignment.CenterVertically) {
                ClubCrest(club, 24.dp)
                Spacer(Modifier.width(12.dp))
                Text("${club.shortName} XI", style = PlTheme.typography.titleSmall, color = colors.onSurface, modifier = Modifier.weight(1f))
                val tag = when {
                    lineup == null -> "Not out yet"
                    c == null -> null
                    c.count == 0 -> "Unchanged"
                    c.count == 1 -> "1 change"
                    else -> "${c.count} changes"
                }
                tag?.let {
                    Text(
                        it, style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(colors.well).padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            if (lineup != null && c != null && c.count > 0) {
                Spacer(Modifier.height(12.dp))
                ChangeRow("In", colors.win, club, c.ins.map { it to null })
                if (c.outs.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    ChangeRow("Out", colors.loss, club, c.outs.map { (p, r) -> p to r.label })
                }
            }
        }
    }
}

/** One labelled row of player chips: the label in its colour on a 36 dp column, the chips wrapping beside it. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ChangeRow(label: String, tint: androidx.compose.ui.graphics.Color, club: com.plbox.app.model.Club, players: List<Pair<com.plbox.app.model.LineupPlayer, String?>>) {
    val colors = PlTheme.colors
    Row(verticalAlignment = Alignment.Top) {
        Text(label, style = PlTheme.typography.labelLarge, color = tint, modifier = Modifier.width(36.dp).padding(top = 6.dp))
        androidx.compose.foundation.layout.FlowRow(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            players.forEach { (p, why) ->
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(tint.copy(alpha = 0.16f)).padding(start = 3.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    com.plbox.app.ui.components.PlayerAvatar(p.ref.id, 24.dp, club.palette, shirt = p.ref.shirt, clickable = false, contentDescription = null, clubId = club.id)
                    Spacer(Modifier.width(6.dp))
                    Text(p.ref.name.surname, style = PlTheme.typography.labelLarge, color = colors.onSurface, maxLines = 1)
                    why?.let { Text(" · $it", style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1) }
                }
            }
        }
    }
}

/** ButtonGroup "Pitch" | "List": connected ToggleButtons (shape morph on press, design.md 3.8). */
@Composable
private fun ModeToggle(mode: Mode, onMode: (Mode) -> Unit, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Row(
        modifier.fillMaxWidth().padding(horizontal = Space.screen),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween, Alignment.CenterHorizontally),
    ) {
        Mode.entries.forEachIndexed { i, md ->
            ToggleButton(
                checked = mode == md,
                onCheckedChange = { onMode(md) },
                shapes = if (i == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                colors = ToggleButtonDefaults.colors(
                    containerColor = colors.chip,
                    contentColor = colors.onSurface,
                    checkedContainerColor = colors.ink,
                    checkedContentColor = colors.onInk,
                ),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { role = Role.RadioButton },
            ) {
                Text(if (md == Mode.Pitch) "Pitch" else "List", style = PlTheme.typography.labelLarge)
            }
        }
    }
}

/** The pitch legend: "NEW New in the XI"; "3 2 1 FPL bonus · provisional". */
@Composable
private fun Legend(news: Boolean, bonus: Boolean, final: Boolean) {
    if (!news && !bonus) return
    val colors = PlTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.screen + 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (news) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(50)).background(colors.volt).padding(horizontal = 6.dp, vertical = 1.dp)) {
                    Text("NEW", style = BadgeText, color = colors.onVolt)
                }
                Spacer(Modifier.width(6.dp))
                Text("New in the XI", style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
        }
        if (bonus) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf(3, 2, 1).forEach { b ->
                    Box(Modifier.size(16.dp).clip(CircleShape).background(colors.volt), contentAlignment = Alignment.Center) {
                        Text("$b", style = BadgeText, color = colors.onVolt)
                    }
                }
                Spacer(Modifier.width(3.dp))
                Text(
                    if (final) "FPL bonus" else "FPL bonus · provisional",
                    style = PlTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Benches(m: Match, home: Lineup?, away: Lineup?, marks: Map<String, MatchCentre.Marks>, modifier: Modifier = Modifier) {
    if (home?.bench.isNullOrEmpty() && away?.bench.isNullOrEmpty()) return
    val followed = followedOf(m)
    DetailCard(modifier, padding = 12.dp) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // The followed club's bench first.
            listOf(m.home.club to home, m.away.club to away).sortedBy { if (it.first == followed) 0 else 1 }.forEach { (club, l) ->
                if (l != null) BenchColumn(club, l.bench, marks, "Substitutes", Modifier.weight(1f))
                else Column(Modifier.weight(1f)) {
                    Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                        ClubCrest(club, 20.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Not out yet", style = PlTheme.typography.labelMedium, color = PlTheme.colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ListMode(m: Match, home: Lineup?, away: Lineup?, marks: Map<String, MatchCentre.Marks>) {
    val followed = followedOf(m)
    DetailCard(padding = 12.dp) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(m.home.club to home, m.away.club to away).sortedBy { if (it.first == followed) 0 else 1 }.forEach { (club, l) ->
                if (l != null) LineupColumn(club, l, marks, Modifier.weight(1f))
                else Column(Modifier.weight(1f)) {
                    Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                        ClubCrest(club, 20.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("${club.shortName} XI not out yet", style = PlTheme.typography.labelMedium, color = PlTheme.colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/**
 * Not in squad (content.md 4.4): regulars (started the last PL match or at least half the club's matches) in neither
 * XI nor bench, with FPL's reason or "no reason given". Open in S3; folded once the match is on.
 */
@Composable
private fun NotInSquad(m: Match, missing: Map<String, List<MatchCentre.Missing>>, startExpanded: Boolean, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val reduced = rememberReducedMotion()
    var expanded by rememberSaveable { mutableStateOf(startExpanded) }
    val count = missing.values.sumOf { it.size }
    Column(modifier) {
        SectionHeader(
            "Not in squad",
            subtitle = "Regular starters missing from the matchday squad",
            action = if (expanded) "Hide" else "Show $count",
            onAction = { expanded = !expanded },
        )
        AnimatedVisibility(
            visible = expanded,
            enter = if (reduced) EnterTransition.None else expandVertically(PlTheme.motion.defaultSpatialSpec()) + fadeIn(PlTheme.motion.defaultEffectsSpec()),
            exit = if (reduced) ExitTransition.None else shrinkVertically(PlTheme.motion.defaultSpatialSpec()) + fadeOut(PlTheme.motion.fastEffectsSpec()),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
                val clubs = listOf(m.home.club, m.away.club).filter { missing[it.id] != null }
                var i = 0
                val total = clubs.sumOf { missing[it.id]!!.size }
                clubs.forEach { club ->
                    missing[club.id]!!.forEach { miss ->
                        Row(
                            Modifier
                                .padding(horizontal = Space.screen)
                                .fillMaxWidth()
                                .clip(groupShape(i++, total))
                                .background(colors.card)
                                .heightIn(min = 64.dp)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PlayerAvatar(miss.ref.id, AvatarSize.L, club.palette, shirt = miss.ref.shirt, name = miss.ref.name, sharedFrom = Origins.LINEUPS, clubId = club.id)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(Format.full(miss.ref.name), style = PlTheme.typography.titleSmall, color = colors.onSurface)
                                Text(miss.reason.replaceFirstChar { it.uppercaseChar() }, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                            ClubCrest(club, 20.dp)
                        }
                    }
                }
            }
        }
    }
}
