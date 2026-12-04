package com.plbox.app.ui.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.data.ClubBoard
import com.plbox.app.data.ClubRow
import com.plbox.app.data.PlayerBoard
import com.plbox.app.model.Clubs
import com.plbox.app.model.Leader
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.AutoName
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.CutoutSize
import com.plbox.app.ui.components.NameFloor
import com.plbox.app.ui.components.PlayerCutoutPanel
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.pressScale
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.theme.PlMotion
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.rememberReducedMotion
import kotlin.math.roundToInt

/** Podium geometry (design.md 4.3): three 120-wide panels, 10 dp gaps, heights 188 (2nd) / 220 (1st) / 176 (3rd). */
object PodiumSpec {
    val width = 120.dp
    val gap = 10.dp
    val heights = listOf(220.dp, 188.dp, 176.dp) // by place: 1st, 2nd, 3rd
    /** Left-to-right order of places: 2nd, 1st, 3rd. */
    val order = listOf(1, 0, 2)
    /** Rise order 2nd, 1st, 3rd, 60 ms apart (design.md 1.7). */
    fun riseDelay(place: Int) = order.indexOf(place) * PlMotion.PODIUM_STAGGER_MS
}

/**
 * The player Podium (design.md 3.4 / 4.3) for the top three of [rows] (already ranked, values above 0): field
 * panels with the cut-out bottom-flush (XL for 1st, L otherwise), rank badge top-left (1st: Sunny 32 volt; 2nd and
 * 3rd: white Circle 28; "=2" when tied on the whole board, from [ranks]), value top-right with [board]'s unit, surname on a LowerThirdPlate. Panels
 * rise 2-1-3 once per visit. Tapping a panel opens the player; the cut-out flies from [from].
 */
@Composable
fun PlayerPodium(rows: List<Leader>, board: PlayerBoard, from: String, modifier: Modifier = Modifier, ranks: List<Int> = rows.map { it.rank }) {
    val top = rows.take(3)
    PodiumRow(modifier) { place ->
        val l = top.getOrNull(place) ?: return@PodiumRow
        val club = l.player.clubId?.let { Clubs.get(it) }
        val palette = club?.palette ?: Clubs.FALLBACK
        val nav = LocalNavigator.current
        val interaction = remember { MutableInteractionSource() }
        Box(
            Modifier
                .size(PodiumSpec.width, PodiumSpec.heights[place])
                .rise(place)
                .pressScale(interaction)
                .clickable(interaction, indication = null, role = Role.Button, onClickLabel = "Open player") {
                    nav.openPlayer(l.player.id, from = from, hint = com.plbox.app.ui.nav.PlayerHint(l.player.clubId, l.player.shirt, l.player.name.display))
                }
                .semantics(mergeDescendants = true) { contentDescription = "${rankWord(l.rank)}, ${Format.full(l.player.name)}, ${value(l.value)} ${board.unitFor(l.value)}" }
                .testTag("player-row"),
        ) {
            PlayerCutoutPanel(
                playerId = l.player.id,
                name = l.player.name,
                palette = palette,
                modifier = Modifier.size(PodiumSpec.width, PodiumSpec.heights[place]),
                size = if (place == 0) CutoutSize.XL else CutoutSize.L,
                shirt = l.player.shirt,
                shape = RoundedCornerShape(Radii.groupOuter),
                value = value(l.value),
                unit = board.unitFor(l.value),
                clickable = false,
                sharedFrom = from,
                clubId = l.player.clubId,
            )
            RankBadge(l.rank, BoardLabels.rank(l.rank, ranks), Modifier.align(Alignment.TopStart).padding(8.dp))
        }
    }
}

/**
 * The club Podium (design.md 3.4 Clubs): field panels with a crest plate 64, the value in scoreXL (1st) or scoreL,
 * and the short name in labelLarge onField. Tapping opens the club; the crest flies from [from].
 */
@Composable
fun ClubPodium(rows: List<ClubRow>, board: ClubBoard, from: String, modifier: Modifier = Modifier, ranks: List<Int> = rows.map { it.rank }) {
    val top = rows.take(3)
    PodiumRow(modifier) { place ->
        val r = top.getOrNull(place) ?: return@PodiumRow
        val nav = LocalNavigator.current
        val interaction = remember { MutableInteractionSource() }
        ClubPanel(
            r.club.palette,
            Modifier
                .size(PodiumSpec.width, PodiumSpec.heights[place])
                .rise(place)
                .pressScale(interaction)
                .clickable(interaction, indication = null, role = Role.Button, onClickLabel = "Open club") { nav.openClub(r.club.id, from = from) }
                .semantics(mergeDescendants = true) { contentDescription = "${rankWord(r.rank)}, ${r.club.name}, ${board.format(r.value)} ${board.unit}" }
                .testTag("club-row"),
            shape = RoundedCornerShape(Radii.groupOuter),
        ) {
            // Club values run to four or five characters ("24.5", "62.4%"), so the value takes its own line under
            // the badge (with the unit beside the badge) and steps its size down to fit the panel.
            Column(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RankBadge(r.rank, BoardLabels.rank(r.rank, ranks))
                    Spacer(Modifier.weight(1f))
                    Text(board.unit, style = PlTheme.typography.labelSmall, modifier = Modifier.padding(end = 4.dp))
                }
                val style = if (place == 0) PlType.scoreXL else PlType.scoreL
                BasicText(
                    board.format(r.value),
                    style = style.copy(color = LocalContentColor.current, textAlign = TextAlign.End),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = style.fontSize),
                    modifier = Modifier.fillMaxWidth().padding(end = 4.dp),
                )
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ClubCrest(r.club, 48.dp, plate = CrestPlate.Club, clickable = false, sharedFrom = from, sharedKey = com.plbox.app.ui.nav.SharedKeys.clubCrest(r.club.id, from), contentDescription = null)
                AutoName(
                    r.club.shortName,
                    modifier = Modifier.padding(top = 8.dp),
                    style = PlTheme.typography.labelLarge,
                    min = NameFloor.plate,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Final-size skeleton: the three panels at their heights. */
@Composable
fun PodiumSkeleton(modifier: Modifier = Modifier) {
    PodiumRow(modifier) { place -> Skeleton(Modifier.size(PodiumSpec.width, PodiumSpec.heights[place]), RoundedCornerShape(Radii.groupOuter)) }
}

@Composable
private fun PodiumRow(modifier: Modifier, panel: @Composable (place: Int) -> Unit) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(PodiumSpec.gap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.Bottom,
    ) {
        for (place in PodiumSpec.order) Box(Modifier.size(PodiumSpec.width, PodiumSpec.heights[place]), contentAlignment = Alignment.BottomCenter) { panel(place) }
    }
}

/** Rank badge (design.md 4.3): 1st Sunny 32 volt with onVolt; 2nd and 3rd a white Circle 28 with ink. */
@Composable
fun RankBadge(rank: Int, label: String, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val first = rank == 1
    val d: Dp = if (first) 32.dp else 28.dp
    Box(
        modifier.size(d).background(if (first) colors.volt else Color.White, if (first) PlTheme.shapes.numberOne else CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = if (label.length > 1) PlType.score2XS else PlType.scoreXS, color = if (first) colors.onVolt else Color(0xFF1C1A23))
    }
}

/**
 * The podium rise (design.md 1.7): 24 dp up and fade in, slowSpatial, in the order 2nd, 1st, 3rd, 60 ms apart;
 * once per screen visit (saved), static with reduced motion.
 */
@Composable
private fun Modifier.rise(place: Int): Modifier {
    val reduced = rememberReducedMotion()
    var done by rememberSaveable { mutableStateOf(reduced) }
    val p = remember { Animatable(if (done) 1f else 0f) }
    val spec = PlTheme.motion.slowSpatialSpec<Float>()
    val dy = with(LocalDensity.current) { PlMotion.PODIUM_RISE_DP.dp.toPx() }
    LaunchedEffect(Unit) {
        if (done) return@LaunchedEffect
        com.plbox.app.ui.components.frameDelay(PodiumSpec.riseDelay(place).toLong())
        p.animateTo(1f, spec)
        done = true
    }
    return graphicsLayer {
        val v = p.value
        translationY = (1f - v) * dy
        alpha = v.coerceIn(0f, 1f)
    }
}

private fun value(v: Double) = v.roundToInt().toString()

private fun rankWord(rank: Int) = Format.ordinal(rank)

/** Labels shared by the podium and rows. */
object BoardLabels {
    /** "=2" when tied. */
    fun rank(rank: Int, ranks: List<Int>): String = com.plbox.app.data.BoardMath.rankLabel(rank, ranks)
}
