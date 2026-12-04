package io.legado.app.ui.main.bookshelf.style1

import android.graphics.Rect
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.Scroller
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.constant.IntentAction
import io.legado.app.data.AppDatabase
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookCharacterProfile
import io.legado.app.data.entities.BookGroup
import io.legado.app.data.entities.BookSource
import io.legado.app.help.book.BrowseHistoryStore
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.menuCapabilities
import io.legado.app.help.book.removeType
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.BookshelfHomeMode
import io.legado.app.help.config.BookshelfLayoutMode
import io.legado.app.help.config.LocalConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.BookCacheManager
import io.legado.app.model.CacheBook
import io.legado.app.model.ReadBook
import io.legado.app.model.ReadManga
import io.legado.app.model.SourceCallBack
import io.legado.app.model.localBook.LocalBook
import io.legado.app.model.remote.WebDavBookLocation
import io.legado.app.model.webBook.WebBook
import io.legado.app.service.ExportBookService
import io.legado.app.ui.book.audio.AudioPlayActivity
import io.legado.app.ui.book.changesource.ChangeBookSourceDialog
import io.legado.app.ui.book.changesource.ChangeBookSourceDrawer
import io.legado.app.ui.book.character.BookCharacterActivity
import io.legado.app.ui.book.explore.ExploreShowLayoutMode
import io.legado.app.ui.book.group.GroupManageDialog
import io.legado.app.ui.book.import.remote.RemoteBookActivity
import io.legado.app.ui.book.info.BookAiAssistantLauncher
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.book.manage.BookshelfManageActivity
import io.legado.app.ui.book.manage.ExportSettingsDialog
import io.legado.app.ui.book.manage.ExportSettingsResult
import io.legado.app.ui.book.read.aloud.ReadAloudLauncher
import io.legado.app.ui.book.readRecord.BrowseHistoryActivity
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.design.components.compose.NgMenuSelectionStyle
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui.main.bookshelf.BaseBookshelfFragment
import io.legado.app.ui.main.bookshelf.BookshelfBookActionSheet
import io.legado.app.ui.main.bookshelf.BookshelfBookGroupSheet
import io.legado.app.ui.main.bookshelf.BookshelfDockGroup
import io.legado.app.ui.main.bookshelf.SimulatedReadingDialog
import io.legado.app.ui.main.bookshelf.style1.books.BookshelfBooksScreen
import io.legado.app.ui.main.bookshelfGroupSettleDuration
import io.legado.app.ui.main.pageSwipeSettleInterpolator
import io.legado.app.ui.main.shouldRegrabBookshelfSwipe
import io.legado.app.utils.ACache
import io.legado.app.utils.SelectDirectoryContract
import io.legado.app.utils.cnCompare
import io.legado.app.utils.dpToPx
import io.legado.app.utils.flowWithLifecycleAndDatabaseChangeFirst
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.longSnackbar
import io.legado.app.utils.observeEvent
import io.legado.app.utils.postEvent
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.startService
import io.legado.app.utils.statusBarHeight
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 书架界面（单全屏 ComposeView 架构，与发现页同构）
 */
class BookshelfFragment1() : BaseBookshelfFragment(0),
    BookshelfBookActionSheet.Callback,
    ChangeBookSourceDialog.CallBack,
    ExportSettingsDialog.Callback,
    SimulatedReadingDialog.Callback {

    companion object {
        private const val SORT_MENU_ID_OFFSET = 1000
        private val sortValues = intArrayOf(4, 0, 1, 2, 3, 5)
    }

    constructor(position: Int) : this() {
        val bundle = Bundle()
        bundle.putInt("position", position)
        arguments = bundle
    }

    private lateinit var composeView: ComposeView
    private val bookGroups = mutableListOf<BookGroup>()
    private val booksByGroupId = mutableStateMapOf<Long, List<Book>>()

    private class GroupSwipe(
        val direction: Int,
        val targetIndex: Int,
        val targetGroup: BookGroup,
        val width: Int,
        var offset: Float = 0f,
        var dragStartOffset: Float = 0f,
        var releaseCommit: Boolean = false,
    ) {
        val settleOffset: Int get() = if (releaseCommit) -direction * width else 0
    }

    private var groupSwipe: GroupSwipe? = null
    private var groupSwipeFrame: Runnable? = null
    private var groupSwipeTargetJob: Job? = null
    private var swipeOffsetPx by mutableFloatStateOf(0f)
    private var swipeDirection by mutableIntStateOf(0)
    private var swipeWidthPx by mutableIntStateOf(0)
    private var swipeTargetGroup by mutableStateOf<BookGroup?>(null)
    private var contentPanelWidthPx = 0
    private var contentPanelBounds: Rect? = null
    private var floatingDockBounds: Rect? = null

    private var groupGridBooks: List<Book> = emptyList()
    private var groupGridCustomGroupMask: Long = 0L
    private var groupGridFolders by mutableStateOf<List<BookshelfGroupFolder>>(emptyList())
    private var bottomInsetPx by mutableIntStateOf(0)
    private var scrollToTopToken by mutableLongStateOf(0L)
    private var groupGridScrollToTopToken by mutableLongStateOf(0L)
    private var showGroupGrid by mutableStateOf(
        AppConfig.bookshelfHomeMode == BookshelfHomeMode.GROUP_GRID
    )
    private var dockGroups by mutableStateOf<List<BookshelfDockGroup>>(emptyList())
    private var selectedGroupIndex by mutableIntStateOf(0)
    private var dockContentTopInsetPx by mutableIntStateOf(0)

    // 书籍列表展示与操作状态（原 BooksFragment 状态上移收敛）
    private var layoutMode by mutableStateOf(AppConfig.activeBookshelfLayoutMode)
    private var layoutProfile by mutableStateOf(AppConfig.getBookshelfLayoutProfile(layoutMode))
    private var showReadingProgress by mutableStateOf(AppConfig.bookshelfShowReadingProgress)
    private var highlightUnread by mutableStateOf(AppConfig.bookshelfHighlightUnread)
    private var showGridBackground by mutableStateOf(AppConfig.bookshelfGridBackground)
    private var isTocRefreshing by mutableStateOf(false)
    private var isCoverRefreshing by mutableStateOf(false)
    private var coverRefreshJob: Job? = null
    private var bookItems by mutableStateOf<List<Book>>(
        emptyList(),
        referentialEqualityPolicy(),
    )
    private var coverRevision by mutableIntStateOf(0)
    private var lastUpdateTick by mutableLongStateOf(System.currentTimeMillis())
    private var updatingBookUrls by mutableStateOf<Set<String>>(emptySet())
    private var booksFlowJob: Job? = null
    private var upLastUpdateTimeJob: Job? = null
    private var subscribedGroupId: Long? = null
    private var subscribedBookSort: Int? = null

    private var actionBook: Book? = null
    private var tocBook: Book? = null
    private var exportBook: Book? = null
    private var pendingExportSettings = ExportSettingsResult()
    private val exportBookPathKey = "exportBookPath"

    private val tocActivityResult = registerForActivityResult(TocActivityResult()) { result ->
        val book = tocBook ?: return@registerForActivityResult
        tocBook = null
        result ?: return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            val chapterChanged = result[2] as Boolean
            val updatedBook = withContext(IO) {
                appDb.bookDao.getBook(book.bookUrl)?.apply {
                    durChapterIndex = result[0] as Int
                    durChapterPos = result[1] as Int
                    durVolumeIndex = result[3] as Int
                    chapterInVolumeIndex = result[4] as Int
                    appDb.bookDao.update(this)
                }
            } ?: return@launch
            startActivityForBook(updatedBook) {
                putExtra("chapterChanged", chapterChanged)
                val bookmarkTime = result.getOrNull(5) as? Long ?: -1L
                if (bookmarkTime >= 0) putExtra("bookmarkTime", bookmarkTime)
            }
        }
    }

    private val exportDir = registerForActivityResult(SelectDirectoryContract()) { result ->
        val book = exportBook ?: return@registerForActivityResult
        result.uri?.let { uri ->
            val path = if (uri.isContentScheme()) uri.toString() else uri.path ?: uri.toString()
            ACache.get().put(exportBookPathKey, path)
            startExportBook(book, path, pendingExportSettings)
        }
    }

    override val groupId: Long get() = selectedGroup?.groupId ?: BookGroup.IdAll

    override val books: List<Book> get() = bookItems

    override var onlyUpdateRead = false

    private val selectedGroup: BookGroup?
        get() = bookGroups.getOrNull(selectedGroupIndex)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        composeView = ComposeView(requireContext()).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
            )
        }
        return composeView
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        activityViewModel.isTocRefreshing.observe(viewLifecycleOwner) { isTocRefreshing = it }
        initView()
        initBookGroupData()
    }

    private fun initView() {
        updateFloatingDockSettings()
        updateGroupGridVisibility()
        (activity as? MainActivity)?.resolveFloatingBottomContentInset { inset ->
            bottomInsetPx = inset
        }
        composeView.setContent {
            NgAppTheme {
                val density = LocalDensity.current
                val hostView = LocalView.current
                val liveBottomInsetPx = (activity as? MainActivity)
                    ?.bottomContentInsetPx
                    ?.collectAsState()
                    ?.value ?: bottomInsetPx
                val bottomInset = with(density) { liveBottomInsetPx.toDp() }
                val activeGroup = selectedGroup
                val activeGroupId = activeGroup?.groupId ?: BookGroup.IdAll
                val activeGroupName = activeGroup?.groupName.orEmpty()
                val activeRefreshEnabled = (activeGroup?.enableRefresh ?: true) && bookItems.isNotEmpty()
                val neighborGroup = swipeTargetGroup

                Column(modifier = Modifier.fillMaxSize()) {
                    BookshelfScreen(
                        dockGroups = dockGroups,
                        selectedGroupIndex = selectedGroupIndex,
                        groupGridMode = showGroupGrid,
                        dockContentTopInsetPx = dockContentTopInsetPx,
                        onHistoryClick = {
                            startActivity<BrowseHistoryActivity>()
                        },
                        onSearchClick = {
                            SearchActivity.start(requireContext(), null)
                        },
                        onGroupClick = { index ->
                            selectGroup(index, showReselectionFeedback = true)
                        },
                        onGroupLongClick = { index ->
                            bookGroups.getOrNull(index)?.let { group ->
                                if (group.groupId != BookGroup.IdRoot) {
                                    showDialogFragment(GroupManageDialog.forEdit(group))
                                }
                            }
                        },
                        onManageClick = ::openBookshelfManage,
                        onOpenSortMenu = ::sortMenuItems,
                        onSortMenuItemClick = { itemId ->
                            updateBookSort(itemId - SORT_MENU_ID_OFFSET)
                        },
                        onMenuItemClick = ::onBookshelfMenuItemClick,
                        onFloatingDockBoundsChanged = { bounds ->
                            floatingDockBounds = bounds
                        },
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clipToBounds()
                            .onGloballyPositioned { coordinates ->
                                val bounds = coordinates.boundsInRoot()
                                val hostLocation = IntArray(2)
                                hostView.getLocationOnScreen(hostLocation)
                                contentPanelBounds = Rect(
                                    hostLocation[0] + bounds.left.roundToInt(),
                                    hostLocation[1] + bounds.top.roundToInt(),
                                    hostLocation[0] + bounds.right.roundToInt(),
                                    hostLocation[1] + bounds.bottom.roundToInt(),
                                )
                                val newWidth = coordinates.size.width
                                if (newWidth > 0 && newWidth != contentPanelWidthPx) {
                                    contentPanelWidthPx = newWidth
                                    if (groupSwipe != null) {
                                        resetGroupSwipe()
                                    }
                                }
                            },
                    ) {
                        if (showGroupGrid) {
                            BookshelfGroupGrid(
                                folders = groupGridFolders,
                                bottomInset = bottomInset,
                                scrollToTopToken = groupGridScrollToTopToken,
                                onOpenBook = ::openBookFromGroupGrid,
                                onOpenBookInfo = ::openBookInfoFromGroupGrid,
                            )
                        } else {
                            val isSwiping = neighborGroup != null && swipeDirection != 0 && swipeWidthPx > 0
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        translationX = if (isSwiping) swipeOffsetPx else 0f
                                    },
                            ) {
                                key(activeGroupId) {
                                    BookshelfBooksScreen(
                                        groupId = activeGroupId,
                                        groupName = activeGroupName,
                                        availableGroups = dockGroups,
                                        onSelectGroup = ::selectGroupById,
                                        books = bookItems,
                                        layoutMode = layoutMode,
                                        columns = layoutProfile.columns,
                                        spacing = layoutProfile.spacing,
                                        showBookName = layoutProfile.showBookName,
                                        coverRadius = layoutProfile.coverRadius,
                                        showUnread = layoutProfile.showUnread,
                                        highlightUnread = highlightUnread,
                                        showLastUpdateTime = layoutProfile.showLastUpdateTime,
                                        showReadingProgress = showReadingProgress,
                                        showGridBackground = showGridBackground,
                                        bottomInset = bottomInset,
                                        scrollToTopToken = scrollToTopToken,
                                        coverRevision = coverRevision,
                                        lastUpdateTick = lastUpdateTick,
                                        isEInk = AppConfig.isEInkMode,
                                        updatingBookUrls = updatingBookUrls,
                                        refreshEnabled = activeRefreshEnabled,
                                        isRefreshing = isTocRefreshing || isCoverRefreshing,
                                        onRefresh = {
                                            activityViewModel.upToc(bookItems, onlyUpdateRead)
                                        },
                                        onManualRefresh = ::refreshBookshelfCoversAndContent,
                                        onLayoutModeChange = ::updateLayoutMode,
                                        onOpenBook = ::open,
                                        onOpenBookInfo = ::openBookInfo,
                                        onOpenBookActions = ::openBookActions,
                                        onSwipeRemoveBook = ::removeBookToBrowseHistory,
                                    )
                                }
                            }
                            if (isSwiping && neighborGroup != null) {
                                val targetBooks = booksByGroupId[neighborGroup.groupId].orEmpty()
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            translationX = swipeOffsetPx + swipeDirection * swipeWidthPx
                                        },
                                ) {
                                    key(neighborGroup.groupId) {
                                        BookshelfBooksScreen(
                                            groupId = neighborGroup.groupId,
                                            groupName = neighborGroup.groupName,
                                            availableGroups = dockGroups,
                                            onSelectGroup = ::selectGroupById,
                                            books = targetBooks,
                                            layoutMode = layoutMode,
                                            columns = layoutProfile.columns,
                                            spacing = layoutProfile.spacing,
                                            showBookName = layoutProfile.showBookName,
                                            coverRadius = layoutProfile.coverRadius,
                                            showUnread = layoutProfile.showUnread,
                                            highlightUnread = highlightUnread,
                                            showLastUpdateTime = layoutProfile.showLastUpdateTime,
                                            showReadingProgress = showReadingProgress,
                                            showGridBackground = showGridBackground,
                                            bottomInset = bottomInset,
                                            scrollToTopToken = 0L,
                                            coverRevision = coverRevision,
                                            lastUpdateTick = lastUpdateTick,
                                            isEInk = AppConfig.isEInkMode,
                                            updatingBookUrls = updatingBookUrls,
                                            refreshEnabled = false,
                                            isRefreshing = false,
                                            onRefresh = {},
                                            onManualRefresh = {},
                                            onLayoutModeChange = ::updateLayoutMode,
                                            onOpenBook = ::open,
                                            onOpenBookInfo = ::openBookInfo,
                                            onOpenBookActions = ::openBookActions,
                                            onSwipeRemoveBook = ::removeBookToBrowseHistory,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        initGroupGridData()
        startLastUpdateTimeJob()
    }

    private fun initGroupGridData() {
        viewLifecycleOwner.lifecycleScope.launch {
            appDb.bookDao.flowByGroup(BookGroup.IdAll)
                .catch { AppLog.put("书架分组网格加载书籍失败", it) }
                .collect { books ->
                    groupGridBooks = books
                    updateGroupGridFolders()
                }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            appDb.bookGroupDao.flowAll()
                .catch { AppLog.put("书架分组网格加载完整分组失败", it) }
                .collect { groups ->
                    groupGridCustomGroupMask = groups.customGroupMask()
                    updateGroupGridFolders()
                }
        }
        updateGroupGridVisibility()
    }

    private fun updateGroupGridFolders() {
        groupGridFolders = buildBookshelfGroupFolders(
            groups = bookGroups,
            books = groupGridBooks,
            allCustomGroupMask = groupGridCustomGroupMask,
        )
    }

    private fun openBookFromGroupGrid(book: Book) {
        startActivityForBook(book)
    }

    private fun openBookInfoFromGroupGrid(book: Book) {
        startActivity<BookInfoActivity> {
            putExtra("name", book.name)
            putExtra("author", book.author)
        }
    }

    private fun updateGroupGridVisibility() {
        showGroupGrid = AppConfig.bookshelfHomeMode == BookshelfHomeMode.GROUP_GRID
    }

    fun back(): Boolean = false

    fun isTouchInContentPanel(rawX: Float, rawY: Float): Boolean {
        return contentPanelBounds?.contains(rawX.toInt(), rawY.toInt()) == true
    }

    fun isTouchInFloatingDock(rawX: Float, rawY: Float): Boolean {
        return floatingDockBounds?.contains(rawX.toInt(), rawY.toInt()) == true
    }

    private fun updateFloatingDockSettings() {
        dockContentTopInsetPx = requireContext().statusBarHeight
    }

    override fun onResume() {
        super.onResume()
        updateFloatingDockSettings()
        if (bookGroups.isEmpty()) return
        val visibleGroupIndex = resolveVisibleGroupIndex(selectedGroupIndex)
        if (visibleGroupIndex != selectedGroupIndex) {
            selectGroup(visibleGroupIndex, force = true)
        } else {
            selectedGroup?.let { group ->
                ensureBooksFlow(group)
            }
        }
    }

    override fun onPause() {
        resetGroupSwipe()
        super.onPause()
    }

    private fun openBookshelfManage() {
        startActivity<BookshelfManageActivity> {
            putExtra("groupId", groupId)
        }
    }

    private fun sortMenuItems(): List<NgExpandableActionMenuItem> {
        val currentSort = currentBookSort()
        return sortValues.map { sort ->
            NgExpandableActionMenuItem(
                itemId = SORT_MENU_ID_OFFSET + sort,
                titleRes = sortLabelRes(sort),
                iconRes = sortIconRes(sort),
                checked = sort == currentSort,
                selectionStyle = NgMenuSelectionStyle.COMPACT_CHECK,
            )
        }
    }

    private fun updateBookSort(sort: Int) {
        selectedGroup?.let { group ->
            if (group.bookSort >= 0) {
                group.bookSort = sort
                appDb.bookGroupDao.update(group)
            } else {
                AppConfig.bookshelfSort = sort
            }
        } ?: run {
            AppConfig.bookshelfSort = sort
        }
        upSort()
    }

    private fun currentBookSort(): Int {
        return selectedGroup?.getRealBookSort() ?: AppConfig.bookshelfSort
    }

    private fun sortLabelRes(sort: Int): Int {
        return when (sort) {
            1 -> R.string.bookshelf_px_1
            2 -> R.string.bookshelf_px_2
            3 -> R.string.bookshelf_px_3
            4 -> R.string.bookshelf_px_4
            5 -> R.string.bookshelf_px_5
            else -> R.string.bookshelf_px_0
        }
    }

    private fun sortIconRes(sort: Int): Int {
        return when (sort) {
            0 -> R.drawable.ic_history
            1 -> R.drawable.ic_update
            2 -> R.drawable.ic_ai_capability_text
            3 -> R.drawable.ic_drag_handle
            5 -> R.drawable.ic_author
            else -> R.drawable.ic_baseline_sort_24
        }
    }

    private fun onBookshelfMenuItemClick(itemId: Int) {
        handleBookshelfMenuItem(itemId)
    }

    private fun sortBooks(list: List<Book>, bookSort: Int): List<Book> {
        return when (bookSort) {
            1 -> list.sortedByDescending { it.latestChapterTime }
            2 -> list.sortedWith { o1, o2 -> o1.name.cnCompare(o2.name) }
            3 -> list.sortedBy { it.order }
            // 综合排序 issue #3192
            4 -> list.sortedByDescending { max(it.latestChapterTime, it.durChapterTime) }
            // 按作者排序
            5 -> list.sortedWith { o1, o2 -> o1.author.cnCompare(o2.author) }
            else -> list.sortedByDescending { it.durChapterTime }
        }
    }

    private fun ensureBooksFlow(group: BookGroup, force: Boolean = false) {
        val targetSort = group.getRealBookSort()
        if (!force &&
            booksFlowJob?.isActive == true &&
            subscribedGroupId == group.groupId &&
            subscribedBookSort == targetSort
        ) {
            return
        }
        subscribedGroupId = group.groupId
        subscribedBookSort = targetSort
        onlyUpdateRead = group.onlyUpdateRead
        booksByGroupId[group.groupId]?.let { cached ->
            bookItems = cached
        }
        booksFlowJob?.cancel()
        booksFlowJob = viewLifecycleOwner.lifecycleScope.launch {
            appDb.bookDao.flowByGroup(group.groupId).map { list ->
                sortBooks(list, targetSort)
            }.flowWithLifecycleAndDatabaseChangeFirst(
                viewLifecycleOwner.lifecycle,
                Lifecycle.State.RESUMED,
                AppDatabase.BOOK_TABLE_NAME
            ).catch {
                AppLog.put("书架更新出错", it)
            }.conflate().flowOn(Dispatchers.Default).collect { list ->
                booksByGroupId[group.groupId] = list
                if (selectedGroup?.groupId == group.groupId) {
                    bookItems = list
                    updatingBookUrls = list.asSequence()
                        .map(Book::bookUrl)
                        .filter(activityViewModel::isUpdate)
                        .toSet()
                }
                delay(100)
            }
        }
    }

    private fun startLastUpdateTimeJob() {
        upLastUpdateTimeJob?.cancel()
        if (!layoutProfile.showLastUpdateTime || layoutMode != BookshelfLayoutMode.LIST) {
            return
        }
        upLastUpdateTimeJob = viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (isActive) {
                    lastUpdateTick = System.currentTimeMillis()
                    delay(30 * 1000)
                }
            }
        }
    }

    private fun updateLayoutMode(mode: ExploreShowLayoutMode) {
        if (mode == ExploreShowLayoutMode.LIST) {
            AppConfig.selectBookshelfLayoutMode(BookshelfLayoutMode.LIST)
            layoutMode = BookshelfLayoutMode.LIST
            layoutProfile = AppConfig.getBookshelfLayoutProfile(BookshelfLayoutMode.LIST)
        } else {
            AppConfig.selectBookshelfLayoutMode(BookshelfLayoutMode.GRID)
            val currentGrid = AppConfig.getBookshelfLayoutProfile(BookshelfLayoutMode.GRID)
            AppConfig.setBookshelfLayoutProfile(
                BookshelfLayoutMode.GRID,
                currentGrid.copy(columns = mode.columns),
            )
            layoutMode = BookshelfLayoutMode.GRID
            layoutProfile = AppConfig.getBookshelfLayoutProfile(BookshelfLayoutMode.GRID)
        }
        postEvent(EventBus.BOOKSHELF_REFRESH, "")
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun refreshBookshelfCoversAndContent() {
        val currentList = bookItems
        if (currentList.isEmpty()) return
        if (coverRefreshJob?.isActive == true) return
        coverRevision++
        val refreshAllowed = selectedGroup?.enableRefresh ?: true
        if (refreshAllowed) {
            activityViewModel.upToc(currentList, onlyUpdateRead)
        }
        val onlineBooks = currentList.filter { !it.isLocal }
        if (onlineBooks.isEmpty()) {
            toastOnUi("已刷新本地书架封面")
            return
        }
        isCoverRefreshing = true
        coverRefreshJob = viewLifecycleOwner.lifecycleScope.launch(IO) {
            var updatedCount = 0
            try {
                val workerDispatcher = IO.limitedParallelism(4)
                coroutineScope {
                    onlineBooks.map { book ->
                        async(workerDispatcher) {
                            runCatching {
                                val source = appDb.bookSourceDao.getBookSource(book.origin) ?: return@runCatching false
                                val refreshed = book.copy()
                                WebBook.getBookInfoAwait(source, refreshed)
                                val latest = appDb.bookDao.getBook(book.bookUrl) ?: return@runCatching false
                                var changed = false
                                if (!refreshed.coverUrl.isNullOrBlank() && refreshed.coverUrl != latest.coverUrl) {
                                    latest.coverUrl = refreshed.coverUrl
                                    changed = true
                                }
                                if (!refreshed.intro.isNullOrBlank() && refreshed.intro != latest.intro) {
                                    latest.intro = refreshed.intro
                                    changed = true
                                }
                                if (!refreshed.kind.isNullOrBlank() && refreshed.kind != latest.kind) {
                                    latest.kind = refreshed.kind
                                    changed = true
                                }
                                if (!refreshed.latestChapterTitle.isNullOrBlank() &&
                                    refreshed.latestChapterTitle != latest.latestChapterTitle
                                ) {
                                    latest.latestChapterTitle = refreshed.latestChapterTitle
                                    changed = true
                                }
                                if (changed) {
                                    appDb.bookDao.update(latest)
                                }
                                changed
                            }.getOrDefault(false)
                        }
                    }.awaitAll().count { it }.also { updatedCount = it }
                }
            } finally {
                withContext(Dispatchers.Main) {
                    coverRevision++
                    isCoverRefreshing = false
                    toastOnUi(
                        if (updatedCount > 0) {
                            "已手动更新 $updatedCount 本书籍的封面与内容"
                        } else {
                            "书架封面与内容已刷新"
                        }
                    )
                }
            }
        }
    }

    @Synchronized
    override fun upGroup(data: List<BookGroup>) {
        if (data.isEmpty()) {
            appDb.bookGroupDao.enableGroup(BookGroup.IdAll)
        } else {
            val visibleGroups = data
            if (visibleGroups != bookGroups) {
                val selectedGroupId = selectedGroup?.groupId
                resetGroupSwipe()
                bookGroups.clear()
                bookGroups.addAll(visibleGroups)
                dockGroups = visibleGroups.map { group ->
                    BookshelfDockGroup(
                        groupId = group.groupId,
                        name = group.groupName,
                    )
                }
                updateGroupGridFolders()
                selectSavedGroup(selectedGroupId)
            }
        }
    }

    override fun upSort() {
        selectedGroup?.let { group ->
            ensureBooksFlow(group, force = true)
        }
    }

    private fun selectSavedGroup(selectedGroupId: Long?) {
        if (bookGroups.isEmpty()) return
        val targetPosition = resolveUpdatedBookshelfGroupIndex(
            groups = bookGroups,
            selectedGroupId = selectedGroupId,
            savedPosition = AppConfig.saveTabPosition,
        )
        selectGroup(targetPosition, force = true)
    }

    private fun resolveVisibleGroupIndex(index: Int): Int {
        return index.coerceIn(0, bookGroups.lastIndex)
    }

    fun canSwipeGroup(direction: Int): Boolean =
        view != null && isResumed && !showGroupGrid &&
            direction in listOf(-1, 1) && selectedGroupIndex + direction in bookGroups.indices

    /** Complete the pending landing, or grab the pair for a drag directed back into it. */
    internal fun prepareGroupSwipe(direction: Int? = null): Int {
        if (!isResumed) return 0
        val swipe = groupSwipe
        if (swipe != null && groupSwipeFrame != null) {
            if (shouldRegrabBookshelfSwipe(direction, swipe.direction, swipe.releaseCommit) &&
                abs(swipe.settleOffset - swipe.offset) > 2.dpToPx()
            ) {
                stopGroupSwipeAnimation()
                swipe.dragStartOffset = swipe.offset
                return swipe.direction
            }
            completeGroupSwipe(swipe)
        } else {
            resetGroupSwipe()
        }
        return 0
    }

    fun beginGroupSwipe(direction: Int): Boolean {
        if (!canSwipeGroup(direction) || groupSwipe != null) return false
        val width = contentPanelWidthPx.takeIf { it > 0 } ?: composeView.width
        if (width <= 0) return false
        val targetIndex = selectedGroupIndex + direction
        val targetGroup = bookGroups[targetIndex]
        val swipe = GroupSwipe(direction, targetIndex, targetGroup, width)
        groupSwipe = swipe
        swipeDirection = direction
        swipeWidthPx = width
        swipeTargetGroup = targetGroup
        preloadSwipeTargetBooks(targetGroup)
        updateGroupSwipe(0f)
        return true
    }

    private fun preloadSwipeTargetBooks(targetGroup: BookGroup) {
        groupSwipeTargetJob?.cancel()
        val sort = targetGroup.getRealBookSort()
        groupSwipeTargetJob = viewLifecycleOwner.lifecycleScope.launch(IO) {
            runCatching {
                val list = appDb.bookDao.flowByGroup(targetGroup.groupId).first()
                val sorted = sortBooks(list, sort)
                withContext(Dispatchers.Main) {
                    booksByGroupId[targetGroup.groupId] = sorted
                }
            }
        }
    }

    fun updateGroupSwipe(distance: Float) {
        val swipe = groupSwipe ?: return
        moveGroupSwipe(swipe, swipe.dragStartOffset + distance)
    }

    private fun moveGroupSwipe(swipe: GroupSwipe, distance: Float) {
        val offset = (distance * swipe.direction).coerceIn(-swipe.width.toFloat(), 0f) * swipe.direction
        swipe.offset = offset
        swipeOffsetPx = offset
    }

    internal fun finishGroupSwipe(commit: Boolean? = null, velocityX: Float = 0f) {
        val swipe = groupSwipe ?: return
        stopGroupSwipeAnimation()
        // A short drag or cancellation after grabbing an animation resumes its previous destination.
        swipe.releaseCommit = commit ?: swipe.releaseCommit
        val startOffset = swipe.offset.roundToInt()
        val remaining = swipe.settleOffset - startOffset
        if (remaining == 0) {
            completeGroupSwipe(swipe)
            return
        }

        // Match the main ViewPager's scroll clock, which uses unscaled durations.
        val scroller = Scroller(composeView.context, pageSwipeSettleInterpolator)
        val duration = bookshelfGroupSettleDuration(swipe.width, remaining.toFloat(), velocityX)
        scroller.startScroll(startOffset, 0, remaining, 0, duration)
        val frame = object : Runnable {
            override fun run() {
                if (groupSwipeFrame !== this) return
                scroller.computeScrollOffset()
                moveGroupSwipe(swipe, scroller.currX.toFloat())
                if (scroller.isFinished) {
                    completeGroupSwipe(swipe)
                } else {
                    composeView.postOnAnimation(this)
                }
            }
        }
        groupSwipeFrame = frame
        composeView.postOnAnimation(frame)
    }

    private fun completeGroupSwipe(swipe: GroupSwipe) {
        if (!isResumed) {
            resetGroupSwipe()
            return
        }
        val shouldCommit = swipe.releaseCommit &&
            bookGroups.getOrNull(swipe.targetIndex)?.groupId == swipe.targetGroup.groupId
        resetGroupSwipe()
        if (shouldCommit) {
            selectGroup(swipe.targetIndex)
        }
    }

    private fun resetGroupSwipe(): Boolean {
        val swipe = groupSwipe ?: return false
        groupSwipe = null
        stopGroupSwipeAnimation()
        groupSwipeTargetJob?.cancel()
        groupSwipeTargetJob = null
        swipeOffsetPx = 0f
        swipeDirection = 0
        swipeWidthPx = 0
        swipeTargetGroup = null
        return true
    }

    private fun stopGroupSwipeAnimation() {
        val frame = groupSwipeFrame ?: return
        groupSwipeFrame = null
        if (::composeView.isInitialized) {
            composeView.removeCallbacks(frame)
        }
    }

    internal fun currentDockGroups(): List<BookshelfDockGroup> = dockGroups

    internal fun selectGroupById(groupId: Long) {
        val index = bookGroups.indexOfFirst { it.groupId == groupId }
        if (index >= 0) {
            selectGroup(index)
        }
    }

    private fun selectGroup(
        index: Int,
        showReselectionFeedback: Boolean = false,
        force: Boolean = false,
    ) {
        val hadSwipe = resetGroupSwipe()
        val group = bookGroups.getOrNull(index) ?: return
        val reselected = index == selectedGroupIndex && subscribedGroupId == group.groupId
        if (reselected && !force && !hadSwipe) {
            if (showReselectionFeedback) {
                toastOnUi("${group.groupName}(${bookItems.size})")
            }
            return
        }
        selectedGroupIndex = index
        AppConfig.saveTabPosition = index
        onlyUpdateRead = group.onlyUpdateRead
        ensureBooksFlow(group, force = force)
    }

    override fun gotoTop() {
        if (showGroupGrid) {
            groupGridScrollToTopToken++
        } else {
            scrollToTopToken++
        }
    }

    private fun open(book: Book) {
        startActivityForBook(book)
    }

    private fun openBookInfo(book: Book) {
        startActivity<BookInfoActivity> {
            putExtra("name", book.name)
            putExtra("author", book.author)
        }
    }

    private fun openBookActions(book: Book) {
        actionBook = book
        BookshelfBookActionSheet(this, book, this).show()
    }

    override fun onDetail(book: Book) {
        startActivity<BookInfoActivity> {
            putExtra("name", book.name)
            putExtra("author", book.author)
        }
    }

    override fun onChapterList(book: Book) {
        if (!book.menuCapabilities.chapterList) return
        tocBook = book
        tocActivityResult.launch(book.bookUrl)
    }

    override fun onCharacters(book: Book) {
        if (!book.menuCapabilities.textContent) return
        startActivity<BookCharacterActivity> {
            putExtra(BookCharacterActivity.EXTRA_WORK_KEY, BookCharacterProfile.workKey(book.name, book.author))
            putExtra(BookCharacterActivity.EXTRA_BOOK_NAME, book.name)
            putExtra(BookCharacterActivity.EXTRA_BOOK_AUTHOR, book.author)
            putExtra(BookCharacterActivity.EXTRA_BOOK_URL, book.bookUrl)
        }
    }

    override fun onGroup(book: Book) {
        BookshelfBookGroupSheet(this, book).show()
    }

    override fun onExport(book: Book) {
        if (!book.menuCapabilities.export) return
        exportBook = book
        ExportSettingsDialog.show(childFragmentManager, selectedCount = 1)
    }

    override fun onExportSettingsConfirmed(result: ExportSettingsResult) {
        if (exportBook == null) return
        pendingExportSettings = result
        val initialUri = ACache.get().getAsString(exportBookPathKey)
            ?.takeIf { it.startsWith("content://") }
            ?.let(android.net.Uri::parse)
        exportDir.launch(SelectDirectoryContract.Request(initialUri = initialUri))
    }

    private fun startExportBook(
        book: Book,
        path: String,
        settings: ExportSettingsResult,
    ) {
        if (!book.menuCapabilities.export) return
        val exportType = if (settings.exportType == 1) "epub" else "txt"
        requireContext().startService<ExportBookService> {
            action = IntentAction.start
            putExtra("bookUrl", book.bookUrl)
            putExtra("exportType", exportType)
            putExtra("exportPath", path)
            putExtra("exportUseReplace", true)
            putExtra("parallelExport", true)
            putExtra("exportToWebDav", settings.exportToWebDav)
            putExtra("includeChapterName", true)
            putExtra("exportPlainText", settings.plainText)
            putExtra("exportFilterInteractiveImages", settings.filterInteractiveImages)
            putExtra("exportPictureFile", settings.exportPictures)
        }
        toastOnUi(R.string.export_wait)
    }

    override fun onListen(book: Book) {
        if (!book.menuCapabilities.listen) return
        if (book.isAudio) {
            startActivity<AudioPlayActivity> {
                putExtra("bookUrl", book.bookUrl)
                putExtra("inBookshelf", true)
                AudioPlayActivity.applyAutoStart(this)
            }
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val prepared = ReadAloudLauncher.prepareState(
                book = book,
                inBookshelf = true,
                chapterChanged = false
            )
            if (prepared) {
                ReadAloudLauncher.openPlayer(requireContext(), autoStart = true)
            } else {
                toastOnUi(ReadBook.msg ?: "初始化听书失败")
            }
        }
    }

    override fun onDownload(book: Book) {
        if (!book.menuCapabilities.download) return
        CacheBook.cacheBookMap[book.bookUrl]?.let {
            if (!it.isStop()) {
                CacheBook.remove(requireContext(), book.bookUrl)
            } else {
                CacheBook.start(requireContext(), book, 0, book.lastChapterIndex)
            }
        } ?: CacheBook.start(requireContext(), book, 0, book.lastChapterIndex)
    }

    override fun onChangeSource(book: Book) {
        if (!book.menuCapabilities.changeSource) return
        actionBook = book
        showDialogFragment(ChangeBookSourceDrawer(book.name, book.author))
    }

    override fun onSimulatedReading(book: Book) {
        if (!book.menuCapabilities.simulatedReading) return
        showDialogFragment(SimulatedReadingDialog(book))
    }

    override fun onSimulatedReadingConfirmed(
        bookUrl: String,
        enabled: Boolean,
        startDate: LocalDate,
        startChapter: Int,
        dailyChapters: Int,
    ) {
        viewLifecycleOwner.lifecycleScope.launch(IO) {
            val book = appDb.bookDao.getBook(bookUrl) ?: return@launch
            if (!book.menuCapabilities.simulatedReading) return@launch
            book.setStartDate(startDate)
            book.setDailyChapters(dailyChapters)
            book.setStartChapter(startChapter)
            book.setReadSimulating(enabled)
            book.save()
            postEvent(EventBus.UP_BOOKSHELF, bookUrl)
        }
    }

    override fun onBookScan(book: Book) {
        BookAiAssistantLauncher.openBookScan(requireContext(), book)
    }

    override fun onAllowUpdateChanged(book: Book, allowUpdate: Boolean) {
        if (!book.menuCapabilities.update) return
        viewLifecycleOwner.lifecycleScope.launch(IO) {
            val updatedBook = book.copy(canUpdate = allowUpdate)
            if (!allowUpdate) {
                updatedBook.removeType(BookType.updateError)
            }
            appDb.bookDao.update(updatedBook)
            postEvent(EventBus.UP_BOOKSHELF, book.bookUrl)
        }
    }

    override fun onClearCache(book: Book) {
        val hostActivity = activity as? AppCompatActivity ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            val source = withContext(IO) {
                appDb.bookSourceDao.getBookSource(book.origin)
            }
            SourceCallBack.callBackBtn(
                hostActivity,
                SourceCallBack.CLICK_CLEAR_CACHE,
                source,
                book,
                null,
            ) {
                clearBookCache(book)
            }
        }
    }

    private fun clearBookCache(book: Book) {
        viewLifecycleOwner.lifecycleScope.launch {
            val error = withContext(IO) {
                runCatching {
                    BookCacheManager.clear(book)
                    if (ReadBook.book?.bookUrl == book.bookUrl) {
                        ReadBook.clearTextChapter()
                    }
                    if (ReadManga.book?.bookUrl == book.bookUrl) {
                        ReadManga.clearMangaChapter()
                    }
                }.exceptionOrNull()
            }
            if (error == null) {
                toastOnUi(R.string.clear_cache_success)
            } else {
                toastOnUi("清理缓存出错\n${error.localizedMessage}")
            }
        }
    }

    override fun onDelete(book: Book) {
        alert(
            titleResource = R.string.draw,
            messageResource = R.string.sure_del
        ) {
            var checkBox: CheckBox? = null
            if (book.isLocal) {
                checkBox = CheckBox(requireContext()).apply {
                    setText(R.string.delete_book_file)
                    isChecked = LocalConfig.deleteBookOriginal
                }
                customView {
                    LinearLayout(requireContext()).apply {
                        setPadding(16.dpToPx(), 0, 16.dpToPx(), 0)
                        addView(checkBox)
                    }
                }
            }
            yesButton {
                checkBox?.let {
                    LocalConfig.deleteBookOriginal = it.isChecked
                }
                deleteBook(book, checkBox?.isChecked == true)
            }
            noButton()
        }
    }

    private fun removeBookToBrowseHistory(book: Book) {
        viewLifecycleOwner.lifecycleScope.launch(IO) {
            val source = appDb.bookSourceDao.getBookSource(book.origin)
            SourceCallBack.callBackBook(SourceCallBack.DEL_BOOK_SHELF, source, book)
            BrowseHistoryStore.recordBook(book, source, touchTimestamp = true)
            book.delete()
            postEvent(EventBus.UP_BOOKSHELF, book.bookUrl)
            withContext(Dispatchers.Main) {
                toastOnUi("已移出书架并移入浏览历史")
            }
        }
    }

    private fun deleteBook(book: Book, deleteOriginal: Boolean) {
        viewLifecycleOwner.lifecycleScope.launch(IO) {
            val source = appDb.bookSourceDao.getBookSource(book.origin)
            SourceCallBack.callBackBook(SourceCallBack.DEL_BOOK_SHELF, source, book)
            book.delete()
            if (book.isLocal) {
                LocalBook.deleteBook(book, deleteOriginal)
            }
            postEvent(EventBus.UP_BOOKSHELF, book.bookUrl)
        }
    }

    override val oldBook: Book?
        get() = actionBook

    override fun changeTo(source: BookSource, book: Book, toc: List<BookChapter>) {
        val oldBook = actionBook ?: return
        viewLifecycleOwner.lifecycleScope.launch(IO) {
            book.removeType(BookType.updateError)
            oldBook.delete()
            appDb.bookDao.insert(book)
            appDb.bookChapterDao.insert(*toc.toTypedArray())
            postEvent(EventBus.SOURCE_CHANGED, book.bookUrl)
            postEvent(EventBus.UP_BOOKSHELF, book.bookUrl)
        }
    }

    override fun observeLiveBus() {
        super.observeLiveBus()
        observeEvent<WebDavBookLocation>(EventBus.WEBDAV_EXPORT_READY) { location ->
            if (isResumed && isVisible) {
                view?.longSnackbar(
                    getString(R.string.export_upload_success),
                    getString(R.string.webdav_view_cloud),
                ) {
                    RemoteBookActivity.open(requireContext(), location)
                }
            }
        }
        observeEvent<String>(EventBus.UP_BOOKSHELF) { bookUrl ->
            if (bookItems.none { it.bookUrl == bookUrl }) {
                return@observeEvent
            }
            updatingBookUrls = if (activityViewModel.isUpdate(bookUrl)) {
                updatingBookUrls + bookUrl
            } else {
                updatingBookUrls - bookUrl
            }
        }
        observeEvent<String>(EventBus.BOOKSHELF_REFRESH) {
            updateGroupGridVisibility()
            layoutMode = AppConfig.activeBookshelfLayoutMode
            layoutProfile = AppConfig.getBookshelfLayoutProfile(layoutMode)
            showReadingProgress = AppConfig.bookshelfShowReadingProgress
            highlightUnread = AppConfig.bookshelfHighlightUnread
            showGridBackground = AppConfig.bookshelfGridBackground
            updatingBookUrls = bookItems.asSequence()
                .map(Book::bookUrl)
                .filter(activityViewModel::isUpdate)
                .toSet()
            coverRevision++
            startLastUpdateTimeJob()
        }
    }

    override fun onDestroyView() {
        resetGroupSwipe()
        booksFlowJob?.cancel()
        booksFlowJob = null
        upLastUpdateTimeJob?.cancel()
        upLastUpdateTimeJob = null
        coverRefreshJob?.cancel()
        coverRefreshJob = null
        contentPanelBounds = null
        floatingDockBounds = null
        super.onDestroyView()
    }
}
