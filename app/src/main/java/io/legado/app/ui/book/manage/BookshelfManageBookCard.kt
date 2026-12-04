package io.legado.app.ui.book.manage

import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isImage
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isVideo
import io.legado.app.help.book.menuCapabilities
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuVariant
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.ui.source.manage.SourceManageRowSkeleton
import io.legado.app.ui.source.manage.SourceManageRowSlotState
import io.legado.app.ui.source.manage.SourceMiniTag
import io.legado.app.utils.ConvertUtils

private const val ROW_ACTION_COVER = 0x57000001
private const val ROW_ACTION_DOWNLOAD = 0x57000002
private const val ROW_ACTION_GROUP = 0x57000003
private const val ROW_ACTION_EXPORT = 0x57000004

internal fun formatBookshelfCacheSize(bytes: Long): String =
    if (bytes == 0L) "0 B" else ConvertUtils.formatFileSize(bytes)

private fun Book.typeTagLabelRes(): Int = when {
    isImage -> R.string.book_source_filter_type_image
    isVideo -> R.string.book_source_filter_type_video
    isAudio -> R.string.book_source_filter_type_audio
    isLocal -> R.string.book_source_filter_type_file
    else -> R.string.book_source_filter_type_text
}

@Composable
internal fun BookshelfManageBookRow(
    book: Book,
    selected: Boolean,
    groupNames: String,
    cachedChapterCount: Int?,
    cacheChapterTotal: Int?,
    showDivider: Boolean,
    modifier: Modifier = Modifier,
    bodyDragModifier: Modifier = Modifier,
    onToggleSelected: () -> Unit,
    onOpenDetails: () -> Unit,
    onSwipeDelete: () -> Unit,
    onDownloadBook: () -> Unit,
    onExportBook: () -> Unit,
    onGroupBook: () -> Unit,
    onFetchCover: () -> Unit,
) {
    val totalChapters = (cacheChapterTotal ?: book.totalChapterNum).coerceAtLeast(0)
    val chapterText = when {
        book.isLocal -> "${totalChapters}章"
        cachedChapterCount != null -> "${cachedChapterCount}/${totalChapters}章"
        else -> "${totalChapters}章"
    }
    val sourceText = if (book.isLocal) {
        stringResource(R.string.local)
    } else {
        book.originName.ifBlank { "未知来源" }
    }
    val subtitleText = "$chapterText · $sourceText"
    val canDownload = !book.isLocal && book.menuCapabilities.download
    val canExport = book.menuCapabilities.export
    val rowMenuItems = remember(book.bookUrl, canDownload, canExport) {
        listOf(
            NgExpandableActionMenuItem(
                itemId = ROW_ACTION_COVER,
                titleRes = 0,
                title = "封面",
                iconRes = R.drawable.ic_image,
            ),
            NgExpandableActionMenuItem(
                itemId = ROW_ACTION_DOWNLOAD,
                titleRes = 0,
                title = "下载",
                iconRes = R.drawable.ic_download_line,
                enabled = canDownload,
            ),
            NgExpandableActionMenuItem(
                itemId = ROW_ACTION_GROUP,
                titleRes = R.string.group,
                iconRes = R.drawable.ic_bookshelf_manage_group,
            ),
            NgExpandableActionMenuItem(
                itemId = ROW_ACTION_EXPORT,
                titleRes = R.string.export,
                iconRes = R.drawable.ic_bookshelf_manage_export_content,
                enabled = canExport,
            ),
        )
    }

    SourceManageRowSkeleton(
        sourceKey = book.bookUrl,
        title = book.name,
        enabled = true,
        slotState = SourceManageRowSlotState(
            selected = selected,
            showDivider = showDivider,
            manualSort = false,
            modifier = modifier,
            bodyDragModifier = bodyDragModifier,
        ),
        menuItems = rowMenuItems,
        onSelectionChange = { onToggleSelected() },
        onClick = onOpenDetails,
        onSwipeDelete = onSwipeDelete,
        onMenuItemClick = { item ->
            when (item.itemId) {
                ROW_ACTION_COVER -> onFetchCover()
                ROW_ACTION_DOWNLOAD -> onDownloadBook()
                ROW_ACTION_GROUP -> onGroupBook()
                ROW_ACTION_EXPORT -> onExportBook()
            }
        },
        subtitle = subtitleText,
        rowHeight = 62.dp,
        showReachabilityDot = false,
        menuButtonSize = 34.dp,
        menuButtonCornerRadius = 10.dp,
        menuIconSize = 18.dp,
        menuWidth = 128.dp,
        menuVariant = NgExpandableActionMenuVariant.END_ANCHORED_DROPDOWN,
        trailingSpacerWidth = 4.dp,
        dividerStartPadding = 12.dp,
        tagsContent = {
            SourceMiniTag(
                text = groupNames.ifBlank { stringResource(R.string.no_group) },
                containerColor = Color(NgTheme.colors.surfaceVariant),
                contentColor = Color(NgTheme.colors.onSurfaceVariant),
                modifier = Modifier.widthIn(max = 68.dp),
            )
            SourceMiniTag(
                text = stringResource(book.typeTagLabelRes()),
                containerColor = Color(NgTheme.colors.primaryContainer),
                contentColor = Color(NgTheme.colors.primary),
            )
        },
    )
}
