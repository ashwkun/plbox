package com.plbox.app.ui.match

import com.plbox.app.ui.components.entrance as componentEntrance
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plbox.app.app
import com.plbox.app.data.Alert
import com.plbox.app.data.MatchCentre
import com.plbox.app.model.AppClock
import com.plbox.app.model.Club
import com.plbox.app.model.Match
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.AutoName
import com.plbox.app.ui.components.AvatarSize
import com.plbox.app.ui.components.CardColour
import com.plbox.app.ui.components.CardGlyph
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.NameFloor
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.nav.LocalAppActions
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlMotion
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.rememberReducedMotion

import kotlinx.coroutines.launch
import java.time.Duration
import java.time.ZoneId

/** Shared-element origins for this package's lists (SharedKeys). */
internal object Origins {
    const val LINEUPS = "match-lineups"
    const val LINEUPS_LIST = "match-lineups-list"
    const val PREVIEW = "match-preview"
    const val NEWS = "match-news"
    const val KEY_SCORERS = "match-key-scorers"
    const val KEY_ASSISTS = "match-key-assists"
    const val KEY_PENALTIES = "match-key-penalties"
    const val MEETINGS = "match-meetings"
    const val FORM = "match-form"
    /** The Table tab's rows ("View club"), the Live page's As it stands and the Summary's mini table. */
    const val MATCH_TABLE = "match-table"
    const val AS_IT_STANDS = "match-ais"
    const val WHAT_IT_MEANS = "match-wim"
}

/**
 * The page's first-load entrance: the components Entrance API (16 dp rise, 32 ms steps) from the push's first
 * frame, not after it settles; orders past 6 play with the sixth step.
 */
@Composable
internal fun Modifier.entrance(index: Int): Modifier = componentEntrance(order = index.coerceAtMost(com.plbox.app.ui.club.ENTRANCE_CAP), play = true)

/** A neutral card (design.md 1.2): card colour, radius 28, 16 dp padding. */
@Composable
internal fun DetailCard(
    modifier: Modifier = Modifier,
    padding: Dp = Space.cardPadding,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.card))
            .background(PlTheme.colors.card)
            .padding(padding),
        content = content,
    )
}

/** Crest + short name, the label of one side inside a card (crest within 12 dp of the name). */
@Composable
internal fun ClubLabel(club: Club, modifier: Modifier = Modifier, crest: Dp = 24.dp, trailing: String? = null, sharedFrom: String? = null) {
    val colors = PlTheme.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        ClubCrest(club, crest, sharedFrom = sharedFrom)
        Spacer(Modifier.width(8.dp))
        Text(club.shortName, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1)
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            Text(trailing, style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** A small rounded status pill ("Out", "Doubtful 75%", "Suspended until 13 Dec"). */
@Composable
internal fun StatusPill(text: String, fill: Color, modifier: Modifier = Modifier, outline: Boolean = false) {
    val on = if (outline) PlTheme.colors.onSurface else ClubColors.bestOn(fill)
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .then(if (outline) Modifier.border(1.5.dp, fill, RoundedCornerShape(50)) else Modifier.background(fill))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text, style = PlTheme.typography.labelMedium, color = on, maxLines = 1)
    }
}

/** The colour of a team-news status. */
@Composable
internal fun statusColor(s: MatchCentre.NewsStatus): Color {
    val c = PlTheme.colors
    return when (s) {
        MatchCentre.NewsStatus.Out -> c.loss
        MatchCentre.NewsStatus.Suspended -> c.redCard
        MatchCentre.NewsStatus.Doubtful -> c.yellowCard
        MatchCentre.NewsStatus.BanRisk -> c.yellowCard
    }
}

/**
 * One team-news row (content.md 4.3 block 1): head-crop avatar, the player's name, the detail ("Knee · back 6
 * Dec · updated 2 d ago") and the status pill. Tap → Player (the avatar flies to the header).
 */
@Composable
internal fun PlayerNewsRow(
    row: MatchCentre.NewsRow,
    club: Club,
    modifier: Modifier = Modifier,
    sharedFrom: String? = Origins.NEWS,
    /** The name as Today's team-news line prints it ([newsName]): "Xavi", "van de Ven". */
    name: String = row.ref.name.surname,
) {
    val colors = PlTheme.colors
    val now = AppClock.now()
    val detail = MatchCentre.detailText(row).orEmpty()
    val updated = MatchCentre.updatedText(row.updated, now)
    Row(
        modifier.fillMaxWidth().heightIn(min = Space.rowMin).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerAvatar(row.ref.id, AvatarSize.L, club.palette, shirt = row.ref.shirt, name = row.ref.name, sharedFrom = sharedFrom, clubId = club.id)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            AutoName(name, style = PlTheme.typography.titleSmall, color = colors.onSurface, min = NameFloor.row)
            if (detail.isNotEmpty()) {
                Text(detail, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2)
            }
            // Its own caption line, so "updated 132 d ago" never splits across the detail's wrap.
            updated?.let { Text(it, style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1) }
        }
        Spacer(Modifier.width(8.dp))
        StatusPill(MatchCentre.statusText(row), statusColor(row.status), outline = row.status == MatchCentre.NewsStatus.BanRisk)
    }
}

/**
 * The one name a team-news row prints, in Preview and Line-ups "Also unavailable" alike, by Today's team-news rule
 * ([com.plbox.app.ui.today.TodayFacts.nameOf]): the PL squad's known name when it has one ("Mateus Fernandes"), else
 * FPL's web name with the casing fix ("Xavi", "van de Ven" never "Van de Ven").
 */
internal fun newsName(ref: com.plbox.app.model.PlayerRef, boot: com.plbox.app.data.Fpl.Boot?, squad: Map<String, com.plbox.app.model.PlayerRef>): String {
    val f = boot?.get(ref.id) ?: return ref.name.surname
    val known = squad[ref.id]?.name?.takeIf { n -> n.display.isNotBlank() && n.display.trim() != "${n.first} ${n.last}".trim() }
    val today = com.plbox.app.data.FplPlayer(
        fplId = f.fplId, plId = f.plId, clubId = f.clubId, name = f.name.display, status = "", chance = null, news = "", newsAdded = null,
        goals = 0, yellows = 0, reds = 0, minutes = 0, first = f.name.first, second = f.name.last,
    )
    return com.plbox.app.ui.today.TodayFacts.nameOf(today, known?.let { mapOf(ref.id to it) }.orEmpty())
}

/** A chevron that turns when [expanded]. */
@Composable
internal fun Chevron(expanded: Boolean, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val angle by animateFloatAsState(if (expanded) 270f else 90f, if (reduced) tween(0) else PlTheme.motion.fastSpatialSpec(), label = "chevron")
    PlIcon(PlIcons.chevronRight, if (expanded) "Collapse" else "Expand", modifier.rotate(angle), size = 24.dp, tint = PlTheme.colors.onSurfaceVariant)
}

/** "Line-ups due about 18:55" (LineupsEta = kick-off − 65 min), or "Spurs XI not out yet" once that has passed. */
internal fun lineupsDueText(m: Match, club: Club?, zone: ZoneId = Format.zone()): String {
    val due = m.kickoff.minus(Duration.ofMinutes(65))
    return if (AppClock.now().isBefore(due)) "Line-ups due about ${Format.time(due, zone)}"
    else "${club?.shortName ?: "Line-ups"}${if (club != null) " XI" else ""} not out yet"
}

/** S2: kick-off on today's local date or under 12 h away, still before kick-off. */
internal fun isMatchDay(m: Match): Boolean {
    if (m.started) return false
    val now = AppClock.now()
    val z = Format.zone()
    return m.kickoff.atZone(z).toLocalDate() == now.atZone(z).toLocalDate() || Duration.between(now, m.kickoff) < Duration.ofHours(12)
}

/**
 * "Line-ups due about 18:55 · Notify me" (content.md 4.3 block 0; design.md 3.8): a switch bound to this match's
 * alerts and the Line-ups alert preference. Shown only while that alert is off when the screen opens; it stays
 * for this visit once touched, so it never vanishes under the user's finger.
 */
@Composable
internal fun LineupsDueCard(m: Match, club: Club?, modifier: Modifier = Modifier) {
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    val app = LocalContext.current.app
    val scope = rememberCoroutineScope()
    val on = settings.alertsOn(m) && settings.alert(Alert.Lineups)
    val show by rememberSaveable(m.id) { mutableStateOf(!on) }
    if (!show) return
    val colors = PlTheme.colors
    DetailCard(modifier, padding = 0.dp) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clickable(role = Role.Switch) {
                    val next = !on
                    if (next) actions.setMatchAlerts(m, true)
                    scope.launch { app.prefs.setAlert(Alert.Lineups, next) }
                }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlIcon(PlIcons.schedule, null, size = 24.dp, tint = colors.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(lineupsDueText(m, club), style = PlTheme.typography.titleSmall, color = colors.onSurface)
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

/** A line of caption text centred in the list (e.g. "First half"). */
@Composable
internal fun ListCaption(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = PlTheme.typography.labelMedium,
        color = PlTheme.colors.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = 8.dp),
    )
}

/** A card glyph for a status (suspended players get the red card). */
@Composable
internal fun SuspendedGlyph(modifier: Modifier = Modifier, height: Dp = 12.dp) = CardGlyph(CardColour.Red, modifier, height, "Suspended")

/**
 * A value gliding to new numbers (live counts tick up) on slowSpatial, as a State read only in the draw phase (a
 * bar's width), so a tick never recomposes its row; a snap with reduced motion. Numbers use [CountUpNumber].
 */
@Composable
internal fun animatedValue(target: Double): androidx.compose.runtime.State<Float> {
    val reduced = rememberReducedMotion()
    // A spring (A28), so a count that changes again mid-flight carries on from where it is.
    return animateFloatAsState(target.toFloat(), if (reduced) tween(0) else PlTheme.motion.slowSpatialSpec(), label = "value")
}

/**
 * The Stats tab's stat row: both values counting to new numbers ([CountUpNumber]), the label centred, twin bars
 * from the centre whose lengths are read in the draw phase only ([animatedValue]), revealed [index] steps in.
 */
@Composable
internal fun LiveStatRow(
    label: String,
    home: Double,
    away: Double,
    homeColor: Color,
    awayColor: Color,
    format: (Double) -> String,
    index: Int = 0,
    lowerIsBetter: Boolean = false,
) {
    val colors = PlTheme.colors
    val reveal = com.plbox.app.ui.components.rememberReveal(index * PlMotion.STAT_BAR_STAGGER_MS)
    val h = animatedValue(home)
    val a = animatedValue(away)
    val homeLeads = if (lowerIsBetter) home < away else home > away
    val awayLeads = if (lowerIsBetter) away < home else away > home
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clearAndSetSemantics { contentDescription = "$label: ${format(home)} to ${format(away)}" },
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.plbox.app.ui.components.CountUpNumber(home, PlType.scoreS, Modifier.width(56.dp), color = if (homeLeads) colors.onSurface else colors.onSurfaceVariant, format = format)
            Text(label, style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            com.plbox.app.ui.components.CountUpNumber(away, PlType.scoreS, Modifier.width(56.dp), color = if (awayLeads) colors.onSurface else colors.onSurfaceVariant, format = format, textAlign = TextAlign.End)
        }
        Spacer(Modifier.height(6.dp))
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(6.dp)) {
            // As StatRow (A9): both sides in full data colour (3:1 on the card); the leader reads by weight, its bar
            // 6 dp and the trailing one 4 dp, both centred on one axis.
            val gap = 4.dp.toPx()
            val half = (size.width - gap) / 2f
            val even = home == away
            val thick = size.height
            val thin = 4.dp.toPx().coerceAtMost(thick)
            val hh = if (homeLeads || even) thick else thin
            val ah = if (awayLeads || even) thick else thin
            val hy = (thick - hh) / 2f
            val ay = (thick - ah) / 2f
            val hr = androidx.compose.ui.geometry.CornerRadius(hh / 2)
            val ar = androidx.compose.ui.geometry.CornerRadius(ah / 2)
            drawRoundRect(colors.well, androidx.compose.ui.geometry.Offset(0f, hy), androidx.compose.ui.geometry.Size(half, hh), hr)
            drawRoundRect(colors.well, androidx.compose.ui.geometry.Offset(half + gap, ay), androidx.compose.ui.geometry.Size(half, ah), ar)
            val hv = h.value.coerceAtLeast(0f)
            val av = a.value.coerceAtLeast(0f)
            val top = maxOf(hv, av)
            if (top <= 0f) return@Canvas
            val hw = half * (hv / top) * reveal.value
            val aw = half * (av / top) * reveal.value
            if (hw > 0f) drawRoundRect(homeColor, androidx.compose.ui.geometry.Offset(half - hw, hy), androidx.compose.ui.geometry.Size(hw, hh), hr)
            if (aw > 0f) drawRoundRect(awayColor, androidx.compose.ui.geometry.Offset(half + gap, ay), androidx.compose.ui.geometry.Size(aw, ah), ar)
        }
    }
}

/** The followed club among the two, else null (content.md: followed first, else home first). */
@Composable
internal fun followedOf(m: Match): Club? {
    val f = LocalSettings.current.followed
    return when {
        m.home.club.id in f -> m.home.club
        m.away.club.id in f -> m.away.club
        else -> null
    }
}

/** Score text size inside 18 dp badges. */
internal val BadgeText = PlType.score2XS.copy(fontSize = 11.sp, lineHeight = 11.sp)
