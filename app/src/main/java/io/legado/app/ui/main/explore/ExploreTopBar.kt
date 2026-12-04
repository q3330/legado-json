package io.legado.app.ui.main.explore

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.constant.BookSourceType
import io.legado.app.ui.book.source.BookSourceGroupIcon
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.main.MainSourceTopBar

private const val EXPLORE_GROUP_ITEM_ID_BASE = 0x51000000
private const val EXPLORE_LAYOUT_LIST_ITEM_ID = 0x52000001
private const val EXPLORE_LAYOUT_GRID_ITEM_ID = 0x52000002
private const val EXPLORE_LAYOUT_GROUP_GRID_ITEM_ID = 0x52000003
private const val EXPLORE_TYPE_PARENT_ITEM_ID = 0x52000100
private const val EXPLORE_TYPE_TEXT_ITEM_ID = 0x52000101
private const val EXPLORE_TYPE_IMAGE_ITEM_ID = 0x52000102
private const val EXPLORE_TYPE_AUDIO_ITEM_ID = 0x52000103
private const val EXPLORE_TYPE_VIDEO_ITEM_ID = 0x52000104
private const val EXPLORE_TYPE_FILE_ITEM_ID = 0x52000105

@Composable
internal fun ExploreTopBar(
    query: String,
    groups: List<String>,
    selectedGroup: String?,
    selectedType: Int?,
    layoutMode: ExploreLayoutMode,
    modernStyle: Boolean,
    currentSourceUrl: String? = null,
    currentSourceName: String = "",
    searchEnabled: Boolean = true,
    isTranslating: Boolean = false,
    categoriesExpanded: Boolean = false,
    onOpenSourcePicker: () -> Unit = {},
    onTranslateBooks: () -> Unit = {},
    onToggleCategories: () -> Unit = {},
    onDismissCategories: () -> Unit = {},
    onCategoryAnchorPosition: (Float) -> Unit = {},
    onToggleModernStyle: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit = {},
    onGroupSelected: (String?) -> Unit,
    onTypeSelected: (Int?) -> Unit,
    onLayoutModeChange: (ExploreLayoutMode) -> Unit,
    onManageSources: () -> Unit,
) {
    val menuItems = remember(groups, selectedGroup, selectedType, layoutMode) {
        buildList {
            add(
                NgExpandableActionMenuItem(
                    itemId = EXPLORE_LAYOUT_LIST_ITEM_ID,
                    titleRes = R.string.replace_view_list,
                    iconRes = R.drawable.ic_chapter_list,
                    checked = layoutMode == ExploreLayoutMode.LIST,
                )
            )
            add(
                NgExpandableActionMenuItem(
                    itemId = EXPLORE_LAYOUT_GRID_ITEM_ID,
                    titleRes = R.string.explore_view_grid,
                    iconRes = R.drawable.ic_grid_menu,
                    checked = layoutMode == ExploreLayoutMode.GRID,
                )
            )
            add(
                NgExpandableActionMenuItem(
                    itemId = EXPLORE_LAYOUT_GROUP_GRID_ITEM_ID,
                    titleRes = R.string.explore_view_group_grid,
                    iconRes = R.drawable.ic_folder_outline,
                    checked = layoutMode == ExploreLayoutMode.GROUP_GRID,
                )
            )
            add(
                NgExpandableActionMenuItem(
                    itemId = R.id.menu_source_manage,
                    titleRes = R.string.book_source_manage,
                    iconRes = R.drawable.ic_cfg_source,
                    dividerBefore = true,
                )
            )
            add(
                NgExpandableActionMenuItem(
                    itemId = R.id.menu_1,
                    titleRes = R.string.all_source,
                    iconRes = R.drawable.ic_check_source,
                    dividerBefore = true,
                    checked = selectedGroup == null && selectedType == null,
                )
            )
            add(
                NgExpandableActionMenuItem(
                    itemId = EXPLORE_TYPE_PARENT_ITEM_ID,
                    titleRes = R.string.explore_type_sources,
                    iconRes = R.drawable.ic_sort,
                    children = listOf(
                        NgExpandableActionMenuItem(
                            itemId = EXPLORE_TYPE_TEXT_ITEM_ID,
                            titleRes = R.string.book_source_filter_type_text,
                            iconRes = R.drawable.ic_ai_capability_text,
                            checked = selectedType == BookSourceType.default,
                        ),
                        NgExpandableActionMenuItem(
                            itemId = EXPLORE_TYPE_IMAGE_ITEM_ID,
                            titleRes = R.string.book_source_filter_type_image,
                            iconRes = R.drawable.ic_image,
                            checked = selectedType == BookSourceType.image,
                        ),
                        NgExpandableActionMenuItem(
                            itemId = EXPLORE_TYPE_AUDIO_ITEM_ID,
                            titleRes = R.string.book_source_filter_type_audio,
                            iconRes = R.drawable.ic_tts_headphones,
                            checked = selectedType == BookSourceType.audio,
                        ),
                        NgExpandableActionMenuItem(
                            itemId = EXPLORE_TYPE_VIDEO_ITEM_ID,
                            titleRes = R.string.book_source_filter_type_video,
                            iconRes = R.drawable.ic_ai_capability_video,
                            checked = selectedType == BookSourceType.video,
                        ),
                        NgExpandableActionMenuItem(
                            itemId = EXPLORE_TYPE_FILE_ITEM_ID,
                            titleRes = R.string.book_source_filter_type_file,
                            iconRes = R.drawable.ic_folder_open,
                            checked = selectedType == BookSourceType.file,
                        ),
                    ),
                )
            )
            if (layoutMode != ExploreLayoutMode.GROUP_GRID) {
                groups.forEachIndexed { index, group ->
                    add(
                        NgExpandableActionMenuItem(
                            itemId = EXPLORE_GROUP_ITEM_ID_BASE + index,
                            titleRes = 0,
                            iconRes = BookSourceGroupIcon.resolve(group),
                            title = group,
                            checked = group == selectedGroup,
                        )
                    )
                }
            }
        }
    }

    MainSourceTopBar(
        query = query,
        classicSearchHint = stringResource(R.string.screen_find),
        modernStyle = modernStyle,
        modernStyleContentDescription = if (modernStyle) "切换为经典发现样式" else "切换为新版发现样式",
        currentSourceUrl = currentSourceUrl,
        currentSourceName = currentSourceName,
        switchSourceDescription = "切换书源",
        fallbackSourceGlyph = "源",
        searchEnabled = searchEnabled,
        menuItems = menuItems,
        defaultExpandedMenuItemIds = if (selectedType != null) {
            setOf(EXPLORE_TYPE_PARENT_ITEM_ID)
        } else {
            emptySet()
        },
        menuModifier = exploreDropdownMenuBounds(),
        onMenuItemClick = { item ->
            when (item.itemId) {
                EXPLORE_LAYOUT_LIST_ITEM_ID -> onLayoutModeChange(ExploreLayoutMode.LIST)
                EXPLORE_LAYOUT_GRID_ITEM_ID -> onLayoutModeChange(ExploreLayoutMode.GRID)
                EXPLORE_LAYOUT_GROUP_GRID_ITEM_ID -> onLayoutModeChange(ExploreLayoutMode.GROUP_GRID)
                R.id.menu_1 -> onGroupSelected(null)
                EXPLORE_TYPE_TEXT_ITEM_ID -> onTypeSelected(BookSourceType.default)
                EXPLORE_TYPE_IMAGE_ITEM_ID -> onTypeSelected(BookSourceType.image)
                EXPLORE_TYPE_AUDIO_ITEM_ID -> onTypeSelected(BookSourceType.audio)
                EXPLORE_TYPE_VIDEO_ITEM_ID -> onTypeSelected(BookSourceType.video)
                EXPLORE_TYPE_FILE_ITEM_ID -> onTypeSelected(BookSourceType.file)
                R.id.menu_source_manage -> onManageSources()
                else -> {
                    val index = item.itemId - EXPLORE_GROUP_ITEM_ID_BASE
                    onGroupSelected(groups.getOrNull(index))
                }
            }
        },
        onOpenSourcePicker = onOpenSourcePicker,
        onDismissCategories = onDismissCategories,
        onToggleModernStyle = onToggleModernStyle,
        onQueryChange = onQueryChange,
        onSearch = onSearch,
    )
}
