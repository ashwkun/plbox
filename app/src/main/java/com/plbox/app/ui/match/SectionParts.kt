package com.plbox.app.ui.match

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space

/** A section page's list: [contentPadding] from the DetailScaffold plus 8 dp on top. */
@Composable
internal fun SectionList(contentPadding: PaddingValues, content: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = Space.s, bottom = contentPadding.calculateBottomPadding()),
        content = content,
    )
}

/** Final-size card skeletons while MatchDetail loads. */
internal fun LazyListScope.sectionSkeleton(heights: List<Int> = listOf(228, 160, 160)) {
    item(key = "skeleton") {
        Column(Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.l), verticalArrangement = Arrangement.spacedBy(Space.cardGap)) {
            heights.forEach { h -> Skeleton(Modifier.fillMaxWidth().height(h.dp), androidx.compose.foundation.shape.RoundedCornerShape(Radii.card)) }
        }
    }
}
