package io.legado.app.ui.main.rss

import android.annotation.SuppressLint
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.SystemClock
import android.view.ViewGroup
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import com.script.rhino.runScriptWithContext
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
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.data.entities.RssArticle
import io.legado.app.data.entities.RssSource
import io.legado.app.help.config.AppConfig
import io.legado.app.help.http.CookieManager
import io.legado.app.help.source.RssSourceReachability
import io.legado.app.help.source.RssSourceReachabilityStore
import io.legado.app.ui.association.OnLineImportActivity
import io.legado.app.ui.book.explore.ExploreCategoryGlyph
import io.legado.app.ui.book.explore.ExploreLayoutModePopupButton
import io.legado.app.ui.book.explore.ExploreShowLayoutMode
import io.legado.app.ui.book.explore.NgSourcePickerDialog
import io.legado.app.ui.design.components.compose.NgGlassDefaults
import io.legado.app.ui.design.components.compose.NgGlassSurface
import io.legado.app.ui.design.components.compose.NgMaterialRole
import io.legado.app.ui.design.components.compose.NgPullRefreshBox
import io.legado.app.ui.design.components.compose.NgSearchBar
import io.legado.app.ui.design.components.compose.NgSearchBarVariant
import io.legado.app.ui.design.theme.NgTheme
import io.legado.app.ui.main.explore.sourceTileColor
import io.legado.app.ui.main.explore.sourceTileContentColor
import io.legado.app.ui.rss.RssEmptyState
import io.legado.app.ui.rss.article.RssShowContentCard
import io.legado.app.ui.rss.read.RssJsExtensions
import io.legado.app.utils.firstDisplayGrapheme
import io.legado.app.utils.isTrue
import io.legado.app.utils.longSnackbar
import io.legado.app.utils.openUrl
import io.legado.app.utils.startActivity

internal data class RssModernUiState(
    val selectedSourceUrl: String? = null,
    val sorts: List<Pair<String, String>> = emptyList(),
    val selectedSortIndex: Int = 0,
    val articles: List<RssArticle> = emptyList(),
    val page: Int = 1,
    val articleStyle: Int = 0,
    val isWebMode: Boolean = false,
    val webUrl: String? = null,
    val webHtml: String? = null,
    val webReloadToken: Long = 0L,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val loadError: String? = null,
    val canSearch: Boolean = false,
    val searchInput: String = "",
    val activeSearchQuery: String = "",
    val isSearchMode: Boolean = false,
)

@Composable
internal fun RssModernView(
    sources: List<RssSource>,
    state: RssModernUiState,
    bottomInset: Dp,
    categoriesExpanded: Boolean,
    onCategoriesExpandedChange: (Boolean) -> Unit,
    categoryAnchorX: Float?,
    sourcePickerVisible: Boolean,
    onDismissSourcePicker: () -> Unit,
    onSelectSource: (RssSource) -> Unit,
    onSelectSort: (Int) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onJumpToPage: (Int) -> Unit,
    onSelectLayoutStyle: (Int) -> Unit,
    onOpenArticle: (RssArticle) -> Unit,
    onOpenFullscreen: (RssSource) -> Unit,
    onSourceAction: (RssSource, Int) -> Unit,
) {
    val selectedSource = remember(sources, state.selectedSourceUrl) {
        sources.firstOrNull { it.sourceUrl == state.selectedSourceUrl } ?: sources.firstOrNull()
    }
    var inlineWebView by remember(selectedSource?.sourceUrl, state.isWebMode) {
        mutableStateOf<WebView?>(null)
    }
    var webCanGoBack by remember(selectedSource?.sourceUrl, state.isWebMode) {
        mutableStateOf(false)
    }
    BackHandler(enabled = state.isWebMode && webCanGoBack) {
        inlineWebView?.let { wv ->
            if (wv.canGoBack()) wv.goBack()
        }
    }

    if (sources.isEmpty()) {
        RssEmptyState(
            text = stringResource(R.string.rss_source_empty),
            modifier = Modifier.fillMaxSize(),
        )
        return
    }

    NgPullRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
        enabled = !state.isWebMode,
        showIndicator = false,
    ) {
        RssShowContentCard(
            sourceKey = selectedSource?.sourceName.orEmpty(),
            sourceUrl = selectedSource?.sourceUrl,
            sorts = state.sorts,
            selectedSort = if (state.isSearchMode) -1 else state.selectedSortIndex,
            articles = state.articles,
            articleStyle = state.articleStyle,
            currentPage = state.page,
            refreshing = state.refreshing,
            loadingMore = state.loadingMore,
            hasMore = state.hasMore,
            loadError = state.loadError,
            categoriesExpanded = categoriesExpanded,
            onCategoriesExpandedChange = onCategoriesExpandedChange,
            categoryAnchorX = categoryAnchorX,
            onSortSelected = onSelectSort,
            onRefresh = onRefresh,
            canNavigateBack = state.isWebMode && webCanGoBack,
            onNavigateBack = if (state.isWebMode && selectedSource != null) {
                {
                    inlineWebView?.let { wv ->
                        if (wv.canGoBack()) wv.goBack()
                    }
                }
            } else {
                null
            },
            onLoadMore = onLoadMore,
            onJumpToPage = onJumpToPage,
            onRetry = onRefresh,
            onOpenArticle = onOpenArticle,
            onSelectLayoutStyle = if (state.isWebMode) null else onSelectLayoutStyle,
            onOpenFullscreen = if (state.isWebMode && selectedSource != null) {
                { onOpenFullscreen(selectedSource) }
            } else {
                null
            },
            customContent = if (state.isWebMode && selectedSource != null) {
                {
                    RssInlineWebView(
                        source = selectedSource,
                        webUrl = state.webUrl,
                        webHtml = state.webHtml,
                        reloadToken = state.webReloadToken,
                        onWebViewReady = { inlineWebView = it },
                        onCanGoBackChange = { webCanGoBack = it },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                null
            },
            modifier = Modifier.fillMaxSize(),
            cardBottomPadding = (bottomInset + 4.dp).coerceAtLeast(8.dp),
            bottomContentPadding = 16.dp,
            useNavigationBarsPadding = false,
            headerLabelOverride = if (state.isSearchMode) stringResource(R.string.search) else null,
        )
    }

    if (sourcePickerVisible) {
        RssSourcePickerDialog(
            sources = sources,
            selectedSourceUrl = selectedSource?.sourceUrl,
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
internal fun RssSourcePickerDialog(
    sources: List<RssSource>,
    selectedSourceUrl: String?,
    onDismiss: () -> Unit,
    onSelectSource: (RssSource) -> Unit,
    onSourceAction: (RssSource, Int) -> Unit,
) {
    var layoutMode by remember {
        mutableStateOf(ExploreShowLayoutMode.from(AppConfig.rssSourcePickerLayoutMode))
    }
    val reachabilityMap by RssSourceReachabilityStore.statusFlow.collectAsState()
    NgSourcePickerDialog(
        titlePrefix = "切换订阅源",
        searchHint = stringResource(R.string.search_rss_source),
        fallbackGlyph = "订",
        items = sources,
        selectedKey = selectedSourceUrl,
        layoutMode = layoutMode,
        onLayoutModeChange = { next ->
            layoutMode = next
            AppConfig.rssSourcePickerLayoutMode = next.value
        },
        keyOf = { it.sourceUrl },
        nameOf = { it.sourceName },
        groupOf = { it.sourceGroup },
        reachabilityOf = { source ->
            when (RssSourceReachabilityStore.resolve(source, reachabilityMap)) {
                RssSourceReachability.REACHABLE -> true
                RssSourceReachability.UNREACHABLE -> false
                RssSourceReachability.UNKNOWN -> null
            }
        },
        onDismiss = onDismiss,
        onSelect = onSelectSource,
        itemMenu = { source, expanded, onMenuDismiss ->
            RssSourceMenu(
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun RssInlineWebView(
    source: RssSource,
    webUrl: String?,
    webHtml: String?,
    reloadToken: Long,
    onWebViewReady: ((WebView?) -> Unit)? = null,
    onCanGoBackChange: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val currentSource by rememberUpdatedState(source)
    val loadKey = "${source.sourceUrl}|${webUrl.orEmpty()}|${webHtml?.hashCode() ?: 0}|$reloadToken"
    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                val activity = context.findAppCompatActivity()
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    settings.javaScriptEnabled = source.enableJs
                    settings.domStorageEnabled = true
                    settings.cacheMode = if (source.cacheFirst) {
                        WebSettings.LOAD_CACHE_ELSE_NETWORK
                    } else {
                        WebSettings.LOAD_DEFAULT
                    }
                    settings.loadsImagesAutomatically = true
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest,
                        ): Boolean {
                            return handleInlineWebUrlLoading(view, request.url, currentSource, activity)
                        }

                        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION", "KotlinRedundantDiagnosticSuppress")
                        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                            return handleInlineWebUrlLoading(view, url.toUri(), currentSource, activity)
                        }

                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            super.onPageStarted(view, url, favicon)
                            onCanGoBackChange?.invoke(view?.canGoBack() == true)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            onCanGoBackChange?.invoke(view?.canGoBack() == true)
                            currentSource.injectJs?.takeIf(String::isNotBlank)?.let { js ->
                                view?.evaluateJavascript(js, null)
                            }
                        }

                        override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                            super.doUpdateVisitedHistory(view, url, isReload)
                            onCanGoBackChange?.invoke(view?.canGoBack() == true)
                        }

                        @SuppressLint("WebViewClientOnReceivedSslError")
                        override fun onReceivedSslError(
                            view: WebView?,
                            handler: SslErrorHandler?,
                            error: SslError?,
                        ) {
                            handler?.proceed()
                        }
                    }
                    webChromeClient = WebChromeClient()
                    onWebViewReady?.invoke(this)
                }
            },
            update = { webView ->
                onWebViewReady?.invoke(webView)
                webView.settings.javaScriptEnabled = source.enableJs
                webView.settings.cacheMode = if (source.cacheFirst) {
                    WebSettings.LOAD_CACHE_ELSE_NETWORK
                } else {
                    WebSettings.LOAD_DEFAULT
                }
                if (webView.tag != loadKey) {
                    webView.tag = loadKey
                    webView.stopLoading()
                    onCanGoBackChange?.invoke(false)
                    if (!webHtml.isNullOrBlank()) {
                        val baseUrl = if (source.loadWithBaseUrl) source.sourceUrl else null
                        webView.loadDataWithBaseURL(
                            baseUrl,
                            webHtml,
                            "text/html",
                            "utf-8",
                            source.sourceUrl,
                        )
                    } else if (!webUrl.isNullOrBlank()) {
                        CookieManager.applyToWebView(webUrl)
                        webView.loadUrl(webUrl)
                    }
                } else {
                    onCanGoBackChange?.invoke(webView.canGoBack())
                }
            },
        )
    }
}

private fun handleInlineWebUrlLoading(
    view: WebView,
    url: Uri,
    source: RssSource,
    activity: AppCompatActivity?,
): Boolean {
    source.shouldOverrideUrlLoading?.takeUnless(String::isNullOrBlank)?.let { js ->
        if (activity != null) {
            val startTime = SystemClock.uptimeMillis()
            val result = runCatching {
                runScriptWithContext(activity.lifecycleScope.coroutineContext) {
                    source.evalJS(js) {
                        put("java", RssJsExtensions(activity, source))
                        put("url", url.toString())
                    }.toString()
                }
            }.onFailure {
                AppLog.put("${source.getTag()}: url跳转拦截js出错", it)
            }.getOrNull()
            if (SystemClock.uptimeMillis() - startTime > 99) {
                AppLog.put("${source.getTag()}: url跳转拦截js执行耗时过长")
            }
            if (result.isTrue()) return true
        }
    }
    OnLineImportActivity.resolveImportUri(url)?.let { importUri ->
        view.context.startActivity<OnLineImportActivity> {
            data = importUri
        }
        return true
    }
    return when (url.scheme?.lowercase()) {
        "http", "https", "about", "data", "blob" -> false
        else -> {
            view.longSnackbar(R.string.jump_to_another_app, R.string.confirm) {
                view.context.openUrl(url)
            }
            true
        }
    }
}

private tailrec fun Context.findAppCompatActivity(): AppCompatActivity? = when (this) {
    is AppCompatActivity -> this
    is ContextWrapper -> baseContext.findAppCompatActivity()
    else -> null
}
