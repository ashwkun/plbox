package com.plbox.app.ui.alerts

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.live.LiveUpdateModel
import com.plbox.app.live.MatchNotifier
import com.plbox.app.model.Club
import com.plbox.app.model.Clubs
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.rememberReducedMotion

private val Brand = Color(MatchNotifier.BRAND)
private val SecondHalf = Color(MatchNotifier.SECOND_HALF)
private val RedPoint = Color(MatchNotifier.RED)

/**
 * NotificationPreview (design.md 3.10 item 5, 4.4): a Compose replica of the Live Update [model] as
 * [com.plbox.app.live.LiveUpdates] words it for the main club's real match — app header with the subText and the
 * status-bar chip, title, text, the two-segment bar with crests at its ends, goal points and the ball tracker,
 * and the two actions. Nothing here is clickable; it only shows what the pin will look like. Values animate when
 * a poll changes them (chip and lines roll, the bar fills), and sit still with reduced motion.
 */
@Composable
fun NotificationPreview(model: LiveUpdateModel, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val home = Clubs.get(model.homeClub)
    val away = Clubs.get(model.awayClub)
    val chip = model.chip ?: model.countdownTo?.let { Format.time(it) }
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.thumbnail))
            .background(colors.well)
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)
            .clearAndSetSemantics {
                contentDescription = "Live Update preview: ${model.title}. ${model.text}." + (chip?.let { " Status bar shows $it." } ?: "")
            },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(18.dp).background(Brand, CircleShape), contentAlignment = Alignment.Center) {
                PlIcon(R.drawable.ic_notification, null, size = 12.dp, tint = Color.White)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "ninety · ${model.subText}",
                style = PlTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (chip != null) {
                Spacer(Modifier.width(8.dp))
                StatusChip(chip)
            }
        }
        Spacer(Modifier.height(8.dp))
        Rolling(model.title) { Text(it, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1) }
        Rolling(model.text) {
            Text(it, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PreviewCrest(home)
            Spacer(Modifier.width(8.dp))
            LiveBar(model, home, away, Modifier.weight(1f).height(24.dp))
            Spacer(Modifier.width(8.dp))
            PreviewCrest(away)
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Text("Mute until full time", style = PlTheme.typography.labelMedium, color = colors.primary)
            Text("Unpin", style = PlTheme.typography.labelMedium, color = colors.primary)
        }
    }
}

@Composable
private fun PreviewCrest(club: Club) = ClubCrest(club, 24.dp, clickable = false, contentDescription = null)

/** The status-bar chip: the ball and the short critical text ("16:30", "0–1", "HT 0–1") on the brand purple. */
@Composable
private fun StatusChip(text: String) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(Brand)
            .padding(start = 6.dp, end = 8.dp, top = 2.dp, bottom = 2.dp)
            .semantics { },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlIcon(R.drawable.ic_notification, null, size = 12.dp, tint = Color.White)
        Spacer(Modifier.width(4.dp))
        Rolling(text) { Text(it, style = PlType.score2XS, color = Color.White, maxLines = 1) }
    }
}

/** A value that rolls up when it changes (fastSpatial in, fastEffects out); a cut with reduced motion. */
@Composable
private fun Rolling(value: String, content: @Composable (String) -> Unit) {
    val reduced = rememberReducedMotion()
    val spatial = PlTheme.motion.fastSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    val effects = PlTheme.motion.fastEffectsSpec<Float>()
    AnimatedContent(
        targetState = value,
        transitionSpec = {
            if (reduced) {
                ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)
            } else {
                (slideInVertically(spatial) { it / 2 } + fadeIn(effects)) togetherWith
                    (slideOutVertically(spatial) { -it / 2 } + fadeOut(effects)) using SizeTransform(clip = false)
            }
        },
        label = "rolling",
    ) { content(it) }
}

/**
 * The ProgressStyle bar: two segments (first half in the brand purple, second in the lighter purple) sized by
 * their minutes with a 4 dp gap, filled up to the progress and faded beyond it (`setStyledByProgress`); points
 * for goals in the scorer's data colour (reds in card red) with a ring of the background; the ball tracker on a
 * brand circle once the match is under way. The fill animates to a new progress.
 */
@Composable
private fun LiveBar(model: LiveUpdateModel, home: Club, away: Club, modifier: Modifier) {
    val colors = PlTheme.colors
    val reduced = rememberReducedMotion()
    val bg = colors.well
    val (homeColour, awayColour) = remember(home, away, bg, colors.isDark) {
        ClubColors.dataPair(home.palette, away.palette, bg, colors.isDark, colors.onSurfaceVariant)
    }
    val target = model.progress.toFloat()
    val progress by animateFloatAsState(
        target,
        if (reduced) androidx.compose.animation.core.snap() else PlTheme.motion.slowSpatialSpec(),
        label = "liveBar",
    )
    // Points pop in once, on first show.
    val pop = remember { Animatable(if (reduced) 1f else 0f) }
    val popSpec = PlTheme.motion.fastSpatialSpec<Float>()
    LaunchedEffect(model.points.size) { if (!reduced) pop.animateTo(1f, popSpec) }
    val ball = painterResource(R.drawable.ic_goal)
    val faded = if (colors.isDark) 0.55f else 0.28f
    Canvas(modifier) {
        val first = model.segments.getOrElse(0) { 45 }.toFloat()
        val second = model.segments.getOrElse(1) { 45 }.toFloat()
        val gap = 4.dp.toPx()
        val track = 6.dp.toPx()
        val usable = size.width - gap
        val w1 = usable * first / (first + second)
        val w2 = usable - w1
        val y = (size.height - track) / 2
        val r = CornerRadius(track / 2)
        fun x(pos: Float) = if (pos <= first) w1 * (pos / first) else w1 + gap + w2 * ((pos - first) / second).coerceIn(0f, 1f)

        // Faded segments (stronger on dark, so the track keeps 3:1), then the filled part of each.
        drawRoundRect(Brand.copy(alpha = faded), Offset(0f, y), Size(w1, track), r)
        drawRoundRect(SecondHalf.copy(alpha = faded), Offset(w1 + gap, y), Size(w2, track), r)
        val fill = x(progress.coerceIn(0f, first + second))
        clipRect(right = fill) {
            drawRoundRect(Brand, Offset(0f, y), Size(w1, track), r)
            drawRoundRect(SecondHalf, Offset(w1 + gap, y), Size(w2, track), r)
        }

        val pr = 5.dp.toPx() * pop.value
        model.points.forEach { p ->
            val c = when {
                p.red -> RedPoint
                p.clubId == home.id -> homeColour
                else -> awayColour
            }
            val center = Offset(x(p.position.toFloat()), size.height / 2)
            drawCircle(bg, pr + 2.dp.toPx(), center)
            drawCircle(c, pr, center)
        }

        if (model.tracker) {
            val tr = 10.dp.toPx()
            val cx = fill.coerceIn(tr, size.width - tr)
            drawCircle(bg, tr + 2.dp.toPx(), Offset(cx, size.height / 2))
            drawCircle(Brand, tr, Offset(cx, size.height / 2))
            val icon = 14.dp.toPx()
            translate(cx - icon / 2, size.height / 2 - icon / 2) {
                with(ball) { draw(Size(icon, icon), colorFilter = ColorFilter.tint(Color.White)) }
            }
        }
    }
}
