package com.plbox.app.ui.theme

import androidx.compose.ui.unit.dp

/** Spacing tokens (design.md 1.5). 4 dp grid; screen margin 16 so content is 380 dp at 412. */
object Space {
    val xxs = 2.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp

    /** Left and right screen margin. */
    val screen = 16.dp
    /** Inside a card. */
    val cardPadding = 16.dp
    /** Inside hero cards and immersive headers. */
    val heroPadding = 20.dp
    /** Between stacked cards. */
    val cardGap = 12.dp
    /** Between carousel items. */
    val carouselGap = 8.dp
    /** Between rows of a grouped list. */
    val groupGap = 2.dp
    /** SectionHeader: 48 tall, 32 above, 12 below. */
    val sectionHeaderHeight = 48.dp
    val sectionAbove = 32.dp
    val sectionBelow = 12.dp
    /** Lists end with the navigation inset plus this. */
    val listEnd = 24.dp
    /** Minimum touch target. */
    val touch = 48.dp
    /** Minimum height of an interactive list row. */
    val rowMin = 52.dp
}
