package com.plbox.app.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Shapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon

/**
 * One MaterialShape per meaning (design.md 1.4). Never use a shape for anything but its meaning.
 * Read as `PlTheme.shapes.club` etc. Morphs between them go through [MorphShape].
 */
@Immutable
object PlShapes {
    /** "Club" plate: the white plate behind any crest on colour or ink (crest × 1.3). */
    val clubPolygon: RoundedPolygon get() = MaterialShapes.Cookie9Sided
    /** "Goal just happened": only as the morph target of [clubPolygon] on a crest plate. */
    val goalJustHappenedPolygon: RoundedPolygon get() = MaterialShapes.SoftBoom
    /** "Off" state of Bell and Follow toggles (morphs to [onPolygon]). */
    val offPolygon: RoundedPolygon get() = MaterialShapes.Circle
    /** "On": Bell and Follow toggles when on; selected ClubTile check badge. */
    val onPolygon: RoundedPolygon get() = MaterialShapes.Cookie4Sided

    val club: Shape @Composable get() = MaterialShapes.Cookie9Sided.toShape()
    /** Plate (dark neutral), avatar, rank 2+. */
    val circle: Shape get() = CircleShape
    /** "Player spotlight": the halo behind every cut-out. */
    val spotlight: Shape @Composable get() = MaterialShapes.Arch.toShape()
    /** "Number one": table leader, podium #1, leader row on Today. */
    val numberOne: Shape @Composable get() = MaterialShapes.Sunny.toShape()
    /** "Goal": momentum markers, goal banner badge, pitch goal badge. */
    val goal: Shape @Composable get() = MaterialShapes.SoftBurst.toShape()
    /** "Goal just happened": only as a morph target on a crest plate. */
    val goalJustHappened: Shape @Composable get() = MaterialShapes.SoftBoom.toShape()
    /** "Big game": the single decoration on BigGameCard. */
    val bigGame: Shape @Composable get() = MaterialShapes.Burst.toShape()
    /** "Captain": 16 dp volt, "C" in score2XS onVolt. */
    val captain: Shape @Composable get() = MaterialShapes.Gem.toShape()
    /** "Award": Player or Manager of the Month badge. */
    val award: Shape @Composable get() = MaterialShapes.Clover4Leaf.toShape()
    /** "On": Bell and Follow toggles when on; ClubTile check badge. */
    val on: Shape @Composable get() = MaterialShapes.Cookie4Sided.toShape()
    /** "Nothing here yet": 96 dp backplate in empty and error states. */
    val nothingHere: Shape @Composable get() = MaterialShapes.Cookie12Sided.toShape()
    /** Neutral container: chips, status, score bugs, plates, minute bubbles. */
    val pill: Shape get() = CircleShape
    /** "Result": form pills. */
    val result: Shape = RoundedCornerShape(5.dp)
}

/**
 * Corner radii (design.md 1.4). Concentric rule: an inner radius is the outer radius minus the
 * inset, ±2 dp. Only these values are allowed: 2, 5, 6, 12, 16, 20, 24, 28, 32, full.
 */
object Radii {
    val flag = 2.dp
    val result = 5.dp
    /** Inner corners of grouped lists. */
    val groupInner = 6.dp
    val smallTile = 12.dp
    val thumbnail = 16.dp
    /** Tile or well inside a card. */
    val tile = 20.dp
    /** Grouped list outer corners. */
    val groupOuter = 24.dp
    /** Cards (D15). */
    val card = 28.dp
    /** Hero cards and immersive header bottom corners. */
    val hero = 32.dp
}

/** Theme `Shapes`: extraSmall 6, small 12, medium 20, large 28, extraLarge 32. */
val PlM3Shapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/**
 * Shapes for grouped lists: outer 24, inner 6 (rows separated by 2 dp gaps).
 * [index] of [count]; a single row is fully rounded.
 */
fun groupShape(index: Int, count: Int, outer: androidx.compose.ui.unit.Dp = Radii.groupOuter, inner: androidx.compose.ui.unit.Dp = Radii.groupInner): Shape {
    val first = index == 0
    val last = index == count - 1
    return RoundedCornerShape(
        topStart = if (first) outer else inner,
        topEnd = if (first) outer else inner,
        bottomStart = if (last) outer else inner,
        bottomEnd = if (last) outer else inner,
    )
}

/**
 * A shape that draws a [Morph] at [progress] (0 = start polygon, 1 = end polygon), scaled to the
 * component. Polygons from MaterialShapes are normalised to the unit square.
 */
class MorphShape(private val morph: Morph, private val progress: Float, private val rotation: Float = 0f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        var first = true
        morph.asCubics(progress).forEach { c ->
            if (first) {
                path.moveTo(c.anchor0X, c.anchor0Y)
                first = false
            }
            path.cubicTo(c.control0X, c.control0Y, c.control1X, c.control1Y, c.anchor1X, c.anchor1Y)
        }
        path.close()
        val m = Matrix()
        m.scale(size.width, size.height)
        if (rotation != 0f) {
            m.translate(0.5f, 0.5f)
            m.rotateZ(rotation)
            m.translate(-0.5f, -0.5f)
        }
        path.transform(m)
        return Outline.Generic(path)
    }
}

/** A remembered [Morph] between two polygons. */
@Composable
fun rememberMorph(from: RoundedPolygon, to: RoundedPolygon): Morph = remember(from, to) { Morph(from, to) }
