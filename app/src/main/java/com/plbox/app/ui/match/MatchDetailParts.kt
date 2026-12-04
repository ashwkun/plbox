package com.plbox.app.ui.match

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
}

/**
 * First-load entrance: fade in and rise 16 dp, [index] × 40 ms later (capped at 6 steps, so nothing waits more
 * than 240 ms and nothing lasts more than 520 ms). Plays once per screen visit (saved, so scrolling back does not
 * replay it); static with reduced motion.
 */
@Composable
internal fun Modifier.entrance(index: Int): Modifier {
    val reduced = rememberReducedMotion()
    var done by rememberSaveable { mutableStateOf(reduced) }
    val p = remember { Animatable(if (done) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (done) return@LaunchedEffect
        // The stagger is the spec's start delay (frame-driven), not a coroutine delay.
        p.animateTo(1f, tween(280, delayMillis = index.coerceIn(0, 6) * 40, easing = FastOutSlowInEasing))
        done = true
    }
    return graphicsLayer {
        val v = p.value
        alpha = v
        translationY = (1f - v) * 16.dp.toPx()
    }
}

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
internal fun PlayerNewsRow(row: MatchCentre.NewsRow, club: Club, modifier: Modifier = Modifier, sharedFrom: String? = Origins.NEWS) {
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
            AutoName(Format.full(row.ref.name), style = PlTheme.typography.titleSmall, color = colors.onSurface, min = NameFloor.row)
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

/** A value that animates to new numbers (live counts tick up); a snap with reduced motion. */
@Composable
internal fun animatedValue(target: Double): Double {
    val reduced = rememberReducedMotion()
    val v by animateFloatAsState(target.toFloat(), if (reduced) tween(0) else tween(PlMotion.COUNT_UP_MS), label = "value")
    return v.toDouble()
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
