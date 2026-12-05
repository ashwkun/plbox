package com.plbox.app.live

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.plbox.app.MainActivity
import com.plbox.app.R
import com.plbox.app.model.Clubs
import com.plbox.app.model.Images
import com.plbox.app.ui.theme.ClubColors
import java.util.concurrent.ConcurrentHashMap

/**
 * Renders what [AlertEngine] and [LiveUpdates] decided (design.md 5): event notifications from [AlertSpec]s, the
 * match group's InboxStyle summary, and the Live Update from a [LiveUpdateModel]. No wording happens here.
 */
class MatchNotifier(private val context: Context, private val icons: Boolean = true) {

    private val nm = NotificationManagerCompat.from(context)

    fun enabled() = nm.areNotificationsEnabled()

    // ---- Event notifications ----

    /**
     * Performs one poll's operations in order. One notification per match: every in-match fact — line-ups, kick-off, goals, red cards, half-time, full time, highlights,
     * called off — is posted to the match's one tag, so the newest replaces the last (and still alerts, unless it is
     * a silent update). An update for an older fact (a scorer named after the next goal) never overwrites a newer
     * one. No group summaries; a cancelled fact leaves the match's notification to the newest fact.
     */
    suspend fun apply(ops: List<AlertOp>) {
        for (op in ops) when (op) {
            is AlertOp.Cancel -> if (!op.tag.isMatchFact() && !op.tag.startsWith("group:")) nm.cancel(op.tag, 0)
            is AlertOp.Post -> {
                if (op.spec.summary) continue
                val spec = perMatch(op.spec)
                if (spec.tag.startsWith(MATCH_TAG) && olderThanShown(spec)) continue
                post(spec.tag, notification(spec, icon = iconFor(op.spec.tag)))
            }
        }
    }

    private fun String.isMatchFact() = MATCH_FACTS.any { startsWith(it) }

    /** A match fact on its match's one tag, out of any group, without buttons (a tap opens the right section). */
    private fun perMatch(spec: AlertSpec): AlertSpec {
        val id = spec.matchId ?: return spec
        if (!spec.tag.isMatchFact()) return spec
        return spec.copy(tag = "$MATCH_TAG$id", group = null, actions = emptyList())
    }

    /** True when the match's notification already shows a newer fact than [spec]. */
    private fun olderThanShown(spec: AlertSpec): Boolean {
        val at = spec.at?.toEpochMilli() ?: return false
        val shown = runCatching {
            context.getSystemService(NotificationManager::class.java).activeNotifications.firstOrNull { it.tag == spec.tag }
                ?.notification?.extras?.getLong(EXTRA_FACT_AT, 0L)
        }.getOrNull()?.takeIf { it > 0L } ?: return false
        return shown > at
    }

    @SuppressLint("MissingPermission")
    private fun post(tag: String, n: Notification) {
        if (enabled()) runCatching { nm.notify(tag, 0, n) }
    }

    /**
     * The small icon says what happened: the ball for a goal (or one ruled out), on the scorer's club colour, a red card, the
     * whistle at kick-off, a timer at half-time, the chequered flag at full time, the line-up, play for highlights,
     * a crossed calendar when called off, a calendar for a moved fixture, news, a trophy; else the "90′" mark.
     */
    private fun iconFor(tag: String): Int = when {
        // A goal is the ball, on a circle in the scoring club's colour (setColor from the alert's colourClub).
        tag.startsWith("goal:") || tag == "test" -> R.drawable.ic_ball
        tag.startsWith("red:") -> R.drawable.ic_red_card
        tag.startsWith("ko:") -> R.drawable.ic_whistle
        tag.startsWith("ht:") -> R.drawable.ic_half_time
        tag.startsWith("ft:") -> R.drawable.ic_full_time
        tag.startsWith("lineups:") -> R.drawable.ic_groups_fill
        tag.startsWith("hl:") -> R.drawable.ic_play_arrow
        tag.startsWith("off:") -> R.drawable.ic_called_off
        tag.startsWith("fx:") -> R.drawable.ic_fixture_change
        tag.startsWith("tn:") || tag.startsWith("ban:") -> R.drawable.ic_newspaper_fill
        tag.startsWith("award:") -> R.drawable.ic_emoji_events_fill
        else -> R.drawable.ic_notification
    }

    /** One catalogue notification (content.md 6.3), styled per design.md 5.1. */
    suspend fun notification(spec: AlertSpec, icon: Int = iconFor(spec.tag)): Notification {
        val b = NotificationCompat.Builder(context, spec.channel)
            .setSmallIcon(icon)
            .setColor(colour(spec.colourClub))
            .setContentTitle(spec.title)
            .setContentText(spec.text)
            .setSubText(spec.subText)
            .setContentIntent(open(spec.link))
            .setDeleteIntent(spec.matchId?.let { AlarmReceiver.dismissed(context, it, spec.tag) })
            .setAutoCancel(true)
            .setOnlyAlertOnce(spec.onlyAlertOnce)
            .setSilent(spec.silent)
            .setCategory(if (spec.channel == Channels.NEWS) NotificationCompat.CATEGORY_RECOMMENDATION else NotificationCompat.CATEGORY_EVENT)
            // A silent post never peeks (the match on screen, catch-up, corrections): high priority only when it sounds.
            .setPriority(if (spec.channel == Channels.GOALS && !spec.silent) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
        spec.at?.let { b.setWhen(it.toEpochMilli()).setShowWhen(true).addExtras(android.os.Bundle().apply { putLong(EXTRA_FACT_AT, it.toEpochMilli()) }) }
        spec.group?.let { b.setGroup(it).setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN) }
        spec.bigText?.let { b.setStyle(NotificationCompat.BigTextStyle().bigText(it)) }
        spec.icon?.let { icon -> largeIcon(icon)?.let(b::setLargeIcon) }
        for (a in spec.actions) b.addAction(0, a.label, action(a))
        return b.build()
    }

    /** The match group's summary: InboxStyle over the group's notifications, newest first. */
    private fun summary(spec: AlertSpec): Notification {
        val members = runCatching {
            context.getSystemService(NotificationManager::class.java).activeNotifications
                .filter { it.notification.group == spec.group && it.tag != spec.tag }
                .sortedByDescending { it.notification.`when` }
                .mapNotNull { it.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() }
        }.getOrDefault(emptyList())
        val inbox = NotificationCompat.InboxStyle().setBigContentTitle(spec.title).setSummaryText(spec.text)
        members.take(6).forEach(inbox::addLine)
        return NotificationCompat.Builder(context, spec.channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(colour(spec.colourClub))
            .setContentTitle(spec.title)
            .setContentText(spec.text)
            .setStyle(inbox)
            .setGroup(spec.group)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(open(spec.link))
            .build()
    }

    // ---- The Live Update ----

    /**
     * The pinned live notification (content.md 6.4, design.md 5.3): promoted ongoing on Android 16 with a
     * two-segment ProgressStyle, crests as start and end icons, goal and red-card points and the status chip;
     * on Android 12–15 the same content as an ordinary ongoing, silent notification.
     */
    suspend fun live(model: LiveUpdateModel, promote: Boolean): Notification {
        val b = NotificationCompat.Builder(context, Channels.LIVE)
            // A live match: the scoreboard in the status bar and on the notification (a ball reads as a cog at 18 dp;
            // it stays as the tracker on the progress bar, where it is drawn large).
            .setSmallIcon(R.drawable.ic_scoreboard_fill)
            .setColor(BRAND)
            .setContentTitle(model.title)
            .setContentText(model.text)
            .setSubText(model.subText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setContentIntent(open("plbox://match/${model.matchId}?section=live"))
            .setDeleteIntent(AlarmReceiver.dismissed(context, model.matchId, "live:${model.matchId}"))
            .setRequestPromotedOngoing(promote && promotionSupported)
            .setStyle(progress(model))
        if (model.countdownTo != null) {
            b.setShowWhen(true).setWhen(model.countdownTo.toEpochMilli()).setUsesChronometer(true).setChronometerCountDown(true)
        } else {
            b.setShowWhen(false)
        }
        chip(b, model)
        if (!model.muted) b.addAction(0, AlertCopy.MUTE, AlarmReceiver.mute(context, model.matchId))
        b.addAction(0, AlertCopy.UNPIN, AlarmReceiver.unpin(context, model.matchId))
        return b.build()
    }

    /**
     * The bar tells the match. Android draws the bar itself from a description — stretches with
     * a colour, and square markers with a colour — so the app can't draw balls or circles on it. Within that:
     * - every goal is its own short block, cut out of the line by a break on each side and coloured in the scoring
     *   club's colour (a small team-coloured tick at the minute); the rest of the bar is a neutral grey that is no
     *   club's colour, and the crests
     *   at the ends say whose colour is whose;
     * - red cards are red square markers (a red square is a red card); goals have no marker;
     * - the filled part is the time played, the text names every event.
     */
    private suspend fun progress(model: LiveUpdateModel): NotificationCompat.ProgressStyle {
        val max = model.max
        // The two clubs' colours, kept apart from each other (the clash rule for data colours) on a light card.
        val (homeColour, awayColour) = ClubColors.dataPair(
            Clubs.get(model.homeClub).palette, Clubs.get(model.awayClub).palette, Color.White, dark = false, fallback = Color(BRAND),
        ).let { (h, a) -> h.toArgb() to a.toArgb() }
        val goals = model.points.filter { !it.red }.sortedBy { it.position }
        val segments = ArrayList<NotificationCompat.ProgressStyle.Segment>()
        var start = 0
        for (g in goals) {
            // The block spans GOAL_BLOCK minutes ending at the goal's minute, never overlapping the one before.
            val blockStart = (g.position - GOAL_BLOCK).coerceIn(start, max)
            val blockEnd = g.position.coerceIn(blockStart, max)
            if (blockStart > start) segments += NotificationCompat.ProgressStyle.Segment(blockStart - start).setColor(BAR)
            if (blockEnd > blockStart) {
                segments += NotificationCompat.ProgressStyle.Segment(blockEnd - blockStart)
                    .setColor(if (g.clubId == model.homeClub) homeColour else awayColour)
            }
            start = blockEnd
        }
        if (max > start) segments += NotificationCompat.ProgressStyle.Segment(max - start).setColor(BAR)
        val style = NotificationCompat.ProgressStyle()
            .setStyledByProgress(true)
            .setProgressSegments(segments)
            .setProgressPoints(
                model.points.filter { it.red }.map { p ->
                    NotificationCompat.ProgressStyle.Point(p.position.coerceIn(1, max - 1)).setColor(RED)
                },
            )
            .setProgress(model.progress.coerceIn(0, max))
        // The bar can't say whose red card a red marker is (team colours include red), so the crest does: the side that
        // is down a man carries a small red card on its crest's corner, two for two.
        val reds = model.points.filter { it.red }.groupingBy { it.clubId }.eachCount()
        crest(model.homeClub)?.let { style.setProgressStartIcon(IconCompat.createWithBitmap(carded(it, reds[model.homeClub] ?: 0))) }
        crest(model.awayClub)?.let { style.setProgressEndIcon(IconCompat.createWithBitmap(carded(it, reds[model.awayClub] ?: 0))) }
        // No tracker icon: the filled part of the bar already shows how far the match has gone and
        // the minute leads the text; a ball at the current minute only looked like another goal.
        return style
    }

    @SuppressLint("MissingPermission")
    fun postLive(slot: Int, n: Notification) {
        if (enabled()) runCatching { nm.notify(LIVE_ID + slot, n) }
    }

    fun cancelLive(slot: Int) = nm.cancel(LIVE_ID + slot)

    fun cancelLive() {
        repeat(LIVE_SLOTS) { cancelLive(it) }
    }

    /** The foreground service's notification before the first poll answers. */
    fun starting(): Notification = NotificationCompat.Builder(context, Channels.LIVE)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(BRAND)
        .setContentTitle("Checking your matches")
        .setOngoing(true)
        .setSilent(true)
        .setContentIntent(open("plbox://today"))
        .build()

    /**
     * The foreground notification while no Live Update is shown (Live score off, or every pin dismissed): one
     * quiet line naming the match being watched.
     */
    fun watching(title: String, matchId: String): Notification = NotificationCompat.Builder(context, Channels.LIVE)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(BRAND)
        .setContentTitle(title)
        .setContentText("Goals and cards will alert you")
        .setOngoing(true)
        .setSilent(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(open("plbox://match/$matchId?section=live"))
        .build()

    // ---- Intents ----

    private fun open(link: String): PendingIntent {
        val web = link.startsWith("http")
        val intent = if (web) {
            Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse(link)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        }
        return PendingIntent.getActivity(context, link.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun action(a: AlertAction): PendingIntent = when (a) {
        is AlertAction.Mute -> AlarmReceiver.mute(context, a.matchId)
        is AlertAction.Unpin -> AlarmReceiver.unpin(context, a.matchId)
        is AlertAction.Open -> open(a.link)
        is AlertAction.Web -> open(a.url)
    }

    // ---- Large icons (design.md 5.1) ----

    private suspend fun largeIcon(icon: LargeIcon): Bitmap? =
        icon.playerId?.let { head(it, icon.clubId) } ?: crest(icon.clubId)

    private suspend fun load(url: String, size: Int): Bitmap? = if (!icons) null else runCatching {
        val request = ImageRequest.Builder(context).data(url).allowHardware(false).size(size).build()
        (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap()
    }.getOrNull()

    /** The player's head crop on his club's field colour, with a 6 px ring edge. */
    private suspend fun head(playerId: String, clubId: String): Bitmap? {
        val key = "p$playerId"
        cache[key]?.let { return it }
        val photo = load(Images.player(playerId), 440) ?: return null
        val palette = Clubs.get(clubId).palette
        val out = createBitmap(ICON, ICON)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        p.color = palette.ring.toInt()
        c.drawOval(RectF(0f, 0f, ICON.toFloat(), ICON.toFloat()), p)
        p.color = palette.field.toInt()
        val inner = RectF(RING, RING, ICON - RING, ICON - RING)
        c.drawOval(inner, p)
        // Head crop: the cut-out scaled to 1.7 × the circle, top-aligned, clipped to the inner circle.
        val scale = inner.width() * 1.7f / photo.width
        val m = Matrix().apply {
            setScale(scale, scale)
            postTranslate(inner.centerX() - photo.width * scale / 2f, inner.top)
        }
        val shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }
        c.drawOval(inner, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader })
        cache[key] = out
        return out
    }

    /** The club crest on a white disc, so dark crests read on any shade. */
    /** [crest] with [count] red cards (at most two shown) on its lower-right corner, each with a white edge. */
    private fun carded(crest: Bitmap, count: Int): Bitmap {
        if (count <= 0) return crest
        val out = crest.copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(out)
        val w = ICON * 0.26f
        val h = ICON * 0.36f
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = RED }
        repeat(count.coerceAtMost(2)) { i ->
            val right = ICON - ICON * 0.04f - i * w * 0.45f
            val bottom = ICON - ICON * 0.02f - i * h * 0.12f
            c.save()
            c.rotate(12f, right - w / 2, bottom - h / 2)
            val r = RectF(right - w, bottom - h, right, bottom)
            c.drawRoundRect(RectF(r.left - 6f, r.top - 6f, r.right + 6f, r.bottom + 6f), 10f, 10f, edge)
            c.drawRoundRect(r, 7f, 7f, card)
            c.restore()
        }
        return out
    }

    private suspend fun crest(clubId: String): Bitmap? {
        val key = "c$clubId"
        cache[key]?.let { return it }
        val logo = load(Images.badge(clubId), 200) ?: return null
        val out = createBitmap(ICON, ICON)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        p.color = 0xFFFFFFFF.toInt()
        c.drawOval(RectF(0f, 0f, ICON.toFloat(), ICON.toFloat()), p)
        val inset = (ICON * 0.18f).toInt()
        c.drawBitmap(logo, Rect(0, 0, logo.width, logo.height), Rect(inset, inset, ICON - inset, ICON - inset), p)
        cache[key] = out
        return out
    }

    companion object {
        /** Tags of the facts that share their match's one notification. */
        private val MATCH_FACTS = listOf("ko:", "goal:", "red:", "ht:", "ft:", "hl:", "off:", "lineups:")
        private const val MATCH_TAG = "match:"
        /** When the fact on a match notification happened (only facts that know it). */
        private const val EXTRA_FACT_AT = "plbox.fact_at"

        /** The foreground service's id; the first Live Update replaces it, the second uses the next id. */
        const val LIVE_ID = 7
        const val LIVE_SLOTS = 2
        val BRAND = 0xFF5A2BD6.toInt()
        val SECOND_HALF = 0xFF7B56E8.toInt()
        val RED = 0xFFD7263D.toInt()
        /** The live bar: a neutral grey that is no club's colour, so only goals carry team colour. */
        val BAR = 0xFF8E8A99.toInt()
        /** A goal marker on the live bar: white, like the ball. */
        val GOAL = 0xFFFFFFFF.toInt()
        /** A goal's block on the live bar, in minutes: a tick, small on purpose. */
        const val GOAL_BLOCK = 1
        private const val ICON = 256
        private const val RING = 6f
        private val cache = ConcurrentHashMap<String, Bitmap>()

        val promotionSupported get() = Build.VERSION.SDK_INT >= 36

        /** The club's data colour on a light surface (design.md 5.1: `setColor`), else the brand purple; never volt. */
        fun colour(clubId: String?): Int =
            clubId?.let { ClubColors.dataColor(Clubs.get(it).palette, Color.White, dark = false).toArgb() } ?: BRAND
    }

    /**
     * The status chip: its icon and words (design.md 5.3). HyperOS (Xiaomi, Redmi, POCO) draws the chip icon in
     * colour and as wide as it is, so once there is a score it gets both crests side by side and "3–1" ("MUN 3–1 COV"
     * if a crest isn't loaded). A stock chip paints its one icon in a single colour and shows the words only if all
     * of them fit in 74 dp, so it keeps the scoreboard and "MUN 3–1".
     */
    private suspend fun chip(b: NotificationCompat.Builder, model: LiveUpdateModel) {
        val sc = model.scoreChip
        val text = if (sc != null && com.plbox.app.ui.alerts.Reliability.xiaomi) {
            crestPair(model.homeClub, model.awayClub)?.let { b.setSmallIcon(IconCompat.createWithBitmap(it)); sc.betweenCrests } ?: sc.both
        } else {
            model.chip
        }
        text?.let { b.setShortCriticalText(it) }
    }

    /** Both clubs' crests side by side in colour, home first, on a transparent strip. */
    private suspend fun crestPair(home: String, away: String): Bitmap? {
        val key = "pair$home-$away"
        cache[key]?.let { return it }
        val h = load(Images.badge(home), ICON) ?: return null
        val a = load(Images.badge(away), ICON) ?: return null
        val side = 96
        val gap = 16
        val out = createBitmap(side * 2 + gap, side)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        c.drawBitmap(h, Rect(0, 0, h.width, h.height), fit(h, 0, side), p)
        c.drawBitmap(a, Rect(0, 0, a.width, a.height), fit(a, side + gap, side), p)
        cache[key] = out
        return out
    }

    /** [b] fitted into the [side] square at [x], keeping its proportions. */
    private fun fit(b: Bitmap, x: Int, side: Int): Rect {
        val scale = side.toFloat() / maxOf(b.width, b.height)
        val w = (b.width * scale).toInt()
        val h = (b.height * scale).toInt()
        return Rect(x + (side - w) / 2, (side - h) / 2, x + (side - w) / 2 + w, (side - h) / 2 + h)
    }

}
