package io.legado.app.ui.config.translate

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import io.legado.app.R
import io.legado.app.base.BaseActivity
import io.legado.app.base.ComposeActivityBinding
import io.legado.app.help.translate.BookTitleTranslator
import io.legado.app.help.translate.CategoryDictionaryEntry
import io.legado.app.help.translate.CategoryDictionaryStore
import io.legado.app.help.translate.TranslateHistoryStore
import io.legado.app.help.translate.TranslatedBookHistory
import io.legado.app.ui.design.components.NgButtonVariant
import io.legado.app.ui.design.components.NgStatusTagSpec
import io.legado.app.ui.design.components.NgStatusTagStyle
import io.legado.app.ui.design.components.NgStatusTagVariant
import io.legado.app.ui.design.components.compose.NgExpandableActionMenu
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuVariant
import io.legado.app.ui.design.components.compose.NgFileSelectionCheckbox
import io.legado.app.ui.design.components.compose.NgFileSelectionCheckboxVariant
import io.legado.app.ui.design.components.compose.NgFileSelectionTriStateCheckbox
import io.legado.app.ui.design.components.compose.NgFlatActionRail
import io.legado.app.ui.design.components.compose.NgFlatActionRailItem
import io.legado.app.ui.design.components.compose.NgFlatActionRailVariant
import io.legado.app.ui.design.components.compose.NgFloatingTitleToolbar
import io.legado.app.ui.design.components.compose.NgFormActionButton
import io.legado.app.ui.design.components.compose.NgFormActionButtonAppearance
import io.legado.app.ui.design.components.compose.NgFormField
import io.legado.app.ui.design.components.compose.NgGlassDefaults
import io.legado.app.ui.design.components.compose.NgGlassSurface
import io.legado.app.ui.design.components.compose.NgMaterialRole
import io.legado.app.ui.design.components.compose.NgPopupToggleState
import io.legado.app.ui.design.components.compose.NgSearchBar
import io.legado.app.ui.design.components.compose.NgSearchBarActionButton
import io.legado.app.ui.design.components.compose.NgSearchBarVariant
import io.legado.app.ui.design.components.compose.NgStatusTag
import io.legado.app.ui.design.components.compose.NgVisualSurface
import io.legado.app.ui.design.components.compose.ngSlideSelect
import io.legado.app.ui.design.components.compose.rememberNgLazySlideSelectState
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.ui.source.manage.SourceCheckTaskEntryBanner
import io.legado.app.ui.source.manage.SourceManageBottomDock
import io.legado.app.ui.source.manage.SourceManageRowSkeleton
import io.legado.app.ui.source.manage.SourceManageRowSlotState
import io.legado.app.ui.source.manage.SourceManageTopBar
import io.legado.app.ui.source.manage.SourceMiniTag
import io.legado.app.ui.source.manage.SourceSectionHeaderCard
import io.legado.app.utils.sendToClip
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val SECTION_CATEGORY = "group:category"
private const val SECTION_HISTORY = "group:history"

private const val FILTER_ALL = 0x59000100
private const val FILTER_CATEGORY_ONLY = 0x59000101
private const val FILTER_HISTORY_ONLY = 0x59000102
private const val FILTER_CAT_UNTRANSLATED = 0x59000103
private const val FILTER_CAT_USED = 0x59000104
private const val FILTER_HIST_WITH_CHAPTERS = 0x59000105
private const val FILTER_HIST_WITH_INTRO = 0x59000106

private const val MENU_ADD_CATEGORY = 0x59000201
private const val MENU_BATCH_TRANSLATE = 0x59000202
private const val MENU_RESTORE_PRESETS = 0x59000203
private const val MENU_SORT_PARENT = 0x59000210
private const val MENU_SORT_DESC = 0x59000211
private const val MENU_SORT_TIME = 0x59000212
private const val MENU_SORT_NAME = 0x59000213
private const val MENU_CLEAR_CACHE = 0x59000220
private const val MENU_CLEAR_ALL_HISTORY = 0x59000221

private const val ROW_EDIT = 0x59000301
private const val ROW_COPY_TRANSLATED = 0x59000302
private const val ROW_COPY_ORIGINAL = 0x59000303
private const val ROW_DELETE = 0x59000304

private const val DOCK_SELECT_ALL = 0x59000401
private const val DOCK_INVERT_SELECT = 0x59000402
private const val DOCK_CLEAR_SELECT = 0x59000403

private enum class TranslateManageViewMode { GROUP, LIST }

private enum class TranslateSortMode { TIME, NAME }

private sealed interface TranslateRecordItem {
    val selectionKey: String
    val primaryText: String
    val secondaryText: String?
    val isTranslated: Boolean
    val updatedAt: Long

    data class Category(val entry: CategoryDictionaryEntry) : TranslateRecordItem {
        override val selectionKey: String = "cat:${entry.key}"
        override val primaryText: String = entry.translated.ifBlank { entry.original }
        override val secondaryText: String? = entry.original.takeIf { entry.translated.isNotBlank() && it != entry.translated }
        override val isTranslated: Boolean = entry.translated.isNotBlank()
        override val updatedAt: Long = entry.updatedAt
    }

    data class Book(val book: TranslatedBookHistory) : TranslateRecordItem {
        override val selectionKey: String = "book:${book.engineId}\u0000${book.bookKey}"
        override val primaryText: String = book.displayTitle
        override val secondaryText: String? = book.originalTitle.takeIf { it.isNotBlank() && it != book.displayTitle }
        override val isTranslated: Boolean = book.translatedTitle.isNotBlank()
        override val updatedAt: Long = book.updatedAt
    }
}

private data class TranslateSectionUi(
    val key: String,
    val title: String,
    val isCategorySection: Boolean,
    val items: List<TranslateRecordItem>,
)

private data class SelectedBookRef(
    val engineId: String,
    val bookKey: String,
)

class CategoryDictionaryActivity : BaseActivity<ComposeActivityBinding>() {

    override val binding by viewBinding(ComposeActivityBinding::inflate)

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        binding.composeView.setContent {
            NgAppTheme {
                TranslateManageRoot(
                    onFinish = ::finish,
                    onToast = ::toastOnUi,
                    onCopy = {
                        sendToClip(it)
                        toastOnUi("已复制")
                    },
                )
            }
        }
    }
}

@Composable
private fun TranslateManageRoot(
    onFinish: () -> Unit,
    onToast: (String) -> Unit,
    onCopy: (String) -> Unit,
) {
    val categoryEntries by CategoryDictionaryStore.entriesFlow.collectAsState()
    val historyBooks by TranslateHistoryStore.booksFlow.collectAsState()

    var query by remember { mutableStateOf("") }
    var activeFilterId by remember { mutableIntStateOf(FILTER_ALL) }
    var viewMode by remember { mutableStateOf(TranslateManageViewMode.GROUP) }
    var sortMode by remember { mutableStateOf(TranslateSortMode.TIME) }
    var sortDescending by remember { mutableStateOf(true) }
    var expandedSections by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    // 详情/编辑导航状态
    var detailCategoryKey by remember { mutableStateOf<String?>(null) }
    var isCreatingCategory by remember { mutableStateOf(false) }
    var selectedBookRef by remember { mutableStateOf<SelectedBookRef?>(null) }
    var selectedChapterIndex by remember { mutableStateOf<Int?>(null) }

    val scope = rememberCoroutineScope()
    var translateJob by remember { mutableStateOf<Job?>(null) }
    var isBatchTranslating by remember { mutableStateOf(false) }
    var batchDone by remember { mutableIntStateOf(0) }
    var batchTotal by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        CategoryDictionaryStore.ensureLoaded()
        TranslateHistoryStore.getAllBooks()
    }

    val activeDetailCategory = remember(categoryEntries, detailCategoryKey) {
        detailCategoryKey?.let { key -> categoryEntries.firstOrNull { it.key == key } }
    }
    val activeBook = remember(historyBooks, selectedBookRef) {
        selectedBookRef?.let { ref ->
            historyBooks.firstOrNull { it.engineId == ref.engineId && it.bookKey == ref.bookKey }
        }
    }
    val activeChapter = remember(activeBook, selectedChapterIndex) {
        selectedChapterIndex?.let { idx ->
            activeBook?.chapters?.firstOrNull { it.chapterIndex == idx }
        }
    }

    // 二级/三级编辑页面路由
    if (isCreatingCategory || activeDetailCategory != null) {
        BackHandler {
            isCreatingCategory = false
            detailCategoryKey = null
        }
        CategoryDictionaryDetailScreen(
            entry = activeDetailCategory,
            isNew = isCreatingCategory,
            onBack = {
                isCreatingCategory = false
                detailCategoryKey = null
            },
            onSave = { original, translated ->
                if (original.isBlank()) {
                    onToast("分类原文不能为空")
                    return@CategoryDictionaryDetailScreen
                }
                val saved = CategoryDictionaryStore.upsertEntry(original, translated)
                isCreatingCategory = false
                detailCategoryKey = null
                val usedCount = saved?.usedBy?.size ?: 0
                onToast(
                    if (usedCount > 0) "已保存并同步到 $usedCount 个关联书源"
                    else "已保存分类词条"
                )
            },
            onDelete = activeDetailCategory?.let { target ->
                {
                    CategoryDictionaryStore.deleteEntry(target.key)
                    selectedKeys = selectedKeys - "cat:${target.key}"
                    detailCategoryKey = null
                    onToast("已删除「${target.original}」")
                }
            },
            onToast = onToast,
        )
        return
    }

    if (activeBook != null && activeChapter != null) {
        BackHandler { selectedChapterIndex = null }
        ChapterTranslationEditScreen(
            book = activeBook,
            chapter = activeChapter,
            onBack = { selectedChapterIndex = null },
            onCopy = onCopy,
            onToast = onToast,
        )
        return
    }

    if (activeBook != null) {
        BackHandler {
            selectedBookRef = null
            selectedChapterIndex = null
        }
        BookTranslationEditScreen(
            book = activeBook,
            onBack = {
                selectedBookRef = null
                selectedChapterIndex = null
            },
            onClickChapter = { ch -> selectedChapterIndex = ch.chapterIndex },
            onDeleteBook = {
                TranslateHistoryStore.deleteBook(activeBook.bookKey, engineId = activeBook.engineId)
                BookTitleTranslator.clearCacheEntriesForEngine(
                    activeBook.engineId,
                    listOf(activeBook.originalTitle, activeBook.originalIntro) +
                        activeBook.chapters.map { it.originalChapterTitle },
                )
                selectedKeys = selectedKeys - "book:${activeBook.engineId}\u0000${activeBook.bookKey}"
                selectedBookRef = null
                selectedChapterIndex = null
                onToast("已删除《${activeBook.displayTitle}》的翻译记录")
            },
            onCopy = onCopy,
            onToast = onToast,
        )
        return
    }

    val untranslatedCount = remember(categoryEntries) {
        categoryEntries.count { it.translated.isBlank() }
    }

    val filteredCategories = remember(categoryEntries, query, activeFilterId, sortMode, sortDescending) {
        if (activeFilterId == FILTER_HISTORY_ONLY ||
            activeFilterId == FILTER_HIST_WITH_CHAPTERS ||
            activeFilterId == FILTER_HIST_WITH_INTRO
        ) {
            return@remember emptyList()
        }
        val q = query.trim()
        val filtered = categoryEntries.filter { entry ->
            val passFilter = when (activeFilterId) {
                FILTER_CAT_UNTRANSLATED -> entry.translated.isBlank()
                FILTER_CAT_USED -> entry.usedBy.isNotEmpty()
                else -> true
            }
            if (!passFilter) return@filter false
            if (q.isEmpty()) return@filter true
            entry.original.contains(q, ignoreCase = true) ||
                entry.translated.contains(q, ignoreCase = true) ||
                entry.usedBy.any { it.sourceName.contains(q, ignoreCase = true) }
        }
        val items = filtered.map { TranslateRecordItem.Category(it) }
        sortRecords(items, sortMode, sortDescending)
    }

    val filteredBooks = remember(historyBooks, query, activeFilterId, sortMode, sortDescending) {
        if (activeFilterId == FILTER_CATEGORY_ONLY ||
            activeFilterId == FILTER_CAT_UNTRANSLATED ||
            activeFilterId == FILTER_CAT_USED
        ) {
            return@remember emptyList()
        }
        val q = query.trim()
        val filtered = historyBooks.filter { book ->
            val passFilter = when (activeFilterId) {
                FILTER_HIST_WITH_CHAPTERS -> book.chapters.isNotEmpty()
                FILTER_HIST_WITH_INTRO -> book.translatedIntro.isNotBlank() || book.originalIntro.isNotBlank()
                else -> true
            }
            if (!passFilter) return@filter false
            if (q.isEmpty()) return@filter true
            book.displayTitle.contains(q, ignoreCase = true) ||
                book.originalTitle.contains(q, ignoreCase = true) ||
                book.translatedIntro.contains(q, ignoreCase = true)
        }
        val items = filtered.map { TranslateRecordItem.Book(it) }
        sortRecords(items, sortMode, sortDescending)
    }

    val sections = remember(filteredCategories, filteredBooks, activeFilterId) {
        buildList {
            val showCat = activeFilterId != FILTER_HISTORY_ONLY &&
                activeFilterId != FILTER_HIST_WITH_CHAPTERS &&
                activeFilterId != FILTER_HIST_WITH_INTRO
            val showHist = activeFilterId != FILTER_CATEGORY_ONLY &&
                activeFilterId != FILTER_CAT_UNTRANSLATED &&
                activeFilterId != FILTER_CAT_USED
            if (showCat) {
                add(
                    TranslateSectionUi(
                        key = SECTION_CATEGORY,
                        title = "分类字典",
                        isCategorySection = true,
                        items = filteredCategories,
                    )
                )
            }
            if (showHist) {
                add(
                    TranslateSectionUi(
                        key = SECTION_HISTORY,
                        title = "翻译记录",
                        isCategorySection = false,
                        items = filteredBooks,
                    )
                )
            }
        }
    }

    val allVisibleRecords = remember(filteredCategories, filteredBooks, sortMode, sortDescending) {
        sortRecords(filteredCategories + filteredBooks, sortMode, sortDescending)
    }

    val visibleKeySet = remember(allVisibleRecords) {
        allVisibleRecords.mapTo(LinkedHashSet()) { it.selectionKey }
    }
    val effectiveSelectedKeys = remember(selectedKeys, visibleKeySet) {
        selectedKeys.intersect(visibleKeySet)
    }

    // 搜索或定向筛选时自动展开有结果的分组
    val effectiveExpandedSections = remember(expandedSections, query, activeFilterId, sections) {
        if (query.isNotBlank() || activeFilterId != FILTER_ALL) {
            sections.filter { it.items.isNotEmpty() }.mapTo(HashSet()) { it.key }
        } else {
            expandedSections
        }
    }

    fun startBatchTranslate() {
        if (isBatchTranslating) {
            translateJob?.cancel()
            translateJob = null
            isBatchTranslating = false
            return
        }
        if (untranslatedCount <= 0) {
            onToast("没有未翻译的分类词条")
            return
        }
        isBatchTranslating = true
        batchDone = 0
        batchTotal = untranslatedCount
        translateJob = scope.launch {
            try {
                val result = CategoryDictionaryStore.translateUntranslatedWithEngine { done, total ->
                    batchDone = done
                    batchTotal = total
                }
                onToast(
                    if (result.translated > 0) {
                        "已翻译并保存 ${result.translated} 条分类" +
                            if (result.failed > 0) "，${result.failed} 条未匹配" else ""
                    } else {
                        "未获取到有效译文，请检查翻译引擎配置"
                    }
                )
            } finally {
                isBatchTranslating = false
                translateJob = null
            }
        }
    }

    fun deleteSingleRecord(item: TranslateRecordItem) {
        when (item) {
            is TranslateRecordItem.Category -> {
                CategoryDictionaryStore.deleteEntry(item.entry.key)
                selectedKeys = selectedKeys - item.selectionKey
                onToast("已删除「${item.entry.original}」")
            }
            is TranslateRecordItem.Book -> {
                TranslateHistoryStore.deleteBook(item.book.bookKey, engineId = item.book.engineId)
                BookTitleTranslator.clearCacheEntriesForEngine(
                    item.book.engineId,
                    listOf(item.book.originalTitle, item.book.originalIntro) +
                        item.book.chapters.map { it.originalChapterTitle },
                )
                selectedKeys = selectedKeys - item.selectionKey
                onToast("已删除《${item.book.displayTitle}》的翻译记录")
            }
        }
    }

    fun deleteSelectedRecords() {
        val targets = allVisibleRecords.filter { it.selectionKey in effectiveSelectedKeys }
        if (targets.isEmpty()) return
        val catKeys = targets.filterIsInstance<TranslateRecordItem.Category>().map { it.entry.key }
        val books = targets.filterIsInstance<TranslateRecordItem.Book>().map { it.book }
        if (catKeys.isNotEmpty()) {
            CategoryDictionaryStore.deleteEntries(catKeys)
        }
        if (books.isNotEmpty()) {
            books.groupBy { it.engineId }.forEach { (eid, list) ->
                TranslateHistoryStore.deleteBooks(list.map { it.bookKey }, engineId = eid)
                val cacheTexts = buildList {
                    for (b in list) {
                        add(b.originalTitle)
                        add(b.originalIntro)
                        b.chapters.forEach { add(it.originalChapterTitle) }
                    }
                }
                BookTitleTranslator.clearCacheEntriesForEngine(eid, cacheTexts)
            }
        }
        selectedKeys = selectedKeys - targets.mapTo(HashSet()) { it.selectionKey }
        onToast("已删除 ${targets.size} 条记录")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        TranslateManageTopBar(
            query = query,
            activeFilterId = activeFilterId,
            viewMode = viewMode,
            sortMode = sortMode,
            sortDescending = sortDescending,
            onQueryChange = { query = it },
            onBack = onFinish,
            onFilterChange = { activeFilterId = it },
            onToggleViewMode = {
                viewMode = if (viewMode == TranslateManageViewMode.GROUP) {
                    TranslateManageViewMode.LIST
                } else {
                    TranslateManageViewMode.GROUP
                }
            },
            onMenuClick = { itemId ->
                when (itemId) {
                    MENU_ADD_CATEGORY -> isCreatingCategory = true
                    MENU_BATCH_TRANSLATE -> startBatchTranslate()
                    MENU_RESTORE_PRESETS -> {
                        val count = CategoryDictionaryStore.restorePresets()
                        onToast(if (count > 0) "已补全 $count 条预设分类" else "预设分类已完整")
                    }
                    MENU_SORT_DESC -> sortDescending = !sortDescending
                    MENU_SORT_TIME -> sortMode = TranslateSortMode.TIME
                    MENU_SORT_NAME -> sortMode = TranslateSortMode.NAME
                    MENU_CLEAR_CACHE -> {
                        val count = BookTitleTranslator.cacheSize()
                        BookTitleTranslator.clearCache()
                        onToast(if (count > 0) "已清空 $count 条临时译名缓存" else "暂无临时译名缓存")
                    }
                    MENU_CLEAR_ALL_HISTORY -> {
                        TranslateHistoryStore.clearAll()
                        BookTitleTranslator.clearCache()
                        selectedKeys = selectedKeys.filterNot { it.startsWith("book:") }.toSet()
                        onToast("已清空全部书籍翻译记录与缓存")
                    }
                }
            },
        )

        TranslateManagePanel(
            sections = sections,
            flatRecords = allVisibleRecords,
            query = query,
            viewMode = viewMode,
            expandedSections = effectiveExpandedSections,
            selectedKeys = effectiveSelectedKeys,
            onToggleSection = { sectionKey ->
                expandedSections = if (sectionKey in expandedSections) {
                    expandedSections - sectionKey
                } else {
                    expandedSections + sectionKey
                }
            },
            onSectionSelectionChange = { sectionItems, selectAll ->
                val keys = sectionItems.mapTo(HashSet()) { it.selectionKey }
                selectedKeys = if (selectAll) selectedKeys + keys else selectedKeys - keys
            },
            onItemSelectionChange = { key, checked ->
                selectedKeys = if (checked) selectedKeys + key else selectedKeys - key
            },
            onItemClick = { item ->
                when (item) {
                    is TranslateRecordItem.Category -> detailCategoryKey = item.entry.key
                    is TranslateRecordItem.Book -> {
                        selectedBookRef = SelectedBookRef(item.book.engineId, item.book.bookKey)
                        selectedChapterIndex = null
                    }
                }
            },
            onItemDelete = ::deleteSingleRecord,
            onCopy = onCopy,
            modifier = Modifier.weight(1f),
        )

        if (untranslatedCount > 0 || isBatchTranslating) {
            TranslateBatchBanner(
                untranslatedCount = untranslatedCount,
                isTranslating = isBatchTranslating,
                done = batchDone,
                total = batchTotal,
                onAction = ::startBatchTranslate,
            )
        }

        val selectAllState = remember(allVisibleRecords, effectiveSelectedKeys) {
            selectionStateOfRecords(allVisibleRecords, effectiveSelectedKeys)
        }
        TranslateManageBottomDock(
            selectedCount = effectiveSelectedKeys.size,
            totalCount = allVisibleRecords.size,
            selectAllState = selectAllState,
            onToggleSelectAll = {
                selectedKeys = if (selectAllState == ToggleableState.On) {
                    selectedKeys - visibleKeySet
                } else {
                    selectedKeys + visibleKeySet
                }
            },
            onDeleteSelected = ::deleteSelectedRecords,
            onMoreAction = { itemId ->
                when (itemId) {
                    DOCK_SELECT_ALL -> selectedKeys = selectedKeys + visibleKeySet
                    DOCK_INVERT_SELECT -> {
                        val flipped = visibleKeySet - effectiveSelectedKeys
                        selectedKeys = (selectedKeys - visibleKeySet) + flipped
                    }
                    DOCK_CLEAR_SELECT -> selectedKeys = selectedKeys - visibleKeySet
                    MENU_BATCH_TRANSLATE -> startBatchTranslate()
                    MENU_CLEAR_CACHE -> {
                        val count = BookTitleTranslator.cacheSize()
                        BookTitleTranslator.clearCache()
                        onToast(if (count > 0) "已清空 $count 条临时译名缓存" else "暂无临时译名缓存")
                    }
                    MENU_CLEAR_ALL_HISTORY -> {
                        TranslateHistoryStore.clearAll()
                        BookTitleTranslator.clearCache()
                        selectedKeys = selectedKeys.filterNot { it.startsWith("book:") }.toSet()
                        onToast("已清空全部书籍翻译记录与缓存")
                    }
                }
            },
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
        )
    }
}

private fun sortRecords(
    items: List<TranslateRecordItem>,
    sortMode: TranslateSortMode,
    descending: Boolean,
): List<TranslateRecordItem> {
    val comparator = when (sortMode) {
        TranslateSortMode.TIME -> compareBy<TranslateRecordItem> { it.updatedAt }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.primaryText }
        TranslateSortMode.NAME -> compareBy<TranslateRecordItem, String>(String.CASE_INSENSITIVE_ORDER) {
            it.primaryText
        }
    }
    val sorted = items.sortedWith(comparator)
    return if (descending) sorted.asReversed() else sorted
}

private fun selectionStateOfRecords(
    items: List<TranslateRecordItem>,
    selectedKeys: Set<String>,
): ToggleableState {
    if (items.isEmpty()) return ToggleableState.Off
    var count = 0
    for (item in items) {
        if (item.selectionKey in selectedKeys) count++
    }
    return when {
        count == 0 -> ToggleableState.Off
        count == items.size -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }
}

@Composable
private fun TranslateManageTopBar(
    query: String,
    activeFilterId: Int,
    viewMode: TranslateManageViewMode,
    sortMode: TranslateSortMode,
    sortDescending: Boolean,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onFilterChange: (Int) -> Unit,
    onToggleViewMode: () -> Unit,
    onMenuClick: (Int) -> Unit,
) {
    val filterItems = remember(activeFilterId) {
        listOf(
            NgExpandableActionMenuItem(FILTER_ALL, R.string.all, R.drawable.ic_select_all, checked = activeFilterId == FILTER_ALL),
            NgExpandableActionMenuItem(FILTER_CATEGORY_ONLY, 0, R.drawable.ic_translate, title = "仅分类字典", checked = activeFilterId == FILTER_CATEGORY_ONLY),
            NgExpandableActionMenuItem(FILTER_HISTORY_ONLY, 0, R.drawable.ic_chapter_list, title = "仅翻译记录", checked = activeFilterId == FILTER_HISTORY_ONLY),
            NgExpandableActionMenuItem(FILTER_CAT_UNTRANSLATED, 0, R.drawable.ic_translate, title = "未翻译分类", dividerBefore = true, checked = activeFilterId == FILTER_CAT_UNTRANSLATED),
            NgExpandableActionMenuItem(FILTER_CAT_USED, 0, R.drawable.ic_groups, title = "已关联分类", checked = activeFilterId == FILTER_CAT_USED),
            NgExpandableActionMenuItem(FILTER_HIST_WITH_CHAPTERS, 0, R.drawable.ic_chapter_list, title = "含正文章节", dividerBefore = true, checked = activeFilterId == FILTER_HIST_WITH_CHAPTERS),
            NgExpandableActionMenuItem(FILTER_HIST_WITH_INTRO, 0, R.drawable.ic_check_circle_outline, title = "含简介译文", checked = activeFilterId == FILTER_HIST_WITH_INTRO),
        )
    }

    val sortChildren = remember(sortMode, sortDescending) {
        listOf(
            NgExpandableActionMenuItem(MENU_SORT_DESC, R.string.sort_desc, R.drawable.ic_swap_vert, checked = sortDescending),
            NgExpandableActionMenuItem(MENU_SORT_TIME, 0, R.drawable.ic_history, title = "按最近更新", checked = sortMode == TranslateSortMode.TIME),
            NgExpandableActionMenuItem(MENU_SORT_NAME, R.string.sort_by_name, R.drawable.ic_sort, checked = sortMode == TranslateSortMode.NAME),
        )
    }

    val mainMenuItems = remember(sortChildren) {
        listOf(
            NgExpandableActionMenuItem(MENU_ADD_CATEGORY, R.string.add, R.drawable.ic_add, title = "新增分类词条"),
            NgExpandableActionMenuItem(MENU_BATCH_TRANSLATE, 0, R.drawable.ic_translate, title = "一键翻译未翻译分类"),
            NgExpandableActionMenuItem(MENU_RESTORE_PRESETS, R.string.refresh, R.drawable.ic_refresh_black_24dp, title = "补全预设分类"),
            NgExpandableActionMenuItem(MENU_SORT_PARENT, R.string.sort, R.drawable.ic_sort, dividerBefore = true, children = sortChildren),
            NgExpandableActionMenuItem(MENU_CLEAR_CACHE, 0, R.drawable.ic_refresh_black_24dp, title = "清空临时译名缓存", dividerBefore = true),
            NgExpandableActionMenuItem(MENU_CLEAR_ALL_HISTORY, 0, R.drawable.ic_book_info_delete, title = "清空全部翻译记录", danger = true),
        )
    }

    SourceManageTopBar(
        query = query,
        searchHint = "搜索分类、书名或译文",
        filterActive = activeFilterId != FILTER_ALL,
        filterItems = filterItems,
        filterDefaultExpandedItemIds = emptySet(),
        isGroupView = viewMode == TranslateManageViewMode.GROUP,
        mainMenuActive = false,
        mainMenuItems = mainMenuItems,
        mainMenuDefaultExpandedItemIds = emptySet(),
        onBack = onBack,
        onQueryChange = onQueryChange,
        onFilterItemClick = { onFilterChange(it.itemId) },
        onToggleViewMode = onToggleViewMode,
        onMainMenuItemClick = { onMenuClick(it.itemId) },
    )
}

@Composable
private fun TranslateManagePanel(
    sections: List<TranslateSectionUi>,
    flatRecords: List<TranslateRecordItem>,
    query: String,
    viewMode: TranslateManageViewMode,
    expandedSections: Set<String>,
    selectedKeys: Set<String>,
    onToggleSection: (String) -> Unit,
    onSectionSelectionChange: (List<TranslateRecordItem>, Boolean) -> Unit,
    onItemSelectionChange: (String, Boolean) -> Unit,
    onItemClick: (TranslateRecordItem) -> Unit,
    onItemDelete: (TranslateRecordItem) -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val panelShape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp)
    val panelStyle = NgGlassDefaults.bookDetailStyle(
        containerColor = colorResource(R.color.ng_surface_card),
    )
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 14.dp, top = 4.dp, end = 14.dp, bottom = 8.dp),
    ) {
        when {
            flatRecords.isEmpty() && viewMode == TranslateManageViewMode.LIST -> NgGlassSurface(
                modifier = Modifier.fillMaxSize(),
                role = NgMaterialRole.CONTENT,
                shape = panelShape,
                style = panelStyle,
                liquidCornerRadius = NgTheme.shapes.mediumDp.dp,
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (query.isNotBlank()) "未找到匹配的翻译记录" else stringResource(R.string.empty),
                        color = Color(NgTheme.colors.onSurfaceVariant),
                        fontSize = 14.sp,
                    )
                }
            }

            viewMode == TranslateManageViewMode.GROUP -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
            ) {
                sections.forEach { section ->
                    val expanded = section.key in expandedSections
                    item(key = "section:${section.key}") {
                        TranslateSectionHeader(
                            section = section,
                            expanded = expanded,
                            selectionState = selectionStateOfRecords(section.items, selectedKeys),
                            onToggle = { onToggleSection(section.key) },
                            onToggleSelection = {
                                val selectAll = selectionStateOfRecords(section.items, selectedKeys) != ToggleableState.On
                                onSectionSelectionChange(section.items, selectAll)
                            },
                        )
                    }
                    if (expanded) {
                        if (section.items.isEmpty()) {
                            item(key = "empty:${section.key}") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(colorResource(R.color.ng_surface_card))
                                        .padding(vertical = 20.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (section.isCategorySection) "暂无分类词条" else "暂无书籍翻译记录",
                                        color = Color(NgTheme.colors.onSurfaceVariant),
                                        fontSize = 13.sp,
                                    )
                                }
                            }
                        } else {
                            items(
                                items = section.items,
                                key = { item -> "${section.key}:${item.selectionKey}" },
                            ) { item ->
                                TranslateManageRow(
                                    item = item,
                                    selected = item.selectionKey in selectedKeys,
                                    showDivider = true,
                                    showTypeTag = false,
                                    onSelectionChange = { checked -> onItemSelectionChange(item.selectionKey, checked) },
                                    onClick = { onItemClick(item) },
                                    onSwipeDelete = { onItemDelete(item) },
                                    onCopy = onCopy,
                                    modifier = Modifier.background(colorResource(R.color.ng_surface_card)),
                                )
                            }
                        }
                    }
                }
            }

            else -> NgGlassSurface(
                modifier = Modifier.fillMaxSize(),
                role = NgMaterialRole.CONTENT,
                shape = panelShape,
                style = panelStyle,
                liquidCornerRadius = NgTheme.shapes.mediumDp.dp,
            ) {
                val listState = rememberLazyListState()
                val slideSelectState = rememberNgLazySlideSelectState(
                    listState = listState,
                    isSelected = { index ->
                        flatRecords.getOrNull(index)?.selectionKey?.let(selectedKeys::contains) == true
                    },
                    onSelectionChange = { index, isSelected ->
                        flatRecords.getOrNull(index)?.let {
                            onItemSelectionChange(it.selectionKey, isSelected)
                        }
                    },
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .ngSlideSelect(
                            state = slideSelectState,
                            enabled = flatRecords.isNotEmpty(),
                            slideAreaStart = 0.dp,
                            slideAreaEnd = 32.dp,
                        ),
                    state = listState,
                ) {
                    itemsIndexed(
                        items = flatRecords,
                        key = { _, item -> item.selectionKey },
                    ) { index, item ->
                        TranslateManageRow(
                            item = item,
                            selected = item.selectionKey in selectedKeys,
                            showDivider = index < flatRecords.lastIndex,
                            showTypeTag = true,
                            onSelectionChange = { checked -> onItemSelectionChange(item.selectionKey, checked) },
                            onClick = { onItemClick(item) },
                            onSwipeDelete = { onItemDelete(item) },
                            onCopy = onCopy,
                            modifier = Modifier,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TranslateSectionHeader(
    section: TranslateSectionUi,
    expanded: Boolean,
    selectionState: ToggleableState,
    onToggle: () -> Unit,
    onToggleSelection: () -> Unit,
) {
    SourceSectionHeaderCard(
        title = section.title,
        count = section.items.size,
        expanded = expanded,
        isNormal = section.isCategorySection,
        selectionState = selectionState,
        onToggleExpand = onToggle,
        onLongClickDelete = null,
        onToggleSelection = { onToggleSelection() },
        checkboxEnabled = section.items.isNotEmpty(),
        statusDotColor = if (section.isCategorySection) {
            colorResource(R.color.ng_success).copy(alpha = 0.9f)
        } else {
            Color(NgTheme.colors.primary).copy(alpha = 0.9f)
        },
    )
}

@Composable
private fun TranslateManageRow(
    item: TranslateRecordItem,
    selected: Boolean,
    showDivider: Boolean,
    showTypeTag: Boolean,
    onSelectionChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    onSwipeDelete: () -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rowMenuItems = remember(item.selectionKey, item.primaryText, item.secondaryText) {
        buildList {
            add(
                NgExpandableActionMenuItem(
                    itemId = ROW_EDIT,
                    titleRes = 0,
                    title = "编辑翻译",
                    iconRes = R.drawable.ic_edit,
                )
            )
            add(
                NgExpandableActionMenuItem(
                    itemId = ROW_COPY_TRANSLATED,
                    titleRes = 0,
                    title = if (item.isTranslated) "复制译文" else "复制文本",
                    iconRes = R.drawable.ic_translate,
                )
            )
            if (!item.secondaryText.isNullOrBlank()) {
                add(
                    NgExpandableActionMenuItem(
                        itemId = ROW_COPY_ORIGINAL,
                        titleRes = 0,
                        title = "复制原文",
                        iconRes = R.drawable.ic_check,
                    )
                )
            }
            add(
                NgExpandableActionMenuItem(
                    itemId = ROW_DELETE,
                    titleRes = R.string.delete,
                    iconRes = R.drawable.ic_book_info_delete,
                    dividerBefore = true,
                    danger = true,
                )
            )
        }
    }

    SourceManageRowSkeleton(
        sourceKey = item.selectionKey,
        title = item.primaryText,
        subtitle = item.secondaryText,
        enabled = true,
        slotState = SourceManageRowSlotState(
            selected = selected,
            showDivider = showDivider,
            manualSort = false,
            modifier = modifier,
        ),
        rowHeight = if (item.secondaryText != null) 56.dp else 52.dp,
        statusDotColor = if (item.isTranslated) Color(0xFF22C55E) else Color(0xFFF59E0B),
        menuItems = rowMenuItems,
        menuVariant = NgExpandableActionMenuVariant.SIDE_SLIDE,
        onSelectionChange = onSelectionChange,
        onClick = onClick,
        onSwipeDelete = onSwipeDelete,
        onMenuItemClick = { menuItem ->
            when (menuItem.itemId) {
                ROW_EDIT -> onClick()
                ROW_COPY_TRANSLATED -> onCopy(item.primaryText)
                ROW_COPY_ORIGINAL -> item.secondaryText?.let(onCopy)
                ROW_DELETE -> onSwipeDelete()
            }
        },
        tagsContent = {
            if (showTypeTag) {
                TranslateMiniTag(
                    text = if (item is TranslateRecordItem.Category) "分类" else "书籍",
                    containerColor = Color(NgTheme.colors.primaryContainer),
                    contentColor = Color(NgTheme.colors.primary),
                )
            }
            when (item) {
                is TranslateRecordItem.Category -> {
                    if (!item.isTranslated) {
                        TranslateMiniTag(
                            text = "未译",
                            containerColor = colorResource(R.color.ng_error_container),
                            contentColor = colorResource(R.color.ng_error),
                        )
                    }
                    if (item.entry.usedBy.isNotEmpty()) {
                        TranslateMiniTag(
                            text = "关联${item.entry.usedBy.size}",
                            containerColor = colorResource(R.color.ng_success_container),
                            contentColor = colorResource(R.color.ng_success),
                        )
                    }
                    if (item.entry.isPreset) {
                        TranslateMiniTag(
                            text = "预设",
                            containerColor = Color(NgTheme.colors.surfaceContainerLow),
                            contentColor = Color(NgTheme.colors.onSurfaceVariant),
                        )
                    }
                }
                is TranslateRecordItem.Book -> {
                    if (item.book.chapters.isNotEmpty()) {
                        TranslateMiniTag(
                            text = "${item.book.chapters.size}章",
                            containerColor = Color(NgTheme.colors.primaryContainer),
                            contentColor = Color(NgTheme.colors.primary),
                        )
                    }
                    if (item.book.translatedIntro.isNotBlank() || item.book.originalIntro.isNotBlank()) {
                        TranslateMiniTag(
                            text = "简介",
                            containerColor = colorResource(R.color.ng_info_container),
                            contentColor = colorResource(R.color.ng_info),
                        )
                    }
                }
            }
        },
    )
}

@Composable
internal fun TranslateMiniTag(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    SourceMiniTag(
        text = text,
        containerColor = containerColor,
        contentColor = contentColor,
    )
}

@Composable
private fun TranslateBatchBanner(
    untranslatedCount: Int,
    isTranslating: Boolean,
    done: Int,
    total: Int,
    onAction: () -> Unit,
) {
    val primary = Color(NgTheme.colors.primary)
    val fraction = if (isTranslating && total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    SourceCheckTaskEntryBanner(
        text = if (isTranslating) {
            "正在使用翻译引擎翻译分类 ($done/$total)..."
        } else {
            "有 $untranslatedCount 条未翻译分类，点击一键翻译"
        },
        running = isTranslating,
        progressFraction = fraction,
        onOpen = onAction,
        iconRes = R.drawable.ic_translate,
        endPadding = 14.dp,
    ) {
        Text(
            text = if (isTranslating) "停止" else "一键翻译",
            color = if (isTranslating) colorResource(R.color.ng_error) else primary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun TranslateManageBottomDock(
    selectedCount: Int,
    totalCount: Int,
    selectAllState: ToggleableState,
    onToggleSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    onMoreAction: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val moreItems = remember {
        listOf(
            NgExpandableActionMenuItem(DOCK_SELECT_ALL, R.string.select_all, R.drawable.ic_select_all),
            NgExpandableActionMenuItem(DOCK_INVERT_SELECT, 0, R.drawable.ic_swap_vert, title = "反选"),
            NgExpandableActionMenuItem(DOCK_CLEAR_SELECT, 0, R.drawable.ic_clear, title = "取消选择"),
            NgExpandableActionMenuItem(MENU_BATCH_TRANSLATE, 0, R.drawable.ic_translate, title = "一键翻译未翻译分类", dividerBefore = true),
            NgExpandableActionMenuItem(MENU_CLEAR_CACHE, 0, R.drawable.ic_refresh_black_24dp, title = "清空临时译名缓存"),
            NgExpandableActionMenuItem(MENU_CLEAR_ALL_HISTORY, 0, R.drawable.ic_book_info_delete, title = "清空全部翻译记录", danger = true),
        )
    }

    SourceManageBottomDock(
        selectedCount = selectedCount,
        totalCount = totalCount,
        selectAllState = selectAllState,
        moreItems = moreItems,
        onSelectAll = onToggleSelectAll,
        onClearSelection = onToggleSelectAll,
        onDeleteSelection = onDeleteSelected,
        onMoreItemClick = { onMoreAction(it.itemId) },
        modifier = modifier,
        selectedCountText = "已选 $selectedCount / $totalCount",
        moreEnabled = true,
        moreMenuWidth = 184.dp,
        moreMenuOffset = DpOffset(x = (-100).dp, y = (-12).dp),
    )
}

@Composable
private fun CategoryDictionaryDetailScreen(
    entry: CategoryDictionaryEntry?,
    isNew: Boolean,
    onBack: () -> Unit,
    onSave: (original: String, translated: String) -> Unit,
    onDelete: (() -> Unit)?,
    onToast: (String) -> Unit,
) {
    var originalText by remember(entry?.key, isNew) { mutableStateOf(entry?.original.orEmpty()) }
    var translatedText by remember(entry?.key, isNew) { mutableStateOf(entry?.translated.orEmpty()) }
    var translatingSingle by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val primaryText = Color(NgTheme.colors.onSurface)
    val secondaryText = Color(NgTheme.colors.onSurfaceVariant)
    val primary = Color(NgTheme.colors.primary)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        NgFloatingTitleToolbar(
            title = if (isNew) "新增分类词条" else "编辑分类译文",
            onBack = onBack,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NgGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                role = NgMaterialRole.CONTENT,
                shape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp),
                style = NgGlassDefaults.bookDetailStyle(
                    containerColor = colorResource(R.color.ng_surface_card),
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "编辑译文",
                        color = primaryText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    NgFormField(
                        label = "分类原文",
                        value = originalText,
                        onValueChange = { if (isNew) originalText = it },
                        placeholder = "例如：Most Viewed / Big Tits",
                        readOnly = !isNew,
                    )
                    NgFormField(
                        label = "中文译文",
                        value = translatedText,
                        onValueChange = { translatedText = it },
                        placeholder = "输入中文分类名（留空表示未翻译）",
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NgFormActionButton(
                            text = if (translatingSingle) "翻译中..." else "引擎翻译",
                            onClick = {
                                val src = originalText.trim()
                                if (src.isEmpty() || translatingSingle) return@NgFormActionButton
                                translatingSingle = true
                                scope.launch {
                                    try {
                                        val dst = withContext(IO) {
                                            BookTitleTranslator.translateText(src)
                                        }
                                        if (!dst.isNullOrBlank()) {
                                            translatedText = dst
                                        } else {
                                            onToast("未获取到有效译文")
                                        }
                                    } finally {
                                        translatingSingle = false
                                    }
                                }
                            },
                            enabled = !translatingSingle && originalText.isNotBlank(),
                            variant = NgButtonVariant.OUTLINE,
                            appearance = NgFormActionButtonAppearance.DIALOG,
                        )
                        if (onDelete != null) {
                            NgFormActionButton(
                                text = stringResource(R.string.delete),
                                onClick = onDelete,
                                variant = NgButtonVariant.OUTLINE,
                                appearance = NgFormActionButtonAppearance.DIALOG,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        NgFormActionButton(
                            text = stringResource(R.string.save),
                            onClick = { onSave(originalText, translatedText) },
                            variant = NgButtonVariant.PRIMARY,
                            appearance = NgFormActionButtonAppearance.DIALOG,
                        )
                    }
                }
            }

            NgGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                role = NgMaterialRole.CONTENT,
                shape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp),
                style = NgGlassDefaults.bookDetailStyle(
                    containerColor = colorResource(R.color.ng_surface_card),
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val usedList = entry?.usedBy.orEmpty()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "关联书源 (${usedList.size})",
                            color = primaryText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        if (usedList.isNotEmpty()) {
                            Text(
                                text = "保存后自动同步",
                                color = primary,
                                fontSize = 11.sp,
                            )
                        }
                    }
                    if (usedList.isEmpty()) {
                        Text(
                            text = "暂无关联书源。当发现或订阅页开启分类字典翻译并命中此词条时，将自动记录到此列表中。",
                            color = secondaryText,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                    } else {
                        usedList.forEachIndexed { idx, usage ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = secondaryText.copy(alpha = 0.12f),
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                NgStatusTag(
                                    spec = NgStatusTagSpec(
                                        text = if (usage.sourceType == "rss") "订阅" else "书源",
                                        variant = if (usage.sourceType == "rss") {
                                            NgStatusTagVariant.INFO
                                        } else {
                                            NgStatusTagVariant.SUCCESS
                                        },
                                        style = NgStatusTagStyle.COMPACT,
                                    )
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = usage.sourceName.ifBlank { usage.sourceKey },
                                        color = primaryText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (usage.sourceKey.isNotBlank() && usage.sourceKey != usage.sourceName) {
                                        Text(
                                            text = usage.sourceKey,
                                            color = secondaryText,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
