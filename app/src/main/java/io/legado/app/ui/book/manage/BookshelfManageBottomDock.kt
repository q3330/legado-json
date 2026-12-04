package io.legado.app.ui.book.manage

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.help.book.menuCapabilities
import io.legado.app.model.localBook.canExtractOriginalCover
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.source.manage.SourceManageBottomDock

private const val CACHE_ACTION_ID = 0x56200001
private const val EXPORT_CONTENT_ACTION_ID = 0x56200002
private const val GROUP_ACTION_ID = 0x56200003
private const val UPDATE_COVER_ACTION_ID = 0x56200010

internal enum class BookshelfManageDockAction {
    CACHE,
    UPDATE_COVER,
    EXPORT_CONTENT,
    GROUP,
    EXPORT_SOURCE,
    CHANGE_SOURCE,
    ENABLE_UPDATE,
    DISABLE_UPDATE,
    REMOVE_GROUP,
    CLEAR_CACHE,
    DELETE
}

internal fun BookshelfManageDockAction.isApplicable(book: Book, hasCache: Boolean): Boolean {
    val capabilities = book.menuCapabilities
    return when (this) {
        BookshelfManageDockAction.CACHE -> capabilities.download
        BookshelfManageDockAction.EXPORT_CONTENT -> capabilities.export
        BookshelfManageDockAction.EXPORT_SOURCE,
        BookshelfManageDockAction.CHANGE_SOURCE -> capabilities.changeSource
        BookshelfManageDockAction.ENABLE_UPDATE,
        BookshelfManageDockAction.DISABLE_UPDATE -> capabilities.update
        BookshelfManageDockAction.UPDATE_COVER -> canExtractOriginalCover(book)
        BookshelfManageDockAction.CLEAR_CACHE -> hasCache
        else -> true
    }
}

@Composable
internal fun BookshelfManageBottomDock(
    selectedCount: Int,
    totalCount: Int,
    selectAllState: ToggleableState,
    eligibleCounts: Map<BookshelfManageDockAction, Int>,
    modifier: Modifier = Modifier,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onAction: (BookshelfManageDockAction) -> Unit
) {
    SourceManageBottomDock(
        selectedCount = selectedCount,
        totalCount = totalCount,
        selectAllState = selectAllState,
        moreItems = dockMoreItems().map { item ->
            item.copy(enabled = (eligibleCounts[item.toDockAction()] ?: 0) > 0)
        },
        onSelectAll = onSelectAll,
        onClearSelection = onClearSelection,
        onMoreItemClick = { item -> onAction(item.toDockAction()) },
        modifier = modifier,
        selectedCountText = stringResource(R.string.bookshelf_manage_selected_count, selectedCount),
        onDeleteSelection = { onAction(BookshelfManageDockAction.DELETE) },
        moreMenuWidth = 160.dp,
        moreMenuOffset = DpOffset(x = (-76).dp, y = (-12).dp),
    )
}

@Composable
private fun dockMoreItems(): List<NgExpandableActionMenuItem> = listOf(
    NgExpandableActionMenuItem(
        itemId = CACHE_ACTION_ID,
        titleRes = R.string.book_cache,
        iconRes = R.drawable.ic_bookshelf_manage_cache,
    ),
    NgExpandableActionMenuItem(
        itemId = EXPORT_CONTENT_ACTION_ID,
        titleRes = R.string.export,
        iconRes = R.drawable.ic_bookshelf_manage_export_content,
    ),
    NgExpandableActionMenuItem(
        itemId = GROUP_ACTION_ID,
        titleRes = R.string.group,
        iconRes = R.drawable.ic_bookshelf_manage_group,
    ),
    NgExpandableActionMenuItem(
        itemId = R.id.menu_export_selection,
        titleRes = R.string.export_book_source,
        iconRes = R.drawable.ic_bookshelf_manage_export_source,
    ),
    NgExpandableActionMenuItem(
        itemId = R.id.menu_change_source,
        titleRes = R.string.change_source_batch,
        iconRes = R.drawable.ic_bookshelf_manage_change_source,
    ),
    NgExpandableActionMenuItem(
        itemId = R.id.menu_update_enable,
        titleRes = R.string.allow_update,
        iconRes = R.drawable.ic_bookshelf_manage_allow_update,
    ),
    NgExpandableActionMenuItem(
        itemId = R.id.menu_update_disable,
        titleRes = R.string.disable_update,
        iconRes = R.drawable.ic_bookshelf_manage_disable_update,
    ),
    NgExpandableActionMenuItem(
        itemId = R.id.menu_remove_to_group,
        titleRes = R.string.set_ungrouped,
        iconRes = R.drawable.ic_bookshelf_manage_ungroup,
    ),
    NgExpandableActionMenuItem(
        itemId = UPDATE_COVER_ACTION_ID,
        titleRes = R.string.update_book_cover,
        iconRes = R.drawable.ic_bookshelf_manage_cover,
    ),
    NgExpandableActionMenuItem(
        itemId = R.id.menu_clear_cache,
        titleRes = R.string.clear_cache,
        iconRes = R.drawable.ic_bookshelf_manage_clear_cache,
    ),
)

private fun NgExpandableActionMenuItem.toDockAction(): BookshelfManageDockAction {
    return when (itemId) {
        CACHE_ACTION_ID -> BookshelfManageDockAction.CACHE
        UPDATE_COVER_ACTION_ID -> BookshelfManageDockAction.UPDATE_COVER
        EXPORT_CONTENT_ACTION_ID -> BookshelfManageDockAction.EXPORT_CONTENT
        GROUP_ACTION_ID -> BookshelfManageDockAction.GROUP
        R.id.menu_export_selection -> BookshelfManageDockAction.EXPORT_SOURCE
        R.id.menu_change_source -> BookshelfManageDockAction.CHANGE_SOURCE
        R.id.menu_update_enable -> BookshelfManageDockAction.ENABLE_UPDATE
        R.id.menu_update_disable -> BookshelfManageDockAction.DISABLE_UPDATE
        R.id.menu_remove_to_group -> BookshelfManageDockAction.REMOVE_GROUP
        R.id.menu_clear_cache -> BookshelfManageDockAction.CLEAR_CACHE
        else -> error("Unknown bookshelf dock action: $itemId")
    }
}
