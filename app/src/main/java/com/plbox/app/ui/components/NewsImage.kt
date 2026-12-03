package com.plbox.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.plbox.app.R
import com.plbox.app.model.Images
import com.plbox.app.ui.nav.sharedElement
import com.plbox.app.ui.theme.PlTheme
import kotlin.math.ceil

/** CDN widths for news photos (design.md 1.6): the rendered pixel width rounded up to one of these. */
object NewsWidths {
    val steps = listOf(480, 640, 960, 1280)
    fun forPixels(px: Int): Int = steps.firstOrNull { it >= px } ?: steps.last()
}

/**
 * A news photo (CONTENT `leadMedia`) at [aspect] (16:9 in cards and rows, 16:10 in the hero), requested at
 * the rendered width rounded up to 480/640/960/1280 (the CDN needs `?width=`), or at [requestWidth] when given.
 * A well colour shows until it loads; with no URL, or when it fails, a branded ink fill with the newspaper icon.
 * Put text on it only over [PhotoScrim].
 *
 * Shared photo (list → story): give both ends the same [sharedKey] (`SharedKeys.newsPhoto(id, from)`) **and** the
 * same [requestWidth] (e.g. 960), so they load one cached bitmap and nothing reloads mid-flight.
 */
@Composable
fun NewsImage(
    url: String?,
    modifier: Modifier = Modifier,
    aspect: Float = 16f / 9f,
    shape: Shape = RectangleShape,
    contentDescription: String? = null,
    requestWidth: Int? = null,
    sharedKey: Any? = null,
) {
    val colors = PlTheme.colors
    var failed by remember(url) { mutableStateOf(false) }
    BoxWithConstraints(
        modifier
            .sharedElement(sharedKey, clip = shape)
            .aspectRatio(aspect)
            .clip(shape)
            .background(if (url == null || failed) colors.ink else colors.well),
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        val px = with(density) { ceil(maxWidth.toPx()).toInt() }
        val w = requestWidth ?: NewsWidths.forPixels(px)
        val context = LocalPlatformContext.current
        if (url == null || failed) {
            PlIcon(R.drawable.ic_newspaper, contentDescription, size = if (maxWidth < 120.dp) 24.dp else 40.dp, tint = colors.onInkVariant)
        } else {
            val request = remember(url, w) { ImageRequest.Builder(context).data(Images.sized(url, w)).crossfade(160).build() }
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** The photo scrim (1.1): ink 0 → 88 % bottom-up over the lower 60 %. Draw it over a [NewsImage] before text. */
@Composable
fun PhotoScrim(modifier: Modifier = Modifier) {
    val ink = PlTheme.colors.scrim
    androidx.compose.foundation.layout.Box(
        modifier.background(
            Brush.verticalGradient(0f to ink.copy(alpha = 0f), 0.4f to ink.copy(alpha = 0f), 1f to ink.copy(alpha = 0.88f)),
        ),
    )
}
