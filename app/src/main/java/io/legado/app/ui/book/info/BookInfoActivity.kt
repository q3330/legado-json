package io.legado.app.ui.book.info

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ViewGroup
import io.legado.app.ui.widget.text.ScrollTextView
import android.view.textclassifier.TextClassifier
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import com.google.gson.JsonObject
import io.legado.app.R
import io.legado.app.ui.design.theme.NgInterfaceFontMarkwonPlugin
import io.legado.app.base.ComposeActivityBinding
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.BaseSource
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookCharacter
import io.legado.app.data.entities.BookCharacterProfile
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.SearchBook
import io.legado.app.help.GlideImageGetter
import io.legado.app.help.TextViewTagHandler
import io.legado.app.help.source.webCacheObject
import io.legado.app.help.http.BookSourceCookieStore
import io.legado.app.help.ai.AgentModeEntryContext
import io.legado.app.help.ai.AiSkillRegistry
import io.legado.app.help.book.addType
import io.legado.app.help.book.getRemoteUrl
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isImage
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.MangaChapterCacheTracker
import io.legado.app.help.book.menuCapabilities
import io.legado.app.help.book.isVideo
import io.legado.app.help.book.isWebFile
import io.legado.app.help.book.removeType
import io.legado.app.help.book.supportsReadAloud
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.gsyVideo.VideoBookExporter
import io.legado.app.help.gsyVideo.VideoDownloadCache
import io.legado.app.help.translate.BookTitleTranslator
import io.legado.app.help.translate.TranslateConfig
import io.legado.app.help.translate.TranslateHistoryStore
import io.legado.app.help.webView.PooledWebView
import io.legado.app.help.webView.WebJsExtensions
import io.legado.app.help.webView.WebJsExtensions.Companion.getInjectionString
import io.legado.app.help.webView.WebJsExtensions.Companion.nameCache
import io.legado.app.help.webView.WebJsExtensions.Companion.nameJava
import io.legado.app.help.webView.WebJsExtensions.Companion.nameSource
import io.legado.app.help.webView.WebViewPool
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.CacheBook
import io.legado.app.model.ReadBook
import io.legado.app.model.SourceCallBack
import io.legado.app.model.remote.RemoteBookWebDav
import io.legado.app.model.remote.WebDavBookLocation
import io.legado.app.model.remote.webDavBookManager
import io.legado.app.ui.book.import.remote.RemoteBookActivity
import kotlinx.coroutines.CancellationException
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.about.NetworkLogDialog
import io.legado.app.ui.book.audio.AudioPlayActivity
import io.legado.app.ui.book.changecover.ChangeCoverDialog
import io.legado.app.ui.book.character.BookCharacterActivity
import io.legado.app.ui.book.character.BookCharacterLabels
import io.legado.app.ui.book.changesource.ChangeBookSourceDialog
import io.legado.app.ui.book.changesource.ChangeBookSourceDrawer
import io.legado.app.ui.book.info.edit.BookInfoEditActivity
import io.legado.app.ui.book.manga.ReadMangaActivity
import io.legado.app.ui.config.translate.TranslateConfigActivity
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.read.ReadBookActivity.Companion.RESULT_DELETED
import io.legado.app.ui.book.read.aloud.ReadAloudLauncher
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.association.OnLineImportActivity
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.config.AiChatActivity
import io.legado.app.ui.design.theme.NgAppTheme
import io.legado.app.utils.SelectDirectoryContract
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.main.bookshelf.BookshelfBookGroupSheet
import io.legado.app.ui.video.VideoPlayerActivity
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.ui.widget.dialog.WaitDialog
import io.legado.app.utils.ConvertUtils
import io.legado.app.utils.FileDoc
import io.legado.app.utils.GSON
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.dpToPx
import io.legado.app.utils.longSnackbar
import io.legado.app.utils.longToastOnUi
import io.legado.app.utils.observeEvent
import io.legado.app.utils.openFileUri
import io.legado.app.utils.openUrl
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setHtml
import io.legado.app.utils.setMarkdown
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import io.noties.markwon.Markwon
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.html.HtmlPlugin
import io.noties.markwon.image.glide.GlideImagesPlugin
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BookInfoActivity :
    VMBaseActivity<ComposeActivityBinding, BookInfoViewModel>(),
    ChangeBookSourceDialog.CallBack,
    ChangeCoverDialog.CallBack {

    private val tocActivityResult = registerForActivityResult(TocActivityResult()) {
        it?.let {
            viewModel.getBook(false)?.let { book ->
                lifecycleScope.launch {
                    val updatedBook = withContext(IO) {
                        val latestBook = appDb.bookDao.getBook(book.bookUrl)
                            ?: return@withContext null
                        val durChapterIndex = it[0] as Int
                        val durChapterPos = it[1] as Int
                        val durVolumeIndex = it[3] as Int
                        val chapterInVolumeIndex = it[4] as Int
                        latestBook.durChapterIndex = durChapterIndex
                        latestBook.durChapterPos = durChapterPos
                        latestBook.durVolumeIndex = durVolumeIndex
                        latestBook.chapterInVolumeIndex = chapterInVolumeIndex
                        appDb.bookDao.update(latestBook)
                        latestBook
                    } ?: return@launch
                    if (viewModel.getBook(false)?.bookUrl != book.bookUrl) return@launch
                    chapterChanged = it[2] as Boolean
                    viewModel.updateDisplayedBook(updatedBook)
                    startReadActivity(updatedBook, it.getOrNull(5) as? Long ?: -1L)
                }
            }
        }
    }
    private var pendingVideoCacheAfterSelectDir = false
    private var pendingSelectedVideoChapters: List<BookChapter>? = null
    private val localBookTreeSelect = registerForActivityResult(SelectDirectoryContract()) {
        it.uri?.let { treeUri ->
            AppConfig.defaultBookTreeUri = treeUri.toString()
            if (pendingVideoCacheAfterSelectDir) {
                pendingVideoCacheAfterSelectDir = false
                val selected = pendingSelectedVideoChapters
                pendingSelectedVideoChapters = null
                viewModel.getBook(false)?.takeIf { b -> b.isVideo && !b.isLocal }?.let { videoBook ->
                    if (!selected.isNullOrEmpty()) {
                        enqueueVideoChapters(videoBook, selected)
                    } else {
                        startCacheVideoBook(videoBook)
                    }
                }
            }
        } ?: run {
            pendingVideoCacheAfterSelectDir = false
            pendingSelectedVideoChapters = null
        }
    }
    private val readBookResult = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.upBook(intent)
        when (it.resultCode) {
            RESULT_OK -> {
                viewModel.inBookshelf = true
                updateInBookshelfState()
            }

            RESULT_DELETED -> {
                setResult(RESULT_OK)
                finish()
            }
        }
    }
    private val infoEditResult = registerForActivityResult(
        StartActivityContract(BookInfoEditActivity::class.java)
    ) {
        if (it.resultCode == RESULT_OK) {
            viewModel.upEditBook()
        }
    }
    private val editSourceResult = registerForActivityResult(
        StartActivityContract(BookSourceEditActivity::class.java)
    ) {
        if (it.resultCode == RESULT_CANCELED) {
            return@registerForActivityResult
        }
        book?.let { book ->
            viewModel.bookSource = appDb.bookSourceDao.getBookSource(book.origin)?.also { source ->
                viewModel.hasCustomBtn = source.customButton
            }
            viewModel.refreshBook(book)
        }
    }
    private var chapterChanged = false
    private val cloudBookResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.initData(intent)
    }
    private val waitDialog by lazy { WaitDialog(this) }
    private var characterPreviewJob: Job? = null
    private var otherWorksRawBooks = emptyList<SearchBook>()
    private var otherWorksGroupCounts = emptyMap<String, Int>()
    private var otherWorksGroupPrimaryBookUrls = emptyMap<String, String>()
    private val expandedOtherWorksKeys = linkedSetOf<String>()
    private val otherWorksTranslatedNames = hashMapOf<String, String>()
    private var otherWorksTranslateJob: Job? = null
    private var bookHeaderTranslateJob: Job? = null
    private val book get() = viewModel.getBook(false)

    override val binding by viewBinding(ComposeActivityBinding::inflate)
    override val viewModel by viewModels<BookInfoViewModel>()
    override val bindNgToolbarMenu: Boolean = false
    private var uiState by mutableStateOf(
        BookInfoUiState(
            tocText = "",
            deleteAlertEnabled = LocalConfig.bookInfoDeleteAlert,
            largeCoverLayout = AppConfig.bookInfoLargeCoverLayout,
            inlineCatalogListStyle = AppConfig.bookInfoInlineCatalogListStyle,
        ),
        referentialEqualityPolicy(),
    )
    internal val bookInfoSettingsState: BookInfoUiState
        get() = uiState
    internal val bookInfoSettingsSourceKey: String?
        get() = viewModel.bookSource?.getKey()
    private var pendingWebFileSuccess: ((Book) -> Unit)? = null
    private var pendingArchiveUri: Uri? = null
    private var pendingUnsupportedWebFile: BookInfoViewModel.WebFile? = null
    private var initIntroView = false
    private var cacheProgressJob: Job? = null
    private var probeChaptersJob: Job? = null
    private val attemptedProbeUrls = HashSet<String>()
    private val introContainer by lazy {
        FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }
    }
    private val introTextView by lazy {
        initIntroView = true
        val inflater = LayoutInflater.from(this)
        val view = inflater.inflate(R.layout.view_book_intro, introContainer, false) as ScrollTextView
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            view.revealOnFocusHint = false
        }
        view
    }

    private var pooledWebView: PooledWebView? = null
    private var webIntroSourceUrl: String? = null
    private var webIntroLoadGeneration = 0

    private val imgAvailableWidth: Int
        get() {
        val textView = introTextView
        val measured = textView.width - textView.paddingLeft - textView.paddingRight - 8.dpToPx()
        return measured.takeIf { it > 0 }
            ?: (resources.displayMetrics.widthPixels - 64.dpToPx()).coerceAtLeast(1)
        }
    private var initGetter = false
    private val glideImageGetter by lazy {
        initGetter = true
        GlideImageGetter(
            this,
            introTextView,
            lifecycle,
            imgAvailableWidth,
            viewModel.bookSource?.bookSourceUrl
        )
    }

    private val textViewTagHandler by lazy {
        TextViewTagHandler(object : TextViewTagHandler.OnButtonClickListener {
            override fun onButtonClick(name: String, click: String) {
                viewModel.onButtonClick(this@BookInfoActivity, "info button $name" , click)
            }
        })
    }

    @SuppressLint("PrivateResource")
    override fun onActivityCreated(savedInstanceState: Bundle?) {
        uiState = uiState.copy(
            tocText = getString(R.string.toc_s, getString(R.string.loading)),
            autoLoadOtherWorks = getPrefBoolean(PreferKey.autoLoadBookOtherWorks),
        )
        binding.composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        binding.composeView.setContent {
            NgAppTheme {
                BookInfoScreen(
                    state = uiState,
                    introView = introContainer,
                    onEvent = ::handleUiEvent,
                )
            }
        }
        var displayedBook: Book? = null
        viewModel.bookInfo.observe(this) { snapshot ->
            if (displayedBook !== snapshot.book) {
                displayedBook = snapshot.book
                showBook(snapshot.book)
            }
            snapshot.chapters?.let { upLoading(false, it) }
            upCacheProgress(snapshot)
        }
        viewModel.otherWorksData.observe(this) { showOtherWorks(it) }
        viewModel.otherWorksLoadingData.observe(this) {
            uiState = uiState.copy(otherWorksLoading = it)
        }
        viewModel.bookshelfChanged.observe(this) {
            updateOtherWorksUiItems()
        }
        viewModel.waitDialogData.observe(this) { upWaitDialogStatus(it) }
        lifecycleScope.launch {
            VideoBookExporter.statesFlow.collect { map ->
                val cur = viewModel.getBook(false) ?: return@collect
                if (!cur.isVideo || cur.isLocal) return@collect
                val prog = map[cur.bookUrl] ?: return@collect
                uiState = uiState.copy(
                    showCache = true,
                    inlineQueuedUrls = prog.queuedUrls,
                    inlineDownloadingUrls = setOfNotNull(prog.activeUrl),
                    cache = BookInfoCacheUiState(
                        cached = prog.completedEpisodes,
                        total = prog.totalEpisodes,
                        enabled = prog.totalEpisodes > 0 || prog.running,
                        customLabel = if (prog.running || !prog.error.isNullOrBlank()) prog.statusLabel() else null,
                        customFraction = if (prog.running) prog.fraction else null,
                        running = prog.running,
                    ),
                )
                if (!prog.running) {
                    upCacheProgress()
                }
            }
        }
        lifecycleScope.launch {
            MangaChapterCacheTracker.states.collect { states ->
                val cur = viewModel.getBook(false) ?: return@collect
                if (!cur.isImage) return@collect
                val chapters = uiState.inlineChapters.ifEmpty { viewModel.currentChapterList(cur).orEmpty() }
                if (chapters.isEmpty()) return@collect
                val updatedMeta = uiState.inlineChapterMeta.toMutableMap()
                var changed = false
                for (ch in chapters) {
                    val prog = states[MangaChapterCacheTracker.key(cur.bookUrl, ch.index)] ?: continue
                    if (prog.total <= 0) continue
                    val label = if (prog.downloading) "${prog.cached}/${prog.total}张" else "${prog.total}张"
                    if (updatedMeta[ch.url] != label) {
                        updatedMeta[ch.url] = label
                        changed = true
                    }
                }
                if (changed) {
                    uiState = uiState.copy(inlineChapterMeta = updatedMeta)
                }
            }
        }
        lifecycleScope.launch {
            VideoDownloadCache.downloadStates.collect {
                val cur = viewModel.getBook(false) ?: return@collect
                if (cur.isVideo && !cur.isLocal) {
                    upCacheProgress()
                }
            }
        }
        viewModel.initData(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        uiState = uiState.copy(scrollResetToken = uiState.scrollResetToken + 1)
        viewModel.initData(intent)
    }

    override fun onResume() {
        super.onResume()
        val current = viewModel.getBook(false) ?: return
        applyBookHistoryTranslations(current)
        showBookIntro(current)
        updateOtherWorksUiItems()
    }

    private fun handleUiEvent(event: BookInfoUiEvent) {
        when (event) {
            BookInfoUiEvent.Back -> onBackPressedDispatcher.onBackPressed()
            BookInfoUiEvent.Refresh -> refreshBook()
            BookInfoUiEvent.CustomButton -> clickCustomButton()
            BookInfoUiEvent.TranslateClick -> {
                translateBookInfoOnce()
            }
            BookInfoUiEvent.OpenBookWebDialog -> {
                val url = uiState.bookWebUrl
                if (url != null) {
                    uiState = uiState.copy(
                        webBrowserDialogUrl = url,
                        webBrowserDialogSource = viewModel.bookSource,
                    )
                }
            }
            is BookInfoUiEvent.OpenBookUrlExternal -> {
                val url = event.url?.trim()?.takeIf {
                    it.startsWith("http://", true) || it.startsWith("https://", true)
                } ?: uiState.bookWebUrl
                if (url != null) {
                    openUrl(url)
                }
            }
            BookInfoUiEvent.DismissBookWebDialog -> {
                uiState = uiState.copy(
                    webBrowserDialogUrl = null,
                    webBrowserDialogSource = null,
                )
            }
            is BookInfoUiEvent.Menu -> handleBookInfoMenuAction(event.action)
            BookInfoUiEvent.CoverClick -> changeCover()
            BookInfoUiEvent.CoverLongClick -> showCoverPreview()
            BookInfoUiEvent.NameClick -> clickBookName(false)
            BookInfoUiEvent.NameLongClick -> clickBookName(true)
            BookInfoUiEvent.AuthorClick -> clickAuthor(false)
            BookInfoUiEvent.AuthorLongClick -> clickAuthor(true)
            is BookInfoUiEvent.TagClick -> clickTag(event.tag, false)
            is BookInfoUiEvent.TagLongClick -> clickTag(event.tag, true)
            BookInfoUiEvent.OriginClick -> editCurrentSource()
            BookInfoUiEvent.OriginalNameClick -> viewModel.getBook(false)?.name?.let { name ->
                sendToClip(name)
            }
            BookInfoUiEvent.ChangeSource -> changeSource()
            BookInfoUiEvent.ChangeGroup -> changeGroup()
            BookInfoUiEvent.OpenToc -> openChapterListFromUi()
            BookInfoUiEvent.RefreshToc -> refreshToc()
            BookInfoUiEvent.ToggleInlineCatalogStyle -> {
                val listStyle = !uiState.inlineCatalogListStyle
                AppConfig.bookInfoInlineCatalogListStyle = listStyle
                uiState = uiState.copy(inlineCatalogListStyle = listStyle)
            }
            is BookInfoUiEvent.OpenChapter -> openChapterDirect(
                event.chapter,
                event.volumeIndex,
                event.episodeIndex,
            )
            BookInfoUiEvent.CacheBook -> viewModel.getBook()?.let(::startCacheBook)
            is BookInfoUiEvent.EnqueueSelectedChapters -> {
                viewModel.getBook()?.let { current ->
                    enqueueSelectedChapters(current, event.chapters)
                }
            }
            BookInfoUiEvent.StopCacheDownload -> {
                viewModel.getBook(false)?.let(::stopCacheDownload)
            }
            is BookInfoUiEvent.RequestProbeChapters -> {
                requestProbeVisibleChapters(event.chapters)
            }
            BookInfoUiEvent.CharacterAi -> viewModel.getBook()?.let(::openCharacterCardAiAssistant)
            BookInfoUiEvent.OpenCharacters -> viewModel.getBook()?.let { current ->
                openCharacterActivity(
                    current,
                    BookCharacterProfile.workKey(current.name, current.author),
                )
            }
            BookInfoUiEvent.RefreshOtherWorks -> viewModel.searchOtherWorks()
            is BookInfoUiEvent.OpenOtherWork -> showBookInfo(
                event.book.name,
                event.book.author,
                event.book.bookUrl,
            )
            is BookInfoUiEvent.ExpandOtherWork -> showAllSources(event.book)
            BookInfoUiEvent.Shelf -> clickShelf()
            BookInfoUiEvent.Listen -> clickListen()
            BookInfoUiEvent.Read -> clickRead()
            BookInfoUiEvent.DeleteDialogDismiss -> {
                uiState = uiState.copy(deleteDialogVisible = false)
            }
            is BookInfoUiEvent.DeleteOriginalChange -> {
                uiState = uiState.copy(deleteOriginal = event.checked)
            }
            BookInfoUiEvent.DeleteConfirm -> confirmDeleteBook()
            BookInfoUiEvent.FileDialogDismiss -> dismissFileDialog()
            is BookInfoUiEvent.FileDialogItemClick -> selectFileDialogItem(event.index)
            BookInfoUiEvent.UnsupportedFileOpen -> openUnsupportedWebFile()
        }
    }

    private fun handleBookInfoMenuAction(action: BookInfoMenuAction) {
        when (action) {
            BookInfoMenuAction.Settings -> showBookInfoSettings()
            BookInfoMenuAction.Edit -> viewModel.getBook()?.let {
                infoEditResult.launch { putExtra("bookUrl", it.bookUrl) }
            }
            BookInfoMenuAction.Refresh -> refreshBook()
            BookInfoMenuAction.Share -> shareBook()
            BookInfoMenuAction.Upload -> uploadBookFromMenu()
            BookInfoMenuAction.Login -> viewModel.bookSource?.let {
                startActivity<SourceLoginActivity> {
                    putExtra("type", "bookSource")
                    putExtra("key", it.bookSourceUrl)
                    putExtra("bookUrl", book?.bookUrl)
                }
            }
            BookInfoMenuAction.Top -> viewModel.topBook()
            BookInfoMenuAction.SetSourceVariable -> showBookInfoSettings(BookInfoVariableKind.Source)
            BookInfoMenuAction.SetBookVariable -> showBookInfoSettings(BookInfoVariableKind.Book)
            BookInfoMenuAction.CopyBookUrl -> copyBookUrl()
            BookInfoMenuAction.CopyTocUrl -> copyTocUrl()
            BookInfoMenuAction.CanUpdate -> toggleCanUpdate()
            BookInfoMenuAction.SplitLongChapter -> toggleSplitLongChapter()
            BookInfoMenuAction.DeleteAlert -> {
                LocalConfig.bookInfoDeleteAlert = !LocalConfig.bookInfoDeleteAlert
                uiState = uiState.copy(deleteAlertEnabled = LocalConfig.bookInfoDeleteAlert)
            }
            BookInfoMenuAction.ClearCache -> viewModel.getBook()?.let {
                if (!uiState.hasClearableCache) return@let
                SourceCallBack.callBackBtn(
                    this,
                    SourceCallBack.CLICK_CLEAR_CACHE,
                    viewModel.bookSource,
                    it,
                    null,
                ) { viewModel.clearCache(it) }
            }
            BookInfoMenuAction.Log -> showDialogFragment<AppLogDialog>()
            BookInfoMenuAction.NetworkLog -> showDialogFragment<NetworkLogDialog>()
            BookInfoMenuAction.AutoLoadOtherWorks -> {
                val enabled = !uiState.autoLoadOtherWorks
                putPrefBoolean(PreferKey.autoLoadBookOtherWorks, enabled)
                uiState = uiState.copy(autoLoadOtherWorks = enabled)
                viewModel.setAutoLoadOtherWorks(enabled)
            }
            BookInfoMenuAction.LargeCoverLayout -> {
                val enabled = !uiState.largeCoverLayout
                AppConfig.bookInfoLargeCoverLayout = enabled
                uiState = uiState.copy(largeCoverLayout = enabled)
            }
        }
    }

    internal fun onBookInfoSettingsAction(bookUrl: String, action: BookInfoMenuAction) {
        if (viewModel.getBook(false)?.bookUrl == bookUrl) {
            handleBookInfoMenuAction(action)
        }
    }

    private fun showBookInfoSettings(initialVariable: BookInfoVariableKind? = null) {
        val current = viewModel.getBook(false) ?: return
        if (supportFragmentManager.findFragmentByTag(BookInfoSettingsDialog.TAG) != null) return
        showDialogFragment<BookInfoSettingsDialog> {
            putString(BookInfoSettingsDialog.ARG_BOOK_URL, current.bookUrl)
            putString(BookInfoSettingsDialog.ARG_INITIAL_VARIABLE, initialVariable?.name)
        }
    }

    private fun clickCustomButton() {
        if (!viewModel.hasCustomBtn) return
        viewModel.getBook()?.let { current ->
            SourceCallBack.callBackBtn(
                this,
                SourceCallBack.CLICK_CUSTOM_BUTTON,
                viewModel.bookSource,
                current,
                null,
            )
        }
    }

    private fun shareBook() {
        viewModel.getBook()?.let { current ->
            val bookJson = GSON.toJson(current)
            val shareStr = "${current.bookUrl}#$bookJson"
            SourceCallBack.callBackBtn(
                this,
                SourceCallBack.CLICK_SHARE_BOOK,
                viewModel.bookSource,
                current,
                null,
                result = shareStr,
            ) {
                val intent = Intent(Intent.ACTION_SEND)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                intent.putExtra(Intent.EXTRA_TEXT, shareStr)
                intent.type = "text/plain"
                startActivity(Intent.createChooser(intent, current.name))
            }
        }
    }

    private fun copyBookUrl() {
        viewModel.getBook()?.let { current ->
            SourceCallBack.callBackBtn(
                this,
                SourceCallBack.CLICK_COPY_BOOK_URL,
                viewModel.bookSource,
                current,
                null,
                result = current.bookUrl,
            ) { sendToClip(current.bookUrl) }
        }
    }

    private fun copyTocUrl() {
        viewModel.getBook()?.let { current ->
            SourceCallBack.callBackBtn(
                this,
                SourceCallBack.CLICK_COPY_TOC_URL,
                viewModel.bookSource,
                current,
                null,
                result = current.tocUrl,
            ) { sendToClip(current.tocUrl) }
        }
    }

    private fun toggleCanUpdate() {
        viewModel.getBook()?.let { current ->
            current.canUpdate = !current.canUpdate
            if (viewModel.inBookshelf) {
                if (!current.canUpdate) current.removeType(BookType.updateError)
                viewModel.saveBook(current)
            }
            updateBookSnapshot(current)
        }
    }

    private fun toggleSplitLongChapter() {
        upLoading(true)
        viewModel.getBook()?.let { current ->
            val enabled = !current.getSplitLongChapter()
            current.setSplitLongChapter(enabled)
            updateBookSnapshot(current)
            viewModel.loadBookInfo(current, false)
            if (!enabled) longToastOnUi(R.string.need_more_time_load_content)
        }
    }

    private fun uploadBookFromMenu() {
        viewModel.getBook()?.let { current ->
            current.getRemoteUrl()?.let {
                alert(R.string.draw, R.string.sure_upload) {
                    okButton { upLoadBook(current) }
                    cancelButton()
                }
            } ?: upLoadBook(current)
        }
    }

    override fun observeLiveBus() {
        viewModel.actionLive.observe(this) {
            when (it) {
                "selectBooksDir" -> localBookTreeSelect.launch(null)
            }
        }

        observeEvent<Boolean>(EventBus.REFRESH_BOOK_INFO) { //书源js函数触发刷新
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                refreshBook()
            }
        }

        observeEvent<Boolean>(EventBus.REFRESH_BOOK_TOC) { //书源js函数触发刷新
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                refreshToc()
            }
        }

        observeEvent<Pair<Book, BookChapter>>(EventBus.SAVE_CONTENT) { (eventBook, _) ->
            if (eventBook.bookUrl == viewModel.getBook(false)?.bookUrl) {
                upCacheProgress()
            }
        }

        observeEvent<String>(EventBus.UP_DOWNLOAD) { bookUrl ->
            if (bookUrl.isEmpty() || bookUrl == viewModel.getBook(false)?.bookUrl) {
                upCacheProgress()
            }
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (initIntroView && ev.action == MotionEvent.ACTION_DOWN) {
            currentFocus?.let {
                if (it === introTextView && introTextView.hasSelection()) {
                    it.clearFocus()
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun refreshBook() {
        viewModel.getBook()?.let { current ->
            val location = try { WebDavBookLocation.fromBook(current) }
                catch (error: Exception) { toastOnUi(error.localizedMessage); return }
            if (location != null) {
                intent.putExtra("name", current.name).putExtra("author", current.author)
                cloudBookResult.launch(RemoteBookActivity.createIntent(this, location, checkUpdate = true))
            } else {
                if (uiState.inlineChapters.isEmpty()) {
                    upLoading(true)
                }
                viewModel.refreshBook(current)
            }
        }
    }

    private fun refreshToc() {
        if (uiState.inlineChapters.isEmpty()) {
            upLoading(true)
        }
        viewModel.getBook()?.let {
            viewModel.loadChapter(it, true, isFromBookInfo = true)
        }
    }

    private fun upLoadBook(
        book: Book,
        bookWebDav: RemoteBookWebDav? = null,
    ) {
        lifecycleScope.launch {
            waitDialog.setText("上传中.....")
            waitDialog.show()
            try {
                val location = WebDavBookLocation.fromBook(book)
                val dav = bookWebDav ?: webDavBookManager(location?.serverId)
                dav.upload(book)
                //更新书籍最后更新时间,使之比远程书籍的时间新
                book.lastCheckTime = System.currentTimeMillis()
                viewModel.saveBook(book)
                WebDavBookLocation.fromBook(book)?.let { uploaded ->
                    binding.root.longSnackbar(getString(R.string.export_upload_success),
                        getString(R.string.webdav_view_cloud)) { RemoteBookActivity.open(this@BookInfoActivity, uploaded) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toastOnUi(e.localizedMessage)
            } finally {
                waitDialog.dismiss()
            }
        }
    }

    private fun showBook(book: Book) {
        updateBookSnapshot(book)
        showBookIntro(book)
        upKinds(book)
        upGroup(book)
        observeCharacterPreview(book)
        viewModel.prepareOtherWorks(book, uiState.autoLoadOtherWorks)
    }

    private fun updateBookSnapshot(book: Book) {
        val bookChanged = uiState.book?.bookUrl != book.bookUrl
        if (bookChanged) {
            bookHeaderTranslateJob?.cancel()
            otherWorksTranslateJob?.cancel()
            probeChaptersJob?.cancel()
            attemptedProbeUrls.clear()
            otherWorksRawBooks = emptyList()
            otherWorksGroupCounts = emptyMap()
            otherWorksGroupPrimaryBookUrls = emptyMap()
            expandedOtherWorksKeys.clear()
            uiState = uiState.copy(isTranslating = false)
        }
        val resolvedBookName = BookTitleTranslator.resolveBookDisplayName(book.bookUrl, book.name)
            .takeIf { it != book.name }
        val showInlineCatalog = !book.isWebFile
        uiState = uiState.copy(
            book = book.copy(),
            displayBookName = resolvedBookName,
            originalNameText = resolvedBookName?.let { getString(R.string.book_original_name_show, book.name) },
            tocText = if (bookChanged) getString(R.string.toc_s, getString(R.string.loading)) else uiState.tocText,
            originText = getString(R.string.origin_show, book.originName),
            latestText = formatLatestText(book),
            inBookshelf = viewModel.inBookshelf,
            hasCustomButton = viewModel.hasCustomBtn,
            sourceAvailable = viewModel.bookSource != null,
            loginAvailable = !viewModel.bookSource?.loginUrl.isNullOrBlank(),
            showToc = !book.isWebFile,
            showCache = book.menuCapabilities.showCache || (book.isVideo && !book.isLocal),
            hasClearableCache = if (bookChanged) false else uiState.hasClearableCache,
            cache = if (bookChanged) BookInfoCacheUiState() else uiState.cache.copy(
                enabled = (book.menuCapabilities.download || (book.isVideo && !book.isLocal)) && uiState.cache.total > 0,
            ),
            showListen = book.supportsReadAloud,
            primaryActionIsPlay = book.isAudio || book.isVideo,
            otherWorksVisible = !book.isLocal && book.getRealAuthor().isNotBlank(),
            tags = if (bookChanged) emptyList() else uiState.tags,
            charactersVisible = !bookChanged && book.menuCapabilities.textContent && uiState.charactersVisible,
            characters = if (bookChanged) emptyList() else uiState.characters,
            characterCount = if (bookChanged) 0 else uiState.characterCount,
            otherWorksState = if (bookChanged) {
                BookInfoOtherWorksState.Idle
            } else {
                uiState.otherWorksState
            },
            otherWorksLoading = if (bookChanged) false else uiState.otherWorksLoading,
            otherWorks = if (bookChanged) emptyList() else uiState.otherWorks,
            deleteAlertEnabled = LocalConfig.bookInfoDeleteAlert,
            inlineCatalogVisible = showInlineCatalog,
            inlineCatalogIsVideo = book.isVideo,
            inlineCatalogLoading = if (bookChanged && showInlineCatalog) true else if (!showInlineCatalog) false else uiState.inlineCatalogLoading,
            inlineCatalogError = if (bookChanged || !showInlineCatalog) false else uiState.inlineCatalogError,
            inlineChapters = if (bookChanged || !showInlineCatalog) emptyList() else uiState.inlineChapters,
            inlineChapterDisplayTitles = if (bookChanged || !showInlineCatalog) emptyMap() else uiState.inlineChapterDisplayTitles,
            inlineChapterMeta = if (bookChanged || !showInlineCatalog) emptyMap() else uiState.inlineChapterMeta,
            inlineCachedUrls = if (bookChanged || !showInlineCatalog) emptySet() else uiState.inlineCachedUrls,
            inlineQueuedUrls = if (bookChanged || !showInlineCatalog) emptySet() else uiState.inlineQueuedUrls,
            inlineDownloadingUrls = if (bookChanged || !showInlineCatalog) emptySet() else uiState.inlineDownloadingUrls,
        )
    }

    private fun resolveHistoryOrCachedTitle(bookUrl: String, raw: String?): String? {
        if (raw.isNullOrBlank()) return raw
        return TranslateHistoryStore.findOfflineChapterTitle(bookUrl, null, raw)
            ?: BookTitleTranslator.getCached(raw)
            ?: raw
    }

    private fun formatLatestText(book: Book): String {
        if (book.isWebFile) return getString(R.string.lasted_show, "下载中...")
        val display = resolveHistoryOrCachedTitle(book.bookUrl, book.latestChapterTitle)
        return getString(R.string.lasted_show, display)
    }

    private fun formatTocText(book: Book): String {
        val display = resolveHistoryOrCachedTitle(book.bookUrl, book.durChapterTitle)
        return getString(R.string.toc_s, display)
    }

    private fun buildInlineChapterDisplayTitles(
        bookUrl: String,
        chapters: List<BookChapter>,
    ): Map<String, String> {
        if (chapters.isEmpty()) return emptyMap()
        val map = HashMap<String, String>()
        for (chapter in chapters) {
            val raw = chapter.title
            if (raw.isBlank() || raw in map) continue
            val translated = resolveHistoryOrCachedTitle(bookUrl, raw)
            if (!translated.isNullOrBlank() && translated != raw) {
                map[raw] = translated
            }
        }
        return map
    }

    private fun applyBookHistoryTranslations(book: Book) {
        val chaptersLoaded = !viewModel.currentChapterList().isNullOrEmpty()
        val resolvedBookName = BookTitleTranslator.resolveBookDisplayName(book.bookUrl, book.name)
            .takeIf { it != book.name }
        uiState = uiState.copy(
            displayBookName = resolvedBookName,
            originalNameText = resolvedBookName?.let { getString(R.string.book_original_name_show, book.name) },
            latestText = formatLatestText(book),
            tocText = if (chaptersLoaded) formatTocText(book) else uiState.tocText,
            inlineChapterDisplayTitles = if (uiState.inlineCatalogVisible && uiState.inlineChapters.isNotEmpty()) {
                buildInlineChapterDisplayTitles(book.bookUrl, uiState.inlineChapters)
            } else {
                uiState.inlineChapterDisplayTitles
            },
        )
    }

    private fun translateBookInfoOnce() {
        if (bookHeaderTranslateJob?.isActive == true) {
            bookHeaderTranslateJob?.cancel()
            bookHeaderTranslateJob = null
            uiState = uiState.copy(isTranslating = false)
            return
        }
        val current = viewModel.getBook(false) ?: return
        val targetBookUrl = current.bookUrl
        applyBookHistoryTranslations(current)
        showBookIntro(current)
        updateOtherWorksUiItems()

        val chaptersLoaded = !viewModel.currentChapterList().isNullOrEmpty()
        val originBookName = current.name
        val latestTitle = current.latestChapterTitle?.takeIf { !current.isWebFile && it.isNotBlank() }
        val tocTitle = if (chaptersLoaded) current.durChapterTitle?.takeIf { it.isNotBlank() } else null

        val bookNameToTranslate = originBookName.takeIf {
            BookTitleTranslator.resolveBookDisplayName(targetBookUrl, it) == it &&
                BookTitleTranslator.needsTranslation(it)
        }
        val tocTitlesToTranslate = buildList {
            if (latestTitle != null &&
                TranslateHistoryStore.findOfflineChapterTitle(targetBookUrl, null, latestTitle) == null &&
                BookTitleTranslator.getCached(latestTitle) == null &&
                BookTitleTranslator.needsTranslation(latestTitle)
            ) {
                add(latestTitle)
            }
            if (tocTitle != null &&
                TranslateHistoryStore.findOfflineChapterTitle(targetBookUrl, null, tocTitle) == null &&
                BookTitleTranslator.getCached(tocTitle) == null &&
                BookTitleTranslator.needsTranslation(tocTitle)
            ) {
                add(tocTitle)
            }
        }.distinct()

        val rawIntro = current.getDisplayIntro()?.trim().orEmpty()
        val introToTranslate = rawIntro.takeIf {
            TranslateConfig.translateIntro &&
                it.isNotBlank() &&
                !it.startsWith("<useweb>") &&
                !it.startsWith("<usehtml>") &&
                !it.startsWith("<md>") &&
                TranslateHistoryStore.findOfflineBookIntro(targetBookUrl, it) == null &&
                BookTitleTranslator.getCached(it) == null &&
                BookTitleTranslator.needsTranslation(it)
        }

        val otherWorksSnapshot = otherWorksRawBooks.toList()
        val otherWorksToTranslate = otherWorksSnapshot.map { it.name }.distinct().filter { name ->
            name !in otherWorksTranslatedNames &&
                BookTitleTranslator.getCached(name) == null &&
                BookTitleTranslator.needsTranslation(name)
        }

        if (bookNameToTranslate == null && introToTranslate == null && tocTitlesToTranslate.isEmpty() && otherWorksToTranslate.isEmpty()) {
            toastOnUi("当前书籍信息已全部翻译")
            return
        }

        uiState = uiState.copy(isTranslating = true)
        bookHeaderTranslateJob = lifecycleScope.launch {
            try {
                BookTitleTranslator.withTranslationSession {
                    // 1. 书名
                    if (bookNameToTranslate != null) {
                        val translatedName = withContext(IO) {
                            BookTitleTranslator.translateText(bookNameToTranslate)
                        }
                        if (!translatedName.isNullOrBlank()) {
                            TranslateHistoryStore.recordBookTitle(
                                bookKey = targetBookUrl,
                                originalTitle = originBookName,
                                translatedTitle = translatedName,
                            )
                            val latestBook = viewModel.getBook(false)
                            if (latestBook != null && latestBook.bookUrl == targetBookUrl) {
                                applyBookHistoryTranslations(latestBook)
                            }
                        }
                    }

                    // 2. 简介
                    if (introToTranslate != null) {
                        val translatedIntro = withContext(IO) {
                            BookTitleTranslator.translateText(introToTranslate)
                        }
                        if (!translatedIntro.isNullOrBlank()) {
                            val titleForRecord = BookTitleTranslator.resolveBookDisplayName(
                                targetBookUrl,
                                current.name,
                            ).takeIf { it != current.name }
                            TranslateHistoryStore.recordBookIntro(
                                bookKey = targetBookUrl,
                                originalTitle = current.name,
                                translatedTitle = titleForRecord,
                                originalIntro = introToTranslate,
                                translatedIntro = translatedIntro,
                            )
                            if (viewModel.getBook(false)?.bookUrl == targetBookUrl &&
                                uiState.introRenderMode == BookInfoIntroRenderMode.TEXT
                            ) {
                                introTextView.text = translatedIntro
                            }
                        }
                    }

                    // 3. 目录（最新章节/当前章节标题）
                    if (tocTitlesToTranslate.isNotEmpty()) {
                        for (titleItem in tocTitlesToTranslate) {
                            val translatedTitle = withContext(IO) {
                                BookTitleTranslator.translateText(titleItem)
                            }
                            if (!translatedTitle.isNullOrBlank()) {
                                val latestBook = viewModel.getBook(false)
                                if (latestBook != null && latestBook.bookUrl == targetBookUrl) {
                                    applyBookHistoryTranslations(latestBook)
                                }
                            }
                        }
                    }

                    // 4. 其他作品书名（按每批 4 本依次翻译）
                    if (otherWorksToTranslate.isNotEmpty()) {
                        otherWorksToTranslate.chunked(BookTitleTranslator.EXPLORE_TRANSLATE_BATCH_SIZE).forEach { batch ->
                            val translatedMap = withContext(IO) {
                                BookTitleTranslator.translateBatch(batch)
                            }
                            if (translatedMap.isNotEmpty()) {
                                otherWorksTranslatedNames.putAll(translatedMap)
                                otherWorksSnapshot.forEach { otherBook ->
                                    translatedMap[otherBook.name]?.let { tr ->
                                        TranslateHistoryStore.recordBookTitle(
                                            bookKey = otherBook.bookUrl,
                                            originalTitle = otherBook.name,
                                            translatedTitle = tr,
                                        )
                                    }
                                }
                                if (viewModel.getBook(false)?.bookUrl == targetBookUrl) {
                                    updateOtherWorksUiItems()
                                }
                            }
                        }
                    }
                }
            } finally {
                uiState = uiState.copy(isTranslating = false)
            }
        }
    }

    private fun updateInBookshelfState() {
        uiState = uiState.copy(inBookshelf = viewModel.inBookshelf)
    }

    private fun showOtherWorks(state: BookInfoViewModel.OtherWorksState) {
        when (state) {
            BookInfoViewModel.OtherWorksState.Idle -> {
                resetOtherWorksDisplay(BookInfoOtherWorksState.Idle)
            }

            BookInfoViewModel.OtherWorksState.Loading -> {
                resetOtherWorksDisplay(BookInfoOtherWorksState.Loading)
            }

            BookInfoViewModel.OtherWorksState.Empty -> {
                resetOtherWorksDisplay(BookInfoOtherWorksState.Empty)
            }

            is BookInfoViewModel.OtherWorksState.Success -> {
                updateOtherWorksDisplay(state.books)
            }

            is BookInfoViewModel.OtherWorksState.Error -> {
                resetOtherWorksDisplay(BookInfoOtherWorksState.Error(state.message))
            }
        }
    }

    private fun resetOtherWorksDisplay(state: BookInfoOtherWorksState) {
        otherWorksRawBooks = emptyList()
        otherWorksGroupCounts = emptyMap()
        otherWorksGroupPrimaryBookUrls = emptyMap()
        expandedOtherWorksKeys.clear()
        uiState = uiState.copy(otherWorksState = state, otherWorks = emptyList())
    }

    private fun updateOtherWorksDisplay(books: List<SearchBook>) {
        otherWorksRawBooks = books
        rebuildOtherWorksGroups()
        uiState = uiState.copy(otherWorksState = BookInfoOtherWorksState.Success)
        updateOtherWorksUiItems()
    }

    private fun rebuildOtherWorksGroups() {
        val groups = otherWorksRawBooks.groupBy(::otherWorksGroupKey)
        otherWorksGroupCounts = groups.mapValues { it.value.size }
        otherWorksGroupPrimaryBookUrls = groups.mapValues { it.value.first().bookUrl }
        expandedOtherWorksKeys.retainAll(groups.keys)
    }

    private fun buildOtherWorksItems(): List<SearchBook> {
        val items = arrayListOf<SearchBook>()
        otherWorksRawBooks.groupBy(::otherWorksGroupKey).forEach { (key, books) ->
            if (books.isEmpty()) {
                return@forEach
            }
            items.add(books.first())
            if (key in expandedOtherWorksKeys && books.size > 1) {
                items.addAll(books.drop(1))
            }
        }
        return items
    }

    private fun otherWorksGroupKey(book: SearchBook): String {
        return "${book.name.trim()}\n${book.author.trim()}"
    }

    private fun otherWorksGroupCount(book: SearchBook): Int {
        val key = otherWorksGroupKey(book)
        if (key in expandedOtherWorksKeys) {
            return 1
        }
        val primaryBookUrl = otherWorksGroupPrimaryBookUrls[key]
        return if (primaryBookUrl == book.bookUrl) {
            otherWorksGroupCounts[key] ?: 1
        } else {
            1
        }
    }

    private fun canExpandOtherWorks(book: SearchBook): Boolean {
        return (otherWorksGroupCounts[otherWorksGroupKey(book)] ?: 1) > 1
    }

    private fun updateOtherWorksUiItems() {
        val items = buildOtherWorksItems()
        uiState = uiState.copy(
            otherWorks = items.map { otherBook ->
                val resolved = otherWorksTranslatedNames[otherBook.name]
                    ?: BookTitleTranslator.resolveBookDisplayName(otherBook.bookUrl, otherBook.name)
                        .takeIf { it != otherBook.name }
                BookInfoOtherWorkUiItem(
                    book = otherBook,
                    inBookshelf = viewModel.isInBookShelf(otherBook),
                    originCount = otherWorksGroupCount(otherBook),
                    canExpand = canExpandOtherWorks(otherBook),
                    displayTitle = resolved,
                )
            },
        )
    }

    private fun observeCharacterPreview(book: Book) {
        characterPreviewJob?.cancel()
        if (!book.menuCapabilities.textContent) {
            uiState = uiState.copy(charactersVisible = false, characters = emptyList(), characterCount = 0)
            return
        }
        val workKey = BookCharacterProfile.workKey(book.name, book.author)
        characterPreviewJob = lifecycleScope.launch {
            appDb.bookCharacterDao.flowCharacters(workKey)
                .catch {
                    AppLog.put("角色卡预览加载失败\n${it.localizedMessage}", it)
                }
                .flowOn(IO)
                .collect { characters ->
                    if (uiState.book?.bookUrl == book.bookUrl &&
                        uiState.book?.menuCapabilities?.textContent == true
                    ) {
                        showCharacterPreview(characters)
                    }
                }
        }
    }

    private fun showCharacterPreview(characters: List<BookCharacter>) {
        uiState = uiState.copy(
            charactersVisible = true,
            characterCount = characters.size,
            characters = characters.take(6).map { character ->
                BookInfoCharacterUiItem(
                    id = character.id,
                    name = character.name,
                    intro = character.displayIntro()
                        ?: BookCharacterLabels.roleLabel(this, character.roleTag),
                    avatarColorRes = character.avatarColor(),
                )
            },
        )
    }

    private fun showBookInfo(name: String, author: String, bookUrl: String) {
        startActivity<BookInfoActivity> {
            putExtra("bookUrl", bookUrl)
        }
    }

    private fun showAllSources(book: SearchBook) {
        val key = otherWorksGroupKey(book)
        if ((otherWorksGroupCounts[key] ?: 1) <= 1) {
            return
        }
        if (expandedOtherWorksKeys.add(key)) {
            updateOtherWorksUiItems()
        }
    }

    private fun BookCharacter.avatarColor(): Int {
        return when (gender) {
            BookCharacter.Gender.MALE -> R.color.character_avatar_male
            BookCharacter.Gender.FEMALE -> R.color.character_avatar_female
            else -> R.color.character_avatar_unknown
        }
    }

    private fun openCharacterActivity(book: Book, workKey: String) {
        if (!book.menuCapabilities.textContent) return
        startActivity<BookCharacterActivity> {
            putExtra(BookCharacterActivity.EXTRA_WORK_KEY, workKey)
            putExtra(BookCharacterActivity.EXTRA_BOOK_NAME, book.name)
            putExtra(BookCharacterActivity.EXTRA_BOOK_AUTHOR, book.author)
            putExtra(BookCharacterActivity.EXTRA_BOOK_URL, book.bookUrl)
        }
    }

    private fun openCharacterCardAiAssistant(book: Book) {
        if (!book.menuCapabilities.textContent) return
        val workKey = BookCharacterProfile.workKey(book.name, book.author)
        val payload = JsonObject().apply {
            addProperty("work_key", workKey)
            addProperty("book_name", book.name)
            addProperty("book_author", book.getRealAuthor())
            addProperty("book_url", book.bookUrl)
            addProperty("origin_name", book.originName)
            book.kind?.takeIf { it.isNotBlank() }?.let { addProperty("category", it) }
            book.wordCount?.takeIf { it.isNotBlank() }?.let { addProperty("word_count", it) }
            addProperty("total_chapters", book.totalChapterNum)
            book.durChapterTitle?.takeIf { it.isNotBlank() }?.let {
                addProperty("current_chapter_index", book.durChapterIndex + 1)
                addProperty("current_chapter_title", it)
            }
            book.latestChapterTitle?.takeIf { it.isNotBlank() }?.let {
                addProperty("latest_chapter_title", it)
            }
            book.getDisplayIntro()
                .orEmpty()
                .toPlainBookIntro()
                .limitAiContextText(1800)
                .takeIf { it.isNotBlank() }
                ?.let { addProperty("book_intro", it) }
        }
        val entryContext = AgentModeEntryContext(
            contextId = "book_detail_character_card",
            payload = payload
        )
        startActivity<AiChatActivity> {
            putExtra(AiChatActivity.EXTRA_ENTRY, AiChatActivity.ENTRY_BOOK_DETAIL)
            putStringArrayListExtra(
                AiChatActivity.EXTRA_LOADED_SKILL_IDS,
                arrayListOf(AiSkillRegistry.SKILL_CHARACTER_CARD_GENERATE)
            )
            putExtra(AiChatActivity.EXTRA_MODE_ENTRY_CONTEXT, entryContext.toJson())
            putExtra(AiChatActivity.EXTRA_EXPAND_SUGGESTIONS, true)
        }
    }

    private fun String.toPlainBookIntro(): String {
        return replace(Regex("""<use(html|web)>|</use(html|web)>|<md>|</md>"""), "")
            .replace(Regex("""<[^>]+>"""), "")
            .replace(Regex("""[ \t\r\n]+"""), " ")
            .trim()
    }

    private fun String.limitAiContextText(maxLength: Int): String {
        return if (length <= maxLength) {
            this
        } else {
            take(maxLength).trimEnd() + "..."
        }
    }

    inner class CustomWebViewClient : WebViewClient() {
        private val jsStr = getInjectionString
        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?
        ): Boolean {
            request?.let {
                val uri = it.url
                return when (uri.scheme) {
                    "http", "https" -> false
                    "legado", "yuedu" -> {
                        startActivity<OnLineImportActivity> {
                            data = uri
                        }
                        true
                    }

                    else -> {
                        binding.root.longSnackbar(R.string.jump_to_another_app, R.string.confirm) {
                            openUrl(uri)
                        }
                        true
                    }
                }
            }
            return true
        }
        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            view?.let {
                it.evaluateJavascript(jsStr, null)
                applyWebIntroTheme(it)
            }
        }
        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            if (view != null && url != null) {
                BookSourceCookieStore.forBookSource(viewModel.bookSource)?.captureFromWebView(
                    pageUrl = url
                )
            }
            view?.let { webView ->
                applyWebIntroTheme(webView)
                val generation = webIntroLoadGeneration
                webView.post {
                    measureWebIntroHeight(webView, generation)
                    introContainer.requestLayout()
                }
                webView.postDelayed(
                    { measureWebIntroHeight(webView, generation) },
                    250L,
                )
                webView.postDelayed(
                    { measureWebIntroHeight(webView, generation) },
                    1_000L,
                )
            }
        }
    }

    private fun showBookIntro(book: Book) {
        val intro = book.getDisplayIntro()
        val webHtml = intro
            ?.takeIf { it.startsWith("<useweb>") }
            ?.let { value ->
                val lastIndex = value.lastIndexOf("<")
                if (lastIndex >= 8) value.substring(8, lastIndex) else null
            }
        if (webHtml != null) {
            val sourceUrl = viewModel.bookSource?.bookSourceUrl
            if (pooledWebView != null && webIntroSourceUrl != sourceUrl) {
                destroyWeb()
            }
            webIntroLoadGeneration += 1
            uiState = uiState.copy(
                introRevision = uiState.introRevision + 1,
                introRenderMode = BookInfoIntroRenderMode.WEB,
                webIntroHeightPx = 48.dpToPx(),
            )
            val pooledWebView = this.pooledWebView ?: let{
                val pooledWebView = WebViewPool.acquire(this)
                val webView = pooledWebView.realWebView
                webView.onResume()
                webView.webViewClient = CustomWebViewClient()
                val source = viewModel.bookSource
                webView.addJavascriptInterface(source.webCacheObject(), nameCache)
                source?.let {
                    webView.addJavascriptInterface(it as BaseSource, nameSource)
                    val webJsExtensions = WebJsExtensions(it, null, webView)
                    webView.addJavascriptInterface(webJsExtensions, nameJava)
                }
                pooledWebView
            }
            webIntroSourceUrl = sourceUrl
            val webView = pooledWebView.realWebView
            webView.setBackgroundColor(Color.TRANSPARENT)
            if (initIntroView || this.pooledWebView == null) {
                initIntroView = false
                this.pooledWebView = pooledWebView
                introContainer.removeAllViews()
                introContainer.addView(webView)
            }
            val bookUrl = viewModel.getBook()?.bookUrl
                ?.takeIf { it.startsWith("http", true) }
                ?.substringBefore(",")
            if (bookUrl != null) {
                BookSourceCookieStore.forBookSource(viewModel.bookSource)?.applyToWebView(
                    cookieUrl = bookUrl,
                    targetUrl = bookUrl
                )
            }
            webView.loadDataWithBaseURL(bookUrl, webHtml, "text/html", "utf-8", bookUrl)
            return
        }
        uiState = uiState.copy(
            introRevision = uiState.introRevision + 1,
            introRenderMode = BookInfoIntroRenderMode.TEXT,
            webIntroHeightPx = 0,
        )
        webIntroLoadGeneration += 1
        if (!initIntroView || pooledWebView != null) {
            destroyWeb()
            introContainer.removeAllViews()
            introContainer.addView(introTextView)
        }
        val textIntroGeneration = webIntroLoadGeneration
        if (intro.isNullOrBlank()) {
            introTextView.text = ""
            return
        }
        val tvIntro = introTextView
        if (intro.startsWith("<usehtml>")) {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 9) {
                tvIntro.text = intro
                return
            }
            val html = intro.substring(9, lastIndex)
            tvIntro.setHtml(
                html,
                glideImageGetter,
                textViewTagHandler,
                imgOnLongClickListener = {
                    showDialogFragment(PhotoDialog(it, viewModel.bookSource?.bookSourceUrl))
                },
                imgOnClickListener = {
                    viewModel.onButtonClick(this@BookInfoActivity, "info image" , it)
                }
            )
        } else if (intro.startsWith("<md>")) {
            val lastIndex = intro.lastIndexOf("<")
            if (lastIndex < 4) {
                tvIntro.text = intro
                return
            }
            val mark = intro.substring(4, lastIndex)
            lifecycleScope.launch {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    tvIntro.setTextClassifier(TextClassifier.NO_OP)
                }
                val context = this@BookInfoActivity
                val markwon: Markwon
                val markdown = withContext(IO) {
                    markwon = Markwon.builder(context)
                        .usePlugin(NgInterfaceFontMarkwonPlugin(context))
                        .usePlugin(
                            GlideImagesPlugin.create(
                                Glide.with(context)
                                    .applyDefaultRequestOptions(
                                        RequestOptions()
                                            .override(imgAvailableWidth)
                                            .encodeQuality(88)
                                    )
                            )
                        )
                        .usePlugin(HtmlPlugin.create())
                        .usePlugin(TablePlugin.create(context))
                        .build()
                    markwon.toMarkdown(mark)
                }
                if (webIntroLoadGeneration != textIntroGeneration ||
                    uiState.introRenderMode != BookInfoIntroRenderMode.TEXT
                ) return@launch
                tvIntro.setMarkdown(
                    markwon,
                    markdown,
                    imgOnLongClickListener = { source ->
                        showDialogFragment(PhotoDialog(source, viewModel.bookSource?.bookSourceUrl))
                    }
                )
            }
        } else {
            val cachedIntro = TranslateHistoryStore.findOfflineBookIntro(book.bookUrl, intro)
                ?: BookTitleTranslator.getCached(intro)
            tvIntro.text = cachedIntro ?: intro
        }
    }

    private fun applyWebIntroTheme(webView: WebView) {
        val isDark = AppConfig.isNightTheme
        val themeScript = if (isDark) {
            """
                try {
                    var root = document.documentElement;
                    if (root) {
                        root.classList.add('dark');
                        root.style.removeProperty('--card-bg');
                    }
                } catch (e) {}
            """.trimIndent()
        } else {
            """
                try {
                    var root = document.documentElement;
                    if (root) {
                        root.classList.remove('dark');
                        var cardBg = getComputedStyle(root).getPropertyValue('--card-bg').trim();
                        if (cardBg) root.style.setProperty('--card-bg', '#ffffff');
                    }
                } catch (e) {}
            """.trimIndent()
        }
        webView.evaluateJavascript(
            themeScript,
            null,
        )
    }

    private fun measureWebIntroHeight(webView: WebView, generation: Int) {
        if (
            pooledWebView?.realWebView !== webView ||
            uiState.introRenderMode != BookInfoIntroRenderMode.WEB ||
            webIntroLoadGeneration != generation
        ) {
            return
        }
        webView.evaluateJavascript(
            """
                (function() {
                    try {
                        var body = document.body;
                        if (!body) return 0;
                        var range = document.createRange();
                        range.selectNodeContents(body);
                        var rect = range.getBoundingClientRect();
                        var bottom = Math.max(0, rect.bottom + (window.scrollY || 0));
                        var ratio = window.devicePixelRatio || 1;
                        return Math.min(16700000, Math.ceil(bottom * ratio));
                    } catch (e) {
                        return 0;
                    }
                })();
            """.trimIndent(),
        ) { result ->
            val measuredHeight = result.trim().trim('"').toDoubleOrNull()?.toInt() ?: return@evaluateJavascript
            if (
                measuredHeight <= 0 ||
                pooledWebView?.realWebView !== webView ||
                uiState.introRenderMode != BookInfoIntroRenderMode.WEB ||
                webIntroLoadGeneration != generation
            ) {
                return@evaluateJavascript
            }
            val targetHeight = measuredHeight.coerceAtLeast(48.dpToPx())
            if (uiState.webIntroHeightPx != targetHeight) {
                uiState = uiState.copy(webIntroHeightPx = targetHeight)
                introContainer.requestLayout()
            }
        }
    }

    private fun upKinds(book: Book) {
        lifecycleScope.launch {
            var kinds = book.getKindList()
            if (book.isLocal) {
                withContext(IO) {
                    val size = FileDoc.fromFile(book.bookUrl).size
                    if (size > 0) {
                        kinds = kinds.toMutableList()
                        kinds.add(ConvertUtils.formatFileSize(size))
                    }
                }
            }
            if (viewModel.getBook(false)?.bookUrl == book.bookUrl) {
                uiState = uiState.copy(tags = kinds)
            }
        }
    }

    private fun upLoading(isLoading: Boolean, chapterList: List<BookChapter>? = null) {
        when {
            isLoading -> {
                uiState = uiState.copy(
                    tocText = getString(R.string.toc_s, getString(R.string.loading)),
                    inlineCatalogLoading = uiState.inlineCatalogVisible,
                    inlineCatalogError = false,
                )
            }

            chapterList.isNullOrEmpty() -> {
                val current = book
                uiState = uiState.copy(
                    tocText = getString(
                        R.string.toc_s,
                        getString(R.string.error_load_toc),
                    ),
                    latestText = current?.let { formatLatestText(it) }
                        ?: getString(R.string.lasted_show, null),
                    inlineCatalogLoading = false,
                    inlineCatalogError = uiState.inlineCatalogVisible,
                    inlineChapters = emptyList(),
                    inlineChapterDisplayTitles = emptyMap(),
                    inlineChapterMeta = emptyMap(),
                    inlineCachedUrls = emptySet(),
                )
                if (current != null) {
                    applyBookHistoryTranslations(current)
                }
            }

            else -> {
                book?.let {
                    val showInline = !it.isWebFile
                    if (it.isImage) {
                        MangaChapterCacheTracker.syncBookChapters(it, chapterList)
                    }
                    uiState = uiState.copy(
                        book = it.copy(),
                        tocText = formatTocText(it),
                        latestText = formatLatestText(it),
                        inlineCatalogVisible = showInline,
                        inlineCatalogIsVideo = it.isVideo,
                        inlineCatalogLoading = false,
                        inlineCatalogError = false,
                        inlineChapters = if (showInline) chapterList else emptyList(),
                        inlineChapterDisplayTitles = if (showInline) {
                            buildInlineChapterDisplayTitles(it.bookUrl, chapterList)
                        } else {
                            emptyMap()
                        },
                    )
                    applyBookHistoryTranslations(it)
                }
            }
        }
    }

    private fun upGroup(book: Book) {
        uiState = uiState.copy(
            groupText = getString(R.string.group_s, getString(R.string.no_group)),
        )
        viewModel.loadGroup(book.group) {
            if (viewModel.getBook(false) !== book) return@loadGroup
            uiState = uiState.copy(
                groupText = getString(
                    R.string.group_s,
                    it?.takeIf(String::isNotEmpty) ?: getString(R.string.no_group),
                ),
            )
        }
    }

    private fun changeCover() {
        viewModel.getBook()?.let {
            showDialogFragment(ChangeCoverDialog(it))
        }
    }

    private fun showCoverPreview() {
        viewModel.getBook()?.getDisplayCover()?.let { path ->
            showDialogFragment(PhotoDialog(path, isBook = true))
        }
    }

    private fun clickRead() {
        viewModel.getBook()?.let { current ->
            if (current.isWebFile) {
                showWebFileDownloadAlert(::readBook)
            } else {
                readBook(current)
            }
        }
    }

    private fun clickListen() {
        viewModel.getBook()?.let { current ->
            if (!current.supportsReadAloud) return
            readAloudBook(current)
        }
    }

    private fun clickShelf() {
        viewModel.getBook()?.let { current ->
            if (viewModel.inBookshelf) {
                deleteBook()
            } else if (current.isWebFile) {
                showWebFileDownloadAlert()
            } else {
                viewModel.addToBookshelf(::updateInBookshelfState)
            }
        }
    }

    private fun changeGroup() {
        val book = viewModel.getBook() ?: return
        BookshelfBookGroupSheet(this, listOf(book)) { groupId ->
            if (viewModel.getBook(false) === book) {
                book.group = groupId
                val onSaved: (Book) -> Unit = { saved ->
                    updateBookSnapshot(saved)
                    upGroup(saved)
                }
                if (viewModel.inBookshelf) {
                    viewModel.saveBook(book, onSaved)
                } else if (groupId != 0L) {
                    viewModel.addToBookshelf { viewModel.getBook(false)?.let(onSaved) }
                }
            }
        }.show()
    }

    private fun editCurrentSource() {
        viewModel.getBook()?.let { current ->
            if (current.isLocal) return
            if (!appDb.bookSourceDao.has(current.origin)) {
                toastOnUi(R.string.error_no_source)
                return
            }
            editSourceResult.launch { putExtra("sourceUrl", current.origin) }
        }
    }

    private fun changeSource() {
        viewModel.getBook()?.let { current ->
            if (!current.menuCapabilities.changeSource) return
            showDialogFragment(ChangeBookSourceDrawer(current.name, current.author))
        }
    }

    private fun openChapterListFromUi() {
        if (viewModel.currentChapterList().isNullOrEmpty()) {
            toastOnUi(R.string.chapter_list_empty)
            return
        }
        viewModel.getBook()?.let { current ->
            if (!viewModel.inBookshelf) {
                current.addType(BookType.notShelf)
                viewModel.saveBook(current) {
                    viewModel.saveChapterList(::openChapterList)
                }
            } else {
                openChapterList()
            }
        }
    }

    private fun clickAuthor(longClick: Boolean) {
        viewModel.getBook(false)?.let { current ->
            SourceCallBack.callBackBtn(
                this,
                if (longClick) SourceCallBack.LONG_CLICK_AUTHOR else SourceCallBack.CLICK_AUTHOR,
                viewModel.bookSource,
                current,
                null,
                result = current.author,
            ) { SearchActivity.start(this, current.author) }
        }
    }

    private fun clickBookName(longClick: Boolean) {
        viewModel.getBook(false)?.let { current ->
            SourceCallBack.callBackBtn(
                this,
                if (longClick) {
                    SourceCallBack.LONG_CLICK_BOOK_NAME
                } else {
                    SourceCallBack.CLICK_BOOK_NAME
                },
                viewModel.bookSource,
                current,
                null,
                result = current.name,
            ) { SearchActivity.start(this, current.name) }
        }
    }

    private fun clickTag(tag: String, longClick: Boolean) {
        val source = viewModel.bookSource ?: return
        val current = viewModel.getBook(false) ?: return
        SourceCallBack.callBackBtn(
            this,
            if (longClick) {
                SourceCallBack.LONG_CLICK_BOOK_LABEL
            } else {
                SourceCallBack.CLICK_BOOK_LABEL
            },
            source,
            current,
            null,
            result = tag,
        ) {
            if (!longClick) SearchActivity.start(this, source, tag)
        }
    }

    private fun upCacheProgress(
        snapshot: BookInfoSnapshot? = viewModel.bookInfo.value,
    ) {
        cacheProgressJob?.cancel()
        if (snapshot == null) {
            uiState = uiState.copy(
                showCache = false,
                hasClearableCache = false,
                cache = BookInfoCacheUiState(),
                inlineCachedUrls = emptySet(),
                inlineQueuedUrls = emptySet(),
                inlineDownloadingUrls = emptySet(),
            )
            return
        }
        val book = snapshot.book.copy()
        val isOnlineVideo = book.isVideo && !book.isLocal
        uiState = uiState.copy(
            showCache = book.menuCapabilities.showCache || isOnlineVideo,
        )
        cacheProgressJob = lifecycleScope.launch {
            val (chapters, scanResult) = withContext(IO) {
                val chList = chaptersForBook(book.bookUrl, snapshot.chapters)
                    ?: appDb.bookChapterDao.getChapterList(book.bookUrl)
                chList to BookInfoCatalogProbe.scanOfflineCatalogInfo(book, chList)
            }
            if (viewModel.bookInfo.value !== snapshot) return@launch

            val mergedMeta = if (uiState.inlineChapterMeta.isEmpty()) {
                scanResult.metaByUrl
            } else {
                uiState.inlineChapterMeta + scanResult.metaByUrl
            }

            if (isOnlineVideo) {
                val activeProg = VideoBookExporter.statesFlow.value[book.bookUrl]
                val totalEpisodes = scanResult.totalContentCount
                val exportedOrCachedCount = scanResult.cachedUrls.size
                uiState = if (activeProg?.running == true) {
                    uiState.copy(
                        hasClearableCache = scanResult.hasClearableCache,
                        inlineChapterMeta = mergedMeta,
                        inlineCachedUrls = scanResult.cachedUrls,
                        inlineQueuedUrls = activeProg.queuedUrls,
                        inlineDownloadingUrls = setOfNotNull(activeProg.activeUrl),
                        cache = BookInfoCacheUiState(
                            cached = activeProg.completedEpisodes,
                            total = activeProg.totalEpisodes.takeIf { it > 0 } ?: totalEpisodes,
                            enabled = true,
                            customLabel = activeProg.statusLabel(),
                            customFraction = activeProg.fraction,
                            running = true,
                        ),
                    )
                } else {
                    uiState.copy(
                        hasClearableCache = scanResult.hasClearableCache,
                        inlineChapterMeta = mergedMeta,
                        inlineCachedUrls = scanResult.cachedUrls,
                        inlineQueuedUrls = emptySet(),
                        inlineDownloadingUrls = emptySet(),
                        cache = BookInfoCacheUiState(
                            cached = exportedOrCachedCount,
                            total = totalEpisodes,
                            enabled = totalEpisodes > 0,
                        ),
                    )
                }
                return@launch
            }

            val model = CacheBook.cacheBookMap[book.bookUrl]
            val (waitIndices, activeIndices) = model?.snapshotQueueIndices() ?: (emptySet<Int>() to emptySet())
            val isDownloading = model != null && !model.isStop()
            val byIndex = chapters.associateBy(BookChapter::index)
            val queuedUrls = waitIndices.mapNotNull { byIndex[it]?.url }.toSet()
            val downloadingUrls = activeIndices.mapNotNull { byIndex[it]?.url }.toSet()
            val runningLabel = if (isDownloading && (downloadingUrls.isNotEmpty() || queuedUrls.isNotEmpty())) {
                "正在缓存 · 进行中 ${downloadingUrls.size} / 队列 ${queuedUrls.size}（已缓存 ${scanResult.cachedUrls.size}/${scanResult.totalContentCount}）"
            } else {
                null
            }

            uiState = uiState.copy(
                hasClearableCache = scanResult.hasClearableCache,
                inlineChapterMeta = mergedMeta,
                inlineCachedUrls = scanResult.cachedUrls,
                inlineQueuedUrls = queuedUrls,
                inlineDownloadingUrls = downloadingUrls,
                cache = BookInfoCacheUiState(
                    cached = scanResult.cachedUrls.size,
                    total = scanResult.totalContentCount,
                    enabled = book.menuCapabilities.download && scanResult.totalContentCount > 0,
                    customLabel = runningLabel,
                    running = isDownloading,
                ),
            )
        }
    }

    private fun requestProbeVisibleChapters(chapters: List<BookChapter>) {
        val currentBook = viewModel.getBook(false) ?: return
        val bookUrl = currentBook.bookUrl
        val candidates = chapters.filter { ch ->
            ch.url.isNotBlank() &&
                ch.url !in uiState.inlineChapterMeta &&
                attemptedProbeUrls.add("${bookUrl}|${ch.url}")
        }
        if (candidates.isEmpty()) return
        val prevJob = probeChaptersJob
        probeChaptersJob = lifecycleScope.launch {
            prevJob?.join()
            for (chapter in candidates) {
                if (viewModel.getBook(false)?.bookUrl != bookUrl) break
                if (chapter.url in uiState.inlineChapterMeta) continue
                val source = viewModel.bookSource
                val meta = withContext(IO) {
                    BookInfoCatalogProbe.probeSingleChapterMeta(source, currentBook, chapter)
                }
                if (!meta.isNullOrBlank() && viewModel.getBook(false)?.bookUrl == bookUrl) {
                    uiState = uiState.copy(
                        inlineChapterMeta = uiState.inlineChapterMeta + (chapter.url to meta),
                    )
                }
                kotlinx.coroutines.delay(80L)
            }
        }
    }

    private fun enqueueVideoChapters(book: Book, selectedChapters: List<BookChapter>) {
        val allChapters = viewModel.currentChapterList(book).orEmpty().ifEmpty { selectedChapters }
        if (allChapters.isEmpty() || selectedChapters.isEmpty()) {
            toastOnUi(R.string.chapter_list_empty)
            return
        }
        if (AppConfig.defaultBookTreeUri.isNullOrBlank()) {
            pendingVideoCacheAfterSelectDir = true
            pendingSelectedVideoChapters = selectedChapters
            toastOnUi("请先选择书籍保存位置")
            localBookTreeSelect.launch(null)
            return
        }
        val launchExport = {
            val currentBook = viewModel.getBook(false) ?: book
            val latestAll = viewModel.currentChapterList(currentBook).orEmpty().ifEmpty { allChapters }
            VideoBookExporter.enqueueEpisodes(viewModel.bookSource, currentBook, latestAll, selectedChapters)
        }
        if (!viewModel.inBookshelf) {
            viewModel.addToBookshelf {
                updateInBookshelfState()
                launchExport()
            }
        } else {
            launchExport()
        }
    }

    private fun enqueueSelectedChapters(book: Book, selectedChapters: List<BookChapter>) {
        if (selectedChapters.isEmpty()) return
        if (book.isVideo && !book.isLocal) {
            enqueueVideoChapters(book, selectedChapters)
            return
        }
        if (!book.menuCapabilities.download) return
        val chapterList = viewModel.currentChapterList(book)
        if (chapterList.isNullOrEmpty()) {
            toastOnUi(R.string.chapter_list_empty)
            return
        }
        val indices = selectedChapters
            .filterNot(BookChapter::isVolume)
            .map(BookChapter::index)
            .distinct()
            .sorted()
            .toIntArray()
        if (indices.isEmpty()) return
        val unitLabel = when {
            book.isAudio -> "集"
            book.isImage -> "话"
            else -> "章"
        }
        val startSelectedCache = {
            val targetBook = viewModel.getBook(false) ?: book
            CacheBook.start(this, targetBook, indices)
            toastOnUi("已将 ${indices.size} ${unitLabel}加入下载列表")
            upCacheProgress()
        }
        if (!viewModel.inBookshelf) {
            book.addType(BookType.notShelf)
            viewModel.saveBook(book) {
                viewModel.saveChapterList {
                    startSelectedCache()
                }
            }
        } else {
            startSelectedCache()
        }
    }

    private fun stopCacheDownload(book: Book) {
        if (book.isVideo && !book.isLocal) {
            val allChapters = viewModel.currentChapterList(book).orEmpty()
            VideoBookExporter.stopExport(book, allChapters)
            return
        }
        CacheBook.remove(this, book.bookUrl)
        toastOnUi("已停止缓存下载")
        upCacheProgress()
    }

    private fun startCacheVideoBook(book: Book) {
        val chapterList = viewModel.currentChapterList(book)
        if (chapterList.isNullOrEmpty()) {
            toastOnUi(R.string.chapter_list_empty)
            return
        }
        if (VideoBookExporter.isRunning(book.bookUrl)) {
            VideoBookExporter.stopExport(book, chapterList)
            return
        }
        enqueueVideoChapters(book, chapterList)
    }

    private fun startCacheBook(book: Book) {
        if (book.isVideo && !book.isLocal) {
            startCacheVideoBook(book)
            return
        }
        if (!book.menuCapabilities.download) {
            return
        }
        val chapterList = viewModel.currentChapterList(book)
        if (chapterList.isNullOrEmpty()) {
            toastOnUi(R.string.chapter_list_empty)
            return
        }
        val startCache = {
            val end = chapterList.lastIndex.coerceAtLeast(book.lastChapterIndex)
            CacheBook.cacheBookMap[book.bookUrl]?.let {
                if (!it.isStop()) {
                    CacheBook.remove(this, book.bookUrl)
                } else {
                    CacheBook.start(this, book, 0, end)
                }
            } ?: CacheBook.start(this, book, 0, end)
        }
        if (!viewModel.inBookshelf) {
            viewModel.saveBook(book) {
                viewModel.saveChapterList {
                    startCache()
                }
            }
        } else {
            startCache()
        }
    }

    internal suspend fun loadBookInfoVariables(
        bookUrl: String,
        sourceKey: String,
    ): BookInfoVariableDraft? {
        val current = viewModel.getBook(false) ?: return null
        val source = viewModel.bookSource ?: return null
        if (current.bookUrl != bookUrl || source.getKey() != sourceKey) return null
        val draft = withContext(IO) {
            BookInfoVariableDraft(
                bookUrl = bookUrl,
                sourceKey = sourceKey,
                initialBookValue = current.getCustomVariable(),
                initialSourceValue = source.getVariable(),
                bookComment = source.getDisplayVariableComment(
                    """书籍变量可在js中通过book.getVariable("custom")获取""",
                ),
                sourceComment = source.getDisplayVariableComment("源变量可在js中通过source.getVariable()获取"),
            )
        }
        return draft.takeIf {
            viewModel.getBook(false) === current && viewModel.bookSource === source &&
                draft.matchesContext(current.bookUrl, source.getKey())
        }
    }

    internal fun saveBookInfoVariables(
        draft: BookInfoVariableDraft,
        onCommitted: (BookInfoVariableDraft) -> Unit,
    ): Boolean {
        val current = viewModel.getBook(false) ?: return false
        val source = viewModel.bookSource ?: return false
        return commitBookInfoVariableDraft(
            draft = draft,
            isCurrent = {
                viewModel.getBook(false) === current && viewModel.bookSource === source &&
                    draft.matchesContext(current.bookUrl, source.getKey())
            },
            write = { kind, value ->
                when (kind) {
                    BookInfoVariableKind.Book -> {
                        current.putCustomVariable(value)
                        if (viewModel.inBookshelf) viewModel.saveBook(current)
                    }
                    BookInfoVariableKind.Source -> source.setVariable(value)
                }
            },
            onCommitted = onCommitted,
        )
    }

    private fun deleteBook() {
        viewModel.getBook()?.let { current ->
            if (LocalConfig.bookInfoDeleteAlert) {
                uiState = uiState.copy(
                    deleteDialogVisible = true,
                    deleteOriginal = current.isLocal && LocalConfig.deleteBookOriginal,
                )
            } else {
                performDeleteBook(current, LocalConfig.deleteBookOriginal)
            }
        }
    }

    private fun confirmDeleteBook() {
        val current = viewModel.getBook() ?: return
        val deleteOriginal = current.isLocal && uiState.deleteOriginal
        if (current.isLocal) {
            LocalConfig.deleteBookOriginal = deleteOriginal
        }
        uiState = uiState.copy(deleteDialogVisible = false)
        performDeleteBook(current, deleteOriginal)
    }

    private fun performDeleteBook(book: Book, deleteOriginal: Boolean) {
        SourceCallBack.callBackBook(
            SourceCallBack.DEL_BOOK_SHELF,
            viewModel.bookSource,
            book,
        )
        viewModel.delBook(deleteOriginal) {
            setResult(RESULT_OK)
            finish()
        }
    }

    private fun openChapterList() {
        viewModel.getBook()?.let {
            tocActivityResult.launch(it.bookUrl)
        }
    }

    private fun showWebFileDownloadAlert(
        onClick: ((Book) -> Unit)? = null,
    ) {
        val webFiles = viewModel.webFiles
        if (webFiles.isEmpty()) {
            toastOnUi("Unexpected webFileData")
            return
        }
        pendingWebFileSuccess = onClick
        pendingArchiveUri = null
        pendingUnsupportedWebFile = null
        uiState = uiState.copy(
            fileDialog = BookInfoFileDialogState.WebFiles(webFiles.map { it.name }),
        )
    }

    private fun selectFileDialogItem(index: Int) {
        when (val dialog = uiState.fileDialog) {
            is BookInfoFileDialogState.WebFiles -> {
                val webFile = viewModel.webFiles.getOrNull(index) ?: return
                uiState = uiState.copy(fileDialog = null)
                handleSelectedWebFile(webFile)
            }
            is BookInfoFileDialogState.ArchiveFiles -> {
                val archiveUri = pendingArchiveUri ?: return
                val name = dialog.items.getOrNull(index) ?: return
                uiState = uiState.copy(fileDialog = null)
                viewModel.importArchiveBook(archiveUri, name, ::completeWebFileImport)
            }
            is BookInfoFileDialogState.UnsupportedFile, null -> Unit
        }
    }

    private fun handleSelectedWebFile(webFile: BookInfoViewModel.WebFile) {
        when {
            webFile.isSupported -> {
                viewModel.importOrDownloadWebFile<Book>(webFile, ::completeWebFileImport)
            }
            webFile.isSupportDecompress -> {
                viewModel.importOrDownloadWebFile<Uri>(webFile) { uri ->
                    viewModel.getArchiveFilesName(uri) { fileNames ->
                        when (fileNames.size) {
                            0 -> {
                                toastOnUi(R.string.unsupport_archivefile_entry)
                                clearPendingFileSelection()
                            }
                            1 -> viewModel.importArchiveBook(
                                uri,
                                fileNames[0],
                                ::completeWebFileImport,
                            )
                            else -> {
                                pendingArchiveUri = uri
                                uiState = uiState.copy(
                                    fileDialog = BookInfoFileDialogState.ArchiveFiles(fileNames),
                                )
                            }
                        }
                    }
                }
            }
            else -> {
                pendingUnsupportedWebFile = webFile
                uiState = uiState.copy(
                    fileDialog = BookInfoFileDialogState.UnsupportedFile(webFile.name),
                )
            }
        }
    }

    private fun completeWebFileImport(book: Book) {
        val callback = pendingWebFileSuccess
        clearPendingFileSelection()
        callback?.invoke(book)
    }

    private fun openUnsupportedWebFile() {
        val webFile = pendingUnsupportedWebFile ?: return
        clearPendingFileSelection()
        viewModel.importOrDownloadWebFile<Uri>(webFile) {
            openFileUri(it, "*/*")
        }
    }

    private fun dismissFileDialog() {
        uiState = uiState.copy(fileDialog = null)
        clearPendingFileSelection()
    }

    private fun clearPendingFileSelection() {
        uiState = uiState.copy(fileDialog = null)
        pendingWebFileSuccess = null
        pendingArchiveUri = null
        pendingUnsupportedWebFile = null
    }

    private fun openChapterDirect(
        chapter: BookChapter,
        volumeIndex: Int,
        episodeIndex: Int,
    ) {
        viewModel.getBook()?.let { current ->
            if (current.isWebFile) {
                showWebFileDownloadAlert {
                    openChapterAfterReady(it, chapter, volumeIndex, episodeIndex)
                }
            } else {
                openChapterAfterReady(current, chapter, volumeIndex, episodeIndex)
            }
        }
    }

    private fun openChapterAfterReady(
        book: Book,
        chapter: BookChapter,
        volumeIndex: Int,
        episodeIndex: Int,
    ) {
        book.durChapterIndex = chapter.index
        book.durChapterPos = 0
        book.durChapterTitle = chapter.title
        book.durVolumeIndex = volumeIndex
        book.chapterInVolumeIndex = episodeIndex
        chapterChanged = true
        if (!viewModel.inBookshelf) {
            book.addType(BookType.notShelf)
            viewModel.saveBook(book) { saved ->
                viewModel.updateDisplayedBook(saved)
                viewModel.saveChapterList {
                    val latest = viewModel.getBook(false) ?: saved
                    startReadActivity(latest)
                }
            }
        } else {
            viewModel.saveBook(book) { saved ->
                viewModel.updateDisplayedBook(saved)
                startReadActivity(saved)
            }
        }
    }

    private fun readBook(book: Book) {
        if (!viewModel.inBookshelf) {
            if ((book.isVideo || book.isAudio) && viewModel.currentChapterList(book) == null) {
                toastOnUi("正在加载剧集目录...")
            }
            book.addType(BookType.notShelf)
            viewModel.saveBook(book) {
                viewModel.saveChapterList {
                    viewModel.getBook(false)?.let { startReadActivity(it) }
                }
            }
        } else {
            viewModel.saveBook(book) { saved -> startReadActivity(saved) }
        }
    }

    private fun readAloudBook(book: Book) {
        if (!viewModel.inBookshelf) {
            book.addType(BookType.notShelf)
            viewModel.saveBook(book) {
                viewModel.saveChapterList {
                    viewModel.getBook(false)?.takeIf { it.supportsReadAloud }?.let(::startReadAloudPlayer)
                }
            }
        } else {
            viewModel.saveBook(book) { saved ->
                if (saved.supportsReadAloud) startReadAloudPlayer(saved)
            }
        }
    }

    private fun startReadAloudPlayer(book: Book) {
        lifecycleScope.launch {
            val prepared = ReadAloudLauncher.prepareState(
                book = book,
                inBookshelf = viewModel.inBookshelf,
                chapterChanged = chapterChanged
            )
            if (prepared) {
                ReadAloudLauncher.openPlayer(this@BookInfoActivity, autoStart = true)
            } else {
                toastOnUi(ReadBook.msg ?: "初始化听书失败")
            }
        }
    }

    private fun startReadActivity(book: Book, bookmarkTime: Long = -1L) {
        when {
            book.isAudio -> readBookResult.launch(
                Intent(this, AudioPlayActivity::class.java)
                    .putExtra("bookUrl", book.bookUrl)
                    .putExtra("inBookshelf", viewModel.inBookshelf)
                    .also(AudioPlayActivity::applyAutoStart)
            )
            book.isVideo -> readBookResult.launch(
                Intent(this, VideoPlayerActivity::class.java)
                    .putExtra("bookUrl", book.bookUrl)
                    .putExtra("inBookshelf", viewModel.inBookshelf)
            )

            else -> readBookResult.launch(
                Intent(
                    this,
                    if (!book.isLocal && book.isImage && AppConfig.showMangaUi) ReadMangaActivity::class.java
                    else ReadBookActivity::class.java
                )
                    .putExtra("bookUrl", book.bookUrl)
                    .putExtra("inBookshelf", viewModel.inBookshelf)
                    .putExtra("chapterChanged", chapterChanged)
                    .apply { if (bookmarkTime >= 0) putExtra("bookmarkTime", bookmarkTime) }
            )
        }
    }

    override val oldBook: Book?
        get() = viewModel.getBook(false)

    override fun changeTo(source: BookSource, book: Book, toc: List<BookChapter>) {
        viewModel.changeTo(source, book, toc)
    }

    override fun coverChangeTo(coverUrl: String) {
        viewModel.getBook(false)?.let { book ->
            book.customCoverUrl = coverUrl
            uiState = uiState.copy(
                book = book.copy(),
                coverRevision = uiState.coverRevision + 1,
            )
            if (viewModel.inBookshelf) {
                viewModel.saveBook(book)
            }
        }
    }

    private fun upWaitDialogStatus(isShow: Boolean) {
        val showText = "Loading....."
        if (isShow) {
            waitDialog.run {
                setText(showText)
                show()
            }
        } else {
            waitDialog.dismiss()
        }
    }

     override fun onStart() {
         super.onStart()
         if (initGetter) {
             glideImageGetter.start()
         }
     }

     override fun onStop() {
         super.onStop()
         if (initGetter) {
             glideImageGetter.stop()
         }
     }

    override fun onDestroy() {
        cacheProgressJob?.cancel()
        probeChaptersJob?.cancel()
        destroyWeb()
        super.onDestroy()
        if (initGetter) {
            glideImageGetter.clear()
        }
    }

    private fun destroyWeb() {
        webIntroLoadGeneration += 1
        pooledWebView?.let {
            it.realWebView.setBackgroundColor(Color.WHITE)
            WebViewPool.release(it)
        }
        pooledWebView = null
        webIntroSourceUrl = null
    }

}
