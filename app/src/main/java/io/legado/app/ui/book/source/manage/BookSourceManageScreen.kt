package io.legado.app.ui.book.source.manage

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.constant.BookSourceType
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.help.source.BookSourceDedupe
import io.legado.app.help.source.BookSourceDedupeMode
import io.legado.app.help.source.BookSourceDedupeNode
import io.legado.app.help.source.BookSourceReachability
import io.legado.app.help.source.BookSourceReachabilityStore
import io.legado.app.model.CheckSourceTaskState
import io.legado.app.model.CheckSourceTaskStatus
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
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

private const val ADD_JS_ITEM_ID = 0x56000001
private const val FILTER_TYPE_PARENT_ITEM_ID = 0x56000080
private const val FILTER_TYPE_TEXT_ITEM_ID = 0x56000081
private const val FILTER_TYPE_IMAGE_ITEM_ID = 0x56000082
private const val FILTER_TYPE_VIDEO_ITEM_ID = 0x56000083
private const val FILTER_TYPE_AUDIO_ITEM_ID = 0x56000084
private const val FILTER_TYPE_FILE_ITEM_ID = 0x56000085
private const val FILTER_STATUS_PARENT_ITEM_ID = 0x56000100
private const val FILTER_ALL_ITEM_ID = 0x56000101
private const val FILTER_GROUP_PARENT_ITEM_ID = 0x56000200
private const val DEDUPE_PARENT_ITEM_ID = 0x56000300
private const val DEDUPE_NONE_ITEM_ID = 0x56000301
private const val DEDUPE_URL_ITEM_ID = 0x56000302
private const val DEDUPE_NAME_ITEM_ID = 0x56000303
private const val GROUP_ITEM_ID_BASE = 0x56001000
private const val SORT_DIRECTION_ITEM_ID = 0x56003000
private const val GROUP_QUERY_PREFIX = "group:"
private const val TYPE_QUERY_PREFIX = "type:"

internal enum class BookSourceViewMode { LIST, GROUP }

internal sealed interface BookSourceManageAction {
    data object Back : BookSourceManageAction
    data object AddDeclarative : BookSourceManageAction
    data object AddJavaScript : BookSourceManageAction
    data object ImportLocal : BookSourceManageAction
    data object ImportOnline : BookSourceManageAction
    data object ImportQr : BookSourceManageAction
    data object ManageGroups : BookSourceManageAction
    data object ToggleSortDirection : BookSourceManageAction
    data object SelectAll : BookSourceManageAction
    data object ClearSelection : BookSourceManageAction
    data object InvertSelection : BookSourceManageAction
    data object EnableSelection : BookSourceManageAction
    data object DisableSelection : BookSourceManageAction
    data object ConfigureSelectionCapabilities : BookSourceManageAction
    data object ConfigureSelectionType : BookSourceManageAction
    data object AddSelectionToGroup : BookSourceManageAction
    data object ClearSelectionGroups : BookSourceManageAction
    data object AutoGroupSelection : BookSourceManageAction
    data object CheckSelection : BookSourceManageAction
    data object OpenCheckTask : BookSourceManageAction
    data object DismissCheckTask : BookSourceManageAction
    data object CompleteSelectionInterval : BookSourceManageAction
    data object TopSelection : BookSourceManageAction
    data object BottomSelection : BookSourceManageAction
    data object ExportOrShareSelection : BookSourceManageAction
    data object DeleteSelection : BookSourceManageAction
    data class QueryChanged(val query: String) : BookSourceManageAction
    data class ViewModeChanged(val mode: BookSourceViewMode) : BookSourceManageAction
    data class SortChanged(val sort: BookSourceSort) : BookSourceManageAction
    data class DedupeModeChanged(val mode: BookSourceDedupeMode) : BookSourceManageAction
    data class ToggleDedupeNode(val groupKey: String) : BookSourceManageAction
    data class SetDedupePrimary(val groupKey: String, val source: BookSourcePart) : BookSourceManageAction
    data object ToggleAllDedupe : BookSourceManageAction
    data class SelectionChanged(val source: BookSourcePart, val selected: Boolean) : BookSourceManageAction
    data class SectionSelectionChanged(val sources: List<BookSourcePart>, val selected: Boolean) : BookSourceManageAction
    data class ConfigureCapabilities(val source: BookSourcePart) : BookSourceManageAction
    data class Edit(val source: BookSourcePart) : BookSourceManageAction
    data class Login(val source: BookSourcePart) : BookSourceManageAction
    data class Search(val source: BookSourcePart) : BookSourceManageAction
    data class Debug(val source: BookSourcePart) : BookSourceManageAction
    data class Delete(val source: BookSourcePart) : BookSourceManageAction
    data class SwipeDelete(val source: BookSourcePart) : BookSourceManageAction
    data class Top(val source: BookSourcePart) : BookSourceManageAction
    data class Bottom(val source: BookSourcePart) : BookSourceManageAction
    data class Reorder(val sources: List<BookSourcePart>) : BookSourceManageAction
    data class ToggleSection(val key: String) : BookSourceManageAction
    data class DeleteSection(
        val groupName: String?,
        val title: String,
        val sources: List<BookSourcePart>,
    ) : BookSourceManageAction
}

@Composable
internal fun BookSourceManageScreen(
    sources: List<BookSourcePart>,
    groups: List<String>,
    query: String,
    selectedUrls: Set<String>,
    viewMode: BookSourceViewMode,
    sort: BookSourceSort,
    sortAscending: Boolean,
    expandedSections: Set<String>,
    dedupeMode: BookSourceDedupeMode,
    ruleScores: Map<String, Int>,
    preferredPrimaries: Map<String, String>,
    expandedDedupeKeys: Set<String>,
    checkTaskState: CheckSourceTaskState,
    onAction: (BookSourceManageAction) -> Unit,
) {
    val enabledFilter = stringResource(R.string.enabled)
    val disabledFilter = stringResource(R.string.disabled)
    val loginFilter = stringResource(R.string.need_login)
    val noGroupFilter = stringResource(R.string.no_group)
    val enabledExploreFilter = stringResource(R.string.enabled_explore)
    val disabledExploreFilter = stringResource(R.string.disabled_explore)
    val specialQueries = remember(
        enabledFilter,
        disabledFilter,
        loginFilter,
        noGroupFilter,
        enabledExploreFilter,
        disabledExploreFilter,
    ) {
        setOf(
            enabledFilter,
            disabledFilter,
            loginFilter,
            noGroupFilter,
            enabledExploreFilter,
            disabledExploreFilter,
        )
    }
    val searchQuery = query.takeUnless {
        it in specialQueries || it.startsWith(GROUP_QUERY_PREFIX) || it.startsWith(TYPE_QUERY_PREFIX)
    }.orEmpty()
    val dedupeTree = remember(sources, dedupeMode, ruleScores, preferredPrimaries) {
        if (dedupeMode == BookSourceDedupeMode.NONE) emptyList()
        else BookSourceDedupe.buildTree(sources, dedupeMode, ruleScores, preferredPrimaries)
            .map(BookSourceDedupeNode::toUiNode)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        BookSourceManageTopBar(
            query = searchQuery,
            activeQuery = query,
            groups = groups,
            sort = sort,
            sortAscending = sortAscending,
            viewMode = viewMode,
            dedupeMode = dedupeMode,
            onQueryChange = { onAction(BookSourceManageAction.QueryChanged(it)) },
            onBack = { onAction(BookSourceManageAction.Back) },
            onAction = onAction,
        )
        BookSourceManagePanel(
            sources = sources,
            query = query,
            selectedUrls = selectedUrls,
            viewMode = viewMode,
            sort = sort,
            expandedSections = expandedSections,
            dedupeMode = dedupeMode,
            dedupeTree = dedupeTree,
            ruleScores = ruleScores,
            preferredPrimaries = preferredPrimaries,
            expandedDedupeKeys = expandedDedupeKeys,
            onAction = onAction,
            modifier = Modifier.weight(1f),
        )
        if (checkTaskState.showManageEntry) {
            BookSourceCheckTaskEntry(
                state = checkTaskState,
                onOpen = { onAction(BookSourceManageAction.OpenCheckTask) },
                onDismiss = { onAction(BookSourceManageAction.DismissCheckTask) },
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
                dedupeEnabled = dedupeMode != BookSourceDedupeMode.NONE,
                dedupeTree = dedupeTree,
                expandedDedupeKeys = expandedDedupeKeys,
                keySelector = BookSourcePart::bookSourceUrl,
            )
        }
        val totalCount = selectableVisibleSources.size
        val selectAllState = remember(selectableVisibleSources, selectedUrls) {
            sourceSelectionStateOf(
                sources = selectableVisibleSources,
                selectedKeys = selectedUrls,
                keySelector = BookSourcePart::bookSourceUrl,
            )
        }
        val selectedSingleType = remember(sources, selectedUrls) {
            if (selectedUrls.isEmpty()) return@remember null
            var singleType: Int? = null
            for (source in sources) {
                if (source.bookSourceUrl !in selectedUrls) continue
                if (singleType == null) {
                    singleType = source.bookSourceType
                } else if (singleType != source.bookSourceType) {
                    return@remember null
                }
            }
            singleType
        }
        BookSourceManageBottomDock(
            selectedCount = selectedUrls.size,
            totalCount = totalCount,
            selectAllState = selectAllState,
            selectedSingleType = selectedSingleType,
            showDedupeExpandAll = dedupeMode != BookSourceDedupeMode.NONE,
            allDedupeExpanded = allDedupeExpanded,
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
            onAction = onAction,
        )
    }
}

@Composable
private fun BookSourceCheckTaskEntry(
    state: CheckSourceTaskState,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    val running = state.status == CheckSourceTaskStatus.RUNNING
    val text = if (running) {
        stringResource(
            R.string.book_source_check_manage_running,
            state.processedCount,
            state.totalCount,
            state.currentSourceName,
        )
    } else {
        stringResource(
            R.string.book_source_check_manage_completed,
            state.passedCount,
            state.failedCount,
            state.blockedCount,
        )
    }
    val actionText = stringResource(
        if (running) {
            R.string.book_source_check_return_to_task
        } else {
            R.string.book_source_check_view_results
        }
    )
    SourceCheckTaskEntryBanner(
        text = text,
        running = running,
        progressFraction = state.progressFraction,
        onOpen = onOpen,
        endPadding = 4.dp,
    ) {
        Text(
            text = actionText,
            color = Color(NgTheme.colors.primary),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        if (!running) {
            SourceCheckTaskDismissButton(onDismiss = onDismiss)
        } else {
            Spacer(Modifier.width(10.dp))
        }
    }
}

@Composable
private fun BookSourceManageTopBar(
    query: String,
    activeQuery: String,
    groups: List<String>,
    sort: BookSourceSort,
    sortAscending: Boolean,
    viewMode: BookSourceViewMode,
    dedupeMode: BookSourceDedupeMode,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onAction: (BookSourceManageAction) -> Unit,
) {
    val enabledFilter = stringResource(R.string.enabled)
    val disabledFilter = stringResource(R.string.disabled)
    val loginFilter = stringResource(R.string.need_login)
    val noGroupFilter = stringResource(R.string.no_group)
    val enabledExploreFilter = stringResource(R.string.enabled_explore)
    val disabledExploreFilter = stringResource(R.string.disabled_explore)
    val statusFilterQueries = remember(
        enabledFilter,
        disabledFilter,
        loginFilter,
        enabledExploreFilter,
        disabledExploreFilter,
    ) {
        setOf(
            enabledFilter,
            disabledFilter,
            loginFilter,
            enabledExploreFilter,
            disabledExploreFilter,
        )
    }
    val filterItems = remember(
        groups,
        activeQuery,
        enabledFilter,
        disabledFilter,
        loginFilter,
        noGroupFilter,
        enabledExploreFilter,
        disabledExploreFilter,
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
                        FILTER_TYPE_TEXT_ITEM_ID,
                        R.string.book_source_filter_type_text,
                        R.drawable.ic_ai_capability_text,
                        checked = activeQuery == "$TYPE_QUERY_PREFIX${BookSourceType.default}",
                    ),
                    NgExpandableActionMenuItem(
                        FILTER_TYPE_IMAGE_ITEM_ID,
                        R.string.book_source_filter_type_image,
                        R.drawable.ic_image,
                        checked = activeQuery == "$TYPE_QUERY_PREFIX${BookSourceType.image}",
                    ),
                    NgExpandableActionMenuItem(
                        FILTER_TYPE_VIDEO_ITEM_ID,
                        R.string.book_source_filter_type_video,
                        R.drawable.ic_ai_capability_video,
                        checked = activeQuery == "$TYPE_QUERY_PREFIX${BookSourceType.video}",
                    ),
                    NgExpandableActionMenuItem(
                        FILTER_TYPE_AUDIO_ITEM_ID,
                        R.string.book_source_filter_type_audio,
                        R.drawable.ic_tts_headphones,
                        checked = activeQuery == "$TYPE_QUERY_PREFIX${BookSourceType.audio}",
                    ),
                    NgExpandableActionMenuItem(
                        FILTER_TYPE_FILE_ITEM_ID,
                        R.string.book_source_filter_type_file,
                        R.drawable.ic_folder_open,
                        checked = activeQuery == "$TYPE_QUERY_PREFIX${BookSourceType.file}",
                    ),
                ),
            ),
            NgExpandableActionMenuItem(
                FILTER_STATUS_PARENT_ITEM_ID,
                R.string.book_source_filter_status,
                R.drawable.ic_check_circle_outline,
                children = listOf(
                    NgExpandableActionMenuItem(R.id.menu_enabled_group, R.string.enabled, R.drawable.ic_check, checked = activeQuery == enabledFilter),
                    NgExpandableActionMenuItem(R.id.menu_disabled_group, R.string.disabled, R.drawable.ic_block_outline, checked = activeQuery == disabledFilter),
                    NgExpandableActionMenuItem(R.id.menu_group_login, R.string.need_login, R.drawable.ic_lock_outline, checked = activeQuery == loginFilter),
                    NgExpandableActionMenuItem(R.id.menu_enabled_explore_group, R.string.enabled_explore, R.drawable.ic_bottom_explore_e, checked = activeQuery == enabledExploreFilter),
                    NgExpandableActionMenuItem(R.id.menu_disabled_explore_group, R.string.disabled_explore, R.drawable.ic_bottom_explore_e, checked = activeQuery == disabledExploreFilter),
                ),
            ),
            NgExpandableActionMenuItem(
                FILTER_GROUP_PARENT_ITEM_ID,
                R.string.book_source_filter_group,
                R.drawable.ic_groups,
                children = buildList {
                    add(
                        NgExpandableActionMenuItem(
                            R.id.menu_group_null,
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
                                checked = activeQuery == "$GROUP_QUERY_PREFIX$group",
                            )
                        )
                    }
                },
            ),
        )
    }
    val sortItems = remember(sort, sortAscending) {
        listOf(
            NgExpandableActionMenuItem(SORT_DIRECTION_ITEM_ID, R.string.sort_desc, R.drawable.ic_swap_vert, checked = !sortAscending),
            NgExpandableActionMenuItem(R.id.menu_sort_manual, R.string.sort_manual, R.drawable.ic_drag_handle, checked = sort == BookSourceSort.Default),
            NgExpandableActionMenuItem(R.id.menu_sort_auto, R.string.sort_auto, R.drawable.ic_sort, checked = sort == BookSourceSort.Weight),
            NgExpandableActionMenuItem(R.id.menu_sort_name, R.string.sort_by_name, R.drawable.ic_sort, checked = sort == BookSourceSort.Name),
            NgExpandableActionMenuItem(R.id.menu_sort_url, R.string.sort_by_url, R.drawable.ic_web_outline, checked = sort == BookSourceSort.Url),
            NgExpandableActionMenuItem(R.id.menu_sort_time, R.string.sort_by_lastUpdateTime, R.drawable.ic_history, checked = sort == BookSourceSort.Update),
            NgExpandableActionMenuItem(R.id.menu_sort_respondTime, R.string.sort_by_respondTime, R.drawable.ic_network_check, checked = sort == BookSourceSort.Respond),
            NgExpandableActionMenuItem(R.id.menu_sort_enable, R.string.is_enabled, R.drawable.ic_check_circle_outline, checked = sort == BookSourceSort.Enable),
        )
    }
    val dedupeItems = remember(dedupeMode) {
        listOf(
            NgExpandableActionMenuItem(
                DEDUPE_NONE_ITEM_ID,
                R.string.book_source_dedupe_none,
                R.drawable.ic_clear,
                checked = dedupeMode == BookSourceDedupeMode.NONE,
            ),
            NgExpandableActionMenuItem(
                DEDUPE_URL_ITEM_ID,
                R.string.book_source_dedupe_url,
                R.drawable.ic_web_outline,
                checked = dedupeMode == BookSourceDedupeMode.BY_URL,
            ),
            NgExpandableActionMenuItem(
                DEDUPE_NAME_ITEM_ID,
                R.string.book_source_dedupe_name,
                R.drawable.ic_sort,
                checked = dedupeMode == BookSourceDedupeMode.BY_NAME,
            ),
        )
    }
    val mainMenuItems = remember(sortItems, dedupeItems) {
        listOf(
            NgExpandableActionMenuItem(
                R.id.menu_add_book_source,
                R.string.add_book_source,
                R.drawable.ic_add,
            ),
            NgExpandableActionMenuItem(
                ADD_JS_ITEM_ID,
                R.string.book_source_add_javascript,
                R.drawable.ic_code,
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
        )
    }
    val filterDefaultExpandedItemIds = remember(
        activeQuery,
        noGroupFilter,
        statusFilterQueries,
    ) {
        when {
            activeQuery.startsWith(TYPE_QUERY_PREFIX) -> setOf(FILTER_TYPE_PARENT_ITEM_ID)
            activeQuery in statusFilterQueries -> setOf(FILTER_STATUS_PARENT_ITEM_ID)
            activeQuery == noGroupFilter || activeQuery.startsWith(GROUP_QUERY_PREFIX) -> {
                setOf(FILTER_GROUP_PARENT_ITEM_ID)
            }
            else -> emptySet()
        }
    }
    val filterActive = activeQuery in statusFilterQueries ||
        activeQuery == noGroupFilter ||
        activeQuery.startsWith(GROUP_QUERY_PREFIX) ||
        activeQuery.startsWith(TYPE_QUERY_PREFIX)
    val nextViewMode = when (viewMode) {
        BookSourceViewMode.LIST -> BookSourceViewMode.GROUP
        BookSourceViewMode.GROUP -> BookSourceViewMode.LIST
    }

    SourceManageTopBar(
        query = query,
        searchHint = stringResource(R.string.search_book_source),
        filterActive = filterActive,
        filterItems = filterItems,
        filterDefaultExpandedItemIds = filterDefaultExpandedItemIds,
        isGroupView = viewMode == BookSourceViewMode.GROUP,
        mainMenuActive = dedupeMode != BookSourceDedupeMode.NONE,
        mainMenuItems = mainMenuItems,
        mainMenuDefaultExpandedItemIds = if (dedupeMode != BookSourceDedupeMode.NONE) {
            setOf(DEDUPE_PARENT_ITEM_ID)
        } else {
            emptySet()
        },
        onBack = onBack,
        onQueryChange = onQueryChange,
        onFilterItemClick = { item ->
            when (item.itemId) {
                FILTER_ALL_ITEM_ID -> onAction(BookSourceManageAction.QueryChanged(""))
                FILTER_TYPE_TEXT_ITEM_ID -> onAction(BookSourceManageAction.QueryChanged("$TYPE_QUERY_PREFIX${BookSourceType.default}"))
                FILTER_TYPE_IMAGE_ITEM_ID -> onAction(BookSourceManageAction.QueryChanged("$TYPE_QUERY_PREFIX${BookSourceType.image}"))
                FILTER_TYPE_VIDEO_ITEM_ID -> onAction(BookSourceManageAction.QueryChanged("$TYPE_QUERY_PREFIX${BookSourceType.video}"))
                FILTER_TYPE_AUDIO_ITEM_ID -> onAction(BookSourceManageAction.QueryChanged("$TYPE_QUERY_PREFIX${BookSourceType.audio}"))
                FILTER_TYPE_FILE_ITEM_ID -> onAction(BookSourceManageAction.QueryChanged("$TYPE_QUERY_PREFIX${BookSourceType.file}"))
                R.id.menu_enabled_group -> onAction(BookSourceManageAction.QueryChanged(enabledFilter))
                R.id.menu_disabled_group -> onAction(BookSourceManageAction.QueryChanged(disabledFilter))
                R.id.menu_group_login -> onAction(BookSourceManageAction.QueryChanged(loginFilter))
                R.id.menu_group_null -> onAction(BookSourceManageAction.QueryChanged(noGroupFilter))
                R.id.menu_enabled_explore_group -> onAction(BookSourceManageAction.QueryChanged(enabledExploreFilter))
                R.id.menu_disabled_explore_group -> onAction(BookSourceManageAction.QueryChanged(disabledExploreFilter))
                else -> groups.getOrNull(item.itemId - GROUP_ITEM_ID_BASE)?.let {
                    onAction(BookSourceManageAction.QueryChanged("$GROUP_QUERY_PREFIX$it"))
                }
            }
        },
        onToggleViewMode = { onAction(BookSourceManageAction.ViewModeChanged(nextViewMode)) },
        onMainMenuItemClick = { item ->
            when (item.itemId) {
                R.id.menu_add_book_source -> onAction(BookSourceManageAction.AddDeclarative)
                ADD_JS_ITEM_ID -> onAction(BookSourceManageAction.AddJavaScript)
                R.id.menu_import_local -> onAction(BookSourceManageAction.ImportLocal)
                R.id.menu_import_onLine -> onAction(BookSourceManageAction.ImportOnline)
                R.id.menu_import_qr -> onAction(BookSourceManageAction.ImportQr)
                SORT_DIRECTION_ITEM_ID -> onAction(BookSourceManageAction.ToggleSortDirection)
                R.id.menu_sort_manual -> onAction(BookSourceManageAction.SortChanged(BookSourceSort.Default))
                R.id.menu_sort_auto -> onAction(BookSourceManageAction.SortChanged(BookSourceSort.Weight))
                R.id.menu_sort_name -> onAction(BookSourceManageAction.SortChanged(BookSourceSort.Name))
                R.id.menu_sort_url -> onAction(BookSourceManageAction.SortChanged(BookSourceSort.Url))
                R.id.menu_sort_time -> onAction(BookSourceManageAction.SortChanged(BookSourceSort.Update))
                R.id.menu_sort_respondTime -> onAction(BookSourceManageAction.SortChanged(BookSourceSort.Respond))
                R.id.menu_sort_enable -> onAction(BookSourceManageAction.SortChanged(BookSourceSort.Enable))
                R.id.menu_group_manage -> onAction(BookSourceManageAction.ManageGroups)
                DEDUPE_NONE_ITEM_ID -> onAction(BookSourceManageAction.DedupeModeChanged(BookSourceDedupeMode.NONE))
                DEDUPE_URL_ITEM_ID -> onAction(BookSourceManageAction.DedupeModeChanged(BookSourceDedupeMode.BY_URL))
                DEDUPE_NAME_ITEM_ID -> onAction(BookSourceManageAction.DedupeModeChanged(BookSourceDedupeMode.BY_NAME))
            }
        },
    )
}

@Composable
private fun BookSourceManagePanel(
    sources: List<BookSourcePart>,
    query: String,
    selectedUrls: Set<String>,
    viewMode: BookSourceViewMode,
    sort: BookSourceSort,
    expandedSections: Set<String>,
    dedupeMode: BookSourceDedupeMode,
    dedupeTree: List<SourceDedupeUiNode<BookSourcePart>>,
    ruleScores: Map<String, Int>,
    preferredPrimaries: Map<String, String>,
    expandedDedupeKeys: Set<String>,
    onAction: (BookSourceManageAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val noGroup = stringResource(R.string.no_group)
    SourceManagePanelContainer(
        isEmpty = sources.isEmpty(),
        isGroupView = viewMode == BookSourceViewMode.GROUP,
        modifier = modifier,
        groupContent = {
            val sections = remember(sources, noGroup) {
                buildSourceSections(
                    sources = sources,
                    noGroupTitle = noGroup,
                    groupSelector = BookSourcePart::bookSourceGroup,
                    keySelector = BookSourcePart::bookSourceUrl,
                )
            }
            SourceGroupedList(
                sections = sections,
                selectedKeys = selectedUrls,
                expandedSections = expandedSections,
                dedupeEnabled = dedupeMode != BookSourceDedupeMode.NONE,
                expandedDedupeKeys = expandedDedupeKeys,
                keySelector = BookSourcePart::bookSourceUrl,
                isNormalSection = String::isNormalSourceSection,
                buildSectionDedupeTree = { sectionSources ->
                    BookSourceDedupe.buildTree(
                        sectionSources,
                        dedupeMode,
                        ruleScores,
                        preferredPrimaries,
                    ).map(BookSourceDedupeNode::toUiNode)
                },
                onToggleSection = { onAction(BookSourceManageAction.ToggleSection(it)) },
                onDeleteSection = { section ->
                    onAction(
                        BookSourceManageAction.DeleteSection(
                            groupName = section.key
                                .removePrefix(GROUP_QUERY_PREFIX)
                                .takeIf(String::isNotBlank),
                            title = section.title,
                            sources = section.sources,
                        )
                    )
                },
                onSectionSelectionChange = { sectionSources, selected ->
                    onAction(BookSourceManageAction.SectionSelectionChanged(sectionSources, selected))
                },
                onToggleDedupeNode = { onAction(BookSourceManageAction.ToggleDedupeNode(it)) },
                onSetDedupePrimary = { groupKey, source ->
                    onAction(BookSourceManageAction.SetDedupePrimary(groupKey, source))
                },
            ) { source, slotState ->
                BookSourceManageRow(source = source, slotState = slotState, onAction = onAction)
            }
        },
        listContent = {
            if (dedupeMode == BookSourceDedupeMode.NONE) {
                SourceFlatReorderableList(
                    sources = sources,
                    selectedKeys = selectedUrls,
                    canReorder = query.isBlank() &&
                        viewMode == BookSourceViewMode.LIST &&
                        sort == BookSourceSort.Default,
                    keySelector = BookSourcePart::bookSourceUrl,
                    onSelectionChange = { source, selected ->
                        onAction(BookSourceManageAction.SelectionChanged(source, selected))
                    },
                    onReorder = { onAction(BookSourceManageAction.Reorder(it)) },
                    slideAreaEnd = 32.dp,
                ) { source, slotState ->
                    BookSourceManageRow(source = source, slotState = slotState, onAction = onAction)
                }
            } else {
                SourceDedupeTreeList(
                    nodes = dedupeTree,
                    selectedKeys = selectedUrls,
                    expandedDedupeKeys = expandedDedupeKeys,
                    keySelector = BookSourcePart::bookSourceUrl,
                    onSelectionChange = { source, selected ->
                        onAction(BookSourceManageAction.SelectionChanged(source, selected))
                    },
                    onSectionSelectionChange = { sectionSources, selected ->
                        onAction(BookSourceManageAction.SectionSelectionChanged(sectionSources, selected))
                    },
                    onToggleDedupeNode = { onAction(BookSourceManageAction.ToggleDedupeNode(it)) },
                    onSetDedupePrimary = { groupKey, source ->
                        onAction(BookSourceManageAction.SetDedupePrimary(groupKey, source))
                    },
                    slideAreaEnd = 60.dp,
                    duplicateRowBackground = Color(NgTheme.colors.surfaceContainerLow).copy(alpha = 0.55f),
                ) { source, slotState ->
                    BookSourceManageRow(source = source, slotState = slotState, onAction = onAction)
                }
            }
        },
    )
}

@Composable
private fun BookSourceManageRow(
    source: BookSourcePart,
    slotState: SourceManageRowSlotState,
    onAction: (BookSourceManageAction) -> Unit,
) {
    val reachabilityMap by BookSourceReachabilityStore.statusFlow.collectAsState()
    val reachability = when (BookSourceReachabilityStore.resolve(source, reachabilityMap)) {
        BookSourceReachability.REACHABLE -> SourceReachabilityState.REACHABLE
        BookSourceReachability.UNREACHABLE -> SourceReachabilityState.UNREACHABLE
        BookSourceReachability.UNKNOWN -> SourceReachabilityState.UNKNOWN
    }
    SourceManageRowSkeleton(
        sourceKey = source.bookSourceUrl,
        title = source.bookSourceName,
        enabled = source.enabled,
        slotState = slotState,
        reachability = reachability,
        menuItems = sourceMenuItems(source, slotState.manualSort),
        onSelectionChange = { onAction(BookSourceManageAction.SelectionChanged(source, it)) },
        onClick = { onAction(BookSourceManageAction.Edit(source)) },
        onSwipeDelete = { onAction(BookSourceManageAction.SwipeDelete(source)) },
        onMenuItemClick = { item ->
            onAction(
                when (item.itemId) {
                    R.id.menu_top -> BookSourceManageAction.Top(source)
                    R.id.menu_bottom -> BookSourceManageAction.Bottom(source)
                    R.id.menu_login -> BookSourceManageAction.Login(source)
                    R.id.menu_search -> BookSourceManageAction.Search(source)
                    else -> BookSourceManageAction.Debug(source)
                }
            )
        },
        tagsContent = {
            source.formatTagLabel()?.let { labelRes ->
                SourceMiniTag(
                    text = stringResource(labelRes),
                    containerColor = Color(NgTheme.colors.primaryContainer),
                    contentColor = Color(NgTheme.colors.primary),
                )
            }
            SourceMiniTag(
                text = stringResource(source.typeTagLabel()),
                containerColor = Color(NgTheme.colors.primaryContainer),
                contentColor = Color(NgTheme.colors.primary),
            )
            if (source.hasSearchUrl) {
                SourceMiniTag(
                    text = stringResource(R.string.book_source_capability_search_short),
                    containerColor = colorResource(
                        if (source.enabled) R.color.ng_success_container else R.color.ng_error_container
                    ),
                    contentColor = colorResource(
                        if (source.enabled) R.color.ng_success else R.color.ng_error
                    ),
                )
            }
            if (source.hasExploreUrl) {
                SourceMiniTag(
                    text = stringResource(R.string.book_source_capability_explore_short),
                    containerColor = colorResource(
                        if (source.enabledExplore) R.color.ng_info_container else R.color.ng_error_container
                    ),
                    contentColor = colorResource(
                        if (source.enabledExplore) R.color.ng_info else R.color.ng_error
                    ),
                )
            }
        },
    )
}

@Composable
private fun sourceMenuItems(
    source: BookSourcePart,
    manualSort: Boolean,
): List<NgExpandableActionMenuItem> = buildList {
    if (source.hasSearchUrl) {
        add(NgExpandableActionMenuItem(R.id.menu_search, R.string.search, R.drawable.ic_search))
    }
    add(NgExpandableActionMenuItem(R.id.menu_debug_source, R.string.debug, R.drawable.ic_bug_report))
    if (source.hasLoginUrl) {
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
}

private fun BookSourceDedupeNode.toUiNode(): SourceDedupeUiNode<BookSourcePart> =
    SourceDedupeUiNode(
        groupKey = groupKey,
        primary = primary,
        allSources = allSources,
    )

private fun BookSourcePart.formatTagLabel(): Int? =
    R.string.book_source_format_js.takeIf { hasJs }

private fun BookSourcePart.typeTagLabel(): Int = when (bookSourceType) {
    BookSourceType.image -> R.string.book_source_tag_type_image
    BookSourceType.audio -> R.string.book_source_tag_type_audio
    BookSourceType.file -> R.string.book_source_tag_type_file
    BookSourceType.video -> R.string.book_source_tag_type_video
    else -> R.string.book_source_tag_type_text
}

private fun String.isNormalSourceSection(): Boolean {
    if (this == "校验超时" || this == "源名称获取失败" || this == "非HTTP源地址") return false
    return listOf("失效", "异常", "错误", "无效", "规则为空").none(::contains)
}
