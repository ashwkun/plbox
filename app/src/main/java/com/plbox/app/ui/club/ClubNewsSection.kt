package com.plbox.app.ui.club

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import com.plbox.app.R
import com.plbox.app.ui.ClubData
import com.plbox.app.ui.nav.StubBody

/**
 * Club News section (design.md 3.6 "News section", CONTENT for the club). [data] carries `news`. Owner: the
 * Club builder.
 */
@Composable
fun ClubNewsSection(data: ClubData?, contentPadding: PaddingValues) {
    StubBody(R.drawable.ic_newspaper, "${data?.news?.size ?: 0} stories about this club land here next.", contentPadding)
}
