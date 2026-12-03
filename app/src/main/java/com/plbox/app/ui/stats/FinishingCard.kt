package com.plbox.app.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.plbox.app.data.FinishingRow
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.rememberReveal
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import kotlin.math.abs
import kotlin.math.max

/**
 * The Finishing card (design.md 3.4, Goals and xG chips only): "Goals against xG", 20 rows of 28 dp — crest 16 +
 * abbr (score2XS), a diverging bar from a centre axis (goals − xG; right in win colour, left in loss colour, at most
 * 120 dp each way) and the value "+2.1" in scoreXS at the bar's end. Bars grow from the axis once per visit.
 */
@Composable
fun FinishingCard(rows: List<FinishingRow>, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val maxAbs = remember(rows) { rows.maxOfOrNull { abs(it.diff) }?.takeIf { it > 0.0 } ?: 1.0 }
    val measurer = rememberTextMeasurer()
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(colors.card, RoundedCornerShape(Radii.card))
            .padding(16.dp),
    ) {
        Text("Goals against xG", style = PlTheme.typography.titleMedium, color = colors.onSurface)
        Text(
            "Right of the line: more goals than xG. Left: fewer.",
            style = PlTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
        )
        rows.forEachIndexed { i, r ->
            FinishingLine(r, maxAbs, i, measurer)
        }
    }
}

@Composable
private fun FinishingLine(r: FinishingRow, maxAbs: Double, index: Int, measurer: TextMeasurer) {
    val colors = PlTheme.colors
    val reveal = rememberReveal(index * 15)
    val text = Format.signed(r.diff, 1)
    val win = colors.win
    val loss = colors.loss
    val label = colors.onSurface
    val axis = colors.outlineVariant
    val style = PlType.scoreXS
    Row(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "${r.club.name}: ${Format.thousands(r.goals.toInt())} goals from ${Format.xgSeason(r.xg)} xG, $text"
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ClubCrest(r.club, 16.dp, clickable = false, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text(r.club.abbr, style = PlType.score2XS, color = colors.onSurfaceVariant, modifier = Modifier.width(32.dp).clearAndSetSemantics { })
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val half = minOf(120.dp, maxWidth / 2 - 44.dp) // room for "−8.2" past the longest bar
            Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
                val cx = size.width / 2f
                drawRect(axis, topLeft = Offset(cx - 0.5.dp.toPx(), 0f), size = Size(1.dp.toPx(), size.height))
                val w = (abs(r.diff) / maxAbs).toFloat() * half.toPx() * reveal.value
                val h = 10.dp.toPx()
                val top = (size.height - h) / 2f
                val positive = r.diff >= 0
                if (w > 0.5f) {
                    drawRoundRect(
                        if (positive) win else loss,
                        topLeft = Offset(if (positive) cx else cx - w, top),
                        size = Size(max(w, h / 2), h),
                        cornerRadius = CornerRadius(h / 2),
                    )
                }
                val layout = measurer.measure(text, style.copy(color = label))
                val gap = 6.dp.toPx()
                val x = if (positive) cx + w + gap else cx - w - gap - layout.size.width
                drawText(layout, topLeft = Offset(x, (size.height - layout.size.height) / 2f), alpha = reveal.value)
            }
        }
    }
}
