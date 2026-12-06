package io.legado.app.ui.book.info

import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.core.net.toUri
import io.legado.app.constant.AppPattern
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.MangaChapterCacheTracker
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isEpub
import io.legado.app.help.book.isImage
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isLocalTxt
import io.legado.app.help.book.isVideo
import io.legado.app.help.book.loadBookCacheStatus
import io.legado.app.help.exoplayer.AudioDownloadCache
import io.legado.app.help.gsyVideo.VideoBookExporter
import io.legado.app.help.gsyVideo.VideoDownloadCache
import io.legado.app.help.http.okHttpClient
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.model.localBook.LocalBook
import io.legado.app.model.webBook.WebBook
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.StringUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.Request
import splitties.init.appCtx
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

internal data class OfflineCatalogScanResult(
    val metaByUrl: Map<String, String>,
    val cachedUrls: Set<String>,
    val hasClearableCache: Boolean,
    val totalContentCount: Int,
)

internal object BookInfoCatalogProbe {

    private val imageCountTagRegex = Regex("""(?<!\d)(\d{1,4})\s*(?:[Pp页张图])(?![A-Za-z0-9])""")
    private val datePrefixTimeRegex = Regex("""\d{2,4}[-/.年]\d{1,2}[-/.月]\d{1,2}日?\s+\d{1,2}:\d{2}(?::\d{2})?""")
    private val colonDurationRegex = Regex("""(?<!\d)(\d{1,2}):(\d{2})(?::(\d{2}))?(?!\d)""")
    private val cnDurationRegex = Regex("""(?:(\d{1,2})\s*小时)?\s*(?:(\d{1,3})\s*分钟?)\s*(?:(\d{1,2})\s*秒)?|(\d{2,5})\s*秒""")
    private val extInfRegex = Regex("""#EXTINF:\s*([0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)
    private val directMediaExtRegex = Regex("""\.(?:mp3|m4a|aac|flac|wav|ogg|opus|mp4|mkv|webm|ts|m3u8|flv|mov)(?:$|[?#])""", RegexOption.IGNORE_CASE)

    private val probeHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun formatDurationMs(durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val totalSec = ((durationMs + 500L) / 1000L).coerceAtLeast(1L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun extractDurationFromTag(rawTag: String?): String? {
        val cleaned = rawTag?.trim()?.takeIf { it.isNotEmpty() }?.let {
            datePrefixTimeRegex.replace(it, " ")
        }?.trim().orEmpty()
        if (cleaned.isEmpty()) return null

        colonDurationRegex.find(cleaned)?.let { m ->
            val p1 = m.groupValues[1].toLongOrNull() ?: return@let
            val p2 = m.groupValues[2].toLongOrNull() ?: return@let
            val p3 = m.groupValues[3].takeIf { it.isNotEmpty() }?.toLongOrNull()
            val ms = if (p3 != null) {
                (p1 * 3600L + p2 * 60L + p3) * 1000L
            } else {
                (p1 * 60L + p2) * 1000L
            }
            if (ms > 0L) return formatDurationMs(ms)
        }

        cnDurationRegex.find(cleaned)?.let { m ->
            val secOnly = m.groupValues[4].takeIf { it.isNotEmpty() }?.toLongOrNull()
            val totalSec = if (secOnly != null) {
                secOnly
            } else {
                val h = m.groupValues[1].toLongOrNull() ?: 0L
                val min = m.groupValues[2].toLongOrNull() ?: 0L
                val s = m.groupValues[3].toLongOrNull() ?: 0L
                h * 3600L + min * 60L + s
            }
            if (totalSec > 0L) return formatDurationMs(totalSec * 1000L)
        }
        return null
    }

    private fun extractImageCountFromTag(rawTag: String?): Int? {
        val text = rawTag?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val match = imageCountTagRegex.find(text) ?: return null
        return match.groupValues[1].toIntOrNull()?.takeIf { it > 0 }
    }

    fun parseM3u8DurationMs(playlistText: String): Long? {
        var totalSec = 0.0
        var matched = false
        extInfRegex.findAll(playlistText).forEach { m ->
            val sec = m.groupValues[1].toDoubleOrNull()
            if (sec != null && sec > 0.0) {
                totalSec += sec
                matched = true
            }
        }
        if (!matched || totalSec <= 0.0) return null
        return (totalSec * 1000.0).toLong().takeIf { it > 0L }
    }

    suspend fun scanOfflineCatalogInfo(
        book: Book,
        chapters: List<BookChapter>,
    ): OfflineCatalogScanResult {
        val ctx = currentCoroutineContext()
        ctx.ensureActive()
        val contentChapters = chapters.filterNot(BookChapter::isVolume)
        val isOnlineVideo = book.isVideo && !book.isLocal

        val cachedUrls: Set<String>
        val hasClearableCache: Boolean
        val totalContentCount: Int

        if (isOnlineVideo) {
            val exportedUrls = VideoBookExporter.findExportedEpisodeUrls(book, chapters)
            val appCachedUrls = HashSet<String>()
            for (ch in contentChapters) {
                ctx.ensureActive()
                if (VideoDownloadCache.isCached(book, ch, null)) {
                    appCachedUrls.add(ch.url)
                }
            }
            cachedUrls = exportedUrls + appCachedUrls
            hasClearableCache = appCachedUrls.isNotEmpty()
            totalContentCount = contentChapters.ifEmpty { chapters }.size
        } else {
            val status = loadBookCacheStatus(book, chapters) { ctx.ensureActive() }
            cachedUrls = status.chapterUrls
            hasClearableCache = status.hasCache
            totalContentCount = status.total
        }

        val metaMap = HashMap<String, String>(contentChapters.size.coerceAtLeast(16))
        val cacheDir = File(BookHelp.cachePath, book.getFolderName())
        val imageTrackerSnapshot = if (book.isImage) MangaChapterCacheTracker.states.value else emptyMap()

        for (chapter in chapters) {
            ctx.ensureActive()
            if (chapter.isVolume && (chapter.url.isBlank() || chapter.url.startsWith(chapter.title))) {
                continue
            }
            when {
                book.isVideo || book.isAudio -> {
                    val existingMs = chapter.end?.takeIf { it > 0L }
                    if (existingMs != null) {
                        metaMap[chapter.url] = formatDurationMs(existingMs)
                        continue
                    }
                    extractDurationFromTag(chapter.tag)?.let {
                        metaMap[chapter.url] = it
                        continue
                    }
                    val probedMs = probeOfflineMediaDurationMs(book, chapters, chapter)
                    if (probedMs != null && probedMs > 0L) {
                        chapter.end = probedMs
                        runCatching { appDb.bookChapterDao.upDuration(book.bookUrl, chapter.url, probedMs) }
                        metaMap[chapter.url] = formatDurationMs(probedMs)
                    }
                }

                book.isImage -> {
                    val trackerKey = MangaChapterCacheTracker.key(book.bookUrl, chapter.index)
                    val prog = imageTrackerSnapshot[trackerKey]
                    if (prog != null && prog.total > 0) {
                        metaMap[chapter.url] = if (prog.downloading) {
                            "${prog.cached}/${prog.total}张"
                        } else {
                            "${prog.total}张"
                        }
                        continue
                    }
                    chapter.wordCount?.takeIf { it.endsWith("张") }?.let {
                        metaMap[chapter.url] = it
                        continue
                    }
                    val nbFile = File(cacheDir, chapter.getFileName())
                    if (nbFile.isFile && nbFile.length() > 0L) {
                        val count = runCatching { countImagesInContent(nbFile.readText()) }.getOrDefault(0)
                        if (count > 0) {
                            val label = "${count}张"
                            chapter.wordCount = label
                            runCatching { appDb.bookChapterDao.upWordCount(book.bookUrl, chapter.url, label) }
                            metaMap[chapter.url] = label
                            continue
                        }
                    }
                    extractImageCountFromTag(chapter.tag)?.let {
                        metaMap[chapter.url] = "${it}张"
                    }
                }

                else -> {
                    val existingWc = chapter.wordCount?.takeIf { it.isNotBlank() }
                        ?.let(StringUtils::wordCountFormat)
                        ?.takeIf { it.isNotBlank() }
                    if (existingWc != null) {
                        metaMap[chapter.url] = existingWc
                        continue
                    }
                    chapter.tag?.let { AppPattern.wordCountRegex.find(it)?.groupValues?.getOrNull(1)?.trim() }
                        ?.takeIf { it.isNotBlank() }
                        ?.let {
                            metaMap[chapter.url] = it
                            continue
                        }
                    val nbFile = File(cacheDir, chapter.getFileName())
                    if (nbFile.isFile && nbFile.length() > 0L) {
                        val wc = runCatching { StringUtils.contentWordCountFormat(nbFile.readText()) }.getOrDefault("")
                        if (wc.isNotBlank()) {
                            chapter.wordCount = wc
                            runCatching { appDb.bookChapterDao.upWordCount(book.bookUrl, chapter.url, wc) }
                            metaMap[chapter.url] = wc
                            continue
                        }
                    }
                    if (book.isLocalTxt) {
                        val content = runCatching { LocalBook.getContent(book, chapter) }.getOrNull()
                        val wc = content?.let(StringUtils::contentWordCountFormat).orEmpty()
                        if (wc.isNotBlank()) {
                            chapter.wordCount = wc
                            runCatching { appDb.bookChapterDao.upWordCount(book.bookUrl, chapter.url, wc) }
                            metaMap[chapter.url] = wc
                        }
                    }
                }
            }
        }

        return OfflineCatalogScanResult(
            metaByUrl = metaMap,
            cachedUrls = cachedUrls,
            hasClearableCache = hasClearableCache,
            totalContentCount = totalContentCount,
        )
    }

    private fun countImagesInContent(content: String): Int {
        val matcher = AppPattern.imgPattern.matcher(content)
        var count = 0
        while (matcher.find()) {
            if (!matcher.group(1).isNullOrBlank()) count++
        }
        return count
    }

    private fun probeOfflineMediaDurationMs(
        book: Book,
        allChapters: List<BookChapter>,
        chapter: BookChapter,
    ): Long? {
        if (book.isLocal) {
            val candidatePath = chapter.url.takeIf { it.isNotBlank() } ?: book.bookUrl
            if (candidatePath.startsWith("content://", ignoreCase = true)) {
                return probeUriDurationMs(candidatePath.toUri())
            }
            val file = File(candidatePath.removePrefix("file://"))
            if (file.isFile && file.length() > 0L) {
                return probeFileDurationMs(file)
            }
        }
        if (book.isVideo) {
            val cachedFile = VideoDownloadCache.getCachedVideoFile(book, chapter, null)
            if (cachedFile != null && cachedFile.isFile && cachedFile.length() > 0L) {
                if (cachedFile.extension.equals("m3u8", ignoreCase = true)) {
                    return runCatching { parseM3u8DurationMs(cachedFile.readText()) }.getOrNull()
                }
                probeFileDurationMs(cachedFile)?.let { return it }
            }
            val exportedDoc = VideoBookExporter.findExportedEpisodeFile(book, allChapters, chapter)
            if (exportedDoc != null) {
                probeUriDurationMs(exportedDoc.uri)?.let { return it }
            }
        }
        return null
    }

    fun sourceUsesWebViewForContent(source: BookSource, chapter: BookChapter): Boolean {
        if (chapter.url.contains("webView", ignoreCase = true)) return true
        val rule = source.getContentRule()
        return !rule.webJs.isNullOrBlank() || !rule.sourceRegex.isNullOrBlank()
    }

    suspend fun probeSingleChapterMeta(
        source: BookSource?,
        book: Book,
        chapter: BookChapter,
    ): String? {
        currentCoroutineContext().ensureActive()
        if (book.isEpub) {
            val text = runCatching { LocalBook.getContent(book, chapter) }.getOrNull() ?: return null
            val wc = StringUtils.contentWordCountFormat(text).takeIf { it.isNotBlank() } ?: return null
            chapter.wordCount = wc
            runCatching { appDb.bookChapterDao.upWordCount(book.bookUrl, chapter.url, wc) }
            return wc
        }
        if (book.isLocal || source == null) return null
        if (sourceUsesWebViewForContent(source, chapter)) return null

        return try {
            when {
                book.isVideo || book.isAudio -> {
                    val durationMs = probeOnlineMediaDurationMs(source, book, chapter) ?: return null
                    if (durationMs <= 0L) return null
                    chapter.end = durationMs
                    runCatching { appDb.bookChapterDao.upDuration(book.bookUrl, chapter.url, durationMs) }
                    formatDurationMs(durationMs)
                }

                book.isImage -> {
                    val content = WebBook.getContentAwait(
                        bookSource = source,
                        book = book,
                        bookChapter = chapter,
                        needSave = false,
                    )
                    val count = countImagesInContent(content)
                    if (count <= 0) return null
                    val label = "${count}张"
                    chapter.wordCount = label
                    runCatching { appDb.bookChapterDao.upWordCount(book.bookUrl, chapter.url, label) }
                    label
                }

                else -> {
                    val content = WebBook.getContentAwait(
                        bookSource = source,
                        book = book,
                        bookChapter = chapter,
                        needSave = false,
                    )
                    val wc = StringUtils.contentWordCountFormat(content).takeIf { it.isNotBlank() } ?: return null
                    chapter.wordCount = wc
                    runCatching { appDb.bookChapterDao.upWordCount(book.bookUrl, chapter.url, wc) }
                    wc
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun probeOnlineMediaDurationMs(
        source: BookSource,
        book: Book,
        chapter: BookChapter,
    ): Long? {
        val rawContent = chapter.resourceUrl?.takeIf { it.isNotBlank() }
            ?: chapter.url.takeIf { directMediaExtRegex.containsMatchIn(it.substringBefore(",{")) }?.let {
                chapter.getAbsoluteURL()
            }
            ?: WebBook.getContentAwait(
                bookSource = source,
                book = book,
                bookChapter = chapter,
                needSave = false,
            ).trim()

        if (rawContent.isBlank()) return null
        val urls = if (book.isAudio) {
            runCatching { AudioDownloadCache.parseAudioUrls(rawContent) }.getOrDefault(listOf(rawContent))
        } else {
            listOf(rawContent)
        }
        var totalMs = 0L
        for (rawUrl in urls.take(4)) {
            currentCoroutineContext().ensureActive()
            val analyzeUrl = AnalyzeUrl(
                rawUrl,
                source = source,
                ruleData = book,
                chapter = chapter,
            )
            val playUrl = analyzeUrl.url.trim()
            if (!playUrl.startsWith("http://", true) && !playUrl.startsWith("https://", true)) {
                continue
            }
            val headers = analyzeUrl.headerMap
            val partMs = if (playUrl.substringBefore('?').substringBefore('#').endsWith(".m3u8", ignoreCase = true)) {
                fetchAndProbeM3u8DurationMs(playUrl, headers)
            } else {
                probeRemoteMediaDurationMs(playUrl, headers)
            }
            if (partMs != null && partMs > 0L) {
                totalMs += partMs
            }
        }
        return totalMs.takeIf { it > 0L }
    }

    private fun fetchAndProbeM3u8DurationMs(
        playlistUrl: String,
        headers: Map<String, String>,
        depth: Int = 0,
    ): Long? {
        if (depth > 1) return null
        val text = runCatching {
            val req = Request.Builder().url(playlistUrl).apply {
                headers.forEach { (k, v) -> header(k, v) }
            }.build()
            probeHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body.string()
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null

        parseM3u8DurationMs(text)?.let { return it }

        if (text.contains("#EXT-X-STREAM-INF", ignoreCase = true)) {
            val lines = text.lineSequence().map { it.trim() }.toList()
            for (i in lines.indices) {
                if (lines[i].startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                    val nextUri = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
                    if (nextUri != null) {
                        val subUrl = NetworkUtils.getAbsoluteURL(playlistUrl, nextUri)
                        if (subUrl.isNotBlank()) {
                            return fetchAndProbeM3u8DurationMs(subUrl, headers, depth + 1)
                        }
                    }
                }
            }
        }
        return null
    }

    private fun probeFileDurationMs(file: File): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0L }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun probeUriDurationMs(uri: Uri): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appCtx, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0L }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun probeRemoteMediaDurationMs(url: String, headers: Map<String, String>): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(url, headers)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0L }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
