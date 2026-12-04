package com.plbox.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.FilterQuality
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade

/** Fixed request sizes, so every use of an image hits the same memory-cache entry (no flash in shared transitions). */
object ImageSpecs {
    /** Crest SVGs are rasterised once at this size and downsampled everywhere (72 dp × 2.625 = 189 px). */
    const val CREST_PX = 256
    /** IMG_CUTOUT is really 220 × 280 px (D2). */
    const val CUTOUT_W_PX = 220
    const val CUTOUT_H_PX = 280
    /** IMG_40 is really 80 × 80 px. */
    const val THUMB_PX = 80
    const val CUTOUT_CROSSFADE_MS = 160
    /** Flags at 24 dp × 2.625 ≈ 63 px wide. */
    const val FLAG_W_PX = 72
    const val FLAG_H_PX = 48
}

/**
 * A Coil painter for [url] requested at exactly [widthPx] × [heightPx]. Loading starts as soon as it
 * is remembered, whether or not it is drawn yet.
 */
@Composable
fun rememberImage(
    url: String?,
    widthPx: Int,
    heightPx: Int,
    crossfadeMs: Int = 0,
    filterQuality: FilterQuality = FilterQuality.High,
): AsyncImagePainter {
    val context = LocalPlatformContext.current
    val request = remember(url, widthPx, heightPx, crossfadeMs) {
        // One memory-cache key per url and size, used as the placeholder key too: a destination (a crest landing in
        // a header, a photo in the reader) draws the source's bitmap from its first frame, so a shared element never
        // flies empty (A7).
        val cacheKey = url?.let { coil3.memory.MemoryCache.Key("$it#${widthPx}x$heightPx") }
        ImageRequest.Builder(context)
            .data(url)
            .size(widthPx, heightPx)
            .crossfade(crossfadeMs)
            .apply { if (cacheKey != null) memoryCacheKey(cacheKey).placeholderMemoryCacheKey(cacheKey) }
            .build()
    }
    return rememberAsyncImagePainter(request, filterQuality = filterQuality)
}

/** The painter's load state as Compose state. */
@Composable
fun AsyncImagePainter.loadState(): State<AsyncImagePainter.State> = state.collectAsState()

val AsyncImagePainter.State.ok: Boolean get() = this is AsyncImagePainter.State.Success
val AsyncImagePainter.State.failed: Boolean get() = this is AsyncImagePainter.State.Error
