package com.plbox.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.plbox.app.data.model.Club
import com.plbox.app.ui.theme.Pl
import com.plbox.app.ui.theme.score

fun Long.color() = Color(this)

/**
 * A club's crest on a white cookie plate. Until the ESPN logo arrives (or if
 * it never does) a generated mark in club colours stands in.
 */
@Composable
fun ClubCrest(club: Club, size: Dp, modifier: Modifier = Modifier, showCode: Boolean = size >= 44.dp) {
    val cookie = MaterialShapes.Cookie9Sided.toShape()
    var loaded by remember(club.logoUrl) { mutableStateOf(false) }
    val ring = size * 0.07f
    Box(modifier.size(size).semantics { contentDescription = club.name }) {
        if (loaded) {
            Box(Modifier.fillMaxSize().clip(cookie).background(Color.White))
        } else {
            Box(Modifier.fillMaxSize().clip(cookie).background(club.palette.ring.color()))
            Box(
                Modifier.fillMaxSize().padding(ring).clip(cookie).background(club.palette.primary.color()),
                contentAlignment = Alignment.Center,
            ) {
                if (showCode) {
                    Text(club.abbr, style = score((size.value * 0.28f).toInt()), color = club.palette.onPrimary.color())
                }
            }
        }
        AsyncImage(
            model = club.logoUrl,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().padding(size * 0.17f),
            onSuccess = { loaded = true },
            onError = { loaded = false },
        )
    }
}

/** Pulsing dot used next to live clocks. */
@Composable
fun LiveDot(color: Color = Pl.colors.live, size: Dp = 8.dp) {
    val t = rememberInfiniteTransition(label = "live")
    val a by t.animateFloat(1f, 0.25f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(size).graphicsLayer { alpha = a }.clip(CircleShape).background(color))
}

@Composable
fun LiveChip(text: String, modifier: Modifier = Modifier, onDark: Boolean = false) {
    val bg = if (onDark) Pl.colors.live else Pl.colors.liveContainer
    val fg = if (onDark) Color.White else Pl.colors.live
    Row(
        modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LiveDot(fg, 7.dp)
        Text(text, style = MaterialTheme.typography.labelMedium, color = fg)
    }
}

/**
 * Bell toggle. Off: a quiet circle. On: morphs to a squircle in ink with a
 * volt bell, the way the canvas does it.
 */
@Composable
fun BellButton(
    on: Boolean,
    label: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    onDark: Boolean = false,
) {
    val radius by animateDpAsState(if (on) 16.dp else 24.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "r")
    val bg by animateColorAsState(
        when {
            on && onDark -> Pl.colors.volt
            on -> Pl.colors.ink
            onDark -> Color.White.copy(alpha = 0.12f)
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        MaterialTheme.motionScheme.fastEffectsSpec(), label = "bg",
    )
    val fg = when {
        on && onDark -> Pl.colors.onVolt
        on -> Pl.colors.volt
        onDark -> Color.White
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(radius),
        color = bg,
        contentColor = fg,
        modifier = modifier.size(48.dp).semantics {
            contentDescription = label
            role = Role.Switch
            stateDescription = if (on) "Alerts on" else "Alerts off"
        },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(if (on) Icons.Rounded.Notifications else Icons.Outlined.NotificationsNone, null, Modifier.size(22.dp))
        }
    }
}

/** Section heading with an optional trailing action, as in the canvas. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, trailing: String? = null, onTrailing: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 8.dp, end = 0.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (trailing != null) {
            if (onTrailing != null) {
                TextButton(onClick = onTrailing) { Text(trailing, style = MaterialTheme.typography.labelLarge) }
            } else {
                Text(trailing, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 8.dp))
            }
        }
    }
}

/** Rounded corners for an item in a stacked group: big on the outer ends, small between. */
fun groupShape(index: Int, count: Int, outer: Dp = 24.dp, inner: Dp = 6.dp): Shape = when {
    count == 1 -> RoundedCornerShape(outer)
    index == 0 -> RoundedCornerShape(outer, outer, inner, inner)
    index == count - 1 -> RoundedCornerShape(inner, inner, outer, outer)
    else -> RoundedCornerShape(inner)
}

/** Big decorative M3 shape that slowly turns, for hero backgrounds. */
@Composable
fun BoxScope.SpinningShape(
    shape: Shape,
    color: Color,
    size: Dp,
    alignment: Alignment,
    offsetX: Dp,
    offsetY: Dp,
    periodMs: Int = 60_000,
) {
    val t = rememberInfiniteTransition(label = "spin")
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(periodMs, easing = LinearEasing)), label = "angle")
    Box(
        Modifier
            .align(alignment)
            .graphicsLayer {
                translationX = offsetX.toPx()
                translationY = offsetY.toPx()
                rotationZ = angle
            }
            .size(size)
            .clip(shape)
            .background(color),
    )
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 64.dp), contentAlignment = Alignment.Center) {
        LoadingIndicator(Modifier.size(56.dp))
    }
}

@Composable
fun ErrorCard(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier.fillMaxWidth().padding(16.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Couldn't reach ESPN", style = MaterialTheme.typography.titleMedium)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Surface(onClick = onRetry, shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary) {
                Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Try again", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

val ScreenPadding = PaddingValues(horizontal = 12.dp)
