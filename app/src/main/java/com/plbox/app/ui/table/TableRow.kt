package com.plbox.app.ui.table

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.data.Split
import com.plbox.app.model.Match
import com.plbox.app.model.Record
import com.plbox.app.model.Zone
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.BellToggle
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.FormPills
import com.plbox.app.ui.components.LiveDot
import com.plbox.app.ui.components.RollingNumber
import com.plbox.app.ui.components.AutoName
import com.plbox.app.ui.nav.LocalAppActions
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space

/** Shared-element origins of the Table screen (see `SharedKeys`). */
internal const val FROM_TABLE = "table"
internal const val FROM_TABLE_NEXT = "table-next"

/**
 * TableRow (design.md 3.3): 60 dp — zone bar, position (the leader's in a Sunny volt badge), movement, crest, name
 * over form pills (or the Home/Away record, or the live chip "1–1 70'"), P, GD, Pts. Followed clubs are tinted with
 * a 3 dp data-colour edge bar. Tap expands it in place: W-D-L, GF–GA and the gap to the leader, the home and away
 * splits, the next fixture with its bell, and "Open Spurs"; the bottom corners morph from [bottom] to the tile
 * radius while open.
 */
@Composable
fun TableRowItem(
    line: TableLine,
    split: Split,
    top: Dp,
    bottom: Dp,
    expanded: Boolean,
    showLeader: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PlTheme.colors
    val settings = LocalSettings.current
    val followed = line.club.id in settings.followed
    val bg = if (followed) colors.followTint else colors.card
    val edge = if (followed) ClubColors.dataColor(line.club.palette, bg, colors.isDark) else null
    val bottomRadius by animateDpAsState(if (expanded) Radii.tile else bottom, PlTheme.motion.defaultSpatialSpec(), label = "rowCorners")
    val zoneColor = when (line.zone) {
        Zone.ChampionsLeague -> colors.zoneUcl
        Zone.Relegation -> colors.zoneRelegation
        else -> Color.Transparent
    }
    val description = buildString {
        append("${line.label.removePrefix("=")}${if (line.label.startsWith("=")) " equal" else ""}, ${line.club.name}, ")
        append("${line.record.played} played, goal difference ${Format.signed(line.record.goalDifference)}, ${line.record.points} points")
        line.movement?.let { m -> if (m > 0) append(", up $m") else if (m < 0) append(", down ${-m}") }
        line.playing?.let { p -> append(", playing now, ${Format.score(p) ?: ""}") }
    }
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottomRadius, bottomEnd = bottomRadius))
            .background(bg)
            .drawBehind { edge?.let { drawRect(it, Offset.Zero, Size(3.dp.toPx(), size.height)) } },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clickable(onClickLabel = if (expanded) "Collapse" else "Expand", onClick = onToggle)
                .semantics(mergeDescendants = true) {
                    contentDescription = description
                    stateDescription = if (expanded) "Expanded" else "Collapsed"
                }
                .testTag("table-row"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(4.dp, 28.dp).clip(RoundedCornerShape(2.dp)).background(zoneColor))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                if (showLeader) {
                    Box(Modifier.requiredSize(28.dp).background(colors.volt, PlTheme.shapes.numberOne), contentAlignment = Alignment.Center) {
                        Text(line.label, style = PlType.scoreXS, color = colors.onVolt)
                    }
                } else {
                    Text(line.label, style = PlType.scoreXS, color = colors.onSurface, maxLines = 1, softWrap = false)
                }
            }
            Movement(line.movement, Modifier.width(16.dp))
            Spacer(Modifier.width(8.dp))
            ClubCrest(line.club, 24.dp, sharedFrom = FROM_TABLE, sharedKey = SharedKeys.clubCrest(line.club.id, FROM_TABLE))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AutoName(
                        line.club.shortName,
                        Modifier.weight(1f, fill = false),
                        style = PlTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = colors.onSurface,
                    )
                    if (line.playing != null) LiveDot(Modifier.padding(start = 6.dp), size = 6.dp)
                }
                when {
                    line.playing != null -> PlayingChip(line.playing, line.club.id)
                    split != Split.Overall -> Text(
                        "${line.record.won}-${line.record.drawn}-${line.record.lost}",
                        style = PlTheme.typography.labelMedium,
                        color = colors.caption,
                    )
                    line.form.isNotEmpty() -> FormPills(line.form, size = 16.dp)
                }
            }
            Text("${line.record.played}", style = PlType.scoreXS, color = colors.caption, textAlign = TextAlign.End, modifier = Modifier.width(24.dp))
            Text(
                Format.signed(line.record.goalDifference),
                style = PlType.scoreXS,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.width(36.dp),
            )
            Box(Modifier.width(36.dp), contentAlignment = Alignment.CenterEnd) {
                RollingNumber(line.record.points, PlType.scoreM, color = colors.onSurface)
            }
            Spacer(Modifier.width(12.dp))
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(PlTheme.motion.defaultSpatialSpec()) + fadeIn(PlTheme.motion.defaultEffectsSpec()),
            exit = shrinkVertically(PlTheme.motion.fastSpatialSpec()) + fadeOut(PlTheme.motion.fastEffectsSpec()),
        ) {
            Expanded(line)
        }
    }
}

/** ▲ / ▼ in win / loss colour with the places moved under it, or a draw-colour dot for no change. */
@Composable
private fun Movement(movement: Int?, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        when {
            movement == null -> Unit
            movement == 0 -> Canvas(Modifier.size(4.dp)) { drawCircle(colors.draw) }
            else -> {
                val up = movement > 0
                val c = if (up) colors.win else colors.loss
                Canvas(Modifier.size(8.dp, 6.dp)) {
                    val p = Path().apply {
                        if (up) {
                            moveTo(size.width / 2, 0f); lineTo(size.width, size.height); lineTo(0f, size.height)
                        } else {
                            moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height)
                        }
                        close()
                    }
                    drawPath(p, c)
                }
                Text("${kotlin.math.abs(movement)}", style = PlType.score2XS, color = c)
            }
        }
    }
}

/** "1–1 70'" from the club's side in a liveContainer chip, then "v FUL". */
@Composable
private fun PlayingChip(m: Match, clubId: String) {
    val colors = PlTheme.colors
    val mine = m.sideOf(clubId)?.score
    val theirs = m.opponentOf(clubId).score
    val clock = if (m.suspended) "Stopped ${m.stoppedAt.orEmpty()}".trim() else m.clockLabel.orEmpty()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(colors.liveContainer)
                .padding(horizontal = 8.dp, vertical = 1.dp),
        ) {
            Text(
                listOfNotNull(Format.score(mine, theirs), clock.takeIf { it.isNotEmpty() }).joinToString(" "),
                style = PlType.score2XS,
                color = colors.onLiveContainer,
                maxLines = 1,
            )
        }
        Text(
            "${if (m.isHome(clubId)) "v" else "at"} ${m.opponentOf(clubId).club.abbr}",
            style = PlTheme.typography.labelSmall,
            color = colors.caption,
            maxLines = 1,
        )
    }
}

/** The expanded part: figures, splits, next fixture with its bell, "Open Spurs". */
@Composable
private fun Expanded(line: TableLine) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val o = line.overall
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Figure("${o.won}-${o.drawn}-${o.lost}", "W-D-L", Modifier.weight(1f))
            Figure("${o.goalsFor}${Format.DASH}${o.goalsAgainst}", "GF–GA", Modifier.weight(1f))
            val leads = line.overall.position == 1 && line.gap <= 0
            Figure(
                when {
                    leads -> "+${-line.gap}"
                    line.gap == 0 -> "0"
                    else -> "${Format.MINUS}${line.gap}"
                },
                if (leads) "clear at the top" else "to the leader",
                Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Home ${split(line.home)} · ${line.home.points} pts   Away ${split(line.away)} · ${line.away.points} pts",
            style = PlTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            maxLines = 1,
        )
        line.next?.let { m ->
            Spacer(Modifier.height(10.dp))
            NextFixture(line.club.id, m)
        }
        Spacer(Modifier.height(10.dp))
        FilledTonalButton(
            onClick = { nav.openClub(line.club.id, from = FROM_TABLE) },
            modifier = Modifier.heightIn(min = 40.dp).testTag("club-row"),
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer),
        ) {
            Text("Open ${line.club.shortName}", style = PlTheme.typography.labelLarge)
        }
    }
}

private fun split(r: Record) = "${r.won}-${r.drawn}-${r.lost}"

@Composable
private fun Figure(value: String, caption: String, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Column(
        modifier.clip(RoundedCornerShape(Radii.smallTile)).background(colors.well).padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(value, style = PlType.scoreM, color = colors.onSurface, maxLines = 1)
        Text(caption, style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1)
    }
}

/** "Next · Arsenal (H) · Sun 6 Dec, 16:30" with the opponent's crest and the match bell. */
@Composable
private fun NextFixture(clubId: String, m: Match) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val actions = LocalAppActions.current
    val settings = LocalSettings.current
    val opponent = m.opponentOf(clubId).club
    val where = if (m.isHome(clubId)) "H" else "A"
    val time = if (m.tbc) "${Format.shortDate(m.kickoff)}, TBC" else "${Format.shortDate(m.kickoff)}, ${Format.time(m.kickoff)}"
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(Radii.smallTile))
            .background(colors.well)
            .clickable { nav.openMatch(m.id, from = FROM_TABLE_NEXT) }
            .testTag("match-row")
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ClubCrest(
            opponent, 24.dp, clickable = false, contentDescription = null,
            sharedKey = SharedKeys.matchCrest(m.id, home = !m.isHome(clubId), from = FROM_TABLE_NEXT),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Next · ${opponent.shortName} ($where)", style = PlTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = colors.onSurface, maxLines = 1)
            Text(time, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
        }
        BellToggle(
            on = settings.alertsOn(m),
            onToggle = { actions.setMatchAlerts(m, it) },
            modifier = Modifier.padding(4.dp),
        )
    }
}
