package io.legado.app.ui.main.rss

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.main.MainSourceTopBar

private const val RSS_FAVORITE_ITEM_ID = 0x53000001
private const val RSS_GROUP_ITEM_ID = 0x53000002
private const val RSS_ALL_GROUP_ITEM_ID = 0x53000003
private const val RSS_SOURCE_MANAGE_ITEM_ID = 0x53000004
private const val RSS_GROUP_CHILD_ITEM_ID_BASE = 0x53100000

@Composable
internal fun RssTopBar(
    query: String,
    groups: List<String>,
    selectedGroup: String?,
    modernStyle: Boolean,
    currentSourceUrl: String? = null,
    currentSourceName: String = "",
    searchEnabled: Boolean = true,
    categoriesExpanded: Boolean = false,
    onOpenSourcePicker: () -> Unit = {},
    onToggleCategories: () -> Unit = {},
    onDismissCategories: () -> Unit = {},
    onCategoryAnchorPosition: (Float) -> Unit = {},
    onToggleModernStyle: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit = {},
    onGroupSelected: (String?) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenSourceManage: () -> Unit,
) {
    val menuItems = remember(groups, selectedGroup) {
        listOf(
            NgExpandableActionMenuItem(
                itemId = RSS_FAVORITE_ITEM_ID,
                titleRes = R.string.favorite,
                iconRes = R.drawable.ic_star,
            ),
            NgExpandableActionMenuItem(
                itemId = RSS_GROUP_ITEM_ID,
                titleRes = R.string.group,
                iconRes = R.drawable.ic_groups,
                checked = selectedGroup != null,
                children = buildList {
                    add(
                        NgExpandableActionMenuItem(
                            itemId = RSS_ALL_GROUP_ITEM_ID,
                            titleRes = R.string.all,
                            iconRes = R.drawable.ic_check_source,
                            checked = selectedGroup == null,
                        )
                    )
                    groups.forEachIndexed { index, group ->
                        add(
                            NgExpandableActionMenuItem(
                                itemId = RSS_GROUP_CHILD_ITEM_ID_BASE + index,
                                titleRes = 0,
                                iconRes = R.drawable.ic_groups,
                                title = group,
                                checked = group == selectedGroup,
                            )
                        )
                    }
                },
            ),
            NgExpandableActionMenuItem(
                itemId = RSS_SOURCE_MANAGE_ITEM_ID,
                titleRes = R.string.rss_source_manage,
                iconRes = R.drawable.ic_settings,
                dividerBefore = true,
            ),
        )
    }

    MainSourceTopBar(
        query = query,
        classicSearchHint = stringResource(R.string.search_rss_source),
        modernStyle = modernStyle,
        modernStyleContentDescription = if (modernStyle) "切换为经典订阅样式" else "切换为新版订阅样式",
        currentSourceUrl = currentSourceUrl,
        currentSourceName = currentSourceName,
        switchSourceDescription = "切换订阅源",
        fallbackSourceGlyph = "订",
        searchEnabled = searchEnabled,
        menuItems = menuItems,
        onMenuItemClick = { item ->
            when (item.itemId) {
                RSS_FAVORITE_ITEM_ID -> onOpenFavorites()
                RSS_ALL_GROUP_ITEM_ID -> onGroupSelected(null)
                RSS_SOURCE_MANAGE_ITEM_ID -> onOpenSourceManage()
                else -> {
                    val index = item.itemId - RSS_GROUP_CHILD_ITEM_ID_BASE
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
