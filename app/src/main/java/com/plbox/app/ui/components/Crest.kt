package com.plbox.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plbox.app.model.Club
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.sharedCrest
import com.plbox.app.ui.theme.Backdrop
import com.plbox.app.ui.theme.MorphShape
import com.plbox.app.ui.theme.PlMotion
import com.plbox.app.ui.theme.PlShapes
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.rememberMorph
import com.plbox.app.ui.theme.rememberReducedMotion

/** What sits behind a crest (design.md 1.6, D11). */
enum class CrestPlate {
    /** Colour or ink backdrop: [Club]; dark neutral: [Circle]; light neutral: [None]. Reads [PlTheme.backdrop]. */
    Auto,
    None,
    /** White Cookie9Sided at crest × 1.3. */
    Club,
    /** #F3EEF7 Circle at crest × 1.25. */
    Circle,
}

object CrestDefaults {
    const val CLUB_PLATE_SCALE = 1.3f
    const val CIRCLE_PLATE_SCALE = 1.25f
    /** Sizes from design.md 1.6. */
    val sizes = listOf(16, 20, 24, 28, 32, 40, 48, 56, 72).map { it.dp }

    fun resolve(plate: CrestPlate, backdrop: Backdrop, dark: Boolean): CrestPlate = when (plate) {
        CrestPlate.Auto -> when {
            backdrop == Backdrop.Colour -> CrestPlate.Club
            dark -> CrestPlate.Circle
            else -> CrestPlate.None
        }
        else -> plate
    }

    fun scale(plate: CrestPlate): Float = when (plate) {
        CrestPlate.Club -> CLUB_PLATE_SCALE
        CrestPlate.Circle -> CIRCLE_PLATE_SCALE
        else -> 1f
    }
}

/**
 * A club badge (BADGE SVG, rasterised once at [ImageSpecs.CREST_PX]) at [size] (16–72 dp).
 *
 * - The plate follows [plate]; with [CrestPlate.Auto] it reads [PlTheme.backdrop] (set by ClubPanel, InkPanel,
 *   `OnColour`). The plate is drawn **outside** the [size] footprint (so a row's layout is the same in light and
 *   dark) unless [reservePlate] is true, in which case the footprint is the plate (e.g. "crest in a 40 dp
 *   plate" = `ClubCrest(club, 31.dp, plate = CrestPlate.Club, reservePlate = true)`).
 * - Until the SVG decodes: a field-colour Circle with the abbr.
 * - Tapping opens the Club page unless [clickable] is false (e.g. inside a match row, which opens the match).
 * - [sharedKey]: a key from `SharedKeys` for the push-to-detail shared element, or null.
 * - Bump [celebrate] to play the goal moment: the plate morphs Cookie9Sided → SoftBoom → Cookie9Sided and the
 *   crest scales 1 → 1.12 → 1 (≤ 600 ms). It does not play for the value present at first composition.
 */
@Composable
fun ClubCrest(
    club: Club,
    size: Dp,
    modifier: Modifier = Modifier,
    plate: CrestPlate = CrestPlate.Auto,
    reservePlate: Boolean = false,
    clickable: Boolean = true,
    sharedKey: Any? = null,
    celebrate: Int = 0,
    contentDescription: String? = club.name,
) {
    val colors = PlTheme.colors
    val resolved = CrestDefaults.resolve(plate, PlTheme.backdrop, colors.isDark)
    val plateSize = size * CrestDefaults.scale(resolved)
    val nav = LocalNavigator.current
    val painter = rememberImage(club.badge, ImageSpecs.CREST_PX, ImageSpecs.CREST_PX)
    val state by painter.loadState()

    val progress = remember { Animatable(0f) }
    val first = remember { mutableIntStateOf(celebrate) }
    val reduced = rememberReducedMotion()
    LaunchedEffect(celebrate) {
        if (celebrate == first.intValue || reduced) return@LaunchedEffect
        val half = PlMotion.GOAL_MORPH_MS / 2
        progress.snapTo(0f)
        progress.animateTo(1f, tween(half, easing = FastOutSlowInEasing))
        progress.animateTo(0f, tween(half, easing = FastOutSlowInEasing))
    }
    val morph = rememberMorph(PlShapes.clubPolygon, PlShapes.goalJustHappenedPolygon)

    val click = if (clickable) {
        Modifier.clickable(onClickLabel = "Open ${club.shortName}", role = Role.Button) { nav.openClub(club.id) }
    } else Modifier
    Box(
        modifier
            .size(if (reservePlate) plateSize else size)
            .sharedCrest(sharedKey)
            .then(click)
            .clearAndSetSemantics {
                if (contentDescription != null) this.contentDescription = contentDescription
                if (clickable) testTag = "club-row"
            },
        contentAlignment = Alignment.Center,
    ) {
        val scale = 1f + (PlMotion.GOAL_SCALE - 1f) * progress.value
        when (resolved) {
            CrestPlate.Club -> Box(
                Modifier
                    .requiredSize(plateSize)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .background(Color.White, MorphShape(morph, progress.value)),
            )
            CrestPlate.Circle -> Box(
                Modifier
                    .requiredSize(plateSize)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .background(colors.crestPlate, CircleShape),
            )
            else -> Unit
        }
        if (!state.ok) CrestPlaceholder(club, size)
        Image(
            painter = painter,
            contentDescription = null,
            modifier = Modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale },
        )
    }
}

/** Field-colour Circle with the abbr, shown until (or instead of) the badge. */
@Composable
private fun CrestPlaceholder(club: Club, size: Dp) {
    Box(
        Modifier.size(size).background(Color(club.palette.field), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (size >= 24.dp) {
            Text(
                club.abbr,
                style = PlType.score2XS.copy(fontSize = if (size >= 32.dp) 12.sp else 9.sp),
                color = Color(club.palette.onField),
            )
        }
    }
}

/**
 * The club header watermark (design.md 1.6): the crest at 280 dp tinted [tint] (onField) at 8 %, rotated −8°.
 * Place it inside a clipping panel aligned BottomEnd; it bleeds 30 % off the right and bottom edges by itself.
 */
@Composable
fun CrestWatermark(club: Club, tint: Color, modifier: Modifier = Modifier, size: Dp = 280.dp) {
    val painter = rememberImage(club.badge, ImageSpecs.CREST_PX * 2, ImageSpecs.CREST_PX * 2)
    Image(
        painter = painter,
        contentDescription = null,
        colorFilter = ColorFilter.tint(tint.copy(alpha = 0.08f), BlendMode.SrcIn),
        modifier = modifier
            .semantics { }
            .requiredSize(size)
            .graphicsLayer {
                translationX = size.toPx() * 0.3f
                translationY = size.toPx() * 0.3f
                rotationZ = -8f
            },
    )
}
