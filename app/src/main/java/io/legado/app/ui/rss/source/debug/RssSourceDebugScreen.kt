package io.legado.app.ui.rss.source.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.book.source.debug.BookSourceDebugTimelineState
import io.legado.app.ui.design.components.compose.NgActionChip
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.source.debug.SourceDebugHelpCard
import io.legado.app.ui.source.debug.SourceDebugHelpSection
import io.legado.app.ui.source.debug.SourceDebugOptionSelectorDialog
import io.legado.app.ui.source.debug.SourceDebugScaffold

internal const val RSS_DEBUG_REFRESH_SORT_ID = 0x55200001

@Composable
internal fun RssSourceDebugScreen(
    query: String,
    helpVisible: Boolean,
    sourceType: Int,
    sortKinds: List<Pair<String, String>>,
    timelineItems: List<BookSourceDebugTimelineState.DebugItem.Phase>,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onBack: () -> Unit,
    onAction: (Int) -> Unit,
    onPhaseClick: (BookSourceDebugTimelineState.DebugItem.Phase) -> Unit,
) {
    var showSortSelector by remember { mutableStateOf(false) }
    SourceDebugScaffold(
        query = query,
        searchHint = "输入关键字或 分类::URL 调试",
        helpVisible = helpVisible,
        menuItems = rssSourceDebugMenuItems(),
        timelineItems = timelineItems,
        onQueryChange = onQueryChange,
        onSearch = onSearch,
        onFocusChanged = onFocusChanged,
        onBack = onBack,
        onAction = onAction,
        onPhaseClick = onPhaseClick,
    ) { submit ->
        RssSourceDebugHelp(
            sourceType = sourceType,
            sortKinds = sortKinds,
            onSearch = submit,
            onOpenSortSelector = { if (sortKinds.isNotEmpty()) showSortSelector = true },
        )
    }
    if (showSortSelector) {
        SourceDebugOptionSelectorDialog(
            title = "选择分类调试",
            options = sortKinds,
            onDismiss = { showSortSelector = false },
            onSelected = { title, url ->
                showSortSelector = false
                onSearch("${title.ifBlank { "分类" }}::$url")
            },
        )
    }
}

@Composable
private fun rssSourceDebugMenuItems(): List<NgExpandableActionMenuItem> = listOf(
    NgExpandableActionMenuItem(
        R.id.menu_list_src,
        R.string.list_src,
        R.drawable.ic_code,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_content_src,
        R.string.content_src,
        R.drawable.ic_code,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_network_log,
        R.string.network_request_log,
        R.drawable.ic_network_check,
        dividerBefore = true,
    ),
    NgExpandableActionMenuItem(
        RSS_DEBUG_REFRESH_SORT_ID,
        R.string.refresh_sort,
        R.drawable.ic_refresh_black_24dp,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_help,
        R.string.help,
        R.drawable.ic_help,
    ),
)

@Composable
private fun RssSourceDebugHelp(
    sourceType: Int,
    sortKinds: List<Pair<String, String>>,
    onSearch: (String) -> Unit,
    onOpenSortSelector: () -> Unit,
) {
    val typeLabel = when (sourceType) {
        1 -> "图片源"
        2 -> "视频源"
        else -> "网页源"
    }
    val typeHint = "点击下方快捷标签开始调试；长按分类标签可选择全部分类"
    SourceDebugHelpCard(
        typeLabel = typeLabel,
        typeHint = typeHint,
        verticalSpacing = 10.dp,
    ) {
        SourceDebugHelpSection(title = "调试搜索/预设入口>>") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NgActionChip(text = "我的", onClick = { onSearch("我的") })
                NgActionChip(text = "系统", onClick = { onSearch("系统") })
            }
        }
        if (sortKinds.isNotEmpty()) {
            val first = sortKinds.first()
            SourceDebugHelpSection(title = "调试分类列表>>（长按选择其他分类）") {
                NgActionChip(
                    text = "${first.first.ifBlank { "分类" }}::${first.second}",
                    onClick = { onSearch("${first.first}::${first.second}") },
                    onLongClick = onOpenSortSelector,
                )
            }
        }
    }
}
