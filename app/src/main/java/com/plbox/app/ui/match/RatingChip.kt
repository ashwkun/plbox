package com.plbox.app.ui.match

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plbox.app.data.ext.PlayerRating
import com.plbox.app.data.ext.RatingBand
import com.plbox.app.data.ext.RatingRules
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Space
import kotlin.math.cos
import kotlin.math.sin

/**
 * E1 rating chips (content.md "Fourth update"): one decimal on a pill in its band — ≥ 8.0 deep green (solid),
 * 7.0–7.9 green, 6.0–6.9 neutral, < 6.0 amber (tonal) — with a star for the match's top-rated player. [onPitch]
 * chips sit on the dark pitch in both themes and use the dark set.
 */
@Composable
internal fun RatingChip(rating: Double, star: Boolean, modifier: Modifier = Modifier, onPitch: Boolean = false, large: Boolean = false) {
    val dark = onPitch || PlTheme.colors.isDark
    val (bg, fg) = ratingColors(RatingRules.band(rating), dark)
    val text = RatingRules.format(rating)
    val h = if (large) 24.dp else 16.dp
    Row(
        modifier
            .height(h)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(start = if (star) 3.dp else 5.dp, end = 5.dp)
            .clearAndSetSemantics { contentDescription = if (star) "Rating $text, top rated" else "Rating $text" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (star) StarGlyph(fg, if (large) 14.dp else 10.dp)
        Text(
            text,
            style = if (large) PlType.score2XS.copy(fontSize = 15.sp, lineHeight = 15.sp) else PlType.score2XS.copy(fontSize = 11.sp, lineHeight = 11.sp),
            color = fg,
            maxLines = 1,
        )
    }
}

/** A five-point star, drawn (no emoji). */
@Composable
internal fun StarGlyph(color: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val cx = this.size.width / 2
        val cy = this.size.height / 2
        val outer = this.size.minDimension / 2
        val inner = outer * 0.45f
        val p = Path()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outer else inner
            val a = Math.toRadians(-90.0 + i * 36.0)
            val x = cx + (r * cos(a)).toFloat()
            val y = cy + (r * sin(a)).toFloat() + outer * 0.06f
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        drawPath(p, color)
    }
}

/** Band colours: deep green solid, the others tonal; the dark set for dark surfaces and the pitch. */
internal fun ratingColors(band: RatingBand, dark: Boolean): Pair<Color, Color> = if (dark) when (band) {
    RatingBand.DeepGreen -> Color(0xFF3CCB7F) to Color(0xFF04210F)
    RatingBand.Green -> Color(0xFF1F5A3A) to Color(0xFFB4F2CC)
    RatingBand.Neutral -> Color(0xFF45404F) to Color(0xFFEDE8F3)
    RatingBand.Amber -> Color(0xFF5C430A) to Color(0xFFFFD98A)
} else when (band) {
    RatingBand.DeepGreen -> Color(0xFF0D6A38) to Color.White
    RatingBand.Green -> Color(0xFFD5F2E0) to Color(0xFF0B4F2A)
    RatingBand.Neutral -> Color(0xFFE8E2F0) to Color(0xFF3B3645)
    RatingBand.Amber -> Color(0xFFFFE7B0) to Color(0xFF6B4500)
}

/** A player's chip from the match's ratings (LocalMatchExtras), or nothing. */
@Composable
internal fun RatingChipFor(playerId: String?, modifier: Modifier = Modifier, onPitch: Boolean = false) {
    val r = LocalMatchExtras.current.ratings ?: return
    val p: PlayerRating = r[playerId] ?: return
    RatingChip(p.rating!!, r.isStarred(playerId), modifier, onPitch = onPitch)
}

/** The caption under the pitch: "Live ratings · 365Scores" (S4–S6) / "Ratings · 365Scores" (S7+). */
@Composable
internal fun RatingsCaption(modifier: Modifier = Modifier) {
    val r = LocalMatchExtras.current.ratings ?: return
    val colors = PlTheme.colors
    Row(
        modifier.fillMaxWidth().heightIn(min = 32.dp).padding(horizontal = Space.screen + 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (r.starred.isNotEmpty()) {
            StarGlyph(colors.onSurfaceVariant, 12.dp)
            Spacer(Modifier.width(4.dp))
            Text("Top rated", style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Text("  ·  ", style = PlTheme.typography.labelMedium, color = colors.caption)
        }
        Text(r.caption, style = PlTheme.typography.labelMedium, color = colors.caption)
    }
}
