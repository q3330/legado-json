package io.legado.app.ui.book.source.manage

import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.ComposeActivityBinding
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.constant.AppPattern
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.help.config.AppConfig
import io.legado.app.help.source.BookSourceDedupe
import io.legado.app.help.source.BookSourceDedupeMode
import io.legado.app.model.CheckSource
import io.legado.app.model.CheckSourceTaskStatus
import io.legado.app.model.CheckSourceTaskStore
import io.legado.app.ui.association.ImportBookSourceDialog
import io.legado.app.ui.book.manage.BookSourceExportSheet
import io.legado.app.ui.book.manage.BookSourceUploadDialog
import io.legado.app.ui.book.manage.SourceExportProgressDialog
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.book.source.debug.BookSourceDebugActivity
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.source.edit.JsSourceEditActivity
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.ui.rss.source.manage.RssSourceTextDialog
import io.legado.app.utils.ACache
import io.legado.app.utils.CreateFileContract
import io.legado.app.utils.SelectFileContract
import io.legado.app.utils.cnCompare
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.launch
import io.legado.app.utils.share
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.startActivity
import io.legado.app.utils.takePersistableReadPermission
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private enum class BookSourceInputRequest { IMPORT_ONLINE }

private data class BookSourceSectionDeleteRequest(
    val groupName: String?,
    val title: String,
    val sources: List<BookSourcePart>,
)

private data class BookSourceDeleteConfirmRequest(
    val sources: List<BookSourcePart>,
    val itemName: String? = null,
)

private data class BookSourceAutoGroupRequest(
    val sources: List<BookSourcePart>,
)

/**
 * 书源管理的 Compose 宿主。声明式规则源与单文件 JavaScript 源共用筛选、分组和批量管理。
 */
class BookSourceActivity :
    VMBaseActivity<ComposeActivityBinding, BookSourceViewModel>() {

    companion object {
        const val EXTRA_OPEN_GROUP_VIEW = "openGroupView"
    }

    override val binding by viewBinding(ComposeActivityBinding::inflate)
    override val viewModel by viewModels<BookSourceViewModel>()

    private val importRecordKey = "bookSourceRecordKey"
    private var sources by mutableStateOf<List<BookSourcePart>>(
        emptyList(),
        referentialEqualityPolicy(),
    )
    private var groups by mutableStateOf<List<String>>(emptyList())
    private var query by mutableStateOf("")
    private var selectedUrls by mutableStateOf<Set<String>>(emptySet())
    private var viewMode by mutableStateOf(BookSourceViewMode.LIST)
    private var sort by mutableStateOf(BookSourceSort.Default)
    private var sortAscending by mutableStateOf(true)
    private var expandedSections by mutableStateOf<Set<String>>(emptySet())
    private var dedupeMode by mutableStateOf(
        BookSourceDedupeMode.from(AppConfig.bookSourceDedupeMode)
    )
    private var ruleScores by mutableStateOf(BookSourceDedupe.getCachedRuleScores())
    private var preferredPrimaries by mutableStateOf(
        BookSourceDedupe.loadPreferredPrimaries(BookSourceDedupeMode.from(AppConfig.bookSourceDedupeMode))
    )
    private var expandedDedupeKeys by mutableStateOf<Set<String>>(emptySet())
    private var inputRequest by mutableStateOf<BookSourceInputRequest?>(null)
    private var deleteConfirmRequest by mutableStateOf<BookSourceDeleteConfirmRequest?>(null)
    private var sectionDeleteRequest by mutableStateOf<BookSourceSectionDeleteRequest?>(null)
    private var autoGroupRequest by mutableStateOf<BookSourceAutoGroupRequest?>(null)
    private var clearGroupsRequest by mutableStateOf<List<BookSourcePart>?>(null)
    private var switchRequest by mutableStateOf<BookSourcePart?>(null)
    private var selectionCapabilityRequest by mutableStateOf<List<BookSourcePart>?>(null)
    private var selectionTypeRequest by mutableStateOf<List<BookSourcePart>?>(null)
    private var checkRequest by mutableStateOf<List<BookSourcePart>?>(null)
    private var sourceFlowJob: Job? = null
    private var ruleScoresJob: Job? = null
    private var hasCompletedInitialCreate = false

    private val editSourceResult = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val origin = result.data?.getStringExtra("origin")
        val oldOrigin = result.data?.getStringExtra("oldOrigin")
        if (origin.isNullOrBlank()) {
            updateSourceFlow(query)
            return@registerForActivityResult
        }
        lifecycleScope.launch(IO) {
            val updatedPart = appDb.bookSourceDao.getBookSourcePart(origin)
            val latestGroups = appDb.bookSourceDao.allGroups()
            withContext(Main) {
                groups = latestGroups
                if (updatedPart != null) {
                    val patched = sources.toMutableList()
                    if (!oldOrigin.isNullOrBlank() && oldOrigin != origin) {
                        patched.removeAll { it.bookSourceUrl == oldOrigin }
                    }
                    val index = patched.indexOfFirst { it.bookSourceUrl == origin }
                    if (index >= 0) {
                        patched[index] = updatedPart
                    } else {
                        patched.add(0, updatedPart)
                    }
                    sources = sortSources(patched.filter(::matchesCurrentQuery))
                }
                refreshRuleScores()
                updateSourceFlow(query)
            }
        }
    }

    private val qrResult = registerForActivityResult(QrCodeResult()) {
        it ?: return@registerForActivityResult
        showDialogFragment(ImportBookSourceDialog(it))
    }
    private val importDoc = registerForActivityResult(SelectFileContract()) { uri ->
        uri?.let {
            it.takePersistableReadPermission()
            showDialogFragment(ImportBookSourceDialog(uri.toString()))
        }
    }
    private var pendingLocalExportSelection: List<BookSourcePart>? = null

    private val exportResult = registerForActivityResult(CreateFileContract()) { result ->
        val pending = pendingLocalExportSelection
        pendingLocalExportSelection = null
        val targetUri = result.uri ?: return@registerForActivityResult
        if (!pending.isNullOrEmpty()) {
            viewModel.exportSelectionToUri(targetUri, pending) {
                toastOnUi(R.string.export_success)
            }
        } else {
            result.save(
                owner = this,
                context = this,
                onStart = { viewModel.setWritingExternalFile(true) },
                onFinally = { viewModel.setWritingExternalFile(false) },
            ) {
                toastOnUi(R.string.export_success)
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        applyNavigationIntent(intent, refreshSources = false)
        binding.composeView.setContent {
            NgAppTheme {
                val checkTaskState by CheckSourceTaskStore.state.collectAsState()
                val exportProgressState by viewModel.exportProgressState.collectAsState()
                androidx.compose.foundation.layout.Box(
                    modifier = androidx.compose.ui.Modifier.fillMaxSize()
                ) {
                    BookSourceManageScreen(
                        sources = sources,
                        groups = groups,
                        query = query,
                        selectedUrls = selectedUrls,
                        viewMode = viewMode,
                        sort = sort,
                        sortAscending = sortAscending,
                        expandedSections = expandedSections,
                        dedupeMode = dedupeMode,
                        ruleScores = ruleScores,
                        preferredPrimaries = preferredPrimaries,
                        expandedDedupeKeys = expandedDedupeKeys,
                        checkTaskState = checkTaskState,
                        onAction = ::handleAction,
                    )
                    io.legado.app.ui.config.AiFloatingStatusCapsule(
                        modifier = androidx.compose.ui.Modifier
                            .align(androidx.compose.ui.Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 78.dp)
                    )
                }
                inputRequest?.let { request ->
                    RssSourceTextDialog(
                        title = getString(R.string.import_on_line),
                        placeholder = "URL",
                        suggestions = importHistory(),
                        onDismiss = { inputRequest = null },
                        onConfirm = { handleInput(request, it) },
                    )
                }
                deleteConfirmRequest?.let { request ->
                    BookSourceDeleteConfirmDialog(
                        itemName = request.itemName,
                        onDismiss = { deleteConfirmRequest = null },
                        onConfirm = {
                            val deletingAll = selectedUrls.size >= sources.size && request.sources.size >= sources.size
                            viewModel.del(request.sources)
                            if (deletingAll) {
                                selectedUrls = emptySet()
                                sources = emptyList()
                            } else {
                                val removed = request.sources.mapTo(HashSet(request.sources.size), BookSourcePart::bookSourceUrl)
                                updateSourcesOptimistically { list ->
                                    list.filterNot { it.bookSourceUrl in removed }
                                }
                                selectedUrls = selectedUrls - removed
                            }
                            deleteConfirmRequest = null
                        },
                    )
                }
                sectionDeleteRequest?.let { request ->
                    BookSourceSectionDeleteDialog(
                        title = request.title,
                        groupName = request.groupName,
                        sourceCount = request.sources.size,
                        onDismiss = { sectionDeleteRequest = null },
                        onConfirm = { mode ->
                            when (mode) {
                                BookSourceSectionDeleteMode.GROUP_ONLY -> {
                                    val grp = request.groupName
                                    if (!grp.isNullOrBlank()) {
                                        updateSourcesOptimistically { list ->
                                            list.map { it.copy().apply { removeGroup(grp) } }
                                        }
                                        viewModel.delGroup(grp)
                                    }
                                }
                                BookSourceSectionDeleteMode.GROUP_AND_SOURCES -> {
                                    val removed = request.sources
                                        .map(BookSourcePart::bookSourceUrl)
                                        .toSet()
                                    updateSourcesOptimistically { list ->
                                        list.filterNot { it.bookSourceUrl in removed }
                                    }
                                    request.groupName?.let(viewModel::delGroupAndSources)
                                        ?: viewModel.del(request.sources)
                                    selectedUrls = selectedUrls - removed
                                }
                            }
                            sectionDeleteRequest = null
                        },
                    )
                }
                autoGroupRequest?.let { request ->
                    BookSourceAutoGroupDialog(
                        onDismiss = { autoGroupRequest = null },
                        onConfirm = { selectedRuleTypes ->
                            viewModel.selectionAutoGroup(request.sources, selectedRuleTypes)
                            autoGroupRequest = null
                        },
                    )
                }
                clearGroupsRequest?.let { request ->
                    BookSourceClearGroupsDialog(
                        sourceCount = request.size,
                        onDismiss = { clearGroupsRequest = null },
                        onConfirm = {
                            val targetUrls = request.mapTo(hashSetOf(), BookSourcePart::bookSourceUrl)
                            updateSourcesOptimistically { list ->
                                list.map {
                                    if (it.bookSourceUrl in targetUrls) it.copy(bookSourceGroup = null) else it
                                }
                            }
                            viewModel.selectionClearGroups(request)
                            clearGroupsRequest = null
                        },
                    )
                }
                switchRequest?.let { source ->
                    BookSourceSwitchDialog(
                        source = source,
                        onDismiss = { switchRequest = null },
                        onConfirm = { searchEnabled, exploreEnabled ->
                            updateSourcesOptimistically { list ->
                                list.map {
                                    if (it.bookSourceUrl == source.bookSourceUrl) {
                                        it.copy(
                                            enabled = searchEnabled && it.hasSearchUrl,
                                            enabledExplore = exploreEnabled && it.hasExploreUrl,
                                        )
                                    } else {
                                        it
                                    }
                                }
                            }
                            viewModel.updateSourceSwitches(
                                source = source,
                                searchEnabled = searchEnabled,
                                exploreEnabled = exploreEnabled,
                            )
                            switchRequest = null
                        },
                    )
                }
                selectionCapabilityRequest?.let { selection ->
                    BookSourceSelectionCapabilityDialog(
                        sources = selection,
                        onDismiss = { selectionCapabilityRequest = null },
                        onConfirm = { searchEnabled, exploreEnabled ->
                            val targetUrls = selection.mapTo(hashSetOf(), BookSourcePart::bookSourceUrl)
                            updateSourcesOptimistically { list ->
                                list.map {
                                    if (it.bookSourceUrl in targetUrls) {
                                        it.copy(
                                            enabled = (searchEnabled ?: it.enabled) && it.hasSearchUrl,
                                            enabledExplore = (exploreEnabled ?: it.enabledExplore) && it.hasExploreUrl,
                                        )
                                    } else {
                                        it
                                    }
                                }
                            }
                            viewModel.updateSelectionCapabilities(
                                sources = selection,
                                searchEnabled = searchEnabled,
                                exploreEnabled = exploreEnabled,
                            )
                            selectionCapabilityRequest = null
                        },
                    )
                }
                selectionTypeRequest?.let { selection ->
                    BookSourceSelectionTypeDialog(
                        sources = selection,
                        onDismiss = { selectionTypeRequest = null },
                        onSelectType = { bookSourceType ->
                            val targetUrls = selection.mapTo(hashSetOf(), BookSourcePart::bookSourceUrl)
                            updateSourcesOptimistically { list ->
                                list.map {
                                    if (it.bookSourceUrl in targetUrls) it.copy(bookSourceType = bookSourceType) else it
                                }
                            }
                            viewModel.updateSelectionType(selection, bookSourceType)
                            selectionTypeRequest = null
                        },
                    )
                }
                checkRequest?.let { selection ->
                    val targetType = remember(selection) {
                        if (selection.isEmpty()) null
                        else {
                            val firstType = selection.first().bookSourceType
                            if (selection.all { it.bookSourceType == firstType }) firstType else null
                        }
                    }
                    BookSourceCheckDialog(
                        targetType = targetType,
                        onDismiss = { checkRequest = null },
                        onConfirm = { result ->
                            startCheckSource(selection, result)
                            checkRequest = null
                        },
                    )
                }
                exportProgressState?.let { progress ->
                    SourceExportProgressDialog(
                        state = progress,
                        onCancel = if (progress.indeterminate) null else viewModel::cancelExport,
                    )
                }
            }
        }
        lifecycleScope.launch {
            appDb.bookSourceDao.flowGroups().conflate().collect { groups = it }
        }
        refreshRuleScores()
        updateSourceFlow()
    }

    override fun onResume() {
        super.onResume()
        if (hasCompletedInitialCreate) {
            if (sourceFlowJob?.isActive != true) {
                updateSourceFlow(query)
            }
            if (dedupeMode != BookSourceDedupeMode.NONE && ruleScores.isEmpty() && ruleScoresJob?.isActive != true) {
                refreshRuleScores()
            }
        } else {
            hasCompletedInitialCreate = true
        }
    }

    private fun updateSourcesOptimistically(transform: (List<BookSourcePart>) -> List<BookSourcePart>) {
        val updated = sortSources(transform(sources).filter(::matchesCurrentQuery))
        sources = updated
        selectedUrls = selectedUrls.intersect(updated.mapTo(hashSetOf(), BookSourcePart::bookSourceUrl))
    }

    private fun matchesCurrentQuery(source: BookSourcePart): Boolean {
        val searchKey = query
        return when {
            searchKey.isBlank() -> true
            searchKey == getString(R.string.enabled) -> source.enabled
            searchKey == getString(R.string.disabled) -> !source.enabled
            searchKey == getString(R.string.need_login) -> source.hasLoginUrl
            searchKey == getString(R.string.no_group) -> {
                source.bookSourceGroup.isNullOrBlank() || source.bookSourceGroup?.contains("未分组") == true
            }
            searchKey == getString(R.string.enabled_explore) -> source.enabledExplore
            searchKey == getString(R.string.disabled_explore) -> !source.enabledExplore
            searchKey.startsWith("group:") -> {
                val group = searchKey.substringAfter("group:")
                source.bookSourceGroup?.splitNotBlank(AppPattern.splitGroupRegex)?.contains(group) == true
            }
            searchKey.startsWith("type:") -> {
                val type = searchKey.substringAfter("type:").toIntOrNull()
                type == null || source.bookSourceType == type
            }
            else -> {
                source.bookSourceName.contains(searchKey, ignoreCase = true) ||
                    source.bookSourceUrl.contains(searchKey, ignoreCase = true) ||
                    source.bookSourceGroup?.contains(searchKey, ignoreCase = true) == true
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyNavigationIntent(intent, refreshSources = true)
    }

    private fun applyNavigationIntent(intent: Intent, refreshSources: Boolean) {
        if (!intent.getBooleanExtra(EXTRA_OPEN_GROUP_VIEW, false)) return
        intent.removeExtra(EXTRA_OPEN_GROUP_VIEW)
        query = ""
        viewMode = BookSourceViewMode.GROUP
        expandedSections = emptySet()
        if (refreshSources) updateSourceFlow("")
    }

    private fun handleAction(action: BookSourceManageAction) {
        val selection by lazy(LazyThreadSafetyMode.NONE) { selectedSources() }
        when (action) {
            BookSourceManageAction.Back -> finish()
            BookSourceManageAction.AddDeclarative -> {
                editSourceResult.launch(Intent(this, BookSourceEditActivity::class.java))
            }
            BookSourceManageAction.AddJavaScript -> {
                editSourceResult.launch(Intent(this, JsSourceEditActivity::class.java))
            }
            BookSourceManageAction.ImportLocal -> {
                importDoc.launch(arrayOf("text/*", "application/json", "application/javascript"))
            }
            BookSourceManageAction.ImportOnline -> {
                inputRequest = BookSourceInputRequest.IMPORT_ONLINE
            }
            BookSourceManageAction.ImportQr -> qrResult.launch()
            BookSourceManageAction.ManageGroups -> showDialogFragment<GroupManageDialog>()
            BookSourceManageAction.ToggleSortDirection -> {
                sortAscending = !sortAscending
                updateSourceFlow()
            }
            BookSourceManageAction.SelectAll -> {
                selectedUrls = selectableSources().mapTo(linkedSetOf(), BookSourcePart::bookSourceUrl)
            }
            BookSourceManageAction.ClearSelection -> {
                selectedUrls = emptySet()
            }
            BookSourceManageAction.InvertSelection -> {
                selectedUrls = selectableSources().mapNotNullTo(linkedSetOf()) {
                    it.bookSourceUrl.takeUnless(selectedUrls::contains)
                }
            }
            BookSourceManageAction.EnableSelection -> {
                if (selection.isNotEmpty()) {
                    val targetUrls = selection.mapTo(hashSetOf(), BookSourcePart::bookSourceUrl)
                    updateSourcesOptimistically { list ->
                        list.map {
                            if (it.bookSourceUrl in targetUrls) it.copy(enabled = it.hasSearchUrl) else it
                        }
                    }
                    viewModel.enable(true, selection)
                }
            }
            BookSourceManageAction.DisableSelection -> {
                if (selection.isNotEmpty()) {
                    val targetUrls = selection.mapTo(hashSetOf(), BookSourcePart::bookSourceUrl)
                    updateSourcesOptimistically { list ->
                        list.map {
                            if (it.bookSourceUrl in targetUrls) it.copy(enabled = false) else it
                        }
                    }
                    viewModel.enable(false, selection)
                }
            }
            BookSourceManageAction.ConfigureSelectionCapabilities -> {
                if (selection.isNotEmpty()) selectionCapabilityRequest = selection
            }
            BookSourceManageAction.ConfigureSelectionType -> {
                if (selection.isNotEmpty()) selectionTypeRequest = selection
            }
            BookSourceManageAction.AddSelectionToGroup -> if (selection.isNotEmpty()) {
                BookSourceAddGroupSheet(
                    activity = this,
                    sources = selection,
                    onAddToGroup = { targetSources, groupsToAdd ->
                        val targetUrls = targetSources.mapTo(hashSetOf(), BookSourcePart::bookSourceUrl)
                        updateSourcesOptimistically { list ->
                            list.map {
                                if (it.bookSourceUrl in targetUrls) it.copy().apply { addGroup(groupsToAdd) } else it
                            }
                        }
                        viewModel.selectionAddToGroups(targetSources, groupsToAdd)
                    },
                ).show()
            }
            BookSourceManageAction.ClearSelectionGroups -> if (selection.isNotEmpty()) {
                clearGroupsRequest = selection
            }
            BookSourceManageAction.AutoGroupSelection -> if (selection.isNotEmpty()) {
                autoGroupRequest = BookSourceAutoGroupRequest(selection)
            }
            BookSourceManageAction.CheckSelection -> {
                if (CheckSourceTaskStore.state.value.status == CheckSourceTaskStatus.RUNNING) {
                    startActivity<BookSourceCheckActivity>()
                } else if (selection.isNotEmpty()) {
                    checkRequest = selection
                }
            }
            BookSourceManageAction.OpenCheckTask -> startActivity<BookSourceCheckActivity>()
            BookSourceManageAction.DismissCheckTask -> {
                CheckSourceTaskStore.dismissManageEntry()
            }
            BookSourceManageAction.CompleteSelectionInterval -> completeSelectionInterval()
            BookSourceManageAction.TopSelection -> {
                if (selection.isNotEmpty()) {
                    val targetUrls = selection.mapTo(hashSetOf(), BookSourcePart::bookSourceUrl)
                    var minOrder = (sources.minOfOrNull(BookSourcePart::customOrder) ?: 0) - 1
                    updateSourcesOptimistically { list ->
                        val updatedMap = selection.associate { it.bookSourceUrl to it.copy(customOrder = minOrder--) }
                        val moved = selection.mapNotNull { updatedMap[it.bookSourceUrl] }
                        moved + list.filterNot { it.bookSourceUrl in targetUrls }
                    }
                    viewModel.topSource(*selection.toTypedArray())
                }
            }
            BookSourceManageAction.BottomSelection -> {
                if (selection.isNotEmpty()) {
                    val targetUrls = selection.mapTo(hashSetOf(), BookSourcePart::bookSourceUrl)
                    var maxOrder = (sources.maxOfOrNull(BookSourcePart::customOrder) ?: 0) + 1
                    updateSourcesOptimistically { list ->
                        val updatedMap = selection.associate { it.bookSourceUrl to it.copy(customOrder = maxOrder++) }
                        val moved = selection.mapNotNull { updatedMap[it.bookSourceUrl] }
                        list.filterNot { it.bookSourceUrl in targetUrls } + moved
                    }
                    viewModel.bottomSource(*selection.toTypedArray())
                }
            }
            BookSourceManageAction.ExportOrShareSelection -> showExportSheet(selection)
            BookSourceManageAction.DeleteSelection -> if (selection.isNotEmpty()) {
                deleteConfirmRequest = BookSourceDeleteConfirmRequest(selection)
            }
            is BookSourceManageAction.QueryChanged -> {
                query = action.query
                expandedSections = emptySet()
                updateSourceFlow(action.query)
            }
            is BookSourceManageAction.ViewModeChanged -> {
                viewMode = action.mode
                expandedSections = emptySet()
            }
            is BookSourceManageAction.SortChanged -> {
                sort = action.sort
                updateSourceFlow()
            }
            is BookSourceManageAction.DedupeModeChanged -> {
                if (dedupeMode != action.mode) {
                    dedupeMode = action.mode
                    AppConfig.bookSourceDedupeMode = action.mode.value
                    preferredPrimaries = BookSourceDedupe.loadPreferredPrimaries(action.mode)
                    expandedDedupeKeys = emptySet()
                    if (action.mode != BookSourceDedupeMode.NONE) {
                        refreshRuleScores()
                        viewModel.disableNonPrimaryDuplicates(action.mode, preferredPrimaries)
                    }
                }
            }
            is BookSourceManageAction.ToggleDedupeNode -> {
                expandedDedupeKeys = expandedDedupeKeys.toMutableSet().apply {
                    if (!add(action.groupKey)) remove(action.groupKey)
                }
            }
            is BookSourceManageAction.SetDedupePrimary -> {
                if (dedupeMode != BookSourceDedupeMode.NONE) {
                    val updatedPreferred = BookSourceDedupe.savePreferredPrimary(
                        mode = dedupeMode,
                        groupKey = action.groupKey,
                        sourceUrl = action.source.bookSourceUrl,
                    )
                    preferredPrimaries = updatedPreferred
                    val groupNode = BookSourceDedupe.buildTree(
                        sources,
                        dedupeMode,
                        ruleScores,
                        updatedPreferred,
                    ).firstOrNull { it.groupKey == action.groupKey }
                    if (groupNode != null) {
                        viewModel.switchDedupePrimaryEnabled(action.source, groupNode.allSources)
                    } else {
                        viewModel.disableNonPrimaryDuplicates(dedupeMode, updatedPreferred)
                    }
                }
            }
            BookSourceManageAction.ToggleAllDedupe -> {
                if (dedupeMode != BookSourceDedupeMode.NONE) {
                    val allExpandable = BookSourceDedupe.buildTree(
                        sources,
                        dedupeMode,
                        ruleScores,
                        preferredPrimaries,
                    )
                        .filter { it.hasDuplicates }
                        .mapTo(linkedSetOf()) { it.groupKey }
                    expandedDedupeKeys = if (allExpandable.isNotEmpty() &&
                        allExpandable.all { it in expandedDedupeKeys }
                    ) {
                        emptySet()
                    } else {
                        allExpandable
                    }
                }
            }
            is BookSourceManageAction.SelectionChanged -> updateSelection(
                action.source.bookSourceUrl,
                action.selected,
            )
            is BookSourceManageAction.SectionSelectionChanged -> {
                val urls = action.sources.map(BookSourcePart::bookSourceUrl).toSet()
                selectedUrls = if (action.selected) selectedUrls + urls else selectedUrls - urls
            }
            is BookSourceManageAction.ConfigureCapabilities -> switchRequest = action.source
            is BookSourceManageAction.Edit -> editSource(action.source)
            is BookSourceManageAction.Login -> startActivity<io.legado.app.ui.login.SourceLoginActivity> {
                putExtra("type", "bookSource")
                putExtra("key", action.source.bookSourceUrl)
            }
            is BookSourceManageAction.Search -> SearchActivity.start(this, action.source)
            is BookSourceManageAction.Debug -> startActivity<BookSourceDebugActivity> {
                putExtra("key", action.source.bookSourceUrl)
            }
            is BookSourceManageAction.Delete -> {
                deleteConfirmRequest = BookSourceDeleteConfirmRequest(
                    sources = listOf(action.source),
                    itemName = action.source.bookSourceName,
                )
            }
            is BookSourceManageAction.SwipeDelete -> {
                val targetUrl = action.source.bookSourceUrl
                sources = sources.filterNot { it.bookSourceUrl == targetUrl }
                selectedUrls = selectedUrls - targetUrl
                viewModel.del(listOf(action.source))
            }
            is BookSourceManageAction.Top -> {
                if (sortAscending) {
                    val minOrder = (sources.minOfOrNull(BookSourcePart::customOrder) ?: 0) - 1
                    val updated = action.source.copy(customOrder = minOrder)
                    updateSourcesOptimistically { list ->
                        listOf(updated) + list.filterNot { it.bookSourceUrl == updated.bookSourceUrl }
                    }
                    viewModel.topSource(action.source)
                } else {
                    val maxOrder = (sources.maxOfOrNull(BookSourcePart::customOrder) ?: 0) + 1
                    val updated = action.source.copy(customOrder = maxOrder)
                    updateSourcesOptimistically { list ->
                        list.filterNot { it.bookSourceUrl == updated.bookSourceUrl } + listOf(updated)
                    }
                    viewModel.bottomSource(action.source)
                }
            }
            is BookSourceManageAction.Bottom -> {
                if (sortAscending) {
                    val maxOrder = (sources.maxOfOrNull(BookSourcePart::customOrder) ?: 0) + 1
                    val updated = action.source.copy(customOrder = maxOrder)
                    updateSourcesOptimistically { list ->
                        list.filterNot { it.bookSourceUrl == updated.bookSourceUrl } + listOf(updated)
                    }
                    viewModel.bottomSource(action.source)
                } else {
                    val minOrder = (sources.minOfOrNull(BookSourcePart::customOrder) ?: 0) - 1
                    val updated = action.source.copy(customOrder = minOrder)
                    updateSourcesOptimistically { list ->
                        listOf(updated) + list.filterNot { it.bookSourceUrl == updated.bookSourceUrl }
                    }
                    viewModel.topSource(action.source)
                }
            }
            is BookSourceManageAction.Reorder -> reorderSources(action.sources)
            is BookSourceManageAction.ToggleSection -> {
                expandedSections = expandedSections.toMutableSet().apply {
                    if (!add(action.key)) remove(action.key)
                }
            }
            is BookSourceManageAction.DeleteSection -> {
                sectionDeleteRequest = BookSourceSectionDeleteRequest(
                    groupName = action.groupName,
                    title = action.title,
                    sources = action.sources,
                )
            }
        }
    }

    private fun updateSelection(url: String, selected: Boolean) {
        selectedUrls = selectedUrls.toMutableSet().apply {
            if (selected) add(url) else remove(url)
        }
    }

    private fun editSource(source: BookSourcePart) {
        if (source.hasJs) {
            editSourceResult.launch(
                Intent(this, JsSourceEditActivity::class.java).putExtra("sourceUrl", source.bookSourceUrl)
            )
        } else {
            editSourceResult.launch(
                Intent(this, BookSourceEditActivity::class.java).putExtra("sourceUrl", source.bookSourceUrl)
            )
        }
    }

    private fun reorderSources(reordered: List<BookSourcePart>) {
        if (reordered.size != sources.size) return
        val updated = reordered.mapIndexed { index, source ->
            source.copy(
                customOrder = if (sortAscending) index + 1 else -(index + 1)
            )
        }
        sources = updated
        viewModel.upOrder(updated)
    }

    private fun updateSourceFlow(searchKey: String? = query) {
        sourceFlowJob?.cancel()
        sourceFlowJob = lifecycleScope.launch {
            when {
                searchKey.isNullOrBlank() -> appDb.bookSourceDao.flowAll()
                searchKey == getString(R.string.enabled) -> appDb.bookSourceDao.flowEnabled()
                searchKey == getString(R.string.disabled) -> appDb.bookSourceDao.flowDisabled()
                searchKey == getString(R.string.need_login) -> appDb.bookSourceDao.flowLogin()
                searchKey == getString(R.string.no_group) -> appDb.bookSourceDao.flowNoGroup()
                searchKey == getString(R.string.enabled_explore) -> appDb.bookSourceDao.flowEnabledExplore()
                searchKey == getString(R.string.disabled_explore) -> appDb.bookSourceDao.flowDisabledExplore()
                searchKey.startsWith("group:") -> {
                    appDb.bookSourceDao.flowGroupSearch(searchKey.substringAfter("group:"))
                }
                searchKey.startsWith("type:") -> {
                    val type = searchKey.substringAfter("type:").toIntOrNull()
                    if (type != null) appDb.bookSourceDao.flowType(type)
                    else appDb.bookSourceDao.flowSearch(searchKey)
                }
                else -> appDb.bookSourceDao.flowSearch(searchKey)
            }.map { list ->
                sortSources(list)
            }.catch {
                AppLog.put("书源管理界面更新数据出错", it)
            }.flowOn(IO).conflate().collect { sortedList ->
                sources = sortedList
                if (dedupeMode != BookSourceDedupeMode.NONE) {
                    val needsRefresh = ruleScores.isEmpty() ||
                        sortedList.any { it.bookSourceUrl !in ruleScores }
                    if (needsRefresh) {
                        refreshRuleScores()
                    }
                }
                selectedUrls = selectedUrls.intersect(
                    sortedList.mapTo(hashSetOf(), BookSourcePart::bookSourceUrl)
                )
                if (viewMode == BookSourceViewMode.GROUP && query.isNotBlank()) {
                    expandedSections = sourceGroupKeys(sortedList)
                }
            }
        }
    }

    private fun sortSources(data: List<BookSourcePart>): List<BookSourcePart> {
        return if (sortAscending) {
            when (sort) {
                BookSourceSort.Weight -> data.sortedBy(BookSourcePart::weight)
                BookSourceSort.Name -> data.sortedWith { a, b ->
                    a.bookSourceName.cnCompare(b.bookSourceName)
                }
                BookSourceSort.Url -> data.sortedBy(BookSourcePart::bookSourceUrl)
                BookSourceSort.Update -> data.sortedByDescending(BookSourcePart::lastUpdateTime)
                BookSourceSort.Respond -> data.sortedBy(BookSourcePart::respondTime)
                BookSourceSort.Enable -> data.sortedWith(
                    compareByDescending<BookSourcePart> { it.enabled }
                        .thenComparator { a, b -> a.bookSourceName.cnCompare(b.bookSourceName) }
                )
                BookSourceSort.Default -> data
            }
        } else {
            when (sort) {
                BookSourceSort.Weight -> data.sortedByDescending(BookSourcePart::weight)
                BookSourceSort.Name -> data.sortedWith { a, b ->
                    b.bookSourceName.cnCompare(a.bookSourceName)
                }
                BookSourceSort.Url -> data.sortedByDescending(BookSourcePart::bookSourceUrl)
                BookSourceSort.Update -> data.sortedBy(BookSourcePart::lastUpdateTime)
                BookSourceSort.Respond -> data.sortedByDescending(BookSourcePart::respondTime)
                BookSourceSort.Enable -> data.sortedWith(
                    compareBy<BookSourcePart> { it.enabled }
                        .thenComparator { a, b -> a.bookSourceName.cnCompare(b.bookSourceName) }
                )
                BookSourceSort.Default -> data.reversed()
            }
        }
    }

    private fun refreshRuleScores() {
        if (dedupeMode == BookSourceDedupeMode.NONE) return
        ruleScoresJob?.cancel()
        ruleScoresJob = lifecycleScope.launch(IO) {
            val scores = runCatching {
                appDb.bookSourceDao.allRuleScores()
                    .associate { it.bookSourceUrl to it.score }
            }.getOrDefault(emptyMap())
            if (scores.isNotEmpty()) {
                BookSourceDedupe.updateCachedRuleScores(scores)
            }
            withContext(Main) {
                ruleScores = scores
            }
        }
    }

    private fun selectableSources(): List<BookSourcePart> {
        if (dedupeMode == BookSourceDedupeMode.NONE) {
            return sources.distinctBy(BookSourcePart::bookSourceUrl)
        }
        val tree = BookSourceDedupe.buildTree(sources, dedupeMode, ruleScores, preferredPrimaries)
        return buildList(sources.size) {
            tree.forEach { node ->
                if (node.hasDuplicates && node.groupKey in expandedDedupeKeys) {
                    addAll(node.allSources)
                } else {
                    add(node.primary)
                }
            }
        }
    }

    private fun selectedSources(): List<BookSourcePart> = selectableSources().filter {
        it.bookSourceUrl in selectedUrls
    }

    private fun sourceGroupKeys(list: List<BookSourcePart>): Set<String> = buildSet {
        list.forEach { source ->
            val sourceGroups = source.bookSourceGroup
                ?.splitNotBlank(AppPattern.splitGroupRegex)
                .orEmpty()
            if (sourceGroups.isEmpty()) add("group:")
            else sourceGroups.forEach { add("group:$it") }
        }
    }

    private fun completeSelectionInterval() {
        val visible = selectableSources()
        val selectedIndices = visible.indices.filter {
            visible[it].bookSourceUrl in selectedUrls
        }
        val min = selectedIndices.minOrNull() ?: return
        val max = selectedIndices.maxOrNull() ?: return
        selectedUrls = selectedUrls + visible.subList(min, max + 1)
            .map(BookSourcePart::bookSourceUrl)
    }

    private fun handleInput(request: BookSourceInputRequest, value: String) {
        val text = value.trim()
        when (request) {
            BookSourceInputRequest.IMPORT_ONLINE -> if (text.isNotBlank()) {
                val history = importHistory().toMutableList()
                if (text.isAbsUrl() && text !in history) {
                    history.add(0, text)
                    ACache.get(cacheDir = false).put(importRecordKey, history.joinToString(","))
                }
                showDialogFragment(ImportBookSourceDialog(text))
            }
        }
        inputRequest = null
    }

    private fun importHistory(): List<String> = ACache.get(cacheDir = false)
        .getAsString(importRecordKey)
        ?.splitNotBlank(",")
        ?.toList()
        .orEmpty()

    private fun showExportSheet(selection: List<BookSourcePart>) {
        if (selection.isEmpty()) return
        if (viewModel.isExporting) {
            toastOnUi("正在导出书源，请稍候…")
            return
        }
        BookSourceExportSheet(
            context = this,
            onShare = { shareSelection(selection) },
            onSaveLocally = { saveSelectionLocally(selection) },
            onUpload = {
                viewModel.saveToFile(selection) { file, name ->
                    showDialogFragment(BookSourceUploadDialog.create(file, name))
                }
            },
        ).show()
    }

    private fun shareSelection(selection: List<BookSourcePart>) {
        viewModel.saveToFile(selection) { file, _ -> share(file) }
    }

    private fun saveSelectionLocally(selection: List<BookSourcePart>) {
        if (selection.isEmpty()) return
        if (viewModel.isExporting) {
            toastOnUi("正在导出书源，请稍候…")
            return
        }
        val (name, mimeType) = viewModel.buildDefaultExportNameAndMime(selection)
        pendingLocalExportSelection = selection.toList()
        exportResult.launch(CreateFileContract.FileData(name, Unit, mimeType))
    }

    private fun startCheckSource(
        selection: List<BookSourcePart>,
        result: BookSourceCheckDialogResult,
    ) {
        result.keyword.trim().takeIf(String::isNotEmpty)?.let {
            CheckSource.keyword = it
        }
        CheckSource.timeout = result.timeoutSeconds * 1000L
        CheckSource.wSourceComment = result.writeSourceComment
        CheckSource.checkDomain = result.checkDomain
        CheckSource.syncSiteName = result.syncSiteName
        CheckSource.checkSearch = result.checkSearch
        CheckSource.checkDiscovery = result.checkDiscovery
        CheckSource.checkInfo = result.checkInfo
        CheckSource.checkCategory = result.checkCategory
        CheckSource.checkContent = result.checkContent
        CheckSource.blockSourceDialogs = result.blockSourceDialogs
        CheckSource.textMinLength = result.textMinLength
        CheckSource.checkImageReachable = result.checkImageReachable
        CheckSource.imageSampleCount = result.imageSampleCount
        CheckSource.checkAudioReachable = result.checkAudioReachable
        CheckSource.checkVideoReachable = result.checkVideoReachable
        CheckSource.checkFileDownloadReachable = result.checkFileDownloadReachable
        CheckSource.putConfig()
        CheckSource.start(this, selection)
        startActivity<BookSourceCheckActivity>()
    }

    override fun finish() {
        if (query.isBlank()) {
            super.finish()
        } else {
            query = ""
            updateSourceFlow("")
        }
    }

}
