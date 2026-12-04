package com.plbox.app.ui.club

import com.plbox.app.ui.components.pageEntrance
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.data.TableLine
import com.plbox.app.model.AppClock
import com.plbox.app.model.Club
import com.plbox.app.model.Images
import com.plbox.app.model.Match
import com.plbox.app.model.NewsItem
import com.plbox.app.model.NewsKind
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.CountUpNumber
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.LiveDot
import com.plbox.app.ui.components.NewsImage
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.rememberReveal
import com.plbox.app.ui.components.result
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.news.rememberNewsOpener
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space

/*
 * Parts shared by the Club and Player pages: cards, tiles, news rows, the form strip and the club-centred table.
 */

/** The page's local first-load entrance (16 dp rise, 40 ms steps, the first 8, once, after the page settles). */
@Composable
fun Modifier.entrance(index: Int): Modifier = pageEntrance(index)

/** A page card: card fill, radius 28, padding 16. */
@Composable
fun PageCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(Radii.card),
    padding: Dp = Space.cardPadding,
    container: Color = PlTheme.colors.card,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .clip(shape)
            .background(container)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier, color: Color = PlTheme.colors.onSurfaceVariant) {
    Text(text, style = PlTheme.typography.labelMedium, color = color, modifier = modifier, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** One supporting line on a card (bodyMedium); [strong] for the line that carries the answer. */
@Composable
fun CardLine(text: String, modifier: Modifier = Modifier, strong: Boolean = false, color: Color = if (strong) PlTheme.colors.onSurface else PlTheme.colors.onSurfaceVariant) {
    // A TableImpact line ("Up to 8th ▲3 · 19 pts") colours its arrow win/loss (A31); other lines have none.
    com.plbox.app.ui.components.TableImpactText(
        text,
        style = if (strong) PlTheme.typography.titleSmall else PlTheme.typography.bodyMedium,
        color = color,
        modifier = modifier,
    )
}

/** Rank chip (3.6): "3rd" scoreXS on a chip, or a volt Sunny 24 dp when 1st. */
@Composable
fun RankBadge(rank: Int, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    if (rank == 1) {
        Box(modifier.size(28.dp).clip(PlTheme.shapes.numberOne).background(colors.volt).semantics { contentDescription = "1st in the league" }, contentAlignment = Alignment.Center) {
            Text("1st", style = PlType.score2XS, color = colors.onVolt)
        }
    } else {
        Box(
            modifier.height(22.dp).clip(RoundedCornerShape(50)).background(colors.chip).padding(horizontal = 8.dp)
                .semantics { contentDescription = "${Format.ordinal(rank)} in the league" },
            contentAlignment = Alignment.Center,
        ) {
            Text(Format.ordinal(rank), style = PlType.scoreXS, color = colors.onSurface)
        }
    }
}

/**
 * StatTile (3.6): a value in scoreL counting up on first reveal, a bodySmall label, an optional rank chip at the
 * top-right and a sub-value.
 */
@Composable
fun StatTile(
    value: Double,
    label: String,
    modifier: Modifier = Modifier,
    format: (Double) -> String = { it.toInt().toString() },
    rank: Int? = null,
    sub: String? = null,
    container: Color = PlTheme.colors.card,
    valueStyle: androidx.compose.ui.text.TextStyle = PlType.scoreL,
) {
    val colors = PlTheme.colors
    Box(modifier.clip(RoundedCornerShape(Radii.tile)).background(container).padding(12.dp)) {
        Column(Modifier.align(Alignment.BottomStart)) {
            CountUpNumber(value, valueStyle, color = colors.onSurface, format = format)
            Text(label, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
            if (sub != null) Text(sub, style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1)
        }
        if (rank != null) RankBadge(rank, Modifier.align(Alignment.TopEnd))
    }
}

/** The video play medallion (design 1.6): ink Cookie9Sided with a volt play arrow. */
@Composable
fun PlayMedallion(size: Dp = 32.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(PlTheme.shapes.club).background(PlTheme.colors.ink), contentAlignment = Alignment.Center) {
        PlIcon(PlIcons.play, "Video", size = size * 0.55f, tint = PlTheme.colors.volt)
    }
}

/**
 * NewsRow (design 1.6, 108 dp when it has a photo): title titleSmall (3 lines), meta labelSmall ("3 h ago" or
 * "Video · 1:39"), thumbnail 112 × 84 radius 16 on the right with the play medallion on videos. Items without a
 * photo are text-only rows. Taps open the story at its source.
 */
@Composable
fun NewsRow(item: NewsItem, shape: Shape, modifier: Modifier = Modifier, label: String? = null, now: java.time.Instant = AppClock.now()) {
    val colors = PlTheme.colors
    val open = com.plbox.app.ui.news.rememberNewsOpenerFrom()
    // E6: a video with a stream plays in-app, expanding from this still.
    val from = if (item.streamUrl != null) "club-news" else null
    Row(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card)
            .clickable(onClickLabel = if (from != null) "Play" else "Read") { open(item, from) }
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (label != null) Text(label, style = PlTheme.typography.labelSmall, color = colors.primary, fontWeight = FontWeight.Bold)
            Text(item.title, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
            val meta = buildString {
                append(Format.ago(item.published, now))
                if (item.kind == NewsKind.Video) {
                    append(" · Video")
                    item.durationSeconds?.takeIf { it > 0 }?.let { append(" · ${it / 60}:${"%02d".format(it % 60)}") }
                }
            }
            Text(meta, style = PlTheme.typography.labelSmall, color = colors.caption)
        }
        if (item.image != null) {
            Box(Modifier.width(112.dp).height(84.dp), contentAlignment = Alignment.Center) {
                NewsImage(
                    if (from != null) item.image else Images.sized(item.image, 320), Modifier.width(112.dp).height(84.dp), aspect = 4f / 3f,
                    shape = RoundedCornerShape(Radii.thumbnail),
                    requestWidth = if (from != null) com.plbox.app.ui.media.MediaOverlayState.VIDEO_POSTER_PX else 320,
                    sharedKey = com.plbox.app.ui.media.MediaKeys.video(item.id, from),
                )
                if (item.kind == NewsKind.Video) PlayMedallion(32.dp)
            }
        } else if (item.kind == NewsKind.Video) {
            PlayMedallion(40.dp)
        }
    }
}

/** A 4 dp W/D/L colour for [match] from [clubId]'s side; null for unplayed matches. */
@Composable
fun resultColor(match: Match, clubId: String): Color? = match.resultFor(clubId)?.let { PlTheme.colors.result(it) }

/**
 * FormStrip (3.6): five FormTiles 68 × 88, newest on the right. Each: a 4 dp W/D/L top bar, the opponent crest 28,
 * the score home–away (Principle 11) and "A · L" (our venue and result, for perspective). Tap opens the match.
 */
@Composable
fun FormStrip(matches: List<Match>, clubId: String, modifier: Modifier = Modifier, from: String = "club-form") {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    Row(modifier.padding(horizontal = Space.screen).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        matches.forEachIndexed { i, m ->
            val opp = m.opponentOf(clubId).club
            val home = m.isHome(clubId)
            val bar = resultColor(m, clubId) ?: colors.chip
            val r = m.resultFor(clubId)
            Column(
                Modifier
                    .weight(1f)
                    .height(88.dp)
                    .entrance(i)
                    .clip(RoundedCornerShape(Radii.smallTile))
                    .background(colors.card)
                    .clickable { nav.openMatch(m.id, from = from) }
                    .testTag("match-row")
                    .semantics { contentDescription = formDescription(m, clubId) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.fillMaxWidth().height(4.dp).background(bar))
                Spacer(Modifier.height(8.dp))
                ClubCrest(opp, 28.dp, clickable = false, contentDescription = null, sharedKey = SharedKeys.matchCrest(m.id, home = !home, from = from))
                Spacer(Modifier.height(4.dp))
                Text(ClubCopy.score(m), style = PlType.scoreS, color = colors.onSurface)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (home) "H · " else "A · ", style = PlTheme.typography.labelSmall, color = colors.caption)
                    if (r != null) Text(r.letter, style = PlTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = colors.result(r))
                }
            }
        }
        repeat(5 - matches.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** "Leeds 1–0 Spurs, away, defeat": the score home–away, then our venue and result. */
fun formDescription(m: Match, clubId: String): String {
    val word = when (m.resultFor(clubId)) {
        com.plbox.app.model.Result.Win -> "win"
        com.plbox.app.model.Result.Draw -> "draw"
        com.plbox.app.model.Result.Loss -> "defeat"
        null -> null
    }
    return listOfNotNull("${m.home.club.shortName} ${ClubCopy.score(m)} ${m.away.club.shortName}", if (m.isHome(clubId)) "home" else "away", word).joinToString(", ")
}

/**
 * The club-centred table (Table ±2): position, crest, name, played, GD, points; movement arrows against the shown
 * reference; the club's row highlighted; live clubs marked. Tap opens the Table.
 */
@Composable
fun TableWindow(rows: List<TableRowView>, clubId: String, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    Column(modifier.padding(horizontal = Space.screen).fillMaxWidth().clip(RoundedCornerShape(Radii.groupOuter)).background(colors.card).clickable { nav.openTable() }) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
            Spacer(Modifier.width(24.dp + 36.dp + 24.dp + 12.dp))
            Text("Club", style = PlTheme.typography.labelSmall, color = colors.caption, modifier = Modifier.weight(1f))
            HeaderCell("P"); HeaderCell("GD"); HeaderCell("Pts", 40.dp)
        }
        rows.forEachIndexed { i, r -> TableWindowRow(r, r.line.club.id == clubId, Modifier.entrance(i)) }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun RowScope.HeaderCell(text: String, width: Dp = 36.dp) {
    Text(text, style = PlTheme.typography.labelSmall, color = PlTheme.colors.caption, textAlign = TextAlign.End, modifier = Modifier.width(width))
}

/**
 * One row of Table ±2 in the shared row style (the Match centre's and Today's T): 52 dp, a 3 dp edge bar in the
 * club's data colour on the follow tint for our row, position, the inline move ("▲3" / "▼1" in win / loss, "•" in
 * draw for no change), crest, name, P and GD as captions, Pts in scoreM.
 */
@Composable
private fun TableWindowRow(r: TableRowView, mine: Boolean, modifier: Modifier) {
    val colors = PlTheme.colors
    val l: TableLine = r.line
    val bg by androidx.compose.animation.animateColorAsState(if (mine) colors.followTint else Color.Transparent, PlTheme.motion.defaultEffectsSpec(), label = "mine")
    val edge = com.plbox.app.ui.theme.ClubColors.dataColor(l.club.palette, colors.followTint, colors.isDark)
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(Radii.smallTile))
            .background(bg)
            .then(if (mine) Modifier.drawBehind { drawRect(edge, size = Size(3.dp.toPx(), size.height)) } else Modifier)
            .height(52.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(l.position.toString(), style = PlType.scoreXS, color = colors.onSurface, textAlign = TextAlign.End, modifier = Modifier.width(24.dp))
        Box(Modifier.width(36.dp).padding(start = 6.dp), contentAlignment = Alignment.CenterStart) { MoveMark(r.move, still = true) }
        ClubCrest(l.club, 24.dp, clickable = false, contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(l.club.shortName, style = if (mine) PlTheme.typography.titleSmall else PlTheme.typography.bodyMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (r.live) LiveDot(size = 6.dp)
        }
        Cell(l.played.toString(), mine)
        Cell(Format.signed(l.goalDifference), mine)
        Text(l.points.toString(), style = PlType.scoreM, color = colors.onSurface, textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
    }
}

@Composable
private fun RowScope.Cell(text: String, mine: Boolean) {
    Text(
        text,
        style = PlTheme.typography.labelMedium,
        // Captions never sit on the follow tint (Color.kt): onSurfaceVariant there.
        color = if (mine) PlTheme.colors.onSurfaceVariant else PlTheme.colors.caption,
        textAlign = TextAlign.End,
        modifier = Modifier.width(36.dp),
    )
}

/** ▲2 / ▼1 in win/loss colours; with [still], "•" in the draw colour when unmoved, else nothing. */
@Composable
fun MoveMark(move: Int, modifier: Modifier = Modifier, still: Boolean = false) {
    val colors = PlTheme.colors
    if (move == 0) {
        if (still) Text("•", style = PlType.score2XS, color = colors.draw, modifier = modifier)
        return
    }
    Text(
        if (move > 0) "▲$move" else "▼${-move}",
        style = PlType.score2XS,
        color = if (move > 0) colors.win else colors.loss,
        modifier = modifier,
    )
}

/** All-time H2H bar (3.6): three segments in the clubs' data colours and draw grey, counts above. */
@Composable
fun H2hBar(homeWins: Int, draws: Int, awayWins: Int, homeColor: Color, awayColor: Color, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val total = (homeWins + draws + awayWins).coerceAtLeast(1)
    val reveal by rememberReveal(120)
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Text("$homeWins", style = PlType.scoreXS, color = colors.onSurface)
            Spacer(Modifier.weight(1f))
            Text("$draws drawn", style = PlTheme.typography.labelSmall, color = colors.caption)
            Spacer(Modifier.weight(1f))
            Text("$awayWins", style = PlType.scoreXS, color = colors.onSurface)
        }
        Spacer(Modifier.height(4.dp))
        val draw = colors.draw
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            val gap = 2.dp.toPx()
            val w = size.width - gap * 2
            val r = CornerRadius(size.height / 2)
            val hw = w * homeWins / total * reveal
            val dw = w * draws / total * reveal
            val aw = w * awayWins / total * reveal
            // Grows from the centre and always spans the full width once revealed.
            val start = (size.width - (hw + dw + aw + gap * 2)) / 2f
            if (hw > 0) drawRoundRect(homeColor, Offset(start, 0f), Size(hw, size.height), r)
            if (dw > 0) drawRoundRect(draw, Offset(start + hw + gap, 0f), Size(dw, size.height), r)
            if (aw > 0) drawRoundRect(awayColor, Offset(start + hw + dw + gap * 2, 0f), Size(aw, size.height), r)
        }
    }
}

/** A small result pill (W/D/L) in the result colours. */
@Composable
fun ResultPill(match: Match, clubId: String, modifier: Modifier = Modifier) {
    val r = match.resultFor(clubId) ?: return
    Box(modifier.size(22.dp).clip(PlTheme.shapes.result).background(PlTheme.colors.result(r)), contentAlignment = Alignment.Center) {
        Text(r.letter, style = PlTheme.typography.labelMedium, color = PlTheme.colors.onResult, fontWeight = FontWeight.Bold)
    }
}

/** A crest-led one-line club link: crest 24 on a plate + short name. */
@Composable
fun ClubChip(club: Club, color: Color, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Row(
        modifier.then(if (onClick != null) Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick) else Modifier).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ClubCrest(club, 24.dp, plate = CrestPlate.Club, reservePlate = true, clickable = false, contentDescription = null)
        Text(club.shortName, style = PlTheme.typography.labelLarge, color = color)
    }
}

/** A grow-in fraction for bars and charts, with a stable state read. */
@Composable
fun animatedFraction(target: Float, label: String): Float {
    val v by animateFloatAsState(target, PlTheme.motion.defaultSpatialSpec(), label = label)
    return v
}

/** Remembers a derived value for [key] without recomputing in composition. */
@Composable
inline fun <K, T> rememberFor(key: K, crossinline calc: () -> T): T = remember(key) { calc() }
