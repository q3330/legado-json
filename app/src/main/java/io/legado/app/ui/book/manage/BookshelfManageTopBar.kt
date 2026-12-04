package io.legado.app.ui.book.manage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isImage
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isVideo
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.source.manage.SourceManageTopBar

private const val ALL_GROUP_ITEM_ID = 0x53FFFFFF
private const val UNGROUPED_GROUP_ITEM_ID = 0x53FFFFFE
private const val SORT_MENU_ITEM_ID = 0x53FFFFFC
private const val FILTER_TYPE_PARENT_ITEM_ID = 0x53FFFFF0
private const val FILTER_GROUP_PARENT_ITEM_ID = 0x53FFFFF1
private const val FILTER_TYPE_ITEM_ID_BASE = 0x53FFFFE0
private const val GROUP_ITEM_ID_BASE = 0x54000000
private const val SORT_ITEM_ID_BASE = 0x55000000

internal enum class BookshelfManageTypeFilter {
    TEXT,
    IMAGE,
    VIDEO,
    AUDIO,
    FILE;

    fun matches(book: Book): Boolean = when (this) {
        IMAGE -> book.isImage
        VIDEO -> book.isVideo
        AUDIO -> book.isAudio
        FILE -> !book.isImage && !book.isVideo && !book.isAudio && book.isLocal
        TEXT -> !book.isImage && !book.isVideo && !book.isAudio && !book.isLocal
    }
}

@Composable
internal fun BookshelfManageTopBar(
    query: String,
    groups: List<BookGroup>,
    selectedGroupId: Long,
    selectedTypeFilter: BookshelfManageTypeFilter?,
    sortOrder: BookshelfManageSort,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onResetFilter: () -> Unit,
    onTypeFilterSelected: (BookshelfManageTypeFilter) -> Unit,
    onGroupSelected: (groupId: Long) -> Unit,
    onGroupManage: () -> Unit,
    onSortChange: (BookshelfManageSort) -> Unit,
) {
    val groupedEntries = remember(groups) {
        groups.filterNot { it.groupId == BookGroup.IdAll || it.groupId == BookGroup.IdNoGroup }
    }
    val filterActive = selectedGroupId != BookGroup.IdAll || selectedTypeFilter != null
    val filterMenuItems = remember(groupedEntries, selectedGroupId, selectedTypeFilter) {
        listOf(
            NgExpandableActionMenuItem(
                itemId = ALL_GROUP_ITEM_ID,
                titleRes = R.string.all,
                iconRes = R.drawable.ic_select_all,
                checked = selectedGroupId == BookGroup.IdAll && selectedTypeFilter == null,
            ),
            NgExpandableActionMenuItem(
                itemId = FILTER_TYPE_PARENT_ITEM_ID,
                titleRes = R.string.book_source_filter_type,
                iconRes = R.drawable.ic_sort,
                children = listOf(
                    NgExpandableActionMenuItem(
                        itemId = FILTER_TYPE_ITEM_ID_BASE + BookshelfManageTypeFilter.TEXT.ordinal,
                        titleRes = R.string.book_source_filter_type_text,
                        iconRes = R.drawable.ic_ai_capability_text,
                        checked = selectedTypeFilter == BookshelfManageTypeFilter.TEXT,
                    ),
                    NgExpandableActionMenuItem(
                        itemId = FILTER_TYPE_ITEM_ID_BASE + BookshelfManageTypeFilter.IMAGE.ordinal,
                        titleRes = R.string.book_source_filter_type_image,
                        iconRes = R.drawable.ic_image,
                        checked = selectedTypeFilter == BookshelfManageTypeFilter.IMAGE,
                    ),
                    NgExpandableActionMenuItem(
                        itemId = FILTER_TYPE_ITEM_ID_BASE + BookshelfManageTypeFilter.VIDEO.ordinal,
                        titleRes = R.string.book_source_filter_type_video,
                        iconRes = R.drawable.ic_ai_capability_video,
                        checked = selectedTypeFilter == BookshelfManageTypeFilter.VIDEO,
                    ),
                    NgExpandableActionMenuItem(
                        itemId = FILTER_TYPE_ITEM_ID_BASE + BookshelfManageTypeFilter.AUDIO.ordinal,
                        titleRes = R.string.book_source_filter_type_audio,
                        iconRes = R.drawable.ic_tts_headphones,
                        checked = selectedTypeFilter == BookshelfManageTypeFilter.AUDIO,
                    ),
                    NgExpandableActionMenuItem(
                        itemId = FILTER_TYPE_ITEM_ID_BASE + BookshelfManageTypeFilter.FILE.ordinal,
                        titleRes = R.string.book_source_filter_type_file,
                        iconRes = R.drawable.ic_folder_open,
                        checked = selectedTypeFilter == BookshelfManageTypeFilter.FILE,
                    ),
                ),
            ),
            NgExpandableActionMenuItem(
                itemId = FILTER_GROUP_PARENT_ITEM_ID,
                titleRes = R.string.book_source_filter_group,
                iconRes = R.drawable.ic_groups,
                children = listOf(
                    NgExpandableActionMenuItem(
                        itemId = UNGROUPED_GROUP_ITEM_ID,
                        titleRes = R.string.no_group,
                        iconRes = R.drawable.ic_bookshelf_dock_ungrouped,
                        checked = selectedGroupId == BookGroup.IdNoGroup,
                    ),
                ) + groupedEntries.mapIndexed { index, group ->
                    NgExpandableActionMenuItem(
                        itemId = GROUP_ITEM_ID_BASE + index,
                        titleRes = 0,
                        iconRes = when (group.groupId) {
                            BookGroup.IdLocal -> R.drawable.ic_bookshelf_dock_local
                            BookGroup.IdAudio -> R.drawable.ic_bookshelf_dock_audio
                            BookGroup.IdNovel -> R.drawable.ic_bookshelf_dock_novel
                            BookGroup.IdManga -> R.drawable.ic_source_group_comic
                            BookGroup.IdVideo -> R.drawable.ic_bookshelf_dock_video
                            else -> R.drawable.ic_bookshelf_manage_filter_group
                        },
                        title = group.groupName,
                        checked = group.groupId == selectedGroupId,
                    )
                },
            ),
        )
    }
    val sortMenuItems = remember(sortOrder) {
        BookshelfManageSort.entries.map { sort ->
            NgExpandableActionMenuItem(
                itemId = SORT_ITEM_ID_BASE + sort.ordinal,
                titleRes = when (sort) {
                    BookshelfManageSort.FOLLOW_BOOKSHELF -> R.string.bookshelf_manage_sort_follow
                    BookshelfManageSort.RECENT_READ -> R.string.bookshelf_manage_sort_read
                    BookshelfManageSort.RECENT_UPDATE -> R.string.bookshelf_manage_sort_update
                    BookshelfManageSort.NAME -> R.string.bookshelf_manage_sort_name
                    BookshelfManageSort.CACHE_SIZE -> R.string.bookshelf_manage_cache_sort
                    BookshelfManageSort.MANUAL -> R.string.sort_manual
                },
                iconRes = when (sort) {
                    BookshelfManageSort.FOLLOW_BOOKSHELF -> R.drawable.ic_bookshelf_dock_all
                    BookshelfManageSort.RECENT_READ -> R.drawable.ic_history
                    BookshelfManageSort.RECENT_UPDATE -> R.drawable.ic_update
                    BookshelfManageSort.NAME -> R.drawable.ic_sort
                    BookshelfManageSort.CACHE_SIZE -> R.drawable.ic_cache_octicon
                    BookshelfManageSort.MANUAL -> R.drawable.ic_drag_handle
                },
                checked = sortOrder == sort,
            )
        }
    }
    val mainMenuItems = remember(sortMenuItems) {
        listOf(
            NgExpandableActionMenuItem(
                itemId = R.id.menu_group_manage,
                titleRes = R.string.group_manage,
                iconRes = R.drawable.ic_bookshelf_manage_filter_settings,
            ),
            NgExpandableActionMenuItem(
                itemId = SORT_MENU_ITEM_ID,
                titleRes = R.string.sort,
                iconRes = R.drawable.ic_swap_vert,
                children = sortMenuItems,
            ),
        )
    }
    val filterDefaultExpandedItemIds = remember(selectedGroupId, selectedTypeFilter) {
        when {
            selectedTypeFilter != null -> setOf(FILTER_TYPE_PARENT_ITEM_ID)
            else -> setOf(FILTER_GROUP_PARENT_ITEM_ID)
        }
    }

    SourceManageTopBar(
        query = query,
        searchHint = stringResource(R.string.search_book_key),
        filterActive = filterActive,
        filterItems = filterMenuItems,
        filterDefaultExpandedItemIds = filterDefaultExpandedItemIds,
        isGroupView = false,
        mainMenuActive = false,
        mainMenuItems = mainMenuItems,
        mainMenuDefaultExpandedItemIds = setOf(SORT_MENU_ITEM_ID),
        onBack = onBack,
        onQueryChange = onQueryChange,
        onFilterItemClick = { item ->
            when (item.itemId) {
                ALL_GROUP_ITEM_ID -> onResetFilter()
                UNGROUPED_GROUP_ITEM_ID -> onGroupSelected(BookGroup.IdNoGroup)
                else -> {
                    val typeFilter = BookshelfManageTypeFilter.entries.getOrNull(
                        item.itemId - FILTER_TYPE_ITEM_ID_BASE
                    )
                    if (typeFilter != null) {
                        onTypeFilterSelected(typeFilter)
                    } else {
                        groupedEntries.getOrNull(item.itemId - GROUP_ITEM_ID_BASE)?.let { group ->
                            onGroupSelected(group.groupId)
                        }
                    }
                }
            }
        },
        onMainMenuItemClick = { item ->
            when (item.itemId) {
                R.id.menu_group_manage -> onGroupManage()
                else -> {
                    BookshelfManageSort.entries.getOrNull(item.itemId - SORT_ITEM_ID_BASE)?.let { sort ->
                        onSortChange(sort)
                    }
                }
            }
        },
        showViewModeToggle = false,
    )
}
