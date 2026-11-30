package io.legado.app.help.video

import android.annotation.SuppressLint
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import io.legado.app.help.http.okHttpClient
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
import splitties.init.appCtx
import java.util.concurrent.TimeUnit

/**
 * 统一接管视频网络请求的 OkHttp 工厂：
 * 1. 复用全局 okHttpClient（保留 Cookie、代理、SSL 等配置），并关闭 callTimeout 避免长流被掐断；
 * 2. 拦截 M3U8 文本流自动执行 [M3u8AdCleaner] 去广告切片清洗；
 * 3. 无损注入书源嗅探获得的 Referer / User-Agent / Cookie 等防盗链请求头。
 */
@SuppressLint("UnsafeOptInUsageError")
object VideoOkHttpDataSource {

    private val m3u8CleanInterceptor = Interceptor { chain ->
        val request = chain.request()
        val response = chain.proceed(request)
        if (!response.isSuccessful) return@Interceptor response

        val contentType = response.header("Content-Type").orEmpty().lowercase()
        val urlLower = request.url.toString().lowercase()
        val looksLikeM3u8 = contentType.contains("mpegurl") ||
            contentType.contains("m3u8") ||
            urlLower.contains(".m3u8") ||
            urlLower.contains("m3u8")

        if (!looksLikeM3u8) return@Interceptor response

        val body = response.body
        // 避免误读超大二进制响应体（M3U8 文本通常在几 KB 到几百 KB）
        val contentLength = body.contentLength()
        if (contentLength > 4 * 1024 * 1024L) return@Interceptor response

        val rawText = runCatching { body.string() }.getOrNull() ?: return@Interceptor response
        val cleaned = if (rawText.contains("#EXTM3U")) {
            M3u8AdCleaner.clean(rawText, request.url.toString()).content
        } else {
            rawText
        }

        response.newBuilder()
            .body(cleaned.toResponseBody(body.contentType()))
            .removeHeader("Content-Length")
            .build()
    }

    val videoOkHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .callTimeout(0, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .connectTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor(m3u8CleanInterceptor)
            .build()
    }

    /**
     * 规范化请求头：去除空 key/value 及控制字符，提取 User-Agent。
     */
    fun sanitizeHeaders(rawHeaders: Map<String, String>?): Pair<String?, Map<String, String>> {
        if (rawHeaders.isNullOrEmpty()) return null to emptyMap()
        var userAgent: String? = null
        val cleaned = LinkedHashMap<String, String>(rawHeaders.size)
        for ((k, v) in rawHeaders) {
            val key = k.trim()
            val value = v.trim()
            if (key.isEmpty() || value.isEmpty()) continue
            if (key.equals("User-Agent", ignoreCase = true)) {
                userAgent = value
            }
            cleaned[key] = value
        }
        return userAgent to cleaned
    }

    fun createDataSourceFactory(headers: Map<String, String>?): DataSource.Factory {
        val (userAgent, safeHeaders) = sanitizeHeaders(headers)
        val httpFactory = OkHttpDataSource.Factory(videoOkHttpClient).apply {
            if (!userAgent.isNullOrBlank()) {
                setUserAgent(userAgent)
            }
            if (safeHeaders.isNotEmpty()) {
                setDefaultRequestProperties(safeHeaders)
            }
        }
        return DefaultDataSource.Factory(appCtx, httpFactory)
    }
}
