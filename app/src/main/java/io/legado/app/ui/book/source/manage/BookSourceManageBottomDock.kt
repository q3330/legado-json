package io.legado.app.ui.book.source.manage

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.constant.BookSourceType
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.source.manage.SourceManageBottomDock

private const val ORDER_ACTION_PARENT_ID = 0x56100002
private const val CAPABILITY_ACTION_ID = 0x56100003
private const val TYPE_ACTION_ID = 0x56100004

@Composable
internal fun BookSourceManageBottomDock(
    selectedCount: Int,
    totalCount: Int,
    selectAllState: ToggleableState,
    selectedSingleType: Int? = null,
    showDedupeExpandAll: Boolean = false,
    allDedupeExpanded: Boolean = false,
    modifier: Modifier = Modifier,
    onAction: (BookSourceManageAction) -> Unit,
) {
    SourceManageBottomDock(
        selectedCount = selectedCount,
        totalCount = totalCount,
        selectAllState = selectAllState,
        moreItems = bookSourceDockMoreItems(selectedSingleType),
        onSelectAll = { onAction(BookSourceManageAction.SelectAll) },
        onClearSelection = { onAction(BookSourceManageAction.ClearSelection) },
        onDeleteSelection = { onAction(BookSourceManageAction.DeleteSelection) },
        onMoreItemClick = { item -> onAction(item.toBookSourceManageAction()) },
        modifier = modifier,
        showDedupeExpandAll = showDedupeExpandAll,
        allDedupeExpanded = allDedupeExpanded,
        onToggleAllDedupe = { onAction(BookSourceManageAction.ToggleAllDedupe) },
        moreMenuWidth = 174.dp,
        moreMenuOffset = DpOffset(x = (-90).dp, y = (-12).dp),
    )
}

internal fun checkSourceActionLabelRes(selectedSingleType: Int?): Int = when (selectedSingleType) {
    BookSourceType.default -> R.string.check_select_source_text
    BookSourceType.image -> R.string.check_select_source_image
    BookSourceType.video -> R.string.check_select_source_video
    BookSourceType.audio -> R.string.check_select_source_audio
    BookSourceType.file -> R.string.check_select_source_file
    else -> R.string.check_select_source
}

@Composable
private fun bookSourceDockMoreItems(selectedSingleType: Int?): List<NgExpandableActionMenuItem> = listOf(
    NgExpandableActionMenuItem(
        CAPABILITY_ACTION_ID,
        R.string.book_source_capability_manage,
        R.drawable.ic_settings,
    ),
    NgExpandableActionMenuItem(
        TYPE_ACTION_ID,
        R.string.book_source_type_manage,
        R.drawable.ic_sort,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_add_group,
        R.string.add_group,
        R.drawable.ic_add,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_auto_group,
        R.string.auto_group,
        R.drawable.ic_groups,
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
        checkSourceActionLabelRes(selectedSingleType),
        R.drawable.ic_check_source,
    ),
    NgExpandableActionMenuItem(
        R.id.menu_check_selected_interval,
        R.string.check_selected_interval,
        R.drawable.ic_select_interval,
    ),
    NgExpandableActionMenuItem(
        ORDER_ACTION_PARENT_ID,
        R.string.sort,
        R.drawable.ic_sort,
        children = listOf(
            NgExpandableActionMenuItem(R.id.menu_top_sel, R.string.selection_to_top, R.drawable.ic_arrow_drop_up),
            NgExpandableActionMenuItem(R.id.menu_bottom_sel, R.string.selection_to_bottom, R.drawable.ic_arrow_down),
        ),
    ),
    NgExpandableActionMenuItem(
        R.id.menu_export_selection,
        R.string.book_source_export_share,
        R.drawable.ic_export,
    ),
)

private fun NgExpandableActionMenuItem.toBookSourceManageAction(): BookSourceManageAction =
    when (itemId) {
        R.id.menu_enable_selection -> BookSourceManageAction.EnableSelection
        R.id.menu_disable_selection -> BookSourceManageAction.DisableSelection
        CAPABILITY_ACTION_ID -> BookSourceManageAction.ConfigureSelectionCapabilities
        TYPE_ACTION_ID -> BookSourceManageAction.ConfigureSelectionType
        R.id.menu_add_group -> BookSourceManageAction.AddSelectionToGroup
        R.id.menu_clear_group -> BookSourceManageAction.ClearSelectionGroups
        R.id.menu_auto_group -> BookSourceManageAction.AutoGroupSelection
        R.id.menu_check_source -> BookSourceManageAction.CheckSelection
        R.id.menu_check_selected_interval -> BookSourceManageAction.CompleteSelectionInterval
        R.id.menu_top_sel -> BookSourceManageAction.TopSelection
        R.id.menu_bottom_sel -> BookSourceManageAction.BottomSelection
        R.id.menu_export_selection -> BookSourceManageAction.ExportOrShareSelection
        R.id.menu_del_selection -> BookSourceManageAction.DeleteSelection
        else -> error("Unknown book source dock action: $itemId")
    }
