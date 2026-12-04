package io.legado.app.ui.source.manage

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import io.legado.app.R
import io.legado.app.ui.design.components.compose.NgExpandableActionMenu
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuVariant
import io.legado.app.ui.design.components.compose.NgFileSelectionCheckbox
import io.legado.app.ui.design.components.compose.NgFlatActionRail
import io.legado.app.ui.design.components.compose.NgFlatActionRailItem
import io.legado.app.ui.design.components.compose.NgFlatActionRailVariant
import io.legado.app.ui.design.components.compose.NgFloatingToolbarBackButton
import io.legado.app.ui.design.components.compose.NgGlassDefaults
import io.legado.app.ui.design.components.compose.NgGlassSurface
import io.legado.app.ui.design.components.compose.NgMaterialRole
import io.legado.app.ui.design.components.compose.NgPopupToggleState
import io.legado.app.ui.design.components.compose.NgSearchBar
import io.legado.app.ui.design.components.compose.NgSearchBarVariant
import io.legado.app.ui.design.components.compose.NgSwitchControl
import io.legado.app.ui.design.components.compose.NgSwitchControlVariant
import io.legado.app.ui.design.components.compose.ngDraggedItem
import io.legado.app.ui.design.components.compose.ngReorderAfterLongPress
import io.legado.app.ui.design.components.compose.ngSlideSelect
import io.legado.app.ui.design.components.compose.rememberNgExpandableActionMenuContentWidth
import io.legado.app.ui.design.components.compose.rememberNgLazyReorderState
import io.legado.app.ui.design.components.compose.rememberNgLazySlideSelectState
import io.legado.app.ui.design.theme.NgTheme

private const val SIMPLE_RULE_TOP_ADD = 0x57600001
private const val SIMPLE_RULE_TOP_IMPORT_LOCAL = 0x57600002
private const val SIMPLE_RULE_TOP_IMPORT_ONLINE = 0x57600003
private const val SIMPLE_RULE_TOP_IMPORT_QR = 0x57600004
private const val SIMPLE_RULE_TOP_IMPORT_DEFAULT = 0x57600005
private const val SIMPLE_RULE_TOP_HELP = 0x57600006

private const val SIMPLE_RULE_ROW_TOP = 0x57600101
private const val SIMPLE_RULE_ROW_BOTTOM = 0x57600102
private const val SIMPLE_RULE_ROW_DELETE = 0x57600103

private const val SIMPLE_RULE_BATCH_ENABLE = 0x57600201
private const val SIMPLE_RULE_BATCH_DISABLE = 0x57600202
private const val SIMPLE_RULE_BATCH_EXPORT = 0x57600203
private const val SIMPLE_RULE_BATCH_DELETE = 0x57600204

/**
 * 规则管理页（替换净化 / 字典规则 / TXT 目录规则）共用的悬浮玻璃顶栏。
 */
@Composable
fun RuleManageTopBar(
    query: String,
    searchHint: String,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    mainMenuItems: List<NgExpandableActionMenuItem>,
    onMainMenuItemClick: (NgExpandableActionMenuItem) -> Unit,
    filterMenuItems: List<NgExpandableActionMenuItem> = emptyList(),
    filterActive: Boolean = false,
    onFilterItemClick: ((NgExpandableActionMenuItem) -> Unit)? = null,
) {
    val filterMenuState = remember { NgPopupToggleState() }
    val mainMenuState = remember { NgPopupToggleState() }
    val hasFilter = filterMenuItems.isNotEmpty() && onFilterItemClick != null
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 14.dp, top = 8.dp, end = 14.dp, bottom = 4.dp),
    ) {
        NgGlassSurface(
            modifier = Modifier.fillMaxWidth(),
            role = NgMaterialRole.CONTROL,
            shape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp),
            style = NgGlassDefaults.bookDetailStyle(
                containerColor = colorResource(R.color.ng_bookshelf_manage_header_surface),
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NgFloatingToolbarBackButton(onClick = onBack)
                NgSearchBar(
                    query = query,
                    onQueryChange = onQueryChange,
                    hint = searchHint,
                    modifier = Modifier.weight(1f),
                    variant = NgSearchBarVariant.TOOLBAR,
                    containerColor = Color.Transparent,
                    hideHintOnFocus = true,
                )
                if (hasFilter) {
                    Spacer(Modifier.width(4.dp))
                    Box {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    mainMenuState.close()
                                    filterMenuState.onAnchorClick()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_screen),
                                contentDescription = stringResource(R.string.screen),
                                tint = Color(
                                    if (filterMenuState.expanded || filterActive) {
                                        NgTheme.colors.primary
                                    } else {
                                        NgTheme.colors.onSurface
                                    }
                                ),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        NgExpandableActionMenu(
                            expanded = filterMenuState.expanded,
                            onDismissRequest = filterMenuState::onDismissRequest,
                            items = filterMenuItems,
                            menuContainerColor = colorResource(R.color.ng_surface_card),
                            properties = PopupProperties(focusable = true),
                            onItemClick = { item ->
                                filterMenuState.close()
                                onFilterItemClick(item)
                            },
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                } else {
                    Spacer(Modifier.width(8.dp))
                }
                Box {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (hasFilter) filterMenuState.close()
                                mainMenuState.onAnchorClick()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_grid_menu),
                            contentDescription = stringResource(R.string.menu),
                            tint = colorResource(R.color.ng_search_icon),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    NgExpandableActionMenu(
                        expanded = mainMenuState.expanded,
                        onDismissRequest = mainMenuState::onDismissRequest,
                        items = mainMenuItems,
                        variant = NgExpandableActionMenuVariant.SIDE_SLIDE,
                        sideSlideEndMargin = 14.dp,
                        menuContainerColor = colorResource(R.color.ng_surface_card),
                        properties = PopupProperties(focusable = true, clippingEnabled = false),
                        onItemClick = { item ->
                            mainMenuState.close()
                            onMainMenuItemClick(item)
                        },
                    )
                }
            }
        }
    }
}

/**
 * 规则管理页共用的玻璃内容卡片外壳。
 */
@Composable
fun RuleManagePanelContainer(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 14.dp, top = 4.dp, end = 14.dp, bottom = 8.dp),
    ) {
        NgGlassSurface(
            modifier = Modifier.fillMaxSize(),
            role = NgMaterialRole.CONTENT,
            shape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp),
            style = NgGlassDefaults.bookDetailStyle(
                containerColor = colorResource(R.color.ng_surface_card),
            ),
            liquidCornerRadius = NgTheme.shapes.mediumDp.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                content = content,
            )
        }
    }
}

/**
 * 规则管理页共用的底部批量操作栏（已选计数 + 全选 / 反选 / 更多菜单）。
 */
@Composable
fun RuleManageBottomDock(
    selectedCountText: String,
    selectedCount: Int,
    totalCount: Int,
    menuItems: List<NgExpandableActionMenuItem>,
    onSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,
    onMenuItemClick: (NgExpandableActionMenuItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val menuState = remember { NgPopupToggleState() }
    val menuWidth = rememberNgExpandableActionMenuContentWidth(menuItems)
    val moreSegmentWidth = 220.dp / 3f
    NgGlassSurface(
        modifier = modifier.fillMaxWidth(),
        role = NgMaterialRole.CONTROL,
        shape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp),
        style = NgGlassDefaults.bookDetailStyle(
            containerColor = colorResource(R.color.ng_bookshelf_manage_control_surface),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = selectedCountText,
                modifier = Modifier.weight(1f),
                color = Color(NgTheme.colors.onSurface),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(modifier = Modifier.width(220.dp)) {
                NgFlatActionRail(
                    items = listOf(
                        NgFlatActionRailItem(
                            iconRes = R.drawable.ic_select_all,
                            label = stringResource(R.string.select_all),
                            enabled = totalCount > 0,
                        ),
                        NgFlatActionRailItem(
                            iconRes = R.drawable.ic_refresh_black_24dp,
                            label = stringResource(R.string.revert_selection),
                            enabled = totalCount > 0,
                        ),
                        NgFlatActionRailItem(
                            iconRes = R.drawable.ic_more_horiz,
                            label = stringResource(R.string.more),
                            enabled = selectedCount > 0,
                            emphasized = menuState.expanded,
                        ),
                    ),
                    onItemClick = { index ->
                        when (index) {
                            0 -> onSelectAll()
                            1 -> onInvertSelection()
                            else -> menuState.onAnchorClick()
                        }
                    },
                    variant = NgFlatActionRailVariant.INLINE_DIVIDED,
                    trailingOverlay = {
                        NgExpandableActionMenu(
                            expanded = menuState.expanded,
                            onDismissRequest = menuState::onDismissRequest,
                            items = menuItems,
                            onItemClick = { item ->
                                menuState.close()
                                onMenuItemClick(item)
                            },
                            width = menuWidth,
                            rowMinHeight = 36.dp,
                            bottomPointerHeight = 8.dp,
                            bottomPointerWidth = 18.dp,
                            bottomPointerEndOffset = 12.dp + moreSegmentWidth / 2f,
                            menuContainerColor = colorResource(R.color.ng_surface_card),
                            offset = DpOffset(
                                x = 12.dp + moreSegmentWidth - menuWidth,
                                y = (-8).dp,
                            ),
                        )
                    },
                )
            }
        }
    }
}

@Composable
fun RuleManageIconActionButton(
    @DrawableRes iconRes: Int,
    @StringRes descriptionRes: Int,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = stringResource(descriptionRes),
            tint = Color(NgTheme.colors.onSurface),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun RuleManageRowOverflowButton(
    rowKey: Any,
    items: List<NgExpandableActionMenuItem>,
    onItemClick: (NgExpandableActionMenuItem) -> Unit,
    @StringRes contentDescriptionRes: Int = R.string.menu,
) {
    val menuState = remember(rowKey) { NgPopupToggleState() }
    Box {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { menuState.onAnchorClick() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(contentDescriptionRes),
                tint = Color(
                    if (menuState.expanded) {
                        NgTheme.colors.primary
                    } else {
                        NgTheme.colors.onSurface
                    }
                ),
                modifier = Modifier.size(20.dp),
            )
        }
        NgExpandableActionMenu(
            expanded = menuState.expanded,
            onDismissRequest = menuState::onDismissRequest,
            items = items,
            onItemClick = { item ->
                menuState.close()
                onItemClick(item)
            },
        )
    }
}

/**
 * 字典规则 / TXT 目录规则等平铺型规则管理页的公共 UI 骨架，
 * 实体模型、匹配规则、ViewModel 与 DAO 均由调用方注入保持独立。
 */
@Composable
fun <T : Any, K : Any> SimpleRuleManageScreen(
    rules: List<T>,
    @StringRes searchHintRes: Int,
    @StringRes selectedCountRes: Int,
    keyOf: (T) -> K,
    titleOf: (T) -> String,
    subtitleOf: (T) -> String? = { null },
    enabledOf: (T) -> Boolean,
    matchesQuery: (T, String) -> Boolean,
    rowHeight: Dp = 60.dp,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onImportLocal: () -> Unit,
    onImportOnline: () -> Unit,
    onImportQr: () -> Unit,
    onImportDefault: () -> Unit,
    onHelp: () -> Unit,
    onEdit: (T) -> Unit,
    onToggleEnabled: (T, Boolean) -> Unit,
    onMoveToTop: (T) -> Unit,
    onMoveToBottom: (T) -> Unit,
    onDelete: (T) -> Unit,
    onReorder: (List<T>) -> Unit,
    onEnableSelection: (List<T>) -> Unit,
    onDisableSelection: (List<T>) -> Unit,
    onExportSelection: (List<T>) -> Unit,
    onDeleteSelection: (List<T>) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selectedKeys by remember { mutableStateOf<Set<K>>(emptySet()) }
    val normalizedQuery = query.trim()
    val visibleRules = rules.filter { rule ->
        normalizedQuery.isEmpty() || matchesQuery(rule, normalizedQuery)
    }
    val visibleKeys = visibleRules.mapTo(linkedSetOf(), keyOf)
    LaunchedEffect(visibleKeys) {
        selectedKeys = selectedKeys.intersect(visibleKeys)
    }

    val topMenuItems = remember {
        listOf(
            NgExpandableActionMenuItem(SIMPLE_RULE_TOP_ADD, R.string.add, R.drawable.ic_add),
            NgExpandableActionMenuItem(SIMPLE_RULE_TOP_IMPORT_LOCAL, R.string.import_local, R.drawable.ic_folder_open),
            NgExpandableActionMenuItem(SIMPLE_RULE_TOP_IMPORT_ONLINE, R.string.import_on_line, R.drawable.ic_outline_cloud_24),
            NgExpandableActionMenuItem(SIMPLE_RULE_TOP_IMPORT_QR, R.string.import_by_qr_code, R.drawable.ic_scan),
            NgExpandableActionMenuItem(SIMPLE_RULE_TOP_IMPORT_DEFAULT, R.string.import_default_rule, R.drawable.ic_restore),
            NgExpandableActionMenuItem(SIMPLE_RULE_TOP_HELP, R.string.help, R.drawable.ic_help, dividerBefore = true),
        )
    }
    val rowMenuItems = remember {
        listOf(
            NgExpandableActionMenuItem(SIMPLE_RULE_ROW_TOP, R.string.to_top, R.drawable.ic_arrow_drop_up),
            NgExpandableActionMenuItem(SIMPLE_RULE_ROW_BOTTOM, R.string.to_bottom, R.drawable.ic_arrow_down),
            NgExpandableActionMenuItem(
                SIMPLE_RULE_ROW_DELETE,
                R.string.delete,
                R.drawable.ic_book_info_delete,
                dividerBefore = true,
                danger = true,
            ),
        )
    }
    val batchMenuItems = remember {
        listOf(
            NgExpandableActionMenuItem(SIMPLE_RULE_BATCH_ENABLE, R.string.enable_selection, R.drawable.ic_check_circle_outline),
            NgExpandableActionMenuItem(SIMPLE_RULE_BATCH_DISABLE, R.string.disable_selection, R.drawable.ic_block_outline),
            NgExpandableActionMenuItem(SIMPLE_RULE_BATCH_EXPORT, R.string.export_selection, R.drawable.ic_export),
            NgExpandableActionMenuItem(
                SIMPLE_RULE_BATCH_DELETE,
                R.string.delete,
                R.drawable.ic_book_info_delete,
                dividerBefore = true,
                danger = true,
            ),
        )
    }

    val reorderEnabled = normalizedQuery.isEmpty()
    val ruleVersions = visibleRules.map(System::identityHashCode)
    var orderedRules by remember(ruleVersions) { mutableStateOf(visibleRules) }
    val reorderState = rememberNgLazyReorderState(
        onMove = { from, to ->
            if (reorderEnabled && from in orderedRules.indices && to in orderedRules.indices) {
                orderedRules = orderedRules.toMutableList().apply {
                    add(to, removeAt(from))
                }
            }
        },
        onFinished = { if (reorderEnabled) onReorder(orderedRules) },
    )
    val slideSelectState = rememberNgLazySlideSelectState(
        listState = reorderState.listState,
        isSelected = { index ->
            orderedRules.getOrNull(index)?.let { keyOf(it) in selectedKeys } == true
        },
        onSelectionChange = { index, selected ->
            orderedRules.getOrNull(index)?.let { rule ->
                val key = keyOf(rule)
                selectedKeys = if (selected) selectedKeys + key else selectedKeys - key
            }
        },
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
    ) {
        RuleManageTopBar(
            query = query,
            searchHint = stringResource(searchHintRes),
            onQueryChange = { query = it },
            onBack = onBack,
            mainMenuItems = topMenuItems,
            onMainMenuItemClick = { item ->
                when (item.itemId) {
                    SIMPLE_RULE_TOP_ADD -> onAdd()
                    SIMPLE_RULE_TOP_IMPORT_LOCAL -> onImportLocal()
                    SIMPLE_RULE_TOP_IMPORT_ONLINE -> onImportOnline()
                    SIMPLE_RULE_TOP_IMPORT_QR -> onImportQr()
                    SIMPLE_RULE_TOP_IMPORT_DEFAULT -> onImportDefault()
                    SIMPLE_RULE_TOP_HELP -> onHelp()
                }
            },
        )
        RuleManagePanelContainer(modifier = Modifier.weight(1f)) {
            if (orderedRules.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.empty),
                        modifier = Modifier.padding(24.dp),
                        color = Color(NgTheme.colors.onSurfaceVariant),
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .ngSlideSelect(
                            state = slideSelectState,
                            enabled = !reorderState.isDragging,
                            slideAreaStart = 0.dp,
                            slideAreaEnd = 48.dp,
                        ),
                    state = reorderState.listState,
                ) {
                    itemsIndexed(orderedRules, key = { _, rule -> keyOf(rule) }) { index, rule ->
                        val key = keyOf(rule)
                        val selected = key in selectedKeys
                        val subtitle = subtitleOf(rule)?.takeIf(String::isNotBlank)
                        Column(
                            modifier = Modifier
                                .ngDraggedItem(reorderState, key)
                                .fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(rowHeight)
                                    .background(
                                        if (selected) {
                                            Color(NgTheme.colors.selectedContainer).copy(alpha = 0.22f)
                                        } else {
                                            Color.Transparent
                                        }
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                NgFileSelectionCheckbox(
                                    checked = selected,
                                    onCheckedChange = { checked ->
                                        selectedKeys = if (checked) selectedKeys + key else selectedKeys - key
                                    },
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .then(
                                            if (reorderEnabled) {
                                                Modifier.ngReorderAfterLongPress(
                                                    state = reorderState,
                                                    key = key,
                                                    enabled = true,
                                                    contentDescription = stringResource(R.string.sort),
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable {
                                            selectedKeys = if (selected) selectedKeys - key else selectedKeys + key
                                        }
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Column {
                                        Text(
                                            text = titleOf(rule),
                                            color = Color(NgTheme.colors.onSurface),
                                            fontSize = 14.sp,
                                            lineHeight = 19.sp,
                                            fontWeight = FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (subtitle != null) {
                                            Text(
                                                text = subtitle,
                                                modifier = Modifier.padding(top = 2.dp),
                                                color = Color(NgTheme.colors.onSurfaceVariant),
                                                fontSize = 12.sp,
                                                lineHeight = 16.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                NgSwitchControl(
                                    checked = enabledOf(rule),
                                    onCheckedChange = { onToggleEnabled(rule, it) },
                                    modifier = Modifier.padding(horizontal = 2.dp),
                                    variant = NgSwitchControlVariant.COMPACT,
                                )
                                RuleManageIconActionButton(
                                    iconRes = R.drawable.ic_settings,
                                    descriptionRes = R.string.edit,
                                    onClick = { onEdit(rule) },
                                )
                                RuleManageRowOverflowButton(
                                    rowKey = key,
                                    items = rowMenuItems,
                                    onItemClick = { item ->
                                        when (item.itemId) {
                                            SIMPLE_RULE_ROW_TOP -> onMoveToTop(rule)
                                            SIMPLE_RULE_ROW_BOTTOM -> onMoveToBottom(rule)
                                            SIMPLE_RULE_ROW_DELETE -> {
                                                selectedKeys = selectedKeys - key
                                                onDelete(rule)
                                            }
                                        }
                                    },
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            if (index < orderedRules.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 60.dp, end = 12.dp),
                                    thickness = 0.6.dp,
                                    color = Color(NgTheme.colors.outlineVariant).copy(alpha = 0.24f),
                                )
                            }
                        }
                    }
                }
            }
        }
        val selectedRules = visibleRules.filter { keyOf(it) in selectedKeys }
        RuleManageBottomDock(
            selectedCountText = stringResource(selectedCountRes, selectedRules.size),
            selectedCount = selectedRules.size,
            totalCount = visibleRules.size,
            menuItems = batchMenuItems,
            onSelectAll = { selectedKeys = visibleKeys },
            onInvertSelection = { selectedKeys = visibleKeys - selectedKeys },
            onMenuItemClick = { item ->
                when (item.itemId) {
                    SIMPLE_RULE_BATCH_ENABLE -> onEnableSelection(selectedRules)
                    SIMPLE_RULE_BATCH_DISABLE -> onDisableSelection(selectedRules)
                    SIMPLE_RULE_BATCH_EXPORT -> onExportSelection(selectedRules)
                    SIMPLE_RULE_BATCH_DELETE -> onDeleteSelection(selectedRules)
                }
            },
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
        )
    }
}
