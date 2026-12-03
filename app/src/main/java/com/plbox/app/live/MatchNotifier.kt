package com.plbox.app.live

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.createBitmap
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.plbox.app.MainActivity
import com.plbox.app.PlboxApp
import com.plbox.app.R
import com.plbox.app.model.Club
import com.plbox.app.model.EventKind
import com.plbox.app.model.Lineup
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap

/** Builds and posts every notification the app shows. */
class MatchNotifier(private val context: Context) {

    private val nm = NotificationManagerCompat.from(context)
    private val crests = ConcurrentHashMap<String, Bitmap>()
    private val time = DateTimeFormatter.ofPattern("HH:mm")

    fun enabled() = nm.areNotificationsEnabled()

    @SuppressLint("MissingPermission")
    private fun post(tag: String, n: Notification) {
        if (enabled()) runCatching { nm.notify(tag, 0, n) }
    }

    @SuppressLint("MissingPermission")
    fun postLive(n: Notification) {
        if (enabled()) runCatching { nm.notify(LIVE_ID, n) }
    }

    // ---- Alerts ----

    suspend fun goal(match: Match, event: MatchEvent, all: List<MatchEvent> = listOf(event)) {
        val scorer = match.sideOf(event.clubId) ?: match.home
        val other = if (scorer === match.home) match.away else match.home
        // The score as it stood after this goal, which may trail the match header by a poll.
        val upTo = all.takeWhile { it.key != event.key } + event
        val mine = upTo.count { it.isGoal && it.clubId == scorer.club.id }
        val theirs = upTo.count { it.isGoal && it.clubId == other.club.id }
        val headline = when {
            (mine + theirs) <= 1 -> "Goal · ${scorer.club.shortName}"
            mine == theirs -> "Goal · ${scorer.club.shortName} level"
            mine == theirs + 1 -> "Goal · ${scorer.club.shortName} lead"
            else -> "Goal · ${scorer.club.shortName}"
        }
        val who = buildString {
            val name = event.player?.short ?: "Goal"
            when (event.kind) {
                EventKind.OwnGoal -> append("Own goal, $name")
                EventKind.PenaltyGoal -> append("$name, penalty")
                else -> {
                    append(name)
                    event.other?.let { append(", assist ").append(it.short) }
                }
            }
        }
        val line = if (scorer === match.home) "${match.home.club.abbr} $mine–$theirs ${match.away.club.abbr}" else "${match.home.club.abbr} $theirs–$mine ${match.away.club.abbr}"
        val body = "$who · $line"
        val n = base(PlboxApp.CH_GOALS, match)
            .setContentTitle(headline)
            .setContentText(body)
            .setSubText(event.label)
            .setLargeIcon(crest(scorer.club))
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        post("goal:${match.id}:${event.key}", n)
    }

    suspend fun redCard(match: Match, event: MatchEvent) {
        val side = match.sideOf(event.clubId) ?: return
        val n = base(PlboxApp.CH_EVENTS, match)
            .setContentTitle("Red card · ${side.club.shortName}")
            .setContentText("${event.player?.short ?: "Player"} is sent off · ${scoreLine(match, short = true)}")
            .setSubText(event.label)
            .setLargeIcon(crest(side.club))
            .build()
        post("red:${match.id}:${event.key}", n)
    }

    fun kickoff(match: Match) {
        val n = base(PlboxApp.CH_EVENTS, match)
            .setContentTitle("Kick-off")
            .setContentText("${match.home.club.name} v ${match.away.club.name}")
            .build()
        post("ko:${match.id}", n)
    }

    fun halfTime(match: Match) {
        val n = base(PlboxApp.CH_EVENTS, match)
            .setContentTitle("Half-time")
            .setContentText(scoreLine(match))
            .build()
        post("ht:${match.id}", n)
    }

    suspend fun fullTime(match: Match, focusClubs: Set<String>) {
        val h = match.home.score ?: 0
        val a = match.away.score ?: 0
        val focus = listOf(match.home, match.away).firstOrNull { it.club.id in focusClubs }
        val title = when {
            focus == null -> "Full-time"
            h == a -> "Full-time · ${focus.club.shortName} draw"
            (focus === match.home) == (h > a) -> "Full-time · ${focus.club.shortName} win"
            else -> "Full-time · ${focus.club.shortName} lose"
        }
        val n = base(PlboxApp.CH_EVENTS, match)
            .setContentTitle(title)
            .setContentText(scoreLine(match))
            .setLargeIcon(focus?.let { crest(it.club) })
            .build()
        post("ft:${match.id}", n)
    }

    suspend fun lineups(match: Match, lineup: Lineup, club: Club) {
        val names = lineup.starters.map { it.ref.name.surname }
        val text = "${club.shortName}${lineup.formation?.let { " $it" } ?: ""}: " +
            names.firstOrNull().orEmpty() + "; " + names.drop(1).joinToString(", ")
        val n = base(PlboxApp.CH_PREMATCH, match)
            .setContentTitle("Line-ups are in")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setLargeIcon(crest(club))
            .build()
        post("xi:${match.id}", n)
    }

    fun reminder(matchId: String, title: String, kickoff: Instant) {
        val n = NotificationCompat.Builder(context, PlboxApp.CH_PREMATCH)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(BRAND)
            .setContentTitle(title)
            .setContentText("Kick-off at ${time.format(kickoff.atZone(ZoneId.systemDefault()))}")
            .setWhen(kickoff.toEpochMilli())
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setContentIntent(open(matchId))
            .setAutoCancel(true)
            .setTimeoutAfter(20 * 60_000L)
            .build()
        post("rem:$matchId", n)
    }

    // ---- Ongoing live notification (the foreground service's) ----

    fun starting(): Notification = NotificationCompat.Builder(context, PlboxApp.CH_LIVE)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(BRAND)
        .setContentTitle("Checking matches")
        .setOngoing(true)
        .setSilent(true)
        .setContentIntent(open(null))
        .build()

    /**
     * The pinned score. On Android 16 this is a promoted Live Update: a
     * progress bar split into halves with a dot for every goal, plus a short
     * score chip in the status bar.
     */
    fun live(match: Match, events: List<MatchEvent>, others: List<Match>, promote: Boolean, muted: Boolean): Notification {
        val b = NotificationCompat.Builder(context, PlboxApp.CH_LIVE)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(BRAND)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setContentIntent(open(match.id))
            .setRequestPromotedOngoing(promote)

        if (match.state == MatchState.Scheduled) {
            b.setContentTitle("${match.home.club.name} v ${match.away.club.name}")
                .setContentText("Kick-off at ${time.format(match.kickoff.atZone(ZoneId.systemDefault()))}")
                .setShowWhen(true)
                .setWhen(match.kickoff.toEpochMilli())
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setShortCriticalText(time.format(match.kickoff.atZone(ZoneId.systemDefault())))
        } else {
            val status = when (match.state) {
                MatchState.HalfTime -> "Half-time"
                MatchState.FullTime -> "Full-time"
                else -> "Live · ${match.clockLabel ?: "${match.minute}'"}"
            }
            val lastGoal = events.lastOrNull { it.isGoal }
            val text = lastGoal?.let { "${it.player?.short ?: "Goal"} ${it.label}" } ?: status
            b.setContentTitle(scoreLine(match))
                .setContentText(if (lastGoal != null) "$status · $text" else status)
                .setShortCriticalText("${match.home.score ?: 0}–${match.away.score ?: 0}")
                .setStyle(progress(match, events))
        }
        if (others.isNotEmpty()) {
            b.setSubText(others.joinToString("  ") { scoreLine(it, short = true) })
        }
        if (!muted && match.state != MatchState.FullTime) {
            b.addAction(0, "Mute until full-time", AlarmReceiver.mute(context, match.id))
        }
        return b.build()
    }

    private fun progress(match: Match, events: List<MatchEvent>): NotificationCompat.ProgressStyle =
        NotificationCompat.ProgressStyle()
            .setStyledByProgress(true)
            .setProgressSegments(
                listOf(
                    NotificationCompat.ProgressStyle.Segment(45).setColor(BRAND),
                    NotificationCompat.ProgressStyle.Segment(45).setColor(BRAND),
                ),
            )
            .setProgressPoints(
                events.filter { it.isGoal }.map { e ->
                    val side = match.sideOf(e.clubId)
                    val color = side?.club?.palette?.let { p ->
                        // White kits need their second colour to show up on the track.
                        if (p.primary == 0xFFFFFFFF) p.ring else p.primary
                    } ?: BRAND.toLong()
                    // Stoppage time sits at the end of its half.
                    val at = if (e.half == com.plbox.app.model.Half.First) e.minute.coerceAtMost(45) else e.minute.coerceAtMost(90)
                    NotificationCompat.ProgressStyle.Point(at.coerceIn(1, 89)).setColor(color.toInt())
                },
            )
            .setProgress(match.minute.coerceIn(0, 90))

    // ---- Helpers ----

    private fun base(channel: String, match: Match) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(BRAND)
        .setContentIntent(open(match.id))
        .setAutoCancel(true)
        .setGroup("match:${match.id}")

    private fun open(matchId: String?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = if (matchId != null) Uri.parse("plbox://match/$matchId") else Uri.parse("plbox://today")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(context, matchId.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** Crest drawn on a white disc so dark logos read on any shade. */
    private suspend fun crest(club: Club): Bitmap? {
        crests[club.id]?.let { return it }
        val url = club.badge
        val request = ImageRequest.Builder(context).data(url).allowHardware(false).size(160).build()
        val logo = (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap() ?: return null
        val size = 192
        val out = createBitmap(size, size)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawOval(RectF(0f, 0f, size.toFloat(), size.toFloat()), paint)
        val inset = (size * 0.2f).toInt()
        canvas.drawBitmap(logo, Rect(0, 0, logo.width, logo.height), Rect(inset, inset, size - inset, size - inset), paint)
        crests[club.id] = out
        return out
    }

    fun cancelLive() = nm.cancel(LIVE_ID)

    companion object {
        const val LIVE_ID = 7
        val BRAND = 0xFF5A2BD6.toInt()

        fun scoreLine(match: Match, short: Boolean = false): String {
            val h = if (short) match.home.club.abbr else match.home.club.shortName
            val a = if (short) match.away.club.abbr else match.away.club.shortName
            return if (match.home.score == null) "$h v $a" else "$h ${match.home.score}–${match.away.score} $a"
        }

        val promotionSupported get() = Build.VERSION.SDK_INT >= 36
    }
}
