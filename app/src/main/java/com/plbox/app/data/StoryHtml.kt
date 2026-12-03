package com.plbox.app.data

import com.plbox.app.model.RichText
import com.plbox.app.model.StoryBlock
import com.plbox.app.model.TextSpan

/**
 * CONTENT `body` HTML → native reader blocks (docs/sources.md "PL content API body", design.md Appendix A).
 *
 * A small tolerant parser (no WebView, no library): it drops `<link>`, `<script>`, `<style>`, comments (the
 * commented-out promo pictures) and every widget it has no native form for, and turns the rest into paragraphs
 * with bold, italic and link spans, headings (h1–h6; PL uses h5 for section heads), quotes, lists, tables,
 * pictures and embed blocks. "Back to top" links and empty paragraphs are dropped. Embeds come back unresolved
 * (ids only); [NewsDesk.read] fills them in.
 */
object StoryHtml {

    fun parse(html: String?): List<StoryBlock> {
        if (html.isNullOrBlank()) return emptyList()
        val root = tree(html)
        val out = ArrayList<StoryBlock>()
        Walker(out).container(root)
        return tidy(out)
    }

    // ---- Tree --------------------------------------------------------------------------------------

    internal class Node(val tag: String, val attrs: Map<String, String>) {
        val children = ArrayList<Any>() // Node or String
        fun attr(name: String): String? = attrs[name]
        fun hasClass(c: String): Boolean = attrs["class"]?.split(' ', '\t', '\n')?.any { it == c } == true
        fun elements(): List<Node> = children.filterIsInstance<Node>()
        fun find(tag: String): Node? {
            for (c in children) if (c is Node) {
                if (c.tag == tag) return c
                c.find(tag)?.let { return it }
            }
            return null
        }
        fun findAll(tag: String, into: MutableList<Node> = ArrayList()): List<Node> {
            for (c in children) if (c is Node) {
                if (c.tag == tag) into += c
                c.findAll(tag, into)
            }
            return into
        }
        fun text(): String = buildString { collect(this@Node, this) }.replace(WS, " ").trim()
        private fun collect(n: Node, sb: StringBuilder) {
            for (c in n.children) when (c) {
                is String -> sb.append(c)
                is Node -> if (c.tag == "br") sb.append(' ') else if (c.tag !in SKIP) collect(c, sb)
            }
        }
    }

    private val WS = Regex("\\s+")
    private val VOID = setOf("br", "img", "hr", "source", "meta", "link", "input", "col", "area", "base", "wbr", "embed", "param", "track")
    private val RAW = setOf("script", "style", "noscript", "template")
    private val SKIP = setOf("script", "style", "noscript", "template", "svg", "button", "form", "select", "iframe", "source", "link", "meta", "colgroup", "col")
    private val BLOCK = setOf(
        "p", "div", "section", "article", "header", "footer", "aside", "main", "nav", "figure", "figcaption", "blockquote",
        "ul", "ol", "li", "table", "thead", "tbody", "tfoot", "tr", "td", "th", "h1", "h2", "h3", "h4", "h5", "h6",
        "picture", "img", "iframe", "hr", "dl", "dt", "dd", "pre",
    )
    private val HEADINGS = setOf("h1", "h2", "h3", "h4", "h5", "h6")

    internal fun tree(html: String): Node {
        val root = Node("#root", emptyMap())
        val stack = ArrayList<Node>().apply { add(root) }
        var i = 0
        val n = html.length
        fun top() = stack.last()
        fun closeTo(tag: String): Boolean {
            val at = stack.indexOfLast { it.tag == tag }
            if (at <= 0) return false
            while (stack.size > at) stack.removeAt(stack.size - 1)
            return true
        }
        while (i < n) {
            val c = html[i]
            if (c != '<') {
                val end = html.indexOf('<', i).let { if (it < 0) n else it }
                top().children += decode(html.substring(i, end))
                i = end
                continue
            }
            when {
                html.startsWith("<!--", i) -> {
                    val end = html.indexOf("-->", i + 4)
                    i = if (end < 0) n else end + 3
                }
                i + 1 < n && (html[i + 1] == '!' || html[i + 1] == '?') -> {
                    val end = html.indexOf('>', i)
                    i = if (end < 0) n else end + 1
                }
                i + 1 < n && html[i + 1] == '/' -> {
                    val end = html.indexOf('>', i)
                    val name = html.substring(i + 2, if (end < 0) n else end).trim().lowercase()
                    closeTo(name)
                    i = if (end < 0) n else end + 1
                }
                i + 1 < n && html[i + 1].isLetter() -> {
                    val (tag, next, closed) = openTag(html, i)
                    i = next
                    val name = tag.tag
                    // Implicit closes: a block element ends an open paragraph; li, tr, td/th end their open siblings.
                    if (name in BLOCK && top().tag == "p") stack.removeAt(stack.size - 1)
                    if (name == "li") closeSibling(stack, "li", setOf("ul", "ol"))
                    if (name == "tr") closeSibling(stack, "tr", setOf("table", "thead", "tbody", "tfoot"))
                    if (name == "td" || name == "th") { closeSibling(stack, "td", setOf("tr")); closeSibling(stack, "th", setOf("tr")) }
                    top().children += tag
                    if (name in RAW) {
                        val close = html.indexOf("</$name", i, ignoreCase = true)
                        i = if (close < 0) n else html.indexOf('>', close).let { if (it < 0) n else it + 1 }
                    } else if (name !in VOID && !closed) {
                        stack += tag
                    }
                }
                else -> {
                    top().children += "<"
                    i++
                }
            }
        }
        return root
    }

    private fun closeSibling(stack: ArrayList<Node>, tag: String, scope: Set<String>) {
        for (k in stack.indices.reversed()) {
            val t = stack[k].tag
            if (t == tag) { while (stack.size > k) stack.removeAt(stack.size - 1); return }
            if (t in scope) return
        }
    }

    /** Reads `<name a="b" c d='e'>` from [start]; returns the node, the index after `>`, and whether it was `/>`. */
    private fun openTag(s: String, start: Int): Triple<Node, Int, Boolean> {
        var i = start + 1
        val n = s.length
        val nameStart = i
        while (i < n && (s[i].isLetterOrDigit() || s[i] == '-' || s[i] == ':')) i++
        val name = s.substring(nameStart, i).lowercase()
        val attrs = LinkedHashMap<String, String>()
        var selfClosed = false
        while (i < n) {
            while (i < n && s[i].isWhitespace()) i++
            if (i >= n) break
            if (s[i] == '>') { i++; break }
            if (s[i] == '/' ) {
                if (i + 1 < n && s[i + 1] == '>') { selfClosed = true; i += 2; break }
                i++; continue
            }
            val aStart = i
            while (i < n && !s[i].isWhitespace() && s[i] != '=' && s[i] != '>' && !(s[i] == '/' && i + 1 < n && s[i + 1] == '>')) i++
            val aName = s.substring(aStart, i).lowercase()
            while (i < n && s[i].isWhitespace()) i++
            var value = ""
            if (i < n && s[i] == '=') {
                i++
                while (i < n && s[i].isWhitespace()) i++
                if (i < n && (s[i] == '"' || s[i] == '\'')) {
                    val q = s[i]
                    val end = s.indexOf(q, i + 1).let { if (it < 0) n else it }
                    value = s.substring(i + 1, end)
                    i = (end + 1).coerceAtMost(n)
                } else {
                    val vStart = i
                    while (i < n && !s[i].isWhitespace() && s[i] != '>') i++
                    value = s.substring(vStart, i)
                }
            }
            if (aName.isNotEmpty()) attrs[aName] = decode(value)
        }
        return Triple(Node(name, attrs), i, selfClosed)
    }

    private val ENTITIES = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "rsquo" to "’", "lsquo" to "‘", "rdquo" to "”", "ldquo" to "“", "ndash" to "–",
        "mdash" to "—", "hellip" to "…", "pound" to "£", "euro" to "€", "eacute" to "é",
        "aacute" to "á", "iacute" to "í", "oacute" to "ó", "uacute" to "ú", "ntilde" to "ñ", "uuml" to "ü",
        "ouml" to "ö", "auml" to "ä", "ccedil" to "ç", "egrave" to "è", "agrave" to "à", "copy" to "©", "deg" to "°",
        "times" to "×", "frac12" to "½", "middot" to "·", "bull" to "•", "laquo" to "«", "raquo" to "»",
    )
    private val ENTITY = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z][a-zA-Z0-9]*);")

    internal fun decode(s: String): String {
        if ('&' !in s) return s
        return ENTITY.replace(s) { m ->
            val e = m.groupValues[1]
            when {
                e.startsWith("#x") || e.startsWith("#X") -> e.substring(2).toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: m.value
                e.startsWith("#") -> e.substring(1).toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value
                else -> ENTITIES[e] ?: ENTITIES[e.lowercase()] ?: m.value
            }
        }
    }

    // ---- Blocks ------------------------------------------------------------------------------------

    private class Walker(private val out: MutableList<StoryBlock>) {
        private var rich = RichBuilder()

        fun flush() {
            val t = rich.build()
            rich = RichBuilder()
            if (t.isBlank) return
            val lines = t.text.split('\n')
            // "- one<br>- two" paragraphs are lists in all but name.
            if (lines.size >= 2 && lines.count { it.isNotBlank() } >= 2 && lines.filter { it.isNotBlank() }.all { BULLET.matches(it) }) {
                out += StoryBlock.Bullets(splitBullets(t), ordered = false)
            } else {
                out += StoryBlock.Paragraph(t)
            }
        }

        fun container(node: Node) {
            for (c in node.children) when (c) {
                is String -> rich.text(c)
                is Node -> element(c)
            }
        }

        private fun element(e: Node) {
            val tag = e.tag
            when {
                tag in SKIP && tag != "iframe" -> Unit
                e.hasClass("u-hide") -> Unit
                e.attr("data-widget") != null -> { flush(); widget(e)?.let { out += it } }
                tag == "iframe" -> { flush(); iframe(e)?.let { out += it } }
                tag in HEADINGS -> {
                    flush()
                    val t = e.text()
                    if (t.isNotBlank()) out += StoryBlock.Heading(t)
                }
                tag == "blockquote" -> { flush(); quote(e)?.let { out += it } }
                tag == "ul" || tag == "ol" -> {
                    flush()
                    val items = e.elements().filter { it.tag == "li" }.map { li -> RichBuilder().also { it.inline(li) }.build() }.filterNot { it.isBlank }
                    if (items.isNotEmpty()) out += StoryBlock.Bullets(items, ordered = tag == "ol")
                }
                tag == "table" -> { flush(); table(e)?.let { out += it } }
                tag == "img" -> { flush(); picture(e, null)?.let { out += it } }
                tag == "picture" || tag == "figure" -> {
                    flush()
                    val img = if (tag == "img") e else e.find("img")
                    val caption = e.find("figcaption")?.text()?.takeIf { it.isNotBlank() }
                    img?.let { picture(it, caption) }?.let { out += it }
                }
                tag == "p" || tag == "div" || tag == "section" || tag == "article" || tag == "header" || tag == "footer" ||
                    tag == "aside" || tag == "main" || tag == "li" || tag == "dl" || tag == "dt" || tag == "dd" || tag == "pre" ||
                    tag == "figcaption" -> {
                    flush()
                    container(e)
                    flush()
                }
                tag == "hr" -> flush()
                // An inline element wrapping blocks (a linked picture, a span around a widget) is walked as a container.
                hasBlock(e) -> container(e)
                else -> rich.child(e)
            }
        }

        private fun hasBlock(e: Node): Boolean =
            e.children.any { it is Node && (it.tag in BLOCK || it.attr("data-widget") != null || hasBlock(it)) }

        private fun widget(e: Node): StoryBlock? {
            val w = e.attr("data-widget") ?: return null
            return when {
                w.startsWith("match-card") -> e.attr("data-match-reference")?.trim()?.takeIf { it.all(Char::isDigit) && it.isNotEmpty() }?.let { StoryBlock.MatchCard(it) }
                w.startsWith("article/") -> e.attr("data-article-reference")?.trim()?.toLongOrNull()?.let { StoryBlock.Article(it) }
                w.startsWith("embedded-video-player") -> e.attr("data-video-id")?.trim()?.toLongOrNull()?.let { StoryBlock.Video(it) }
                w.startsWith("gallery/") -> e.attr("data-media-id")?.trim()?.toLongOrNull()
                    ?.takeIf { e.attr("data-media-type").let { t -> t == null || t.equals("photo", true) } }
                    ?.let { StoryBlock.Photo(it) }
                w.startsWith("standings-table") -> StoryBlock.Standings(e.attr("data-title")?.trim()?.takeIf { it.isNotEmpty() } ?: "Premier League table")
                else -> null
            }
        }

        private fun iframe(e: Node): StoryBlock? {
            val src = e.attr("src") ?: return null
            val yt = YOUTUBE.find(src)?.groupValues?.get(1) ?: return null
            return StoryBlock.Social("YouTube", e.attr("title")?.takeIf { it.isNotBlank() && !it.equals("YouTube video player", true) }, null, "https://www.youtube.com/watch?v=$yt")
        }

        private fun quote(e: Node): StoryBlock? {
            if (e.hasClass("twitter-tweet")) {
                val p = e.find("p")
                val text = p?.let { para ->
                    RichBuilder().also { it.inline(para) }.build().text
                        .replace(PIC_LINK, "").replace(TCO, "").replace(WS, " ").trim()
                }?.takeIf { it.isNotBlank() }
                val links = e.findAll("a")
                val status = links.lastOrNull { STATUS.containsMatchIn(it.attr("href").orEmpty()) }?.attr("href")?.substringBefore('?')
                val author = e.children.filterIsInstance<String>().joinToString(" ").replace(WS, " ").trim()
                    .trimStart('—', '-', ' ').trim().takeIf { it.isNotEmpty() }
                val url = status ?: return text?.let { StoryBlock.Quote(RichText(it), author) }
                return StoryBlock.Social("X", text, author, url.replace("twitter.com", "x.com"))
            }
            if (e.hasClass("instagram-media")) {
                val url = (e.attr("data-instgrm-permalink") ?: e.findAll("a").firstOrNull()?.attr("href"))?.substringBefore('?') ?: return null
                return StoryBlock.Social("Instagram", null, null, url)
            }
            val b = RichBuilder()
            b.inline(e)
            val t = b.build()
            return if (t.isBlank) null else StoryBlock.Quote(t, null)
        }

        private fun table(e: Node): StoryBlock? {
            val rows = e.findAll("tr")
            if (rows.isEmpty()) return null
            fun cells(tr: Node) = tr.elements().filter { it.tag == "td" || it.tag == "th" }
            val first = rows.first()
            val headed = cells(first).isNotEmpty() && cells(first).all { it.tag == "th" }
            val header = if (headed) cells(first).map { it.text() } else null
            val body = (if (headed) rows.drop(1) else rows).map { r -> cells(r).map { it.text() } }.filter { r -> r.any { it.isNotBlank() } }
            if (body.isEmpty()) return null
            return StoryBlock.Grid(header?.takeIf { h -> h.any { it.isNotBlank() } }, body)
        }

        private fun picture(img: Node, caption: String?): StoryBlock? {
            val src = (img.attr("src") ?: img.attr("data-src"))?.trim() ?: return null
            if (!src.startsWith("http")) return null
            val base = src.substringBefore('?')
            if (base.endsWith(".svg", true) || base.endsWith(".gif", true)) return null
            val alt = img.attr("alt")?.trim()?.takeIf { it.isNotEmpty() && it.contains(' ') }
            return StoryBlock.Picture(base, caption ?: alt)
        }
    }

    /** Builds one [RichText] from inline content: whitespace collapsed, `<br>` → newline, styles as spans. */
    private class RichBuilder {
        private val sb = StringBuilder()
        private val spans = ArrayList<TextSpan>()

        fun text(raw: String) {
            var t = raw.replace(WS, " ")
            if (sb.isEmpty() || sb.last() == ' ' || sb.last() == '\n') t = t.trimStart()
            sb.append(t)
        }

        fun inline(e: Node) {
            for (c in e.children) when (c) {
                is String -> text(c)
                is Node -> child(c)
            }
        }

        fun child(c: Node) {
            when {
                c.tag == "br" -> {
                    while (sb.isNotEmpty() && sb.last() == ' ') sb.setLength(sb.length - 1)
                    sb.append('\n')
                }
                c.tag in SKIP -> Unit
                else -> {
                    var start = sb.length
                    inline(c)
                    var end = sb.length
                    // Spans hug their words: "<a>Newcastle United </a>" underlines no trailing space.
                    while (end > start && sb[end - 1].isWhitespace()) end--
                    while (start < end && sb[start].isWhitespace()) start++
                    if (end > start) when (c.tag) {
                        "strong", "b" -> spans += TextSpan(start, end, bold = true)
                        "em", "i" -> spans += TextSpan(start, end, italic = true)
                        "a" -> c.attr("href")?.trim()?.takeIf { it.startsWith("http") }?.let { spans += TextSpan(start, end, link = it) }
                    }
                }
            }
        }

        fun build(): RichText {
            // Trim trailing whitespace/newlines and leading newlines; clip spans to the result.
            var end = sb.length
            while (end > 0 && sb[end - 1].isWhitespace()) end--
            var start = 0
            while (start < end && sb[start].isWhitespace()) start++
            val text = sb.substring(start, end).replace(" ", " ")
            val clipped = spans.mapNotNull { s ->
                val a = (s.start - start).coerceIn(0, text.length)
                val b = (s.end - start).coerceIn(0, text.length)
                if (b > a) s.copy(start = a, end = b) else null
            }
            return RichText(text, clipped)
        }
    }

    private val BULLET = Regex("^\\s*[-•–]\\s+.+")
    private val YOUTUBE = Regex("youtube(?:-nocookie)?\\.com/embed/([A-Za-z0-9_-]{6,})")
    private val PIC_LINK = Regex("pic\\.twitter\\.com/\\S+")
    private val TCO = Regex("https?://t\\.co/\\S+")
    private val STATUS = Regex("(twitter|x)\\.com/[^/]+/status/\\d+")

    /** Splits a "- a\n- b" paragraph into list items, rebasing its spans. */
    private fun splitBullets(t: RichText): List<RichText> {
        val items = ArrayList<RichText>()
        var lineStart = 0
        for (line in t.text.split('\n')) {
            val lineEnd = lineStart + line.length
            if (line.isNotBlank()) {
                val m = Regex("^\\s*[-•–]\\s+").find(line)
                val from = lineStart + (m?.value?.length ?: 0)
                var to = lineEnd
                while (to > from && t.text[to - 1].isWhitespace()) to--
                val spans = t.spans.mapNotNull { s ->
                    val a = maxOf(s.start, from)
                    val b = minOf(s.end, to)
                    if (b > a) s.copy(start = a - from, end = b - from) else null
                }
                items += RichText(t.text.substring(from, to), spans)
            }
            lineStart = lineEnd + 1
        }
        return items
    }

    private val BACK_TO_TOP = Regex("^back to top$", RegexOption.IGNORE_CASE)

    /** Drops "Back to top", empty and duplicate-adjacent blocks; merges nothing else. */
    private fun tidy(blocks: List<StoryBlock>): List<StoryBlock> {
        val out = ArrayList<StoryBlock>(blocks.size)
        for (b in blocks) {
            if (b is StoryBlock.Paragraph && (BACK_TO_TOP.matches(b.text.text.trim()) || b.text.text.isBlank())) continue
            if (b is StoryBlock.Paragraph && b.text.spans.any { it.link?.contains("#TOP") == true } && b.text.text.length < 20) continue
            if (out.isNotEmpty() && out.last() == b) continue
            out += b
        }
        return out
    }
}

/** Where a link inside a story goes: in-app for PL clubs, players, matches, stories and videos; the web otherwise. */
sealed interface StoryLink {
    data class Club(val id: String) : StoryLink
    data class Player(val id: String) : StoryLink
    data class Match(val id: String) : StoryLink
    data class News(val id: Long) : StoryLink
    data class Video(val id: Long) : StoryLink
    data object Table : StoryLink
    data class Web(val url: String) : StoryLink

    companion object {
        private val PL = Regex("^https?://(?:www\\.)?premierleague\\.com/(?:en/)?([a-z-]+)(?:/(\\d+))?", RegexOption.IGNORE_CASE)

        fun of(url: String): StoryLink {
            val m = PL.find(url) ?: return Web(url)
            val (section, id) = m.destructured
            return when (section.lowercase()) {
                "clubs" -> if (id.isNotEmpty()) Club(id) else Web(url)
                "players" -> if (id.isNotEmpty()) Player(id) else Web(url)
                "match" -> if (id.isNotEmpty()) Match(id) else Web(url)
                "news" -> id.toLongOrNull()?.let(::News) ?: Web(url)
                "video" -> id.toLongOrNull()?.let(::Video) ?: Web(url)
                "tables" -> Table
                else -> Web(url)
            }
        }
    }
}
