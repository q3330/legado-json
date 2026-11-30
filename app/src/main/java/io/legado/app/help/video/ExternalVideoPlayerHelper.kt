package io.legado.app.help.video

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import io.legado.app.constant.AppConst
import java.io.File

/**
 * 构建调用外部播放器（MX Player / VLC / MPV / Nova / Reex 等）的 Intent，
 * 无损透传防盗链请求头（User-Agent / Referer / Cookie）、视频标题与当前播放位置。
 */
object ExternalVideoPlayerHelper {

    fun buildOpenIntent(
        context: Context,
        url: String,
        title: String? = null,
        headers: Map<String, String>? = null,
        positionMs: Long = 0L,
    ): Intent {
        val (resolvedUri, isLocalFile) = resolveUri(context, url)
        val (_, safeHeaders) = VideoOkHttpDataSource.sanitizeHeaders(headers)

        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(resolvedUri, "video/*")
            if (isLocalFile) {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (!title.isNullOrBlank()) {
                putExtra("title", title)
            }
            if (positionMs > 0L) {
                // MX Player 使用 Int 毫秒，MPV/部分播放器支持 Long
                putExtra("position", positionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                putExtra("position_ms", positionMs)
            }
            if (safeHeaders.isNotEmpty()) {
                // MX Player / MPV / Nova 通用标准：交替键值 StringArray ["Header-Name", "Header-Value", ...]
                val headerArray = Array(safeHeaders.size * 2) { "" }
                var idx = 0
                for ((k, v) in safeHeaders) {
                    headerArray[idx++] = k
                    headerArray[idx++] = v
                }
                putExtra("headers", headerArray)
                // 兼容部分读取独立 Referer / User-Agent 的播放器
                safeHeaders.entries.firstOrNull { it.key.equals("User-Agent", true) }?.let {
                    putExtra("User-Agent", it.value)
                }
                safeHeaders.entries.firstOrNull { it.key.equals("Referer", true) }?.let {
                    putExtra("Referer", it.value)
                }
            }
        }
    }

    private fun resolveUri(context: Context, rawUrl: String): Pair<Uri, Boolean> {
        val uri = rawUrl.toUri()
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val file = uri.path?.let(::File)
            if (file != null && file.exists()) {
                val contentUri = runCatching {
                    FileProvider.getUriForFile(context, AppConst.authority, file)
                }.getOrNull()
                if (contentUri != null) {
                    return contentUri to true
                }
            }
        }
        return uri to false
    }
}
