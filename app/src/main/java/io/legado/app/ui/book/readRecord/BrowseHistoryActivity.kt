package io.legado.app.ui.book.readRecord

import android.os.Bundle
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.base.BaseActivity
import io.legado.app.base.ComposeActivityBinding
import io.legado.app.constant.BookType
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.RssReadRecord
import io.legado.app.data.entities.SearchBook
import io.legado.app.help.book.BrowseHistoryEntry
import io.legado.app.help.book.BrowseHistoryStore
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isImage
import io.legado.app.help.book.isNotShelf
import io.legado.app.help.book.isVideo
import io.legado.app.help.book.removeType
import io.legado.app.help.source.SourceHelp
import io.legado.app.help.translate.BookTitleTranslator
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.book.explore.ExploreContentToolbar
import io.legado.app.ui.book.explore.ExplorePageJumpDialog
import io.legado.app.ui.book.explore.ExploreShowLayoutMode
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.book.search.SearchBookCover
import io.legado.app.ui.book.search.SearchCoverBitmapCache
import io.legado.app.ui.book.search.SearchResultCard
import io.legado.app.ui.design.components.compose.NgExpandableActionMenu
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuVariant
import io.legado.app.ui.design.components.compose.NgFileSelectionCheckbox
import io.legado.app.ui.design.components.compose.NgFileSelectionCheckboxVariant
import io.legado.app.ui.design.components.compose.NgFileSelectionTriStateCheckbox
import io.legado.app.ui.design.components.compose.NgFlatActionRail
import io.legado.app.ui.design.components.compose.NgFlatActionRailItem
import io.legado.app.ui.design.components.compose.NgFlatActionRailVariant
import io.legado.app.ui.design.components.compose.NgFloatingToolbarBackButton
import io.legado.app.ui.design.components.compose.NgGlassDefaults
import io.legado.app.ui.design.components.compose.NgGlassSurface
import io.legado.app.ui.design.components.compose.NgMaterialRole
import io.legado.app.ui.design.components.compose.NgPopupToggleState
import io.legado.app.ui.design.components.compose.NgSearchBar
import io.legado.app.ui.design.components.compose.NgSearchBarActionButton
import io.legado.app.ui.design.components.compose.NgSearchBarVariant
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.ui.rss.read.ReadRss
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.putPrefInt
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val PREF_BROWSE_HISTORY_LAYOUT = "browseHistoryLayoutMode"
private const val BROWSE_HISTORY_PAGE_SIZE = 30
private const val FILTER_CAT_BASE_ID = 0x62001000
private const val ACTION_INVERT_SELECTION_ID = 0x62002001
private const val ACTION_SELECT_INTERVAL_ID = 0x62002002
private const val ACTION_ADD_TO_SHELF_ID = 0x62002003
private const val ACTION_DELETE_SELECTED_ID = 0x62002004

private enum class BrowseHistoryCategory(val label: String, val iconRes: Int) {
    ALL("全部", R.drawable.ic_select_all),
    TEXT("文本", R.drawable.ic_ai_capability_text),
    IMAGE("图片", R.drawable.ic_image),
    VIDEO("视频", R.drawable.ic_ai_capability_video),
    AUDIO("音频", R.drawable.ic_tts_headphones),
    RSS("订阅", R.drawable.ic_bottom_rss_feed_e),
}

private data class BrowseHistoryItem(
    val id: String,
    val title: String,
    val gridSubtitle: String,
    val timestamp: Long,
    val category: BrowseHistoryCategory,
    val displaySearchBook: SearchBook,
    val book: Book? = null,
    val directVideoEntry: BrowseHistoryEntry? = null,
    val rssRecord: RssReadRecord? = null,
    val storeBookUrl: String? = null,
)

class BrowseHistoryActivity : BaseActivity<ComposeActivityBinding>() {

    override val binding by viewBinding(ComposeActivityBinding::inflate)
    private var refreshTrigger by mutableIntStateOf(0)

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        binding.composeView.setContent {
            NgAppTheme {
                BrowseHistoryScreen(
                    refreshTrigger = refreshTrigger,
                    onBack = ::finish,
                    onOpenItem = ::openHistoryItem,
                    onSwipeDeleteItem = ::deleteSingleItemImmediately,
                    onDeleteSelected = ::confirmDeleteSelectedItems,
                    onAddSelectedToShelf = ::addSelectedItemsToShelf,
                )
            }
        }
    }

    private fun openHistoryItem(item: BrowseHistoryItem) {
        item.directVideoEntry?.let { entry ->
            lifecycleScope.launch(IO) {
                val src = SourceHelp.getSource(entry.origin, entry.sourceType)
                withContext(Main) {
                    SourceHelp.openVideoPlayer(src, entry.bookUrl, entry.name, false)
                }
            }
            return
        }
        val book = item.book
        if (book != null) {
            startActivity<BookInfoActivity> {
                putExtra("name", book.name)
                putExtra("author", book.author)
                putExtra("bookUrl", book.bookUrl)
            }
            return
        }
        val rss = item.rssRecord
        if (rss != null) {
            ReadRss.readRss(this, rss)
            return
        }
        toastOnUi("未找到对应书籍详情")
    }

    private fun deleteHistoryItemsInDb(items: List<BrowseHistoryItem>) {
        items.forEach { item ->
            item.storeBookUrl?.let { BrowseHistoryStore.removeEntry(it) }
            item.book?.let { b ->
                if (b.isNotShelf) {
                    runCatching { appDb.bookDao.delete(b) }
                }
            }
            item.rssRecord?.let { runCatching { appDb.rssReadRecordDao.deleteRecord(it.origin, it.record) } }
            if (item.id.startsWith("rec:")) {
                val bookName = item.id.removePrefix("rec:")
                runCatching { appDb.readRecordDao.deleteByName(bookName) }
            }
        }
    }

    private fun deleteSingleItemImmediately(item: BrowseHistoryItem) {
        lifecycleScope.launch(IO) {
            deleteHistoryItemsInDb(listOf(item))
        }
    }

    private fun confirmDeleteSelectedItems(items: List<BrowseHistoryItem>, onDeleted: () -> Unit) {
        if (items.isEmpty()) return
        alert("删除浏览记录") {
            setMessage("确定删除已选中的 ${items.size} 条浏览记录吗？（书架内的书籍不受影响）")
            yesButton {
                onDeleted()
                lifecycleScope.launch(IO) {
                    deleteHistoryItemsInDb(items)
                    withContext(Main) {
                        refreshTrigger++
                        toastOnUi("已删除 ${items.size} 条浏览记录")
                    }
                }
            }
            noButton()
        }
    }

    private fun addSelectedItemsToShelf(items: List<BrowseHistoryItem>, onDone: () -> Unit) {
        val booksToShelf = items.mapNotNull { it.book }
        if (booksToShelf.isEmpty()) {
            toastOnUi("所选记录中没有可加入书架的书籍")
            return
        }
        lifecycleScope.launch(IO) {
            var minOrder = appDb.bookDao.minOrder
            booksToShelf.forEach { b ->
                val copy = b.copy()
                copy.removeType(BookType.notShelf)
                if (copy.order == 0) {
                    minOrder -= 1
                    copy.order = minOrder
                }
                copy.save()
                BrowseHistoryStore.removeByBook(copy.bookUrl, copy.name, copy.author)
            }
            withContext(Main) {
                onDone()
                refreshTrigger++
                toastOnUi("已将 ${booksToShelf.size} 本书籍加入书架")
            }
        }
    }
}

private fun buildHistorySearchBook(
    bookUrl: String,
    origin: String,
    originName: String,
    type: Int,
    displayTitle: String,
    author: String,
    categoryLabel: String,
    timeLabel: String,
    rawKind: String?,
    coverUrl: String?,
    chapterLabel: String?,
    introText: String?,
): SearchBook {
    val tags = ArrayList<String>(5)
    tags.add(categoryLabel)
    if (timeLabel.isNotBlank()) tags.add(timeLabel)
    rawKind?.split(',', '，', '/', '|')
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() && it !in tags }
        ?.take(3)
        ?.forEach(tags::add)
    return SearchBook(
        bookUrl = bookUrl,
        origin = origin,
        originName = originName.ifBlank { categoryLabel },
        type = type,
        name = displayTitle,
        author = author.ifBlank { timeLabel.ifBlank { categoryLabel } },
        kind = tags.joinToString(","),
        coverUrl = coverUrl,
        latestChapterTitle = chapterLabel?.takeIf { it.isNotBlank() },
        intro = introText?.takeIf { it.isNotBlank() },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BrowseHistoryScreen(
    refreshTrigger: Int,
    onBack: () -> Unit,
    onOpenItem: (BrowseHistoryItem) -> Unit,
    onSwipeDeleteItem: (BrowseHistoryItem) -> Unit,
    onDeleteSelected: (List<BrowseHistoryItem>, () -> Unit) -> Unit,
    onAddSelectedToShelf: (List<BrowseHistoryItem>, () -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val storeEntries by BrowseHistoryStore.entriesFlow.collectAsState()
    var allItems by remember { mutableStateOf<List<BrowseHistoryItem>>(emptyList()) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(BrowseHistoryCategory.ALL) }
    var layoutMode by remember {
        mutableStateOf(
            ExploreShowLayoutMode.from(context.getPrefInt(PREF_BROWSE_HISTORY_LAYOUT, ExploreShowLayoutMode.LIST.value))
        )
    }
    var resumeTick by remember { mutableIntStateOf(0) }
    var manualRefreshTick by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val coverBitmapCache = remember { SearchCoverBitmapCache() }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(storeEntries, refreshTrigger, resumeTick, manualRefreshTick) {
        isRefreshing = true
        try {
            val loaded = withContext(IO) {
            val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
            val list = ArrayList<BrowseHistoryItem>()
            val seenBookUrls = HashSet<String>()
            val seenBookNames = HashSet<String>()

            val books = runCatching { appDb.bookDao.all }.getOrDefault(emptyList())
            val shelfUrls = HashSet<String>()
            val shelfNameAuthors = HashSet<String>()
            val shelfNames = HashSet<String>()
            books.filterNot { it.isNotShelf }.forEach { shelfBook ->
                shelfUrls.add(shelfBook.bookUrl)
                shelfNameAuthors.add("${shelfBook.name}\u0000${shelfBook.author}")
                shelfNames.add(shelfBook.name)
            }

            // 1. Universal BrowseHistoryStore entries
            storeEntries.forEach { entry ->
                if (!entry.directVideo) {
                    val inShelf = entry.bookUrl in shelfUrls ||
                        "${entry.name}\u0000${entry.author}" in shelfNameAuthors ||
                        (entry.author.isBlank() && entry.name in shelfNames)
                    if (inShelf) return@forEach
                }
                seenBookUrls.add(entry.bookUrl)
                seenBookNames.add(entry.name)

                val category = when {
                    entry.directVideo || (entry.type and BookType.video) != 0 -> BrowseHistoryCategory.VIDEO
                    (entry.type and BookType.image) != 0 -> BrowseHistoryCategory.IMAGE
                    (entry.type and BookType.audio) != 0 -> BrowseHistoryCategory.AUDIO
                    else -> BrowseHistoryCategory.TEXT
                }
                val displayName = if (entry.directVideo) {
                    entry.name
                } else {
                    BookTitleTranslator.resolveBookDisplayName(entry.bookUrl, entry.name)
                }
                val timeStr = if (entry.visitedAt > 0L) fmt.format(Date(entry.visitedAt)) else ""
                val chapterLabel = when {
                    !entry.durChapterTitle.isNullOrBlank() -> "读至：${entry.durChapterTitle}"
                    !entry.latestChapterTitle.isNullOrBlank() -> entry.latestChapterTitle
                    else -> null
                }
                val reconstructedBook = if (entry.directVideo) null else entry.toBook()
                val searchBook = buildHistorySearchBook(
                    bookUrl = entry.bookUrl,
                    origin = entry.origin,
                    originName = entry.originName,
                    type = entry.type,
                    displayTitle = displayName,
                    author = entry.author,
                    categoryLabel = category.label,
                    timeLabel = timeStr,
                    rawKind = entry.kind,
                    coverUrl = entry.coverUrl,
                    chapterLabel = chapterLabel,
                    introText = entry.intro,
                )
                list.add(
                    BrowseHistoryItem(
                        id = "store:${entry.bookUrl}",
                        title = displayName,
                        gridSubtitle = entry.author.ifBlank { entry.originName.ifBlank { timeStr } },
                        timestamp = entry.visitedAt,
                        category = category,
                        displaySearchBook = searchBook,
                        book = reconstructedBook,
                        directVideoEntry = entry.takeIf { it.directVideo },
                        storeBookUrl = entry.bookUrl,
                    )
                )
            }

            // 2. Active session temporary non-shelf books in bookDao (fallback)
            books.filter {
                it.isNotShelf &&
                    it.durChapterTime > 0L &&
                    it.bookUrl !in seenBookUrls &&
                    it.bookUrl !in shelfUrls &&
                    "${it.name}\u0000${it.author}" !in shelfNameAuthors
            }.forEach { book ->
                seenBookUrls.add(book.bookUrl)
                seenBookNames.add(book.name)
                val category = when {
                    book.isVideo -> BrowseHistoryCategory.VIDEO
                    book.isImage -> BrowseHistoryCategory.IMAGE
                    book.isAudio -> BrowseHistoryCategory.AUDIO
                    else -> BrowseHistoryCategory.TEXT
                }
                val displayName = BookTitleTranslator.resolveBookDisplayName(book.bookUrl, book.name)
                val timeStr = if (book.durChapterTime > 0L) fmt.format(Date(book.durChapterTime)) else ""
                val chapterLabel = when {
                    !book.durChapterTitle.isNullOrBlank() -> "读至：${book.durChapterTitle}"
                    !book.latestChapterTitle.isNullOrBlank() -> book.latestChapterTitle
                    else -> null
                }
                val searchBook = buildHistorySearchBook(
                    bookUrl = book.bookUrl,
                    origin = book.origin,
                    originName = book.originName,
                    type = book.type,
                    displayTitle = displayName,
                    author = book.author,
                    categoryLabel = category.label,
                    timeLabel = timeStr,
                    rawKind = book.kind,
                    coverUrl = book.getDisplayCover(),
                    chapterLabel = chapterLabel,
                    introText = book.getDisplayIntro(),
                )
                list.add(
                    BrowseHistoryItem(
                        id = "book:${book.bookUrl}",
                        title = displayName,
                        gridSubtitle = book.author.ifBlank { book.originName },
                        timestamp = book.durChapterTime,
                        category = category,
                        displaySearchBook = searchBook,
                        book = book,
                    )
                )
            }

            // 3. Historical ReadRecord entries
            val readRecords = runCatching { appDb.readRecordDao.allShow }.getOrDefault(emptyList())
            readRecords.forEach { rec ->
                if (rec.bookName.isNotBlank() &&
                    rec.bookName !in seenBookNames &&
                    rec.bookName !in shelfNames
                ) {
                    val cachedSearch = runCatching {
                        appDb.searchBookDao.getFirstByNameAuthor(rec.bookName, "")
                    }.getOrNull()
                    val matchedBook = cachedSearch?.toBook()
                    val category = when {
                        matchedBook?.isVideo == true -> BrowseHistoryCategory.VIDEO
                        matchedBook?.isImage == true -> BrowseHistoryCategory.IMAGE
                        matchedBook?.isAudio == true -> BrowseHistoryCategory.AUDIO
                        else -> BrowseHistoryCategory.TEXT
                    }
                    val timeStr = if (rec.lastRead > 0L) fmt.format(Date(rec.lastRead)) else ""
                    val minutes = (rec.readTime / 60_000L).coerceAtLeast(1L)
                    val searchBook = buildHistorySearchBook(
                        bookUrl = matchedBook?.bookUrl ?: "rec://${rec.bookName}",
                        origin = matchedBook?.origin.orEmpty(),
                        originName = matchedBook?.originName?.ifBlank { "阅读记录" } ?: "阅读记录",
                        type = matchedBook?.type ?: BookType.text,
                        displayTitle = rec.bookName,
                        author = matchedBook?.author.orEmpty(),
                        categoryLabel = category.label,
                        timeLabel = timeStr,
                        rawKind = matchedBook?.kind,
                        coverUrl = matchedBook?.getDisplayCover(),
                        chapterLabel = "累计阅读约 $minutes 分钟",
                        introText = matchedBook?.getDisplayIntro(),
                    )
                    list.add(
                        BrowseHistoryItem(
                            id = "rec:${rec.bookName}",
                            title = rec.bookName,
                            gridSubtitle = matchedBook?.author?.ifBlank { "阅读约 $minutes 分钟" } ?: "阅读约 $minutes 分钟",
                            timestamp = rec.lastRead,
                            category = category,
                            displaySearchBook = searchBook,
                            book = matchedBook,
                        )
                    )
                }
            }

            // 4. RSS Read Records
            val rssRecords = runCatching { appDb.rssReadRecordDao.getRecords() }.getOrDefault(emptyList())
            val rssSourceNameCache = HashMap<String, String>()
            rssRecords.forEach { rss ->
                val srcName = rssSourceNameCache.getOrPut(rss.origin) {
                    runCatching { appDb.rssSourceDao.getByKey(rss.origin)?.sourceName.orEmpty() }
                        .getOrDefault("")
                        .ifBlank { rss.origin }
                }
                val ts = rss.readTime ?: 0L
                val timeStr = if (ts > 0L) fmt.format(Date(ts)) else ""
                val displayTitle = rss.title?.takeIf { it.isNotBlank() } ?: rss.record
                val searchBook = buildHistorySearchBook(
                    bookUrl = rss.record,
                    origin = rss.origin,
                    originName = srcName,
                    type = BookType.text,
                    displayTitle = displayTitle,
                    author = rss.pubDate.orEmpty().ifBlank { rss.sort },
                    categoryLabel = BrowseHistoryCategory.RSS.label,
                    timeLabel = timeStr,
                    rawKind = rss.sort,
                    coverUrl = rss.image,
                    chapterLabel = null,
                    introText = rss.record,
                )
                list.add(
                    BrowseHistoryItem(
                        id = "rss:${rss.origin}:${rss.record}",
                        title = displayTitle,
                        gridSubtitle = srcName,
                        timestamp = ts,
                        category = BrowseHistoryCategory.RSS,
                        displaySearchBook = searchBook,
                        rssRecord = rss,
                    )
                )
            }

            list.sortedByDescending { it.timestamp }
            }
            allItems = loaded
            selectedIds = selectedIds.intersect(loaded.mapTo(HashSet(loaded.size)) { it.id })
        } finally {
            isRefreshing = false
        }
    }

    val counts = remember(allItems) {
        val map = HashMap<BrowseHistoryCategory, Int>()
        map[BrowseHistoryCategory.ALL] = allItems.size
        BrowseHistoryCategory.entries.forEach { cat ->
            if (cat != BrowseHistoryCategory.ALL) {
                map[cat] = allItems.count { it.category == cat }
            }
        }
        map
    }

    val visibleItems = remember(allItems, selectedCategory, query) {
        val q = query.trim()
        allItems.filter { item ->
            val matchCat = selectedCategory == BrowseHistoryCategory.ALL || item.category == selectedCategory
            if (!matchCat) return@filter false
            if (q.isEmpty()) return@filter true
            val sb = item.displaySearchBook
            item.title.contains(q, ignoreCase = true) ||
                sb.author.contains(q, ignoreCase = true) ||
                sb.originName.contains(q, ignoreCase = true) ||
                (sb.latestChapterTitle?.contains(q, ignoreCase = true) == true)
        }
    }

    val selectAllState = remember(visibleItems, selectedIds) {
        if (visibleItems.isEmpty()) {
            ToggleableState.Off
        } else {
            val count = visibleItems.count { it.id in selectedIds }
            when {
                count == 0 -> ToggleableState.Off
                count == visibleItems.size -> ToggleableState.On
                else -> ToggleableState.Indeterminate
            }
        }
    }

    fun toggleSelection(id: String) {
        selectedIds = selectedIds.toMutableSet().apply {
            if (!add(id)) remove(id)
        }
    }

    fun handleSwipeDelete(item: BrowseHistoryItem) {
        allItems = allItems.filterNot { it.id == item.id }
        selectedIds = selectedIds - item.id
        scope.launch { onSwipeDeleteItem(item) }
    }

    val secondaryText = colorResource(R.color.secondaryText)
    val columns = layoutMode.columns
    var currentPage by remember { mutableIntStateOf(1) }
    var pagePickerPage by remember { mutableStateOf<Int?>(null) }
    val totalPages = remember(visibleItems.size) {
        ((visibleItems.size + BROWSE_HISTORY_PAGE_SIZE - 1) / BROWSE_HISTORY_PAGE_SIZE).coerceAtLeast(1)
    }
    LaunchedEffect(selectedCategory, query) {
        currentPage = 1
    }
    LaunchedEffect(totalPages) {
        if (currentPage > totalPages) {
            currentPage = totalPages
        }
    }
    LaunchedEffect(currentPage, selectedCategory, query) {
        runCatching { gridState.scrollToItem(0) }
    }
    val pagedItems = remember(visibleItems, currentPage) {
        val start = ((currentPage - 1) * BROWSE_HISTORY_PAGE_SIZE).coerceAtLeast(0)
        if (start >= visibleItems.size) {
            emptyList()
        } else {
            visibleItems.subList(start, minOf(start + BROWSE_HISTORY_PAGE_SIZE, visibleItems.size))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 上方工具栏：对齐书源管理 BookSourceManageTopBar（左侧返回 + 搜索框 + 右侧分类筛选按钮）
        BrowseHistoryTopBar(
            query = query,
            onQueryChange = { query = it },
            selectedCategory = selectedCategory,
            counts = counts,
            onSelectCategory = { selectedCategory = it },
            onBack = onBack,
        )

        // 中部记录列表面板：对齐新版发现页顶部「分类标题 + 分页切换 + 视图切换」，支持复选与左滑删除单条记录
        NgGlassSurface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 14.dp, top = 4.dp, end = 14.dp, bottom = 8.dp),
            role = NgMaterialRole.CONTENT,
            shape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp),
            style = NgGlassDefaults.bookDetailStyle(
                containerColor = colorResource(R.color.ng_surface_card),
            ),
            liquidCornerRadius = NgTheme.shapes.mediumDp.dp,
        ) {
            ExploreContentToolbar(
                selectedKindLabel = selectedCategory.label,
                page = currentPage,
                layoutMode = layoutMode,
                onSelectPage = { pagePickerPage = currentPage },
                navigationAvailable = totalPages > 1,
                gridState = gridState,
                canGoPrevious = currentPage > 1,
                canGoNext = currentPage < totalPages,
                onPrevious = { if (currentPage > 1) currentPage-- },
                onNext = { if (currentPage < totalPages) currentPage++ },
                onRefresh = {
                    if (!isRefreshing) {
                        manualRefreshTick++
                    }
                },
                isRefreshing = isRefreshing,
                onLayoutModeChange = { nextMode ->
                    layoutMode = nextMode
                    context.putPrefInt(PREF_BROWSE_HISTORY_LAYOUT, nextMode.value)
                },
                showPagination = true,
            )
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 12.dp),
                thickness = 0.5.dp,
                color = secondaryText.copy(alpha = 0.12f),
            )
            if (pagedItems.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.empty),
                        color = secondaryText,
                        fontSize = 14.sp,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    state = gridState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = if (layoutMode == ExploreShowLayoutMode.LIST) 0.dp else 8.dp,
                        top = if (layoutMode == ExploreShowLayoutMode.LIST) 4.dp else 8.dp,
                        end = if (layoutMode == ExploreShowLayoutMode.LIST) 0.dp else 8.dp,
                        bottom = 16.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(
                        if (layoutMode == ExploreShowLayoutMode.LIST) 0.dp else 16.dp
                    ),
                ) {
                    if (layoutMode == ExploreShowLayoutMode.LIST) {
                        items(
                            items = pagedItems,
                            key = { "list_${it.id}" },
                            span = { GridItemSpan(maxLineSpan) },
                        ) { item ->
                            BrowseHistorySwipeListRow(
                                item = item,
                                selected = item.id in selectedIds,
                                showDivider = item.id != pagedItems.lastOrNull()?.id,
                                coverBitmapCache = coverBitmapCache,
                                onToggleSelect = { toggleSelection(item.id) },
                                onClick = { onOpenItem(item) },
                                onSwipeDelete = { handleSwipeDelete(item) },
                            )
                        }
                    } else {
                        items(
                            items = pagedItems,
                            key = { "grid_${it.id}" },
                        ) { item ->
                            BrowseHistoryGridCard(
                                item = item,
                                selected = item.id in selectedIds,
                                coverBitmapCache = coverBitmapCache,
                                columns = columns,
                                onToggleSelect = { toggleSelection(item.id) },
                                onClick = { onOpenItem(item) },
                                onSwipeDelete = { handleSwipeDelete(item) },
                            )
                        }
                    }
                }
            }
        }

        // 下方选择统计管理底栏：对齐书源管理 BookSourceManageBottomDock
        BrowseHistoryBottomDock(
            selectedCount = selectedIds.size,
            totalCount = visibleItems.size,
            selectAllState = selectAllState,
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
            onToggleSelectAll = {
                selectedIds = if (selectAllState == ToggleableState.On) {
                    selectedIds - visibleItems.mapTo(HashSet()) { it.id }
                } else {
                    selectedIds + visibleItems.map { it.id }
                }
            },
            onInvertSelection = {
                val visibleSet = visibleItems.mapTo(LinkedHashSet()) { it.id }
                val inverted = visibleSet.filterNot { it in selectedIds }
                selectedIds = (selectedIds - visibleSet) + inverted
            },
            onCompleteInterval = {
                val indices = visibleItems.indices.filter { visibleItems[it].id in selectedIds }
                val minIdx = indices.minOrNull() ?: return@BrowseHistoryBottomDock
                val maxIdx = indices.maxOrNull() ?: return@BrowseHistoryBottomDock
                selectedIds = selectedIds + visibleItems.subList(minIdx, maxIdx + 1).map { it.id }
            },
            onAddSelectionToShelf = {
                val chosen = allItems.filter { it.id in selectedIds }
                onAddSelectedToShelf(chosen) { selectedIds = emptySet() }
            },
            onDeleteSelection = {
                val chosen = allItems.filter { it.id in selectedIds }
                onDeleteSelected(chosen) {
                    val removed = chosen.mapTo(HashSet()) { it.id }
                    allItems = allItems.filterNot { it.id in removed }
                    selectedIds = emptySet()
                }
            },
        )
    }

    pagePickerPage?.let { curPage ->
        ExplorePageJumpDialog(
            currentPage = curPage,
            onDismiss = { pagePickerPage = null },
            onJump = { target ->
                pagePickerPage = null
                currentPage = target.coerceIn(1, totalPages)
            },
        )
    }
}

@Composable
private fun BrowseHistoryTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    selectedCategory: BrowseHistoryCategory,
    counts: Map<BrowseHistoryCategory, Int>,
    onSelectCategory: (BrowseHistoryCategory) -> Unit,
    onBack: () -> Unit,
) {
    val filterMenuState = remember { NgPopupToggleState() }
    val activeActionColor = Color(NgTheme.colors.primary)
    val filterActive = selectedCategory != BrowseHistoryCategory.ALL

    val categoryMenuItems = remember(selectedCategory, counts) {
        BrowseHistoryCategory.entries.mapIndexed { idx, cat ->
            val cnt = counts[cat] ?: 0
            NgExpandableActionMenuItem(
                itemId = FILTER_CAT_BASE_ID + idx,
                titleRes = 0,
                iconRes = cat.iconRes,
                title = "${cat.label} ($cnt)",
                checked = selectedCategory == cat,
            )
        }
    }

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
            hint = "搜索浏览历史",
            modifier = Modifier.weight(1f),
            variant = NgSearchBarVariant.TOOLBAR,
            hideHintOnFocus = true,
        )
        Spacer(Modifier.width(6.dp))
        Box {
            NgSearchBarActionButton(
                onClick = filterMenuState::onAnchorClick,
                contentDescription = "分类筛选",
                icon = painterResource(R.drawable.ic_screen),
                iconSize = 15.dp,
                tint = if (filterActive || filterMenuState.expanded) activeActionColor else null,
            )
            NgExpandableActionMenu(
                expanded = filterMenuState.expanded,
                onDismissRequest = filterMenuState::onDismissRequest,
                items = categoryMenuItems,
                variant = NgExpandableActionMenuVariant.SIDE_SLIDE,
                sideSlideEndMargin = 10.dp,
                sideSlideAnchorGap = 8.dp,
                menuContainerColor = colorResource(R.color.ng_surface_card),
                properties = PopupProperties(focusable = true, clippingEnabled = false),
                onItemClick = { menuItem ->
                    filterMenuState.close()
                    val idx = menuItem.itemId - FILTER_CAT_BASE_ID
                    BrowseHistoryCategory.entries.getOrNull(idx)?.let(onSelectCategory)
                },
            )
        }
    }
}

@Composable
private fun BrowseHistorySwipeListRow(
    item: BrowseHistoryItem,
    selected: Boolean,
    showDivider: Boolean,
    coverBitmapCache: SearchCoverBitmapCache,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit,
    onSwipeDelete: () -> Unit,
) {
    var rowWidthPx by remember { mutableIntStateOf(0) }
    var swipeOffsetPx by remember(item.id) { mutableFloatStateOf(0f) }
    val swipeDeleteThreshold = rowWidthPx / 3f
    val reachedDeleteThreshold = rowWidthPx > 0 && -swipeOffsetPx >= swipeDeleteThreshold
    val dragState = rememberDraggableState { delta ->
        val maxSwipe = if (rowWidthPx > 0) rowWidthPx * 0.45f else 360f
        swipeOffsetPx = (swipeOffsetPx + delta).coerceIn(-maxSwipe, 0f)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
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
                        .matchParentSize()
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
                    .fillMaxWidth()
                    .background(
                        if (swipeOffsetPx < -1f) {
                            colorResource(R.color.ng_surface_card)
                        } else {
                            Color.Transparent
                        }
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NgFileSelectionCheckbox(
                    checked = selected,
                    onCheckedChange = { onToggleSelect() },
                    variant = NgFileSelectionCheckboxVariant.COMPACT,
                )
                Box(modifier = Modifier.weight(1f)) {
                    SearchResultCard(
                        book = item.displaySearchBook,
                        inBookshelf = false,
                        originCount = 0,
                        onClick = onClick,
                        onLongClick = onToggleSelect,
                        outerHorizontalPadding = 0.dp,
                        outerVerticalPadding = 0.dp,
                        cardCornerRadius = 0.dp,
                        cardContentPadding = 8.dp,
                        cardBackgroundColorRes = android.R.color.transparent,
                        cardBorderWidth = 0.dp,
                        coverBitmapCache = coverBitmapCache,
                    )
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 48.dp, end = 12.dp),
                thickness = 0.5.dp,
                color = colorResource(R.color.secondaryText).copy(alpha = 0.14f),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BrowseHistoryGridCard(
    item: BrowseHistoryItem,
    selected: Boolean,
    coverBitmapCache: SearchCoverBitmapCache,
    columns: Int,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit,
    onSwipeDelete: () -> Unit,
) {
    var cardWidthPx by remember { mutableIntStateOf(0) }
    var swipeOffsetPx by remember(item.id) { mutableFloatStateOf(0f) }
    val reachedThreshold = cardWidthPx > 0 && -swipeOffsetPx >= cardWidthPx / 2.6f
    val dragState = rememberDraggableState { delta ->
        val maxSwipe = if (cardWidthPx > 0) cardWidthPx * 0.55f else 220f
        swipeOffsetPx = (swipeOffsetPx + delta).coerceIn(-maxSwipe, 0f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { cardWidthPx = it.width }
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                onDragStopped = {
                    if (cardWidthPx > 0 && -swipeOffsetPx >= cardWidthPx / 2.6f) {
                        swipeOffsetPx = 0f
                        onSwipeDelete()
                    } else {
                        swipeOffsetPx = 0f
                    }
                },
            ),
    ) {
        if (swipeOffsetPx < -1f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        colorResource(R.color.ng_error).copy(alpha = if (reachedThreshold) 1f else 0.8f)
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_book_info_delete),
                    contentDescription = stringResource(R.string.delete),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(
            modifier = Modifier
                .offset { IntOffset(swipeOffsetPx.roundToInt(), 0) }
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onToggleSelect,
                )
        ) {
            Box {
                SearchBookCover(
                    book = item.displaySearchBook,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.74f),
                    coverWidth = when (columns) {
                        1 -> 220.dp
                        2 -> 156.dp
                        4 -> 84.dp
                        else -> 108.dp
                    },
                    coverHeight = when (columns) {
                        1 -> 296.dp
                        2 -> 210.dp
                        4 -> 114.dp
                        else -> 146.dp
                    },
                    bitmapCache = coverBitmapCache,
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(2.dp),
                ) {
                    NgFileSelectionCheckbox(
                        checked = selected,
                        onCheckedChange = { onToggleSelect() },
                        variant = NgFileSelectionCheckboxVariant.COMPACT,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = item.title,
                color = colorResource(R.color.primaryText),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp,
            )
            Text(
                text = item.gridSubtitle,
                color = colorResource(R.color.secondaryText),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BrowseHistoryBottomDock(
    selectedCount: Int,
    totalCount: Int,
    selectAllState: ToggleableState,
    modifier: Modifier = Modifier,
    onToggleSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,
    onCompleteInterval: () -> Unit,
    onAddSelectionToShelf: () -> Unit,
    onDeleteSelection: () -> Unit,
) {
    val menuState = remember { NgPopupToggleState() }
    val moreItems = remember {
        listOf(
            NgExpandableActionMenuItem(
                ACTION_INVERT_SELECTION_ID,
                R.string.revert_selection,
                R.drawable.ic_select_all,
            ),
            NgExpandableActionMenuItem(
                ACTION_SELECT_INTERVAL_ID,
                R.string.check_selected_interval,
                R.drawable.ic_select_interval,
            ),
            NgExpandableActionMenuItem(
                itemId = ACTION_ADD_TO_SHELF_ID,
                titleRes = 0,
                iconRes = R.drawable.ic_add,
                title = "放入书架",
                dividerBefore = true,
            ),
            NgExpandableActionMenuItem(
                ACTION_DELETE_SELECTED_ID,
                R.string.delete,
                R.drawable.ic_book_info_delete,
                dividerBefore = true,
                danger = true,
            ),
        )
    }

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
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NgFileSelectionTriStateCheckbox(
                state = selectAllState,
                onClick = onToggleSelectAll,
                enabled = totalCount > 0,
                variant = NgFileSelectionCheckboxVariant.COMPACT,
            )
            Text(
                text = stringResource(R.string.book_source_selected_count, selectedCount),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
                color = Color(NgTheme.colors.onSurface),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(modifier = Modifier.width(84.dp)) {
                NgFlatActionRail(
                    items = listOf(
                        NgFlatActionRailItem(
                            iconRes = R.drawable.ic_more_horiz,
                            label = stringResource(R.string.more),
                            enabled = selectedCount > 0 || totalCount > 0,
                            emphasized = menuState.expanded,
                        ),
                    ),
                    onItemClick = { menuState.onAnchorClick() },
                    variant = NgFlatActionRailVariant.INLINE_DIVIDED,
                    trailingOverlay = {
                        NgExpandableActionMenu(
                            expanded = menuState.expanded,
                            onDismissRequest = menuState::onDismissRequest,
                            items = moreItems.map { item ->
                                when (item.itemId) {
                                    ACTION_SELECT_INTERVAL_ID,
                                    ACTION_ADD_TO_SHELF_ID,
                                    ACTION_DELETE_SELECTED_ID -> item.copy(enabled = selectedCount > 0)
                                    ACTION_INVERT_SELECTION_ID -> item.copy(enabled = totalCount > 0)
                                    else -> item
                                }
                            },
                            onItemClick = { item ->
                                menuState.close()
                                when (item.itemId) {
                                    ACTION_INVERT_SELECTION_ID -> onInvertSelection()
                                    ACTION_SELECT_INTERVAL_ID -> onCompleteInterval()
                                    ACTION_ADD_TO_SHELF_ID -> onAddSelectionToShelf()
                                    ACTION_DELETE_SELECTED_ID -> onDeleteSelection()
                                }
                            },
                            width = 174.dp,
                            rowMinHeight = 36.dp,
                            bottomPointerHeight = 8.dp,
                            bottomPointerWidth = 18.dp,
                            bottomPointerEndOffset = 34.dp,
                            menuContainerColor = colorResource(R.color.ng_surface_card),
                            offset = DpOffset(x = (-90).dp, y = (-12).dp),
                        )
                    },
                )
            }
        }
    }
}
