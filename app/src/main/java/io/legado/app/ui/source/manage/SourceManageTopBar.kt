package io.legado.app.ui.source.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import io.legado.app.R
import io.legado.app.ui.design.components.compose.NgExpandableActionMenu
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuVariant
import io.legado.app.ui.design.components.compose.NgGlassDefaults
import io.legado.app.ui.design.components.compose.NgGlassSurface
import io.legado.app.ui.design.components.compose.NgMaterialRole
import io.legado.app.ui.design.components.compose.NgPopupToggleState
import io.legado.app.ui.design.components.compose.NgSearchBar
import io.legado.app.ui.design.components.compose.NgSearchBarActionButton
import io.legado.app.ui.design.components.compose.NgSearchBarVariant
import io.legado.app.ui.design.theme.NgTheme

/**
 * 书源管理与订阅源管理共用的顶部工具栏：
 * 返回按钮 + 搜索框 + 筛选菜单按钮 + 列表/分组视图切换按钮 + 主菜单按钮。
 */
@Composable
fun SourceManageTopBar(
    query: String,
    searchHint: String,
    filterActive: Boolean,
    filterItems: List<NgExpandableActionMenuItem>,
    filterDefaultExpandedItemIds: Set<Int>,
    isGroupView: Boolean,
    mainMenuActive: Boolean,
    mainMenuItems: List<NgExpandableActionMenuItem>,
    mainMenuDefaultExpandedItemIds: Set<Int>,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onFilterItemClick: (NgExpandableActionMenuItem) -> Unit,
    onToggleViewMode: () -> Unit = {},
    onMainMenuItemClick: (NgExpandableActionMenuItem) -> Unit,
    showViewModeToggle: Boolean = true,
) {
    val filterMenuState = remember { NgPopupToggleState() }
    val mainMenuState = remember { NgPopupToggleState() }
    val activeActionColor = Color(NgTheme.colors.primary)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .padding(start = 10.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NgSearchBarActionButton(
            onClick = onBack,
            contentDescription = stringResource(R.string.back),
            icon = painterResource(R.drawable.ic_arrow_back),
        )
        Spacer(Modifier.width(6.dp))
        NgSearchBar(
            query = query,
            onQueryChange = onQueryChange,
            hint = searchHint,
            modifier = Modifier.weight(1f),
            variant = NgSearchBarVariant.TOOLBAR,
            hideHintOnFocus = true,
        )
        Spacer(Modifier.width(6.dp))
        SourceManageTopBarPopupButton(
            iconRes = R.drawable.ic_screen,
            iconSize = 15.dp,
            contentDescription = stringResource(R.string.screen),
            tint = if (filterActive || filterMenuState.expanded) activeActionColor else null,
            state = filterMenuState,
            items = filterItems,
            defaultExpandedItemIds = filterDefaultExpandedItemIds,
            onItemClick = onFilterItemClick,
        )
        if (showViewModeToggle) {
            Spacer(Modifier.width(6.dp))
            NgSearchBarActionButton(
                onClick = onToggleViewMode,
                contentDescription = stringResource(
                    if (isGroupView) {
                        R.string.book_source_view_list_title
                    } else {
                        R.string.book_source_view_group_title
                    }
                ),
                icon = painterResource(
                    if (isGroupView) R.drawable.ic_groups else R.drawable.ic_chapter_list
                ),
            )
        }
        Spacer(Modifier.width(6.dp))
        SourceManageTopBarPopupButton(
            iconRes = R.drawable.ic_bookshelf_dock_more,
            contentDescription = stringResource(R.string.menu),
            tint = if (mainMenuActive || mainMenuState.expanded) activeActionColor else null,
            state = mainMenuState,
            items = mainMenuItems,
            defaultExpandedItemIds = mainMenuDefaultExpandedItemIds,
            onItemClick = onMainMenuItemClick,
        )
    }
}

@Composable
internal fun SourceManageTopBarPopupButton(
    iconRes: Int,
    iconSize: Dp = 20.dp,
    contentDescription: String,
    tint: Color?,
    state: NgPopupToggleState,
    items: List<NgExpandableActionMenuItem>,
    defaultExpandedItemIds: Set<Int> = emptySet(),
    onItemClick: (NgExpandableActionMenuItem) -> Unit,
) {
    Box {
        NgSearchBarActionButton(
            onClick = state::onAnchorClick,
            contentDescription = contentDescription,
            icon = painterResource(iconRes),
            iconSize = iconSize,
            tint = tint,
        )
        NgExpandableActionMenu(
            expanded = state.expanded,
            onDismissRequest = state::onDismissRequest,
            items = items,
            defaultExpandedItemIds = defaultExpandedItemIds,
            variant = NgExpandableActionMenuVariant.SIDE_SLIDE,
            sideSlideEndMargin = 10.dp,
            sideSlideAnchorGap = 8.dp,
            menuContainerColor = colorResource(R.color.ng_surface_card),
            properties = PopupProperties(focusable = true, clippingEnabled = false),
            onItemClick = { item ->
                state.close()
                onItemClick(item)
            },
        )
    }
}

/**
 * 书源管理与订阅源管理共用的后台校验任务进度/结果入口横幅。
 */
@Composable
fun SourceCheckTaskEntryBanner(
    text: String,
    running: Boolean,
    progressFraction: Float,
    onOpen: () -> Unit,
    iconRes: Int = R.drawable.ic_check_source,
    endPadding: Dp = 4.dp,
    trailingContent: @Composable RowScope.() -> Unit,
) {
    NgGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, top = 6.dp, end = 14.dp, bottom = 2.dp),
        role = NgMaterialRole.CONTROL,
        shape = RoundedCornerShape(12.dp),
        style = NgGlassDefaults.bookDetailStyle(
            containerColor = colorResource(R.color.ng_surface_card),
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpen),
        ) {
            if (running) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                        .background(Color(NgTheme.colors.primary).copy(alpha = 0.16f)),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 14.dp, end = endPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = Color(NgTheme.colors.primary),
                    modifier = Modifier.size(19.dp),
                )
                Text(
                    text = text,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp),
                    color = Color(NgTheme.colors.onSurface),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                trailingContent()
            }
        }
    }
}

@Composable
fun SourceCheckTaskDismissButton(onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_baseline_close),
            contentDescription = stringResource(R.string.close),
            tint = Color(NgTheme.colors.onSurfaceVariant),
            modifier = Modifier.size(17.dp),
        )
    }
}
