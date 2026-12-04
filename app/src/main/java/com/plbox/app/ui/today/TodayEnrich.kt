package com.plbox.app.ui.today

import com.plbox.app.data.ext.MatchExtras
import com.plbox.app.data.ext.PlayerRating
import com.plbox.app.data.ext.RatingRules
import com.plbox.app.data.ext.SOURCE_365

/** Today's copy for the optional enrichments (content.md "Fourth update" E1, E2). */
internal object TodayEnrich {
    /**
     * S1–S3 kick-off line with the UK channel on a line of its own ("in 10 h 29 min" over "Sky Sports Main Event"),
     * so the hero's narrow status column never breaks a channel name in two.
     */
    fun withTv(status: String?, x: MatchExtras?): String? {
        val tv = x?.tv?.primary ?: return status
        return if (status == null) tv else "$status\n$tv"
    }

    /** S7 line 7 as text (when no cut-out can show him): "Top rated: Bergvall 7.5 · 365Scores". */
    fun topRatedLine(r: PlayerRating): String = "Top rated: ${r.name} ${RatingRules.format(r.rating!!)} · $SOURCE_365"

    /**
     * S7 line 7 as the key player's caption beside his cut-out: "Top rated 7.5" over "365Scores" (the narrow
     * text column breaks at the source, never inside the rating).
     */
    fun topRatedCaption(r: PlayerRating): String = "Top rated ${RatingRules.format(r.rating!!)}\n$SOURCE_365"
}
