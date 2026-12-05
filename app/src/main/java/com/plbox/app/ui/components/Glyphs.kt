package com.plbox.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.model.EventKind
import com.plbox.app.ui.theme.PlTheme

/**
 * Icons and custom glyphs (design.md 1.8). Material Symbols Rounded drawables live in res/drawable as
 * `ic_<name>.xml` (`_fill` for FILL 1); custom vectors: `ic_goal` (ball), `ic_gloves` (clean sheet),
 * `ic_boot` (assist). Cards and sub arrows are drawn here so they pick up the theme colours.
 */
object PlIcons {
    val today = R.drawable.ic_today
    val notifications = R.drawable.ic_notifications
    val notificationsActive = R.drawable.ic_notifications_active
    val notificationsOff = R.drawable.ic_notifications_off
    val search = R.drawable.ic_search
    val back = R.drawable.ic_arrow_back
    val share = R.drawable.ic_share
    val openInNew = R.drawable.ic_open_in_new
    val stadium = R.drawable.ic_stadium
    val referee = R.drawable.ic_sports
    val schedule = R.drawable.ic_schedule
    val trophy = R.drawable.ic_emoji_events
    val play = R.drawable.ic_play_arrow
    val history = R.drawable.ic_history
    val close = R.drawable.ic_close
    val chevronRight = R.drawable.ic_chevron_right
    val refresh = R.drawable.ic_refresh
    val offline = R.drawable.ic_cloud_off
    val error = R.drawable.ic_error
    val ball = R.drawable.ic_goal
    val gloves = R.drawable.ic_gloves
    val boot = R.drawable.ic_boot
    val person = R.drawable.ic_person
}

/** A 24 dp (bars) or 20 dp (inline) icon from a drawable, tinted with `LocalContentColor`. */
@Composable
fun PlIcon(
    @DrawableRes res: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = LocalContentColor.current,
) {
    Icon(painterResource(res), contentDescription, modifier.size(size), tint = tint)
}

enum class CardColour { Yellow, Red, SecondYellow }

fun EventKind.cardColour(): CardColour? = when (this) {
    EventKind.YellowCard -> CardColour.Yellow
    EventKind.RedCard -> CardColour.Red
    EventKind.SecondYellow -> CardColour.SecondYellow
    else -> null
}

/**
 * A booking card, 10 × 14 dp at [height] 14 with 2 dp corners (scaled with [height]). Yellow carries a 1 dp
 * #8A6E00 stroke; a second yellow is a yellow behind a red, offset 3 dp.
 */
@Composable
fun CardGlyph(kind: CardColour, modifier: Modifier = Modifier, height: Dp = 14.dp, contentDescription: String? = null) {
    val colors = PlTheme.colors
    val w = height * (10f / 14f)
    val extra = if (kind == CardColour.SecondYellow) height * (3f / 14f) else 0.dp
    Canvas(
        modifier
            .size(w + extra, height + extra)
            .clearAndSetSemantics {
                this.contentDescription = contentDescription ?: when (kind) {
                    CardColour.Yellow -> "Yellow card"
                    CardColour.Red -> "Red card"
                    CardColour.SecondYellow -> "Second yellow card"
                }
            },
    ) {
        val cw = w.toPx()
        val ch = height.toPx()
        val r = CornerRadius(2.dp.toPx() * (height / 14.dp))
        fun yellow(at: Offset) {
            drawRoundRect(colors.yellowCard, at, Size(cw, ch), r)
            val s = 1.dp.toPx()
            drawRoundRect(colors.yellowCardStroke, Offset(at.x + s / 2, at.y + s / 2), Size(cw - s, ch - s), r, style = Stroke(s))
        }
        when (kind) {
            CardColour.Yellow -> yellow(Offset.Zero)
            CardColour.Red -> drawRoundRect(colors.redCard, Offset.Zero, Size(cw, ch), r)
            CardColour.SecondYellow -> {
                yellow(Offset.Zero)
                val o = extra.toPx()
                drawRoundRect(colors.redCard, Offset(o, o), Size(cw, ch), r)
            }
        }
    }
}

/** Sub on (win-coloured up arrow) or sub off (loss-coloured down arrow), on the 24 dp grid with 2 dp strokes. */
@Composable
fun SubGlyph(on: Boolean, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    val colors = PlTheme.colors
    val c = if (on) colors.win else colors.loss
    Canvas(modifier.size(size).clearAndSetSemantics { contentDescription = if (on) "On" else "Off" }) {
        val u = this.size.width / 24f
        val stroke = Stroke(2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            if (on) {
                moveTo(12f * u, 19f * u); lineTo(12f * u, 5f * u)
                moveTo(6f * u, 11f * u); lineTo(12f * u, 5f * u); lineTo(18f * u, 11f * u)
            } else {
                moveTo(12f * u, 5f * u); lineTo(12f * u, 19f * u)
                moveTo(6f * u, 13f * u); lineTo(12f * u, 19f * u); lineTo(18f * u, 13f * u)
            }
        }
        drawPath(p, c, style = stroke)
    }
}

/** The ball (goal) glyph. */
@Composable
fun BallGlyph(modifier: Modifier = Modifier, size: Dp = 16.dp, tint: Color = LocalContentColor.current, contentDescription: String? = "Goal") {
    PlIcon(PlIcons.ball, contentDescription, modifier, size, tint)
}

/** The red-card glyph used under names in match rows: 8 × 11 dp. */
@Composable
fun RedCardMark(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    Row(
        modifier.clearAndSetSemantics { contentDescription = if (count == 1) "1 red card" else "$count red cards" },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(count.coerceAtMost(3)) { CardGlyph(CardColour.Red, height = 11.dp, contentDescription = "") }
    }
}
