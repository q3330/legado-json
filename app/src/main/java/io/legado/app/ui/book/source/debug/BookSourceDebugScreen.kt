package io.legado.app.ui.book.source.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.constant.BookSourceType
import io.legado.app.ui.design.components.compose.NgActionChip
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.source.debug.SourceDebugHelpCard
import io.legado.app.ui.source.debug.SourceDebugHelpSection
import io.legado.app.ui.source.debug.SourceDebugOptionSelectorDialog
import io.legado.app.ui.source.debug.SourceDebugScaffold

@Composable
internal fun BookSourceDebugScreen(
    query: String,
    helpVisible: Boolean,
    sourceType: Int = BookSourceType.default,
    searchExample: String,
    exploreExample: String,
    exploreOptions: List<Pair<String, String>>,
    timelineItems: List<BookSourceDebugTimelineState.DebugItem>,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onBack: () -> Unit,
    onAction: (Int) -> Unit,
    onExploreClick: () -> Unit,
    onExploreSelected: (String, String) -> Unit,
    onInfoClick: () -> Unit,
    onTocClick: () -> Unit,
    onContentClick: () -> Unit,
    onPhaseClick: (BookSourceDebugTimelineState.DebugItem.Phase) -> Unit,
) {
    var showExploreSelector by remember { mutableStateOf(false) }
    val phases = remember(timelineItems) {
        timelineItems.filterIsInstance<BookSourceDebugTimelineState.DebugItem.Phase>()
    }
    SourceDebugScaffold(
        query = query,
        searchHint = stringResource(R.string.search_book_key),
        helpVisible = helpVisible,
        menuItems = bookSourceDebugMenuItems(),
        timelineItems = phases,
        onQueryChange = onQueryChange,
        onSearch = onSearch,
        onFocusChanged = onFocusChanged,
        onBack = onBack,
        onAction = onAction,
        onPhaseClick = onPhaseClick,
        timelineBottomPadding = 92.dp,
    ) { submit ->
        BookSourceDebugHelp(
            sourceType = sourceType,
            searchExample = searchExample,
            exploreExample = exploreExample,
            onSearch = submit,
            onExploreClick = onExploreClick,
            onExploreLongClick = {
                if (exploreOptions.isNotEmpty()) showExploreSelector = true
            },
            onInfoClick = onInfoClick,
            onTocClick = onTocClick,
            onContentClick = onContentClick,
        )
    }
    if (showExploreSelector) {
        SourceDebugOptionSelectorDialog(
            title = "选择发现",
            options = exploreOptions,
            onDismiss = { showExploreSelector = false },
            onSelected = { title, url ->
                showExploreSelector = false
                onExploreSelected(title, url)
            },
        )
    }
}

@Composable
private fun bookSourceDebugMenuItems(): List<NgExpandableActionMenuItem> = listOf(
    NgExpandableActionMenuItem(
        R.id.menu_scan,
        R.string.scan_qr_code,
        R.drawable.ic_scan,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_search_src,
        R.string.search_src,
        R.drawable.ic_code,
        dividerBefore = true,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_book_src,
        R.string.boo_src,
        R.drawable.ic_code,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_toc_src,
        R.string.toc_src,
        R.drawable.ic_code,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_content_src,
        R.string.content_src,
        R.drawable.ic_code,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_ai_repair,
        R.string.book_source_debug_ai_repair,
        R.drawable.ic_ai,
        dividerBefore = true,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_network_log,
        R.string.network_request_log,
        R.drawable.ic_network_check,
        dividerBefore = true,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_refresh_explore,
        R.string.refresh_explore,
        R.drawable.ic_refresh_black_24dp,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_help,
        R.string.help,
        R.drawable.ic_help,
    ),
)

@Composable
private fun BookSourceDebugHelp(
    sourceType: Int,
    searchExample: String,
    exploreExample: String,
    onSearch: (String) -> Unit,
    onExploreClick: () -> Unit,
    onExploreLongClick: () -> Unit,
    onInfoClick: () -> Unit,
    onTocClick: () -> Unit,
    onContentClick: () -> Unit,
) {
    val typeLabel = when (sourceType) {
        BookSourceType.image -> "图片类"
        BookSourceType.audio -> "音频类"
        BookSourceType.video -> "视频类"
        BookSourceType.file -> "文件类"
        else -> "文本类"
    }
    val typeHint = when (sourceType) {
        BookSourceType.image -> "正文阶段将自动提取 <img> 图片列表并抽样探活图床"
        BookSourceType.audio -> "正文阶段将自动提取音频流 URL 并探活可达性"
        BookSourceType.video -> "正文阶段将自动提取视频播放链接并探活可达性"
        BookSourceType.file -> "详情阶段将跳过目录并提取/探活文件下载链接"
        else -> "正文阶段将统计可见有效字数并提示短文本/验证页"
    }
    SourceDebugHelpCard(
        typeLabel = typeLabel,
        typeHint = typeHint,
        verticalSpacing = 8.dp,
    ) {
        SourceDebugHelpSection(title = "调试搜索>>输入关键字，如：") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NgActionChip(text = searchExample, onClick = { onSearch(searchExample) })
                NgActionChip(text = "系统", onClick = { onSearch("系统") })
            }
        }
        SourceDebugHelpSection(title = "调试发现>>输入发现URL，如：") {
            NgActionChip(
                text = exploreExample,
                onClick = onExploreClick,
                onLongClick = onExploreLongClick,
            )
        }
        SourceDebugHelpSection(title = "调试详情页>>输入详情页URL，如：") {
            NgActionChip(
                text = "https://m.qidian.com/book/1015609210",
                onClick = onInfoClick,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (sourceType != BookSourceType.file) {
            SourceDebugHelpSection(title = "调试目录页>>输入目录页URL，如：") {
                NgActionChip(
                    text = "++https://www.zhaishuyuan.com/read/30394",
                    onClick = onTocClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val contentHintTitle = when (sourceType) {
                BookSourceType.image -> "调试图片正文页>>输入章节URL，如："
                BookSourceType.audio -> "调试音频正文页>>输入章节URL，如："
                BookSourceType.video -> "调试视频播放页>>输入剧集URL，如："
                else -> "调试正文页>>输入正文页URL，如："
            }
            SourceDebugHelpSection(title = contentHintTitle) {
                NgActionChip(
                    text = "--https://www.zhaishuyuan.com/chapter/30394/20940996",
                    onClick = onContentClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
