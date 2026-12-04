package com.plbox.app.ui.match

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.data.matchcentre.CentreModel
import com.plbox.app.data.matchcentre.TableView
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.InkPanel
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space

/**
 * Table tab (content.md 4.9): the table in the Table screen's mode, both clubs highlighted, with live chips and
 * Baseline arrows in a day window; a past day opens on DayTable with a "Now" toggle; the stakes line on top for a
 * followed club in S2–S3. Rows expand to their record.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MatchTableSection(model: CentreModel?, contentPadding: PaddingValues) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val state = rememberLazyListState()
    val stagger = rememberStagger()
    var alt by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    CentreList(contentPadding, state) {
        val t = model?.table
        if (model == null) {
            sectionSkeleton(listOf(48, 560))
            return@CentreList
        }
        if (t == null) {
            item(key = "none") { EmptyState(R.drawable.ic_format_list_numbered, "The table is loading.") }
            return@CentreList
        }
        t.stakes?.let { s ->
            item(key = "stakes") {
                InkPanel(
                    Modifier.animateItem().staggered(stagger, "stakes").padding(horizontal = Space.screen).padding(bottom = Space.cardGap).fillMaxWidth(),
                    shape = RoundedCornerShape(Radii.groupOuter),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("What's at stake", style = PlTheme.typography.labelMedium, color = colors.volt)
                        Text(s, style = PlTheme.typography.titleSmall, color = colors.onInk, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
        val labels = t.labels
        val shownAlt = alt && t.alt != null
        val view: TableView = if (shownAlt) t.alt!! else t.view
        item(key = "head") {
            Column(Modifier.animateItem().staggered(stagger, "head").padding(horizontal = Space.screen)) {
                if (labels != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween), modifier = Modifier.padding(bottom = Space.cardGap)) {
                        listOf(labels.first to false, labels.second to true).forEachIndexed { i, (label, isAlt) ->
                            ToggleButton(
                                checked = shownAlt == isAlt,
                                onCheckedChange = { alt = isAlt },
                                modifier = Modifier.height(40.dp),
                                shapes = if (i == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                                colors = ToggleButtonDefaults.colors(
                                    containerColor = colors.chip,
                                    contentColor = colors.onSurface,
                                    checkedContainerColor = colors.ink,
                                    checkedContentColor = colors.onInk,
                                ),
                            ) { Text(label, style = PlTheme.typography.labelLarge) }
                        }
                    }
                }
                val inSpec = PlTheme.motion.defaultEffectsSpec<Float>()
                val outSpec = PlTheme.motion.fastEffectsSpec<Float>()
                AnimatedContent(
                    targetState = view.title to view.subtitle,
                    transitionSpec = { fadeIn(inSpec) togetherWith fadeOut(outSpec) },
                    label = "tableTitle",
                ) { (title, subtitle) ->
                    Column(Modifier.padding(start = 4.dp)) {
                        Text(arrowed(title), style = PlTheme.typography.titleMedium, color = colors.onSurface)
                        subtitle?.let { Text(it, style = PlTheme.typography.bodySmall, color = colors.caption) }
                    }
                }
                TableHeadRow()
            }
        }
        val rows = view.rows
        rows.forEachIndexed { i, r ->
            item(key = "row:${r.line.club.id}") {
                Box(Modifier.animateItem().padding(horizontal = Space.screen).padding(bottom = Space.groupGap)) {
                    TableLineRow(
                        r,
                        highlight = r.line.club.id in t.highlight,
                        index = i,
                        count = rows.size,
                        expanded = open == r.line.club.id,
                        onToggle = { open = if (open == r.line.club.id) null else r.line.club.id },
                    )
                }
            }
        }
        item(key = "full") {
            Box(
                Modifier.animateItem().padding(horizontal = Space.screen).fillMaxWidth().heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClickLabel = "Open the table") { nav.openTable() },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Full table and form", style = PlTheme.typography.labelLarge, color = colors.primary)
                    PlIcon(PlIcons.chevronRight, null, size = 20.dp, tint = colors.primary)
                }
            }
        }
    }
}
