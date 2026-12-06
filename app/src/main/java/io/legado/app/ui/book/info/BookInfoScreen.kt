@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package io.legado.app.ui.book.info

import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.SearchBook
import io.legado.app.ui.login.BookWebPageDialog
import io.legado.app.ui.video.VideoEpisodeGroup
import io.legado.app.ui.video.VideoEpisodeItem
import io.legado.app.ui.video.videoEpisodeGroups
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isEpub
import io.legado.app.help.book.isImage
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.menuCapabilities
import io.legado.app.ui.book.search.SearchResultCard
import io.legado.app.ui.design.components.NgButtonVariant
import io.legado.app.ui.design.components.NgDialogVariant
import io.legado.app.ui.design.components.compose.NgActionBarButton
import io.legado.app.ui.design.components.compose.NgActionBarButtonSurfaceVariant
import io.legado.app.ui.design.components.compose.NgBookCover
import io.legado.app.ui.design.components.compose.NgButton
import io.legado.app.ui.design.components.compose.NgDialog
import io.legado.app.ui.design.components.compose.NgDialogTextActionButton
import io.legado.app.ui.design.components.compose.NgExpandableActionMenu
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuItem
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuVariant
import io.legado.app.ui.design.components.compose.NgExpandableActionMenuWidthVariant
import io.legado.app.ui.design.components.compose.NgFormDensity
import io.legado.app.ui.design.components.compose.NgFormSwitchRow
import io.legado.app.ui.design.components.compose.NgGlassDefaults
import io.legado.app.ui.design.components.compose.NgGlassSurface
import io.legado.app.ui.design.components.compose.NgMaterialRole
import io.legado.app.ui.design.components.compose.NgPullRefreshBox
import io.legado.app.ui.design.components.compose.NgToolbarTranslateButton
import io.legado.app.ui.design.components.compose.NgVisualIconButton
import io.legado.app.ui.design.components.compose.NgWindowLiquidGlassBackdropHost
import io.legado.app.ui.design.theme.NgTheme
import androidx.compose.ui.window.PopupProperties

internal enum class BookInfoIntroRenderMode {
    TEXT,
    WEB,
}

internal data class BookInfoUiState(
    val book: Book? = null,
    val displayBookName: String? = null,
    val originalNameText: String? = null,
    val isTranslating: Boolean = false,
    val coverRevision: Int = 0,
    val originText: String = "",
    val latestText: String = "",
    val groupText: String = "",
    val tocText: String = "",
    val tags: List<String> = emptyList(),
    val inBookshelf: Boolean = false,
    val hasCustomButton: Boolean = false,
    val sourceAvailable: Boolean = false,
    val loginAvailable: Boolean = false,
    val showToc: Boolean = true,
    val showCache: Boolean = true,
    val hasClearableCache: Boolean = false,
    val showListen: Boolean = false,
    val primaryActionIsPlay: Boolean = false,
    val cache: BookInfoCacheUiState = BookInfoCacheUiState(),
    val introRevision: Int = 0,
    val introRenderMode: BookInfoIntroRenderMode = BookInfoIntroRenderMode.TEXT,
    val webIntroHeightPx: Int = 0,
    val charactersVisible: Boolean = false,
    val characters: List<BookInfoCharacterUiItem> = emptyList(),
    val characterCount: Int = 0,
    val otherWorksVisible: Boolean = false,
    val autoLoadOtherWorks: Boolean = false,
    val otherWorksLoading: Boolean = false,
    val otherWorksState: BookInfoOtherWorksState = BookInfoOtherWorksState.Idle,
    val otherWorks: List<BookInfoOtherWorkUiItem> = emptyList(),
    val scrollResetToken: Int = 0,
    val deleteDialogVisible: Boolean = false,
    val deleteOriginal: Boolean = false,
    val deleteAlertEnabled: Boolean = true,
    val largeCoverLayout: Boolean = true,
    val fileDialog: BookInfoFileDialogState? = null,
    val inlineCatalogVisible: Boolean = false,
    val inlineCatalogIsVideo: Boolean = false,
    val inlineCatalogListStyle: Boolean = false,
    val inlineCatalogLoading: Boolean = false,
    val inlineCatalogError: Boolean = false,
    val inlineChapters: List<BookChapter> = emptyList(),
    val inlineChapterDisplayTitles: Map<String, String> = emptyMap(),
    val inlineChapterMeta: Map<String, String> = emptyMap(),
    val inlineCachedUrls: Set<String> = emptySet(),
    val inlineQueuedUrls: Set<String> = emptySet(),
    val inlineDownloadingUrls: Set<String> = emptySet(),
    val webBrowserDialogUrl: String? = null,
    val webBrowserDialogSource: BookSource? = null,
) {
    val bookWebUrl: String?
        get() = book?.takeIf { !it.isLocal }
            ?.bookUrl
            ?.trim()
            ?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
}

internal sealed interface BookInfoFileDialogState {
    val items: List<String>

    data class WebFiles(override val items: List<String>) : BookInfoFileDialogState
    data class ArchiveFiles(override val items: List<String>) : BookInfoFileDialogState
    data class UnsupportedFile(val fileName: String) : BookInfoFileDialogState {
        override val items: List<String> = emptyList()
    }
}

internal data class BookInfoCacheUiState(
    val cached: Int = 0,
    val total: Int = 0,
    val enabled: Boolean = false,
    val customLabel: String? = null,
    val customFraction: Float? = null,
    val running: Boolean = false,
)

internal data class BookInfoCharacterUiItem(
    val id: Long,
    val name: String,
    val intro: String,
    val avatarColorRes: Int,
)

internal data class BookInfoOtherWorkUiItem(
    val book: SearchBook,
    val inBookshelf: Boolean,
    val originCount: Int,
    val canExpand: Boolean,
    val displayTitle: String? = null,
)

internal sealed interface BookInfoOtherWorksState {
    data object Idle : BookInfoOtherWorksState
    data object Loading : BookInfoOtherWorksState
    data object Empty : BookInfoOtherWorksState
    data object Success : BookInfoOtherWorksState
    data class Error(val message: String) : BookInfoOtherWorksState
}

internal enum class BookInfoMenuAction(val itemId: Int) {
    Edit(0x7301),
    Refresh(0x7302),
    Share(0x7303),
    Upload(0x7304),
    Login(0x7305),
    Top(0x7306),
    SetSourceVariable(0x7307),
    SetBookVariable(0x7308),
    CopyBookUrl(0x7309),
    CopyTocUrl(0x730A),
    CanUpdate(0x730B),
    SplitLongChapter(0x730C),
    DeleteAlert(0x730D),
    ClearCache(0x730E),
    Log(0x730F),
    NetworkLog(0x7310),
    AutoLoadOtherWorks(0x7311),
    Settings(0x7312),
    LargeCoverLayout(0x7313),
    ;

    companion object {
        fun fromItemId(itemId: Int): BookInfoMenuAction? = entries.firstOrNull {
            it.itemId == itemId
        }
    }
}

internal sealed interface BookInfoUiEvent {
    data object Back : BookInfoUiEvent
    data object Refresh : BookInfoUiEvent
    data object CustomButton : BookInfoUiEvent
    data object TranslateClick : BookInfoUiEvent
    data object OpenBookWebDialog : BookInfoUiEvent
    data class OpenBookUrlExternal(val url: String? = null) : BookInfoUiEvent
    data object DismissBookWebDialog : BookInfoUiEvent
    data class Menu(val action: BookInfoMenuAction) : BookInfoUiEvent
    data object CoverClick : BookInfoUiEvent
    data object CoverLongClick : BookInfoUiEvent
    data object NameClick : BookInfoUiEvent
    data object NameLongClick : BookInfoUiEvent
    data object AuthorClick : BookInfoUiEvent
    data object AuthorLongClick : BookInfoUiEvent
    data class TagClick(val tag: String) : BookInfoUiEvent
    data class TagLongClick(val tag: String) : BookInfoUiEvent
    data object OriginClick : BookInfoUiEvent
    data object OriginalNameClick : BookInfoUiEvent
    data object ChangeSource : BookInfoUiEvent
    data object ChangeGroup : BookInfoUiEvent
    data object OpenToc : BookInfoUiEvent
    data object RefreshToc : BookInfoUiEvent
    data object ToggleInlineCatalogStyle : BookInfoUiEvent
    data class OpenChapter(
        val chapter: BookChapter,
        val volumeIndex: Int,
        val episodeIndex: Int,
    ) : BookInfoUiEvent
    data object CacheBook : BookInfoUiEvent
    data class EnqueueSelectedChapters(val chapters: List<BookChapter>) : BookInfoUiEvent
    data object StopCacheDownload : BookInfoUiEvent
    data class RequestProbeChapters(val chapters: List<BookChapter>) : BookInfoUiEvent
    data object CharacterAi : BookInfoUiEvent
    data object OpenCharacters : BookInfoUiEvent
    data object RefreshOtherWorks : BookInfoUiEvent
    data class OpenOtherWork(val book: SearchBook) : BookInfoUiEvent
    data class ExpandOtherWork(val book: SearchBook) : BookInfoUiEvent
    data object Shelf : BookInfoUiEvent
    data object Listen : BookInfoUiEvent
    data object Read : BookInfoUiEvent
    data object DeleteDialogDismiss : BookInfoUiEvent
    data class DeleteOriginalChange(val checked: Boolean) : BookInfoUiEvent
    data object DeleteConfirm : BookInfoUiEvent
    data object FileDialogDismiss : BookInfoUiEvent
    data class FileDialogItemClick(val index: Int) : BookInfoUiEvent
    data object UnsupportedFileOpen : BookInfoUiEvent
}

@OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
internal fun BookInfoScreen(
    state: BookInfoUiState,
    introView: View,
    onEvent: (BookInfoUiEvent) -> Unit,
) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    NgWindowLiquidGlassBackdropHost(
        modifier = Modifier.fillMaxSize(),
    ) {
        if (isLandscape) {
            BookInfoLandscape(state = state, introView = introView, onEvent = onEvent)
        } else {
            BookInfoPortrait(state = state, introView = introView, onEvent = onEvent)
        }
    }
    if (state.deleteDialogVisible) {
        BookInfoDeleteDialog(state = state, onEvent = onEvent)
    }
    state.fileDialog?.let {
        BookInfoFileDialog(state = it, onEvent = onEvent)
    }
    state.webBrowserDialogUrl?.let { url ->
        BookWebPageDialog(
            title = state.displayBookName?.takeIf { it.isNotBlank() } ?: state.book?.name.orEmpty(),
            url = url,
            source = state.webBrowserDialogSource,
            onOpenExternal = { targetUrl ->
                onEvent(BookInfoUiEvent.OpenBookUrlExternal(targetUrl))
            },
            onDismiss = { onEvent(BookInfoUiEvent.DismissBookWebDialog) },
        )
    }
}

@Composable
private fun BookInfoPortrait(
    state: BookInfoUiState,
    introView: View,
    onEvent: (BookInfoUiEvent) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(state.scrollResetToken) {
        listState.scrollToItem(0)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        BookInfoTopBar(state = state, onEvent = onEvent)
        NgPullRefreshBox(
            isRefreshing = false,
            onRefresh = { onEvent(BookInfoUiEvent.Refresh) },
            modifier = Modifier.weight(1f),
            enabled = state.book != null,
            showIndicator = false,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp,
                    top = 4.dp,
                    end = 16.dp,
                    bottom = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                state.book?.let { book ->
                    item(key = "hero") {
                        BookInfoHeroCard(state = state, book = book, onEvent = onEvent)
                    }
                    item(key = "meta") {
                        BookInfoMetaCard(state = state, onEvent = onEvent)
                    }
                    item(key = "intro") {
                        BookInfoIntro(state = state, introView = introView, withSurface = true)
                    }
                    if (state.inlineCatalogVisible) {
                        item(key = "inlineCatalog") {
                            BookInfoInlineCatalogCard(state = state, book = book, onEvent = onEvent)
                        }
                    }
                    if (state.charactersVisible) {
                        item(key = "characters") {
                            BookInfoCharactersCard(state = state, onEvent = onEvent)
                        }
                    }
                    if (state.otherWorksVisible) {
                        item(key = "otherWorks") {
                            BookInfoOtherWorks(state = state, onEvent = onEvent)
                        }
                    }
                }
            }
        }
        BookInfoBottomActions(state = state, onEvent = onEvent)
    }
}

@Composable
private fun BookInfoLandscape(
    state: BookInfoUiState,
    introView: View,
    onEvent: (BookInfoUiEvent) -> Unit,
) {
    val leftState = rememberLazyListState()
    val rightState = rememberLazyListState()
    LaunchedEffect(state.scrollResetToken) {
        leftState.scrollToItem(0)
        rightState.scrollToItem(0)
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val contentWidth = maxWidth.coerceAtMost(1280.dp)
        val horizontalPadding = if (contentWidth >= 840.dp) 24.dp else 16.dp
        val paneSpacing = if (contentWidth >= 840.dp) 20.dp else 16.dp
        val paneWidth = (contentWidth - horizontalPadding * 2 - paneSpacing).coerceAtLeast(0.dp)
        val summaryWidth = (paneWidth * 0.38f)
            .coerceIn(280.dp, 400.dp)
            .coerceAtMost(paneWidth * 0.46f)

        Column(modifier = Modifier.fillMaxSize()) {
            BookInfoTopBar(state = state, onEvent = onEvent)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .width(contentWidth)
                    .align(Alignment.CenterHorizontally)
                    .padding(
                        start = horizontalPadding,
                        top = 12.dp,
                        end = horizontalPadding,
                        bottom = 8.dp,
                    ),
                horizontalArrangement = Arrangement.spacedBy(paneSpacing),
            ) {
                LazyColumn(
                    state = leftState,
                    modifier = Modifier.width(summaryWidth).fillMaxHeight(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    state.book?.let { book ->
                        item(key = "landCover") {
                            BookInfoHeroCard(
                                state = state,
                                book = book,
                                onEvent = onEvent,
                                variant = BookInfoHeroVariant.LANDSCAPE,
                            )
                        }
                        item(key = "landMeta") {
                            BookInfoMetaCard(state = state, onEvent = onEvent)
                        }
                    }
                }
                LazyColumn(
                    state = rightState,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    state.book?.let { book ->
                        item(key = "landIntro") {
                            BookInfoIntro(state = state, introView = introView, withSurface = true)
                        }
                        if (state.inlineCatalogVisible) {
                            item(key = "landInlineCatalog") {
                                BookInfoInlineCatalogCard(state = state, book = book, onEvent = onEvent)
                            }
                        }
                        if (state.charactersVisible) {
                            item(key = "landCharacters") {
                                BookInfoCharactersCard(state = state, onEvent = onEvent)
                            }
                        }
                        if (state.otherWorksVisible) {
                            item(key = "landOtherWorks") {
                                BookInfoOtherWorks(state = state, onEvent = onEvent)
                            }
                        }
                    }
                }
            }
            BookInfoBottomActions(
                state = state,
                onEvent = onEvent,
                modifier = Modifier.width(contentWidth).align(Alignment.CenterHorizontally),
                horizontalPadding = horizontalPadding,
            )
        }
    }
}

@Composable
private fun BookInfoTopBar(
    state: BookInfoUiState,
    onEvent: (BookInfoUiEvent) -> Unit,
) {
    Row(
        modifier = Modifier
            .statusBarsPadding()
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookInfoToolbarIcon(
            iconRes = R.drawable.ic_arrow_back,
            contentDescription = stringResource(R.string.back),
            tint = colorResource(R.color.ng_search_icon),
            onClick = { onEvent(BookInfoUiEvent.Back) },
        )
        Spacer(Modifier.weight(1f))
        if (state.hasCustomButton) {
            BookInfoToolbarIcon(
                iconRes = R.drawable.ic_custom,
                contentDescription = stringResource(R.string.custom_button),
                onClick = { onEvent(BookInfoUiEvent.CustomButton) },
            )
        }
        NgToolbarTranslateButton(
            isTranslating = state.isTranslating,
            onClick = { onEvent(BookInfoUiEvent.TranslateClick) },
            contentDescription = "翻译书籍信息",
            idleTint = colorResource(R.color.ng_search_icon),
            borderColor = colorResource(R.color.primaryText),
        )
        if (state.bookWebUrl != null) {
            BookInfoToolbarIcon(
                iconRes = R.drawable.ic_web_outline,
                contentDescription = "打开书籍网页",
                tint = colorResource(R.color.ng_search_icon),
                onClick = { onEvent(BookInfoUiEvent.OpenBookWebDialog) },
            )
        }
        BookInfoMoreMenu(state = state, onEvent = onEvent)
    }
}

@Composable
private fun BookInfoMoreMenu(
    state: BookInfoUiState,
    onEvent: (BookInfoUiEvent) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        BookInfoToolbarIcon(
            iconRes = R.drawable.ic_more_vert,
            contentDescription = stringResource(R.string.more),
            onClick = { expanded = true },
        )
        NgExpandableActionMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            items = bookInfoMenuItems(
                state = state,
                onCopyBookUrlLeadingClick = if (state.bookWebUrl != null) {
                    {
                        expanded = false
                        onEvent(BookInfoUiEvent.OpenBookUrlExternal())
                    }
                } else {
                    null
                },
            ),
            variant = NgExpandableActionMenuVariant.DROPDOWN,
            widthVariant = NgExpandableActionMenuWidthVariant.GROUPED_LABELS,
            rowMinHeight = 44.dp,
            offset = DpOffset(0.dp, 4.dp),
            menuContainerColor = colorResource(R.color.ng_surface_card),
            properties = PopupProperties(focusable = true, clippingEnabled = false),
            onItemClick = { item ->
                expanded = false
                BookInfoMenuAction.fromItemId(item.itemId)?.let {
                    onEvent(BookInfoUiEvent.Menu(it))
                }
            },
        )
    }
}

internal fun bookInfoMenuItems(
    state: BookInfoUiState,
    onCopyBookUrlLeadingClick: (() -> Unit)? = null,
): List<NgExpandableActionMenuItem> {
    val book = state.book
    return buildList {
        if (state.inBookshelf) {
            add(BookInfoMenuAction.Edit.item(R.string.edit, R.drawable.ic_bgm_menu_edit))
        }
        add(BookInfoMenuAction.Refresh.item(R.string.refresh, R.drawable.ic_bgm_menu_refresh))
        add(BookInfoMenuAction.Share.item(R.string.share, R.drawable.ic_book_info_menu_share))
        add(BookInfoMenuAction.Top.item(R.string.to_top, R.drawable.ic_book_info_menu_top))
        add(
            NgExpandableActionMenuItem(
                itemId = BookInfoMenuAction.Settings.itemId,
                titleRes = R.string.book_info_settings,
                iconRes = R.drawable.ic_book_info_menu_settings,
                dividerBefore = true,
            ),
        )
        add(
            NgExpandableActionMenuItem(
                itemId = MENU_SOURCE_AND_LINKS,
                titleRes = R.string.book_info_menu_source_and_links,
                iconRes = R.drawable.ic_web_outline,
                children = buildList {
                    if (state.loginAvailable) {
                        add(BookInfoMenuAction.Login.item(R.string.login, R.drawable.ic_book_info_menu_login))
                    }
                    add(
                        NgExpandableActionMenuItem(
                            itemId = BookInfoMenuAction.CopyBookUrl.itemId,
                            titleRes = R.string.copy_book_url,
                            iconRes = if (onCopyBookUrlLeadingClick != null) {
                                R.drawable.ic_web_outline
                            } else {
                                R.drawable.ic_book_info_menu_copy
                            },
                            onLeadingIconClick = onCopyBookUrlLeadingClick,
                        ),
                    )
                    add(
                        BookInfoMenuAction.CopyTocUrl.item(
                            R.string.copy_toc_url,
                            R.drawable.ic_book_info_menu_copy,
                        ),
                    )
                },
            ),
        )
        add(
            NgExpandableActionMenuItem(
                itemId = MENU_DATA_AND_DIAGNOSTICS,
                titleRes = R.string.book_info_menu_data_and_diagnostics,
                iconRes = R.drawable.ic_cfg_about,
                children = buildList {
                    if (book?.isLocal == true) {
                        add(
                            BookInfoMenuAction.Upload.item(
                                R.string.upload_to_remote,
                                R.drawable.ic_book_info_menu_upload,
                            ),
                        )
                    }
                    add(
                        BookInfoMenuAction.ClearCache.item(
                            R.string.clear_cache,
                            R.drawable.ic_book_info_menu_clear_cache,
                            enabled = state.hasClearableCache,
                        ),
                    )
                    add(BookInfoMenuAction.Log.item(R.string.log, R.drawable.ic_cfg_about))
                    add(
                        BookInfoMenuAction.NetworkLog.item(
                            R.string.network_request_log,
                            R.drawable.ic_book_info_menu_network,
                        ),
                    )
                },
            ),
        )
    }
}

private fun BookInfoMenuAction.item(
    titleRes: Int,
    iconRes: Int,
    checked: Boolean = false,
    enabled: Boolean = true,
): NgExpandableActionMenuItem = NgExpandableActionMenuItem(
    itemId = itemId,
    titleRes = titleRes,
    iconRes = iconRes,
    checked = checked,
    enabled = enabled,
)

@Composable
private fun BookInfoToolbarIcon(
    iconRes: Int,
    contentDescription: String,
    tint: Color = Color(NgTheme.colors.onTopBar),
    onClick: () -> Unit,
) {
    NgVisualIconButton(onClick = onClick) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}

private enum class BookInfoHeroVariant { PORTRAIT, LANDSCAPE }

@Composable
private fun BookInfoHeroCard(
    state: BookInfoUiState,
    book: Book,
    onEvent: (BookInfoUiEvent) -> Unit,
    variant: BookInfoHeroVariant = BookInfoHeroVariant.PORTRAIT,
) {
    val landscape = variant == BookInfoHeroVariant.LANDSCAPE
    if (state.largeCoverLayout) {
        BookInfoCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                NgBookCover(
                    book = book,
                    coverRadius = 12,
                    contentDescription = stringResource(R.string.img_cover),
                    revision = state.coverRevision,
                    modifier = Modifier
                        .size(
                            width = if (landscape) 168.dp else 188.dp,
                            height = if (landscape) 224.dp else 252.dp,
                        )
                        .combinedClickable(
                            onClick = { onEvent(BookInfoUiEvent.CoverClick) },
                            onLongClick = { onEvent(BookInfoUiEvent.CoverLongClick) },
                        ),
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = state.displayBookName?.takeIf { it.isNotBlank() } ?: book.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .basicMarquee(iterations = Int.MAX_VALUE)
                        .combinedClickable(
                            onClick = { onEvent(BookInfoUiEvent.NameClick) },
                            onLongClick = { onEvent(BookInfoUiEvent.NameLongClick) },
                        ),
                    color = colorResource(R.color.primaryText),
                    fontSize = if (landscape) 19.sp else 18.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                val authorText = book.getRealAuthor()
                if (authorText.isNotBlank()) {
                    Text(
                        text = authorText,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .combinedClickable(
                                onClick = { onEvent(BookInfoUiEvent.AuthorClick) },
                                onLongClick = { onEvent(BookInfoUiEvent.AuthorLongClick) },
                            ),
                        color = colorResource(R.color.tv_text_summary),
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
                if (state.tags.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    BookInfoTags(tags = state.tags, onEvent = onEvent)
                }
            }
        }
        return
    }
    BookInfoCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            NgBookCover(
                book = book,
                coverRadius = 8,
                contentDescription = stringResource(R.string.img_cover),
                revision = state.coverRevision,
                modifier = Modifier
                    .size(
                        width = if (landscape) 96.dp else 78.dp,
                        height = if (landscape) 128.dp else 104.dp,
                    )
                    .combinedClickable(
                        onClick = { onEvent(BookInfoUiEvent.CoverClick) },
                        onLongClick = { onEvent(BookInfoUiEvent.CoverLongClick) },
                    ),
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.displayBookName?.takeIf { it.isNotBlank() } ?: book.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = { onEvent(BookInfoUiEvent.NameClick) },
                            onLongClick = { onEvent(BookInfoUiEvent.NameLongClick) },
                        ),
                    color = colorResource(R.color.primaryText),
                    fontSize = if (landscape) 18.sp else 17.sp,
                    lineHeight = if (landscape) 24.sp else 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = book.getRealAuthor(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 12.dp)
                        .combinedClickable(
                            onClick = { onEvent(BookInfoUiEvent.AuthorClick) },
                            onLongClick = { onEvent(BookInfoUiEvent.AuthorLongClick) },
                        ),
                    color = colorResource(R.color.tv_text_summary),
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                BookInfoTags(tags = state.tags, onEvent = onEvent)
            }
        }
    }
}

@Composable
private fun BookInfoTags(
    tags: List<String>,
    onEvent: (BookInfoUiEvent) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tags.forEach { tag ->
            Box(
                modifier = Modifier
                    .height(20.dp)
                    .defaultMinSize(minWidth = 28.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(NgTheme.colors.primary))
                    .combinedClickable(
                        onClick = { onEvent(BookInfoUiEvent.TagClick(tag)) },
                        onLongClick = { onEvent(BookInfoUiEvent.TagLongClick(tag)) },
                    )
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = tag,
                    color = Color.White,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun BookInfoMetaCard(
    state: BookInfoUiState,
    onEvent: (BookInfoUiEvent) -> Unit,
) {
    BookInfoCard(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp,
            top = 12.dp,
            end = 16.dp,
            bottom = 12.dp,
        ),
    ) {
        BookInfoMetaRows(state = state, onEvent = onEvent)
    }
}

@Composable
private fun BookInfoMetaRows(
    state: BookInfoUiState,
    onEvent: (BookInfoUiEvent) -> Unit,
) {
    BookInfoMetaRow(
        iconRes = R.drawable.ic_web_outline,
        text = state.originText,
        textModifier = Modifier.clickable(enabled = state.sourceAvailable) { onEvent(BookInfoUiEvent.OriginClick) },
        trailingIconRes = R.drawable.ic_exchange.takeIf { state.book?.menuCapabilities?.changeSource == true },
        trailingDescription = stringResource(R.string.change_origin),
        onTrailingClick = { onEvent(BookInfoUiEvent.ChangeSource) },
    )
    state.originalNameText?.takeIf { it.isNotBlank() }?.let { originalName ->
        BookInfoMetaRow(
            iconRes = R.drawable.ic_translate,
            text = originalName,
            onClick = { onEvent(BookInfoUiEvent.OriginalNameClick) },
        )
    }
    BookInfoMetaRow(iconRes = R.drawable.ic_book_last, text = state.latestText)
    BookInfoMetaRow(
        iconRes = R.drawable.ic_groups,
        text = state.groupText,
        onClick = { onEvent(BookInfoUiEvent.ChangeGroup) },
        trailingIconRes = R.drawable.ic_groups,
        trailingDescription = stringResource(R.string.bookshelf_move_to_group),
        onTrailingClick = { onEvent(BookInfoUiEvent.ChangeGroup) },
    )
    if (state.showToc && !state.inlineCatalogVisible) {
        BookInfoMetaRow(
            iconRes = R.drawable.ic_cfg_file_manage,
            text = state.tocText,
            trailingIconRes = R.drawable.ic_cfg_file_manage,
            trailingDescription = stringResource(R.string.view_toc),
            onTrailingClick = { onEvent(BookInfoUiEvent.OpenToc) },
        )
    }
    if (state.showCache && !state.inlineCatalogVisible) {
        BookInfoCacheRow(state = state, onEvent = onEvent)
    }
}

@Composable
private fun BookInfoMetaRow(
    iconRes: Int,
    text: String,
    textModifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailingIconRes: Int? = null,
    trailingDescription: String? = null,
    onTrailingClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colorResource(R.color.tv_text_summary),
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = text,
            modifier = textModifier
                .weight(1f)
                .padding(start = 8.dp),
            color = colorResource(R.color.tv_text_summary),
            fontSize = 14.sp,
            lineHeight = 19.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailingIconRes != null && onTrailingClick != null) {
            IconButton(onClick = onTrailingClick, modifier = Modifier.size(32.dp)) {
                Icon(
                    painter = painterResource(trailingIconRes),
                    contentDescription = trailingDescription,
                    tint = colorResource(R.color.tv_text_summary),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun BookInfoCacheRow(
    state: BookInfoUiState,
    onEvent: (BookInfoUiEvent) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_cache_octicon),
            contentDescription = null,
            tint = colorResource(R.color.tv_text_summary),
            modifier = Modifier.size(20.dp),
        )
        if (state.book?.isEpub == true) {
            Text(
                text = stringResource(R.string.epub_parsed_cache_count, state.cache.cached.toString()),
                modifier = Modifier.weight(1f).padding(start = 8.dp, end = 8.dp),
                color = colorResource(R.color.tv_text_summary),
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Text(
                text = stringResource(R.string.book_cache_label),
                modifier = Modifier.padding(start = 8.dp),
                color = colorResource(R.color.tv_text_summary),
                fontSize = 14.sp,
                maxLines = 1,
            )
            BookInfoCacheProgress(
                cache = state.cache,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp, end = 8.dp)
                    .then(
                        if (state.cache.enabled) {
                            Modifier.clickable { onEvent(BookInfoUiEvent.CacheBook) }
                        } else {
                            Modifier
                        }
                    ),
            )
        }
        IconButton(
            onClick = { onEvent(BookInfoUiEvent.CacheBook) },
            enabled = state.cache.enabled,
            modifier = Modifier.size(32.dp),
        ) {
            val summaryTint = colorResource(R.color.tv_text_summary)
            val stateAlpha = if (state.cache.enabled) 1f else 0.45f
            Icon(
                painter = painterResource(
                    if (state.cache.running) R.drawable.ic_baseline_close else R.drawable.ic_download_line
                ),
                contentDescription = stringResource(R.string.book_cache),
                tint = if (state.cache.running) {
                    Color(NgTheme.colors.primary)
                } else {
                    summaryTint.copy(alpha = summaryTint.alpha * stateAlpha)
                },
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun BookInfoCacheProgress(
    cache: BookInfoCacheUiState,
    modifier: Modifier = Modifier,
) {
    val progress = cache.customFraction ?: if (cache.total > 0) {
        (cache.cached.toFloat() / cache.total).coerceIn(0f, 1f)
    } else {
        0f
    }
    Box(
        modifier = modifier
            .height(24.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colorResource(R.color.ng_surface_card))
            .border(
                BorderStroke(0.8.dp, colorResource(R.color.ng_settings_item_stroke)),
                RoundedCornerShape(12.dp),
            ),
    ) {
        if (progress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .background(Color(NgTheme.colors.primary).copy(alpha = 96f / 255f)),
            )
        }
        Text(
            text = cache.customLabel ?: stringResource(R.string.book_cache_progress, cache.cached, cache.total),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 8.dp),
            color = colorResource(R.color.tv_text_summary),
            fontSize = 13.sp,
            lineHeight = 17.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun BookInfoIntro(
    state: BookInfoUiState,
    introView: View,
    withSurface: Boolean,
) {
    val isWebIntro = state.introRenderMode == BookInfoIntroRenderMode.WEB
    val webIntroHeight = with(LocalDensity.current) {
        state.webIntroHeightPx.takeIf { it > 0 }?.toDp() ?: 48.dp
    }
    val content: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (withSurface && !isWebIntro) {
                Text(
                    text = stringResource(R.string.book_intro_short),
                    color = colorResource(R.color.primaryText),
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            state.introRevision
            AndroidView(
                factory = {
                    // 简介容器由 Activity 持有，列表重建时旧宿主可能仍是它的父容器。
                    (introView.parent as? ViewGroup)?.removeView(introView)
                    introView
                },
                update = { it.requestLayout() },
                modifier = if (isWebIntro) {
                    Modifier
                        .fillMaxWidth()
                        .height(maxOf(webIntroHeight, 48.dp))
                } else {
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                },
            )
        }
    }
    if (withSurface) {
        BookInfoCard(
            contentPadding = if (isWebIntro) {
                androidx.compose.foundation.layout.PaddingValues(0.dp)
            } else {
                androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp,
                    top = 8.dp,
                    end = 16.dp,
                    bottom = 12.dp,
                )
            },
        ) {
            content()
        }
    } else {
        content()
    }
}

private const val INLINE_CATALOG_COLLAPSED_LIMIT = 24
private const val INLINE_CATALOG_LIST_COLLAPSED_LIMIT = 12
private const val INLINE_CATALOG_SCROLL_THRESHOLD = 120
private const val INLINE_CATALOG_LIST_SCROLL_THRESHOLD = 40

private fun inlineCatalogGroups(
    chapters: List<BookChapter>,
    isVideo: Boolean,
): List<VideoEpisodeGroup<BookChapter>> {
    if (isVideo) {
        return videoEpisodeGroups(
            chapters = chapters,
            isVolume = { it.isVolume },
            isPlayableVolume = { it.url.isNotBlank() && !it.url.startsWith(it.title) },
        )
    }
    val starts = chapters.indices.filter { chapters[it].isVolume }
    if (starts.isEmpty() || starts.first() == 0) {
        return videoEpisodeGroups(
            chapters = chapters,
            isVolume = { it.isVolume },
            isPlayableVolume = { it.url.isNotBlank() && !it.url.startsWith(it.title) },
        )
    }
    val result = ArrayList<VideoEpisodeGroup<BookChapter>>(starts.size + 1)
    result.add(
        VideoEpisodeGroup(
            volume = null,
            items = (0 until starts.first()).mapIndexed { epIdx, chapterIdx ->
                VideoEpisodeItem(chapters[chapterIdx], 0, epIdx)
            },
        )
    )
    starts.forEachIndexed { idx, start ->
        val volumeIndex = idx + 1
        val volume = chapters[start]
        val end = starts.getOrNull(idx + 1) ?: chapters.size
        val items = if (end > start + 1) {
            (start + 1 until end).map { index ->
                VideoEpisodeItem(chapters[index], volumeIndex, index - start - 1)
            }
        } else if (volume.url.isNotBlank() && !volume.url.startsWith(volume.title)) {
            listOf(VideoEpisodeItem(volume, volumeIndex, 0))
        } else {
            emptyList()
        }
        result.add(VideoEpisodeGroup(volume, items))
    }
    return result
}

private enum class InlineChapterCacheState {
    NONE,
    CACHED,
    QUEUED,
    DOWNLOADING,
}

private val InlineCachedGreen = Color(0xFF16A34A)

@Composable
private fun BookInfoInlineCatalogCard(
    state: BookInfoUiState,
    book: Book,
    onEvent: (BookInfoUiEvent) -> Unit,
) {
    val isVideo = state.inlineCatalogIsVideo
    val isListStyle = state.inlineCatalogListStyle
    val sectionTitle = if (isVideo) "剧集" else "目录"
    val unitLabel = when {
        isVideo || book.isAudio -> "集"
        book.isImage -> "话"
        else -> "章"
    }
    val groups = remember(state.inlineChapters, isVideo) {
        inlineCatalogGroups(
            chapters = state.inlineChapters,
            isVideo = isVideo,
        )
    }
    val hasVolumes = groups.size > 1 || groups.firstOrNull()?.volume != null
    val resolvedVolumeIndex = remember(book.bookUrl, book.durVolumeIndex, book.durChapterIndex, groups, isVideo) {
        if (groups.isEmpty()) {
            0
        } else if (isVideo) {
            book.durVolumeIndex.coerceIn(0, groups.lastIndex)
        } else {
            groups.indexOfFirst { group ->
                group.items.any { it.chapter.index == book.durChapterIndex }
            }.takeIf { it >= 0 } ?: book.durVolumeIndex.coerceIn(0, groups.lastIndex)
        }
    }
    var selectedVolumeIndex by rememberSaveable(book.bookUrl, groups.size) {
        mutableIntStateOf(resolvedVolumeIndex)
    }
    LaunchedEffect(book.bookUrl, resolvedVolumeIndex, groups.size) {
        if (groups.isNotEmpty()) {
            selectedVolumeIndex = resolvedVolumeIndex.coerceIn(0, groups.lastIndex)
        }
    }
    var reversed by rememberSaveable(book.bookUrl) { mutableStateOf(false) }
    var expanded by rememberSaveable(book.bookUrl) { mutableStateOf(false) }
    var cacheSelectMode by rememberSaveable(book.bookUrl) { mutableStateOf(false) }
    var selectedUrls by rememberSaveable(book.bookUrl) { mutableStateOf(emptyList<String>()) }
    var lastTappedIndex by remember(book.bookUrl, selectedVolumeIndex, reversed) {
        mutableIntStateOf(-1)
    }
    val selectedSet = remember(selectedUrls) { selectedUrls.toSet() }

    val canSelectCache = state.showCache && (state.cache.enabled || state.cache.running)
    LaunchedEffect(canSelectCache) {
        if (!canSelectCache && cacheSelectMode) {
            cacheSelectMode = false
            selectedUrls = emptyList()
        }
    }

    val activeGroup = groups.getOrNull(selectedVolumeIndex) ?: groups.firstOrNull()
    val rawItems = activeGroup?.items.orEmpty()
    val displayItems = remember(rawItems, reversed) {
        if (reversed) rawItems.asReversed() else rawItems
    }
    val totalCount = rawItems.size
    val columns = remember(displayItems, isVideo) {
        val sample = displayItems.take(12)
        val avgLen = if (sample.isEmpty()) 0.0 else sample.map { it.chapter.title.length }.average()
        when {
            isVideo -> if (avgLen > 10.0) 2 else 3
            avgLen <= 6.0 -> 3
            else -> 2
        }
    }
    val collapsedLimit = if (isListStyle) {
        INLINE_CATALOG_LIST_COLLAPSED_LIMIT
    } else {
        INLINE_CATALOG_COLLAPSED_LIMIT
    }
    val visibleItems = remember(displayItems, expanded, collapsedLimit) {
        if (expanded || displayItems.size <= collapsedLimit) {
            displayItems
        } else {
            displayItems.take(collapsedLimit)
        }
    }

    val unprobedVisible = remember(visibleItems, state.inlineChapterMeta, state.inlineCatalogLoading) {
        if (state.inlineCatalogLoading) {
            emptyList()
        } else {
            visibleItems.map { it.chapter }
                .filter { it.url.isNotBlank() && it.url !in state.inlineChapterMeta }
                .take(16)
        }
    }
    LaunchedEffect(book.bookUrl, unprobedVisible.map { it.url }) {
        if (unprobedVisible.isNotEmpty()) {
            onEvent(BookInfoUiEvent.RequestProbeChapters(unprobedVisible))
        }
    }

    val primary = Color(NgTheme.colors.primary)
    val primaryText = colorResource(R.color.primaryText)
    val summaryText = colorResource(R.color.tv_text_summary)
    val cellBg = colorResource(R.color.ng_surface_card)
    val cellBorder = colorResource(R.color.ng_settings_item_stroke)

    fun toggleSelectItem(chapterUrl: String, displayIdx: Int) {
        val next = LinkedHashSet(selectedUrls)
        if (!next.add(chapterUrl)) {
            next.remove(chapterUrl)
        } else {
            lastTappedIndex = displayIdx
        }
        selectedUrls = next.toList()
    }

    fun rangeSelectTo(displayIdx: Int) {
        if (displayIdx !in displayItems.indices) return
        val anchor = lastTappedIndex.takeIf { it in displayItems.indices } ?: displayIdx
        val start = minOf(anchor, displayIdx)
        val end = maxOf(anchor, displayIdx)
        val next = LinkedHashSet(selectedUrls)
        for (i in start..end) {
            next.add(displayItems[i].chapter.url)
        }
        lastTappedIndex = displayIdx
        selectedUrls = next.toList()
    }

    fun resolveCacheState(chapterUrl: String): InlineChapterCacheState = when {
        chapterUrl in state.inlineDownloadingUrls -> InlineChapterCacheState.DOWNLOADING
        chapterUrl in state.inlineQueuedUrls -> InlineChapterCacheState.QUEUED
        !book.isLocal && chapterUrl in state.inlineCachedUrls -> InlineChapterCacheState.CACHED
        else -> InlineChapterCacheState.NONE
    }

    BookInfoCard(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp,
            top = 10.dp,
            end = 16.dp,
            bottom = 12.dp,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = if (totalCount > 0) "$sectionTitle · $totalCount" else sectionTitle,
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (state.showToc && totalCount > 0) {
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onEvent(BookInfoUiEvent.OpenToc) }
                        } else {
                            Modifier
                        }
                    ),
                color = primaryText,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (state.showCache) {
                BookInfoInlineCacheChip(
                    cache = state.cache,
                    selectMode = cacheSelectMode,
                    enabled = canSelectCache || cacheSelectMode,
                    primary = primary,
                    summaryText = summaryText,
                    cellBg = cellBg,
                    cellBorder = cellBorder,
                    onClick = {
                        val nextMode = !cacheSelectMode
                        cacheSelectMode = nextMode
                        if (!nextMode) {
                            selectedUrls = emptyList()
                            lastTappedIndex = -1
                        }
                    },
                )
            }
            if (totalCount > 1) {
                Text(
                    text = if (reversed) "倒序" else "正序",
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { reversed = !reversed }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    color = summaryText,
                    fontSize = 13.sp,
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onEvent(BookInfoUiEvent.ToggleInlineCatalogStyle) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    painter = painterResource(
                        if (isListStyle) R.drawable.ic_chapter_list else R.drawable.ic_grid_menu
                    ),
                    contentDescription = if (isListStyle) "列表样式" else "默认样式",
                    tint = primary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = if (isListStyle) "列表" else "默认",
                    color = primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        if (state.showCache && !state.cache.customLabel.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BookInfoCacheProgress(
                    cache = state.cache,
                    modifier = Modifier.weight(1f),
                )
                if (state.cache.running) {
                    Text(
                        text = "停止",
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onEvent(BookInfoUiEvent.StopCacheDownload) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        color = Color(0xFFDC2626),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        if (cacheSelectMode && displayItems.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            BookInfoInlineCacheSelectionBar(
                selectedCount = selectedSet.size,
                unitLabel = unitLabel,
                allSelected = displayItems.all { it.chapter.url in selectedSet },
                running = state.cache.running,
                primary = primary,
                summaryText = summaryText,
                cellBg = cellBg,
                cellBorder = cellBorder,
                onSelectUncached = {
                    val uncachedUrls = displayItems
                        .map { it.chapter.url }
                        .filter { url ->
                            url !in state.inlineCachedUrls &&
                                url !in state.inlineQueuedUrls &&
                                url !in state.inlineDownloadingUrls
                        }
                    selectedUrls = if (uncachedUrls.isNotEmpty() && uncachedUrls.all { it in selectedSet }) {
                        emptyList()
                    } else {
                        uncachedUrls
                    }
                },
                onSelectFromCurrent = {
                    val fromCurrent = rawItems
                        .filter { it.chapter.index >= book.durChapterIndex }
                        .map { it.chapter.url }
                        .filter { url ->
                            url !in state.inlineCachedUrls &&
                                url !in state.inlineQueuedUrls &&
                                url !in state.inlineDownloadingUrls
                        }
                        .ifEmpty {
                            rawItems.filter { it.chapter.index >= book.durChapterIndex }.map { it.chapter.url }
                        }
                    selectedUrls = fromCurrent
                },
                onToggleAll = {
                    val allUrls = displayItems.map { it.chapter.url }
                    selectedUrls = if (allUrls.all { it in selectedSet }) emptyList() else allUrls
                },
                onStopDownload = { onEvent(BookInfoUiEvent.StopCacheDownload) },
                onEnqueue = {
                    val orderedChapters = state.inlineChapters
                        .filter { !it.isVolume && it.url in selectedSet }
                        .ifEmpty {
                            rawItems.map { it.chapter }.filter { it.url in selectedSet }
                        }
                    if (orderedChapters.isNotEmpty()) {
                        onEvent(BookInfoUiEvent.EnqueueSelectedChapters(orderedChapters))
                        selectedUrls = emptyList()
                        lastTappedIndex = -1
                        cacheSelectMode = false
                    }
                },
            )
        }

        if (hasVolumes && groups.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(groups, key = { idx, g -> "${idx}_${g.volume?.url.orEmpty()}" }) { idx, group ->
                    val volTitle = group.volume?.let { vol ->
                        state.inlineChapterDisplayTitles[vol.title] ?: vol.title
                    }?.takeIf { it.isNotBlank() } ?: when {
                        isVideo -> "线路 ${idx + 1}"
                        group.volume == null -> "序章"
                        else -> "分卷 ${idx + 1}"
                    }
                    val selected = idx == selectedVolumeIndex
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) primary.copy(alpha = 0.14f) else cellBg)
                            .border(
                                width = 0.8.dp,
                                color = if (selected) primary else cellBorder,
                                shape = RoundedCornerShape(999.dp),
                            )
                            .clickable { selectedVolumeIndex = idx }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = volTitle,
                            color = if (selected) primary else summaryText,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        when {
            state.inlineCatalogLoading && displayItems.isEmpty() -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isVideo) "正在加载剧集..." else "正在加载目录...",
                        color = summaryText,
                        fontSize = 13.sp,
                    )
                }
            }

            displayItems.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onEvent(BookInfoUiEvent.RefreshToc) }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (state.inlineCatalogError) {
                            "加载${sectionTitle}失败，点击重试"
                        } else {
                            "暂无${sectionTitle}，点击刷新"
                        },
                        color = summaryText,
                        fontSize = 13.sp,
                    )
                }
            }

            else -> {
                val isItemActive: (BookChapter, Int, Int) -> Boolean = { chapter, volIdx, epIdx ->
                    if (isVideo && hasVolumes) {
                        volIdx == book.durVolumeIndex && epIdx == book.chapterInVolumeIndex
                    } else {
                        chapter.index == book.durChapterIndex
                    }
                }

                if (isListStyle) {
                    if (expanded && visibleItems.size > INLINE_CATALOG_LIST_SCROLL_THRESHOLD) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(420.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            itemsIndexed(
                                items = visibleItems,
                                key = { _, it -> "${it.volumeIndex}_${it.episodeIndex}_${it.chapter.index}_${it.chapter.url}" },
                            ) { visIdx, item ->
                                val title = state.inlineChapterDisplayTitles[item.chapter.title] ?: item.chapter.title
                                BookInfoInlineCatalogListItem(
                                    title = title,
                                    metaText = state.inlineChapterMeta[item.chapter.url],
                                    cacheState = resolveCacheState(item.chapter.url),
                                    selectMode = cacheSelectMode,
                                    selected = item.chapter.url in selectedSet,
                                    active = isItemActive(item.chapter, item.volumeIndex, item.episodeIndex),
                                    primary = primary,
                                    primaryText = primaryText,
                                    summaryText = summaryText,
                                    cellBg = cellBg,
                                    cellBorder = cellBorder,
                                    onClick = {
                                        if (cacheSelectMode) {
                                            toggleSelectItem(item.chapter.url, visIdx)
                                        } else {
                                            onEvent(
                                                BookInfoUiEvent.OpenChapter(
                                                    chapter = item.chapter,
                                                    volumeIndex = item.volumeIndex,
                                                    episodeIndex = item.episodeIndex,
                                                )
                                            )
                                        }
                                    },
                                    onLongClick = if (cacheSelectMode) {
                                        { rangeSelectTo(visIdx) }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            visibleItems.forEachIndexed { visIdx, item ->
                                val title = state.inlineChapterDisplayTitles[item.chapter.title] ?: item.chapter.title
                                BookInfoInlineCatalogListItem(
                                    title = title,
                                    metaText = state.inlineChapterMeta[item.chapter.url],
                                    cacheState = resolveCacheState(item.chapter.url),
                                    selectMode = cacheSelectMode,
                                    selected = item.chapter.url in selectedSet,
                                    active = isItemActive(item.chapter, item.volumeIndex, item.episodeIndex),
                                    primary = primary,
                                    primaryText = primaryText,
                                    summaryText = summaryText,
                                    cellBg = cellBg,
                                    cellBorder = cellBorder,
                                    onClick = {
                                        if (cacheSelectMode) {
                                            toggleSelectItem(item.chapter.url, visIdx)
                                        } else {
                                            onEvent(
                                                BookInfoUiEvent.OpenChapter(
                                                    chapter = item.chapter,
                                                    volumeIndex = item.volumeIndex,
                                                    episodeIndex = item.episodeIndex,
                                                )
                                            )
                                        }
                                    },
                                    onLongClick = if (cacheSelectMode) {
                                        { rangeSelectTo(visIdx) }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                } else if (expanded && visibleItems.size > INLINE_CATALOG_SCROLL_THRESHOLD) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        gridItemsIndexed(
                            items = visibleItems,
                            key = { _, it -> "${it.volumeIndex}_${it.episodeIndex}_${it.chapter.index}_${it.chapter.url}" },
                        ) { visIdx, item ->
                            val title = state.inlineChapterDisplayTitles[item.chapter.title] ?: item.chapter.title
                            BookInfoInlineCatalogChip(
                                title = title,
                                metaText = state.inlineChapterMeta[item.chapter.url],
                                cacheState = resolveCacheState(item.chapter.url),
                                selectMode = cacheSelectMode,
                                selected = item.chapter.url in selectedSet,
                                active = isItemActive(item.chapter, item.volumeIndex, item.episodeIndex),
                                primary = primary,
                                primaryText = primaryText,
                                summaryText = summaryText,
                                cellBg = cellBg,
                                cellBorder = cellBorder,
                                onClick = {
                                    if (cacheSelectMode) {
                                        toggleSelectItem(item.chapter.url, visIdx)
                                    } else {
                                        onEvent(
                                            BookInfoUiEvent.OpenChapter(
                                                chapter = item.chapter,
                                                volumeIndex = item.volumeIndex,
                                                episodeIndex = item.episodeIndex,
                                            )
                                        )
                                    }
                                },
                                onLongClick = if (cacheSelectMode) {
                                    { rangeSelectTo(visIdx) }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                } else {
                    val rows = remember(visibleItems, columns) {
                        visibleItems.mapIndexed { idx, it -> idx to it }.chunked(columns)
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowItems.forEach { (visIdx, item) ->
                                    val title = state.inlineChapterDisplayTitles[item.chapter.title] ?: item.chapter.title
                                    BookInfoInlineCatalogChip(
                                        title = title,
                                        metaText = state.inlineChapterMeta[item.chapter.url],
                                        cacheState = resolveCacheState(item.chapter.url),
                                        selectMode = cacheSelectMode,
                                        selected = item.chapter.url in selectedSet,
                                        active = isItemActive(item.chapter, item.volumeIndex, item.episodeIndex),
                                        primary = primary,
                                        primaryText = primaryText,
                                        summaryText = summaryText,
                                        cellBg = cellBg,
                                        cellBorder = cellBorder,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            if (cacheSelectMode) {
                                                toggleSelectItem(item.chapter.url, visIdx)
                                            } else {
                                                onEvent(
                                                    BookInfoUiEvent.OpenChapter(
                                                        chapter = item.chapter,
                                                        volumeIndex = item.volumeIndex,
                                                        episodeIndex = item.episodeIndex,
                                                    )
                                                )
                                            }
                                        },
                                        onLongClick = if (cacheSelectMode) {
                                            { rangeSelectTo(visIdx) }
                                        } else {
                                            null
                                        },
                                    )
                                }
                                repeat(columns - rowItems.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                if (displayItems.size > collapsedLimit) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(cellBg)
                            .border(0.8.dp, cellBorder, RoundedCornerShape(10.dp))
                            .clickable { expanded = !expanded }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (expanded) "收起${sectionTitle}" else "展开全部（共 $totalCount $unitLabel）",
                            color = primary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookInfoInlineCacheSelectionBar(
    selectedCount: Int,
    unitLabel: String,
    allSelected: Boolean,
    running: Boolean,
    primary: Color,
    summaryText: Color,
    cellBg: Color,
    cellBorder: Color,
    onSelectUncached: () -> Unit,
    onSelectFromCurrent: () -> Unit,
    onToggleAll: () -> Unit,
    onStopDownload: () -> Unit,
    onEnqueue: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(cellBg)
            .border(0.8.dp, primary.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (selectedCount == 1) {
                    "已选 1 $unitLabel · 长按另一项可连选区间"
                } else {
                    "点选要缓存的${unitLabel}（已选 $selectedCount $unitLabel）"
                },
                modifier = Modifier.weight(1f),
                color = summaryText,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (running) {
                Text(
                    text = "停止下载",
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onStopDownload)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    color = Color(0xFFDC2626),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BookInfoMiniActionPill(
                text = "未缓存",
                color = summaryText,
                borderColor = cellBorder,
                onClick = onSelectUncached,
            )
            BookInfoMiniActionPill(
                text = "从当前起",
                color = summaryText,
                borderColor = cellBorder,
                onClick = onSelectFromCurrent,
            )
            BookInfoMiniActionPill(
                text = if (allSelected) "取消全选" else "全选",
                color = summaryText,
                borderColor = cellBorder,
                onClick = onToggleAll,
            )
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .height(28.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (selectedCount > 0) primary else primary.copy(alpha = 0.35f))
                    .clickable(enabled = selectedCount > 0, onClick = onEnqueue)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (selectedCount > 0) "加入下载 ($selectedCount)" else "加入下载",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun BookInfoMiniActionPill(
    text: String,
    color: Color,
    borderColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(26.dp)
            .clip(RoundedCornerShape(999.dp))
            .border(0.8.dp, borderColor, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 11.5.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun BookInfoInlineCacheChip(
    cache: BookInfoCacheUiState,
    selectMode: Boolean,
    enabled: Boolean,
    primary: Color,
    summaryText: Color,
    cellBg: Color,
    cellBorder: Color,
    onClick: () -> Unit,
) {
    val progress = cache.customFraction ?: if (cache.total > 0) {
        (cache.cached.toFloat() / cache.total).coerceIn(0f, 1f)
    } else {
        0f
    }
    val label = when {
        selectMode -> "缓存 · 开"
        cache.total > 0 -> "缓存 ${cache.cached}/${cache.total}"
        else -> "缓存"
    }
    val stateAlpha = if (enabled) 1f else 0.45f
    val contentTint = when {
        selectMode || cache.running -> primary
        else -> summaryText.copy(alpha = summaryText.alpha * stateAlpha)
    }
    Box(
        modifier = Modifier
            .height(26.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (selectMode) primary.copy(alpha = 0.16f) else cellBg)
            .drawBehind {
                if (!selectMode && progress > 0f) {
                    drawRect(
                        color = primary.copy(alpha = 0.22f),
                        size = Size(size.width * progress, size.height),
                    )
                }
            }
            .border(
                width = if (selectMode || cache.running) 1.dp else 0.8.dp,
                color = if (selectMode || cache.running) primary else cellBorder,
                shape = RoundedCornerShape(999.dp),
            )
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_download_line),
                contentDescription = stringResource(R.string.book_cache),
                tint = contentTint,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                color = contentTint,
                fontSize = 11.5.sp,
                fontWeight = if (selectMode || cache.running) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BookInfoInlineCatalogChip(
    title: String,
    metaText: String?,
    cacheState: InlineChapterCacheState,
    selectMode: Boolean,
    selected: Boolean,
    active: Boolean,
    primary: Color,
    primaryText: Color,
    summaryText: Color,
    cellBg: Color,
    cellBorder: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val stateLabel = when (cacheState) {
        InlineChapterCacheState.DOWNLOADING -> "下载中"
        InlineChapterCacheState.QUEUED -> "队列中"
        InlineChapterCacheState.CACHED -> "已缓存"
        InlineChapterCacheState.NONE -> null
    }
    val subLine = remember(metaText, stateLabel) {
        listOfNotNull(metaText?.takeIf { it.isNotBlank() }, stateLabel)
            .joinToString(" · ")
            .takeIf { it.isNotBlank() }
    }
    val subColor = when (cacheState) {
        InlineChapterCacheState.DOWNLOADING,
        InlineChapterCacheState.QUEUED -> primary
        InlineChapterCacheState.CACHED -> InlineCachedGreen
        InlineChapterCacheState.NONE -> summaryText
    }
    val bgColor = when {
        selectMode && selected -> primary.copy(alpha = 0.18f)
        active -> primary.copy(alpha = 0.14f)
        else -> cellBg
    }
    val strokeColor = when {
        selectMode && selected -> primary
        active -> primary
        cacheState == InlineChapterCacheState.DOWNLOADING -> primary.copy(alpha = 0.7f)
        cacheState == InlineChapterCacheState.CACHED -> InlineCachedGreen.copy(alpha = 0.45f)
        else -> cellBorder
    }

    Box(
        modifier = modifier
            .heightIn(min = if (subLine != null) 46.dp else 38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(
                width = if ((selectMode && selected) || active) 1.1.dp else 0.8.dp,
                color = strokeColor,
                shape = RoundedCornerShape(8.dp),
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = if ((selectMode && selected) || active) primary else primaryText,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                fontWeight = if ((selectMode && selected) || active) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            if (subLine != null) {
                Text(
                    text = subLine,
                    color = subColor,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (selectMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(if (selected) primary else Color.Transparent)
                    .border(1.dp, if (selected) primary else summaryText.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun BookInfoInlineCatalogListItem(
    title: String,
    metaText: String?,
    cacheState: InlineChapterCacheState,
    selectMode: Boolean,
    selected: Boolean,
    active: Boolean,
    primary: Color,
    primaryText: Color,
    summaryText: Color,
    cellBg: Color,
    cellBorder: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val bgColor = when {
        selectMode && selected -> primary.copy(alpha = 0.18f)
        active -> primary.copy(alpha = 0.14f)
        else -> cellBg
    }
    val strokeColor = when {
        selectMode && selected -> primary
        active -> primary
        cacheState == InlineChapterCacheState.DOWNLOADING -> primary.copy(alpha = 0.7f)
        cacheState == InlineChapterCacheState.CACHED -> InlineCachedGreen.copy(alpha = 0.45f)
        else -> cellBorder
    }
    val stateLabel = when (cacheState) {
        InlineChapterCacheState.DOWNLOADING -> "下载中"
        InlineChapterCacheState.QUEUED -> "队列中"
        InlineChapterCacheState.CACHED -> "已缓存"
        InlineChapterCacheState.NONE -> null
    }
    val stateColor = when (cacheState) {
        InlineChapterCacheState.DOWNLOADING,
        InlineChapterCacheState.QUEUED -> primary
        InlineChapterCacheState.CACHED -> InlineCachedGreen
        InlineChapterCacheState.NONE -> summaryText
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(
                width = if ((selectMode && selected) || active) 1.1.dp else 0.8.dp,
                color = strokeColor,
                shape = RoundedCornerShape(8.dp),
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (selectMode) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(if (selected) primary else Color.Transparent)
                    .border(1.2.dp, if (selected) primary else summaryText.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            color = if ((selectMode && selected) || active) primary else primaryText,
            fontSize = 13.5.sp,
            lineHeight = 18.sp,
            fontWeight = if ((selectMode && selected) || active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Start,
        )
        if (!metaText.isNullOrBlank()) {
            Text(
                text = metaText,
                color = if (active) primary else summaryText,
                fontSize = 11.5.sp,
                maxLines = 1,
            )
        }
        if (stateLabel != null) {
            Text(
                text = stateLabel,
                color = stateColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BookInfoCharactersCard(
    state: BookInfoUiState,
    onEvent: (BookInfoUiEvent) -> Unit,
) {
    BookInfoCard(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp,
            top = 8.dp,
            end = 16.dp,
            bottom = 4.dp,
        ),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.book_characters),
                modifier = Modifier.weight(1f),
                color = colorResource(R.color.primaryText),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            IconButton(
                onClick = { onEvent(BookInfoUiEvent.CharacterAi) },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ai),
                    contentDescription = stringResource(R.string.ai_assistant),
                    tint = colorResource(R.color.tv_text_summary),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (state.characters.isEmpty()) {
            Text(
                text = stringResource(R.string.book_character_empty),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEvent(BookInfoUiEvent.OpenCharacters) }
                    .padding(vertical = 10.dp),
                color = colorResource(R.color.tv_text_summary),
                fontSize = 13.sp,
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.characters.forEach { character ->
                    BookInfoCharacterCard(character = character) {
                        onEvent(BookInfoUiEvent.OpenCharacters)
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .clickable { onEvent(BookInfoUiEvent.OpenCharacters) },
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.character_count_format, state.characterCount),
                color = colorResource(R.color.tv_text_summary),
                fontSize = 13.sp,
            )
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right_20),
                contentDescription = null,
                tint = colorResource(R.color.tv_text_summary),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun BookInfoCharacterCard(
    character: BookInfoCharacterUiItem,
    onClick: () -> Unit,
) {
    BookInfoCard(
        modifier = Modifier.size(width = 150.dp, height = 64.dp).clickable(onClick = onClick),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 8.dp,
            top = 8.dp,
            end = 10.dp,
            bottom = 8.dp,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colorResource(character.avatarColorRes)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = character.name.firstOrNull()?.toString().orEmpty(),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = character.name,
                    color = colorResource(R.color.primaryText),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = character.intro,
                    modifier = Modifier.padding(top = 5.dp),
                    color = colorResource(R.color.tv_text_summary),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun BookInfoOtherWorks(
    state: BookInfoUiState,
    onEvent: (BookInfoUiEvent) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        BookInfoCard(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.book_other_works),
                    modifier = Modifier.weight(1f),
                    color = colorResource(R.color.primaryText),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(
                    onClick = { onEvent(BookInfoUiEvent.RefreshOtherWorks) },
                    enabled = !state.otherWorksLoading,
                    modifier = Modifier.size(32.dp),
                ) {
                    if (state.otherWorksLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color(NgTheme.colors.primary),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_refresh_black_24dp),
                            contentDescription = stringResource(R.string.refresh),
                            tint = colorResource(R.color.tv_text_summary),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
        if (state.otherWorksLoading) {
            BookInfoOtherWorksLoading()
        }
        when (val otherState = state.otherWorksState) {
            BookInfoOtherWorksState.Idle -> Unit
            BookInfoOtherWorksState.Loading -> Unit
            BookInfoOtherWorksState.Empty -> if (!state.otherWorksLoading) {
                BookInfoOtherWorksMessage(stringResource(R.string.book_other_works_empty))
            }
            is BookInfoOtherWorksState.Error -> if (!state.otherWorksLoading) {
                BookInfoOtherWorksMessage(
                    stringResource(R.string.book_other_works_error, otherState.message),
                )
            }
            BookInfoOtherWorksState.Success -> {
                state.otherWorks.forEach { item ->
                    SearchResultCard(
                        book = item.book,
                        inBookshelf = item.inBookshelf,
                        originCount = item.originCount,
                        onClick = { onEvent(BookInfoUiEvent.OpenOtherWork(item.book)) },
                        onLongClick = {
                            if (item.canExpand) {
                                onEvent(BookInfoUiEvent.ExpandOtherWork(item.book))
                            }
                        },
                        outerHorizontalPadding = 0.dp,
                        outerVerticalPadding = 4.dp,
                        cardCornerRadius = 10.dp,
                        cardBackgroundColorRes = R.color.ng_book_detail_card_surface,
                        cardStrokeColorRes = R.color.ng_book_detail_card_stroke,
                        cardBorderWidth = 0.6.dp,
                        displayTitle = item.displayTitle,
                    )
                }
            }
        }
    }
}

@Composable
private fun BookInfoOtherWorksLoading() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = Color(NgTheme.colors.primary),
            strokeWidth = 2.dp,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.book_other_works_loading),
            color = colorResource(R.color.tv_text_summary),
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun BookInfoOtherWorksMessage(text: String) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        color = colorResource(R.color.tv_text_summary),
        fontSize = 13.sp,
    )
}

@Composable
private fun BookInfoBottomActions(
    state: BookInfoUiState,
    onEvent: (BookInfoUiEvent) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 16.dp,
) {
    val surfaceVariant = NgActionBarButtonSurfaceVariant.LIGHT_GLASS
    val secondarySurfaceVariant = if (NgTheme.snapshot.isDark) {
        NgActionBarButtonSurfaceVariant.THEMED_HIGH_CONTRAST
    } else {
        surfaceVariant
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(58.dp)
            .padding(horizontal = horizontalPadding, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NgActionBarButton(
            text = stringResource(if (state.inBookshelf) R.string.delete else R.string.bookshelf),
            icon = ImageVector.vectorResource(
                if (state.inBookshelf) R.drawable.ic_book_info_delete else R.drawable.ic_add,
            ),
            onClick = { onEvent(BookInfoUiEvent.Shelf) },
            modifier = Modifier.weight(1f),
            surfaceVariant = secondarySurfaceVariant,
        )
        if (state.showListen) {
            NgActionBarButton(
                text = stringResource(R.string.book_info_listen),
                icon = ImageVector.vectorResource(R.drawable.ic_tts_headphones),
                onClick = { onEvent(BookInfoUiEvent.Listen) },
                modifier = Modifier.weight(1f),
                surfaceVariant = secondarySurfaceVariant,
            )
        }
        NgActionBarButton(
            text = stringResource(
                if (state.primaryActionIsPlay) R.string.book_info_play else R.string.reading,
            ),
            icon = ImageVector.vectorResource(
                if (state.primaryActionIsPlay) {
                    R.drawable.ic_play_circle_outline_24dp
                } else {
                    R.drawable.ic_book_info_read
                },
            ),
            onClick = { onEvent(BookInfoUiEvent.Read) },
            modifier = Modifier.weight(1.18f),
            variant = NgButtonVariant.PRIMARY_LIGHT_CONTENT,
            surfaceVariant = surfaceVariant,
        )
    }
}

@Composable
private fun BookInfoCard(
    modifier: Modifier = Modifier.fillMaxWidth(),
    contentPadding: androidx.compose.foundation.layout.PaddingValues =
        androidx.compose.foundation.layout.PaddingValues(0.dp),
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    NgGlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(NgTheme.shapes.smallDp.dp),
        style = NgGlassDefaults.bookDetailStyle(),
        role = NgMaterialRole.CONTENT,
        liquidCornerRadius = NgTheme.shapes.smallDp.dp,
        contentPadding = contentPadding,
        content = content,
    )
}

@Composable
private fun BookInfoDeleteDialog(
    state: BookInfoUiState,
    onEvent: (BookInfoUiEvent) -> Unit,
) {
    Dialog(
        onDismissRequest = { onEvent(BookInfoUiEvent.DeleteDialogDismiss) },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        NgDialog(
            title = stringResource(R.string.draw),
            modifier = Modifier.padding(horizontal = 24.dp),
            variant = NgDialogVariant.COMPACT_CONFIRMATION,
            actions = {
                NgButton(
                    onClick = { onEvent(BookInfoUiEvent.DeleteDialogDismiss) },
                    modifier = Modifier.width(92.dp).height(42.dp),
                    variant = NgButtonVariant.OUTLINE,
                ) {
                    Text(stringResource(R.string.cancel), fontSize = 14.sp)
                }
                NgButton(
                    onClick = { onEvent(BookInfoUiEvent.DeleteConfirm) },
                    modifier = Modifier.width(92.dp).height(42.dp),
                    variant = NgButtonVariant.DANGER,
                ) {
                    Text(stringResource(R.string.delete), color = Color.White, fontSize = 14.sp)
                }
            },
        ) {
            Text(
                text = stringResource(R.string.sure_del),
                color = colorResource(R.color.primaryText),
                fontSize = 15.sp,
                lineHeight = 21.sp,
            )
            if (state.book?.isLocal == true) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onEvent(BookInfoUiEvent.DeleteOriginalChange(!state.deleteOriginal))
                        }
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = state.deleteOriginal,
                        onCheckedChange = {
                            onEvent(BookInfoUiEvent.DeleteOriginalChange(it))
                        },
                    )
                    Text(
                        text = stringResource(R.string.delete_book_file),
                        color = colorResource(R.color.primaryText),
                        fontSize = 14.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun BookInfoFileDialog(
    state: BookInfoFileDialogState,
    onEvent: (BookInfoUiEvent) -> Unit,
) {
    if (state is BookInfoFileDialogState.UnsupportedFile) {
        BookInfoUnsupportedFileDialog(state = state, onEvent = onEvent)
        return
    }
    val titleRes = when (state) {
        is BookInfoFileDialogState.WebFiles -> R.string.download_and_import_file
        is BookInfoFileDialogState.ArchiveFiles -> R.string.import_select_book
        is BookInfoFileDialogState.UnsupportedFile -> return
    }
    Dialog(
        onDismissRequest = { onEvent(BookInfoUiEvent.FileDialogDismiss) },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        NgDialog(
            title = stringResource(titleRes),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .heightIn(max = 620.dp),
            variant = NgDialogVariant.LONG_CONTENT,
            actions = {
                NgButton(
                    onClick = { onEvent(BookInfoUiEvent.FileDialogDismiss) },
                    modifier = Modifier.width(92.dp).height(42.dp),
                    variant = NgButtonVariant.OUTLINE,
                ) {
                    Text(stringResource(R.string.cancel), fontSize = 14.sp)
                }
            },
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
            ) {
                itemsIndexed(state.items) { index, label ->
                    Text(
                        text = label,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onEvent(BookInfoUiEvent.FileDialogItemClick(index))
                            }
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                        color = Color(NgTheme.colors.onSurface),
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (index != state.items.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.6.dp)
                                .background(
                                    Color(NgTheme.colors.outlineVariant).copy(alpha = 0.22f),
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookInfoUnsupportedFileDialog(
    state: BookInfoFileDialogState.UnsupportedFile,
    onEvent: (BookInfoUiEvent) -> Unit,
) {
    Dialog(
        onDismissRequest = { onEvent(BookInfoUiEvent.FileDialogDismiss) },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        NgDialog(
            title = stringResource(R.string.draw),
            modifier = Modifier.padding(horizontal = 24.dp),
            variant = NgDialogVariant.CONFIRMATION,
            actions = {
                NgButton(
                    onClick = { onEvent(BookInfoUiEvent.FileDialogDismiss) },
                    modifier = Modifier.width(92.dp).height(42.dp),
                    variant = NgButtonVariant.OUTLINE,
                ) {
                    Text(stringResource(R.string.cancel), fontSize = 14.sp)
                }
                NgButton(
                    onClick = { onEvent(BookInfoUiEvent.UnsupportedFileOpen) },
                    modifier = Modifier.width(92.dp).height(42.dp),
                    variant = NgButtonVariant.PRIMARY_LIGHT_CONTENT,
                ) {
                    Text(
                        stringResource(R.string.open_fun),
                        color = if (NgTheme.snapshot.isDark && !NgTheme.snapshot.isEInk) {
                            LocalContentColor.current
                        } else Color.White,
                        fontSize = 14.sp,
                    )
                }
            },
        ) {
            Text(
                text = stringResource(R.string.file_not_supported, state.fileName),
                color = Color(NgTheme.colors.onSurfaceVariant),
                fontSize = 15.sp,
                lineHeight = 21.sp,
            )
        }
    }
}

private const val MENU_SOURCE_AND_LINKS = 0x7382
private const val MENU_DATA_AND_DIAGNOSTICS = 0x7383
