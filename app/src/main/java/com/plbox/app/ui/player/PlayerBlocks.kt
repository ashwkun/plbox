package com.plbox.app.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plbox.app.data.CareerRow
import com.plbox.app.data.Discipline
import com.plbox.app.data.Involvement
import com.plbox.app.data.PlayerLogic
import com.plbox.app.model.Club
import com.plbox.app.model.Clubs
import com.plbox.app.model.Player
import com.plbox.app.model.Position
import com.plbox.app.model.SeasonStats
import com.plbox.app.ui.Format
import com.plbox.app.ui.club.Eyebrow
import com.plbox.app.ui.club.PageCard
import com.plbox.app.ui.club.ResultPill
import com.plbox.app.ui.club.animatedFraction
import com.plbox.app.ui.club.resultColor
import com.plbox.app.ui.components.CardColour
import com.plbox.app.ui.components.CardGlyph
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.CountUpNumber
import com.plbox.app.ui.components.LiveChip
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.ScoreLineRow
import com.plbox.app.ui.components.StatusChip
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.nav.sharedScoreBug
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.rememberReducedMotion
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// ---- 3. This match ----------------------------------------------------------------------------------

/**
 * "This match" (content.md 5.4 block 3), from his side's XI (S3) to the hold end: the match row (tap → Match, the
 * crests and score fly to its header) and his part in it, which changes in place as it happens.
 */
@Composable
internal fun ThisMatchCard(inv: Involvement, club: Club, modifier: Modifier = Modifier) {
    val nav = LocalNavigator.current
    val m = inv.match
    val colors = PlTheme.colors
    val opponent = m.opponentOf(club.id).club.shortName
    val line = PlayerCopy.thisMatch(inv, opponent)
    val reduced = rememberReducedMotion()
    val fade = PlTheme.motion.defaultEffectsSpec<Float>()
    PageCard(modifier.testTag("this-match")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(if (m.started) "This match" else "Today", Modifier.weight(1f))
            when {
                m.isLive -> LiveChip(m.clockLabel, stopped = m.suspended)
                m.isFinished -> StatusChip("FT")
            }
        }
        Spacer(Modifier.height(Space.m))
        ScoreLineRow(
            m,
            shape = RoundedCornerShape(Radii.tile),
            container = colors.well,
            sharedFrom = FROM_THIS_MATCH,
            onClick = { nav.openMatch(m.id, from = FROM_THIS_MATCH) },
        )
        Spacer(Modifier.height(Space.m))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnimatedContent(
                line,
                transitionSpec = { if (reduced) fadeIn(snapSpec()) togetherWith fadeOut(snapSpec()) else fadeIn(fade) togetherWith fadeOut(fade) },
                label = "thisMatch",
                modifier = Modifier.weight(1f, fill = false),
            ) { t ->
                Text(t, style = PlTheme.typography.titleSmall, color = colors.onSurface)
            }
            InvolvementGlyphs(inv)
        }
    }
}

private fun <T> snapSpec() = androidx.compose.animation.core.snap<T>()

/** Ball per goal, then the card he got, at 14 dp. */
@Composable
private fun InvolvementGlyphs(inv: Involvement, height: Dp = 14.dp) {
    val colors = PlTheme.colors
    if (inv.goals.isEmpty() && inv.yellow == null && inv.red == null) return
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(inv.goals.size.coerceAtMost(4)) { PlIcon(PlIcons.ball, null, size = height + 2.dp, tint = colors.onSurface) }
        when {
            inv.red != null && inv.yellow != null -> CardGlyph(CardColour.SecondYellow, height = height)
            inv.red != null -> CardGlyph(CardColour.Red, height = height)
            inv.yellow != null -> CardGlyph(CardColour.Yellow, height = height)
        }
    }
}

// ---- 4. Season card ---------------------------------------------------------------------------------

/**
 * Season card (3.7): "This season"; two hero tiles (goals and assists with xG / xA and the delta chip, or clean
 * sheets and saves for a keeper), four small tiles (apps, minutes, minutes per goal or clean sheet from 270
 * minutes, G + A or conceded), rank chips where he is in the top 100 (tap → that Stats board), then how he scores
 * (or, for a keeper, how he saves).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SeasonCard(d: PlayerSeasonData, modifier: Modifier = Modifier) {
    val s = d.stats ?: return
    val nav = LocalNavigator.current
    val colors = PlTheme.colors
    val keeper = d.core.player.ref.position == Position.Goalkeeper
    val minutes = s.int("timePlayed")
    PageCard(modifier.testTag("season-card")) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("This season", style = PlTheme.typography.titleMedium, color = colors.onSurface, modifier = Modifier.weight(1f))
            d.core.season?.let { Text(seasonLabel(it), style = PlTheme.typography.bodySmall, color = colors.caption) }
        }
        Spacer(Modifier.height(Space.m))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (keeper) {
                HeroTile(s.int("cleanSheets"), "Clean sheets", "${s.int("goalsConceded")} conceded", null, Modifier.weight(1f))
                val xgot = s["expectedGoalsOnTargetConceded"]
                val prevented = xgot?.let { it - s.int("goalsConceded") }
                HeroTile(s.int("savesMade"), "Saves", xgot?.let { "xGOT faced ${Format.xgSeason(it)}" }, prevented, Modifier.weight(1f))
            } else {
                val xg = s["expectedGoals"]
                val xa = s["expectedAssists"]
                HeroTile(s.int("goals"), "Goals", xg?.let { "xG ${Format.xgMatch(it)}" }, xg?.let { s.int("goals") - it }, Modifier.weight(1f))
                HeroTile(s.int("goalAssists"), "Assists", xa?.let { "xA ${Format.xgMatch(it)}" }, xa?.let { s.int("goalAssists") - it }, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val small = Modifier.weight(1f)
            val style = if (Format.thousands(minutes).length > 4) PlType.scoreS else PlType.scoreM
            SmallTile(s.int("appearances"), "Apps", small, style = style)
            SmallTile(minutes, "Minutes", small, format = Format::thousands, style = style)
            // Minutes per goal (or clean sheet), from 270 minutes: "105'" over "Per goal".
            val per = if (keeper) PlayerLogic.minutesPer(minutes, s.int("cleanSheets")) else PlayerLogic.minutesPer(minutes, s.int("goals"))
            if (per != null) SmallTile(per, if (keeper) "Per CS" else "Per goal", small, format = { "$it'" }, style = style)
            if (keeper) SmallTile(s.int("penaltiesSaved"), "Pen saves", small, style = style)
            else SmallTile(s.int("goals") + s.int("goalAssists"), "G + A", small, style = style)
        }
        if (d.ranks.isNotEmpty()) {
            Spacer(Modifier.height(Space.m))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                d.ranks.forEach { r -> RankChipView(r) { nav.openStats(r.board) } }
            }
        }
        val breakdown = if (keeper) keeperLines(s) else shootingLines(s)
        if (breakdown != null) {
            Spacer(Modifier.height(Space.l))
            Breakdown(breakdown)
        }
    }
}

private fun seasonLabel(season: Int): String = "$season/${(season + 1) % 100}"

/** A small season tile (about 81 x 72, well): the value counts up in scoreM (scoreS when long), the label below. */
@Composable
private fun SmallTile(
    value: Int,
    label: String,
    modifier: Modifier = Modifier,
    format: (Int) -> String = Int::toString,
    style: androidx.compose.ui.text.TextStyle = PlType.scoreM,
) {
    val colors = PlTheme.colors
    Column(
        modifier
            .height(72.dp)
            .clip(RoundedCornerShape(Radii.smallTile))
            .background(colors.well)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        CountUpNumber(value.toDouble(), style, color = colors.onSurface, format = { format(it.toInt()) })
        Text(label, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun HeroTile(value: Int, label: String, sub: String?, delta: Double?, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Column(
        modifier
            .heightIn(min = 120.dp)
            .clip(RoundedCornerShape(Radii.tile))
            .background(colors.well)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(label, style = PlTheme.typography.labelLarge, color = colors.onSurfaceVariant, maxLines = 1)
        CountUpNumber(value.toDouble(), PlType.scoreXL, color = colors.onSurface)
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (sub != null) Text(sub, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
            if (delta != null && abs(delta) >= 0.05) DeltaChip(delta)
        }
    }
}

/** "+1.6" in the win colour (over xG) or "−0.8" in the loss colour (under). */
@Composable
private fun DeltaChip(delta: Double) {
    val colors = PlTheme.colors
    val c = if (delta > 0) colors.win else colors.loss
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(c.copy(alpha = if (colors.isDark) 0.24f else 0.14f))
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .semantics { contentDescription = "${if (delta > 0) "above" else "below"} expected by ${Format.xgSeason(abs(delta))}" },
    ) {
        Text(Format.signed(delta), style = PlType.score2XS, color = if (colors.isDark) c else c.darken())
    }
}

private fun Color.darken(): Color = Color(red * 0.7f, green * 0.7f, blue * 0.7f, alpha)

@Composable
private fun RankChipView(r: RankChip, onClick: () -> Unit) {
    val colors = PlTheme.colors
    val first = r.rank == 1
    Row(
        Modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(50))
            .background(if (first) colors.volt else colors.chip)
            .clickable(role = Role.Button, onClickLabel = "Open the leaderboard", onClick = onClick)
            .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PlIcon(PlIcons.trophy, null, size = 16.dp, tint = if (first) colors.onVolt else colors.onSurfaceVariant)
        Text(r.text, style = PlTheme.typography.labelLarge, color = if (first) colors.onVolt else colors.onSurface)
    }
}

/** A breakdown under the tiles: a title with the share at the right, numbers as small stats, a bar. */
private data class BreakdownLines(val title: String, val stats: List<Pair<String, String>>, val bar: Float?, val barLabel: String?)

private fun shootingLines(s: SeasonStats): BreakdownLines? {
    val shots = s.int("totalShots")
    if (shots == 0) return null
    val onTarget = s.int("shotsOnTargetIncGoals")
    val left = s.int("leftFootGoals")
    val right = s.int("rightFootGoals")
    val head = s.int("headedGoals")
    val pens = s.int("penaltiesTaken")
    val stats = buildList {
        add("$shots" to "Shots")
        add("$onTarget" to "On target")
        if (left + right + head > 0) add(listOfNotNull(left.takeIf { it > 0 }?.let { "${it}L" }, right.takeIf { it > 0 }?.let { "${it}R" }, head.takeIf { it > 0 }?.let { "${it}H" }).joinToString(" ") to "Goals by")
        if (pens > 0) add("${s.int("penaltyGoals")}/$pens" to "Penalties")
    }
    return BreakdownLines("Shooting", stats, onTarget.toFloat() / shots, "${percent(onTarget, shots)} on target")
}

/** "73%" for 27 of 37: rounded, never truncated (72.97 reads 73, not 72). */
internal fun percent(part: Int, whole: Int): String = "${(100f * part / whole).roundToInt()}%"

private fun keeperLines(s: SeasonStats): BreakdownLines? {
    val saves = s.int("savesMade")
    if (saves == 0) return null
    val pens = s.int("penaltiesFaced")
    val stats = buildList {
        add("$saves" to "Saves")
        add("${s.int("savesMadeFromInsideBox")}" to "Inside box")
        add("${s.int("savesMadeFromOutsideBox")}" to "From outside")
        if (pens > 0) add("${s.int("penaltiesSaved")}/$pens" to "Pens saved")
    }
    val faced = saves + s.int("goalsConceded")
    return BreakdownLines("Shot-stopping", stats, if (faced > 0) saves.toFloat() / faced else null, if (faced > 0) "${percent(saves, faced)} saved" else null)
}

@Composable
private fun Breakdown(b: BreakdownLines) {
    val colors = PlTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(b.title, style = PlTheme.typography.labelLarge, color = colors.onSurface, modifier = Modifier.weight(1f))
        b.barLabel?.let { Text(it, style = PlTheme.typography.labelMedium, color = colors.primary) }
    }
    Spacer(Modifier.height(Space.s))
    Row(Modifier.fillMaxWidth()) {
        b.stats.forEach { (value, label) ->
            Column(Modifier.weight(1f)) {
                Text(value, style = PlTheme.typography.titleLarge, color = colors.onSurface, maxLines = 1)
                Text(label, style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1)
            }
        }
    }
    if (b.bar != null) {
        Spacer(Modifier.height(Space.m))
        val f = animatedFraction(b.bar.coerceIn(0f, 1f), "breakdown")
        val track = colors.well
        val fill = colors.primary
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .drawWithContent {
                    drawRect(track)
                    drawRect(fill, size = Size(size.width * f, size.height))
                },
        )
    }
}

/** No PSTATS minutes: the card's place keeps its title and says so. */
@Composable
internal fun SeasonEmpty(modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    PageCard(modifier) {
        Text("This season", style = PlTheme.typography.titleMedium, color = colors.onSurface)
        Spacer(Modifier.height(Space.m))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            Box(Modifier.size(40.dp).clip(PlTheme.shapes.nothingHere).background(colors.well), contentAlignment = Alignment.Center) {
                PlIcon(PlIcons.boot, null, size = 20.dp, tint = colors.onSurfaceVariant)
            }
            Text("No Premier League minutes this season", style = PlTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
        }
    }
}

// ---- 5. Recent matches -----------------------------------------------------------------------------

private val rowDate = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

/**
 * A Recent matches row (64 dp): opponent crest 24 and "Fulham (H)", then "29 Nov · Started · 90 min · 1 goal";
 * the score home–away in scoreS (Principle 11) and the W/D/L pill for his side. A 4 dp result bar on the leading edge. Tap → Match (the crest
 * and score fly to its header).
 */
@Composable
internal fun RecentMatchRow(r: RecentRow, clubId: String, shape: Shape, modifier: Modifier = Modifier) {
    val nav = LocalNavigator.current
    val colors = PlTheme.colors
    val m = r.match
    val opp = m.opponentOf(clubId)
    val home = m.isHome(clubId)
    val bar = resultColor(m, clubId)
    val inv = r.inv
    val played = inv?.played ?: true
    val date = remember(m.kickoff) { rowDate.format(m.kickoff.atZone(Format.zone())) }
    Row(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card)
            .drawWithContent {
                drawContent()
                if (bar != null) drawRect(bar, size = Size(4.dp.toPx(), size.height))
            }
            .clickable(role = Role.Button, onClickLabel = "Open match") { nav.openMatch(m.id, from = FROM_RECENT) }
            .heightIn(min = 64.dp)
            .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
            .testTag("match-row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ClubCrest(
            opp.club, 24.dp, clickable = false, contentDescription = null,
            sharedKey = SharedKeys.matchCrest(m.id, home = !home, from = FROM_RECENT),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "${opp.club.shortName} (${if (home) "H" else "A"})",
                style = PlTheme.typography.titleSmall,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    listOfNotNull(date, inv?.let(PlayerCopy::recent)).joinToString(" · "),
                    style = PlTheme.typography.bodySmall,
                    color = if (played) colors.onSurfaceVariant else colors.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (inv != null) InvolvementGlyphs(inv, 11.dp)
                r.rating?.rating?.let { com.plbox.app.ui.match.RatingChip(it, star = false) }
            }
        }
        Spacer(Modifier.width(8.dp))
        Row(Modifier.sharedScoreBug(SharedKeys.scoreBug(m.id, FROM_RECENT)), verticalAlignment = Alignment.CenterVertically) {
            Text(PlayerCopy.score(m), style = PlType.scoreS, color = colors.onSurface)
        }
        Spacer(Modifier.width(10.dp))
        ResultPill(m, clubId)
    }
}

// ---- 6. Discipline ---------------------------------------------------------------------------------

/** Discipline (content.md 5.4 block 6): yellows with the BanWatch line, reds. Hidden when both are zero. */
@Composable
internal fun DisciplineCard(d: Discipline, club: Club?, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val yellows = PlayerCopy.yellows(d, club?.shortName)
    val reds = PlayerCopy.reds(d)
    if (yellows == null && reds == null) return
    PageCard(modifier.testTag("discipline")) {
        Eyebrow("Discipline")
        Spacer(Modifier.height(Space.s))
        yellows?.let { DisciplineLine(CardColour.Yellow, it) }
        if (yellows != null && reds != null) Spacer(Modifier.height(6.dp))
        reds?.let { DisciplineLine(CardColour.Red, it) }
        if (d.oneFromBan) {
            Spacer(Modifier.height(Space.s))
            Text("Five bookings by a club's 19th match, or ten by its 32nd, bring a ban.", style = PlTheme.typography.bodySmall, color = colors.caption)
        }
    }
}

@Composable
private fun DisciplineLine(kind: CardColour, text: String) {
    val colors = PlTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CardGlyph(kind, height = 16.dp)
        Text(text, style = PlTheme.typography.bodyMedium, color = colors.onSurface)
    }
}

// ---- 7. BioStrip ----------------------------------------------------------------------------------

private val bornFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/**
 * BioStrip (3.7): connected tiles, card fill, 4 dp gaps, outer radius 20, inner 6. Height ("178" + "cm"), foot,
 * joined (year; "On loan" when he is) and date of birth. Tiles without data are dropped; the rest stretch.
 */
@Composable
internal fun BioStrip(p: Player, modifier: Modifier = Modifier) {
    data class Tile(val label: String, val value: String, val unit: String? = null, val text: Boolean = false)
    val tiles = buildList {
        p.heightCm?.let { add(Tile("Height", "$it", "cm")) }
        p.foot?.takeIf { it.isNotBlank() }?.let { add(Tile("Foot", it.replaceFirstChar(Char::uppercase), text = true)) }
        p.joined?.let { add(Tile(if (p.onLoan) "On loan since" else "Joined", "${it.year}")) }
        p.birth?.let { add(Tile("Born", bornFormat.format(it), text = true)) }
    }
    if (tiles.isEmpty()) return
    val colors = PlTheme.colors
    Row(modifier.padding(horizontal = Space.screen).fillMaxWidth().testTag("bio-strip"), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        tiles.forEachIndexed { i, t ->
            Column(
                Modifier
                    .weight(if (t.label == "Born") 1.4f else 1f)
                    .height(72.dp)
                    .clip(rowShape(i, tiles.size))
                    .background(colors.card)
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        t.value,
                        style = if (t.text) PlTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold) else PlType.scoreM,
                        color = colors.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        autoSize = if (t.text) null else androidx.compose.foundation.text.TextAutoSize.StepBased(16.sp, 26.sp, 1.sp),
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    t.unit?.let { Text(it, style = PlTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 2.dp, bottom = 4.dp)) }
                }
                Text(t.label, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** Horizontal connected-group corners: outer 20 at the row's ends, inner 6 between tiles. */
private fun rowShape(i: Int, n: Int): Shape {
    val outer = Radii.tile
    val inner = Radii.groupInner
    return RoundedCornerShape(
        topStart = if (i == 0) outer else inner,
        bottomStart = if (i == 0) outer else inner,
        topEnd = if (i == n - 1) outer else inner,
        bottomEnd = if (i == n - 1) outer else inner,
    )
}

// ---- 8. Career -------------------------------------------------------------------------------------

/**
 * A Career row (3.7): crest 24 (a PL badge when the club is in the league now, else a Cookie9Sided well plate with
 * initials), club titleSmall and competition bodySmall, then "98 · 41" scoreS over the season span scoreXS.
 * PL clubs open their Club page.
 */
@Composable
internal fun CareerRowView(row: CareerRow, shape: Shape, modifier: Modifier = Modifier, from: String = FROM_CAREER, flag: String? = null) {
    val nav = LocalNavigator.current
    val colors = PlTheme.colors
    val club = row.clubId?.let { Clubs.get(it) }
    Row(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card)
            .then(if (club != null) Modifier.clickable(role = Role.Button, onClickLabel = "Open ${club.shortName}") { nav.openClub(club.id, from = from) } else Modifier)
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(if (club != null) "club-row" else "career-row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            club != null -> ClubCrest(club, 24.dp, clickable = false, contentDescription = null, sharedKey = SharedKeys.clubCrest(club.id, from))
            flag != null -> Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { com.plbox.app.ui.components.Flag(flag, width = 24.dp) }
            else -> InitialsPlate(row.name)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(row.name, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(row.competition, if (row.loan) "Loan" else null).joinToString(" · ")
            if (sub.isNotBlank()) Text(sub, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            if (row.apps != null) {
                Text(
                    "${row.apps} · ${row.goals ?: 0}",
                    style = PlType.scoreS,
                    color = colors.onSurface,
                    modifier = Modifier.semantics { contentDescription = "${row.apps} appearances, ${row.goals ?: 0} goals" },
                )
            }
            PlayerCopy.span(row.from, row.to, row.current)?.let {
                Text(it, style = PlType.scoreXS, color = if (row.current) colors.onSurface else colors.caption)
            }
        }
    }
}

@Composable
private fun InitialsPlate(name: String) {
    val colors = PlTheme.colors
    val initials = remember(name) {
        name.split(' ', '-').filter { w -> w.isNotBlank() && w.first().isLetter() }.let { words ->
            when {
                words.size >= 2 -> "${words[0].first()}${words[1].first()}"
                words.size == 1 -> words[0].take(2)
                else -> name.take(2)
            }
        }.uppercase()
    }
    Box(Modifier.size(28.dp).clip(PlTheme.shapes.club).background(colors.well), contentAlignment = Alignment.Center) {
        Text(initials, style = PlType.score2XS, color = colors.onSurfaceVariant)
    }
}
