package io.legado.app.ui.login

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSource
import io.legado.app.help.config.AppConfig
import io.legado.app.help.http.BookSourceCookieStore
import io.legado.app.help.http.CookieStore
import io.legado.app.ui.design.components.compose.NgGlassDefaults
import io.legado.app.ui.design.components.compose.NgGlassSurface
import io.legado.app.ui.design.components.compose.NgMaterialRole
import io.legado.app.ui.design.theme.NgTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 将 WebView 当前验证后的 Cookie（包含 Cloudflare cf_clearance 等）持久化到书源 CookieStore，
 * 并自动确保该书源开启 enabledCookieJar。
 */
internal fun captureSourceCookiesFromWebView(
    source: BookSource,
    pageUrl: String?,
): Boolean {
    val storageUrl = source.bookSourceUrl.trim()
    if (storageUrl.isBlank()) return false
    val cookieManager = runCatching { CookieManager.getInstance() }.getOrNull() ?: return false
    runCatching { cookieManager.flush() }

    val candidateUrls = listOfNotNull(
        pageUrl?.takeIf { it.startsWith("http", ignoreCase = true) },
        storageUrl.takeIf { it.startsWith("http", ignoreCase = true) },
    ).distinct()

    val bookSourceCookieStore = BookSourceCookieStore.forBookSource(source)
    var capturedAny = false
    for (url in candidateUrls) {
        val rawCookie = runCatching { cookieManager.getCookie(url) }.getOrNull().orEmpty()
        if (rawCookie.isNotBlank()) {
            capturedAny = true
            if (bookSourceCookieStore != null) {
                bookSourceCookieStore.captureFromWebView(
                    pageUrl = url,
                    storageUrl = storageUrl,
                )
            } else {
                CookieStore.setCookie(storageUrl, rawCookie)
            }
            if (url != storageUrl) {
                CookieStore.replaceCookie(url, rawCookie)
            }
        }
    }

    if (capturedAny && source.enabledCookieJar != true) {
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                appDb.bookSourceDao.getBookSource(storageUrl)?.let { stored ->
                    if (stored.enabledCookieJar != true) {
                        appDb.bookSourceDao.insert(stored.copy(enabledCookieJar = true))
                    }
                }
            }
        }
    }
    return capturedAny
}

/**
 * 可嵌入「发现」内容卡片或「编辑书源」弹窗的内置浏览器验证组件：
 * - 优先使用与书源请求一致的 User-Agent，确保 Cloudflare cf_clearance 可被 OkHttp 复用；
 * - 页面加载期间实时同步 Cookie，退出时再次刷盘保存。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun SourceVerifyBrowserPanel(
    source: BookSource?,
    modifier: Modifier = Modifier,
    initialUrl: String? = null,
    onCurrentUrlChange: ((String) -> Unit)? = null,
    onSaveAndClose: ((Boolean) -> Unit)? = null,
    onWebViewReady: ((WebView?) -> Unit)? = null,
    onCanGoBackChange: ((Boolean) -> Unit)? = null,
) {
    val startUrl = remember(initialUrl, source?.bookSourceUrl) {
        val raw = initialUrl?.trim()?.takeIf { it.isNotBlank() }
            ?: source?.bookSourceUrl?.trim().orEmpty()
        if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) raw else "https://$raw"
    }
    var currentUrl by remember(startUrl) { mutableStateOf(startUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val customHeaders = remember(source?.bookSourceUrl, source?.header) {
        source?.let { runCatching { it.getHeaderMap() }.getOrDefault(emptyMap()) }.orEmpty()
    }
    val resolvedUa = remember(customHeaders) {
        customHeaders[AppConst.UA_NAME]?.takeIf { it.isNotBlank() }
            ?: AppConfig.userAgent.takeIf { it.isNotBlank() }
            ?: ""
    }
    val requestHeaders = remember(customHeaders) {
        customHeaders.filterKeys { !it.equals(AppConst.UA_NAME, ignoreCase = true) }
    }

    DisposableEffect(startUrl, source?.bookSourceUrl) {
        onDispose {
            source?.let { captureSourceCookiesFromWebView(it, currentUrl) }
            webViewRef?.apply {
                stopLoading()
                onPause()
                destroy()
            }
            webViewRef = null
            onWebViewReady?.invoke(null)
            onCanGoBackChange?.invoke(false)
        }
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .background(colorResource(R.color.ng_surface_card))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        webViewRef?.let { wv ->
                            if (wv.canGoBack()) wv.goBack()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "后退",
                    modifier = Modifier.size(16.dp),
                    tint = colorResource(R.color.secondaryText),
                )
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { webViewRef?.reload() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "刷新页面",
                    modifier = Modifier.size(16.dp),
                    tint = colorResource(R.color.secondaryText),
                )
            }
            Text(
                text = currentUrl,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                color = colorResource(R.color.secondaryText),
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (onSaveAndClose != null && source != null) {
                Surface(
                    onClick = {
                        val saved = captureSourceCookiesFromWebView(source, currentUrl)
                        onSaveAndClose(saved)
                    },
                    color = Color(NgTheme.colors.primary).copy(alpha = 0.14f),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = Color(NgTheme.colors.primary),
                        )
                        Text(
                            text = "保存并退出",
                            color = Color(NgTheme.colors.primary),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = Color(NgTheme.colors.primary),
                trackColor = Color.Transparent,
            )
        } else {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = colorResource(R.color.secondaryText).copy(alpha = 0.12f),
            )
        }
        AndroidView(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            factory = { ctx ->
                WebView(ctx).apply {
                    webViewRef = this
                    onWebViewReady?.invoke(this)
                    val cm = CookieManager.getInstance()
                    cm.setAcceptCookie(true)
                    cm.setAcceptThirdPartyCookies(this, true)
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        builtInZoomControls = true
                        displayZoomControls = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        if (resolvedUa.isNotBlank()) {
                            userAgentString = resolvedUa
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            super.onPageStarted(view, url, favicon)
                            onCanGoBackChange?.invoke(view?.canGoBack() == true)
                            if (!url.isNullOrBlank()) {
                                currentUrl = url
                                onCurrentUrlChange?.invoke(url)
                                source?.let { captureSourceCookiesFromWebView(it, url) }
                            }
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            onCanGoBackChange?.invoke(view?.canGoBack() == true)
                            if (!url.isNullOrBlank()) {
                                currentUrl = url
                                onCurrentUrlChange?.invoke(url)
                                source?.let { captureSourceCookiesFromWebView(it, url) }
                            }
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val scheme = request?.url?.scheme.orEmpty()
                            return scheme != "http" && scheme != "https"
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
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress
                        }
                    }
                    if (requestHeaders.isNotEmpty()) {
                        loadUrl(startUrl, requestHeaders)
                    } else {
                        loadUrl(startUrl)
                    }
                }
            },
        )
    }
}

@Composable
internal fun SourceVerifyBrowserDialog(
    source: BookSource,
    onDismiss: (savedCookie: Boolean) -> Unit,
) {
    var latestUrl by remember(source.bookSourceUrl) { mutableStateOf(source.bookSourceUrl) }
    val dialogShape = RoundedCornerShape(20.dp)
    Dialog(
        onDismissRequest = {
            val saved = captureSourceCookiesFromWebView(source, latestUrl)
            onDismiss(saved)
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.84f)
                .clip(dialogShape)
                .background(MaterialTheme.colorScheme.background),
        ) {
            NgGlassSurface(
                modifier = Modifier.fillMaxSize(),
                role = NgMaterialRole.CONTENT,
                shape = dialogShape,
                style = NgGlassDefaults.bookDetailStyle(
                    containerColor = colorResource(R.color.ng_surface_card),
                ),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "浏览器验证 · ${source.bookSourceName.ifBlank { source.bookSourceUrl }}",
                            modifier = Modifier.weight(1f),
                            color = colorResource(R.color.primaryText),
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = colorResource(R.color.secondaryText).copy(alpha = 0.14f),
                    )
                    SourceVerifyBrowserPanel(
                        source = source,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        onCurrentUrlChange = { latestUrl = it },
                        onSaveAndClose = { saved -> onDismiss(saved) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun BookWebPageDialog(
    title: String,
    url: String,
    source: BookSource?,
    onOpenExternal: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var latestUrl by remember(url) { mutableStateOf(url) }
    val dialogShape = RoundedCornerShape(20.dp)
    Dialog(
        onDismissRequest = {
            source?.let { captureSourceCookiesFromWebView(it, latestUrl) }
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.84f)
                .clip(dialogShape)
                .background(MaterialTheme.colorScheme.background),
        ) {
            NgGlassSurface(
                modifier = Modifier.fillMaxSize(),
                role = NgMaterialRole.CONTENT,
                shape = dialogShape,
                style = NgGlassDefaults.bookDetailStyle(
                    containerColor = colorResource(R.color.ng_surface_card),
                ),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = title.ifBlank { latestUrl },
                            modifier = Modifier.weight(1f),
                            color = colorResource(R.color.primaryText),
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            onClick = { onOpenExternal(latestUrl) },
                            color = Color(NgTheme.colors.primary).copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "外部浏览器打开",
                                    modifier = Modifier.size(14.dp),
                                    tint = Color(NgTheme.colors.primary),
                                )
                                Text(
                                    text = "外部浏览器",
                                    color = Color(NgTheme.colors.primary),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    source?.let { captureSourceCookiesFromWebView(it, latestUrl) }
                                    onDismiss()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "关闭",
                                modifier = Modifier.size(18.dp),
                                tint = colorResource(R.color.secondaryText),
                            )
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = colorResource(R.color.secondaryText).copy(alpha = 0.14f),
                    )
                    SourceVerifyBrowserPanel(
                        source = source,
                        initialUrl = url,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        onCurrentUrlChange = { latestUrl = it },
                    )
                }
            }
        }
    }
}
