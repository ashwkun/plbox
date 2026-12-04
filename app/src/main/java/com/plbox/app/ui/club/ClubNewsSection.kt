package com.plbox.app.ui.club

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.data.NewsClass
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.StaleBanner
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape

/**
 * Club News (3.6): the club's CONTENT text and video, plus its focus match's items while one is the focus, classified
 * and ordered per A.3 (report and reaction first after a match, team news first on match day), as NewsRows with the
 * play medallion on videos.
 */
@Composable
fun ClubNewsSection(vm: ClubPageViewModel, contentPadding: PaddingValues) {
    val load by vm.news.state.collectAsStateWithLifecycle()
    val news = load.value
    LazyColumn(
        Modifier.fillMaxSize().testTag("club-news"),
        state = rememberLazyListState(),
        contentPadding = PaddingValues(top = Space.s, bottom = contentPadding.calculateBottomPadding()),
    ) {
        if (news == null) {
            if (load.failed) item("error") { ErrorCard(load.error ?: "Couldn't load the news", onRetry = vm::refresh, Modifier.padding(Space.screen)) }
            else {
                item("sk-h") { Spacer(Modifier.height(Space.l + 48.dp)) }
                items(6) { i -> Skeleton(Modifier.padding(start = Space.screen, end = Space.screen, top = if (i == 0) 0.dp else Space.groupGap).fillMaxWidth().height(96.dp), groupShape(i, 6)) }
            }
            return@LazyColumn
        }
        if (load.stale) item("stale") { StaleBanner(load.updatedAt, Modifier.padding(horizontal = Space.screen, vertical = Space.s)) }
        if (news.isEmpty()) {
            item("empty") { EmptyState(R.drawable.ic_newspaper, "No club news this week") }
            return@LazyColumn
        }
        item("h") { SectionHeader("Latest", top = Space.l) }
        itemsIndexed(news, key = { _, n -> n.item.id }) { i, n ->
            Column(Modifier.animateItem().entrance(i)) {
                if (i > 0) Spacer(Modifier.height(Space.groupGap))
                val label = if (n.cls == NewsClass.Highlights) "Highlights" else newsLabel(n.cls)
                NewsRow(n.item, groupShape(i, news.size), label = label)
            }
        }
    }
}
