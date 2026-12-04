package com.plbox.app.ui.media

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.plbox.app.data.ext.MatchPhoto
import com.plbox.app.model.Story
import com.plbox.app.model.StoryKind
import com.plbox.app.ui.nav.LocalSharedTransitionScope
import com.plbox.app.ui.theme.PlTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * The E4/E6 overlay composes with a real Media3 ExoPlayer (stream not loaded: [LocalVideoLoads]), opens from a request
 * and closes back; the pager counts its photos; only playable PL video stories are taken from the story sheet.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaOverlayTest {
    @get:Rule val compose = createComposeRule()

    private val video = PlayableVideo(
        id = 4756727,
        title = "The Breakdown: How De Zerbi is fixing Spurs",
        streamUrl = "https://uksouth-2.av.mk.io/epl-vod-a/hls-itc/example/index.m3u8",
        poster = null,
        durationSeconds = 704,
        sharedKey = MediaKeys.video(4756727, "videos"),
    )

    private fun host(state: MediaOverlayState) = compose.setContent {
        PlTheme(dark = false) {
            SharedTransitionLayout {
                CompositionLocalProvider(LocalSharedTransitionScope provides this, LocalVideoLoads provides false) {
                    MediaOverlayHost(state)
                }
            }
        }
    }

    @Test fun `the player composes with its chrome and close calls back`() {
        var closed = false
        compose.setContent {
            PlTheme(dark = true) {
                CompositionLocalProvider(LocalVideoLoads provides false) { VideoPlayerScreen(video, null) { closed = true } }
            }
        }
        compose.onNodeWithContentDescription("Video: ${video.title}").assertExists()
        compose.onNodeWithText(video.title).assertExists()
        compose.onNodeWithContentDescription("Play").assertExists()
        compose.onNodeWithContentDescription("Sound on").assertExists()
        compose.onNodeWithText("Video · Premier League").assertExists()
        compose.onNodeWithText("11:44").assertExists() // the item's duration until the stream reports its own
        compose.onNodeWithContentDescription("Close video").performClick()
        assertTrue(closed)
    }

    @Test fun `the overlay opens on a video and closing it removes the player`() {
        val state = MediaOverlayState()
        host(state)
        compose.onNodeWithContentDescription("Video: ${video.title}").assertDoesNotExist()
        compose.runOnIdle { state.play(video) }
        compose.waitForIdle()
        assertTrue(state.isOpen)
        assertTrue(state.showsPhoto(video.sharedKey!!))
        compose.onNodeWithContentDescription("Video: ${video.title}").assertExists()
        compose.onNodeWithContentDescription("Close video").performClick()
        compose.waitForIdle()
        assertFalse(state.isOpen)
        compose.onNodeWithContentDescription("Video: ${video.title}").assertDoesNotExist()
    }

    @Test fun `the pager opens at the tapped photo and counts them`() {
        val photos = listOf(4782915L, 4782913L, 4782897L).mapIndexed { i, id ->
            MatchPhoto(id, "Photo $i", "https://resources.premierleague.pulselive.com/photo-resources/$id.jpg", 1.5f, Instant.parse("2026-12-03T21:5$i:00Z"), emptyList())
        }
        val state = MediaOverlayState()
        host(state)
        compose.runOnIdle { state.photos(photos, 1, "photos") }
        compose.waitForIdle()
        compose.onNodeWithText("2 of 3").assertExists()
        compose.onNodeWithText("Photo 1").assertExists()
        assertEquals(1, state.page)
        assertTrue(state.showsPhoto(MediaKeys.photo(4782913L, "photos")!!))
        assertFalse(state.showsPhoto(MediaKeys.photo(4782915L, "photos")!!))
    }

    @Test fun `only PL video stories with a stream are played, the rest stay with the story sheet`() {
        val base = Story(
            id = 1, kind = StoryKind.Video, title = "t", summary = null, published = Instant.EPOCH, image = null, imageAlt = null,
            author = null, durationSeconds = 60, webUrl = "https://www.premierleague.com/news/1", hotlink = null, body = null,
            clubIds = emptyList(), matchIds = emptyList(), playerIds = emptyList(), tags = emptyList(),
        )
        val state = MediaOverlayState()
        assertFalse(state.playStory(base, "news"))
        assertFalse(state.playStory(base.copy(kind = StoryKind.Article, streamUrl = video.streamUrl), "news"))
        assertFalse(state.isOpen)
        assertTrue(state.playStory(base.copy(streamUrl = video.streamUrl), "news"))
        assertTrue(state.showsPhoto(MediaKeys.video(1, "news")!!))
    }
}
