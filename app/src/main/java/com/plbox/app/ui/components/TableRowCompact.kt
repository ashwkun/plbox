package com.plbox.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.model.Club
import com.plbox.app.model.Result
import com.plbox.app.ui.Format
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType

/** Column widths shared by [TableRowCompact] and [TableHeaderRow], so headers line up with every table. */
object TableRowDefaults {
    val Height = 52.dp
    val ZoneW = 4.dp
    val PosW = 24.dp
    val MoveW = 30.dp
    val PW = 24.dp
    val GdW = 36.dp
    val PtsW = 36.dp
    val EndPad = 12.dp
    val StartPad = 8.dp
}

/** "▲3" (win colour), "▼1" (loss colour), "•" (draw colour, no change) or nothing (null). */
@Composable
fun MovementMark(movement: Int?, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        when {
            movement == null -> Unit
            movement == 0 -> Text("•", style = PlType.score2XS, color = colors.draw)
            movement > 0 -> Text("▲$movement", style = PlType.score2XS, color = colors.win, maxLines = 1, softWrap = false)
            else -> Text("▼${-movement}", style = PlType.score2XS, color = colors.loss, maxLines = 1, softWrap = false)
        }
    }
}

/** Parses a "▲2" / "▼1" / "" arrow string into a movement (null when empty). */
fun movementOf(arrow: String): Int? = when {
    arrow.startsWith("▲") -> arrow.drop(1).trim().toIntOrNull()
    arrow.startsWith("▼") -> arrow.drop(1).trim().toIntOrNull()?.let { -it }
    else -> null
}

/**
 * The one compact table row (design.md 3.3, A18), 52 dp by default: [position] (a volt Sunny badge for the
 * [leader]), the movement inline ("▲3" win, "▼1" loss, "•" draw colour for no change), crest 24, the name over
 * 16 dp form pills (or [under]: a live chip, a Home/Away record), then P and GD as captions and Pts in scoreM.
 * A followed club's row is tinted followTint with a 3 dp data-colour edge bar (unless [decorate] is false, when the
 * caller draws the background: the Table's expandable row). [zone] draws the 4 dp zone bar at the start.
 */
@Composable
fun TableRowCompact(
    position: String,
    club: Club,
    movement: Int?,
    played: Int,
    goalDifference: Int,
    points: Int,
    modifier: Modifier = Modifier,
    height: Dp = TableRowDefaults.Height,
    form: List<Result> = emptyList(),
    followed: Boolean = false,
    decorate: Boolean = true,
    leader: Boolean = false,
    zone: Color? = null,
    crestKey: Any? = null,
    crestFrom: String? = null,
    crestClickable: Boolean = false,
    nameTrailing: (@Composable () -> Unit)? = null,
    under: (@Composable () -> Unit)? = null,
) {
    val colors = PlTheme.colors
    val bg = if (followed) colors.followTint else colors.card
    val edge = if (followed && decorate) ClubColors.dataColor(club.palette, bg, colors.isDark) else null
    Row(
        modifier
            .fillMaxWidth()
            .height(height)
            .then(
                if (decorate) Modifier.background(bg).drawBehind { edge?.let { drawRect(it, Offset.Zero, Size(3.dp.toPx(), size.height)) } }
                else Modifier,
            )
            .padding(start = TableRowDefaults.StartPad, end = TableRowDefaults.EndPad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (zone != null) {
            Box(Modifier.size(TableRowDefaults.ZoneW, 28.dp).clip(RoundedCornerShape(2.dp)).background(zone))
            Spacer(Modifier.width(6.dp))
        } else Spacer(Modifier.width(TableRowDefaults.ZoneW + 6.dp))
        Box(Modifier.width(TableRowDefaults.PosW), contentAlignment = Alignment.Center) {
            if (leader) {
                Box(Modifier.requiredSize(28.dp).background(colors.volt, PlTheme.shapes.numberOne), contentAlignment = Alignment.Center) {
                    Text(position, style = PlType.scoreXS, color = colors.onVolt)
                }
            } else {
                Text(position, style = PlType.scoreXS, color = colors.onSurface, maxLines = 1, softWrap = false)
            }
        }
        MovementMark(movement, Modifier.width(TableRowDefaults.MoveW).padding(start = 4.dp))
        ClubCrest(club, 24.dp, clickable = crestClickable, sharedKey = crestKey, sharedFrom = crestFrom)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AutoName(
                    club.shortName,
                    Modifier.weight(1f, fill = false),
                    style = PlTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                )
                nameTrailing?.invoke()
            }
            when {
                under != null -> under()
                form.isNotEmpty() -> FormPills(form, size = 16.dp, modifier = Modifier.padding(start = 0.dp))
            }
        }
        // The token table never puts caption on followTint (A20): P and GD read onSurfaceVariant on a followed row.
        val figure = if (followed) colors.onSurfaceVariant else colors.caption
        Text("$played", style = PlType.scoreXS, color = figure, textAlign = TextAlign.End, modifier = Modifier.width(TableRowDefaults.PW))
        Text(
            Format.signed(goalDifference), style = PlType.scoreXS, color = figure, textAlign = TextAlign.End,
            modifier = Modifier.width(TableRowDefaults.GdW),
        )
        Box(Modifier.width(TableRowDefaults.PtsW), contentAlignment = Alignment.CenterEnd) {
            RollingNumber(points, PlType.scoreM, color = colors.onSurface)
        }
    }
}

/** The column header over [TableRowCompact] rows: "#", "Club", P, GD, Pts in labelSmall captions. */
@Composable
fun TableHeaderRow(modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val style = PlTheme.typography.labelSmall
    Row(
        modifier.fillMaxWidth().padding(start = TableRowDefaults.StartPad, end = TableRowDefaults.EndPad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(TableRowDefaults.ZoneW + 6.dp))
        Text("#", style = style, color = colors.caption, modifier = Modifier.width(TableRowDefaults.PosW), textAlign = TextAlign.Center)
        Spacer(Modifier.width(TableRowDefaults.MoveW))
        Text("Club", style = style, color = colors.caption, modifier = Modifier.weight(1f))
        Text("P", style = style, color = colors.caption, modifier = Modifier.width(TableRowDefaults.PW), textAlign = TextAlign.End)
        Text("GD", style = style, color = colors.caption, modifier = Modifier.width(TableRowDefaults.GdW), textAlign = TextAlign.End)
        Text("Pts", style = style, color = colors.caption, modifier = Modifier.width(TableRowDefaults.PtsW), textAlign = TextAlign.End)
    }
}
