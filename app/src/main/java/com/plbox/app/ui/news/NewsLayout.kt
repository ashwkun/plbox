package com.plbox.app.ui.news

import com.plbox.app.model.Story

/** One slot of the News list (design.md 3.9). */
sealed interface NewsSlot {
    val key: String

    data class Hero(val story: Story) : NewsSlot {
        override val key get() = "s:${story.id}"
    }

    /** A grouped row; [index] and [count] place it in its group (for the grouped shape). */
    data class Row(val story: Story, val index: Int, val count: Int) : NewsSlot {
        override val key get() = "s:${story.id}"
    }

    data class Card(val story: Story) : NewsSlot {
        override val key get() = "s:${story.id}"
    }

    data object Videos : NewsSlot {
        override val key = "videos"
    }
}

/**
 * The News list order (design.md 3.9): a NewsHero (the first item with a photo), then NewsRow, NewsRow, NewsCard
 * repeating — a card slot without a photo becomes a row, and items without a photo are text-only rows — with the
 * Video strip after the third item when [videoStrip]. Consecutive rows form one grouped card.
 */
object NewsLayout {
    fun plan(items: List<Story>, videoStrip: Boolean): List<NewsSlot> {
        val hero = items.firstOrNull { it.image != null }
        val rest = if (hero == null) items else items.filter { it.id != hero.id }
        // Kinds first (true = card), then the strip, then row groups.
        val raw = ArrayList<Any>()
        if (hero != null) raw += NewsSlot.Hero(hero)
        rest.forEachIndexed { i, s -> raw += if (i % 3 == 2 && s.image != null) NewsSlot.Card(s) else s }
        if (videoStrip && items.size > 3) raw.add(3.coerceAtMost(raw.size), NewsSlot.Videos)
        val out = ArrayList<NewsSlot>(raw.size)
        var i = 0
        while (i < raw.size) {
            val x = raw[i]
            if (x is Story) {
                var j = i
                while (j < raw.size && raw[j] is Story) j++
                val run = raw.subList(i, j).map { it as Story }
                run.forEachIndexed { k, s -> out += NewsSlot.Row(s, k, run.size) }
                i = j
            } else {
                out += x as NewsSlot
                i++
            }
        }
        return out
    }
}
