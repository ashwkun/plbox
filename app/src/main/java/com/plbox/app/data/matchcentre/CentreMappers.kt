package com.plbox.app.data.matchcentre

import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.Half
import com.plbox.app.model.MatchPeriod
import com.plbox.app.model.Official
import com.plbox.app.model.PersonName
import java.time.Duration
import java.time.Instant

/** Payload → model for the Match centre's extra data. Pure, unit-tested against recorded JSON. */
object CentreMappers {

    // ---- COMMENTARY ----------------------------------------------------------------------------

    fun commentary(entries: List<CommentaryEntryDto>): List<CommentaryLine> = entries.mapNotNull { c ->
        val text = c.comment.trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        CommentaryLine(
            type = c.type.orEmpty().trim().lowercase(),
            time = c.time?.trim()?.takeIf { it.isNotEmpty() },
            text = text,
            at = PlMappers.localInstant(c.timestamp),
            team1 = c.team1?.takeIf { it.isNotBlank() },
            team2 = c.team2?.takeIf { it.isNotBlank() },
            player1 = c.player1?.takeIf { it.isNotBlank() },
            player2 = c.player2?.takeIf { it.isNotBlank() },
        )
    }

    /** Newest first, one copy of each entry (pages overlap when the feed moves between requests). */
    fun newestFirst(lines: List<CommentaryLine>): List<CommentaryLine> =
        lines.distinctBy { it.key }.sortedWith(compareByDescending<CommentaryLine> { it.at ?: Instant.MIN }.thenByDescending { it.minuteValue ?: -1 })

    // ---- MOMENTUM ------------------------------------------------------------------------------

    fun momentum(dto: MomentumCentreDto): MomentumFacts {
        val live = dto.liveData ?: return MomentumFacts.EMPTY
        fun half(periodId: Int) = if (periodId >= 2) Half.Second else Half.First
        fun at(s: String?) = s?.let { runCatching { Instant.parse(it) }.getOrNull() }
        val threat = live.predictions.filter { it.type.equals("Momentum", true) }.mapNotNull { p ->
            val h = p.prediction.firstOrNull { it.type.equals("Home", true) }?.probability?.toFloatOrNull()
            val a = p.prediction.firstOrNull { it.type.equals("Away", true) }?.probability?.toFloatOrNull()
            val c = p.prediction.firstOrNull { it.type.equals("Combined", true) }?.probability?.toFloatOrNull()
            when {
                h != null && a != null -> ThreatPoint(half(p.periodId), p.timeMin, h, a)
                c != null -> ThreatPoint(half(p.periodId), p.timeMin, c.coerceAtLeast(0f), (-c).coerceAtLeast(0f))
                else -> null
            }
        }.distinctBy { it.half to it.minute }.sortedWith(compareBy({ it.half }, { it.minute }))
        val details = live.matchDetails
        val periods = details?.period.orEmpty().mapNotNull { p ->
            val start = at(p.start) ?: return@mapNotNull null
            MatchPeriod(p.id, start, at(p.end), p.announcedInjuryTime?.takeIf { it > 0 }?.let { (it + 59) / 60 })
        }
        val lengths = details?.period.orEmpty().mapNotNull { p -> p.lengthMin?.takeIf { it > 0 }?.let { p.id to it } }.toMap()
        return MomentumFacts(
            threat = threat,
            periods = periods,
            lengths = lengths,
            goals = live.goal.map { g ->
                MomentumGoal(g.opContestantId.orEmpty(), half(g.periodId), g.timeMin, g.opScorerId, g.scorerName, g.opAssistPlayerId, g.assistPlayerName, g.type, at(g.timestamp))
            },
            cards = live.card.map { c ->
                MomentumCard(c.opContestantId.orEmpty(), half(c.periodId), c.timeMin, c.opPlayerId, c.playerName, c.type, c.cardReason?.trim()?.takeIf { it.isNotEmpty() }, at(c.timestamp))
            },
            subs = live.substitute.map { s ->
                MomentumSub(s.opContestantId.orEmpty(), half(s.periodId), s.timeMin, s.opPlayerOnId, s.playerOnName, s.opPlayerOffId, s.playerOffName, s.subReason?.trim()?.takeIf { it.isNotEmpty() }, at(s.timestamp))
            },
            officials = live.matchDetailsExtra?.matchOfficial.orEmpty().mapNotNull { o ->
                val name = listOfNotNull(o.firstName, o.lastName).joinToString(" ").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                Official(officialRole(o.type), name)
            },
            attendance = live.matchDetailsExtra?.attendance?.takeIf { it > 0 },
        )
    }

    /** MOMENTUM official types in our words: "Main" → "Referee"; the rest as given. */
    private fun officialRole(type: String?): String = when (type?.trim()?.lowercase()) {
        "main" -> "Referee"
        "video assistant referee" -> "VAR"
        "assistant var official" -> "Assistant VAR"
        null, "" -> ""
        else -> type.trim()
    }

    // ---- CONTENT (A.3) -------------------------------------------------------------------------

    /**
     * Classifies a match's CONTENT feed (A.3): drop promotions, games, giveaways, fantasy, votes and shells;
     * keep the rest with the first class that fits. Items not yet published at [now] are left out (a Report shell
     * counts as filled only from its `lastModified`). [kickoff] and [fullTime] (null before FT) bound the windows.
     */
    fun content(
        dto: ContentFeedDto,
        matchId: String,
        kickoff: Instant,
        fullTime: Instant?,
        lineupsAt: Instant?,
        now: Instant,
    ): List<ContentItem> = dto.content.mapNotNull { c -> classify(c, matchId, kickoff, fullTime, lineupsAt, now) }
        .distinctBy { it.id }

    fun classify(
        c: ContentEntryDto,
        matchId: String,
        kickoff: Instant,
        fullTime: Instant?,
        lineupsAt: Instant?,
        now: Instant,
    ): ContentItem? {
        val title = c.title.trim()
        if (title.isEmpty()) return null
        val published = c.date?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
        if (published.isAfter(now)) return null
        val tags = c.tags.mapNotNull { it.label?.trim() }
        val lower = tags.map { it.lowercase() }
        val hotlink = c.hotlinkUrl?.trim()?.takeIf { it.startsWith("http") }
        val modified = c.lastModified?.let(Instant::ofEpochMilli)
        val bodyFilled = !c.body.isNullOrBlank() && (modified == null || !modified.isAfter(now))
        val matchRefs = c.references.filter { it.type == "SDP_FOOTBALL_MATCH" }
        val refsThis = matchRefs.any { it.sid == matchId }

        // Always drop.
        val promo = (tags.isEmpty() && hotlink != null && (hotlink.contains("utm_campaign=app") || hotlink.contains("utm_medium=app") ||
            hotlink.contains("play.google.com") || hotlink.contains("apps.apple.com") || hotlink.contains("ffc.mobi/app"))) ||
            title.startsWith("Download", ignoreCase = true)
        val game = "content-type:game" in lower || "label:gaming" in lower || "series:gaming" in lower || "label:giveaways" in lower ||
            title.startsWith("Win ") || "series:fantasy" in lower || "label:fantasy premier league" in lower || "subtitletheme - fpl" in lower
        val vote = lower.any { it.endsWith("-award") } && VOTE.any { title.startsWith(it, ignoreCase = true) }
        val shell = c.summary.isNullOrBlank() && c.description.isNullOrBlank() && hotlink == null && c.leadMedia == null && !bodyFilled
        if (promo || game || vote || shell) return null

        val image = (c.leadMedia?.onDemandUrl ?: c.leadMedia?.imageUrl)?.substringBefore('?')
        val url = hotlink ?: "https://www.premierleague.com/en/news/${c.id}${c.titleUrlSegment?.let { "/$it" }.orEmpty()}"
        val summary = (c.summary ?: c.description)?.trim()?.takeIf { it.isNotEmpty() } ?: if (bodyFilled) firstParagraph(c.body) else null
        fun item(cls: ContentClass) = ContentItem(c.id, cls, title, summary, url, image, published)

        // Live blog, whatever its references.
        if (title.startsWith("LIVE", ignoreCase = false) || hotlink?.trimEnd('/')?.endsWith("/blog") == true) {
            return if (refsThis) item(ContentClass.LiveBlog) else null
        }
        val specific = refsThis && matchRefs.size <= 2 &&
            !published.isBefore(kickoff.minus(Duration.ofDays(7))) && !published.isAfter(kickoff.plus(Duration.ofDays(2)))
        val ft = fullTime
        val reportTagged = "match report" in lower || title.contains("report", ignoreCase = true)
        val youtube = hotlink != null && (hotlink.contains("youtu.be/") || hotlink.contains("youtube.com/"))
        return when {
            // Highlights: tagged, or (verified on 2645198) a club's YouTube video of the match published after kick-off.
            refsThis && ("highlights" in lower || "label:match highlights" in lower ||
                (youtube && matchRefs.size <= 2 && published.isAfter(kickoff))) -> item(ContentClass.Highlights)
            // The match report: the "Report" shell once its body is filled (dated before kick-off, so no window).
            refsThis && reportTagged && "match report" in lower && bodyFilled -> item(ContentClass.Report)
            !specific -> null
            "clubteamnews" in lower || "franchise:injury-news" in lower || title.contains("team news", ignoreCase = true) -> item(ContentClass.TeamNews)
            lineupsAt != null && Duration.between(lineupsAt, published).abs() <= Duration.ofMinutes(10) -> item(ContentClass.LineupArticle)
            title.contains("postpon", ignoreCase = true) && POSTPONE_NOT.none { title.contains(it, ignoreCase = true) } &&
                !published.isBefore(kickoff.minus(Duration.ofHours(72))) -> item(ContentClass.Postponement)
            published.isBefore(kickoff) -> item(ContentClass.Preview)
            ft != null && reportTagged && !published.isBefore(ft) && !published.isAfter(ft.plus(Duration.ofHours(6))) -> item(ContentClass.Report)
            ft != null && !published.isBefore(ft) -> item(ContentClass.Reaction)
            else -> null
        }
    }

    /** The first paragraph of an article body, tags stripped, for a report with no summary. */
    fun firstParagraph(body: String?): String? {
        val b = body ?: return null
        val p = Regex("<p>(.*?)</p>", RegexOption.DOT_MATCHES_ALL).findAll(b)
            .map { it.groupValues[1].replace(Regex("<[^>]+>"), "").replace("&nbsp;", " ").replace("&amp;", "&").trim() }
            .firstOrNull { it.length > 40 }
        return p?.let { if (it.length > 220) it.take(217).substringBeforeLast(' ') + "…" else it }
    }

    private val VOTE = listOf("Vote", "Pick", "Choose", "Select")
    private val POSTPONE_NOT = listOf("not be postponed", "new date", "rearranged", "return after")

    // ---- FPL top performers (A.2) ----------------------------------------------------------------

    /**
     * TopPerformers: the fixture's BPS top 3 across both teams, mapped to PL ids through FPL_BOOT `code`, each with
     * its reason. Sorted by BPS, then goals, then FPL id; when the third place ties the next players on BPS, every
     * tied player is in, ranked "=3". Null when the fixture or its BPS isn't there.
     */
    fun topPerformers(fixture: FplFixtureDto?, boot: FplBootstrapDto?, homeId: String, awayId: String, homeScore: Int?, awayScore: Int?): TopPerformers? {
        val f = fixture ?: return null
        val b = boot ?: return null
        val elements = b.elements.associateBy { it.id }
        fun stat(id: String) = f.stats.firstOrNull { it.identifier == id }
        fun valueOf(id: String, element: Int): Int =
            stat(id)?.let { s -> (s.h + s.a).filter { it.element == element }.sumOf { it.value } } ?: 0
        val bps = stat("bps") ?: return null
        val homeSide = bps.h.map { it to true } + bps.a.map { it to false }
        if (homeSide.isEmpty()) return null
        val sorted = homeSide.sortedWith(
            compareByDescending<Pair<FplValueDto, Boolean>> { it.first.value }
                .thenByDescending { valueOf("goals_scored", it.first.element) }
                .thenBy { it.first.element },
        )
        val cut = sorted.getOrNull(2)?.first?.value
        val ranked = if (cut == null) sorted else sorted.filterIndexed { i, (v, _) -> i < 3 || v.value == cut }
        val players = ranked.mapNotNull { (v, home) ->
            val e = elements[v.element] ?: return@mapNotNull null
            val goals = valueOf("goals_scored", v.element)
            val assists = valueOf("assists", v.element)
            val penSaved = valueOf("penalties_saved", v.element)
            val saves = valueOf("saves", v.element)
            val dc = valueOf("defensive_contribution", v.element)
            val conceded = if (home) awayScore else homeScore
            val reason = when {
                goals > 0 && assists > 0 -> "${plural(goals, "goal")}, ${plural(assists, "assist")}"
                goals > 0 -> plural(goals, "goal")
                assists > 0 -> plural(assists, "assist")
                penSaved > 0 -> plural(penSaved, "penalty save")
                e.elementType == 1 && saves > 0 && conceded == 0 -> "${plural(saves, "save")}, clean sheet"
                e.elementType == 1 && saves > 0 -> plural(saves, "save")
                dc > 0 -> plural(dc, "defensive action")
                else -> "${v.value} BPS"
            }
            val first = e.firstName.trim()
            val display = e.webName.trim().ifEmpty { "$first ${e.secondName}".trim() }
            TopPerformer(
                playerId = e.code.toString(),
                name = PersonName(first, e.secondName.trim(), display),
                clubId = if (home) homeId else awayId,
                bps = v.value,
                bonus = valueOf("bonus", v.element),
                reason = reason,
                rank = 1 + sorted.count { it.first.value > v.value },
                tied = sorted.count { it.first.value == v.value } > 1,
            )
        }
        if (players.isEmpty()) return null
        return TopPerformers(players, provisional = !f.finished)
    }

    private fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
}
