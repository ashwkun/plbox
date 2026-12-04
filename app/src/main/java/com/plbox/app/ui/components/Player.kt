package com.plbox.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plbox.app.model.ClubPalette
import com.plbox.app.model.Clubs
import com.plbox.app.model.Images
import com.plbox.app.model.PersonName
import com.plbox.app.ui.Format
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.PlayerHint
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.nav.sharedCutout
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType

/** Cut-out sizes (design.md 1.6). IMG_CUTOUT is 220 × 280 px, so XL (96 × 122) is the cap. */
enum class CutoutSize(val width: Dp, val height: Dp) {
    S(44.dp, 56.dp),
    M(66.dp, 84.dp),
    L(88.dp, 112.dp),
    XL(96.dp, 122.dp),
}

/**
 * A player cut-out (IMG_CUTOUT, head-and-shoulders in kit) in a fixed [size] slot, bottom-anchored.
 * Use it only on a club-colour or ink panel ([ClubPanel], [InkPanel]), bottom-flush with the panel edge.
 *
 * - An Arch halo (`lerp(panel fill, white, 0.14)`, 1.2 × the slot width, bottom-anchored) sits behind it when
 *   [halo] is true; it reads the fill from [LocalPanelFill].
 * - While loading: a faint [PlayerFace] silhouette (onField 15 %), never a number.
 * - When the cut-out fails (403 for some squad players): IMG_40 in a 48 dp Circle at the bottom centre, then the
 *   neutral [PlayerFace] silhouette at onField 30 % on the halo (A23: never the shirt number or initials; callers
 *   already print the number).
 * - Tapping opens the Player page (tagged `player-row`) unless [clickable] is false, passing [clubId], [shirt]
 *   and [name] as hints so the header draws on its first frame.
 * - [sharedFrom]: the origin (see `SharedKeys`); the cut-out then flies to the Player header (shared bounds,
 *   scaled to fit, cross-faded). [sharedKey] overrides the key (the Player header passes the route's).
 */
@Composable
fun PlayerCutout(
    playerId: String?,
    size: CutoutSize,
    modifier: Modifier = Modifier,
    name: PersonName? = null,
    shirt: Int? = null,
    halo: Boolean = true,
    clickable: Boolean = true,
    sharedFrom: String? = null,
    sharedKey: Any? = playerId?.let { SharedKeys.player(it, sharedFrom) },
    contentDescription: String? = name?.let(Format::full),
    clubId: String? = null,
    /** 0 draws the photo at full opacity on its first frame (no crossfade from the placeholder). */
    crossfadeMs: Int = ImageSpecs.CUTOUT_CROSSFADE_MS,
) {
    val on = LocalContentColor.current
    val fill = LocalPanelFill.current ?: PlTheme.colors.ink
    val arch = PlTheme.shapes.spotlight
    val nav = LocalNavigator.current
    val main = rememberImage(playerId?.let(Images::player), ImageSpecs.CUTOUT_W_PX, ImageSpecs.CUTOUT_H_PX, crossfadeMs)
    val mainState by main.loadState()
    val click = if (clickable && playerId != null) {
        Modifier.clickable(onClickLabel = "Open player", role = Role.Button) {
            nav.openPlayer(playerId, from = sharedFrom, hint = PlayerHint(clubId, shirt, name?.display))
        }
    } else Modifier
    Box(
        modifier
            .size(size.width, size.height)
            .then(
                if (halo) Modifier.drawBehind {
                    val w = size.width.toPx() * 1.2f
                    val outline = arch.createOutline(Size(w, w), layoutDirection, this)
                    translate(left = (this.size.width - w) / 2f, top = this.size.height - w) {
                        drawOutline(outline, ClubColors.halo(fill))
                    }
                } else Modifier,
            )
            .then(click)
            .clearAndSetSemantics {
                if (contentDescription != null) this.contentDescription = contentDescription
                if (clickable && playerId != null) testTag = "player-row"
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        when {
            mainState.failed -> CutoutFallback(playerId, size, on)
            !mainState.ok -> PlayerFace(Modifier.size(size.width * 0.8f, size.height * 0.8f), on.copy(alpha = 0.15f))
        }
        Image(
            painter = main,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            alignment = Alignment.BottomCenter,
            modifier = Modifier.size(size.width, size.height).sharedCutout(sharedKey),
        )
    }
}

@Composable
private fun CutoutFallback(playerId: String?, size: CutoutSize, on: Color) {
    val thumb = rememberImage(playerId?.let(Images::playerThumb), ImageSpecs.THUMB_PX, ImageSpecs.THUMB_PX)
    val state by thumb.loadState()
    Box(Modifier.size(size.width, size.height), contentAlignment = Alignment.BottomCenter) {
        if (state.failed || playerId == null) {
            PlayerFace(Modifier.size(size.width * 0.8f, size.height * 0.8f), on.copy(alpha = 0.3f))
        } else {
            val d = minOf(48.dp, size.width)
            Image(
                painter = thumb,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(d).clip(CircleShape).background(on.copy(alpha = 0.12f)),
            )
        }
    }
}

/**
 * The one missing-photo face (A23): a neutral head-and-shoulders silhouette, bottom-flush in its box, in [color].
 * Cut-outs draw it at onField 30 % on their halo, avatars at onSurfaceVariant on the well. It never carries a shirt
 * number or initials: the callers (squad cards, the line-ups bench, search) print the number themselves.
 */
@Composable
fun PlayerFace(modifier: Modifier = Modifier, color: Color = PlTheme.colors.onSurfaceVariant) {
    Image(
        painter = androidx.compose.ui.res.painterResource(com.plbox.app.R.drawable.ic_player_silhouette),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        alignment = Alignment.BottomCenter,
        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(color),
        modifier = modifier,
    )
}

/** Avatar sizes (design.md 1.6). */
object AvatarSize {
    val XS = 24.dp
    val S = 28.dp
    val M = 32.dp
    val L = 40.dp
    val XL = 48.dp
}

/**
 * A Circle head crop of the cut-out on the club [palette]'s field (design.md 1.6): the image is drawn
 * 1.7 D wide and 2.16 D tall, top-aligned and centred, so it downsamples and stays sharp. Fallbacks: IMG_40, then
 * the neutral [PlayerFace] silhouette in onSurfaceVariant on the well (never a number). D ∈ {24, 28, 32, 40, 48}.
 *
 * Tapping opens the Player page (tagged `player-row`) with [clubId], [shirt] and [name] as hints. With
 * [sharedFrom] the avatar grows into the Player header cut-out (shared bounds, clipped to the circle in flight).
 */
@Composable
fun PlayerAvatar(
    playerId: String?,
    size: Dp,
    palette: ClubPalette?,
    modifier: Modifier = Modifier,
    shirt: Int? = null,
    name: PersonName? = null,
    clickable: Boolean = true,
    sharedFrom: String? = null,
    sharedKey: Any? = playerId?.let { SharedKeys.player(it, sharedFrom) },
    contentDescription: String? = name?.let(Format::full),
    clubId: String? = null,
) {
    val p = palette ?: Clubs.FALLBACK
    val field = Color(p.field)
    val onField = Color(p.onField)
    val nav = LocalNavigator.current
    val main = rememberImage(playerId?.let(Images::player), ImageSpecs.CUTOUT_W_PX, ImageSpecs.CUTOUT_H_PX, ImageSpecs.CUTOUT_CROSSFADE_MS)
    val mainState by main.loadState()
    val click = if (clickable && playerId != null) {
        Modifier.clickable(onClickLabel = "Open player", role = Role.Button) {
            nav.openPlayer(playerId, from = sharedFrom, hint = PlayerHint(clubId, shirt, name?.display))
        }
    } else Modifier
    Box(
        modifier
            .size(size)
            .sharedCutout(sharedKey, clip = CircleShape)
            .clip(CircleShape)
            .background(field)
            .then(click)
            .clearAndSetSemantics {
                if (contentDescription != null) this.contentDescription = contentDescription
                if (clickable && playerId != null) testTag = "player-row"
            },
        contentAlignment = Alignment.Center,
    ) {
        if (mainState.failed) {
            val thumb = rememberImage(playerId?.let(Images::playerThumb), ImageSpecs.THUMB_PX, ImageSpecs.THUMB_PX)
            val thumbState by thumb.loadState()
            if (thumbState.failed || playerId == null) {
                Box(Modifier.size(size).background(PlTheme.colors.well), contentAlignment = Alignment.BottomCenter) {
                    PlayerFace(Modifier.size(size * 0.82f), PlTheme.colors.onSurfaceVariant)
                }
            } else {
                Image(thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
            }
        } else {
            if (!mainState.ok) PlayerFace(Modifier.size(size * 0.82f).align(Alignment.BottomCenter), onField.copy(alpha = 0.3f))
            Image(
                painter = main,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .wrapContentSize(Alignment.TopCenter, unbounded = true)
                    .size(size * 1.7f, size * 2.16f)
                    .offset(y = 0.dp),
            )
        }
    }
}
