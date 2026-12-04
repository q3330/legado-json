package io.legado.app.ui.book.explore

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.legado.app.R
import io.legado.app.ui.design.components.compose.NgGlassDefaults
import io.legado.app.ui.design.components.compose.NgGlassSurface
import io.legado.app.ui.design.components.compose.NgMaterialRole
import io.legado.app.ui.design.components.compose.NgSearchBar
import io.legado.app.ui.design.components.compose.NgSearchBarVariant
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.ui.main.explore.sourceTileColor
import io.legado.app.ui.main.explore.sourceTileContentColor
import io.legado.app.utils.firstDisplayGrapheme

/**
 * 书架 / 发现 / 订阅 / 浏览历史共用的内容卡片 + 顶部下拉覆盖面板外壳：
 * 统一外边距、圆角材质、顶部 44.5dp 工具栏防抖占位、点击空白收起遮罩与展开动画。
 */
@Composable
internal fun NgContentCardWithOverlayPanel(
    panelExpanded: Boolean,
    onDismissPanel: () -> Unit,
    cardBottomPadding: Dp,
    modifier: Modifier = Modifier,
    useNavigationBarsPadding: Boolean = false,
    overlayTopPadding: Dp = 4.dp,
    overlayShape: Shape? = null,
    onOverlayLeftPositioned: ((Float) -> Unit)? = null,
    toolbar: @Composable () -> Unit,
    overlayContent: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val visibility = remember { MutableTransitionState(false) }
    visibility.targetState = panelExpanded
    val panelVisible = visibility.currentState || visibility.targetState
    val cardShape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp)
    val animatedBottomPadding by animateDpAsState(
        targetValue = cardBottomPadding,
        animationSpec = tween(durationMillis = 200),
        label = "content_card_bottom_padding",
    )

    Box(modifier = modifier) {
        NgGlassSurface(
            modifier = Modifier
                .fillMaxSize()
                .then(if (useNavigationBarsPadding) Modifier.navigationBarsPadding() else Modifier)
                .padding(start = 14.dp, top = 4.dp, end = 14.dp, bottom = animatedBottomPadding),
            role = NgMaterialRole.CONTENT,
            liquidCornerRadius = NgTheme.shapes.mediumDp.dp,
            shape = cardShape,
            style = NgGlassDefaults.bookDetailStyle(
                containerColor = colorResource(R.color.ng_surface_card),
            ),
        ) {
            if (panelVisible) {
                Spacer(Modifier.fillMaxWidth().height(44.5.dp))
            } else {
                toolbar()
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    thickness = 0.5.dp,
                    color = colorResource(R.color.secondaryText).copy(alpha = 0.12f),
                )
            }
            content()
        }

        if (panelVisible) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        detectTapGestures { onDismissPanel() }
                    },
            )
        }

        AnimatedVisibility(visibleState = visibility) {
            NgGlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (useNavigationBarsPadding) Modifier.navigationBarsPadding() else Modifier)
                    .padding(start = 14.dp, top = overlayTopPadding, end = 14.dp, bottom = cardBottomPadding)
                    .then(
                        if (onOverlayLeftPositioned != null) {
                            Modifier.onGloballyPositioned { onOverlayLeftPositioned(it.boundsInRoot().left) }
                        } else {
                            Modifier
                        }
                    )
                    .pointerInput(Unit) { detectTapGestures { } },
                role = NgMaterialRole.CONTROL,
                liquidCornerRadius = NgTheme.shapes.mediumDp.dp,
                shape = overlayShape ?: cardShape,
                contentPadding = PaddingValues(top = 4.dp),
                style = NgGlassDefaults.bookDetailStyle(
                    containerColor = colorResource(R.color.ng_surface_card),
                ),
                content = overlayContent,
            )
        }
    }
}

internal data class NgCategoryPickerItem(
    val id: String,
    val label: String,
    val glyphLabel: String = label,
    val colorKey: String,
    val selected: Boolean,
)

/**
 * 书架分组 / 订阅分类 / 浏览历史分类共用的下拉选择面板：
 * 支持列表、1~2 列横排卡片、3~4 列竖排卡片及右上角视图切换弹窗。
 */
@Composable
internal fun NgCategoryPickerPanel(
    title: String,
    items: List<NgCategoryPickerItem>,
    layoutMode: ExploreShowLayoutMode,
    onLayoutModeChange: (ExploreShowLayoutMode) -> Unit,
    onSelectItem: (Int) -> Unit,
    emptyText: String? = null,
    headerExtraActions: (@Composable RowScope.() -> Unit)? = null,
) {
    val scrollState = rememberScrollState()
    val columns = layoutMode.columns
    val isList = layoutMode == ExploreShowLayoutMode.LIST
    val primary = Color(NgTheme.colors.primary)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 6.dp, end = 8.dp, bottom = 10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
                color = colorResource(R.color.secondaryText),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            headerExtraActions?.invoke(this)
            ExploreLayoutModePopupButton(
                layoutMode = layoutMode,
                onLayoutModeChange = onLayoutModeChange,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(scrollState)
                .padding(end = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (items.isEmpty() && !emptyText.isNullOrBlank()) {
                ExploreStatusRow(text = emptyText)
            } else if (isList || columns == 1) {
                items.forEachIndexed { index, item ->
                    val tileColorInt = remember(item.colorKey) {
                        sourceTileColor(item.colorKey)
                    }
                    val tileColor = Color(tileColorInt)
                    val tileContentColor = remember(tileColorInt) {
                        sourceTileContentColor(tileColorInt)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (item.selected) primary.copy(alpha = 0.10f) else Color.Transparent)
                            .clickable { onSelectItem(index) }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ExploreCategoryGlyph(
                            label = item.glyphLabel,
                            background = tileColor,
                            foreground = tileContentColor,
                            size = 32.dp,
                        )
                        Text(
                            text = item.label,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 10.dp, end = 4.dp),
                            color = if (item.selected) primary else colorResource(R.color.primaryText),
                            fontSize = 14.sp,
                            lineHeight = 17.sp,
                            fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                items.indices.chunked(columns).forEach { rowIndices ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        rowIndices.forEach { index ->
                            val item = items[index]
                            val tileColorInt = remember(item.colorKey) {
                                sourceTileColor(item.colorKey)
                            }
                            val tileColor = Color(tileColorInt)
                            val tileContentColor = remember(tileColorInt) {
                                sourceTileContentColor(tileColorInt)
                            }
                            if (columns <= 2) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (item.selected) primary.copy(alpha = 0.10f) else Color.Transparent)
                                        .clickable { onSelectItem(index) }
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ExploreCategoryGlyph(
                                        label = item.glyphLabel,
                                        background = tileColor,
                                        foreground = tileContentColor,
                                        size = 30.dp,
                                    )
                                    Text(
                                        text = item.label,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = 8.dp, end = 2.dp),
                                        color = if (item.selected) primary else colorResource(R.color.primaryText),
                                        fontSize = 13.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(68.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (item.selected) primary.copy(alpha = 0.10f) else Color.Transparent)
                                        .clickable { onSelectItem(index) }
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    ExploreCategoryGlyph(
                                        label = item.glyphLabel,
                                        background = tileColor,
                                        foreground = tileContentColor,
                                        size = if (columns == 3) 34.dp else 32.dp,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = item.label,
                                        color = if (item.selected) primary else colorResource(R.color.primaryText),
                                        fontSize = if (columns == 3) 12.sp else 11.sp,
                                        fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        lineHeight = 13.sp,
                                    )
                                }
                            }
                        }
                        if (rowIndices.size < columns) {
                            Spacer(Modifier.weight((columns - rowIndices.size).toFloat()))
                        }
                    }
                }
            }
        }
    }
}

/**
 * 发现页「切换书源」与订阅页「切换订阅源」共用的源选择弹窗：
 * 支持实时搜索过滤、自动滚动到当前选中源、列表/多列网格视图切换、可达性状态点与项菜单。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun <T> NgSourcePickerDialog(
    titlePrefix: String,
    searchHint: String,
    fallbackGlyph: String,
    items: List<T>,
    selectedKey: String?,
    layoutMode: ExploreShowLayoutMode,
    onLayoutModeChange: (ExploreShowLayoutMode) -> Unit,
    keyOf: (T) -> String,
    nameOf: (T) -> String,
    groupOf: (T) -> String?,
    reachabilityOf: (T) -> Boolean?,
    onDismiss: () -> Unit,
    onSelect: (T) -> Unit,
    itemMenu: @Composable (item: T, expanded: Boolean, onDismiss: () -> Unit) -> Unit,
) {
    var filterQuery by remember { mutableStateOf("") }
    val filteredItems = remember(items, filterQuery) {
        val q = filterQuery.trim()
        if (q.isEmpty()) {
            items
        } else {
            items.filter { item ->
                nameOf(item).contains(q, ignoreCase = true) ||
                    groupOf(item)?.contains(q, ignoreCase = true) == true
            }
        }
    }
    val isListLayout = layoutMode == ExploreShowLayoutMode.LIST || layoutMode.columns <= 1
    val columns = layoutMode.columns.coerceAtLeast(1)
    val chunkedItems = remember(filteredItems, columns, isListLayout) {
        if (isListLayout) emptyList() else filteredItems.chunked(columns)
    }
    val listState = rememberLazyListState()
    LaunchedEffect(selectedKey, filteredItems.size, layoutMode) {
        val idx = filteredItems.indexOfFirst { keyOf(it) == selectedKey }
        if (idx >= 0) {
            val targetRow = if (isListLayout) (idx - 2).coerceAtLeast(0) else (idx / columns - 1).coerceAtLeast(0)
            runCatching { listState.scrollToItem(targetRow) }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        NgGlassSurface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.76f),
            role = NgMaterialRole.CONTENT,
            liquidCornerRadius = NgTheme.shapes.mediumDp.dp,
            shape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp),
            style = NgGlassDefaults.bookDetailStyle(
                containerColor = colorResource(R.color.ng_surface_card)
            ),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "$titlePrefix (${filteredItems.size})",
                        modifier = Modifier.weight(1f),
                        color = colorResource(R.color.primaryText),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ExploreLayoutModePopupButton(
                        layoutMode = layoutMode,
                        onLayoutModeChange = onLayoutModeChange,
                    )
                }
                NgSearchBar(
                    query = filterQuery,
                    onQueryChange = { filterQuery = it },
                    hint = searchHint,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    variant = NgSearchBarVariant.TOOLBAR,
                    hideHintOnFocus = true,
                )
                Spacer(Modifier.height(4.dp))
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    thickness = 0.5.dp,
                    color = colorResource(R.color.secondaryText).copy(alpha = 0.12f),
                )
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = if (isListLayout) {
                        PaddingValues(vertical = 6.dp)
                    } else {
                        PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    },
                    verticalArrangement = if (isListLayout) Arrangement.Top else Arrangement.spacedBy(6.dp),
                ) {
                    if (isListLayout) {
                        items(filteredItems, key = keyOf) { item ->
                            val itemKey = keyOf(item)
                            val itemName = nameOf(item)
                            val itemGroup = groupOf(item)?.takeIf(String::isNotBlank)
                            val selected = itemKey == selectedKey
                            val reachable = reachabilityOf(item)
                            val tileColorInt = remember(itemKey) { sourceTileColor(itemKey) }
                            val tileContentColor = remember(tileColorInt) { sourceTileContentColor(tileColorInt) }
                            val glyphLabel = remember(itemName, fallbackGlyph) {
                                itemName.trim().firstDisplayGrapheme().uppercase().ifEmpty { fallbackGlyph }
                            }
                            var menuExpanded by remember(itemKey) { mutableStateOf(false) }

                            Box {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = { onSelect(item) },
                                            onLongClick = { menuExpanded = true },
                                        )
                                        .background(
                                            if (selected) {
                                                Color(NgTheme.colors.primary).copy(alpha = 0.10f)
                                            } else {
                                                Color.Transparent
                                            }
                                        )
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ExploreCategoryGlyph(
                                        label = glyphLabel,
                                        background = Color(tileColorInt),
                                        foreground = tileContentColor,
                                        size = 34.dp,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = itemName,
                                            color = if (selected) {
                                                Color(NgTheme.colors.primary)
                                            } else {
                                                colorResource(R.color.primaryText)
                                            },
                                            fontSize = 14.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (itemGroup != null) {
                                            Text(
                                                text = itemGroup,
                                                color = colorResource(R.color.secondaryText),
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (reachable != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(if (reachable) Color(0xFF22C55E) else Color(0xFFEF4444))
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Box {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { menuExpanded = true },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_more),
                                                contentDescription = stringResource(R.string.more),
                                                modifier = Modifier.size(16.dp),
                                                tint = colorResource(R.color.secondaryText),
                                            )
                                        }
                                        itemMenu(item, menuExpanded) { menuExpanded = false }
                                    }
                                }
                            }
                        }
                    } else {
                        items(
                            items = chunkedItems,
                            key = { row -> keyOf(row.first()) },
                        ) { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                rowItems.forEach { item ->
                                    val itemKey = keyOf(item)
                                    val itemName = nameOf(item)
                                    val itemGroup = groupOf(item)?.takeIf(String::isNotBlank)
                                    val selected = itemKey == selectedKey
                                    val reachable = reachabilityOf(item)
                                    val tileColorInt = remember(itemKey) { sourceTileColor(itemKey) }
                                    val tileContentColor = remember(tileColorInt) { sourceTileContentColor(tileColorInt) }
                                    val glyphLabel = remember(itemName, fallbackGlyph) {
                                        itemName.trim().firstDisplayGrapheme().uppercase().ifEmpty { fallbackGlyph }
                                    }
                                    var menuExpanded by remember(itemKey) { mutableStateOf(false) }

                                    Box(modifier = Modifier.weight(1f)) {
                                        if (columns <= 2) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(54.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        if (selected) {
                                                            Color(NgTheme.colors.primary).copy(alpha = 0.10f)
                                                        } else {
                                                            Color.Transparent
                                                        }
                                                    )
                                                    .combinedClickable(
                                                        onClick = { onSelect(item) },
                                                        onLongClick = { menuExpanded = true },
                                                    )
                                                    .padding(horizontal = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Box {
                                                    ExploreCategoryGlyph(
                                                        label = glyphLabel,
                                                        background = Color(tileColorInt),
                                                        foreground = tileContentColor,
                                                        size = 30.dp,
                                                    )
                                                    if (reachable != null) {
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.TopEnd)
                                                                .size(7.dp)
                                                                .clip(CircleShape)
                                                                .background(
                                                                    if (reachable) Color(0xFF22C55E) else Color(0xFFEF4444)
                                                                )
                                                        )
                                                    }
                                                }
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(start = 8.dp, end = 2.dp),
                                                ) {
                                                    Text(
                                                        text = itemName,
                                                        color = if (selected) {
                                                            Color(NgTheme.colors.primary)
                                                        } else {
                                                            colorResource(R.color.primaryText)
                                                        },
                                                        fontSize = 13.sp,
                                                        lineHeight = 16.sp,
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    if (itemGroup != null) {
                                                        Text(
                                                            text = itemGroup,
                                                            color = colorResource(R.color.secondaryText),
                                                            fontSize = 10.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(72.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        if (selected) {
                                                            Color(NgTheme.colors.primary).copy(alpha = 0.10f)
                                                        } else {
                                                            Color.Transparent
                                                        }
                                                    )
                                                    .combinedClickable(
                                                        onClick = { onSelect(item) },
                                                        onLongClick = { menuExpanded = true },
                                                    )
                                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                            ) {
                                                Box {
                                                    ExploreCategoryGlyph(
                                                        label = glyphLabel,
                                                        background = Color(tileColorInt),
                                                        foreground = tileContentColor,
                                                        size = if (columns == 3) 34.dp else 32.dp,
                                                    )
                                                    if (reachable != null) {
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.TopEnd)
                                                                .size(7.dp)
                                                                .clip(CircleShape)
                                                                .background(
                                                                    if (reachable) Color(0xFF22C55E) else Color(0xFFEF4444)
                                                                )
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.height(3.dp))
                                                Text(
                                                    text = itemName,
                                                    color = if (selected) {
                                                        Color(NgTheme.colors.primary)
                                                    } else {
                                                        colorResource(R.color.primaryText)
                                                    },
                                                    fontSize = if (columns == 3) 12.sp else 11.sp,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = TextAlign.Center,
                                                    lineHeight = 13.sp,
                                                )
                                            }
                                        }
                                        itemMenu(item, menuExpanded) { menuExpanded = false }
                                    }
                                }
                                if (rowItems.size < columns) {
                                    Spacer(Modifier.weight((columns - rowItems.size).toFloat()))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
