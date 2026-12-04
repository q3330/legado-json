package io.legado.app.ui.source.manage

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.constant.AppPattern
import io.legado.app.ui.design.components.compose.NgExpandableActionMenu
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuVariant
import io.legado.app.ui.design.components.compose.NgFileSelectionCheckbox
import io.legado.app.ui.design.components.compose.NgFileSelectionCheckboxVariant
import io.legado.app.ui.design.components.compose.NgFileSelectionTriStateCheckbox
import io.legado.app.ui.design.components.compose.NgGlassDefaults
import io.legado.app.ui.design.components.compose.NgGlassSurface
import io.legado.app.ui.design.components.compose.NgMaterialRole
import io.legado.app.ui.design.components.compose.NgPopupToggleState
import io.legado.app.ui.design.components.compose.NgVisualSurface
import io.legado.app.ui.design.components.compose.ngSlideSelect
import io.legado.app.ui.design.components.compose.rememberNgLazySlideSelectState
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.utils.splitNotBlank
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.math.roundToInt

/** 源管理公共去重树节点 UI 模型，与书源/订阅源各自的去重算法解耦。 */
data class SourceDedupeUiNode<T>(
    val groupKey: String,
    val primary: T,
    val allSources: List<T>,
) {
    val hasDuplicates: Boolean get() = allSources.size > 1
}

/** 源管理分组折叠卡片 UI 模型。 */
data class SourceSectionUi<T>(
    val key: String,
    val title: String,
    val sources: List<T>,
)

private data class SourceSectionKey(val key: String, val title: String)

/** 源条目连通性指示灯状态。 */
enum class SourceReachabilityState {
    REACHABLE,
    UNREACHABLE,
    UNKNOWN,
}

/** 由列表/去重树/分组视图计算并传给具体源条目行的布局与去重交互状态。 */
data class SourceManageRowSlotState(
    val selected: Boolean,
    val showDivider: Boolean,
    val manualSort: Boolean,
    val modifier: Modifier = Modifier,
    val bodyDragModifier: Modifier? = null,
    val showDedupeToggle: Boolean = false,
    val hasDedupeChildren: Boolean = false,
    val dedupeExpanded: Boolean = false,
    val dedupeDuplicateCount: Int = 0,
    val isDedupeChild: Boolean = false,
    val isDedupeChildPrimary: Boolean = false,
    val selectionState: ToggleableState? = null,
    val onTriStateSelectionToggle: (() -> Unit)? = null,
    val onToggleDedupe: (() -> Unit)? = null,
    val onPromoteDedupePrimary: (() -> Unit)? = null,
)

private sealed interface SourceTreeRowItem<T> {
    val key: String

    data class Primary<T>(
        val node: SourceDedupeUiNode<T>,
        val expanded: Boolean,
        val primaryKey: String,
    ) : SourceTreeRowItem<T> {
        override val key: String = "p:${node.groupKey}:$primaryKey"
    }

    data class Duplicate<T>(
        val parentGroupKey: String,
        val source: T,
        val sourceKey: String,
        val isPrimary: Boolean,
    ) : SourceTreeRowItem<T> {
        override val key: String = "d:$parentGroupKey:$sourceKey"
    }
}

fun <T> sourceSelectionStateOf(
    sources: List<T>,
    selectedKeys: Set<String>,
    keySelector: (T) -> String,
): ToggleableState {
    if (sources.isEmpty()) return ToggleableState.Off
    var selectedCount = 0
    for (source in sources) {
        if (keySelector(source) in selectedKeys) selectedCount++
    }
    return when {
        selectedCount == 0 -> ToggleableState.Off
        selectedCount == sources.size -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }
}

fun <T> buildSourceSections(
    sources: List<T>,
    noGroupTitle: String,
    groupSelector: (T) -> String?,
    keySelector: (T) -> String,
): List<SourceSectionUi<T>> = sources
    .flatMap { source ->
        val sourceGroups = groupSelector(source)
            ?.splitNotBlank(AppPattern.splitGroupRegex)
            .orEmpty()
        if (sourceGroups.isEmpty()) {
            listOf(SourceSectionKey("group:", noGroupTitle) to source)
        } else {
            sourceGroups.map { group ->
                SourceSectionKey("group:$group", group) to source
            }
        }
    }
    .groupBy(
        keySelector = { it.first },
        valueTransform = { it.second },
    )
    .map { (section, groupedSources) ->
        SourceSectionUi(
            key = section.key,
            title = section.title,
            sources = groupedSources.distinctBy(keySelector),
        )
    }
    .sortedWith(compareBy<SourceSectionUi<T>> { it.key != "group:" }.thenBy { it.title })

fun <T> visibleSelectableSources(
    sources: List<T>,
    dedupeEnabled: Boolean,
    dedupeTree: List<SourceDedupeUiNode<T>>,
    expandedDedupeKeys: Set<String>,
    keySelector: (T) -> String,
): List<T> = if (!dedupeEnabled) {
    sources.distinctBy(keySelector)
} else {
    buildList(sources.size) {
        dedupeTree.forEach { node ->
            if (node.hasDuplicates && node.groupKey in expandedDedupeKeys) {
                addAll(node.allSources)
            } else {
                add(node.primary)
            }
        }
    }
}

private fun <T> flattenSourceDedupeNodes(
    nodes: List<SourceDedupeUiNode<T>>,
    expandedDedupeKeys: Set<String>,
    keySelector: (T) -> String,
): List<SourceTreeRowItem<T>> = buildList(nodes.size) {
    nodes.forEach { node ->
        val expanded = node.hasDuplicates && node.groupKey in expandedDedupeKeys
        val primaryKey = keySelector(node.primary)
        add(SourceTreeRowItem.Primary(node = node, expanded = expanded, primaryKey = primaryKey))
        if (expanded) {
            node.allSources.forEach { child ->
                val childKey = keySelector(child)
                add(
                    SourceTreeRowItem.Duplicate(
                        parentGroupKey = node.groupKey,
                        source = child,
                        sourceKey = childKey,
                        isPrimary = childKey == primaryKey,
                    )
                )
            }
        }
    }
}

/**
 * 书源管理与订阅源管理共用的内容主容器：
 * 统一处理空态玻璃卡片、分组视图容器与列表玻璃卡片外壳。
 */
@Composable
fun SourceManagePanelContainer(
    isEmpty: Boolean,
    isGroupView: Boolean,
    modifier: Modifier = Modifier,
    groupContent: @Composable () -> Unit,
    listContent: @Composable () -> Unit,
) {
    val panelShape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp)
    val panelStyle = NgGlassDefaults.bookDetailStyle(
        containerColor = colorResource(R.color.ng_surface_card)
    )
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 14.dp, top = 4.dp, end = 14.dp, bottom = 8.dp),
    ) {
        when {
            isEmpty -> NgGlassSurface(
                modifier = Modifier.fillMaxSize(),
                role = NgMaterialRole.CONTENT,
                shape = panelShape,
                style = panelStyle,
                liquidCornerRadius = NgTheme.shapes.mediumDp.dp,
            ) {
                SourceManageEmptyState()
            }

            isGroupView -> groupContent()

            else -> NgGlassSurface(
                modifier = Modifier.fillMaxSize(),
                role = NgMaterialRole.CONTENT,
                shape = panelShape,
                style = panelStyle,
                liquidCornerRadius = NgTheme.shapes.mediumDp.dp,
            ) {
                listContent()
            }
        }
    }
}

@Composable
fun SourceManageEmptyState() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.empty),
            color = Color(NgTheme.colors.onSurfaceVariant),
            fontSize = 14.sp,
        )
    }
}

/**
 * 支持长按拖拽排序与左侧滑动多选的平铺源列表骨架。
 */
@Composable
fun <T> SourceFlatReorderableList(
    sources: List<T>,
    selectedKeys: Set<String>,
    canReorder: Boolean,
    keySelector: (T) -> String,
    onSelectionChange: (T, Boolean) -> Unit,
    onReorder: (List<T>) -> Unit,
    listVersionKey: Any = sources,
    slideAreaEnd: Dp = 32.dp,
    rowContent: @Composable (T, SourceManageRowSlotState) -> Unit,
) {
    var orderedSources by remember(listVersionKey) { mutableStateOf(sources) }
    val listState = rememberLazyListState()
    var isReordering by remember { mutableStateOf(false) }
    // Drag handles retain callbacks; source refreshes can replace the local list state.
    val currentOnDragStopped by rememberUpdatedState {
        isReordering = false
        onReorder(orderedSources)
    }
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        if (canReorder && from.index in orderedSources.indices &&
            to.index in orderedSources.indices
        ) {
            orderedSources = orderedSources.toMutableList().apply {
                add(to.index, removeAt(from.index))
            }
        }
    }
    val slideSelectState = rememberNgLazySlideSelectState(
        listState = listState,
        isSelected = { index ->
            orderedSources.getOrNull(index)?.let { keySelector(it) in selectedKeys } == true
        },
        onSelectionChange = { index, selected ->
            orderedSources.getOrNull(index)?.let { onSelectionChange(it, selected) }
        },
    )
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .ngSlideSelect(
                state = slideSelectState,
                enabled = orderedSources.isNotEmpty() && !isReordering,
                slideAreaStart = 0.dp,
                slideAreaEnd = slideAreaEnd,
            ),
        state = listState,
    ) {
        itemsIndexed(
            items = orderedSources,
            key = { _, source -> keySelector(source) },
        ) { index, source ->
            val key = keySelector(source)
            ReorderableItem(
                state = reorderState,
                key = key,
            ) { _ ->
                val sortDescription = stringResource(R.string.sort)
                rowContent(
                    source,
                    SourceManageRowSlotState(
                        selected = key in selectedKeys,
                        showDivider = index < orderedSources.lastIndex,
                        manualSort = canReorder,
                        bodyDragModifier = if (canReorder) {
                            Modifier
                                .longPressDraggableHandle(
                                    onDragStarted = { isReordering = true },
                                    onDragStopped = { currentOnDragStopped() },
                                )
                                .semantics { contentDescription = sortDescription }
                        } else {
                            null
                        },
                    ),
                )
            }
        }
    }
}

/**
 * 去重折叠树列表骨架：支持主源折叠/展开、分支三态多选、滑动多选与设为主源。
 */
@Composable
fun <T> SourceDedupeTreeList(
    nodes: List<SourceDedupeUiNode<T>>,
    selectedKeys: Set<String>,
    expandedDedupeKeys: Set<String>,
    keySelector: (T) -> String,
    onSelectionChange: (T, Boolean) -> Unit,
    onSectionSelectionChange: (List<T>, Boolean) -> Unit,
    onToggleDedupeNode: (String) -> Unit,
    onSetDedupePrimary: (String, T) -> Unit,
    slideAreaEnd: Dp = 60.dp,
    duplicateRowBackground: Color = Color(NgTheme.colors.surfaceContainerLow).copy(alpha = 0.55f),
    rowContent: @Composable (T, SourceManageRowSlotState) -> Unit,
) {
    val visibleItems = remember(nodes, expandedDedupeKeys) {
        flattenSourceDedupeNodes(nodes, expandedDedupeKeys, keySelector)
    }
    val listState = rememberLazyListState()
    val slideSelectState = rememberNgLazySlideSelectState(
        listState = listState,
        isSelected = { index ->
            when (val item = visibleItems.getOrNull(index)) {
                is SourceTreeRowItem.Primary -> {
                    if (item.expanded) {
                        sourceSelectionStateOf(item.node.allSources, selectedKeys, keySelector) ==
                            ToggleableState.On
                    } else {
                        item.primaryKey in selectedKeys
                    }
                }
                is SourceTreeRowItem.Duplicate -> item.sourceKey in selectedKeys
                null -> false
            }
        },
        onSelectionChange = { index, selected ->
            when (val item = visibleItems.getOrNull(index)) {
                is SourceTreeRowItem.Primary -> {
                    if (item.expanded) {
                        onSectionSelectionChange(item.node.allSources, selected)
                    } else {
                        onSelectionChange(item.node.primary, selected)
                    }
                }
                is SourceTreeRowItem.Duplicate -> onSelectionChange(item.source, selected)
                null -> Unit
            }
        },
    )
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .ngSlideSelect(
                state = slideSelectState,
                enabled = visibleItems.isNotEmpty(),
                slideAreaStart = 28.dp,
                slideAreaEnd = slideAreaEnd,
            ),
        state = listState,
    ) {
        itemsIndexed(
            items = visibleItems,
            key = { _, item -> item.key },
        ) { index, item ->
            val showDivider = index < visibleItems.lastIndex
            when (item) {
                is SourceTreeRowItem.Primary -> {
                    val branchSelectionState = if (item.expanded) {
                        sourceSelectionStateOf(item.node.allSources, selectedKeys, keySelector)
                    } else {
                        null
                    }
                    rowContent(
                        item.node.primary,
                        SourceManageRowSlotState(
                            selected = item.primaryKey in selectedKeys,
                            showDivider = showDivider,
                            manualSort = false,
                            showDedupeToggle = true,
                            hasDedupeChildren = item.node.hasDuplicates,
                            dedupeExpanded = item.expanded,
                            dedupeDuplicateCount = if (item.node.hasDuplicates) {
                                item.node.allSources.size
                            } else {
                                0
                            },
                            selectionState = branchSelectionState,
                            onTriStateSelectionToggle = if (branchSelectionState != null) {
                                {
                                    val selectAll = branchSelectionState != ToggleableState.On
                                    onSectionSelectionChange(item.node.allSources, selectAll)
                                }
                            } else {
                                null
                            },
                            onToggleDedupe = { onToggleDedupeNode(item.node.groupKey) },
                        ),
                    )
                }

                is SourceTreeRowItem.Duplicate -> {
                    rowContent(
                        item.source,
                        SourceManageRowSlotState(
                            selected = item.sourceKey in selectedKeys,
                            showDivider = showDivider,
                            manualSort = false,
                            modifier = Modifier.background(duplicateRowBackground),
                            isDedupeChild = true,
                            isDedupeChildPrimary = item.isPrimary,
                            onPromoteDedupePrimary = {
                                onSetDedupePrimary(item.parentGroupKey, item.source)
                            },
                        ),
                    )
                }
            }
        }
    }
}

/**
 * 分组折叠卡片列表骨架：支持分组卡片展开/收起、分组长按删除、三态选择以及组内去重折叠。
 */
@Composable
fun <T> SourceGroupedList(
    sections: List<SourceSectionUi<T>>,
    selectedKeys: Set<String>,
    expandedSections: Set<String>,
    dedupeEnabled: Boolean,
    expandedDedupeKeys: Set<String>,
    keySelector: (T) -> String,
    isNormalSection: (String) -> Boolean,
    buildSectionDedupeTree: (List<T>) -> List<SourceDedupeUiNode<T>>,
    onToggleSection: (String) -> Unit,
    onDeleteSection: (SourceSectionUi<T>) -> Unit,
    onSectionSelectionChange: (List<T>, Boolean) -> Unit,
    onToggleDedupeNode: (String) -> Unit,
    onSetDedupePrimary: (String, T) -> Unit,
    rowContent: @Composable (T, SourceManageRowSlotState) -> Unit,
) {
    val cardBackground = colorResource(R.color.ng_surface_card)
    val childBackground = Color(NgTheme.colors.surfaceContainerLow)
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        sections.forEach { section ->
            item(key = "section:${section.key}") {
                SourceSectionHeaderCard(
                    title = section.title,
                    count = section.sources.size,
                    expanded = section.key in expandedSections,
                    isNormal = isNormalSection(section.title),
                    selectionState = sourceSelectionStateOf(
                        section.sources,
                        selectedKeys,
                        keySelector,
                    ),
                    onToggleExpand = { onToggleSection(section.key) },
                    onLongClickDelete = { onDeleteSection(section) },
                    onToggleSelection = { selectAll ->
                        onSectionSelectionChange(section.sources, selectAll)
                    },
                )
            }
            if (section.key in expandedSections) {
                if (!dedupeEnabled) {
                    items(
                        items = section.sources,
                        key = { source -> "${section.key}:${keySelector(source)}" },
                    ) { source ->
                        rowContent(
                            source,
                            SourceManageRowSlotState(
                                selected = keySelector(source) in selectedKeys,
                                showDivider = true,
                                manualSort = false,
                                modifier = Modifier.background(cardBackground),
                            ),
                        )
                    }
                } else {
                    val sectionRows = flattenSourceDedupeNodes(
                        nodes = buildSectionDedupeTree(section.sources),
                        expandedDedupeKeys = expandedDedupeKeys,
                        keySelector = keySelector,
                    )
                    items(
                        items = sectionRows,
                        key = { item -> "${section.key}:${item.key}" },
                    ) { item ->
                        when (item) {
                            is SourceTreeRowItem.Primary -> {
                                val branchSelectionState = if (item.expanded) {
                                    sourceSelectionStateOf(
                                        item.node.allSources,
                                        selectedKeys,
                                        keySelector,
                                    )
                                } else {
                                    null
                                }
                                rowContent(
                                    item.node.primary,
                                    SourceManageRowSlotState(
                                        selected = item.primaryKey in selectedKeys,
                                        showDivider = true,
                                        manualSort = false,
                                        modifier = Modifier.background(cardBackground),
                                        showDedupeToggle = true,
                                        hasDedupeChildren = item.node.hasDuplicates,
                                        dedupeExpanded = item.expanded,
                                        dedupeDuplicateCount = if (item.node.hasDuplicates) {
                                            item.node.allSources.size
                                        } else {
                                            0
                                        },
                                        selectionState = branchSelectionState,
                                        onTriStateSelectionToggle = if (branchSelectionState != null) {
                                            {
                                                val selectAll =
                                                    branchSelectionState != ToggleableState.On
                                                onSectionSelectionChange(
                                                    item.node.allSources,
                                                    selectAll,
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        onToggleDedupe = {
                                            onToggleDedupeNode(item.node.groupKey)
                                        },
                                    ),
                                )
                            }

                            is SourceTreeRowItem.Duplicate -> {
                                rowContent(
                                    item.source,
                                    SourceManageRowSlotState(
                                        selected = item.sourceKey in selectedKeys,
                                        showDivider = true,
                                        manualSort = false,
                                        modifier = Modifier.background(childBackground),
                                        isDedupeChild = true,
                                        isDedupeChildPrimary = item.isPrimary,
                                        onPromoteDedupePrimary = {
                                            onSetDedupePrimary(item.parentGroupKey, item.source)
                                        },
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 分组折叠卡片头：支持三态选择框、状态圆点、分组名称、数量胶囊、折叠箭头与长按删除。
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun SourceSectionHeaderCard(
    title: String,
    count: Int,
    expanded: Boolean,
    isNormal: Boolean,
    selectionState: ToggleableState,
    onToggleExpand: () -> Unit,
    onLongClickDelete: (() -> Unit)? = null,
    onToggleSelection: (Boolean) -> Unit,
    checkboxEnabled: Boolean = true,
    statusDotColor: Color? = null,
) {
    val cardShape = RoundedCornerShape(10.dp)
    val cardStyle = NgGlassDefaults.bookDetailStyle(
        containerColor = colorResource(R.color.ng_surface_card)
    )
    NgVisualSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        role = NgMaterialRole.CONTROL,
        cornerRadius = 10.dp,
        shape = cardShape,
        style = cardStyle,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .then(
                    if (onLongClickDelete != null) {
                        Modifier.combinedClickable(
                            onClick = onToggleExpand,
                            onLongClickLabel = stringResource(R.string.delete),
                            onLongClick = onLongClickDelete,
                        )
                    } else {
                        Modifier.clickable(onClick = onToggleExpand)
                    }
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NgFileSelectionTriStateCheckbox(
                state = selectionState,
                onClick = { onToggleSelection(selectionState != ToggleableState.On) },
                enabled = checkboxEnabled,
                variant = NgFileSelectionCheckboxVariant.COMPACT,
            )
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(
                        statusDotColor ?: colorResource(
                            if (isNormal) R.color.ng_success else R.color.ng_error
                        ).copy(alpha = 0.9f)
                    )
            )
            Text(
                text = title,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
                color = Color(NgTheme.colors.onSurface).copy(alpha = 0.9f),
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .widthIn(min = 28.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(NgTheme.colors.surfaceContainerLow)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = count.toString(),
                    modifier = Modifier.padding(horizontal = 7.dp),
                    color = Color(NgTheme.colors.onSurfaceVariant).copy(alpha = 0.82f),
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clickable(onClick = onToggleExpand),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right_20),
                    contentDescription = null,
                    tint = Color(NgTheme.colors.onSurfaceVariant).copy(alpha = 0.82f),
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(if (expanded) 90f else 0f),
                )
            }
            Spacer(Modifier.width(4.dp))
        }
    }
}

/**
 * 书源 / 订阅源共用的源条目行骨架：
 * 承载左滑删除、去重折叠/星标主源按钮、单选/三态复选框、连通性状态点、标题、标签区、尾插槽与行内更多菜单。
 */
@Composable
fun SourceManageRowSkeleton(
    sourceKey: String,
    title: String,
    enabled: Boolean,
    slotState: SourceManageRowSlotState,
    reachability: SourceReachabilityState = SourceReachabilityState.UNKNOWN,
    menuItems: List<NgExpandableActionMenuItem>,
    onSelectionChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    onSwipeDelete: () -> Unit,
    onMenuItemClick: (NgExpandableActionMenuItem) -> Unit,
    subtitle: String? = null,
    rowHeight: Dp = 52.dp,
    showReachabilityDot: Boolean = true,
    statusDotColor: Color? = null,
    menuButtonSize: Dp = 42.dp,
    menuButtonCornerRadius: Dp = 12.dp,
    menuIconSize: Dp = 20.dp,
    menuWidth: Dp? = null,
    menuVariant: NgExpandableActionMenuVariant = NgExpandableActionMenuVariant.DROPDOWN,
    trailingSpacerWidth: Dp = 4.dp,
    dividerStartPadding: Dp = 60.dp,
    tagsContent: @Composable RowScope.() -> Unit = {},
    trailingBeforeMenu: @Composable RowScope.() -> Unit = {},
) {
    val menuState = remember(sourceKey) { NgPopupToggleState() }
    val titleColor = Color(NgTheme.colors.onSurface).copy(
        alpha = if (enabled) 1f else 0.52f,
    )
    var rowWidthPx by remember { mutableIntStateOf(0) }
    var swipeOffsetPx by remember(sourceKey) { mutableFloatStateOf(0f) }
    val swipeDeleteThreshold = rowWidthPx / 3f
    val reachedDeleteThreshold = rowWidthPx > 0 && -swipeOffsetPx >= swipeDeleteThreshold
    val dragState = rememberDraggableState { delta ->
        val maxSwipe = if (rowWidthPx > 0) rowWidthPx * 0.45f else 360f
        swipeOffsetPx = (swipeOffsetPx + delta).coerceIn(-maxSwipe, 0f)
    }

    Column(modifier = slotState.modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight)
                .onSizeChanged { rowWidthPx = it.width }
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    onDragStopped = {
                        if (rowWidthPx > 0 && -swipeOffsetPx >= rowWidthPx / 3f) {
                            swipeOffsetPx = 0f
                            onSwipeDelete()
                        } else {
                            swipeOffsetPx = 0f
                        }
                    },
                ),
        ) {
            if (swipeOffsetPx < -1f) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            colorResource(R.color.ng_error).copy(
                                alpha = if (reachedDeleteThreshold) 1f else 0.78f
                            )
                        )
                        .padding(end = 18.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_book_info_delete),
                        contentDescription = stringResource(R.string.delete),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.delete),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .offset { IntOffset(swipeOffsetPx.roundToInt(), 0) }
                    .fillMaxSize()
                    .background(
                        if (swipeOffsetPx < -1f) {
                            colorResource(R.color.ng_surface_card)
                        } else {
                            Color.Transparent
                        }
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (slotState.isDedupeChild) {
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
                                .clickable(
                                    enabled = slotState.onPromoteDedupePrimary != null &&
                                        !slotState.isDedupeChildPrimary
                                ) {
                                    slotState.onPromoteDedupePrimary?.invoke()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (slotState.isDedupeChildPrimary) R.drawable.ic_star_filled_20
                                    else R.drawable.ic_star_outline_20
                                ),
                                contentDescription = null,
                                tint = if (slotState.isDedupeChildPrimary) {
                                    Color(NgTheme.colors.primary)
                                } else {
                                    Color(NgTheme.colors.onSurfaceVariant).copy(alpha = 0.65f)
                                },
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                } else if (slotState.showDedupeToggle) {
                    Box(
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (slotState.hasDedupeChildren) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (slotState.dedupeExpanded) {
                                            Color(NgTheme.colors.primary)
                                        } else {
                                            Color(NgTheme.colors.surfaceVariant)
                                        }
                                    )
                                    .clickable { slotState.onToggleDedupe?.invoke() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_chevron_right_20),
                                    contentDescription = null,
                                    tint = if (slotState.dedupeExpanded) {
                                        Color(NgTheme.colors.onPrimary)
                                    } else {
                                        Color(NgTheme.colors.onSurface)
                                    },
                                    modifier = Modifier
                                        .size(15.dp)
                                        .rotate(if (slotState.dedupeExpanded) 90f else 0f),
                                )
                            }
                        }
                    }
                }
                if (slotState.selectionState != null && slotState.onTriStateSelectionToggle != null) {
                    NgFileSelectionTriStateCheckbox(
                        state = slotState.selectionState,
                        onClick = slotState.onTriStateSelectionToggle,
                        variant = NgFileSelectionCheckboxVariant.COMPACT,
                    )
                } else {
                    NgFileSelectionCheckbox(
                        checked = slotState.selected,
                        onCheckedChange = onSelectionChange,
                        variant = NgFileSelectionCheckboxVariant.COMPACT,
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(onClick = onClick)
                        .then(slotState.bodyDragModifier ?: Modifier),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showReachabilityDot) {
                        Box(
                            modifier = Modifier
                                .padding(start = 2.dp, end = 6.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    statusDotColor ?: when (reachability) {
                                        SourceReachabilityState.REACHABLE -> Color(0xFF22C55E)
                                        SourceReachabilityState.UNREACHABLE -> Color(0xFFEF4444)
                                        SourceReachabilityState.UNKNOWN ->
                                            Color(NgTheme.colors.onSurfaceVariant).copy(alpha = 0.22f)
                                    }
                                ),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(end = 6.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = title,
                            color = titleColor,
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                color = Color(NgTheme.colors.onSurfaceVariant),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (slotState.showDedupeToggle && slotState.dedupeDuplicateCount > 1) {
                            SourceMiniTag(
                                text = "×${slotState.dedupeDuplicateCount}",
                                containerColor = Color(NgTheme.colors.primaryContainer),
                                contentColor = Color(NgTheme.colors.primary),
                            )
                        }
                        tagsContent()
                    }
                }
                trailingBeforeMenu()
                Box {
                    Box(
                        modifier = Modifier
                            .size(menuButtonSize)
                            .clip(RoundedCornerShape(menuButtonCornerRadius))
                            .background(
                                if (menuState.expanded) {
                                    Color(NgTheme.colors.selectedContainer)
                                } else {
                                    Color.Transparent
                                }
                            )
                            .clickable { menuState.onAnchorClick() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_more_vert),
                            contentDescription = stringResource(R.string.menu),
                            tint = if (menuState.expanded) {
                                Color(NgTheme.colors.primary)
                            } else {
                                Color(NgTheme.colors.onSurface)
                            },
                            modifier = Modifier.size(menuIconSize),
                        )
                    }
                    NgExpandableActionMenu(
                        expanded = menuState.expanded,
                        onDismissRequest = menuState::onDismissRequest,
                        items = menuItems,
                        variant = menuVariant,
                        menuContainerColor = colorResource(R.color.ng_surface_card),
                        onItemClick = { item ->
                            menuState.close()
                            onMenuItemClick(item)
                        },
                        width = menuWidth,
                    )
                }
                Spacer(Modifier.width(trailingSpacerWidth))
            }
        }
        if (slotState.showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = dividerStartPadding, end = 12.dp),
                thickness = 0.6.dp,
                color = Color(NgTheme.colors.outlineVariant).copy(alpha = 0.24f),
            )
        }
    }
}

@Composable
fun SourceMiniTag(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier, shape = RoundedCornerShape(5.dp), color = containerColor) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            color = contentColor,
            fontSize = 9.sp,
            lineHeight = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
