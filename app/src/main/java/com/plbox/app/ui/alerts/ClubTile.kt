package com.plbox.app.ui.alerts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.paddingFromBaseline
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plbox.app.R
import com.plbox.app.model.Club
import com.plbox.app.ui.components.AutoName
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CrestDefaults
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.LightPlColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii

/** The origin passed to `openClub` and the shared crest key from this screen. */
const val ALERTS_FROM = "alerts"

/**
 * ClubTile (design.md 3.10 item 3, 4.1): an 89 × 100 grid tile, crest 40 over the short name (labelMedium,
 * autosized 13 → 11 sp over two lines, never ellipsized).
 *
 * - **Selected** (followed): the club's field fill fades in, the crest's white Cookie9Sided plate scales in behind
 *   it, the volt Cookie4Sided check badge pops in at the top-right, the corners grow 20 → 28 (all fastSpatial), the
 *   name turns onField, and a ToggleOn haptic plays (ToggleOff when unfollowing).
 * - **Main**: a 20 dp "Main" labelSmall Pill at the top-start, 8 dp in (the check badge sits top-end, 8 dp in).
 * - Pressing shrinks the tile slightly (expressive press feedback); long-press opens "Make main club" and
 *   "Open club page" (the crest flies to the Club header).
 * - Unselected in dark: #221F2A with the crest on its light Circle plate.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClubTile(
    club: Club,
    selected: Boolean,
    main: Boolean,
    onToggle: () -> Unit,
    onMakeMain: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PlTheme.colors
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // Optimistic (A17): the tile flips on the tap frame; a new value from the settings flow wins again.
    var shown by remember(selected) { mutableStateOf(selected) }
    // States read only in layer and draw lambdas, so the morph never recomposes the tile.
    val p = animateFloatAsState(if (shown) 1f else 0f, PlTheme.motion.fastSpatialSpec(), label = "tile")
    val fill = animateFloatAsState(if (shown) 1f else 0f, PlTheme.motion.fastEffectsSpec(), label = "tileFill")
    val press = animateFloatAsState(if (pressed) 0.94f else 1f, PlTheme.motion.fastSpatialSpec(), label = "tilePress")
    var menu by remember { mutableStateOf(false) }
    val field = Color(club.palette.field)
    val onField = ClubColors.onPanel(club.palette, com.plbox.app.ui.components.liftedFill(club.palette, field))
    val cookie = PlTheme.shapes.club
    val check = PlTheme.shapes.on
    val name = club.shortName
    val dark = colors.isDark

    Box(
        modifier
            .height(TILE_H)
            .graphicsLayer { scaleX = press.value; scaleY = press.value }
            .clearAndSetSemantics {
                role = Role.Checkbox
                toggleableState = ToggleableState(shown)
                contentDescription = name
                stateDescription = when {
                    main -> "Following, main club"
                    shown -> "Following"
                    else -> "Not following"
                }
                testTag = "club-tile-${club.id}"
                onClick(if (shown) "Unfollow $name" else "Follow $name") { shown = !shown; onToggle(); true }
                customActions = listOfNotNull(
                    if (!main) CustomAccessibilityAction("Make $name your main club") { onMakeMain(); true } else null,
                    CustomAccessibilityAction("Open $name club page") { onOpen(); true },
                )
            }
            .graphicsLayer {
                // Corners grow 20 → 28 with the selection, built in the layer phase.
                shape = RoundedCornerShape(Radii.tile + (Radii.card - Radii.tile) * p.value.coerceIn(0f, 1f))
                clip = true
            }
            .background(colors.card)
            .drawBehind { if (fill.value > 0f) drawRect(field, alpha = fill.value.coerceIn(0f, 1f)) }
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(),
                onClick = {
                    haptics.performHapticFeedback(if (shown) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                    shown = !shown
                    onToggle()
                },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    menu = true
                },
            ),
    ) {
        // Fixed slots in every state (A25): crest box 56 dp at top 16, the name's baseline at 92 dp, "Main" at the
        // top-start and the check at the top-end, both 8 dp in, so nothing moves when a tile is selected.
        Box(Modifier.align(Alignment.TopCenter).padding(top = 16.dp).size(CREST_BOX), contentAlignment = Alignment.Center) {
            if (dark) {
                // Dark neutral: the light Circle plate, fading out as the club plate scales in.
                Box(
                    Modifier
                        .size(CREST * CrestDefaults.CIRCLE_PLATE_SCALE)
                        .graphicsLayer { alpha = 1f - p.value.coerceIn(0f, 1f) }
                        .background(colors.crestPlate, CircleShape),
                )
            }
            Box(
                Modifier
                    .size(CREST * CrestDefaults.CLUB_PLATE_SCALE)
                    .graphicsLayer {
                        val v = p.value.coerceAtLeast(0f)
                        scaleX = v; scaleY = v
                        this.shape = cookie
                        clip = true
                    }
                    .background(Color.White),
            )
            ClubCrest(
                club, CREST,
                plate = CrestPlate.None,
                clickable = false,
                sharedKey = SharedKeys.clubCrest(club.id, ALERTS_FROM),
                contentDescription = null,
                modifier = Modifier.graphicsLayer {
                    // On the club plate the badge sits inset, clear of the cookie's scallops.
                    val s = 1f - (1f - CrestDefaults.CLUB_PLATE_INSET) * p.value.coerceIn(0f, 1f)
                    scaleX = s; scaleY = s
                },
            )
        }
        AutoName(
            name,
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 6.dp)
                .paddingFromBaseline(top = NAME_BASELINE),
            style = PlTheme.typography.labelMedium,
            min = 11.sp,
            color = if (shown) onField else colors.onSurface,
            textAlign = TextAlign.Center,
        )
        AnimatedVisibility(
            visible = main,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
            enter = fadeIn(PlTheme.motion.fastEffectsSpec()) + scaleIn(PlTheme.motion.fastSpatialSpec()),
            exit = fadeOut(PlTheme.motion.fastEffectsSpec()) + scaleOut(PlTheme.motion.fastSpatialSpec()),
        ) {
            Box(
                Modifier.height(20.dp).background(Color.White, CircleShape).padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Main", style = PlTheme.typography.labelSmall, color = LightPlColors.onSurface, maxLines = 1)
            }
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .size(20.dp)
                .graphicsLayer {
                    val v = p.value.coerceAtLeast(0f)
                    scaleX = v; scaleY = v
                    alpha = v.coerceAtMost(1f)
                    this.shape = check
                    clip = true
                }
                .background(colors.volt),
            contentAlignment = Alignment.Center,
        ) { PlIcon(R.drawable.ic_check, null, size = 14.dp, tint = colors.onVolt) }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (!main) {
                DropdownMenuItem(
                    text = { Text("Make main club") },
                    onClick = { menu = false; onMakeMain() },
                )
            }
            DropdownMenuItem(
                text = { Text("Open club page") },
                onClick = { menu = false; onOpen() },
            )
        }
    }
}

private val TILE_H = 100.dp
private val NAME_BASELINE = 92.dp
private val CREST = 40.dp
/** The crest slot (its club plate is crest × 1.3 = 52 dp). */
private val CREST_BOX = 56.dp
