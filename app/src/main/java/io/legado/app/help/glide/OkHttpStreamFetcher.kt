package io.legado.app.help.glide

import android.webkit.CookieManager as WebKitCookieManager
import com.bumptech.glide.Priority
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.HttpException
import com.bumptech.glide.load.Options
import com.bumptech.glide.load.data.DataFetcher
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.util.ContentLengthInputStream
import com.script.rhino.runScriptWithContext
import io.legado.app.data.entities.BaseSource
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.book.getCachedBookImage
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.http.CookieManager.mergeCookies
import io.legado.app.help.http.addHeaders
import io.legado.app.help.http.getMangaProxyClient
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.source.SourceHelp
import io.legado.app.model.ReadManga
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.utils.ImageUtils
import io.legado.app.utils.isWifiConnect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import splitties.init.appCtx
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max


class OkHttpStreamFetcher(
    private val url: GlideUrl,
    private val options: Options,
) :
    DataFetcher<InputStream> {
    private var stream: InputStream? = null
    private var responseBody: ResponseBody? = null
    private var callback: DataFetcher.DataCallback<in InputStream>? = null
    private var source: BaseSource? = null
    private val manga = options.get(OkHttpModelLoader.mangaOption) == true
    private var fromBookCache = false
    private val coroutineContext = SupervisorJob()
    private val coroutineScope = CoroutineScope(coroutineContext)
    private lateinit var analyzedUrl: GlideUrl
    private var proxy: String? = null

    @Volatile
    private var call: Call? = null

    @Volatile
    private var cancelled = false

    companion object {
        private val failUrl = hashSetOf<String>()
        private val hostCooldownUntil = ConcurrentHashMap<String, Long>()
        private const val MAX_MANGA_RETRIES = 3
        private const val MAX_COOLDOWN_MS = 15_000L
    }

    override fun loadData(priority: Priority, callback: DataFetcher.DataCallback<in InputStream>) {
        if (manga) {
            val path = options.get(OkHttpModelLoader.mangaImageCacheOption)
            val image = path?.let { getCachedBookImage(File(it)) }
            if (image != null) {
                val input = try {
                    image.inputStream()
                } catch (_: IOException) {
                    null // 清理与加载竞争时，继续原有网络路径。
                }
                if (input != null) {
                    fromBookCache = true
                    stream = input
                    // 书籍图片在下载时已解密，不再经过网络流的二次解密。
                    callback.onDataReady(input)
                    return
                }
            }
        }
        if (failUrl.contains(url.toStringUrl())) {
            callback.onLoadFailed(NoStackTraceException("跳过加载失败的图片"))
            return
        }
        val loadOnlyWifi = options.get(OkHttpModelLoader.loadOnlyWifiOption) ?: false
        if (loadOnlyWifi && !appCtx.isWifiConnect) {
            callback.onLoadFailed(NoStackTraceException("只在wifi加载图片"))
            return
        }

        options.get(OkHttpModelLoader.sourceOriginOption)?.let { sourceUrl ->
            source = SourceHelp.getSource(sourceUrl)
        }

        val analyzeUrl = AnalyzeUrl(
            url.toString(),
            source = source,
            coroutineContext = coroutineContext
        )
        proxy = analyzeUrl.proxy
        analyzedUrl = analyzeUrl.getGlideUrl()

        val initialHeaders = LinkedHashMap(analyzedUrl.headers)
        if (manga) {
            mergeWebViewCookieIfPresent(analyzedUrl.toStringUrl(), initialHeaders)
        }
        this.callback = callback
        enqueueRequest(attempt = 0, headers = initialHeaders, refererFallbackTried = false)
    }

    private fun mergeWebViewCookieIfPresent(targetUrl: String, headers: MutableMap<String, String>) {
        val webCookie = runCatching {
            WebKitCookieManager.getInstance().getCookie(targetUrl)
        }.getOrNull()
        if (webCookie.isNullOrBlank()) return
        val existingKey = headers.keys.firstOrNull { it.equals("Cookie", ignoreCase = true) }
        val existingCookie = existingKey?.let { headers[it] }
        mergeCookies(webCookie, existingCookie)?.let { merged ->
            headers[existingKey ?: "Cookie"] = merged
        }
    }

    private fun enqueueRequest(
        attempt: Int,
        headers: Map<String, String>,
        refererFallbackTried: Boolean,
    ) {
        if (cancelled) return
        val targetUrl = analyzedUrl.toStringUrl()
        val host = targetUrl.toHttpUrlOrNull()?.host
        val cooldownWaitMs = if (manga && host != null) {
            val until = hostCooldownUntil[host] ?: 0L
            (until - System.currentTimeMillis()).coerceAtLeast(0L)
        } else {
            0L
        }
        if (cooldownWaitMs > 0L) {
            coroutineScope.launch(IO) {
                delay(cooldownWaitMs)
                if (!cancelled) {
                    executeCall(targetUrl, host, attempt, headers, refererFallbackTried)
                }
            }
        } else {
            executeCall(targetUrl, host, attempt, headers, refererFallbackTried)
        }
    }

    private fun executeCall(
        targetUrl: String,
        host: String?,
        attempt: Int,
        headers: Map<String, String>,
        refererFallbackTried: Boolean,
    ) {
        if (cancelled) return
        val requestBuilder = Request.Builder().url(targetUrl)
        requestBuilder.addHeaders(headers)
        val request = requestBuilder.build()
        val client = if (manga) getMangaProxyClient(proxy) else okHttpClient
        val newCall = client.newCall(request)
        call = newCall
        newCall.enqueue(object : okhttp3.Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cancelled || call.isCanceled()) {
                    callback?.onLoadFailed(e)
                    return
                }
                if (manga && attempt < MAX_MANGA_RETRIES) {
                    val backoffMs = 1000L * (1 shl attempt)
                    scheduleRetry(backoffMs, attempt + 1, headers, refererFallbackTried)
                    return
                }
                callback?.onLoadFailed(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cancelled) {
                    response.close()
                    return
                }
                if (!response.isSuccessful) {
                    val code = response.code
                    val message = response.message.ifBlank { "HTTP $code" }
                    val retryAfterHeader = response.header("Retry-After")
                    response.close()

                    if (manga) {
                        if (isRetryableStatus(code) && attempt < MAX_MANGA_RETRIES) {
                            val backoffMs = computeRetryDelayMs(code, retryAfterHeader, attempt)
                            if ((code == 429 || code == 503) && host != null) {
                                recordHostCooldown(host, backoffMs)
                            }
                            scheduleRetry(backoffMs, attempt + 1, headers, refererFallbackTried)
                            return
                        }
                        if (code == 403 && !refererFallbackTried) {
                            buildRefererFallbackHeaders(headers)?.let { fallbackHeaders ->
                                enqueueRequest(attempt, fallbackHeaders, refererFallbackTried = true)
                                return
                            }
                        }
                    } else {
                        failUrl.add(url.toStringUrl())
                    }
                    callback?.onLoadFailed(HttpException(message, code))
                    return
                }

                if (manga) {
                    val contentType = response.header("Content-Type")?.lowercase().orEmpty()
                    if (contentType.startsWith("text/html")) {
                        response.close()
                        callback?.onLoadFailed(NoStackTraceException("返回非图片内容(HTML)"))
                        return
                    }
                }

                responseBody = response.body
                if (ImageUtils.skipDecode(source, !manga)) {
                    onStreamReady(responseBody!!.byteStream())
                    return
                }
                Coroutine.async(coroutineScope, executeContext = IO) {
                    val decodeResult = runScriptWithContext(coroutineContext) {
                        if (manga) {
                            ImageUtils.decode(
                                url.toString(),
                                responseBody!!.bytes(),
                                isCover = false,
                                source,
                                ReadManga.book
                            )?.inputStream()
                        } else {
                            ImageUtils.decode(
                                analyzedUrl.toStringUrl(), responseBody!!.byteStream(),
                                isCover = true, source
                            )
                        }
                    }
                    onStreamReady(decodeResult)
                }
            }
        })
    }

    private fun scheduleRetry(
        delayMs: Long,
        nextAttempt: Int,
        headers: Map<String, String>,
        refererFallbackTried: Boolean,
    ) {
        coroutineScope.launch(IO) {
            delay(delayMs)
            if (!cancelled) {
                enqueueRequest(nextAttempt, headers, refererFallbackTried)
            }
        }
    }

    private fun isRetryableStatus(code: Int): Boolean {
        return code == 429 || code == 408 || code == 500 || code == 502 || code == 503 || code == 504
    }

    private fun computeRetryDelayMs(code: Int, retryAfterHeader: String?, attempt: Int): Long {
        if (code == 429 || code == 503) {
            val seconds = retryAfterHeader?.trim()?.toLongOrNull()
            if (seconds != null && seconds > 0) {
                return (seconds * 1000L).coerceIn(1000L, MAX_COOLDOWN_MS)
            }
            return (1500L * (1 shl attempt)).coerceAtMost(MAX_COOLDOWN_MS)
        }
        return (1000L * (1 shl attempt)).coerceAtMost(8000L)
    }

    private fun recordHostCooldown(host: String, delayMs: Long) {
        val targetUntil = System.currentTimeMillis() + delayMs
        hostCooldownUntil.compute(host) { _, existing ->
            max(existing ?: 0L, targetUntil)
        }
    }

    private fun buildRefererFallbackHeaders(headers: Map<String, String>): Map<String, String>? {
        val existingRefererKey = headers.keys.firstOrNull { it.equals("Referer", ignoreCase = true) }
        val updated = LinkedHashMap(headers)
        if (existingRefererKey != null) {
            updated.remove(existingRefererKey)
            return updated
        }
        val origin = source?.getKey()?.trim()
        if (!origin.isNullOrBlank() &&
            (origin.startsWith("http://", ignoreCase = true) || origin.startsWith("https://", ignoreCase = true))
        ) {
            updated["Referer"] = if (origin.endsWith("/")) origin else "$origin/"
            return updated
        }
        return null
    }

    override fun cleanup() {
        cancelled = true
        kotlin.runCatching {
            stream?.close()
        }
        responseBody?.close()
        coroutineContext.cancel()
        callback = null
    }

    override fun cancel() {
        cancelled = true
        call?.cancel()
        coroutineContext.cancel()
    }

    override fun getDataClass(): Class<InputStream> {
        return InputStream::class.java
    }

    override fun getDataSource(): DataSource {
        return if (fromBookCache) DataSource.LOCAL else DataSource.REMOTE
    }

    private fun onStreamReady(inputStream: InputStream?) {
        if (inputStream == null) {
            if (!manga) {
                failUrl.add(url.toStringUrl())
            }
            callback?.onLoadFailed(NoStackTraceException("图片解码失败"))
        } else {
            val contentLength: Long =
                if (inputStream is ByteArrayInputStream) inputStream.available().toLong()
                else responseBody!!.contentLength()
            stream = ContentLengthInputStream.obtain(inputStream, contentLength)
            callback?.onDataReady(stream)
        }
    }

}
