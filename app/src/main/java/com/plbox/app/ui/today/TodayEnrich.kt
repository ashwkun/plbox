package com.plbox.app.ui.today

import com.plbox.app.data.ext.PlayerRating
import com.plbox.app.data.ext.RatingRules
import com.plbox.app.data.ext.SOURCE_365

/** Today's copy for the optional enrichments (content.md "Fourth update" E1, E2). */
internal object TodayEnrich {
    /** S7 line 7 as text (when no cut-out can show him): "Top rated: Bergvall 7.5 · 365Scores". */
    fun topRatedLine(r: PlayerRating): String = "Top rated: ${r.name} ${RatingRules.format(r.rating!!)} · $SOURCE_365"

    /** The player tile's detail for a top-rated player: "7.5 · 365Scores". */
    fun ratingDetail(r: PlayerRating): String = "${RatingRules.format(r.rating!!)} · $SOURCE_365"

    /**
     * S7 line 7 as the key player's caption beside his cut-out: "Top rated 7.5" over "365Scores" (the narrow
     * text column breaks at the source, never inside the rating).
     */
    fun topRatedCaption(r: PlayerRating): String = "Top rated ${RatingRules.format(r.rating!!)}\n$SOURCE_365"
}
