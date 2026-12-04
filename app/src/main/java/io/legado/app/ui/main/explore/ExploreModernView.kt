package io.legado.app.ui.main.explore

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.data.entities.SearchBook
import io.legado.app.data.entities.rule.ExploreKind
import io.legado.app.help.config.AppConfig
import io.legado.app.help.source.BookSourceReachability
import io.legado.app.help.source.BookSourceReachabilityStore
import io.legado.app.ui.book.explore.ExplorePageJumpDialog
import io.legado.app.ui.book.explore.ExploreShowContentCard
import io.legado.app.ui.book.explore.ExploreShowLayoutMode
import io.legado.app.ui.book.explore.ExploreShowUiState
import io.legado.app.ui.book.explore.NgSourcePickerDialog
import io.legado.app.ui.design.components.compose.NgGlassDefaults
import io.legado.app.ui.design.components.compose.NgGlassSurface
import io.legado.app.ui.design.components.compose.NgMaterialRole
import io.legado.app.ui.design.components.compose.NgPullRefreshBox
import io.legado.app.ui.design.components.compose.NgSearchBar
import io.legado.app.ui.design.components.compose.NgSearchBarVariant
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.utils.firstDisplayGrapheme

internal data class ExploreModernUiState(
    val selectedSourceUrl: String? = null,
    val source: BookSource? = null,
    val sourceName: String = "",
    val kinds: List<ExploreKind> = emptyList(),
    val selectedKind: ExploreKind? = null,
    val books: List<SearchBook> = emptyList(),
    val bookPages: Map<String, Int> = emptyMap(),
    val firstLoadedPage: Int = 1,
    val lastLoadedPage: Int = 0,
    val selectionRevision: Long = 0L,
    val isTranslating: Boolean = false,
    val translatedNames: Map<String, String> = emptyMap(),
    val bookshelfKeys: Set<String> = emptySet(),
    val isKindsLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isContentLoading: Boolean = false,
    val isLoadingPrevious: Boolean = false,
    val hasMore: Boolean = true,
    val kindsError: String? = null,
    val contentError: String? = null,
    val layoutMode: ExploreShowLayoutMode = ExploreShowLayoutMode.LIST,
    val canSearch: Boolean = false,
    val searchInput: String = "",
    val activeSearchQuery: String = "",
    val isSearchMode: Boolean = false,
    val canNavigateBack: Boolean = false,
)

@Composable
internal fun ExploreModernView(
    sources: List<BookSourcePart>,
    state: ExploreModernUiState,
    bottomInset: Dp,
    categoriesExpanded: Boolean,
    onCategoriesExpandedChange: (Boolean) -> Unit,
    categoryAnchorX: Float?,
    sourcePickerVisible: Boolean,
    onDismissSourcePicker: () -> Unit,
    onSelectSource: (BookSourcePart) -> Unit,
    onSelectKind: (ExploreKind) -> Unit,
    onRefresh: () -> Unit,
    onTranslateBooks: () -> Unit = {},
    onNavigateBack: () -> Unit = {},
    onRefreshKinds: () -> Unit,
    onLoadNext: () -> Unit,
    onJumpToPage: (Int) -> Unit,
    onRetryContent: () -> Unit,
    onLayoutModeChange: (ExploreShowLayoutMode) -> Unit,
    onOpenBook: (SearchBook) -> Unit,
    onShowError: (String) -> Unit,
    onSourceAction: (BookSourcePart, Int) -> Unit,
    onCurrentPageChanged: (Int) -> Unit = {},
) {
    var pagePickerPage by rememberSaveable { mutableStateOf<Int?>(null) }
    val searchHeaderLabel = stringResource(R.string.search)
    val showUiState = remember(state, searchHeaderLabel) {
        ExploreShowUiState(
            source = state.source,
            sourceName = state.sourceName,
            kinds = state.kinds,
            selectedKind = state.selectedKind,
            books = state.books,
            translatedNames = state.translatedNames,
            isTranslating = state.isTranslating,
            bookPages = state.bookPages,
            bookshelfKeys = state.bookshelfKeys,
            isKindsLoading = state.isKindsLoading,
            isRefreshing = state.isRefreshing,
            isContentLoading = state.isContentLoading,
            isLoadingPrevious = state.isLoadingPrevious,
            kindsError = state.kindsError,
            contentError = state.contentError,
            firstLoadedPage = state.firstLoadedPage,
            lastLoadedPage = state.lastLoadedPage,
            hasMore = state.hasMore,
            selectionRevision = state.selectionRevision,
            isSearchMode = state.isSearchMode,
            headerLabelOverride = if (state.isSearchMode) searchHeaderLabel else null,
        )
    }

    LaunchedEffect(state.kindsError) {
        if (state.kindsError != null) {
            onCategoriesExpandedChange(true)
        }
    }

    NgPullRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
        enabled = !state.isKindsLoading,
        showIndicator = false,
    ) {
        ExploreShowContentCard(
            state = showUiState,
            layoutMode = state.layoutMode,
            categoriesExpanded = categoriesExpanded,
            onCategoriesExpandedChange = onCategoriesExpandedChange,
            categoryAnchorX = categoryAnchorX,
            onRefresh = onRefresh,
            isRefreshing = state.isRefreshing || state.isKindsLoading,
            onTranslateBooks = onTranslateBooks,
            canNavigateBack = state.canNavigateBack,
            onNavigateBack = onNavigateBack,
            onRefreshKinds = onRefreshKinds,
            onSelectKind = onSelectKind,
            onLayoutModeChange = onLayoutModeChange,
            onSelectPage = { pagePickerPage = it },
            onJumpToPage = onJumpToPage,
            onLoadNext = onLoadNext,
            onRetryContent = onRetryContent,
            onOpenBook = onOpenBook,
            onShowError = onShowError,
            onCurrentPageChanged = onCurrentPageChanged,
            modifier = Modifier.fillMaxSize(),
            cardBottomPadding = (bottomInset + 4.dp).coerceAtLeast(8.dp),
            bottomContentPadding = 16.dp,
            useNavigationBarsPadding = false,
        )
    }

    pagePickerPage?.let { currentPage ->
        ExplorePageJumpDialog(
            currentPage = currentPage,
            onDismiss = { pagePickerPage = null },
            onJump = { page ->
                pagePickerPage = null
                if (page != currentPage) onJumpToPage(page)
            },
        )
    }

    if (sourcePickerVisible) {
        ExploreSourcePickerDialog(
            sources = sources,
            selectedSourceUrl = state.selectedSourceUrl,
            onDismiss = onDismissSourcePicker,
            onSelectSource = { source ->
                onDismissSourcePicker()
                onSelectSource(source)
            },
            onSourceAction = onSourceAction,
        )
    }
}

@Composable
internal fun ExploreSourcePickerDialog(
    sources: List<BookSourcePart>,
    selectedSourceUrl: String?,
    onDismiss: () -> Unit,
    onSelectSource: (BookSourcePart) -> Unit,
    onSourceAction: (BookSourcePart, Int) -> Unit,
) {
    var layoutMode by remember {
        mutableStateOf(ExploreShowLayoutMode.from(AppConfig.exploreSourcePickerLayoutMode))
    }
    val reachabilityMap by BookSourceReachabilityStore.statusFlow.collectAsState()
    NgSourcePickerDialog(
        titlePrefix = "切换书源",
        searchHint = stringResource(R.string.screen_find),
        fallbackGlyph = "源",
        items = sources,
        selectedKey = selectedSourceUrl,
        layoutMode = layoutMode,
        onLayoutModeChange = { next ->
            layoutMode = next
            AppConfig.exploreSourcePickerLayoutMode = next.value
        },
        keyOf = { it.bookSourceUrl },
        nameOf = { it.bookSourceName },
        groupOf = { it.bookSourceGroup },
        reachabilityOf = { source ->
            when (BookSourceReachabilityStore.resolve(source, reachabilityMap)) {
                BookSourceReachability.REACHABLE -> true
                BookSourceReachability.UNREACHABLE -> false
                BookSourceReachability.UNKNOWN -> null
            }
        },
        onDismiss = onDismiss,
        onSelect = onSelectSource,
        itemMenu = { source, expanded, onMenuDismiss ->
            ExploreSourceMenu(
                source = source,
                expanded = expanded,
                onDismiss = onMenuDismiss,
                onAction = { actionId ->
                    onMenuDismiss()
                    onSourceAction(source, actionId)
                },
            )
        },
    )
}
