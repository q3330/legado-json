package io.legado.app.ui.main.explore

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.data.AppDatabase
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.data.entities.SearchBook
import io.legado.app.data.entities.rule.ExploreKind
import io.legado.app.data.entities.rule.ExploreKind.Type
import io.legado.app.help.book.isNotShelf
import io.legado.app.help.config.AppConfig
import io.legado.app.help.source.BookSourceDedupe
import io.legado.app.help.source.BookSourceDedupeMode
import io.legado.app.help.source.BookSourceReachabilityStore
import io.legado.app.help.source.clearExploreKindsCache
import io.legado.app.help.source.exploreKinds
import io.legado.app.help.source.isOpenableExploreCategory
import io.legado.app.help.translate.BookTitleTranslator
import io.legado.app.help.translate.TranslateConfig
import io.legado.app.help.translate.TranslateHistoryStore
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.theme.transparentNavBar
import io.legado.app.model.jsSource.isJsSource
import io.legado.app.model.webBook.WebBook
import io.legado.app.ui.book.explore.ExploreShowActivity
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.book.search.SearchGroupVisibility
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui.main.MainFragmentInterface
import io.legado.app.ui.widget.dialog.TextDialog
import io.legado.app.utils.flowWithLifecycleAndDatabaseChangeFirst
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt
import io.legado.app.utils.putPrefString
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val PREF_EXPLORE_MODERN_STYLE = "exploreModernStyle"
private const val PREF_EXPLORE_MODERN_GRID = "exploreModernBookGrid"
private const val PREF_EXPLORE_MODERN_SOURCE = "exploreModernSourceUrl"
private const val PREF_EXPLORE_SELECTED_GROUP = "exploreSelectedGroup"
private const val PREF_EXPLORE_SELECTED_TYPE = "exploreSelectedType"
private const val EXPLORE_TYPE_NONE = Int.MIN_VALUE
private val JS_SEARCH_FUNC_REGEX = Regex(
    """(?:function\s+search\b|(?<!\.)\bsearch\s*\([^)]*\)\s*\{|\bsearch\s*[:=]\s*(?:async\s+)?(?:function\b|\())"""
)

private fun BookSource.supportsModernSearch(): Boolean {
    if (isJsSource()) {
        val js = mainJs.orEmpty()
        return !searchUrl.isNullOrBlank() || JS_SEARCH_FUNC_REGEX.containsMatchIn(js)
    }
    if (searchUrl.isNullOrBlank()) return false
    val rule = ruleSearch
    val hasSearchRule = rule != null && (
        !rule.bookList.isNullOrBlank() ||
            !rule.name.isNullOrBlank() ||
            !rule.bookUrl.isNullOrBlank()
        )
    val hasDirectBookInfoRule = !bookUrlPattern.isNullOrBlank() &&
        !ruleBookInfo?.name.isNullOrBlank()
    return hasSearchRule || hasDirectBookInfoRule
}

/**
 * 发现界面
 */
class ExploreFragment() : Fragment(), MainFragmentInterface {

    constructor(position: Int) : this() {
        arguments = Bundle().apply { putInt("position", position) }
    }

    override val position: Int? get() = arguments?.getInt("position")

    private val viewModel by viewModels<ExploreViewModel>()
    private lateinit var composeView: ComposeView
    private var searchQuery by mutableStateOf("")
    private var groups by mutableStateOf<List<String>>(emptyList())
    private var selectedGroup by mutableStateOf<String?>(null)
    private var selectedType by mutableStateOf<Int?>(null)
    private var exploreLayoutMode by mutableStateOf(
        ExploreLayoutMode.from(AppConfig.exploreLayoutMode)
    )
    private var modernStyle by mutableStateOf(false)
    private var modernState by mutableStateOf(ExploreModernUiState())
    private var sources by mutableStateOf<List<BookSourcePart>>(emptyList())
    private var expandedSourceUrl by mutableStateOf<String?>(null)
    private val kindsBySource = mutableStateMapOf<String, List<ExploreKind>>()
    private val loadingSources = mutableStateMapOf<String, Boolean>()
    private var bottomInsetPx by mutableStateOf(0)
    private var scrollToTopToken by mutableStateOf(0L)
    private var dismissCategoriesToken by mutableStateOf(0L)
    private var exploreFlowJob: Job? = null
    private var groupsFlowJob: Job? = null
    private var bookshelfFlowJob: Job? = null
    private var modernSourceJob: Job? = null
    private var modernBooksJob: Job? = null
    private var modernTranslateJob: Job? = null
    private var modernFullSource: BookSource? = null
    private var modernRequestId = 0L
    private var modernCurrentPage = 1
    private data class ModernFailedPage(
        val page: Int,
        val reset: Boolean,
        val kindUrl: String,
        val searchQuery: String? = null,
    )
    private data class ModernHistoryEntry(
        val sourceUrl: String,
        val kind: ExploreKind?,
        val isSearchMode: Boolean,
        val searchQuery: String,
        val page: Int,
    )
    private var modernFailedPage: ModernFailedPage? = null
    private val modernHistory = ArrayDeque<ModernHistoryEntry>()
    private var appliedDedupeMode: Int = AppConfig.bookSourceDedupeMode
    private val kindJobs = mutableMapOf<String, Job>()

    private fun persistExploreFilter(group: String?, type: Int?) {
        context?.putPrefString(PREF_EXPLORE_SELECTED_GROUP, group.orEmpty())
        context?.putPrefInt(PREF_EXPLORE_SELECTED_TYPE, type ?: EXPLORE_TYPE_NONE)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        modernStyle = requireContext().getPrefBoolean(PREF_EXPLORE_MODERN_STYLE, false)
        val savedType = requireContext().getPrefInt(PREF_EXPLORE_SELECTED_TYPE, EXPLORE_TYPE_NONE)
        val savedGroup = requireContext().getPrefString(PREF_EXPLORE_SELECTED_GROUP)?.takeIf { it.isNotBlank() }
        if (savedType != EXPLORE_TYPE_NONE) {
            selectedType = savedType
            selectedGroup = null
        } else if (savedGroup != null && (modernStyle || exploreLayoutMode != ExploreLayoutMode.GROUP_GRID)) {
            selectedGroup = savedGroup
            selectedType = null
        }
        modernState = modernState.copy(
            layoutMode = io.legado.app.ui.book.explore.ExploreShowLayoutMode.from(AppConfig.exploreShowLayoutMode),
        )
        composeView = ComposeView(requireContext()).apply {
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
            )
            setContent {
                NgAppTheme {
                    val liveBottomInsetPx = (activity as? MainActivity)
                        ?.bottomContentInsetPx
                        ?.collectAsState()
                        ?.value ?: bottomInsetPx
                    ExploreScreen(
                        sources = sources,
                        query = searchQuery,
                        groups = groups,
                        selectedGroup = selectedGroup,
                        selectedType = selectedType,
                        layoutMode = exploreLayoutMode,
                        modernStyle = modernStyle,
                        modernState = modernState,
                        expandedSourceUrl = expandedSourceUrl,
                        kindsBySource = kindsBySource,
                        loadingSourceUrls = loadingSources.keys.toSet(),
                        bottomInsetPx = liveBottomInsetPx,
                        scrollToTopToken = scrollToTopToken,
                        dismissCategoriesToken = dismissCategoriesToken,
                        transparentTopBar = requireContext().transparentNavBar ||
                                requireContext().getPrefBoolean(PreferKey.tNavBar, false),
                        onToggleModernStyle = ::toggleModernStyle,
                        onModernSelectSource = { selectModernSource(it, forceReload = true, recordHistory = true) },
                        onModernSelectKind = ::selectModernKind,
                        onModernRefresh = ::refreshModernContent,
                        onModernNavigateBack = ::navigateBackModern,
                        onModernRefreshKinds = ::reloadModernKinds,
                        onModernLoadMore = ::loadMoreModernBooks,
                        onModernJumpToPage = ::jumpToModernPage,
                        onModernRetryContent = ::retryModernContent,
                        onModernTranslateBooks = ::translateModernBooksOnce,
                        onModernLayoutModeChange = ::setModernLayoutMode,
                        onModernOpenBook = ::openBookInfo,
                        onModernSearchQueryChange = ::updateModernSearchInput,
                        onModernSearchSubmit = ::submitModernSearch,
                        onModernExitSearch = ::exitModernSearch,
                        onModernCurrentPageChange = { page ->
                            if (page > 0) modernCurrentPage = page
                        },
                        onQueryChange = { query ->
                            searchQuery = query
                            if (query.isNotBlank()) {
                                selectedGroup = null
                                selectedType = null
                            }
                            upExploreData()
                        },
                        onGroupSelected = { group ->
                            if (modernStyle || exploreLayoutMode != ExploreLayoutMode.GROUP_GRID || group == null) {
                                selectedGroup = group
                                selectedType = null
                                searchQuery = ""
                                persistExploreFilter(group, null)
                                upExploreData()
                            }
                        },
                        onTypeSelected = { type ->
                            selectedType = type
                            selectedGroup = null
                            searchQuery = ""
                            persistExploreFilter(null, type)
                            upExploreData()
                        },
                        onLayoutModeChange = { mode ->
                            if (modernStyle) {
                                modernStyle = false
                                requireContext().putPrefBoolean(PREF_EXPLORE_MODERN_STYLE, false)
                            }
                            if (exploreLayoutMode != mode) {
                                val resetGroup = mode == ExploreLayoutMode.GROUP_GRID &&
                                        selectedGroup != null
                                exploreLayoutMode = mode
                                expandedSourceUrl = null
                                AppConfig.exploreLayoutMode = mode.value
                                scrollToTopToken++
                                if (resetGroup) {
                                    selectedGroup = null
                                    persistExploreFilter(null, selectedType)
                                    upExploreData()
                                }
                            }
                        },
                        onManageSources = { startActivity<BookSourceActivity>() },
                        onToggleSource = ::toggleSource,
                        onOpenSource = ::openSourceDefault,
                        onOpenKind = ::openExploreKind,
                        onShowError = { showDialogFragment(TextDialog("ERROR", it)) },
                        onSourceAction = ::handleSourceAction,
                        onRefreshSource = ::refreshSource
                    )
                }
            }
        }
        return composeView
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initGroupData()
        initBookshelfData()
        upExploreData()
    }

    private fun toggleModernStyle() {
        cancelModernTranslation()
        val next = !modernStyle
        modernStyle = next
        requireContext().putPrefBoolean(PREF_EXPLORE_MODERN_STYLE, next)
        if (searchQuery.isNotBlank()) {
            upExploreData()
        }
        if (next) {
            ensureModernSourceSelected(sources, forceReload = false)
        }
    }

    private fun setModernLayoutMode(mode: io.legado.app.ui.book.explore.ExploreShowLayoutMode) {
        if (modernState.layoutMode == mode) return
        modernState = modernState.copy(layoutMode = mode)
        AppConfig.exploreShowLayoutMode = mode.value
    }

    fun cancelModernTranslation() {
        if (modernTranslateJob != null || modernState.isTranslating) {
            modernTranslateJob?.cancel()
            modernTranslateJob = null
            modernState = modernState.copy(isTranslating = false)
        }
    }

    private fun translateModernBooksOnce() {
        if (modernTranslateJob?.isActive == true) {
            cancelModernTranslation()
            return
        }
        val initialBooks = modernState.books
        if (initialBooks.isEmpty()) return
        applyCachedModernBookTitles(initialBooks)
        val initialSnapshot = modernState
        val firstBatchCheck = BookTitleTranslator.selectExplorePageBatchToTranslate(
            books = initialBooks,
            bookPages = initialSnapshot.bookPages,
            currentPage = modernCurrentPage,
            firstLoadedPage = initialSnapshot.firstLoadedPage,
            translatedNames = initialSnapshot.translatedNames,
        )
        if (firstBatchCheck.isEmpty()) {
            toastOnUi("当前列表书名已全部翻译")
            return
        }
        modernState = modernState.copy(isTranslating = true)
        modernTranslateJob = viewLifecycleOwner.lifecycleScope.launch(IO) {
            try {
                BookTitleTranslator.withTranslationSession {
                    val attemptedNames = HashSet<String>()
                    while (kotlinx.coroutines.currentCoroutineContext()[Job]?.isActive != false) {
                        val snapshot = withContext(kotlinx.coroutines.Dispatchers.Main) {
                            applyCachedModernBookTitles(modernState.books)
                            modernState
                        }
                        val batch = BookTitleTranslator.selectExplorePageBatchToTranslate(
                            books = snapshot.books,
                            bookPages = snapshot.bookPages,
                            currentPage = modernCurrentPage,
                            firstLoadedPage = snapshot.firstLoadedPage,
                            translatedNames = snapshot.translatedNames,
                            attemptedNames = attemptedNames,
                            batchLimit = BookTitleTranslator.EXPLORE_TRANSLATE_BATCH_SIZE,
                        )
                        if (batch.isEmpty()) break
                        attemptedNames.addAll(batch)
                        // 合并多组书名为一次翻译需求发送给翻译引擎，待整批返回后再更新书籍列表并继续下一批
                        val translated = BookTitleTranslator.translateBatch(batch)
                        if (translated.isNotEmpty()) {
                            withContext(kotlinx.coroutines.Dispatchers.Main) {
                                modernState.books.forEach { book ->
                                    translated[book.name]?.let { translatedTitle ->
                                        TranslateHistoryStore.recordBookTitle(
                                            bookKey = book.bookUrl,
                                            originalTitle = book.name,
                                            translatedTitle = translatedTitle,
                                        )
                                    }
                                }
                                modernState = modernState.copy(
                                    translatedNames = modernState.translatedNames + translated,
                                )
                            }
                        }
                    }
                }
            } finally {
                withContext(kotlinx.coroutines.Dispatchers.Main) {
                    modernState = modernState.copy(isTranslating = false)
                }
            }
        }
    }

    private fun applyCachedModernBookTitles(books: List<SearchBook>) {
        if (books.isEmpty()) return
        val cachedByName = buildMap {
            books.forEach { book ->
                val resolved = BookTitleTranslator.resolveBookDisplayName(book.bookUrl, book.name)
                if (resolved != book.name) {
                    put(book.name, resolved)
                }
            }
        }
        if (cachedByName.isNotEmpty()) {
            modernState = modernState.copy(
                translatedNames = modernState.translatedNames + cachedByName,
            )
        }
    }

    private fun initBookshelfData() {
        bookshelfFlowJob?.cancel()
        bookshelfFlowJob = viewLifecycleOwner.lifecycleScope.launch {
            appDb.bookDao.flowAll()
                .flowWithLifecycleAndDatabaseChangeFirst(
                    viewLifecycleOwner.lifecycle,
                    Lifecycle.State.RESUMED,
                    AppDatabase.BOOK_TABLE_NAME,
                )
                .map { books ->
                    buildSet {
                        books.filterNot { it.isNotShelf }.forEach { book ->
                            add(book.bookUrl)
                            add(book.name)
                            add("${book.name}-${book.author}")
                        }
                    }
                }
                .catch { AppLog.put("发现界面获取书架数据失败", it) }
                .conflate()
                .flowOn(IO)
                .collect { keys ->
                    modernState = modernState.copy(bookshelfKeys = keys)
                }
        }
    }

    private fun initGroupData() {
        groupsFlowJob?.cancel()
        groupsFlowJob = viewLifecycleOwner.lifecycleScope.launch {
            appDb.bookSourceDao.flowExploreGroups()
                .flowWithLifecycleAndDatabaseChangeFirst(
                    viewLifecycleOwner.lifecycle,
                    Lifecycle.State.RESUMED,
                    AppDatabase.BOOK_SOURCE_TABLE_NAME
                )
                .conflate()
                .distinctUntilChanged()
                .collect {
                    groups = SearchGroupVisibility.visibleGroups(it)
                    delay(80)
                }
        }
    }

    private fun upExploreData() {
        if (!this::composeView.isInitialized) return
        exploreFlowJob?.cancel()
        val sourceName = if (modernStyle) "" else searchQuery.trim()
        val group = selectedGroup
        val type = selectedType
        val dedupeMode = BookSourceDedupeMode.from(AppConfig.bookSourceDedupeMode)
        appliedDedupeMode = dedupeMode.value
        exploreFlowJob = viewLifecycleOwner.lifecycleScope.launch {
            when {
                sourceName.isNotEmpty() -> appDb.bookSourceDao.flowExploreByName(sourceName)
                type != null -> appDb.bookSourceDao.flowTypeExplore(type)
                group != null -> appDb.bookSourceDao.flowGroupExplore(group)
                else -> appDb.bookSourceDao.flowExplore()
            }.flowWithLifecycleAndDatabaseChangeFirst(
                viewLifecycleOwner.lifecycle,
                Lifecycle.State.RESUMED,
                AppDatabase.BOOK_SOURCE_TABLE_NAME
            ).map { list ->
                if (dedupeMode == BookSourceDedupeMode.NONE || list.size <= 1) {
                    list
                } else {
                    val scores = BookSourceDedupe.getCachedRuleScores().ifEmpty {
                        appDb.bookSourceDao.allRuleScores()
                            .associate { it.bookSourceUrl to it.score }
                            .also(BookSourceDedupe::updateCachedRuleScores)
                    }
                    val preferred = BookSourceDedupe.loadPreferredPrimaries(dedupeMode)
                    BookSourceDedupe.dedupePrimarySources(list, dedupeMode, scores, preferred)
                }
            }.catch {
                AppLog.put("发现界面更新数据出错", it)
            }.conflate().flowOn(IO).collect {
                sources = it
                if (it.isEmpty()) {
                    kindsBySource.clear()
                }
                if (expandedSourceUrl != null && it.none { source ->
                        source.bookSourceUrl == expandedSourceUrl
                    }
                ) {
                    expandedSourceUrl = null
                }
                if (modernStyle) {
                    ensureModernSourceSelected(it, forceReload = false)
                }
                delay(80)
            }
        }
    }

    private fun ensureModernSourceSelected(
        list: List<BookSourcePart>,
        forceReload: Boolean,
    ) {
        if (list.isEmpty()) {
            modernSourceJob?.cancel()
            modernBooksJob?.cancel()
            modernFullSource = null
            modernState = modernState.copy(
                selectedSourceUrl = null,
                source = null,
                sourceName = "",
                kinds = emptyList(),
                selectedKind = null,
                books = emptyList(),
                bookPages = emptyMap(),
                isKindsLoading = false,
                isRefreshing = false,
                isContentLoading = false,
                kindsError = null,
                contentError = null,
                canSearch = false,
                searchInput = "",
                activeSearchQuery = "",
                isSearchMode = false,
            )
            return
        }
        val currentUrl = modernState.selectedSourceUrl
        val keep = currentUrl?.let { url -> list.firstOrNull { it.bookSourceUrl == url } }
        if (keep != null) {
            if (forceReload || (modernState.kinds.isEmpty() && !modernState.isKindsLoading && modernState.kindsError == null)) {
                selectModernSource(keep, forceReload = true)
            }
            return
        }
        val rememberedUrl = context?.getPrefString(PREF_EXPLORE_MODERN_SOURCE)
        val target = rememberedUrl?.let { url -> list.firstOrNull { it.bookSourceUrl == url } }
            ?: list.first()
        selectModernSource(target, forceReload = true)
    }

    private fun pushModernHistorySnapshot() {
        val sourceUrl = modernState.selectedSourceUrl ?: return
        if (!modernState.isSearchMode && modernState.selectedKind == null) return
        val entry = ModernHistoryEntry(
            sourceUrl = sourceUrl,
            kind = modernState.selectedKind,
            isSearchMode = modernState.isSearchMode,
            searchQuery = modernState.activeSearchQuery,
            page = modernCurrentPage.coerceAtLeast(1),
        )
        if (modernHistory.lastOrNull() == entry) return
        while (modernHistory.size >= 30) {
            modernHistory.removeFirst()
        }
        modernHistory.addLast(entry)
    }

    private fun computeModernCanNavigateBack(isSearchMode: Boolean = modernState.isSearchMode): Boolean {
        return modernHistory.isNotEmpty() || isSearchMode
    }

    private fun navigateBackModern() {
        if (modernHistory.isNotEmpty()) {
            val target = modernHistory.removeLast()
            if (target.sourceUrl != modernState.selectedSourceUrl) {
                val part = sources.firstOrNull { it.bookSourceUrl == target.sourceUrl }
                if (part != null) {
                    selectModernSource(part, forceReload = true, recordHistory = false, restoreEntry = target)
                    return
                }
            }
            val fullSource = modernFullSource
            if (fullSource != null && fullSource.bookSourceUrl == target.sourceUrl) {
                restoreModernHistoryEntry(fullSource, target)
                return
            }
            modernState = modernState.copy(canNavigateBack = computeModernCanNavigateBack())
            return
        }
        if (modernState.isSearchMode) {
            exitModernSearch()
        }
    }

    private fun restoreModernHistoryEntry(fullSource: BookSource, entry: ModernHistoryEntry) {
        modernBooksJob?.cancel()
        cancelModernTranslation()
        modernRequestId++
        modernFailedPage = null
        val targetPage = entry.page.coerceAtLeast(1)
        modernCurrentPage = targetPage
        if (entry.isSearchMode && entry.searchQuery.isNotBlank()) {
            modernState = modernState.copy(
                searchInput = entry.searchQuery,
                activeSearchQuery = entry.searchQuery,
                isSearchMode = true,
                books = emptyList(),
                bookPages = emptyMap(),
                firstLoadedPage = targetPage,
                lastLoadedPage = 0,
                hasMore = true,
                isTranslating = false,
                isContentLoading = false,
                contentError = null,
                selectionRevision = modernState.selectionRevision + 1,
                canNavigateBack = computeModernCanNavigateBack(isSearchMode = true),
            )
            loadModernSearchPage(fullSource, entry.searchQuery, page = targetPage, reset = true)
        } else {
            val matchedKind = entry.kind?.let { prev ->
                modernState.kinds.firstOrNull { it.url == prev.url && it.title == prev.title }
                    ?: modernState.kinds.firstOrNull { it.url == prev.url }
                    ?: prev
            } ?: modernState.selectedKind
            modernState = modernState.copy(
                selectedKind = matchedKind,
                isSearchMode = false,
                activeSearchQuery = "",
                searchInput = "",
                books = emptyList(),
                bookPages = emptyMap(),
                firstLoadedPage = targetPage,
                lastLoadedPage = 0,
                hasMore = true,
                isTranslating = false,
                isContentLoading = false,
                contentError = null,
                selectionRevision = modernState.selectionRevision + 1,
                canNavigateBack = computeModernCanNavigateBack(isSearchMode = false),
            )
            val kindUrl = matchedKind?.url?.takeIf(String::isNotBlank)
            if (kindUrl != null) {
                loadModernBooksPage(fullSource, kindUrl, page = targetPage, reset = true)
            }
        }
    }

    private fun selectModernSource(
        source: BookSourcePart,
        forceReload: Boolean,
        recordHistory: Boolean = false,
        restoreEntry: ModernHistoryEntry? = null,
    ) {
        val url = source.bookSourceUrl
        if (!forceReload && modernState.selectedSourceUrl == url && modernState.kinds.isNotEmpty()) {
            return
        }
        if (recordHistory && modernState.selectedSourceUrl != null && modernState.selectedSourceUrl != url) {
            pushModernHistorySnapshot()
        }
        context?.putPrefString(PREF_EXPLORE_MODERN_SOURCE, url)
        modernSourceJob?.cancel()
        modernBooksJob?.cancel()
        modernTranslateJob?.cancel()
        modernRequestId++
        modernFailedPage = null
        modernFullSource = null
        modernState = modernState.copy(
            selectedSourceUrl = url,
            source = null,
            sourceName = source.bookSourceName,
            kinds = emptyList(),
            selectedKind = null,
            books = emptyList(),
            bookPages = emptyMap(),
            firstLoadedPage = 1,
            lastLoadedPage = 0,
            selectionRevision = modernState.selectionRevision + 1,
            isTranslating = false,
            isKindsLoading = true,
            isRefreshing = false,
            isContentLoading = false,
            isLoadingPrevious = false,
            hasMore = true,
            kindsError = null,
            contentError = null,
            canSearch = false,
            searchInput = "",
            activeSearchQuery = "",
            isSearchMode = false,
            canNavigateBack = computeModernCanNavigateBack(isSearchMode = false),
        )
        modernSourceJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val fullSource = withContext(IO) {
                    appDb.bookSourceDao.getBookSource(url)
                }
                if (fullSource == null) {
                    modernState = modernState.copy(
                        isKindsLoading = false,
                        kindsError = "未找到该书源",
                    )
                    return@launch
                }
                modernFullSource = fullSource
                val canSearch = fullSource.supportsModernSearch()
                modernState = modernState.copy(
                    source = fullSource,
                    sourceName = fullSource.bookSourceName,
                    canSearch = canSearch,
                )
                val kinds = withContext(IO) { source.exploreKinds() }
                kindsBySource[url] = kinds
                val errorKind = kinds.firstOrNull { it.title.startsWith("ERROR:") }
                if (errorKind != null) {
                    BookSourceReachabilityStore.markUnreachable(url)
                    modernState = modernState.copy(
                        source = fullSource,
                        sourceName = fullSource.bookSourceName,
                        kinds = kinds,
                        isKindsLoading = false,
                        kindsError = errorKind.url.orEmpty().ifBlank { errorKind.title },
                        canSearch = canSearch,
                    )
                    return@launch
                }
                if (restoreEntry != null) {
                    modernState = modernState.copy(
                        source = fullSource,
                        sourceName = fullSource.bookSourceName,
                        kinds = kinds,
                        isKindsLoading = false,
                        kindsError = null,
                        canSearch = canSearch,
                    )
                    restoreModernHistoryEntry(fullSource, restoreEntry)
                    return@launch
                }
                val firstKind = kinds.firstOrNull { it.isOpenableExploreCategory() && it.title.isNotBlank() }
                    ?: kinds.firstOrNull { it.isOpenableExploreCategory() }
                modernState = modernState.copy(
                    source = fullSource,
                    sourceName = fullSource.bookSourceName,
                    kinds = kinds,
                    selectedKind = firstKind,
                    isKindsLoading = false,
                    kindsError = null,
                    canSearch = canSearch,
                    canNavigateBack = computeModernCanNavigateBack(isSearchMode = false),
                )
                if (firstKind != null && !firstKind.url.isNullOrBlank()) {
                    loadModernBooksPage(fullSource, firstKind.url, page = 1, reset = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                BookSourceReachabilityStore.markUnreachable(url)
                modernState = modernState.copy(
                    isKindsLoading = false,
                    kindsError = e.localizedMessage ?: getString(R.string.can_not_open),
                )
            }
        }
    }

    private fun reloadModernKinds() {
        val fullSource = modernFullSource ?: return
        if (modernState.isRefreshing) return
        modernSourceJob?.cancel()
        modernSourceJob = viewLifecycleOwner.lifecycleScope.launch {
            modernState = modernState.copy(isKindsLoading = true, kindsError = null)
            try {
                withContext(IO) { fullSource.clearExploreKindsCache() }
                val kinds = withContext(IO) { fullSource.exploreKinds() }
                kindsBySource[fullSource.bookSourceUrl] = kinds
                val errorKind = kinds.firstOrNull { it.title.startsWith("ERROR:") }
                if (errorKind != null) {
                    BookSourceReachabilityStore.markUnreachable(fullSource.bookSourceUrl)
                }
                val current = modernState.selectedKind
                val selected = current?.url?.let { url -> kinds.firstOrNull { it.url == url } }
                    ?: kinds.firstOrNull { it.isOpenableExploreCategory() }
                val selectionChanged = selected?.url != current?.url
                modernState = modernState.copy(
                    kinds = kinds,
                    selectedKind = selected,
                    isKindsLoading = false,
                    kindsError = errorKind?.url,
                    selectionRevision = if (selectionChanged) modernState.selectionRevision + 1 else modernState.selectionRevision,
                )
                if (errorKind == null && selectionChanged && selected != null && !selected.url.isNullOrBlank()) {
                    loadModernBooksPage(fullSource, selected.url, page = 1, reset = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                modernState = modernState.copy(
                    isKindsLoading = false,
                    kindsError = e.localizedMessage ?: "加载失败",
                )
            }
        }
    }

    private fun updateModernSearchInput(input: String) {
        modernState = modernState.copy(searchInput = input)
    }

    private fun exitModernSearch() {
        modernBooksJob?.cancel()
        modernTranslateJob?.cancel()
        modernRequestId++
        modernFailedPage = null
        modernState = modernState.copy(
            isSearchMode = false,
            activeSearchQuery = "",
            searchInput = "",
            books = emptyList(),
            bookPages = emptyMap(),
            firstLoadedPage = 1,
            lastLoadedPage = 0,
            hasMore = true,
            isTranslating = false,
            isContentLoading = false,
            contentError = null,
            selectionRevision = modernState.selectionRevision + 1,
            canNavigateBack = computeModernCanNavigateBack(isSearchMode = false),
        )
        val fullSource = modernFullSource
        val kindUrl = modernState.selectedKind?.url?.takeIf(String::isNotBlank)
        if (fullSource != null && kindUrl != null) {
            loadModernBooksPage(fullSource, kindUrl, page = 1, reset = true)
        }
    }

    private fun submitModernSearch(rawQuery: String) {
        val fullSource = modernFullSource ?: return
        if (!fullSource.supportsModernSearch()) return
        val keyword = rawQuery.trim()
        if (keyword.isEmpty()) {
            if (modernState.isSearchMode) {
                exitModernSearch()
            }
            return
        }
        if (!modernState.isSearchMode || modernState.activeSearchQuery != keyword) {
            pushModernHistorySnapshot()
        }
        modernBooksJob?.cancel()
        modernTranslateJob?.cancel()
        modernRequestId++
        modernFailedPage = null
        modernState = modernState.copy(
            searchInput = keyword,
            activeSearchQuery = keyword,
            isSearchMode = true,
            books = emptyList(),
            bookPages = emptyMap(),
            firstLoadedPage = 1,
            lastLoadedPage = 0,
            hasMore = true,
            isTranslating = false,
            isContentLoading = false,
            contentError = null,
            selectionRevision = modernState.selectionRevision + 1,
            canNavigateBack = computeModernCanNavigateBack(isSearchMode = true),
        )
        loadModernSearchPage(fullSource, keyword, page = 1, reset = true)
    }

    private fun selectModernKind(kind: ExploreKind) {
        if (!kind.isOpenableExploreCategory()) return
        val kindUrl = kind.url?.takeIf(String::isNotBlank) ?: return
        val fullSource = modernFullSource ?: return
        if (modernState.isSearchMode || modernState.selectedKind?.url != kindUrl) {
            pushModernHistorySnapshot()
        }
        modernBooksJob?.cancel()
        cancelModernTranslation()
        modernRequestId++
        modernState = modernState.copy(
            selectedKind = kind,
            isSearchMode = false,
            activeSearchQuery = "",
            books = emptyList(),
            bookPages = emptyMap(),
            firstLoadedPage = 1,
            lastLoadedPage = 0,
            hasMore = true,
            isTranslating = false,
            isContentLoading = false,
            contentError = null,
            selectionRevision = modernState.selectionRevision + 1,
            canNavigateBack = computeModernCanNavigateBack(isSearchMode = false),
        )
        loadModernBooksPage(fullSource, kindUrl, page = 1, reset = true)
    }

    private fun refreshModernContent() {
        cancelModernTranslation()
        val fullSource = modernFullSource
        val activeSearch = modernState.activeSearchQuery.takeIf { modernState.isSearchMode && it.isNotBlank() }
        if (fullSource != null && activeSearch != null) {
            loadModernSearchPage(fullSource, activeSearch, page = 1, reset = true, isPullRefresh = true)
            return
        }
        val kindUrl = modernState.selectedKind?.url
        if (fullSource != null && !kindUrl.isNullOrBlank()) {
            loadModernBooksPage(fullSource, kindUrl, page = 1, reset = true, isPullRefresh = true)
        } else {
            val current = sources.firstOrNull { it.bookSourceUrl == modernState.selectedSourceUrl }
                ?: sources.firstOrNull()
            if (current != null) {
                selectModernSource(current, forceReload = true)
            }
        }
    }

    private fun loadMoreModernBooks() {
        val fullSource = modernFullSource ?: return
        if (modernState.isContentLoading || modernState.isRefreshing || !modernState.hasMore) return
        val nextPage = (modernState.lastLoadedPage + 1).coerceAtLeast(1)
        val activeSearch = modernState.activeSearchQuery.takeIf { modernState.isSearchMode && it.isNotBlank() }
        if (activeSearch != null) {
            loadModernSearchPage(
                source = fullSource,
                keyword = activeSearch,
                page = nextPage,
                reset = modernState.books.isEmpty(),
            )
            return
        }
        val kindUrl = modernState.selectedKind?.url?.takeIf(String::isNotBlank) ?: return
        loadModernBooksPage(
            source = fullSource,
            kindUrl = kindUrl,
            page = nextPage,
            reset = modernState.books.isEmpty(),
        )
    }

    private fun jumpToModernPage(page: Int) {
        if (page <= 0) return
        val fullSource = modernFullSource ?: return
        if (modernState.isContentLoading || modernState.isKindsLoading || modernState.isRefreshing) return
        if (page != modernCurrentPage) {
            pushModernHistorySnapshot()
            modernState = modernState.copy(canNavigateBack = computeModernCanNavigateBack())
        }
        val activeSearch = modernState.activeSearchQuery.takeIf { modernState.isSearchMode && it.isNotBlank() }
        if (activeSearch != null) {
            loadModernSearchPage(fullSource, activeSearch, page = page, reset = true)
            return
        }
        val kindUrl = modernState.selectedKind?.url?.takeIf(String::isNotBlank) ?: return
        loadModernBooksPage(fullSource, kindUrl, page = page, reset = true)
    }

    private fun retryModernContent() {
        val fullSource = modernFullSource ?: return
        val failed = modernFailedPage ?: return
        if (modernState.isContentLoading) return
        val searchKeyword = failed.searchQuery
        if (searchKeyword != null) {
            if (!modernState.isSearchMode || modernState.activeSearchQuery != searchKeyword) return
            loadModernSearchPage(fullSource, searchKeyword, page = failed.page, reset = failed.reset)
        } else {
            if (modernState.isSearchMode || modernState.selectedKind?.url != failed.kindUrl) return
            loadModernBooksPage(fullSource, failed.kindUrl, page = failed.page, reset = failed.reset)
        }
    }

    private fun loadModernBooksPage(
        source: BookSource,
        kindUrl: String,
        page: Int,
        reset: Boolean,
        isPullRefresh: Boolean = false,
    ) = executeModernBooksRequest(
        source = source,
        kindUrl = kindUrl,
        searchKeyword = null,
        page = page,
        reset = reset,
        isPullRefresh = isPullRefresh,
    )

    private fun loadModernSearchPage(
        source: BookSource,
        keyword: String,
        page: Int,
        reset: Boolean,
        isPullRefresh: Boolean = false,
    ) = executeModernBooksRequest(
        source = source,
        kindUrl = "",
        searchKeyword = keyword,
        page = page,
        reset = reset,
        isPullRefresh = isPullRefresh,
    )

    private fun executeModernBooksRequest(
        source: BookSource,
        kindUrl: String,
        searchKeyword: String?,
        page: Int,
        reset: Boolean,
        isPullRefresh: Boolean = false,
    ) {
        val requestId = ++modernRequestId
        modernFailedPage = null
        modernBooksJob?.cancel()
        modernState = modernState.copy(
            isRefreshing = isPullRefresh,
            isContentLoading = true,
            contentError = null,
        )
        modernBooksJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val incoming = withContext(IO) {
                    withTimeout(45_000L) {
                        if (searchKeyword != null) {
                            WebBook.searchBookAwait(source, searchKeyword, page)
                        } else {
                            WebBook.exploreBookAwait(source, kindUrl, page)
                        }
                    }
                }
                if (requestId != modernRequestId) return@launch
                if (incoming.isNotEmpty()) {
                    BookSourceReachabilityStore.markReachable(source.bookSourceUrl)
                    withContext(IO) {
                        runCatching { appDb.searchBookDao.insert(*incoming.toTypedArray()) }
                    }
                }
                val previous = if (reset) emptyList() else modernState.books
                val existingUrls = previous.mapTo(hashSetOf()) { it.bookUrl }
                val fresh = incoming.filter { it.bookUrl !in existingUrls }
                val merged = if (reset) incoming.distinctBy { it.bookUrl } else (previous + fresh)
                val hasMore = incoming.isNotEmpty() && (reset || fresh.isNotEmpty())
                val updatedBookPages = buildMap {
                    if (!reset) putAll(modernState.bookPages)
                    incoming.forEach { book ->
                        if (book.bookUrl !in this) {
                            put(book.bookUrl, page)
                        }
                    }
                }
                modernState = modernState.copy(
                    books = merged,
                    bookPages = updatedBookPages,
                    firstLoadedPage = if (reset) page else modernState.firstLoadedPage,
                    lastLoadedPage = if (hasMore || reset) page else modernState.lastLoadedPage,
                    isRefreshing = false,
                    isContentLoading = false,
                    hasMore = hasMore,
                    contentError = null,
                    selectionRevision = if (reset) modernState.selectionRevision + 1 else modernState.selectionRevision,
                )
                if (merged.isNotEmpty()) {
                    applyCachedModernBookTitles(merged)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (requestId != modernRequestId) return@launch
                if (reset) {
                    BookSourceReachabilityStore.markUnreachable(source.bookSourceUrl)
                }
                modernFailedPage = ModernFailedPage(page, reset, kindUrl, searchKeyword)
                modernState = modernState.copy(
                    isRefreshing = false,
                    isContentLoading = false,
                    contentError = e.localizedMessage ?: "加载失败",
                )
            }
        }
    }

    private fun openBookInfo(book: SearchBook) {
        cancelModernTranslation()
        startActivity<BookInfoActivity> {
            putExtra("name", book.name)
            putExtra("author", book.author)
            putExtra("bookUrl", book.bookUrl)
        }
    }

    private fun toggleSource(source: BookSourcePart) {
        if (expandedSourceUrl == source.bookSourceUrl) {
            expandedSourceUrl = null
            return
        }
        expandedSourceUrl = source.bookSourceUrl
        loadKinds(source)
    }

    private fun openSourceDefault(source: BookSourcePart) {
        val cachedKinds = kindsBySource[source.bookSourceUrl]
        if (cachedKinds != null) {
            openDefaultKind(source, cachedKinds)
        } else {
            loadKinds(source) { openDefaultKind(source, it) }
        }
    }

    private fun loadKinds(
        source: BookSourcePart,
        onLoaded: ((List<ExploreKind>) -> Unit)? = null
    ) {
        val sourceUrl = source.bookSourceUrl
        kindsBySource[sourceUrl]?.let {
            onLoaded?.invoke(it)
            return
        }
        if (loadingSources[sourceUrl] == true) return
        kindJobs[sourceUrl]?.cancel()
        loadingSources[sourceUrl] = true
        kindJobs[sourceUrl] = viewLifecycleOwner.lifecycleScope.launch {
            runCatching { source.exploreKinds() }
                .onSuccess {
                    if (it.any { kind -> kind.title.startsWith("ERROR:") }) {
                        BookSourceReachabilityStore.markUnreachable(sourceUrl)
                    }
                    kindsBySource[sourceUrl] = it
                    onLoaded?.invoke(it)
                }
                .onFailure {
                    BookSourceReachabilityStore.markUnreachable(sourceUrl)
                    AppLog.put("加载发现分类失败", it)
                    toastOnUi(it.localizedMessage ?: getString(R.string.can_not_open))
                }
            loadingSources.remove(sourceUrl)
            kindJobs.remove(sourceUrl)
        }
    }

    private fun openDefaultKind(source: BookSourcePart, kinds: List<ExploreKind>) {
        val errorKind = kinds.firstOrNull { it.title.startsWith("ERROR:") }
        val hasDetailContent = kinds.any {
            it.isOpenableExploreCategory() ||
                    it.type == Type.button ||
                    it.type == Type.text ||
                    it.type == Type.toggle ||
                    it.type == Type.select
        }
        when {
            errorKind != null -> {
                showDialogFragment(TextDialog("ERROR", errorKind.url.orEmpty()))
            }

            hasDetailContent -> openExplore(
                sourceUrl = source.bookSourceUrl,
                sourceName = source.bookSourceName
            )

            else -> toastOnUi(R.string.explore_direct_entry_empty)
        }
    }

    private fun openExploreKind(source: BookSourcePart, kind: ExploreKind) {
        openExplore(
            sourceUrl = source.bookSourceUrl,
            sourceName = source.bookSourceName,
            exploreName = kind.title,
            exploreUrl = kind.url
        )
    }

    private fun openExplore(
        sourceUrl: String,
        sourceName: String,
        exploreName: String? = null,
        exploreUrl: String? = null
    ) {
        startActivity<ExploreShowActivity> {
            putExtra(ExploreShowActivity.EXTRA_SOURCE_URL, sourceUrl)
            putExtra(ExploreShowActivity.EXTRA_SOURCE_NAME, sourceName)
            putExtra(ExploreShowActivity.EXTRA_EXPLORE_NAME, exploreName)
            putExtra(ExploreShowActivity.EXTRA_EXPLORE_URL, exploreUrl)
        }
    }

    private fun handleSourceAction(source: BookSourcePart, actionId: Int) {
        when (actionId) {
            R.id.menu_edit -> startActivity<BookSourceEditActivity> {
                putExtra("sourceUrl", source.bookSourceUrl)
            }

            R.id.menu_top -> viewModel.topSource(source)
            R.id.menu_search -> SearchActivity.start(requireContext(), source)
            R.id.menu_login -> startActivity<SourceLoginActivity> {
                putExtra("type", "bookSource")
                putExtra("key", source.bookSourceUrl)
            }

            R.id.menu_refresh -> refreshSource(source)
            R.id.menu_del -> deleteSource(source)
        }
    }

    private fun refreshSource(source: BookSourcePart) {
        val sourceUrl = source.bookSourceUrl
        kindJobs[sourceUrl]?.cancel()
        loadingSources[sourceUrl] = true
        kindJobs[sourceUrl] = viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                source.clearExploreKindsCache()
                kindsBySource.remove(sourceUrl)
                if (expandedSourceUrl == sourceUrl) source.exploreKinds() else null
            }.onSuccess { kinds ->
                if (kinds != null) kindsBySource[sourceUrl] = kinds
                if (modernStyle && modernState.selectedSourceUrl == sourceUrl) {
                    selectModernSource(source, forceReload = true)
                }
            }.onFailure {
                AppLog.put("刷新发现分类失败", it)
                toastOnUi(it.localizedMessage ?: getString(R.string.can_not_open))
            }
            loadingSources.remove(sourceUrl)
            kindJobs.remove(sourceUrl)
        }
    }

    private fun deleteSource(source: BookSourcePart) {
        alert(R.string.draw) {
            setMessage(getString(R.string.sure_del) + "\n" + source.bookSourceName)
            noButton()
            yesButton { viewModel.deleteSource(source) }
        }
    }

    override fun onResume() {
        super.onResume()
        (activity as? MainActivity)?.resolveFloatingBottomContentInset {
            bottomInsetPx = it
        }
        val persistedLayoutMode = io.legado.app.ui.book.explore.ExploreShowLayoutMode.from(
            AppConfig.exploreShowLayoutMode
        )
        if (modernState.layoutMode != persistedLayoutMode) {
            modernState = modernState.copy(
                layoutMode = persistedLayoutMode,
            )
        }
        applyCachedModernBookTitles(modernState.books)
        if (modernStyle && modernState.selectedSourceUrl != null) {
            val targetUrl = modernState.selectedSourceUrl
            viewLifecycleOwner.lifecycleScope.launch {
                val refreshed = withContext(IO) {
                    targetUrl?.let { appDb.bookSourceDao.getBookSource(it) }
                }
                if (refreshed != null && modernState.selectedSourceUrl == refreshed.bookSourceUrl) {
                    modernFullSource = refreshed
                    val nextCanSearch = refreshed.supportsModernSearch()
                    modernState = modernState.copy(
                        source = refreshed,
                        sourceName = refreshed.bookSourceName,
                        canSearch = nextCanSearch,
                    )
                    if (!nextCanSearch && modernState.isSearchMode) {
                        exitModernSearch()
                    }
                }
            }
        }
        val currentDedupeMode = AppConfig.bookSourceDedupeMode
        if (currentDedupeMode != appliedDedupeMode) {
            appliedDedupeMode = currentDedupeMode
            upExploreData()
        }
    }

    override fun onPause() {
        cancelModernTranslation()
        if (this::composeView.isInitialized) composeView.clearFocus()
        saveExploreInfoMaps()
        super.onPause()
    }

    private fun saveExploreInfoMaps() {
        val infoMaps = ExploreInfoStore.infoMapList.snapshot()
            .filter { (_, infoMap) -> infoMap.needSave }
        viewLifecycleOwner.lifecycleScope.launch {
            infoMaps.map { (_, infoMap) ->
                launch(IO) { infoMap.saveNow() }
            }.joinAll()
        }
    }

    override fun onDestroyView() {
        kindJobs.values.forEach { it.cancel() }
        kindJobs.clear()
        modernSourceJob?.cancel()
        modernBooksJob?.cancel()
        modernTranslateJob?.cancel()
        super.onDestroyView()
    }

    fun dismissCategoriesPopup() {
        cancelModernTranslation()
        dismissCategoriesToken++
    }

    fun compressExplore() {
        dismissCategoriesToken++
        if (expandedSourceUrl != null) {
            expandedSourceUrl = null
        } else {
            scrollToTopToken++
        }
    }
}
