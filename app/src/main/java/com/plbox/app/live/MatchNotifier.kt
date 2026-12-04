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

    /** Performs one poll's operations in order. */
    suspend fun apply(ops: List<AlertOp>) {
        for (op in ops) when (op) {
            is AlertOp.Cancel -> nm.cancel(op.tag, 0)
            is AlertOp.Post -> post(op.spec.tag, if (op.spec.summary) summary(op.spec) else notification(op.spec))
        }
    }

    @SuppressLint("MissingPermission")
    private fun post(tag: String, n: Notification) {
        if (enabled()) runCatching { nm.notify(tag, 0, n) }
    }

    /** One catalogue notification (content.md 6.3), styled per design.md 5.1. */
    suspend fun notification(spec: AlertSpec): Notification {
        val b = NotificationCompat.Builder(context, spec.channel)
            .setSmallIcon(R.drawable.ic_notification)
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
        spec.at?.let { b.setWhen(it.toEpochMilli()).setShowWhen(true) }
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
            .setSmallIcon(R.drawable.ic_notification)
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
        model.chip?.let { b.setShortCriticalText(it) }
        if (!model.muted) b.addAction(0, AlertCopy.MUTE, AlarmReceiver.mute(context, model.matchId))
        b.addAction(0, AlertCopy.UNPIN, AlarmReceiver.unpin(context, model.matchId))
        return b.build()
    }

    private suspend fun progress(model: LiveUpdateModel): NotificationCompat.ProgressStyle {
        val style = NotificationCompat.ProgressStyle()
            .setStyledByProgress(true)
            .setProgressSegments(
                listOf(
                    NotificationCompat.ProgressStyle.Segment(model.segments[0]).setColor(BRAND),
                    NotificationCompat.ProgressStyle.Segment(model.segments[1]).setColor(SECOND_HALF),
                ),
            )
            .setProgressPoints(
                model.points.map { p ->
                    NotificationCompat.ProgressStyle.Point(p.position.coerceIn(1, model.max - 1))
                        .setColor(if (p.red) RED else colour(p.clubId))
                },
            )
            .setProgress(model.progress.coerceIn(0, model.max))
        crest(model.homeClub)?.let { style.setProgressStartIcon(IconCompat.createWithBitmap(it)) }
        crest(model.awayClub)?.let { style.setProgressEndIcon(IconCompat.createWithBitmap(it)) }
        if (model.tracker) style.setProgressTrackerIcon(IconCompat.createWithResource(context, R.drawable.ic_sports_soccer_fill))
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
        /** The foreground service's id; the first Live Update replaces it, the second uses the next id. */
        const val LIVE_ID = 7
        const val LIVE_SLOTS = 2
        val BRAND = 0xFF5A2BD6.toInt()
        val SECOND_HALF = 0xFF7B56E8.toInt()
        val RED = 0xFFD7263D.toInt()
        private const val ICON = 256
        private const val RING = 6f
        private val cache = ConcurrentHashMap<String, Bitmap>()

        val promotionSupported get() = Build.VERSION.SDK_INT >= 36

        /** The club's data colour on a light surface (design.md 5.1: `setColor`), else the brand purple; never volt. */
        fun colour(clubId: String?): Int =
            clubId?.let { ClubColors.dataColor(Clubs.get(it).palette, Color.White, dark = false).toArgb() } ?: BRAND
    }
}
