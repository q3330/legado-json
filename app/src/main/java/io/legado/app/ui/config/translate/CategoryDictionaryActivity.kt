package io.legado.app.ui.config.translate

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import io.legado.app.R
import io.legado.app.base.BaseActivity
import io.legado.app.base.ComposeActivityBinding
import io.legado.app.help.translate.BookTitleTranslator
import io.legado.app.help.translate.CategoryDictionaryEntry
import io.legado.app.help.translate.CategoryDictionaryStore
import io.legado.app.ui.design.components.NgButtonVariant
import io.legado.app.ui.design.components.NgStatusTagSpec
import io.legado.app.ui.design.components.NgStatusTagStyle
import io.legado.app.ui.design.components.NgStatusTagVariant
import io.legado.app.ui.design.components.compose.NgExpandableActionMenu
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuVariant
import io.legado.app.ui.design.components.compose.NgFloatingTabBar
import io.legado.app.ui.design.components.compose.NgFloatingTabSpec
import io.legado.app.ui.design.components.compose.NgFloatingTitleToolbar
import io.legado.app.ui.design.components.compose.NgFloatingToolbarBackButton
import io.legado.app.ui.design.components.compose.NgFormActionButton
import io.legado.app.ui.design.components.compose.NgFormActionButtonAppearance
import io.legado.app.ui.design.components.compose.NgFormField
import io.legado.app.ui.design.components.compose.NgGlassDefaults
import io.legado.app.ui.design.components.compose.NgGlassSurface
import io.legado.app.ui.design.components.compose.NgMaterialRole
import io.legado.app.ui.design.components.compose.NgPopupToggleState
import io.legado.app.ui.design.components.compose.NgSearchBar
import io.legado.app.ui.design.components.compose.NgSearchBarVariant
import io.legado.app.ui.design.components.compose.NgStatusTag
import io.legado.app.ui.design.components.compose.NgVisualSurface
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.utils.sendToClip
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MENU_ADD_ENTRY = 0x59000001
private const val MENU_BATCH_TRANSLATE = 0x59000002
private const val MENU_RESTORE_PRESETS = 0x59000003

private const val FILTER_ALL = 0x59000100
private const val FILTER_UNTRANSLATED = 0x59000101
private const val FILTER_USED = 0x59000102
private const val FILTER_PRESET = 0x59000103

private enum class CategoryDictViewMode { GROUP, LIST }

private enum class CategoryDictGroupKey(val key: String, val title: String) {
    UNTRANSLATED("untranslated", "未翻译"),
    USED("used", "已关联"),
    PRESET("preset", "预设"),
    CUSTOM("custom", "自定义"),
}

private data class CategoryDictSectionUi(
    val key: String,
    val title: String,
    val entries: List<CategoryDictionaryEntry>,
)

class CategoryDictionaryActivity : BaseActivity<ComposeActivityBinding>(imageBg = false) {

    override val binding by viewBinding(ComposeActivityBinding::inflate)

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        binding.composeView.setContent {
            NgAppTheme {
                CategoryAndHistoryRoot(
                    onFinish = ::finish,
                    onToast = ::toastOnUi,
                    onCopy = { sendToClip(it) },
                )
            }
        }
    }
}

@Composable
private fun CategoryAndHistoryRoot(
    onFinish: () -> Unit,
    onToast: (String) -> Unit,
    onCopy: (String) -> Unit,
) {
    var activeTab by remember { mutableIntStateOf(0) }
    var historySelectedBookKey by remember { mutableStateOf<String?>(null) }
    var historySelectedChapterIndex by remember { mutableStateOf<Int?>(null) }

    if (activeTab == 1) {
        BackHandler(enabled = historySelectedBookKey != null || historySelectedChapterIndex != null) {
            if (historySelectedChapterIndex != null) {
                historySelectedChapterIndex = null
            } else {
                historySelectedBookKey = null
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colorResource(R.color.background))
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            if (historySelectedBookKey == null) {
                NgFloatingTabBar(
                    items = listOf(
                        NgFloatingTabSpec(text = "分类字典"),
                        NgFloatingTabSpec(text = "翻译记录"),
                    ),
                    selectedIndex = activeTab,
                    onTabSelected = { activeTab = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            TranslateHistoryManageTab(
                engineId = "",
                selectedBookKey = historySelectedBookKey,
                selectedChapterIndex = historySelectedChapterIndex,
                onSelectBook = {
                    historySelectedBookKey = it
                    if (it == null) historySelectedChapterIndex = null
                },
                onSelectChapter = { historySelectedChapterIndex = it },
                onBackToRoot = onFinish,
                onToast = onToast,
                onCopy = onCopy,
                modifier = Modifier.weight(1f),
            )
        }
        return
    }

    CategoryDictionaryRoot(
        onFinish = onFinish,
        onToast = onToast,
        tabBar = {
            NgFloatingTabBar(
                items = listOf(
                    NgFloatingTabSpec(text = "分类字典"),
                    NgFloatingTabSpec(text = "翻译记录"),
                ),
                selectedIndex = activeTab,
                onTabSelected = { activeTab = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )
        },
    )
}

@Composable
private fun CategoryDictionaryRoot(
    onFinish: () -> Unit,
    onToast: (String) -> Unit,
    tabBar: (@Composable () -> Unit)? = null,
) {
    val entries by CategoryDictionaryStore.entriesFlow.collectAsState()
    var query by remember { mutableStateOf("") }
    var activeFilterId by remember { mutableIntStateOf(FILTER_ALL) }
    var viewMode by remember { mutableStateOf(CategoryDictViewMode.GROUP) }
    var expandedSections by remember {
        mutableStateOf(
            setOf(
                CategoryDictGroupKey.UNTRANSLATED.key,
                CategoryDictGroupKey.USED.key,
            )
        )
    }
    var detailEntryKey by remember { mutableStateOf<String?>(null) }
    var isCreatingEntry by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    var translateJob by remember { mutableStateOf<Job?>(null) }
    var isBatchTranslating by remember { mutableStateOf(false) }
    var batchDone by remember { mutableIntStateOf(0) }
    var batchTotal by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        CategoryDictionaryStore.ensureLoaded()
    }

    val activeDetailEntry = remember(entries, detailEntryKey) {
        detailEntryKey?.let { k -> entries.firstOrNull { it.key == k } }
    }

    if (isCreatingEntry || activeDetailEntry != null) {
        BackHandler {
            isCreatingEntry = false
            detailEntryKey = null
        }
        CategoryDictionaryDetailScreen(
            entry = activeDetailEntry,
            isNew = isCreatingEntry,
            onBack = {
                isCreatingEntry = false
                detailEntryKey = null
            },
            onSave = { original, translated ->
                if (original.isBlank()) {
                    onToast("分类原文不能为空")
                    return@CategoryDictionaryDetailScreen
                }
                val saved = CategoryDictionaryStore.upsertEntry(original, translated)
                isCreatingEntry = false
                detailEntryKey = null
                val usedCount = saved?.usedBy?.size ?: 0
                onToast(
                    if (usedCount > 0) "已保存并同步到 $usedCount 个关联书源"
                    else "已保存分类词条"
                )
            },
            onDelete = activeDetailEntry?.let { target ->
                {
                    CategoryDictionaryStore.deleteEntry(target.key)
                    detailEntryKey = null
                    onToast("已删除「${target.original}」")
                }
            },
            onToast = onToast,
        )
        return
    }

    val untranslatedCount = remember(entries) { entries.count { it.translated.isBlank() } }

    val filteredEntries = remember(entries, query, activeFilterId) {
        val q = query.trim()
        entries.filter { entry ->
            val passFilter = when (activeFilterId) {
                FILTER_UNTRANSLATED -> entry.translated.isBlank()
                FILTER_USED -> entry.usedBy.isNotEmpty()
                FILTER_PRESET -> entry.isPreset
                else -> true
            }
            if (!passFilter) return@filter false
            if (q.isEmpty()) return@filter true
            entry.original.contains(q, ignoreCase = true) ||
                entry.translated.contains(q, ignoreCase = true) ||
                entry.usedBy.any { it.sourceName.contains(q, ignoreCase = true) }
        }
    }

    val sections = remember(filteredEntries) {
        buildList {
            val untranslated = filteredEntries.filter { it.translated.isBlank() }
            val used = filteredEntries.filter { it.usedBy.isNotEmpty() }
            val preset = filteredEntries.filter { it.isPreset }
            val customOnly = filteredEntries.filter { !it.isPreset && it.usedBy.isEmpty() && it.translated.isNotBlank() }
            if (untranslated.isNotEmpty()) {
                add(CategoryDictSectionUi(CategoryDictGroupKey.UNTRANSLATED.key, CategoryDictGroupKey.UNTRANSLATED.title, untranslated))
            }
            if (used.isNotEmpty()) {
                add(CategoryDictSectionUi(CategoryDictGroupKey.USED.key, CategoryDictGroupKey.USED.title, used))
            }
            if (preset.isNotEmpty()) {
                add(CategoryDictSectionUi(CategoryDictGroupKey.PRESET.key, CategoryDictGroupKey.PRESET.title, preset))
            }
            if (customOnly.isNotEmpty()) {
                add(CategoryDictSectionUi(CategoryDictGroupKey.CUSTOM.key, CategoryDictGroupKey.CUSTOM.title, customOnly))
            }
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colorResource(R.color.background))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        tabBar?.invoke()
        CategoryDictTopBar(
            query = query,
            activeFilterId = activeFilterId,
            viewMode = viewMode,
            onQueryChange = { query = it },
            onBack = onFinish,
            onFilterChange = { activeFilterId = it },
            onToggleViewMode = {
                viewMode = if (viewMode == CategoryDictViewMode.GROUP) {
                    CategoryDictViewMode.LIST
                } else {
                    CategoryDictViewMode.GROUP
                }
            },
            onAddEntry = { isCreatingEntry = true },
            onBatchTranslate = ::startBatchTranslate,
            onRestorePresets = {
                val count = CategoryDictionaryStore.restorePresets()
                onToast(if (count > 0) "已补全 $count 条预设分类" else "预设分类已完整")
            },
        )

        if (untranslatedCount > 0 || isBatchTranslating) {
            CategoryDictBatchBanner(
                untranslatedCount = untranslatedCount,
                isTranslating = isBatchTranslating,
                done = batchDone,
                total = batchTotal,
                onAction = ::startBatchTranslate,
            )
        }

        val panelShape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp)
        val panelStyle = NgGlassDefaults.bookDetailStyle(
            containerColor = colorResource(R.color.ng_surface_card),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 14.dp, top = 4.dp, end = 14.dp, bottom = 10.dp),
        ) {
            when {
                filteredEntries.isEmpty() -> NgGlassSurface(
                    modifier = Modifier.fillMaxSize(),
                    role = NgMaterialRole.CONTENT,
                    shape = panelShape,
                    style = panelStyle,
                    liquidCornerRadius = NgTheme.shapes.mediumDp.dp,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (query.isNotBlank()) "未找到匹配的分类词条" else stringResource(R.string.empty),
                            color = Color(NgTheme.colors.onSurfaceVariant),
                            fontSize = 14.sp,
                        )
                    }
                }

                viewMode == CategoryDictViewMode.GROUP -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    sections.forEach { section ->
                        val isExpanded = section.key in expandedSections
                        item(key = "section:${section.key}") {
                            CategoryDictSectionHeader(
                                title = section.title,
                                count = section.entries.size,
                                expanded = isExpanded,
                                onToggle = {
                                    expandedSections = if (isExpanded) {
                                        expandedSections - section.key
                                    } else {
                                        expandedSections + section.key
                                    }
                                },
                            )
                        }
                        if (isExpanded) {
                            itemsIndexed(
                                items = section.entries,
                                key = { _, entry -> "${section.key}:${entry.key}" },
                            ) { index, entry ->
                                CategoryDictManageRow(
                                    entry = entry,
                                    showDivider = index < section.entries.lastIndex,
                                    onClick = { detailEntryKey = entry.key },
                                    modifier = Modifier.background(colorResource(R.color.ng_surface_card)),
                                )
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
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(
                            items = filteredEntries,
                            key = { _, entry -> entry.key },
                        ) { index, entry ->
                            CategoryDictManageRow(
                                entry = entry,
                                showDivider = index < filteredEntries.lastIndex,
                                onClick = { detailEntryKey = entry.key },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryDictTopBar(
    query: String,
    activeFilterId: Int,
    viewMode: CategoryDictViewMode,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onFilterChange: (Int) -> Unit,
    onToggleViewMode: () -> Unit,
    onAddEntry: () -> Unit,
    onBatchTranslate: () -> Unit,
    onRestorePresets: () -> Unit,
) {
    val filterMenuState = remember { NgPopupToggleState() }
    val mainMenuState = remember { NgPopupToggleState() }
    val actionColor = colorResource(R.color.ng_search_icon)
    val activeActionColor = Color(NgTheme.colors.primary)

    val filterItems = remember(activeFilterId) {
        listOf(
            NgExpandableActionMenuItem(FILTER_ALL, R.string.all, R.drawable.ic_select_all, checked = activeFilterId == FILTER_ALL),
            NgExpandableActionMenuItem(FILTER_UNTRANSLATED, 0, R.drawable.ic_translate, title = "未翻译", checked = activeFilterId == FILTER_UNTRANSLATED),
            NgExpandableActionMenuItem(FILTER_USED, 0, R.drawable.ic_groups, title = "已关联", checked = activeFilterId == FILTER_USED),
            NgExpandableActionMenuItem(FILTER_PRESET, 0, R.drawable.ic_check_circle_outline, title = "预设", checked = activeFilterId == FILTER_PRESET),
        )
    }
    val mainMenuItems = remember {
        listOf(
            NgExpandableActionMenuItem(MENU_ADD_ENTRY, R.string.add, R.drawable.ic_add, title = "新增分类词条"),
            NgExpandableActionMenuItem(MENU_BATCH_TRANSLATE, 0, R.drawable.ic_translate, title = "一键翻译未翻译"),
            NgExpandableActionMenuItem(MENU_RESTORE_PRESETS, R.string.refresh, R.drawable.ic_refresh_black_24dp, title = "补全预设词条", dividerBefore = true),
        )
    }

    NgGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, top = 8.dp, end = 14.dp, bottom = 4.dp),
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
                .padding(start = 0.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NgFloatingToolbarBackButton(onClick = onBack, width = 32.dp)
            Spacer(Modifier.width(12.dp))
            NgSearchBar(
                query = query,
                onQueryChange = onQueryChange,
                hint = "搜索分类原文、译文或书源",
                modifier = Modifier.weight(1f),
                variant = NgSearchBarVariant.TOOLBAR,
                containerColor = Color.Transparent,
                hideHintOnFocus = true,
            )
            Spacer(Modifier.width(8.dp))
            CategoryDictTopBarPopupButton(
                iconRes = R.drawable.ic_screen,
                iconSize = 14.dp,
                contentDescription = stringResource(R.string.screen),
                tint = if (activeFilterId != FILTER_ALL) activeActionColor else actionColor,
                state = filterMenuState,
                items = filterItems,
                onItemClick = { onFilterChange(it.itemId) },
            )
            Spacer(Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleViewMode),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(
                        if (viewMode == CategoryDictViewMode.GROUP) R.drawable.ic_groups
                        else R.drawable.ic_chapter_list
                    ),
                    contentDescription = if (viewMode == CategoryDictViewMode.GROUP) "切换列表视图" else "切换分组视图",
                    tint = actionColor,
                    modifier = Modifier.size(if (viewMode == CategoryDictViewMode.GROUP) 17.dp else 20.dp),
                )
            }
            Spacer(Modifier.width(2.dp))
            CategoryDictTopBarPopupButton(
                iconRes = R.drawable.ic_grid_menu,
                contentDescription = stringResource(R.string.menu),
                tint = actionColor,
                state = mainMenuState,
                items = mainMenuItems,
                onItemClick = { item ->
                    when (item.itemId) {
                        MENU_ADD_ENTRY -> onAddEntry()
                        MENU_BATCH_TRANSLATE -> onBatchTranslate()
                        MENU_RESTORE_PRESETS -> onRestorePresets()
                    }
                },
            )
        }
    }
}

@Composable
private fun CategoryDictTopBarPopupButton(
    iconRes: Int,
    iconSize: Dp = 20.dp,
    contentDescription: String,
    tint: Color,
    state: NgPopupToggleState,
    items: List<NgExpandableActionMenuItem>,
    onItemClick: (NgExpandableActionMenuItem) -> Unit,
) {
    Box {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = state::onAnchorClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
        }
        NgExpandableActionMenu(
            expanded = state.expanded,
            onDismissRequest = state::onDismissRequest,
            items = items,
            variant = NgExpandableActionMenuVariant.SIDE_SLIDE,
            menuContainerColor = colorResource(R.color.ng_surface_card),
            properties = PopupProperties(focusable = true, clippingEnabled = false),
            onItemClick = { item ->
                state.close()
                onItemClick(item)
            },
        )
    }
}

@Composable
private fun CategoryDictBatchBanner(
    untranslatedCount: Int,
    isTranslating: Boolean,
    done: Int,
    total: Int,
    onAction: () -> Unit,
) {
    val primary = Color(NgTheme.colors.primary)
    NgGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, top = 4.dp, end = 14.dp, bottom = 2.dp),
        role = NgMaterialRole.CONTROL,
        shape = RoundedCornerShape(12.dp),
        style = NgGlassDefaults.bookDetailStyle(
            containerColor = colorResource(R.color.ng_surface_card),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clickable(onClick = onAction)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_translate),
                contentDescription = null,
                tint = primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = if (isTranslating) {
                    "正在使用翻译引擎翻译 ($done/$total)..."
                } else {
                    "有 $untranslatedCount 条未翻译分类，点击一键翻译并保存"
                },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                color = Color(NgTheme.colors.onSurface),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isTranslating) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "停止",
                    color = colorResource(R.color.ng_error),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            } else {
                Text(
                    text = "一键翻译",
                    color = primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun CategoryDictSectionHeader(
    title: String,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val cardStyle = NgGlassDefaults.bookDetailStyle(
        containerColor = colorResource(R.color.ng_surface_card),
    )
    NgVisualSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        role = NgMaterialRole.CONTROL,
        cornerRadius = 10.dp,
        shape = RoundedCornerShape(10.dp),
        style = cardStyle,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clickable(onClick = onToggle)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = Color(NgTheme.colors.onSurface),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$count",
                color = Color(NgTheme.colors.onSurfaceVariant),
                fontSize = 12.sp,
                modifier = Modifier.padding(end = 6.dp),
            )
            Icon(
                painter = painterResource(R.drawable.ic_expand_more),
                contentDescription = null,
                tint = Color(NgTheme.colors.onSurfaceVariant),
                modifier = Modifier
                    .size(18.dp)
                    .rotate(if (expanded) 180f else 0f),
            )
        }
    }
}

@Composable
private fun CategoryDictManageRow(
    entry: CategoryDictionaryEntry,
    showDivider: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryText = Color(NgTheme.colors.onSurface)
    val secondaryText = Color(NgTheme.colors.onSurfaceVariant)
    val successColor = colorResource(R.color.ng_success)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = entry.original,
                        color = primaryText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        text = "  →  ",
                        color = secondaryText,
                        fontSize = 13.sp,
                    )
                    if (entry.translated.isNotBlank()) {
                        Text(
                            text = entry.translated,
                            color = successColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        NgStatusTag(
                            spec = NgStatusTagSpec(
                                text = "未翻译",
                                variant = NgStatusTagVariant.WARNING,
                                style = NgStatusTagStyle.COMPACT,
                            )
                        )
                    }
                }
                val subText = buildString {
                    if (entry.usedBy.isNotEmpty()) {
                        val names = entry.usedBy.take(3).joinToString("、") { usage ->
                            if (usage.sourceType == "rss") "[订阅]${usage.sourceName}" else usage.sourceName
                        }
                        append("关联书源(${entry.usedBy.size})：$names")
                        if (entry.usedBy.size > 3) append(" 等")
                    } else if (entry.isPreset) {
                        append("预设对照词条")
                    } else {
                        append("自定义词条")
                    }
                }
                Text(
                    text = subText,
                    color = secondaryText,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (entry.isPreset) {
                Spacer(Modifier.width(6.dp))
                NgStatusTag(
                    spec = NgStatusTagSpec(
                        text = "预设",
                        variant = NgStatusTagVariant.NEUTRAL,
                        style = NgStatusTagStyle.COMPACT,
                    )
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right_20),
                contentDescription = null,
                tint = secondaryText.copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp),
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 14.dp),
                thickness = 0.5.dp,
                color = secondaryText.copy(alpha = 0.12f),
            )
        }
    }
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
            .background(colorResource(R.color.background))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Spacer(Modifier.height(8.dp))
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
            // 上方：编辑译文卡片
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

            // 下方：关联书源卡片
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
