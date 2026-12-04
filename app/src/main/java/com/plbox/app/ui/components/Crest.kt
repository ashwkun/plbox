package com.plbox.app.ui.components

import androidx.compose.animation.core.Animatable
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
import com.plbox.app.ui.nav.sharedBounds
import com.plbox.app.ui.nav.SharedResize
import com.plbox.app.ui.nav.SharedKeys
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.graphics.shapes.Morph
import kotlin.math.PI
import kotlin.math.sin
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
import com.plbox.app.ui.theme.rememberReducedMotion

/** What sits behind a crest (design.md 1.6, D11). */
enum class CrestPlate {
    /**
     * Colour or ink backdrop: [Club]; dark neutral at 40 dp and below: [Circle] (bigger crests read on dark
     * without one); light neutral: [None]. Reads [PlTheme.backdrop].
     */
    Auto,
    None,
    /** White Cookie9Sided at crest × 1.3; the badge is inset to [CrestDefaults.CLUB_PLATE_INSET] inside it. */
    Club,
    /** #F3EEF7 Circle at crest × 1.25. */
    Circle,
}

object CrestDefaults {
    const val CLUB_PLATE_SCALE = 1.3f
    const val CIRCLE_PLATE_SCALE = 1.25f
    /** The badge on a Club plate is drawn at this fraction of its footprint, clear of the cookie's scallops. */
    const val CLUB_PLATE_INSET = 0.92f
    /** Largest crest that gets the Circle plate on dark neutral. */
    val CIRCLE_PLATE_MAX = 40.dp
    /** Sizes from design.md 1.6. */
    val sizes = listOf(16, 20, 24, 28, 32, 40, 48, 56, 72).map { it.dp }

    fun resolve(plate: CrestPlate, backdrop: Backdrop, dark: Boolean, size: Dp = 0.dp): CrestPlate = when (plate) {
        CrestPlate.Auto -> when {
            backdrop == Backdrop.Colour -> CrestPlate.Club
            dark && size <= CIRCLE_PLATE_MAX -> CrestPlate.Circle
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

/** Cookie9Sided → SoftBoom, built once for every crest. */
private val celebrateMorph by lazy { Morph(PlShapes.clubPolygon, PlShapes.goalJustHappenedPolygon) }

/**
 * A club badge (BADGE SVG, rasterised once at [ImageSpecs.CREST_PX]) at [size] (16–72 dp).
 *
 * - The plate follows [plate]; with [CrestPlate.Auto] it reads [PlTheme.backdrop] (set by ClubPanel, InkPanel,
 *   `OnColour`). The plate is drawn **outside** the [size] footprint (so a row's layout is the same in light and
 *   dark) unless [reservePlate] is true, in which case the footprint is the plate (e.g. "crest in a 40 dp
 *   plate" = `ClubCrest(club, 31.dp, plate = CrestPlate.Club, reservePlate = true)`).
 * - Until the SVG decodes: a field-colour Circle with the abbr (28 dp and up), its first letter (20–27 dp) or
 *   nothing (below 20 dp).
 * - Tapping opens the Club page (tagged `club-row`) unless [clickable] is false (e.g. inside a match row, which
 *   opens the match). [sharedFrom] is passed to `openClub` as the origin.
 * - [sharedKey]: a key from `SharedKeys` (built with an origin) for the push-to-detail shared element; by default
 *   `SharedKeys.clubCrest(club.id, sharedFrom)` when [sharedFrom] is set, else none. The whole crest (plate and
 *   badge) flies as shared bounds scaled to fit, so a plate never sits empty at either end: the source crest
 *   fades into the destination's plated crest during the flight (A7).
 * - Bump [celebrate] to play the goal moment: the plate morphs Cookie9Sided → SoftBoom → Cookie9Sided and the
 *   crest scales 1 → 1.12 → 1 (slowSpatial, drawn in the layer phase). It does not play for the value present at
 *   first composition, for a bump within [GOAL_GRACE_MS] of it (a cache → network refresh catching up), nor with
 *   reduced motion. Feed it a goal token that only ever rises (e.g. `GoalMoment.homeGoals`), never a raw score.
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
    sharedFrom: String? = null,
) {
    val colors = PlTheme.colors
    val key = sharedKey ?: sharedFrom?.let { SharedKeys.clubCrest(club.id, it) }
    val resolved = CrestDefaults.resolve(plate, PlTheme.backdrop, colors.isDark, size)
    val plateSize = size * CrestDefaults.scale(resolved)
    val badgeSize = if (resolved == CrestPlate.Club) size * CrestDefaults.CLUB_PLATE_INSET else size
    val nav = LocalNavigator.current
    val painter = rememberImage(club.badge, ImageSpecs.CREST_PX, ImageSpecs.CREST_PX)
    val state by painter.loadState()

    val progress = remember { Animatable(0f) }
    val first = remember { mutableIntStateOf(celebrate) }
    val born = remember { android.os.SystemClock.uptimeMillis() }
    val reduced = rememberReducedMotion()
    val spec = PlTheme.motion.slowSpatialSpec<Float>()
    LaunchedEffect(celebrate) {
        if (celebrate == first.intValue || reduced) return@LaunchedEffect
        if (android.os.SystemClock.uptimeMillis() - born < GOAL_GRACE_MS) { first.intValue = celebrate; return@LaunchedEffect }
        progress.snapTo(0f)
        progress.animateTo(1f, spec)
        progress.snapTo(0f)
    }
    // 0 → 1 → 0 over one spring: sin(π·t), clamped so the spring's overshoot never inverts the morph.
    fun pulse(): Float = sin(PI.toFloat() * progress.value.coerceIn(0f, 1f)).coerceIn(0f, 1f)

    val click = if (clickable) {
        Modifier.clickable(onClickLabel = "Open ${club.shortName}", role = Role.Button) { nav.openClub(club.id, from = sharedFrom) }
    } else Modifier
    Box(
        modifier
            .size(if (reservePlate) plateSize else size)
            .sharedBounds(key, resize = SharedResize.Scale)
            .then(click)
            .clearAndSetSemantics {
                if (contentDescription != null) this.contentDescription = contentDescription
                if (clickable) testTag = "club-row"
            },
        contentAlignment = Alignment.Center,
    ) {
        when (resolved) {
            CrestPlate.Club -> Box(
                Modifier
                    .requiredSize(plateSize)
                    .graphicsLayer {
                        val p = pulse()
                        val s = 1f + (PlMotion.GOAL_SCALE - 1f) * p
                        scaleX = s; scaleY = s
                        shape = if (p > 0f) MorphShape(celebrateMorph, p) else celebrateShape
                        clip = true
                    }
                    .background(Color.White),
            )
            CrestPlate.Circle -> Box(
                Modifier
                    .requiredSize(plateSize)
                    .graphicsLayer {
                        val s = 1f + (PlMotion.GOAL_SCALE - 1f) * pulse()
                        scaleX = s; scaleY = s
                    }
                    .background(colors.crestPlate, CircleShape),
            )
            else -> Unit
        }
        if (!state.ok) CrestPlaceholder(club, badgeSize)
        Image(
            painter = painter,
            contentDescription = null,
            modifier = Modifier
                .size(badgeSize)
                .graphicsLayer {
                    val s = 1f + (PlMotion.GOAL_SCALE - 1f) * pulse()
                    scaleX = s; scaleY = s
                },
        )
    }
}

/** The resting Club plate (Cookie9Sided), shared by every crest. */
private val celebrateShape: Shape by lazy { MorphShape(celebrateMorph, 0f) }

/** Field-colour Circle with the abbr (28 dp and up) or its first letter (20–27 dp), shown until the badge loads. */
@Composable
private fun CrestPlaceholder(club: Club, size: Dp) {
    Box(
        Modifier.size(size).background(Color(club.palette.field), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val label = when {
            size >= 28.dp -> club.abbr
            size >= 20.dp -> club.abbr.take(1)
            else -> null
        }
        if (label != null) {
            Text(
                label,
                style = PlType.score2XS.copy(fontSize = 12.sp),
                color = Color(club.palette.onField),
                maxLines = 1,
                softWrap = false,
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
