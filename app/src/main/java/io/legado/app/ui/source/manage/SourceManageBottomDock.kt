package io.legado.app.ui.source.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.design.components.compose.NgExpandableActionMenu
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.design.components.compose.NgFileSelectionCheckboxVariant
import io.legado.app.ui.design.components.compose.NgFileSelectionTriStateCheckbox
import io.legado.app.ui.design.components.compose.NgFlatActionRail
import io.legado.app.ui.design.components.compose.NgFlatActionRailItem
import io.legado.app.ui.design.components.compose.NgFlatActionRailVariant
import io.legado.app.ui.design.components.compose.NgGlassDefaults
import io.legado.app.ui.design.components.compose.NgGlassSurface
import io.legado.app.ui.design.components.compose.NgMaterialRole
import io.legado.app.ui.design.components.compose.NgMenuSelectionStyle
import io.legado.app.ui.design.components.compose.NgPopupToggleState
import io.legado.app.ui.design.theme.NgTheme

/**
 * 书源管理与订阅源管理共用的底部批量操作栏：
 * 承载去重全部展开/收起按钮、全选三态框、已选计数、删除按钮以及可展开的「更多」菜单。
 */
@Composable
fun SourceManageBottomDock(
    selectedCount: Int,
    totalCount: Int,
    selectAllState: ToggleableState,
    moreItems: List<NgExpandableActionMenuItem>,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onMoreItemClick: (NgExpandableActionMenuItem) -> Unit,
    modifier: Modifier = Modifier,
    selectedCountText: String = stringResource(R.string.book_source_selected_count, selectedCount),
    showDeleteAction: Boolean = true,
    onDeleteSelection: () -> Unit = {},
    moreEnabled: Boolean = selectedCount > 0,
    showDedupeExpandAll: Boolean = false,
    allDedupeExpanded: Boolean = false,
    onToggleAllDedupe: () -> Unit = {},
    moreMenuWidth: Dp = 174.dp,
    moreMenuOffset: DpOffset = DpOffset(x = (-90).dp, y = (-12).dp),
) {
    val menuState = remember { NgPopupToggleState() }
    NgGlassSurface(
        modifier = modifier.fillMaxWidth(),
        role = NgMaterialRole.CONTROL,
        shape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp),
        style = NgGlassDefaults.bookDetailStyle(
            containerColor = colorResource(R.color.ng_bookshelf_manage_control_surface)
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showDedupeExpandAll) {
                val toggleLabel = stringResource(
                    if (allDedupeExpanded) {
                        R.string.book_source_dedupe_collapse_all
                    } else {
                        R.string.book_source_dedupe_expand_all
                    }
                )
                val buttonBg = if (allDedupeExpanded) {
                    Color(NgTheme.colors.primary)
                } else {
                    Color(NgTheme.colors.surfaceVariant)
                }
                val buttonFg = if (allDedupeExpanded) {
                    Color(NgTheme.colors.onPrimary)
                } else {
                    Color(NgTheme.colors.onSurface)
                }
                Box(
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .size(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(buttonBg)
                            .semantics { contentDescription = toggleLabel }
                            .clickable(onClick = onToggleAllDedupe),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_right_20),
                            contentDescription = null,
                            tint = buttonFg,
                            modifier = Modifier
                                .size(15.dp)
                                .rotate(if (allDedupeExpanded) 90f else 0f),
                        )
                    }
                }
            }
            NgFileSelectionTriStateCheckbox(
                state = selectAllState,
                onClick = {
                    if (selectAllState == ToggleableState.On) {
                        onClearSelection()
                    } else {
                        onSelectAll()
                    }
                },
                enabled = totalCount > 0,
                variant = NgFileSelectionCheckboxVariant.COMPACT,
            )
            Text(
                text = selectedCountText,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
                color = Color(NgTheme.colors.onSurface),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (showDeleteAction && selectedCount > 0) {
                Box(modifier = Modifier.width(84.dp)) {
                    NgFlatActionRail(
                        items = listOf(
                            NgFlatActionRailItem(
                                iconRes = R.drawable.ic_book_info_delete,
                                label = stringResource(R.string.delete),
                                enabled = true,
                                dangerIcon = true,
                                dangerLabel = true,
                            ),
                        ),
                        onItemClick = { onDeleteSelection() },
                        variant = NgFlatActionRailVariant.INLINE_DIVIDED,
                    )
                }
            }
            Box(modifier = Modifier.width(84.dp)) {
                NgFlatActionRail(
                    items = listOf(
                        NgFlatActionRailItem(
                            iconRes = R.drawable.ic_more_horiz,
                            label = stringResource(R.string.more),
                            enabled = moreEnabled,
                            emphasized = menuState.expanded,
                        ),
                    ),
                    onItemClick = { menuState.onAnchorClick() },
                    variant = NgFlatActionRailVariant.INLINE_DIVIDED,
                    trailingOverlay = {
                        NgExpandableActionMenu(
                            expanded = menuState.expanded,
                            onDismissRequest = menuState::onDismissRequest,
                            items = moreItems,
                            onItemClick = { item ->
                                if (item.selectionStyle != NgMenuSelectionStyle.SWITCH) {
                                    menuState.close()
                                }
                                onMoreItemClick(item)
                            },
                            width = moreMenuWidth,
                            rowMinHeight = 36.dp,
                            bottomPointerHeight = 8.dp,
                            bottomPointerWidth = 18.dp,
                            bottomPointerEndOffset = 34.dp,
                            menuContainerColor = colorResource(R.color.ng_surface_card),
                            offset = moreMenuOffset,
                        )
                    },
                )
            }
        }
    }
}
