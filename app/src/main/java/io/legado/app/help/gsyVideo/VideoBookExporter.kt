package io.legado.app.help.gsyVideo

import android.net.Uri
import androidx.core.net.toUri
import io.legado.app.constant.AppLog
import io.legado.app.data.entities.BaseSource
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.exception.NoBooksDirException
import io.legado.app.help.config.AppConfig
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.storage.BackupMediaStorage
import io.legado.app.help.translate.BookTitleTranslator
import io.legado.app.help.translate.TranslateHistoryStore
import io.legado.app.utils.ConvertUtils
import io.legado.app.utils.FileDoc
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.createFileIfNotExist
import io.legado.app.utils.createFolderIfNotExist
import io.legado.app.utils.find
import io.legado.app.utils.list
import io.legado.app.utils.openOutputStream
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Request
import splitties.init.appCtx
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

data class VideoBookExportProgress(
    val running: Boolean = false,
    val completedEpisodes: Int = 0,
    val totalEpisodes: Int = 0,
    val currentEpisodeTitle: String = "",
    val segmentCurrent: Int = 0,
    val segmentTotal: Int = 0,
    val writtenBytes: Long = 0L,
    val error: String? = null,
    val queuedUrls: Set<String> = emptySet(),
    val activeUrl: String? = null,
) {
    val fraction: Float
        get() {
            if (totalEpisodes <= 0) return 0f
            val subFraction = when {
                !running -> 0f
                segmentTotal > 0 -> (segmentCurrent.toFloat() / segmentTotal.toFloat()).coerceIn(0f, 0.99f)
                writtenBytes > 0L -> 0.5f
                else -> 0.05f
            }
            return ((completedEpisodes.toFloat() + subFraction) / totalEpisodes.toFloat()).coerceIn(0f, 1f)
        }

    fun statusLabel(): String {
        if (running) {
            val epPart = "${completedEpisodes + 1}/$totalEpisodes"
            val segPart = when {
                segmentTotal > 0 -> " · 分片 $segmentCurrent/$segmentTotal"
                writtenBytes > 0L -> " · ${ConvertUtils.formatFileSize(writtenBytes)}"
                else -> ""
            }
            return "正在合并导出 $epPart$segPart"
        }
        if (!error.isNullOrBlank()) {
            return "导出失败 (${completedEpisodes}/$totalEpisodes)"
        }
        return "$completedEpisodes/$totalEpisodes"
    }
}

/**
 * 将视频书籍剧集（含多个 .ts 分片的 HLS/M3U8 视频流、AES-128 加密流、伪装图片头 .ts 分片或直链视频）
 * 下载并合并为单个完整视频文件，保存到用户设置的「书籍保存位置」（AppConfig.defaultBookTreeUri）。
 */
object VideoBookExporter {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pendingQueues = ConcurrentHashMap<String, LinkedHashSet<String>>()
    private val queueLocks = ConcurrentHashMap<String, Any>()
    private val mutableStates = MutableStateFlow<Map<String, VideoBookExportProgress>>(emptyMap())
    val statesFlow: StateFlow<Map<String, VideoBookExportProgress>> = mutableStates.asStateFlow()

    private val knownExtensions = listOf("ts", "mp4", "mkv", "webm", "flv", "mov")

    fun isRunning(bookUrl: String): Boolean = activeJobs[bookUrl]?.isActive == true

    private fun resolveDisplayBookName(book: Book): String {
        val translated = BookTitleTranslator.resolveBookDisplayName(book.bookUrl, book.name)
        return BackupMediaStorage.sanitizeName(translated.ifBlank { book.name }, "视频")
    }

    private fun resolveDisplayChapterName(bookUrl: String, chapter: BookChapter, indexOneBased: Int): String {
        val raw = chapter.title.trim()
        val translated = if (raw.isNotEmpty()) {
            TranslateHistoryStore.findOfflineChapterTitle(bookUrl, chapter.index, raw)
                ?: BookTitleTranslator.getCached(raw)
                ?: raw
        } else {
            "第${indexOneBased}集"
        }
        return BackupMediaStorage.sanitizeName(translated, "第${indexOneBased}集")
    }

    private fun buildEpisodeBaseFileName(
        bookName: String,
        chapterName: String,
        singleEpisode: Boolean,
    ): String {
        return if (singleEpisode || chapterName == bookName) {
            bookName
        } else {
            BackupMediaStorage.sanitizeName("$bookName - $chapterName", chapterName)
        }
    }

    fun findExportedEpisodeUrls(book: Book, chapters: List<BookChapter>): Set<String> {
        val episodes = chapters.filterNot { it.isVolume }.ifEmpty { chapters }
        val total = episodes.size
        if (total == 0) return emptySet()
        val treeUriStr = AppConfig.defaultBookTreeUri
        if (treeUriStr.isNullOrBlank()) return emptySet()
        return runCatching {
            val rootDoc = FileDoc.fromUri(treeUriStr.toUri(), true)
            val bookName = resolveDisplayBookName(book)
            val singleEpisode = total == 1
            val targetFolder = if (singleEpisode) {
                rootDoc
            } else {
                rootDoc.find(bookName)?.takeIf { it.isDir } ?: return@runCatching emptySet()
            }
            val existingNonEmptyNames = targetFolder.list()
                .orEmpty()
                .asSequence()
                .filter { !it.isDir && it.size > 0L }
                .mapTo(HashSet()) { it.name }
            val result = LinkedHashSet<String>()
            episodes.forEachIndexed { idx, ch ->
                val epName = resolveDisplayChapterName(book.bookUrl, ch, idx + 1)
                val baseName = buildEpisodeBaseFileName(bookName, epName, singleEpisode)
                val exists = knownExtensions.any { ext -> "$baseName.$ext" in existingNonEmptyNames }
                if (exists) result.add(ch.url)
            }
            result
        }.getOrDefault(emptySet())
    }

    fun findExportedEpisodeFile(
        book: Book,
        allChapters: List<BookChapter>,
        chapter: BookChapter,
    ): FileDoc? {
        val episodes = allChapters.filterNot { it.isVolume }.ifEmpty { allChapters }
        val total = episodes.size
        if (total == 0) return null
        val idx = episodes.indexOfFirst { it.url == chapter.url }.takeIf { it >= 0 } ?: return null
        val treeUriStr = AppConfig.defaultBookTreeUri?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            val rootDoc = FileDoc.fromUri(treeUriStr.toUri(), true)
            val bookName = resolveDisplayBookName(book)
            val singleEpisode = total == 1
            val targetFolder = if (singleEpisode) {
                rootDoc
            } else {
                rootDoc.find(bookName)?.takeIf { it.isDir } ?: return@runCatching null
            }
            val epName = resolveDisplayChapterName(book.bookUrl, chapter, idx + 1)
            val baseName = buildEpisodeBaseFileName(bookName, epName, singleEpisode)
            for (ext in knownExtensions) {
                val found = targetFolder.find("$baseName.$ext")
                if (found != null && !found.isDir && found.size > 0L) return@runCatching found
            }
            null
        }.getOrNull()
    }

    fun countExportedEpisodes(book: Book, chapters: List<BookChapter>): Pair<Int, Int> {
        val episodes = chapters.filterNot { it.isVolume }.ifEmpty { chapters }
        val total = episodes.size
        if (total == 0) return 0 to 0
        return findExportedEpisodeUrls(book, chapters).size to total
    }

    fun stopExport(book: Book, allChapters: List<BookChapter>) {
        val bookUrl = book.bookUrl
        val lock = queueLocks.getOrPut(bookUrl) { Any() }
        synchronized(lock) {
            pendingQueues.remove(bookUrl)?.clear()
        }
        val existing = activeJobs.remove(bookUrl)
        if (existing?.isActive == true) {
            existing.cancel()
        }
        val (done, total) = countExportedEpisodes(book, allChapters)
        updateState(
            bookUrl,
            VideoBookExportProgress(
                running = false,
                completedEpisodes = done,
                totalEpisodes = total,
            ),
        )
        appCtx.toastOnUi("已停止视频合并缓存")
    }

    fun startOrCancelExport(
        source: BaseSource?,
        book: Book,
        chapters: List<BookChapter>,
    ) {
        if (isRunning(book.bookUrl)) {
            stopExport(book, chapters)
            return
        }
        enqueueEpisodes(source, book, chapters, chapters)
    }

    fun enqueueEpisodes(
        source: BaseSource?,
        book: Book,
        allChapters: List<BookChapter>,
        targetChapters: List<BookChapter>,
    ) {
        val bookUrl = book.bookUrl
        val defaultBookTreeUri = AppConfig.defaultBookTreeUri
        if (defaultBookTreeUri.isNullOrBlank()) {
            throw NoBooksDirException()
        }

        val allEpisodes = allChapters.filterNot { it.isVolume }.ifEmpty { allChapters }
        val targets = targetChapters.filterNot { it.isVolume }.ifEmpty { targetChapters }
        if (allEpisodes.isEmpty() || targets.isEmpty()) {
            appCtx.toastOnUi("未获取到可缓存的视频剧集")
            return
        }

        val lock = queueLocks.getOrPut(bookUrl) { Any() }
        var addedCount = 0
        val queueSnapshot: Set<String>
        synchronized(lock) {
            val q = pendingQueues.getOrPut(bookUrl) { LinkedHashSet() }
            for (ch in targets) {
                if (q.add(ch.url)) addedCount++
            }
            queueSnapshot = q.toSet()
        }

        if (activeJobs[bookUrl]?.isActive == true) {
            mutableStates.update { currentMap ->
                val cur = currentMap[bookUrl] ?: VideoBookExportProgress(running = true)
                currentMap + (
                    bookUrl to cur.copy(
                        running = true,
                        totalEpisodes = (cur.completedEpisodes + queueSnapshot.size + (if (cur.activeUrl != null) 1 else 0))
                            .coerceAtLeast(cur.totalEpisodes),
                        queuedUrls = queueSnapshot,
                    )
                )
            }
            appCtx.toastOnUi(
                if (addedCount > 0) "已追加 $addedCount 集到下载列表" else "所选剧集已在下载列表中"
            )
            return
        }

        val initialTotal = queueSnapshot.size
        updateState(
            bookUrl,
            VideoBookExportProgress(
                running = true,
                completedEpisodes = 0,
                totalEpisodes = initialTotal,
                queuedUrls = queueSnapshot,
            ),
        )
        appCtx.toastOnUi("已将 ${targets.size} 集加入视频下载列表…")

        val episodeIndexByUrl = HashMap<String, Pair<Int, BookChapter>>(allEpisodes.size)
        allEpisodes.forEachIndexed { idx, ch ->
            episodeIndexByUrl[ch.url] = idx to ch
        }

        val job = scope.launch {
            var completed = 0
            var totalPlanned = initialTotal
            try {
                val rootDoc = FileDoc.fromUri(defaultBookTreeUri.toUri(), true)
                val bookName = resolveDisplayBookName(book)
                val singleEpisode = allEpisodes.size == 1
                val targetFolder = if (singleEpisode) {
                    rootDoc
                } else {
                    rootDoc.createFolderIfNotExist(bookName)
                }
                val existingNonEmptyNames = targetFolder.list()
                    .orEmpty()
                    .asSequence()
                    .filter { !it.isDir && it.size > 0L }
                    .mapTo(HashSet()) { it.name }

                while (true) {
                    coroutineContext.ensureActive()
                    var nextUrl: String? = null
                    var remainingSnapshot: Set<String> = emptySet()
                    synchronized(lock) {
                        val q = pendingQueues[bookUrl]
                        if (!q.isNullOrEmpty()) {
                            val iter = q.iterator()
                            nextUrl = iter.next()
                            iter.remove()
                            remainingSnapshot = q.toSet()
                        }
                    }
                    val activeUrl = nextUrl ?: break
                    totalPlanned = maxOf(totalPlanned, completed + 1 + remainingSnapshot.size)
                    val pair = episodeIndexByUrl[activeUrl]
                    if (pair == null) {
                        completed++
                        continue
                    }
                    val (idx, chapter) = pair
                    val epName = resolveDisplayChapterName(bookUrl, chapter, idx + 1)
                    val baseName = buildEpisodeBaseFileName(bookName, epName, singleEpisode)

                    val alreadySaved = knownExtensions.any { ext ->
                        "$baseName.$ext" in existingNonEmptyNames
                    }
                    if (alreadySaved) {
                        completed++
                        updateState(
                            bookUrl,
                            VideoBookExportProgress(
                                running = true,
                                completedEpisodes = completed,
                                totalEpisodes = totalPlanned,
                                currentEpisodeTitle = epName,
                                queuedUrls = remainingSnapshot,
                                activeUrl = null,
                            ),
                        )
                        continue
                    }

                    updateState(
                        bookUrl,
                        VideoBookExportProgress(
                            running = true,
                            completedEpisodes = completed,
                            totalEpisodes = totalPlanned,
                            currentEpisodeTitle = epName,
                            queuedUrls = remainingSnapshot,
                            activeUrl = activeUrl,
                        ),
                    )

                    exportSingleEpisode(
                        bookUrl = bookUrl,
                        source = source,
                        book = book,
                        chapter = chapter,
                        epName = epName,
                        baseName = baseName,
                        targetFolder = targetFolder,
                        completedSoFar = completed,
                        totalEpisodes = totalPlanned,
                    )
                    knownExtensions.forEach { ext ->
                        if (targetFolder.find("$baseName.$ext")?.let { !it.isDir && it.size > 0L } == true) {
                            existingNonEmptyNames.add("$baseName.$ext")
                        }
                    }
                    completed++
                    val latestRemaining = synchronized(lock) { pendingQueues[bookUrl]?.toSet().orEmpty() }
                    totalPlanned = maxOf(totalPlanned, completed + latestRemaining.size)
                    updateState(
                        bookUrl,
                        VideoBookExportProgress(
                            running = true,
                            completedEpisodes = completed,
                            totalEpisodes = totalPlanned,
                            currentEpisodeTitle = epName,
                            queuedUrls = latestRemaining,
                            activeUrl = null,
                        ),
                    )
                }

                val (doneAll, totalAll) = countExportedEpisodes(book, allChapters)
                updateState(
                    bookUrl,
                    VideoBookExportProgress(
                        running = false,
                        completedEpisodes = doneAll,
                        totalEpisodes = totalAll,
                    ),
                )
                appCtx.toastOnUi("视频合并缓存完成，已保存至书籍保存位置")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                AppLog.put("视频合并导出失败: ${e.localizedMessage}", e)
                val (doneAll, totalAll) = countExportedEpisodes(book, allChapters)
                updateState(
                    bookUrl,
                    VideoBookExportProgress(
                        running = false,
                        completedEpisodes = doneAll,
                        totalEpisodes = totalAll,
                        error = e.localizedMessage ?: "导出失败",
                    ),
                )
                appCtx.toastOnUi("视频合并缓存失败：${e.localizedMessage ?: "未知错误"}")
            } finally {
                synchronized(lock) {
                    pendingQueues.remove(bookUrl)?.clear()
                }
                activeJobs.remove(bookUrl)
            }
        }
        activeJobs[bookUrl] = job
    }

    private suspend fun exportSingleEpisode(
        bookUrl: String,
        source: BaseSource?,
        book: Book,
        chapter: BookChapter,
        epName: String,
        baseName: String,
        targetFolder: FileDoc,
        completedSoFar: Int,
        totalEpisodes: Int,
    ) {
        // 优先复用应用专属安卓目录下已自动缓存的文件/分片，避免重复走网络下载
        val cachedLocal = VideoDownloadCache.getCachedVideoFile(book, chapter, null)
        if (cachedLocal != null && cachedLocal.isFile && cachedLocal.length() > 0L) {
            if (cachedLocal.extension.equals("m3u8", ignoreCase = true)) {
                mergeLocalCachedM3u8ToDoc(
                    bookUrl = bookUrl,
                    m3u8File = cachedLocal,
                    epName = epName,
                    baseName = baseName,
                    targetFolder = targetFolder,
                    completedSoFar = completedSoFar,
                    totalEpisodes = totalEpisodes,
                )
                return
            } else {
                val ext = cachedLocal.extension.lowercase().ifBlank { "mp4" }
                val outDoc = targetFolder.createFileIfNotExist("$baseName.$ext")
                outDoc.openOutputStream().getOrThrow().let { rawOut ->
                    BufferedOutputStream(rawOut, 256 * 1024).use { bos ->
                        cachedLocal.inputStream().buffered(256 * 1024).use { input ->
                            input.copyTo(bos, 64 * 1024)
                        }
                        bos.flush()
                    }
                }
                return
            }
        }

        val (playUrl, headers) = VideoDownloadCache.resolvePlayableUrlAndHeaders(source, book, chapter)
        if (playUrl.substringBefore('?').substringBefore('#').endsWith(".m3u8", ignoreCase = true)) {
            val playlistText = fetchText(playUrl, headers)
            downloadAndMergeM3u8ToDoc(
                bookUrl = bookUrl,
                playlistUrl = playUrl,
                playlistText = playlistText,
                headers = headers,
                epName = epName,
                baseName = baseName,
                targetFolder = targetFolder,
                completedSoFar = completedSoFar,
                totalEpisodes = totalEpisodes,
            )
            return
        }

        val reqBuilder = Request.Builder().url(playUrl)
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            if (contentType.contains("mpegurl") || contentType.contains("m3u8")) {
                val playlistText = resp.body.string()
                downloadAndMergeM3u8ToDoc(
                    bookUrl = bookUrl,
                    playlistUrl = playUrl,
                    playlistText = playlistText,
                    headers = headers,
                    epName = epName,
                    baseName = baseName,
                    targetFolder = targetFolder,
                    completedSoFar = completedSoFar,
                    totalEpisodes = totalEpisodes,
                )
                return
            }
            resp.body.byteStream().use { input ->
                val probe = ByteArray(32 * 1024)
                val firstRead = input.read(probe)
                if (firstRead <= 0) throw IOException("视频响应内容为空")
                val sample = String(probe, 0, minOf(firstRead, 256), Charsets.UTF_8).trimStart()
                if (sample.startsWith("#EXTM3U", ignoreCase = true)) {
                    val baos = ByteArrayOutputStream()
                    baos.write(probe, 0, firstRead)
                    while (true) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        val r = input.read(probe)
                        if (r == -1) break
                        baos.write(probe, 0, r)
                    }
                    downloadAndMergeM3u8ToDoc(
                        bookUrl = bookUrl,
                        playlistUrl = playUrl,
                        playlistText = baos.toString(Charsets.UTF_8.name()),
                        headers = headers,
                        epName = epName,
                        baseName = baseName,
                        targetFolder = targetFolder,
                        completedSoFar = completedSoFar,
                        totalEpisodes = totalEpisodes,
                    )
                    return
                }

                val ext = guessDirectExtension(playUrl, contentType)
                val outDoc = targetFolder.createFileIfNotExist("$baseName.$ext")
                var written = 0L
                var lastEmit = 0L
                outDoc.openOutputStream().getOrThrow().let { rawOut ->
                    BufferedOutputStream(rawOut, 512 * 1024).use { out ->
                        out.write(probe, 0, firstRead)
                        written += firstRead
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            val r = input.read(buf)
                            if (r == -1) break
                            out.write(buf, 0, r)
                            written += r
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L) {
                                lastEmit = now
                                updateState(
                                    bookUrl,
                                    VideoBookExportProgress(
                                        running = true,
                                        completedEpisodes = completedSoFar,
                                        totalEpisodes = totalEpisodes,
                                        currentEpisodeTitle = epName,
                                        writtenBytes = written,
                                    ),
                                )
                            }
                        }
                        out.flush()
                    }
                }
            }
        }
    }

    private data class HlsKeySpec(
        val keyBytes: ByteArray,
        val explicitIv: ByteArray?,
    )

    private data class HlsSegmentTask(
        val sequenceNumber: Long,
        val url: String,
        val keySpec: HlsKeySpec?,
    )

    private suspend fun mergeLocalCachedM3u8ToDoc(
        bookUrl: String,
        m3u8File: File,
        epName: String,
        baseName: String,
        targetFolder: FileDoc,
        completedSoFar: Int,
        totalEpisodes: Int,
    ) {
        val lines = m3u8File.readLines()
        var mediaSeq = 0L
        var currentKey: HlsKeySpec? = null
        var initMapFile: File? = null
        val segTasks = ArrayList<Triple<Long, File, HlsKeySpec?>>()
        val uriAttrRegex = Regex("""URI="([^"]+)"""")
        val ivAttrRegex = Regex("""IV=0x([0-9a-fA-F]+)""")

        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:", ignoreCase = true) -> {
                    mediaSeq = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                }
                line.startsWith("#EXT-X-MAP:", ignoreCase = true) -> {
                    val uriStr = uriAttrRegex.find(line)?.groupValues?.getOrNull(1)
                    if (!uriStr.isNullOrBlank()) {
                        initMapFile = resolveLocalUriOrSibling(m3u8File.parentFile, uriStr)
                    }
                }
                line.startsWith("#EXT-X-KEY:", ignoreCase = true) -> {
                    if (line.contains("METHOD=NONE", ignoreCase = true)) {
                        currentKey = null
                    } else if (line.contains("METHOD=AES-128", ignoreCase = true)) {
                        val keyUri = uriAttrRegex.find(line)?.groupValues?.getOrNull(1)
                        val ivHex = ivAttrRegex.find(line)?.groupValues?.getOrNull(1)
                        val keyFile = keyUri?.let { resolveLocalUriOrSibling(m3u8File.parentFile, it) }
                        if (keyFile != null && keyFile.isFile) {
                            currentKey = HlsKeySpec(
                                keyBytes = keyFile.readBytes(),
                                explicitIv = ivHex?.let(::hexToSixteenBytes),
                            )
                        }
                    }
                }
                !line.startsWith("#") -> {
                    val segFile = resolveLocalUriOrSibling(m3u8File.parentFile, line)
                    if (segFile != null && segFile.isFile) {
                        segTasks.add(Triple(mediaSeq + segTasks.size, segFile, currentKey))
                    }
                }
            }
        }
        if (segTasks.isEmpty()) throw IOException("本地分片列表为空")

        val ext = if (initMapFile != null) "mp4" else "ts"
        val outDoc = targetFolder.createFileIfNotExist("$baseName.$ext")
        var written = 0L
        outDoc.openOutputStream().getOrThrow().let { rawOut ->
            BufferedOutputStream(rawOut, 512 * 1024).use { out ->
                if (initMapFile != null && initMapFile.isFile) {
                    val initBytes = initMapFile.readBytes()
                    out.write(initBytes)
                    written += initBytes.size
                }
                segTasks.forEachIndexed { idx, (seq, file, keySpec) ->
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    val rawBytes = file.readBytes()
                    val decrypted = if (keySpec != null) decryptAes128Segment(rawBytes, keySpec, seq) else rawBytes
                    val startOffset = if (initMapFile == null) findMpegTsSyncOffset(decrypted) else 0
                    val len = decrypted.size - startOffset
                    if (len > 0) {
                        out.write(decrypted, startOffset, len)
                        written += len
                    }
                    if ((idx + 1) % 10 == 0 || idx == segTasks.lastIndex) {
                        updateState(
                            bookUrl,
                            VideoBookExportProgress(
                                running = true,
                                completedEpisodes = completedSoFar,
                                totalEpisodes = totalEpisodes,
                                currentEpisodeTitle = epName,
                                segmentCurrent = idx + 1,
                                segmentTotal = segTasks.size,
                                writtenBytes = written,
                            ),
                        )
                    }
                }
                out.flush()
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun downloadAndMergeM3u8ToDoc(
        bookUrl: String,
        playlistUrl: String,
        playlistText: String,
        headers: Map<String, String>,
        epName: String,
        baseName: String,
        targetFolder: FileDoc,
        completedSoFar: Int,
        totalEpisodes: Int,
    ) = coroutineScope {
        var baseUrl = playlistUrl
        var lines = playlistText.lines()

        // 若为 Master Playlist (#EXT-X-STREAM-INF)，优选最高码率或首个有效子流
        if (lines.any { it.trim().startsWith("#EXT-X-STREAM-INF", ignoreCase = true) }) {
            val bwRegex = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)
            var bestBw = -1L
            var bestVariant: String? = null
            var pendingBw = 0L
            for (raw in lines) {
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) continue
                if (trimmed.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                    pendingBw = bwRegex.find(trimmed)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                } else if (!trimmed.startsWith("#")) {
                    if (bestVariant == null || pendingBw > bestBw) {
                        bestBw = pendingBw
                        bestVariant = trimmed
                    }
                    pendingBw = 0L
                }
            }
            val chosen = bestVariant ?: throw IOException("未找到有效 M3U8 子流")
            baseUrl = NetworkUtils.getAbsoluteURL(playlistUrl, chosen)
            lines = fetchText(baseUrl, headers).lines()
        }

        val uriAttrRegex = Regex("""URI="([^"]+)"""")
        val ivAttrRegex = Regex("""IV=0x([0-9a-fA-F]+)""")
        val keyCache = HashMap<String, ByteArray>()
        var mediaSeq = 0L
        var currentKey: HlsKeySpec? = null
        var initMapUrl: String? = null
        val tasks = ArrayList<HlsSegmentTask>()

        for (raw in lines) {
            coroutineContext.ensureActive()
            val line = raw.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:", ignoreCase = true) -> {
                    mediaSeq = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                }
                line.startsWith("#EXT-X-MAP:", ignoreCase = true) -> {
                    val mapRel = uriAttrRegex.find(line)?.groupValues?.getOrNull(1)
                    if (!mapRel.isNullOrBlank()) {
                        initMapUrl = NetworkUtils.getAbsoluteURL(baseUrl, mapRel)
                    }
                }
                line.startsWith("#EXT-X-KEY:", ignoreCase = true) -> {
                    if (line.contains("METHOD=NONE", ignoreCase = true)) {
                        currentKey = null
                    } else if (line.contains("METHOD=AES-128", ignoreCase = true)) {
                        val keyRel = uriAttrRegex.find(line)?.groupValues?.getOrNull(1)
                        val ivHex = ivAttrRegex.find(line)?.groupValues?.getOrNull(1)
                        if (!keyRel.isNullOrBlank()) {
                            val fullKeyUrl = NetworkUtils.getAbsoluteURL(baseUrl, keyRel)
                            val keyBytes = keyCache.getOrPut(fullKeyUrl) {
                                fetchBytesWithRetry(fullKeyUrl, headers)
                            }
                            currentKey = HlsKeySpec(
                                keyBytes = keyBytes,
                                explicitIv = ivHex?.let(::hexToSixteenBytes),
                            )
                        }
                    }
                }
                !line.startsWith("#") -> {
                    val segUrl = NetworkUtils.getAbsoluteURL(baseUrl, line)
                    tasks.add(HlsSegmentTask(mediaSeq + tasks.size, segUrl, currentKey))
                }
            }
        }

        if (tasks.isEmpty()) {
            throw IOException("M3U8 分片列表为空")
        }

        val totalSegs = tasks.size
        val isFmp4 = initMapUrl != null
        val ext = if (isFmp4) "mp4" else "ts"
        val outDoc = targetFolder.createFileIfNotExist("$baseName.$ext")
        val workerDispatcher = Dispatchers.IO.limitedParallelism(6)
        val maxWindow = 10

        updateState(
            bookUrl,
            VideoBookExportProgress(
                running = true,
                completedEpisodes = completedSoFar,
                totalEpisodes = totalEpisodes,
                currentEpisodeTitle = epName,
                segmentCurrent = 0,
                segmentTotal = totalSegs,
            ),
        )

        var writtenBytes = 0L
        outDoc.openOutputStream().getOrThrow().let { rawOut ->
            BufferedOutputStream(rawOut, 512 * 1024).use { out ->
                if (initMapUrl != null) {
                    val initBytes = fetchBytesWithRetry(initMapUrl, headers)
                    out.write(initBytes)
                    writtenBytes += initBytes.size
                }

                val queue = ArrayDeque<Deferred<ByteArray>>(maxWindow + 2)
                var nextIdx = 0
                var doneSegs = 0

                fun submitWindow(cs: CoroutineScope) {
                    while (nextIdx < totalSegs && queue.size < maxWindow) {
                        val task = tasks[nextIdx]
                        queue.addLast(
                            cs.async(workerDispatcher) {
                                val raw = fetchBytesWithRetry(task.url, headers)
                                if (task.keySpec != null) {
                                    decryptAes128Segment(raw, task.keySpec, task.sequenceNumber)
                                } else {
                                    raw
                                }
                            }
                        )
                        nextIdx++
                    }
                }

                try {
                    submitWindow(this)
                    while (queue.isNotEmpty()) {
                        coroutineContext.ensureActive()
                        val segBytes = queue.removeFirst().await()
                        submitWindow(this)

                        val offset = if (!isFmp4) findMpegTsSyncOffset(segBytes) else 0
                        val len = segBytes.size - offset
                        if (len > 0) {
                            out.write(segBytes, offset, len)
                            writtenBytes += len
                        }
                        doneSegs++
                        updateState(
                            bookUrl,
                            VideoBookExportProgress(
                                running = true,
                                completedEpisodes = completedSoFar,
                                totalEpisodes = totalEpisodes,
                                currentEpisodeTitle = epName,
                                segmentCurrent = doneSegs,
                                segmentTotal = totalSegs,
                                writtenBytes = writtenBytes,
                            ),
                        )
                    }
                    out.flush()
                } catch (e: CancellationException) {
                    queue.forEach { it.cancel() }
                    throw e
                } catch (t: Throwable) {
                    queue.forEach { it.cancel() }
                    throw t
                }
            }
        }
    }

    /**
     * 自动剥离部分视频源伪装在 .ts 分片头部的 PNG/JPG/GIF 伪装字节，对齐到合法 188 字节 MPEG-TS 0x47 同步包。
     */
    private fun findMpegTsSyncOffset(bytes: ByteArray): Int {
        val size = bytes.size
        if (size < 188) return 0
        if (bytes[0] == 0x47.toByte() && (size < 376 || bytes[188] == 0x47.toByte())) {
            return 0
        }
        val maxScan = minOf(size - 188, 8192)
        for (i in 0..maxScan) {
            if (bytes[i] == 0x47.toByte() && bytes[i + 188] == 0x47.toByte()) {
                if (i + 376 >= size || bytes[i + 376] == 0x47.toByte()) {
                    return i
                }
            }
        }
        return 0
    }

    private fun decryptAes128Segment(cipherBytes: ByteArray, spec: HlsKeySpec, seq: Long): ByteArray {
        if (spec.keyBytes.size != 16 || cipherBytes.isEmpty()) return cipherBytes
        val iv = spec.explicitIv ?: ByteBuffer.allocate(16).putLong(8, seq).array()
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(spec.keyBytes, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(cipherBytes)
    }

    private fun hexToSixteenBytes(hex: String): ByteArray {
        val clean = hex.trim().padStart(32, '0').takeLast(32)
        val out = ByteArray(16)
        for (i in 0 until 16) {
            out[i] = clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }

    private fun resolveLocalUriOrSibling(parentDir: File?, ref: String): File? {
        if (ref.startsWith("file://", ignoreCase = true)) {
            val path = Uri.parse(ref).path
            if (!path.isNullOrEmpty()) return File(path)
        }
        return if (parentDir != null) File(parentDir, ref) else null
    }

    private fun fetchText(url: String, headers: Map<String, String>): String {
        val req = Request.Builder().url(url).apply {
            headers.forEach { (k, v) -> header(k, v) }
        }.build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            return resp.body.string()
        }
    }

    private fun fetchBytesWithRetry(url: String, headers: Map<String, String>, maxRetries: Int = 2): ByteArray {
        var lastErr: Throwable? = null
        for (attempt in 0..maxRetries) {
            try {
                val req = Request.Builder().url(url).apply {
                    headers.forEach { (k, v) -> header(k, v) }
                }.build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                    return resp.body.bytes()
                }
            } catch (e: Throwable) {
                lastErr = e
            }
        }
        throw lastErr ?: IOException("下载分片失败")
    }

    private fun guessDirectExtension(url: String, contentType: String): String {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            path.endsWith(".mkv") || contentType.contains("matroska") -> "mkv"
            path.endsWith(".webm") || contentType.contains("webm") -> "webm"
            path.endsWith(".flv") || contentType.contains("flv") -> "flv"
            path.endsWith(".mov") || contentType.contains("quicktime") -> "mov"
            path.endsWith(".ts") -> "ts"
            else -> "mp4"
        }
    }

    private fun updateState(bookUrl: String, progress: VideoBookExportProgress) {
        mutableStates.update { it + (bookUrl to progress) }
    }
}
