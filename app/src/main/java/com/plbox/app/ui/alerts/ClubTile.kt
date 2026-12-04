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
 * - **Main**: a "Main" labelSmall Pill under the name.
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
    val p by animateFloatAsState(if (selected) 1f else 0f, PlTheme.motion.fastSpatialSpec(), label = "tile")
    val fill by animateFloatAsState(if (selected) 1f else 0f, PlTheme.motion.fastEffectsSpec(), label = "tileFill")
    val press by animateFloatAsState(if (pressed) 0.94f else 1f, PlTheme.motion.fastSpatialSpec(), label = "tilePress")
    var menu by remember { mutableStateOf(false) }
    val radius = Radii.tile + (Radii.card - Radii.tile) * p.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(radius)
    val field = Color(club.palette.field)
    val onField = ClubColors.onPanel(club.palette, field)
    val text = lerp(colors.onSurface, onField, fill)
    val cookie = PlTheme.shapes.club
    val check = PlTheme.shapes.on
    val name = club.shortName

    Box(
        modifier
            .height(100.dp)
            .graphicsLayer { scaleX = press; scaleY = press }
            .clearAndSetSemantics {
                role = Role.Checkbox
                toggleableState = ToggleableState(selected)
                contentDescription = name
                stateDescription = when {
                    main -> "Following, main club"
                    selected -> "Following"
                    else -> "Not following"
                }
                testTag = "club-tile-${club.id}"
                onClick(if (selected) "Unfollow $name" else "Follow $name") { onToggle(); true }
                customActions = listOfNotNull(
                    if (!main) CustomAccessibilityAction("Make $name your main club") { onMakeMain(); true } else null,
                    CustomAccessibilityAction("Open $name club page") { onOpen(); true },
                )
            }
            .graphicsLayer { this.shape = shape; clip = true }
            .background(colors.card)
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(),
                onClick = {
                    haptics.performHapticFeedback(if (selected) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                    onToggle()
                },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    menu = true
                },
            ),
    ) {
        if (fill > 0f) {
            ClubPanel(club.palette, Modifier.fillMaxSize().graphicsLayer { alpha = fill }, shape = shape, stripes = false) { }
        }
        Column(
            Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.size(CREST_BOX), contentAlignment = Alignment.Center) {
                if (colors.isDark && p < 1f) {
                    // Dark neutral: the light Circle plate, fading out as the club plate scales in.
                    Box(
                        Modifier
                            .size(CREST * CrestDefaults.CIRCLE_PLATE_SCALE)
                            .graphicsLayer { alpha = 1f - p.coerceIn(0f, 1f) }
                            .background(colors.crestPlate, CircleShape),
                    )
                }
                if (p > 0f) {
                    Box(
                        Modifier
                            .size(CREST * CrestDefaults.CLUB_PLATE_SCALE)
                            .graphicsLayer {
                                scaleX = p; scaleY = p
                                this.shape = cookie
                                clip = true
                            }
                            .background(Color.White),
                    )
                }
                ClubCrest(
                    club, CREST,
                    plate = CrestPlate.None,
                    clickable = false,
                    sharedKey = SharedKeys.clubCrest(club.id, ALERTS_FROM),
                    contentDescription = null,
                    modifier = Modifier.graphicsLayer {
                        // On the club plate the badge sits inset, clear of the cookie's scallops.
                        val s = 1f - (1f - CrestDefaults.CLUB_PLATE_INSET) * p.coerceIn(0f, 1f)
                        scaleX = s; scaleY = s
                    },
                )
            }
            Spacer(Modifier.height(4.dp))
            AutoName(
                name,
                Modifier.fillMaxWidth(),
                style = PlTheme.typography.labelMedium,
                min = 11.sp,
                color = text,
                textAlign = TextAlign.Center,
                maxLines = if (name.contains(' ')) 2 else 1,
            )
            AnimatedVisibility(
                visible = main,
                enter = fadeIn(PlTheme.motion.fastEffectsSpec()) + scaleIn(PlTheme.motion.fastSpatialSpec()),
                exit = fadeOut(PlTheme.motion.fastEffectsSpec()) + scaleOut(PlTheme.motion.fastSpatialSpec()),
            ) {
                Text(
                    "Main",
                    style = PlTheme.typography.labelSmall,
                    color = LightPlColors.onSurface,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .background(Color.White, CircleShape)
                        .padding(horizontal = 8.dp),
                )
            }
        }
        if (p > 0f) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(20.dp)
                    .graphicsLayer {
                        scaleX = p; scaleY = p
                        this.shape = check
                        clip = true
                    }
                    .background(colors.volt),
                contentAlignment = Alignment.Center,
            ) { PlIcon(R.drawable.ic_check, null, size = 14.dp, tint = colors.onVolt) }
        }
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

private val CREST = 40.dp
/** The crest's footprint with its club plate (crest × 1.3). */
private val CREST_BOX = 52.dp
