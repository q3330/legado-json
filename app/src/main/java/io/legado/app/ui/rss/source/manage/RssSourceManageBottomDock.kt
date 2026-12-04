package io.legado.app.ui.rss.source.manage

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.design.components.compose.NgMenuSelectionStyle
import io.legado.app.ui.source.manage.SourceManageBottomDock

private const val RSS_ORDER_PARENT_ID = 0x55100002
private const val RSS_TYPE_MANAGE_ID = 0x55100003

@Composable
internal fun RssSourceManageBottomDock(
    selectedCount: Int,
    totalCount: Int,
    selectAllState: ToggleableState,
    selectedAllEnabled: Boolean = false,
    showDedupeExpandAll: Boolean = false,
    allDedupeExpanded: Boolean = false,
    modifier: Modifier = Modifier,
    onAction: (RssSourceManageAction) -> Unit,
) {
    SourceManageBottomDock(
        selectedCount = selectedCount,
        totalCount = totalCount,
        selectAllState = selectAllState,
        moreItems = rssSourceDockMoreItems(selectedAllEnabled),
        onSelectAll = { onAction(RssSourceManageAction.SelectAll) },
        onClearSelection = { onAction(RssSourceManageAction.ClearSelection) },
        onDeleteSelection = { onAction(RssSourceManageAction.DeleteSelection) },
        onMoreItemClick = { item ->
            onAction(item.toRssSourceManageAction(selectedAllEnabled))
        },
        modifier = modifier,
        showDedupeExpandAll = showDedupeExpandAll,
        allDedupeExpanded = allDedupeExpanded,
        onToggleAllDedupe = { onAction(RssSourceManageAction.ToggleAllDedupe) },
        moreMenuWidth = 184.dp,
        moreMenuOffset = DpOffset(x = (-100).dp, y = (-12).dp),
    )
}

@Composable
private fun rssSourceDockMoreItems(selectedAllEnabled: Boolean): List<NgExpandableActionMenuItem> = listOf(
    NgExpandableActionMenuItem(
        itemId = R.id.menu_enable_selection,
        titleRes = R.string.enable_selection,
        iconRes = R.drawable.ic_check_circle_outline,
        checked = selectedAllEnabled,
        selectionStyle = NgMenuSelectionStyle.SWITCH,
    ),
    NgExpandableActionMenuItem(
        RSS_TYPE_MANAGE_ID,
        R.string.book_source_type_manage,
        R.drawable.ic_sort,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_add_group,
        R.string.add_group,
        R.drawable.ic_add,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_remove_group,
        R.string.remove_group,
        R.drawable.ic_clear,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_clear_group,
        R.string.clear_group,
        R.drawable.ic_clear,
        dividerBefore = true,
        danger = true,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_check_source,
        R.string.check_select_source,
        R.drawable.ic_check_source,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_check_selected_interval,
        R.string.check_selected_interval,
        R.drawable.ic_select_interval,
    ),
    NgExpandableActionMenuItem(
        RSS_ORDER_PARENT_ID,
        R.string.sort,
        R.drawable.ic_sort,
        children = listOf(
            NgExpandableActionMenuItem(
                R.id.menu_top_sel,
                R.string.selection_to_top,
                R.drawable.ic_arrow_drop_up,
            ),
            NgExpandableActionMenuItem(
                R.id.menu_bottom_sel,
                R.string.selection_to_bottom,
                R.drawable.ic_arrow_down,
            ),
        ),
    ),
    NgExpandableActionMenuItem(
        R.id.menu_export_selection,
        R.string.book_source_export_share,
        R.drawable.ic_export,
    ),
)

private fun NgExpandableActionMenuItem.toRssSourceManageAction(
    selectedAllEnabled: Boolean,
): RssSourceManageAction =
    when (itemId) {
        R.id.menu_enable_selection -> if (selectedAllEnabled) {
            RssSourceManageAction.DisableSelection
        } else {
            RssSourceManageAction.EnableSelection
        }
        R.id.menu_disable_selection -> RssSourceManageAction.DisableSelection
        RSS_TYPE_MANAGE_ID -> RssSourceManageAction.ConfigureSelectionType
        R.id.menu_add_group -> RssSourceManageAction.AddSelectionToGroup
        R.id.menu_remove_group -> RssSourceManageAction.RemoveSelectionFromGroup
        R.id.menu_clear_group -> RssSourceManageAction.ClearSelectionGroups
        R.id.menu_check_source -> RssSourceManageAction.CheckSelection
        R.id.menu_check_selected_interval -> RssSourceManageAction.CompleteSelectionInterval
        R.id.menu_top_sel -> RssSourceManageAction.TopSelection
        R.id.menu_bottom_sel -> RssSourceManageAction.BottomSelection
        R.id.menu_export_selection -> RssSourceManageAction.ExportOrShareSelection
        else -> RssSourceManageAction.DeleteSelection
    }
