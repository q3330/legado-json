package io.legado.app.ui.rss.source.manage

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.legado.app.R
import io.legado.app.data.entities.RssSource
import io.legado.app.help.source.RssCheckTaskState
import io.legado.app.help.source.RssCheckTaskStatus
import io.legado.app.help.source.RssSourceDedupe
import io.legado.app.help.source.RssSourceDedupeMode
import io.legado.app.help.source.RssSourceDedupeNode
import io.legado.app.help.source.RssSourceReachability
import io.legado.app.help.source.RssSourceReachabilityStore
import io.legado.app.ui.design.components.NgDialogVariant
import io.legado.app.ui.design.components.compose.NgDialog
import io.legado.app.ui.design.components.compose.NgDialogTextActionButton
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.design.components.compose.NgFormField
import io.legado.app.ui.design.components.compose.NgFormFieldVariant
import io.legado.app.ui.design.components.compose.NgSwitchControl
import io.legado.app.ui.design.components.compose.NgSwitchControlVariant
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.ui.source.manage.SourceCheckTaskDismissButton
import io.legado.app.ui.source.manage.SourceCheckTaskEntryBanner
import io.legado.app.ui.source.manage.SourceDedupeTreeList
import io.legado.app.ui.source.manage.SourceDedupeUiNode
import io.legado.app.ui.source.manage.SourceFlatReorderableList
import io.legado.app.ui.source.manage.SourceGroupedList
import io.legado.app.ui.source.manage.SourceManagePanelContainer
import io.legado.app.ui.source.manage.SourceManageRowSkeleton
import io.legado.app.ui.source.manage.SourceManageRowSlotState
import io.legado.app.ui.source.manage.SourceManageTopBar
import io.legado.app.ui.source.manage.SourceMiniTag
import io.legado.app.ui.source.manage.SourceReachabilityState
import io.legado.app.ui.source.manage.buildSourceSections
import io.legado.app.ui.source.manage.sourceSelectionStateOf
import io.legado.app.ui.source.manage.visibleSelectableSources

private const val FILTER_ALL_ITEM_ID = 0x55000001
private const val FILTER_TYPE_PARENT_ITEM_ID = 0x55000080
private const val FILTER_TYPE_WEB_ITEM_ID = 0x55000081
private const val FILTER_TYPE_IMAGE_ITEM_ID = 0x55000082
private const val FILTER_TYPE_VIDEO_ITEM_ID = 0x55000083
private const val FILTER_TYPE_SINGLE_ITEM_ID = 0x55000084
private const val FILTER_STATUS_PARENT_ITEM_ID = 0x55000100
private const val FILTER_ENABLED_ITEM_ID = 0x55000101
private const val FILTER_DISABLED_ITEM_ID = 0x55000102
private const val FILTER_LOGIN_ITEM_ID = 0x55000103
private const val FILTER_GROUP_PARENT_ITEM_ID = 0x55000200
private const val FILTER_NO_GROUP_ITEM_ID = 0x55000201
private const val GROUP_ITEM_ID_BASE = 0x55001000
private const val DEDUPE_PARENT_ITEM_ID = 0x55003000
private const val DEDUPE_NONE_ITEM_ID = 0x55003001
private const val DEDUPE_URL_ITEM_ID = 0x55003002
private const val DEDUPE_NAME_ITEM_ID = 0x55003003
private const val SORT_DIRECTION_ITEM_ID = 0x55004000

internal const val RSS_GROUP_QUERY_PREFIX = "group:"
internal const val RSS_TYPE_QUERY_PREFIX = "type:"
internal const val RSS_SINGLE_URL_QUERY = "singleUrl"

internal enum class RssSourceViewMode { LIST, GROUP }

internal enum class RssSourceSort(val value: Int) {
    Default(0),
    Name(1),
    Url(2),
    Update(3),
    Enable(4);

    companion object {
        fun from(value: Int): RssSourceSort =
            entries.firstOrNull { it.value == value } ?: Default
    }
}

internal sealed interface RssSourceManageAction {
    data object Back : RssSourceManageAction
    data object Add : RssSourceManageAction
    data object ImportLocal : RssSourceManageAction
    data object ImportOnline : RssSourceManageAction
    data object ImportQr : RssSourceManageAction
    data object ImportDefault : RssSourceManageAction
    data object ManageGroups : RssSourceManageAction
    data object Help : RssSourceManageAction
    data object ToggleSortDirection : RssSourceManageAction
    data object SelectAll : RssSourceManageAction
    data object ClearSelection : RssSourceManageAction
    data object InvertSelection : RssSourceManageAction
    data object EnableSelection : RssSourceManageAction
    data object DisableSelection : RssSourceManageAction
    data object ConfigureSelectionType : RssSourceManageAction
    data object AddSelectionToGroup : RssSourceManageAction
    data object RemoveSelectionFromGroup : RssSourceManageAction
    data object ClearSelectionGroups : RssSourceManageAction
    data object CheckSelection : RssSourceManageAction
    data object OpenCheckTask : RssSourceManageAction
    data object StopCheckTask : RssSourceManageAction
    data object DismissCheckTask : RssSourceManageAction
    data object CompleteSelectionInterval : RssSourceManageAction
    data object TopSelection : RssSourceManageAction
    data object BottomSelection : RssSourceManageAction
    data object ExportOrShareSelection : RssSourceManageAction
    data object DeleteSelection : RssSourceManageAction
    data object ToggleAllDedupe : RssSourceManageAction
    data class QueryChanged(val query: String) : RssSourceManageAction
    data class ViewModeChanged(val mode: RssSourceViewMode) : RssSourceManageAction
    data class SortChanged(val sort: RssSourceSort) : RssSourceManageAction
    data class DedupeModeChanged(val mode: RssSourceDedupeMode) : RssSourceManageAction
    data class ToggleDedupeNode(val groupKey: String) : RssSourceManageAction
    data class SetDedupePrimary(val groupKey: String, val source: RssSource) : RssSourceManageAction
    data class SelectionChanged(val source: RssSource, val selected: Boolean) : RssSourceManageAction
    data class SectionSelectionChanged(val sources: List<RssSource>, val selected: Boolean) : RssSourceManageAction
    data class ToggleEnabled(val source: RssSource, val enabled: Boolean) : RssSourceManageAction
    data class Edit(val source: RssSource) : RssSourceManageAction
    data class Debug(val source: RssSource) : RssSourceManageAction
    data class Login(val source: RssSource) : RssSourceManageAction
    data class Delete(val source: RssSource) : RssSourceManageAction
    data class SwipeDelete(val source: RssSource) : RssSourceManageAction
    data class Top(val source: RssSource) : RssSourceManageAction
    data class Bottom(val source: RssSource) : RssSourceManageAction
    data class Reorder(val sources: List<RssSource>) : RssSourceManageAction
    data class ToggleSection(val key: String) : RssSourceManageAction
    data class DeleteSection(
        val groupName: String?,
        val title: String,
        val sources: List<RssSource>,
    ) : RssSourceManageAction
}

@Composable
internal fun RssSourceManageScreen(
    sources: List<RssSource>,
    groups: List<String>,
    query: String,
    selectedUrls: Set<String>,
    viewMode: RssSourceViewMode,
    sort: RssSourceSort,
    sortAscending: Boolean,
    expandedSections: Set<String>,
    dedupeMode: RssSourceDedupeMode,
    preferredPrimaries: Map<String, String>,
    expandedDedupeKeys: Set<String>,
    checkTaskState: RssCheckTaskState,
    onAction: (RssSourceManageAction) -> Unit,
) {
    val enabledFilter = stringResource(R.string.enabled)
    val disabledFilter = stringResource(R.string.disabled)
    val loginFilter = stringResource(R.string.need_login)
    val noGroupFilter = stringResource(R.string.no_group)
    val specialQueries = remember(
        enabledFilter,
        disabledFilter,
        loginFilter,
        noGroupFilter,
    ) {
        setOf(
            enabledFilter,
            disabledFilter,
            loginFilter,
            noGroupFilter,
            RSS_SINGLE_URL_QUERY,
        )
    }
    val searchQuery = query.takeUnless {
        it in specialQueries ||
            it.startsWith(RSS_GROUP_QUERY_PREFIX) ||
            it.startsWith(RSS_TYPE_QUERY_PREFIX)
    }.orEmpty()

    val dedupeTree = remember(sources, dedupeMode, preferredPrimaries) {
        if (dedupeMode == RssSourceDedupeMode.NONE) emptyList()
        else RssSourceDedupe.buildTree(sources, dedupeMode, preferredPrimaries)
            .map(RssSourceDedupeNode::toUiNode)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        RssSourceManageTopBar(
            query = searchQuery,
            activeQuery = query,
            groups = groups,
            sort = sort,
            sortAscending = sortAscending,
            viewMode = viewMode,
            dedupeMode = dedupeMode,
            onQueryChange = { onAction(RssSourceManageAction.QueryChanged(it)) },
            onBack = { onAction(RssSourceManageAction.Back) },
            onAction = onAction,
        )
        RssSourceManagePanel(
            sources = sources,
            query = query,
            selectedUrls = selectedUrls,
            viewMode = viewMode,
            sort = sort,
            expandedSections = expandedSections,
            dedupeMode = dedupeMode,
            dedupeTree = dedupeTree,
            preferredPrimaries = preferredPrimaries,
            expandedDedupeKeys = expandedDedupeKeys,
            onAction = onAction,
            modifier = Modifier.weight(1f),
        )
        if (checkTaskState.showManageEntry) {
            RssSourceCheckTaskEntry(
                state = checkTaskState,
                onOpen = { onAction(RssSourceManageAction.OpenCheckTask) },
                onStop = { onAction(RssSourceManageAction.StopCheckTask) },
                onDismiss = { onAction(RssSourceManageAction.DismissCheckTask) },
            )
        }
        val expandableDedupeKeys = remember(dedupeTree) {
            dedupeTree.filter { it.hasDuplicates }.mapTo(hashSetOf()) { it.groupKey }
        }
        val allDedupeExpanded = expandableDedupeKeys.isNotEmpty() &&
            expandableDedupeKeys.all { it in expandedDedupeKeys }
        val selectableVisibleSources = remember(sources, dedupeMode, dedupeTree, expandedDedupeKeys) {
            visibleSelectableSources(
                sources = sources,
                dedupeEnabled = dedupeMode != RssSourceDedupeMode.NONE,
                dedupeTree = dedupeTree,
                expandedDedupeKeys = expandedDedupeKeys,
                keySelector = RssSource::sourceUrl,
            )
        }
        val totalCount = selectableVisibleSources.size
        val selectAllState = remember(selectableVisibleSources, selectedUrls) {
            sourceSelectionStateOf(
                sources = selectableVisibleSources,
                selectedKeys = selectedUrls,
                keySelector = RssSource::sourceUrl,
            )
        }
        val selectedAllEnabled = remember(sources, selectedUrls) {
            if (selectedUrls.isEmpty()) false
            else sources.filter { it.sourceUrl in selectedUrls }.let { list ->
                list.isNotEmpty() && list.all { it.enabled }
            }
        }
        RssSourceManageBottomDock(
            selectedCount = selectedUrls.size,
            totalCount = totalCount,
            selectAllState = selectAllState,
            selectedAllEnabled = selectedAllEnabled,
            showDedupeExpandAll = dedupeMode != RssSourceDedupeMode.NONE,
            allDedupeExpanded = allDedupeExpanded,
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
            onAction = onAction,
        )
    }
}

@Composable
private fun RssSourceCheckTaskEntry(
    state: RssCheckTaskState,
    onOpen: () -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
) {
    val running = state.status == RssCheckTaskStatus.RUNNING
    val text = if (running) {
        "正在校验 (${state.processedCount}/${state.totalCount}) ${state.currentSourceName}"
    } else {
        "校验完成：通过 ${state.passedCount} · 失效 ${state.failedCount}"
    }
    SourceCheckTaskEntryBanner(
        text = text,
        running = running,
        progressFraction = state.progressFraction,
        onOpen = onOpen,
        endPadding = 6.dp,
    ) {
        if (running) {
            Text(
                text = stringResource(R.string.stop),
                color = colorResource(R.color.ng_error),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onStop)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        } else {
            SourceCheckTaskDismissButton(onDismiss = onDismiss)
        }
    }
}

@Composable
private fun RssSourceManageTopBar(
    query: String,
    activeQuery: String,
    groups: List<String>,
    sort: RssSourceSort,
    sortAscending: Boolean,
    viewMode: RssSourceViewMode,
    dedupeMode: RssSourceDedupeMode,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onAction: (RssSourceManageAction) -> Unit,
) {
    val enabledFilter = stringResource(R.string.enabled)
    val disabledFilter = stringResource(R.string.disabled)
    val loginFilter = stringResource(R.string.need_login)
    val noGroupFilter = stringResource(R.string.no_group)
    val statusFilterQueries = remember(enabledFilter, disabledFilter, loginFilter) {
        setOf(enabledFilter, disabledFilter, loginFilter)
    }

    val filterItems = remember(
        groups,
        activeQuery,
        enabledFilter,
        disabledFilter,
        loginFilter,
        noGroupFilter,
    ) {
        listOf(
            NgExpandableActionMenuItem(
                FILTER_ALL_ITEM_ID,
                R.string.all,
                R.drawable.ic_select_all,
                checked = activeQuery.isBlank(),
            ),
            NgExpandableActionMenuItem(
                FILTER_TYPE_PARENT_ITEM_ID,
                R.string.book_source_filter_type,
                R.drawable.ic_sort,
                children = listOf(
                    NgExpandableActionMenuItem(
                        FILTER_TYPE_WEB_ITEM_ID,
                        0,
                        R.drawable.ic_web_outline,
                        title = "网页",
                        checked = activeQuery == "${RSS_TYPE_QUERY_PREFIX}0",
                    ),
                    NgExpandableActionMenuItem(
                        FILTER_TYPE_IMAGE_ITEM_ID,
                        R.string.book_source_filter_type_image,
                        R.drawable.ic_image,
                        checked = activeQuery == "${RSS_TYPE_QUERY_PREFIX}1",
                    ),
                    NgExpandableActionMenuItem(
                        FILTER_TYPE_VIDEO_ITEM_ID,
                        R.string.book_source_filter_type_video,
                        R.drawable.ic_ai_capability_video,
                        checked = activeQuery == "${RSS_TYPE_QUERY_PREFIX}2",
                    ),
                    NgExpandableActionMenuItem(
                        FILTER_TYPE_SINGLE_ITEM_ID,
                        R.string.single_url,
                        R.drawable.ic_web_outline,
                        checked = activeQuery == RSS_SINGLE_URL_QUERY,
                    ),
                ),
            ),
            NgExpandableActionMenuItem(
                FILTER_STATUS_PARENT_ITEM_ID,
                R.string.book_source_filter_status,
                R.drawable.ic_check_circle_outline,
                children = listOf(
                    NgExpandableActionMenuItem(
                        FILTER_ENABLED_ITEM_ID,
                        R.string.enabled,
                        R.drawable.ic_check,
                        checked = activeQuery == enabledFilter,
                    ),
                    NgExpandableActionMenuItem(
                        FILTER_DISABLED_ITEM_ID,
                        R.string.disabled,
                        R.drawable.ic_block_outline,
                        checked = activeQuery == disabledFilter,
                    ),
                    NgExpandableActionMenuItem(
                        FILTER_LOGIN_ITEM_ID,
                        R.string.need_login,
                        R.drawable.ic_lock_outline,
                        checked = activeQuery == loginFilter,
                    ),
                ),
            ),
            NgExpandableActionMenuItem(
                FILTER_GROUP_PARENT_ITEM_ID,
                R.string.book_source_filter_group,
                R.drawable.ic_groups,
                children = buildList {
                    add(
                        NgExpandableActionMenuItem(
                            FILTER_NO_GROUP_ITEM_ID,
                            R.string.no_group,
                            R.drawable.ic_clear,
                            checked = activeQuery == noGroupFilter,
                        )
                    )
                    groups.forEachIndexed { index, group ->
                        add(
                            NgExpandableActionMenuItem(
                                GROUP_ITEM_ID_BASE + index,
                                0,
                                R.drawable.ic_groups,
                                title = group,
                                checked = activeQuery == "$RSS_GROUP_QUERY_PREFIX$group",
                            )
                        )
                    }
                },
            ),
        )
    }

    val sortItems = remember(sort, sortAscending) {
        listOf(
            NgExpandableActionMenuItem(
                SORT_DIRECTION_ITEM_ID,
                R.string.sort_desc,
                R.drawable.ic_swap_vert,
                checked = !sortAscending,
            ),
            NgExpandableActionMenuItem(
                R.id.menu_sort_manual,
                R.string.sort_manual,
                R.drawable.ic_drag_handle,
                checked = sort == RssSourceSort.Default,
            ),
            NgExpandableActionMenuItem(
                R.id.menu_sort_name,
                R.string.sort_by_name,
                R.drawable.ic_sort,
                checked = sort == RssSourceSort.Name,
            ),
            NgExpandableActionMenuItem(
                R.id.menu_sort_url,
                R.string.sort_by_url,
                R.drawable.ic_web_outline,
                checked = sort == RssSourceSort.Url,
            ),
            NgExpandableActionMenuItem(
                R.id.menu_sort_time,
                R.string.sort_by_lastUpdateTime,
                R.drawable.ic_history,
                checked = sort == RssSourceSort.Update,
            ),
            NgExpandableActionMenuItem(
                R.id.menu_sort_enable,
                R.string.is_enabled,
                R.drawable.ic_check_circle_outline,
                checked = sort == RssSourceSort.Enable,
            ),
        )
    }

    val dedupeItems = remember(dedupeMode) {
        listOf(
            NgExpandableActionMenuItem(
                DEDUPE_NONE_ITEM_ID,
                R.string.book_source_dedupe_none,
                R.drawable.ic_clear,
                checked = dedupeMode == RssSourceDedupeMode.NONE,
            ),
            NgExpandableActionMenuItem(
                DEDUPE_URL_ITEM_ID,
                R.string.book_source_dedupe_url,
                R.drawable.ic_web_outline,
                checked = dedupeMode == RssSourceDedupeMode.BY_URL,
            ),
            NgExpandableActionMenuItem(
                DEDUPE_NAME_ITEM_ID,
                R.string.book_source_dedupe_name,
                R.drawable.ic_sort,
                checked = dedupeMode == RssSourceDedupeMode.BY_NAME,
            ),
        )
    }

    val mainMenuItems = remember(sortItems, dedupeItems) {
        listOf(
            NgExpandableActionMenuItem(
                R.id.menu_add,
                R.string.add_rss_source,
                R.drawable.ic_add,
            ),
            NgExpandableActionMenuItem(
                R.id.menu_import_local,
                R.string.import_local,
                R.drawable.ic_folder_open,
                dividerBefore = true,
            ),
            NgExpandableActionMenuItem(
                R.id.menu_import_onLine,
                R.string.import_on_line,
                R.drawable.ic_outline_cloud_24,
            ),
            NgExpandableActionMenuItem(
                R.id.menu_import_qr,
                R.string.import_by_qr_code,
                R.drawable.ic_scan,
            ),
            NgExpandableActionMenuItem(
                R.id.menu_group_manage,
                R.string.group_manage,
                R.drawable.ic_settings,
                dividerBefore = true,
            ),
            NgExpandableActionMenuItem(
                DEDUPE_PARENT_ITEM_ID,
                R.string.book_source_dedupe_manage,
                R.drawable.ic_groups,
                children = dedupeItems,
            ),
            NgExpandableActionMenuItem(
                R.id.action_sort,
                R.string.sort,
                R.drawable.ic_sort,
                dividerBefore = true,
                children = sortItems,
            ),
            NgExpandableActionMenuItem(
                R.id.menu_help,
                R.string.help,
                R.drawable.ic_help,
            ),
        )
    }

    val filterDefaultExpandedItemIds = remember(activeQuery, noGroupFilter, statusFilterQueries) {
        when {
            activeQuery.startsWith(RSS_TYPE_QUERY_PREFIX) || activeQuery == RSS_SINGLE_URL_QUERY ->
                setOf(FILTER_TYPE_PARENT_ITEM_ID)
            activeQuery in statusFilterQueries ->
                setOf(FILTER_STATUS_PARENT_ITEM_ID)
            activeQuery == noGroupFilter || activeQuery.startsWith(RSS_GROUP_QUERY_PREFIX) ->
                setOf(FILTER_GROUP_PARENT_ITEM_ID)
            else -> emptySet()
        }
    }

    val filterActive = activeQuery in statusFilterQueries ||
        activeQuery == noGroupFilter ||
        activeQuery == RSS_SINGLE_URL_QUERY ||
        activeQuery.startsWith(RSS_GROUP_QUERY_PREFIX) ||
        activeQuery.startsWith(RSS_TYPE_QUERY_PREFIX)
    val nextViewMode = when (viewMode) {
        RssSourceViewMode.LIST -> RssSourceViewMode.GROUP
        RssSourceViewMode.GROUP -> RssSourceViewMode.LIST
    }

    SourceManageTopBar(
        query = query,
        searchHint = stringResource(R.string.search_rss_source),
        filterActive = filterActive,
        filterItems = filterItems,
        filterDefaultExpandedItemIds = filterDefaultExpandedItemIds,
        isGroupView = viewMode == RssSourceViewMode.GROUP,
        mainMenuActive = dedupeMode != RssSourceDedupeMode.NONE,
        mainMenuItems = mainMenuItems,
        mainMenuDefaultExpandedItemIds = if (dedupeMode != RssSourceDedupeMode.NONE) {
            setOf(DEDUPE_PARENT_ITEM_ID)
        } else {
            emptySet()
        },
        onBack = onBack,
        onQueryChange = onQueryChange,
        onFilterItemClick = { item ->
            when (item.itemId) {
                FILTER_ALL_ITEM_ID -> onAction(RssSourceManageAction.QueryChanged(""))
                FILTER_TYPE_WEB_ITEM_ID -> onAction(RssSourceManageAction.QueryChanged("${RSS_TYPE_QUERY_PREFIX}0"))
                FILTER_TYPE_IMAGE_ITEM_ID -> onAction(RssSourceManageAction.QueryChanged("${RSS_TYPE_QUERY_PREFIX}1"))
                FILTER_TYPE_VIDEO_ITEM_ID -> onAction(RssSourceManageAction.QueryChanged("${RSS_TYPE_QUERY_PREFIX}2"))
                FILTER_TYPE_SINGLE_ITEM_ID -> onAction(RssSourceManageAction.QueryChanged(RSS_SINGLE_URL_QUERY))
                FILTER_ENABLED_ITEM_ID -> onAction(RssSourceManageAction.QueryChanged(enabledFilter))
                FILTER_DISABLED_ITEM_ID -> onAction(RssSourceManageAction.QueryChanged(disabledFilter))
                FILTER_LOGIN_ITEM_ID -> onAction(RssSourceManageAction.QueryChanged(loginFilter))
                FILTER_NO_GROUP_ITEM_ID -> onAction(RssSourceManageAction.QueryChanged(noGroupFilter))
                else -> groups.getOrNull(item.itemId - GROUP_ITEM_ID_BASE)?.let {
                    onAction(RssSourceManageAction.QueryChanged("$RSS_GROUP_QUERY_PREFIX$it"))
                }
            }
        },
        onToggleViewMode = { onAction(RssSourceManageAction.ViewModeChanged(nextViewMode)) },
        onMainMenuItemClick = { item ->
            when (item.itemId) {
                R.id.menu_add -> onAction(RssSourceManageAction.Add)
                R.id.menu_import_local -> onAction(RssSourceManageAction.ImportLocal)
                R.id.menu_import_onLine -> onAction(RssSourceManageAction.ImportOnline)
                R.id.menu_import_qr -> onAction(RssSourceManageAction.ImportQr)
                R.id.menu_import_default -> onAction(RssSourceManageAction.ImportDefault)
                R.id.menu_group_manage -> onAction(RssSourceManageAction.ManageGroups)
                R.id.menu_help -> onAction(RssSourceManageAction.Help)
                SORT_DIRECTION_ITEM_ID -> onAction(RssSourceManageAction.ToggleSortDirection)
                R.id.menu_sort_manual -> onAction(RssSourceManageAction.SortChanged(RssSourceSort.Default))
                R.id.menu_sort_name -> onAction(RssSourceManageAction.SortChanged(RssSourceSort.Name))
                R.id.menu_sort_url -> onAction(RssSourceManageAction.SortChanged(RssSourceSort.Url))
                R.id.menu_sort_time -> onAction(RssSourceManageAction.SortChanged(RssSourceSort.Update))
                R.id.menu_sort_enable -> onAction(RssSourceManageAction.SortChanged(RssSourceSort.Enable))
                DEDUPE_NONE_ITEM_ID -> onAction(RssSourceManageAction.DedupeModeChanged(RssSourceDedupeMode.NONE))
                DEDUPE_URL_ITEM_ID -> onAction(RssSourceManageAction.DedupeModeChanged(RssSourceDedupeMode.BY_URL))
                DEDUPE_NAME_ITEM_ID -> onAction(RssSourceManageAction.DedupeModeChanged(RssSourceDedupeMode.BY_NAME))
            }
        },
    )
}

@Composable
private fun RssSourceManagePanel(
    sources: List<RssSource>,
    query: String,
    selectedUrls: Set<String>,
    viewMode: RssSourceViewMode,
    sort: RssSourceSort,
    expandedSections: Set<String>,
    dedupeMode: RssSourceDedupeMode,
    dedupeTree: List<SourceDedupeUiNode<RssSource>>,
    preferredPrimaries: Map<String, String>,
    expandedDedupeKeys: Set<String>,
    onAction: (RssSourceManageAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val noGroup = stringResource(R.string.no_group)
    SourceManagePanelContainer(
        isEmpty = sources.isEmpty(),
        isGroupView = viewMode == RssSourceViewMode.GROUP,
        modifier = modifier,
        groupContent = {
            val sectionVersion = sources.map {
                Triple(it.sourceUrl, it.sourceName, it.sourceGroup)
            }
            val sections = remember(sectionVersion, noGroup) {
                buildSourceSections(
                    sources = sources,
                    noGroupTitle = noGroup,
                    groupSelector = RssSource::sourceGroup,
                    keySelector = RssSource::sourceUrl,
                )
            }
            SourceGroupedList(
                sections = sections,
                selectedKeys = selectedUrls,
                expandedSections = expandedSections,
                dedupeEnabled = dedupeMode != RssSourceDedupeMode.NONE,
                expandedDedupeKeys = expandedDedupeKeys,
                keySelector = RssSource::sourceUrl,
                isNormalSection = String::isNormalRssSection,
                buildSectionDedupeTree = { sectionSources ->
                    RssSourceDedupe.buildTree(
                        sectionSources,
                        dedupeMode,
                        preferredPrimaries,
                    ).map(RssSourceDedupeNode::toUiNode)
                },
                onToggleSection = { onAction(RssSourceManageAction.ToggleSection(it)) },
                onDeleteSection = { section ->
                    onAction(
                        RssSourceManageAction.DeleteSection(
                            groupName = section.key
                                .removePrefix(RSS_GROUP_QUERY_PREFIX)
                                .takeIf(String::isNotBlank),
                            title = section.title,
                            sources = section.sources,
                        )
                    )
                },
                onSectionSelectionChange = { sectionSources, selected ->
                    onAction(RssSourceManageAction.SectionSelectionChanged(sectionSources, selected))
                },
                onToggleDedupeNode = { onAction(RssSourceManageAction.ToggleDedupeNode(it)) },
                onSetDedupePrimary = { groupKey, source ->
                    onAction(RssSourceManageAction.SetDedupePrimary(groupKey, source))
                },
            ) { source, slotState ->
                RssSourceManageRow(source = source, slotState = slotState, onAction = onAction)
            }
        },
        listContent = {
            if (dedupeMode == RssSourceDedupeMode.NONE) {
                val sourceVersions = sources.map { System.identityHashCode(it) }
                SourceFlatReorderableList(
                    sources = sources,
                    selectedKeys = selectedUrls,
                    canReorder = query.isBlank() &&
                        viewMode == RssSourceViewMode.LIST &&
                        sort == RssSourceSort.Default,
                    keySelector = RssSource::sourceUrl,
                    onSelectionChange = { source, selected ->
                        onAction(RssSourceManageAction.SelectionChanged(source, selected))
                    },
                    onReorder = { onAction(RssSourceManageAction.Reorder(it)) },
                    listVersionKey = sourceVersions,
                    slideAreaEnd = 36.dp,
                ) { source, slotState ->
                    RssSourceManageRow(source = source, slotState = slotState, onAction = onAction)
                }
            } else {
                SourceDedupeTreeList(
                    nodes = dedupeTree,
                    selectedKeys = selectedUrls,
                    expandedDedupeKeys = expandedDedupeKeys,
                    keySelector = RssSource::sourceUrl,
                    onSelectionChange = { source, selected ->
                        onAction(RssSourceManageAction.SelectionChanged(source, selected))
                    },
                    onSectionSelectionChange = { sectionSources, selected ->
                        onAction(RssSourceManageAction.SectionSelectionChanged(sectionSources, selected))
                    },
                    onToggleDedupeNode = { onAction(RssSourceManageAction.ToggleDedupeNode(it)) },
                    onSetDedupePrimary = { groupKey, source ->
                        onAction(RssSourceManageAction.SetDedupePrimary(groupKey, source))
                    },
                    slideAreaEnd = 64.dp,
                    duplicateRowBackground = Color(NgTheme.colors.surfaceContainerLow),
                ) { source, slotState ->
                    RssSourceManageRow(source = source, slotState = slotState, onAction = onAction)
                }
            }
        },
    )
}

@Composable
private fun RssSourceManageRow(
    source: RssSource,
    slotState: SourceManageRowSlotState,
    onAction: (RssSourceManageAction) -> Unit,
) {
    val reachabilityMap by RssSourceReachabilityStore.statusFlow.collectAsState()
    val reachability = when (RssSourceReachabilityStore.resolve(source, reachabilityMap)) {
        RssSourceReachability.REACHABLE -> SourceReachabilityState.REACHABLE
        RssSourceReachability.UNREACHABLE -> SourceReachabilityState.UNREACHABLE
        RssSourceReachability.UNKNOWN -> SourceReachabilityState.UNKNOWN
    }
    SourceManageRowSkeleton(
        sourceKey = source.sourceUrl,
        title = source.sourceName,
        enabled = source.enabled,
        slotState = slotState,
        reachability = reachability,
        menuItems = rssRowMenuItems(source, slotState.manualSort),
        onSelectionChange = { onAction(RssSourceManageAction.SelectionChanged(source, it)) },
        onClick = { onAction(RssSourceManageAction.Edit(source)) },
        onSwipeDelete = { onAction(RssSourceManageAction.SwipeDelete(source)) },
        onMenuItemClick = { item ->
            onAction(
                when (item.itemId) {
                    R.id.menu_debug_source -> RssSourceManageAction.Debug(source)
                    R.id.menu_login -> RssSourceManageAction.Login(source)
                    R.id.menu_top -> RssSourceManageAction.Top(source)
                    R.id.menu_bottom -> RssSourceManageAction.Bottom(source)
                    else -> RssSourceManageAction.Delete(source)
                }
            )
        },
        menuButtonSize = 38.dp,
        menuButtonCornerRadius = 10.dp,
        menuIconSize = 19.dp,
        menuWidth = 152.dp,
        trailingSpacerWidth = 2.dp,
        dividerStartPadding = 52.dp,
        tagsContent = {
            SourceMiniTag(
                text = source.rssTypeTagLabel(),
                containerColor = Color(NgTheme.colors.primaryContainer),
                contentColor = Color(NgTheme.colors.primary),
            )
            if (source.singleUrl) {
                SourceMiniTag(
                    text = "单页",
                    containerColor = colorResource(R.color.ng_info_container),
                    contentColor = colorResource(R.color.ng_info),
                )
            }
        },
        trailingBeforeMenu = {
            Spacer(Modifier.width(4.dp))
            NgSwitchControl(
                checked = source.enabled,
                onCheckedChange = { onAction(RssSourceManageAction.ToggleEnabled(source, it)) },
                modifier = Modifier.padding(horizontal = 2.dp),
                variant = NgSwitchControlVariant.COMPACT,
            )
        },
    )
}

@Composable
private fun rssRowMenuItems(
    source: RssSource,
    manualSort: Boolean,
): List<NgExpandableActionMenuItem> = buildList {
    add(NgExpandableActionMenuItem(R.id.menu_debug_source, R.string.debug, R.drawable.ic_bug_report))
    if (!source.loginUrl.isNullOrBlank()) {
        add(NgExpandableActionMenuItem(R.id.menu_login, R.string.login, R.drawable.ic_lock_outline))
    }
    if (manualSort) {
        add(
            NgExpandableActionMenuItem(
                R.id.menu_top,
                R.string.to_top,
                R.drawable.ic_arrow_drop_up,
                dividerBefore = true,
            )
        )
        add(NgExpandableActionMenuItem(R.id.menu_bottom, R.string.to_bottom, R.drawable.ic_arrow_down))
    }
    add(
        NgExpandableActionMenuItem(
            R.id.menu_del,
            R.string.delete,
            R.drawable.ic_book_info_delete,
            dividerBefore = true,
            danger = true,
        )
    )
}

private fun RssSourceDedupeNode.toUiNode(): SourceDedupeUiNode<RssSource> =
    SourceDedupeUiNode(
        groupKey = groupKey,
        primary = primary,
        allSources = allSources,
    )

private fun RssSource.rssTypeTagLabel(): String = when (type) {
    1 -> "图片"
    2 -> "视频"
    else -> "网页"
}

private fun String.isNormalRssSection(): Boolean {
    if (this == "校验超时" || this == "非HTTP源地址") return false
    return listOf("失效", "异常", "错误", "无效").none(::contains)
}

@Composable
private fun SourceFilterChip(text: String, onClick: (String) -> Unit) {
    Surface(
        modifier = Modifier.clickable { onClick(text) },
        shape = RoundedCornerShape(14.dp),
        color = Color(NgTheme.colors.surfaceContainerLow),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            color = Color(NgTheme.colors.onSurface),
            fontSize = 13.sp,
            maxLines = 1,
        )
    }
}

@Composable
internal fun RssSourceTextDialog(
    title: String,
    initialValue: String = "",
    placeholder: String? = null,
    suggestions: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    Dialog(onDismissRequest = onDismiss) {
        NgDialog(
            title = title,
            variant = NgDialogVariant.CLASSIC_CONFIRMATION,
            actions = {
                NgDialogTextActionButton(stringResource(R.string.cancel), onDismiss, secondary = true)
                NgDialogTextActionButton(stringResource(R.string.ok), { onConfirm(value) })
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NgFormField(
                    label = title,
                    value = value,
                    onValueChange = { value = it },
                    placeholder = placeholder ?: title,
                    variant = NgFormFieldVariant.PLAIN_UNDERLINE,
                )
                if (suggestions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        suggestions.forEach { suggestion ->
                            SourceFilterChip(suggestion) { value = it }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RssSourceConfirmDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        NgDialog(
            title = title,
            variant = NgDialogVariant.CLASSIC_CONFIRMATION,
            actions = {
                NgDialogTextActionButton(stringResource(R.string.cancel), onDismiss, secondary = true)
                NgDialogTextActionButton(stringResource(R.string.ok), onConfirm)
            },
        ) {
            Text(
                text = message,
                color = Color(NgTheme.colors.onSurfaceVariant),
                fontSize = 15.sp,
                lineHeight = 21.sp,
            )
        }
    }
}

@Composable
internal fun RssSourceTypeDialog(
    selectedCount: Int,
    onDismiss: () -> Unit,
    onSelectType: (Int) -> Unit,
) {
    val options = listOf(
        0 to "网页",
        1 to "图片",
        2 to "视频",
    )
    Dialog(onDismissRequest = onDismiss) {
        NgDialog(
            title = stringResource(R.string.book_source_type_manage),
            variant = NgDialogVariant.CLASSIC_CONFIRMATION,
            actions = {
                NgDialogTextActionButton(stringResource(R.string.cancel), onDismiss, secondary = true)
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "将已选的 $selectedCount 个订阅源批量设置为：",
                    color = Color(NgTheme.colors.onSurfaceVariant),
                    fontSize = 13.sp,
                )
                options.forEach { (typeValue, label) ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectType(typeValue) },
                        shape = RoundedCornerShape(10.dp),
                        color = Color(NgTheme.colors.surfaceContainerLow),
                    ) {
                        Text(
                            text = label,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            color = Color(NgTheme.colors.onSurface),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}
