package com.plbox.app.model

import java.time.Instant

/** What a story is, for layout: a PL article (native reader), a club or partner link (opens their site), or a video. */
enum class StoryKind { Article, Link, Video }

/**
 * One CONTENT item as the News tab and the Story sheet use it (design.md 3.9, docs/sources.md "PL content API
 * body"). Built from `text/EN` and `video/EN` items; [body] is the raw HTML, parsed only when the story is opened.
 */
data class Story(
    val id: Long,
    val kind: StoryKind,
    val title: String,
    /** Summary or description, trimmed; null when blank. */
    val summary: String?,
    val published: Instant,
    /** Base image URL (no query); size it with `Images.sized`. */
    val image: String?,
    /** The lead photo's own title, used as its content description. */
    val imageAlt: String?,
    val author: String?,
    /** CONTENT `duration`: reading time for text (seconds), running time for video. */
    val durationSeconds: Int?,
    /** The premierleague.com page for this item. */
    val webUrl: String,
    /** Where a club or partner item lives (their site); null for PL-authored items. */
    val hotlink: String?,
    /** Raw `body` HTML (PL-authored text only). */
    val body: String?,
    val clubIds: List<String>,
    val matchIds: List<String>,
    val playerIds: List<String>,
    /** Tag labels as the API gives them (`label:News`, `External`, …). */
    val tags: List<String>,
    /** A video's HLS master (`additionalInfo.mediaKindStreamingUrl`): it plays in-app (content.md E6). */
    val streamUrl: String? = null,
    /** CONTENT `lastModified`: a match report is created days early and filled after full time (A7). */
    val updated: Instant? = null,
    /** Words in the reader-visible body (0 when there is none). */
    val bodyWords: Int = 0,
) {
    val hasBody: Boolean get() = !body.isNullOrBlank()

    /** The host a [Link] story opens on ("tottenhamhotspur.com"), for the button label. */
    val linkHost: String?
        get() = hotlink?.let { runCatching { java.net.URI(it).host }.getOrNull() }?.removePrefix("www.")

    /**
     * Whole minutes to read, for articles only: from [durationSeconds], or from the body at 200 words a minute when
     * that is longer (A7: a report's duration is set while it is still an empty shell).
     */
    val readMinutes: Int?
        get() {
            if (kind != StoryKind.Article) return null
            val stated = durationSeconds?.takeIf { it >= 60 }?.let { (it + 30) / 60 }
            val counted = bodyWords.takeIf { it > 0 }?.let { maxOf(1, (it + 199) / 200) }
            return listOfNotNull(stated, counted).maxOrNull()
        }
}

/** A run of styled text inside a paragraph, list item or quote. Offsets are into [RichText.text]. */
data class TextSpan(val start: Int, val end: Int, val bold: Boolean = false, val italic: Boolean = false, val link: String? = null)

data class RichText(val text: String, val spans: List<TextSpan> = emptyList()) {
    val isBlank: Boolean get() = text.isBlank()
}

/** The native reader's building blocks (design.md Appendix A: paragraphs, headings, images, embeds as cards). */
sealed interface StoryBlock {
    data class Paragraph(val text: RichText) : StoryBlock
    data class Heading(val text: String) : StoryBlock
    data class Quote(val text: RichText, val cite: String?) : StoryBlock
    data class Bullets(val items: List<RichText>, val ordered: Boolean) : StoryBlock
    data class Picture(val url: String, val caption: String?) : StoryBlock
    data class Grid(val header: List<String>?, val rows: List<List<String>>) : StoryBlock

    /** An embedded match card (`data-match-reference`). */
    data class MatchCard(val matchId: String, val match: Match? = null) : StoryBlock

    /** Another PL story (`data-article-reference`, or a resolved `/news/{id}` link card). */
    data class Article(val id: Long, val story: Story? = null) : StoryBlock

    /** An embedded PL video (`data-video-id`). */
    data class Video(val id: Long, val story: Story? = null) : StoryBlock

    /** A gallery or photo widget (`data-media-id`), resolved to its image. */
    data class Photo(val id: Long, val url: String? = null, val caption: String? = null) : StoryBlock

    /** A social post (tweet, Instagram) as a card: the text when there is some, and the link. */
    data class Social(val network: String, val text: String?, val author: String?, val url: String) : StoryBlock

    /** The standings widget, shown as a link to the Table tab. */
    data class Standings(val title: String) : StoryBlock
}
