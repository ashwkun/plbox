package com.plbox.app.ui.nav

import androidx.annotation.DrawableRes
import com.plbox.app.R

/** The five root tabs (design.md 2.1). [key] is used in `plbox://tab/<key>` and the `nav-<key>` test tag. */
enum class Tab(val key: String, val label: String, @param:DrawableRes val icon: Int, @param:DrawableRes val iconSelected: Int) {
    Today("today", "Today", R.drawable.ic_today, R.drawable.ic_today_fill),
    Matches("matches", "Matches", R.drawable.ic_sports_soccer, R.drawable.ic_sports_soccer_fill),
    Table("table", "Table", R.drawable.ic_format_list_numbered, R.drawable.ic_format_list_numbered_fill),
    Stats("stats", "Stats", R.drawable.ic_leaderboard, R.drawable.ic_leaderboard_fill),
    News("news", "News", R.drawable.ic_newspaper, R.drawable.ic_newspaper_fill);

    companion object {
        fun of(key: String?): Tab? = entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
    }
}
