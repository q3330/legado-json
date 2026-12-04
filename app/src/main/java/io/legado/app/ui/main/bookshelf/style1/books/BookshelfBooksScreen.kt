package io.legado.app.ui.main.bookshelf.style1.books

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.ConfigurationCompat
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isUpError
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.BookshelfLayoutMode
import io.legado.app.help.config.BookshelfCardStyle
import io.legado.app.help.config.BookshelfCardAppearanceStore
import io.legado.app.ui.book.explore.ExploreContentToolbar
import io.legado.app.ui.book.explore.ExploreShowLayoutMode
import io.legado.app.ui.book.explore.NgCategoryPickerItem
import io.legado.app.ui.book.explore.NgCategoryPickerPanel
import io.legado.app.ui.book.explore.NgContentCardWithOverlayPanel
import io.legado.app.ui.design.components.compose.NgBookshelfCardSurface
import io.legado.app.ui.design.components.compose.NgBookCover
import io.legado.app.ui.design.components.compose.NgBookshelfUnreadBadge
import io.legado.app.ui.design.components.compose.NgBookshelfUpdateIndicator
import io.legado.app.ui.design.components.compose.NgGlassDefaults
import io.legado.app.ui.design.components.compose.NgGlassSurface
import io.legado.app.ui.design.components.compose.NgMaterialRole
import io.legado.app.ui.design.components.compose.NgPullRefreshBox
import io.legado.app.ui.design.components.compose.NgPullRefreshIndicatorVariant
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.ui.main.bookshelf.BookshelfDockGroup
import io.legado.app.ui.main.bookshelf.BookshelfGridBackground
import io.legado.app.ui.main.bookshelf.bookshelfAuthorText
import io.legado.app.ui.main.bookshelf.bookshelfReadingProgress
import io.legado.app.ui.main.bookshelf.bookshelfReadingProgressPercent
import io.legado.app.ui.main.bookshelf.style1.rememberBookshelfBookDisplayNames
import io.legado.app.utils.toTimeAgo
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

private const val BOOKSHELF_PAGE_SIZE = 30
private val BookshelfGridOuterEdge = 10.dp
private val BookshelfGridItemInternalInset = 8.dp
private val BookshelfListDetailsGap = 16.dp
private val BookshelfSummaryIconPadding = 2.dp

@Composable
internal fun BookshelfBooksScreen(
    groupId: Long = -1L,
    groupName: String,
    availableGroups: List<BookshelfDockGroup> = emptyList(),
    onSelectGroup: (Long) -> Unit = {},
    books: List<Book>,
    layoutMode: BookshelfLayoutMode,
    columns: Int,
    spacing: Int,
    showBookName: Int,
    coverRadius: Int,
    showUnread: Boolean,
    highlightUnread: Boolean,
    showLastUpdateTime: Boolean,
    showReadingProgress: Boolean,
    showGridBackground: Boolean,
    bottomInset: Dp,
    scrollToTopToken: Long,
    coverRevision: Int,
    lastUpdateTick: Long,
    isEInk: Boolean,
    updatingBookUrls: Set<String>,
    refreshEnabled: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onManualRefresh: () -> Unit = onRefresh,
    onLayoutModeChange: (ExploreShowLayoutMode) -> Unit,
    onOpenBook: (Book) -> Unit,
    onOpenBookInfo: (Book) -> Unit,
    onOpenBookActions: (Book) -> Unit,
    onSwipeRemoveBook: (Book) -> Unit = {},
) {
    val gridBackgroundEnabled = layoutMode == BookshelfLayoutMode.GRID && showGridBackground
    val showLayoutMode = remember(layoutMode, columns) {
        if (layoutMode == BookshelfLayoutMode.GRID) {
            ExploreShowLayoutMode.gridForColumns(columns)
        } else {
            ExploreShowLayoutMode.LIST
        }
    }
    val cardBottomPadding = (bottomInset + 4.dp).coerceAtLeast(8.dp)
    val resolveDisplayName = rememberBookshelfBookDisplayNames(books)
    var localScrollToTopToken by remember(groupName, layoutMode) { mutableLongStateOf(0L) }
    var canScrollToTop by remember(groupName, layoutMode) { mutableStateOf(false) }
    var groupMenuExpanded by remember(groupId, groupName) { mutableStateOf(false) }
    var groupPanelLayoutMode by remember {
        mutableStateOf(ExploreShowLayoutMode.from(AppConfig.exploreCategoryLayoutMode))
    }
    val effectiveScrollToTopToken = scrollToTopToken + localScrollToTopToken
    BackHandler(enabled = groupMenuExpanded) { groupMenuExpanded = false }

    NgContentCardWithOverlayPanel(
        panelExpanded = groupMenuExpanded && availableGroups.size > 1,
        onDismissPanel = { groupMenuExpanded = false },
        cardBottomPadding = cardBottomPadding,
        modifier = Modifier.fillMaxSize(),
        toolbar = {
            ExploreContentToolbar(
                selectedKindLabel = groupName.ifBlank { stringResource(R.string.bookshelf) },
                layoutMode = showLayoutMode,
                onToggleCategories = if (availableGroups.size > 1) {
                    { groupMenuExpanded = !groupMenuExpanded }
                } else {
                    null
                },
                canScrollToTop = canScrollToTop,
                onScrollToTop = { localScrollToTopToken++ },
                onRefresh = onManualRefresh,
                isRefreshing = isRefreshing,
                onLayoutModeChange = onLayoutModeChange,
                showPagination = true,
                trailingSummary = null,
            )
        },
        overlayContent = {
            val pickerItems = remember(availableGroups, groupId) {
                availableGroups.mapIndexed { index, group ->
                    NgCategoryPickerItem(
                        id = group.groupId.toString(),
                        label = group.name,
                        colorKey = "bookshelf#${group.groupId}#${group.name}#$index",
                        selected = group.groupId == groupId,
                    )
                }
            }
            NgCategoryPickerPanel(
                title = stringResource(R.string.group),
                items = pickerItems,
                layoutMode = groupPanelLayoutMode,
                onLayoutModeChange = { next ->
                    groupPanelLayoutMode = next
                    AppConfig.exploreCategoryLayoutMode = next.value
                },
                onSelectItem = { index ->
                    groupMenuExpanded = false
                    val targetGroupId = availableGroups.getOrNull(index)?.groupId ?: return@NgCategoryPickerPanel
                    if (targetGroupId != groupId) {
                        onSelectGroup(targetGroupId)
                    }
                },
            )
        },
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            BookshelfGridBackground(
                enabled = gridBackgroundEnabled,
                initialBottomInset = 12.dp,
            ) {
                NgPullRefreshBox(
                    isRefreshing = isRefreshing && refreshEnabled,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                    enabled = refreshEnabled,
                    showIndicator = refreshEnabled,
                    indicatorVariant = NgPullRefreshIndicatorVariant.SINGLE_SPINNER,
                ) {
                    if (books.isEmpty()) {
                        Text(
                            text = stringResource(R.string.bookshelf_empty),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(16.dp),
                            color = Color(NgTheme.colors.onSurface),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                        )
                    } else {
                        when (layoutMode) {
                            BookshelfLayoutMode.LIST,
                            BookshelfLayoutMode.COMPACT -> BookshelfBookList(
                                books = books,
                                displayNameOf = resolveDisplayName,
                                compact = layoutMode == BookshelfLayoutMode.COMPACT,
                                highlightUnread = showUnread && highlightUnread,
                                spacing = spacing,
                                bottomInset = 12.dp,
                                showLastUpdateTime = showLastUpdateTime,
                                showReadingProgress = showReadingProgress,
                                scrollToTopToken = effectiveScrollToTopToken,
                                onCanScrollToTopChange = { canScrollToTop = it },
                                coverRevision = coverRevision,
                                lastUpdateTick = lastUpdateTick,
                                isEInk = isEInk,
                                updatingBookUrls = updatingBookUrls,
                                onOpenBook = onOpenBook,
                                onOpenBookInfo = onOpenBookInfo,
                                onOpenBookActions = onOpenBookActions,
                                onSwipeRemoveBook = onSwipeRemoveBook,
                            )

                            BookshelfLayoutMode.GRID -> BookshelfBookGrid(
                                books = books,
                                displayNameOf = resolveDisplayName,
                                columns = columns,
                                spacing = spacing,
                                showBookName = showBookName,
                                coverRadius = coverRadius,
                                showUnread = showUnread,
                                bottomInset = if (gridBackgroundEnabled) 0.dp else 12.dp,
                                scrollToTopToken = effectiveScrollToTopToken,
                                onCanScrollToTopChange = { canScrollToTop = it },
                                coverRevision = coverRevision,
                                isEInk = isEInk,
                                updatingBookUrls = updatingBookUrls,
                                onOpenBook = onOpenBook,
                                onOpenBookInfo = onOpenBookInfo,
                            )

                            BookshelfLayoutMode.GROUP_GRID -> Unit
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookshelfBookList(
    books: List<Book>,
    displayNameOf: (Book) -> String,
    compact: Boolean,
    highlightUnread: Boolean,
    spacing: Int,
    bottomInset: Dp,
    showLastUpdateTime: Boolean,
    showReadingProgress: Boolean,
    scrollToTopToken: Long,
    onCanScrollToTopChange: (Boolean) -> Unit,
    coverRevision: Int,
    lastUpdateTick: Long,
    isEInk: Boolean,
    updatingBookUrls: Set<String>,
    onOpenBook: (Book) -> Unit,
    onOpenBookInfo: (Book) -> Unit,
    onOpenBookActions: (Book) -> Unit,
    onSwipeRemoveBook: (Book) -> Unit,
) {
    val state = rememberLazyListState()
    val isDark = NgTheme.snapshot.isDark
    val appearance = remember(isDark) { BookshelfCardAppearanceStore.read().forNight(isDark) }
    val density = LocalDensity.current
    val itemSpacing = with(density) { spacing.toDp() }
    val firstItemExtra = with(density) { 4.toDp() }
    val lastItemExtra = with(density) { 12.toDp() }
    val progressLabels = if (showReadingProgress) {
        val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
        val formatter = remember(locale) { NumberFormat.getPercentInstance(locale) }
        val style = LocalTextStyle.current.copy(
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            fontFeatureSettings = "tnum",
            letterSpacing = 0.sp,
            lineHeight = 12.sp,
        )
        val textMeasurer = rememberTextMeasurer()
        val labelHeight = with(density) {
            textMeasurer.measure(formatter.format(1.0), style = style, maxLines = 1).size.height.toDp()
        }
        BookshelfProgressLabels(formatter, style, labelHeight)
    } else {
        null
    }
    val canScrollToTop by remember(state) {
        derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0 }
    }
    LaunchedEffect(canScrollToTop) {
        onCanScrollToTopChange(canScrollToTop)
    }
    LaunchedEffect(scrollToTopToken) {
        if (scrollToTopToken > 0L) {
            if (isEInk || state.firstVisibleItemIndex > 20) state.scrollToItem(0) else state.animateScrollToItem(0)
        }
    }
    LazyColumn(
        state = state,
        contentPadding = PaddingValues(
            bottom = bottomInset,
        ),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(books, key = { _, book -> book.bookUrl }) { index, book ->
            var rowWidthPx by remember { mutableIntStateOf(0) }
            var swipeOffsetPx by remember(book.bookUrl) { mutableFloatStateOf(0f) }
            val swipeThreshold = rowWidthPx / 3f
            val reachedRemoveThreshold = rowWidthPx > 0 && swipeOffsetPx >= swipeThreshold
            val dragState = rememberDraggableState { delta ->
                val maxSwipe = if (rowWidthPx > 0) rowWidthPx * 0.55f else 320f
                swipeOffsetPx = (swipeOffsetPx + delta).coerceIn(0f, maxSwipe)
            }
            Box(
                modifier = Modifier
                    .animateItem()
                    .fillMaxWidth()
                    .padding(
                        top = itemSpacing + 2.dp + if (index == 0) firstItemExtra else 0.dp,
                        bottom = itemSpacing + 2.dp +
                                if (index == books.lastIndex) lastItemExtra else 0.dp,
                    )
                    .onSizeChanged { rowWidthPx = it.width }
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Horizontal,
                        onDragStopped = {
                            if (rowWidthPx > 0 && swipeOffsetPx >= swipeThreshold) {
                                swipeOffsetPx = 0f
                                onSwipeRemoveBook(book)
                            } else {
                                swipeOffsetPx = 0f
                            }
                        },
                    ),
            ) {
                if (swipeOffsetPx > 1f) {
                    Row(
                        modifier = Modifier
                            .matchParentSize()
                            .padding(horizontal = 10.dp)
                            .clip(RoundedCornerShape(NgTheme.shapes.mediumDp.dp))
                            .background(
                                colorResource(R.color.ng_error).copy(
                                    alpha = if (reachedRemoveThreshold) 1f else 0.78f,
                                ),
                            )
                            .padding(start = 18.dp),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_book_info_delete),
                            contentDescription = "移出书架",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (reachedRemoveThreshold) "松开移入浏览历史" else "右滑移出书架",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .offset { IntOffset(swipeOffsetPx.roundToInt(), 0) }
                        .fillMaxWidth(),
                ) {
                    BookshelfListBookItem(
                        book = book,
                        displayName = displayNameOf(book),
                        appearance = appearance,
                        compact = compact,
                        highlightUnread = highlightUnread,
                        updating = !book.isLocal && book.bookUrl in updatingBookUrls,
                        showLastUpdateTime = showLastUpdateTime && !compact,
                        progressLabels = progressLabels,
                        coverRevision = coverRevision,
                        lastUpdateTick = lastUpdateTick,
                        onClick = { onOpenBook(book) },
                        onLongClick = { onOpenBookInfo(book) },
                        onMoreClick = { onOpenBookActions(book) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookshelfListBookItem(
    book: Book,
    displayName: String,
    appearance: BookshelfCardStyle,
    compact: Boolean,
    highlightUnread: Boolean,
    updating: Boolean,
    showLastUpdateTime: Boolean,
    progressLabels: BookshelfProgressLabels?,
    coverRevision: Int,
    lastUpdateTick: Long,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val context = LocalContext.current
    val cardHeight = if (compact) 76.dp else 100.dp
    val contentInset = 7.dp
    val progressBottomInset = 1.dp
    val progressLabelHeight = progressLabels?.height ?: 0.dp
    // Keep the original details placement when the footer fits its normal line height.
    val extraDetailsInset = (progressLabelHeight - 12.dp).coerceAtLeast(0.dp)
    val coverWidth = if (compact) 46.dp else 62.dp
    val coverHeight = if (compact) 60.dp else 84.dp
    val progressColor = Color(NgTheme.colors.primary)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val radius = dimensionResource(R.dimen.ng_radius_s)
    val shape = RoundedCornerShape(radius)
    val titleColor = colorResource(R.color.primaryText)
    val summaryColor = colorResource(R.color.tv_text_summary)
    val authorSummary = book.bookshelfAuthorText(context)
    val authorText = buildAnnotatedString {
        append(authorSummary)
        val unread = book.getUnreadChapterNum()
        if (highlightUnread && unread > 0) {
            val unreadText = context.getString(R.string.bookshelf_unread_chapters, unread)
            val start = authorSummary.lastIndexOf(unreadText)
            if (start >= 0) {
                addStyle(SpanStyle(color = progressColor), start, start + unreadText.length)
            }
        }
    }
    val lastUpdateText = if (showLastUpdateTime && !book.isLocal) {
        remember(book.latestChapterTime, lastUpdateTick) {
            book.latestChapterTime.toTimeAgo()
        }
    } else {
        null
    }

    NgBookshelfCardSurface(
        appearance = appearance,
        pressed = isPressed,
        cornerRadius = radius,
        contentPadding = PaddingValues(start = 10.dp, end = 14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(cardHeight)
            .clip(shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(vertical = contentInset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BookshelfCover(
                book = book,
                coverRevision = coverRevision,
                contentDescription = stringResource(R.string.img_cover),
                modifier = Modifier
                    .width(coverWidth)
                    .height(coverHeight),
            )
            if (compact) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(start = BookshelfListDetailsGap, bottom = extraDetailsInset),
                ) {
                    Text(
                        text = displayName,
                        color = titleColor,
                        fontSize = 16.sp,
                        lineHeight = 19.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(end = 60.dp),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(end = 34.dp),
                    ) {
                        BookshelfSummaryIcon(
                            icon = R.drawable.ic_author,
                            contentDescription = stringResource(R.string.author),
                        )
                        Text(
                            text = authorText,
                            color = summaryColor,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "•",
                            color = summaryColor,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        Text(
                            text = book.durChapterTitle.orEmpty(),
                            color = summaryColor,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    BookshelfSummaryLine(
                        icon = R.drawable.ic_book_last,
                        contentDescription = stringResource(R.string.lasted_show),
                        text = book.latestChapterTitle.orEmpty(),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(end = 34.dp, bottom = 4.dp),
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(start = BookshelfListDetailsGap, bottom = extraDetailsInset),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = displayName,
                        color = titleColor,
                        fontSize = 16.sp,
                        lineHeight = 19.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(
                            end = 60.dp,
                            bottom = 4.dp,
                        ),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 34.dp),
                    ) {
                        BookshelfSummaryIcon(
                            icon = R.drawable.ic_author,
                            contentDescription = stringResource(R.string.author),
                        )
                        Text(
                            text = authorText,
                            color = summaryColor,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (lastUpdateText != null) {
                            Text(
                                text = lastUpdateText,
                                color = summaryColor,
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                maxLines = 1,
                                modifier = Modifier.padding(start = 6.dp, end = 6.dp),
                            )
                        }
                    }
                    BookshelfSummaryLine(
                        icon = R.drawable.ic_history,
                        contentDescription = stringResource(R.string.read_dur_progress),
                        text = book.durChapterTitle.orEmpty(),
                        modifier = Modifier.padding(end = 34.dp),
                    )
                    BookshelfSummaryLine(
                        icon = R.drawable.ic_book_last,
                        contentDescription = stringResource(R.string.lasted_show),
                        text = book.latestChapterTitle.orEmpty(),
                        modifier = Modifier.padding(end = 34.dp, bottom = 4.dp),
                    )
                }
            }
        }

        if (progressLabels != null) {
            val iconSize = dimensionResource(R.dimen.desc_icon_size)
            val iconViewportWidth = iconSize - BookshelfSummaryIconPadding * 2
            // The circular outline starts at x=3 in the 24-unit icon viewport.
            val iconLeftInset = BookshelfSummaryIconPadding + iconViewportWidth * (3f / 24f)
            BookshelfListProgress(
                progress = bookshelfReadingProgress(
                    book.durChapterIndex, book.durChapterPos, book.totalChapterNum,
                ),
                labels = progressLabels,
                labelColor = summaryColor,
                progressColor = progressColor,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(
                        start = coverWidth + BookshelfListDetailsGap + iconLeftInset,
                        bottom = progressBottomInset,
                    ),
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = contentInset)
                .height(32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(26.dp)) {
                if (updating) {
                    BookshelfLoading(modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.width(2.dp))
            Icon(
                painter = painterResource(R.drawable.ic_more_horiz),
                contentDescription = stringResource(R.string.more),
                tint = summaryColor,
                modifier = Modifier
                    .size(32.dp)
                    .combinedClickable(onClick = onMoreClick, onLongClick = {})
                    .padding(6.dp),
            )
        }
        if (book.isUpError) {
            Icon(
                painter = painterResource(R.drawable.ic_book_update_error),
                contentDescription = stringResource(R.string.update_book_fail),
                tint = Color.Unspecified,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = 5.dp,
                        bottom = maxOf(contentInset + 5.dp, progressLabelHeight + progressBottomInset),
                    )
                    .size(16.dp),
            )
        }
    }
}

private data class BookshelfProgressLabels(
    val formatter: NumberFormat,
    val style: TextStyle,
    val height: Dp,
)

@Composable
private fun BookshelfListProgress(
    progress: Float,
    labels: BookshelfProgressLabels,
    labelColor: Color,
    progressColor: Color,
    modifier: Modifier = Modifier,
) {
    val percent = bookshelfReadingProgressPercent(progress)
    val label = labels.formatter.format(percent / 100.0)
    val description = stringResource(R.string.bookshelf_reading_progress_value, label)
    val trackColor = progressColor.copy(alpha = if (NgTheme.snapshot.isEInk) 0.3f else 0.14f)
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(2.dp)
                .clip(CircleShape)
                .background(trackColor),
        ) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .fillMaxHeight()
                    .background(progressColor, CircleShape),
            )
        }
        Text(
            text = label,
            color = labelColor,
            style = labels.style,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun BookshelfSummaryLine(
    icon: Int,
    contentDescription: String,
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        BookshelfSummaryIcon(icon, contentDescription)
        Text(
            text = text,
            color = colorResource(R.color.tv_text_summary),
            fontSize = 13.sp,
            lineHeight = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BookshelfSummaryIcon(
    icon: Int,
    contentDescription: String,
) {
    Icon(
        painter = painterResource(icon),
        contentDescription = contentDescription,
        tint = colorResource(R.color.tv_text_summary),
        modifier = Modifier
            .size(dimensionResource(R.dimen.desc_icon_size))
            .padding(horizontal = BookshelfSummaryIconPadding),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookshelfBookGrid(
    books: List<Book>,
    displayNameOf: (Book) -> String,
    columns: Int,
    spacing: Int,
    showBookName: Int,
    coverRadius: Int,
    showUnread: Boolean,
    bottomInset: Dp,
    scrollToTopToken: Long,
    onCanScrollToTopChange: (Boolean) -> Unit,
    coverRevision: Int,
    isEInk: Boolean,
    updatingBookUrls: Set<String>,
    onOpenBook: (Book) -> Unit,
    onOpenBookInfo: (Book) -> Unit,
) {
    val state = rememberLazyGridState()
    val density = LocalDensity.current
    val itemSpacing = with(density) { spacing.toDp() }
    val edgeExtra = with(density) { 24.toDp() }
    val horizontalContentPadding = (
        BookshelfGridOuterEdge - itemSpacing - BookshelfGridItemInternalInset
    ).coerceAtLeast(0.dp)
    val spanCount = columns.coerceIn(2, 6)
    val lastRowIndex = books.lastIndex / spanCount
    val canScrollToTop by remember(state) {
        derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0 }
    }
    LaunchedEffect(canScrollToTop) {
        onCanScrollToTopChange(canScrollToTop)
    }
    LaunchedEffect(scrollToTopToken) {
        if (scrollToTopToken > 0L) {
            if (isEInk || state.firstVisibleItemIndex > 20) state.scrollToItem(0) else state.animateScrollToItem(0)
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(spanCount),
        state = state,
        contentPadding = PaddingValues(
            start = horizontalContentPadding,
            end = horizontalContentPadding,
            bottom = bottomInset,
        ),
        modifier = Modifier.fillMaxSize(),
    ) {
        gridItemsIndexed(books, key = { _, book -> book.bookUrl }) { index, book ->
            val rowIndex = index / spanCount
            BookshelfGridBookItem(
                book = book,
                displayName = displayNameOf(book),
                modifier = Modifier.animateItem(),
                itemPadding = PaddingValues(
                    start = itemSpacing,
                    top = itemSpacing + if (rowIndex == 0) edgeExtra else 0.dp,
                    end = itemSpacing,
                    bottom = itemSpacing + if (rowIndex == lastRowIndex) edgeExtra else 0.dp,
                ),
                showBookName = showBookName,
                coverRadius = coverRadius,
                showUnread = showUnread,
                updating = !book.isLocal && book.bookUrl in updatingBookUrls,
                coverRevision = coverRevision,
                onClick = { onOpenBook(book) },
                onLongClick = { onOpenBookInfo(book) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookshelfGridBookItem(
    book: Book,
    displayName: String,
    modifier: Modifier = Modifier,
    itemPadding: PaddingValues,
    showBookName: Int,
    coverRadius: Int,
    showUnread: Boolean,
    updating: Boolean,
    coverRevision: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(itemPadding)
            .background(
                if (isFocused) colorResource(R.color.btn_bg_press) else Color.Transparent
            )
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp)
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(coverRadius.coerceAtLeast(0).dp)),
            ) {
                BookshelfCover(
                    book = book,
                    coverRadius = coverRadius,
                    coverRevision = coverRevision,
                    modifier = Modifier.fillMaxSize(),
                )
                if (showBookName == 2) {
                    val verticalBookName = remember(displayName) {
                        displayName.codePoints().toArray()
                            .joinToString("\n") { String(Character.toChars(it)) }
                    }
                    Text(
                        text = verticalBookName,
                        color = Color.White,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxHeight()
                            .padding(start = 4.dp, top = 8.dp, end = 4.dp, bottom = 4.dp),
                    )
                }
                if (book.isUpError) {
                    Icon(
                        painter = painterResource(R.drawable.ic_book_update_error),
                        contentDescription = stringResource(R.string.update_book_fail),
                        tint = Color.Unspecified,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 6.dp, bottom = 6.dp)
                            .size(16.dp),
                    )
                }
            }
            when {
                updating -> BookshelfLoading(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(22.dp),
                )

                showUnread -> BookshelfUnreadBadge(
                    count = book.getUnreadChapterNum(),
                    highlight = book.lastCheckCount > 0,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .wrapContentSize(),
                )
            }
        }
        if (showBookName == 0) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = displayName,
                color = colorResource(R.color.primaryText),
                fontSize = 12.sp,
                lineHeight = 15.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 30.dp),
            )
        }
    }
}

@Composable
private fun BookshelfCover(
    book: Book,
    modifier: Modifier = Modifier,
    coverRadius: Int? = null,
    contentDescription: String? = null,
    coverRevision: Int,
) {
    NgBookCover(
        book = book,
        modifier = modifier,
        coverRadius = coverRadius,
        contentDescription = contentDescription,
        revision = coverRevision,
    )
}

@Composable
private fun BookshelfLoading(modifier: Modifier = Modifier) {
    NgBookshelfUpdateIndicator(modifier = modifier)
}

@Composable
private fun BookshelfUnreadBadge(
    count: Int,
    highlight: Boolean,
    modifier: Modifier = Modifier,
) {
    NgBookshelfUnreadBadge(
        count = count,
        highlight = highlight,
        modifier = modifier,
    )
}
