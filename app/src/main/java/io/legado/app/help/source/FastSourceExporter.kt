package io.legado.app.help.source

import android.app.ActivityManager
import android.content.Context
import android.database.AbstractWindowedCursor
import android.database.Cursor
import android.database.CursorWindow
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.DocumentsContract
import androidx.sqlite.db.SimpleSQLiteQuery
import com.google.gson.stream.JsonWriter
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssSource
import io.legado.app.utils.RealPathUtil
import io.legado.app.utils.isContentScheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import splitties.init.appCtx
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.OutputStreamWriter

/**
 * 多核并行 + 动态内存分块 + 零反射直写导出引擎：
 * 1. 根据设备可用堆内存、系统物理内存（RAM）与 CPU 核心数动态计算单批条数与并发窗口，不再写死 150 条；
 * 2. 在 Android 9+ 上自动为大批量游标扩容 CursorWindow（最高 16MB），避免默认 2MB 窗口越界重扫；
 * 3. 绕过 Room TypeConverter 对 6 个规则字段的 GSON 反序列化/重序列化，直接原样输出 JSON。
 */
object FastSourceExporter {

    // SQLite 兼容全版本单语句参数安全上限为 900（< 999）
    private const val SQLITE_SAFE_MAX_VARS = 900
    private const val PROGRESS_EMIT_INTERVAL_MS = 75L

    private data class ExportTuning(
        val bookChunkSize: Int,
        val rssChunkSize: Int,
        val parallelism: Int,
        val maxInFlightChunks: Int,
        val streamBufferBytes: Int,
        val cursorWindowBytes: Long,
    )

    private fun computeDynamicTuning(totalCount: Int): ExportTuning {
        val cores = Runtime.getRuntime().availableProcessors().coerceIn(4, 12)
        val runtime = Runtime.getRuntime()
        val maxHeapMb = (runtime.maxMemory() / (1024L * 1024L)).coerceAtLeast(128L)
        val freeAllowanceMb = ((runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())) / (1024L * 1024L))
            .coerceAtLeast(64L)
        val sysRamGb = runCatching {
            val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            (info.totalMem / (1024L * 1024L * 1024L)).toInt()
        }.getOrDefault(6)

        val highMemoryDevice = maxHeapMb >= 384L || sysRamGb >= 8
        val targetBookChunk = when {
            totalCount <= 600 -> totalCount.coerceAtLeast(1)
            highMemoryDevice && freeAllowanceMb >= 180L -> SQLITE_SAFE_MAX_VARS
            freeAllowanceMb >= 100L -> 600
            else -> 350
        }.coerceAtMost(SQLITE_SAFE_MAX_VARS)

        val parallelism = if (highMemoryDevice) cores.coerceIn(6, 10) else cores.coerceIn(4, 6)
        val targetRssChunk = when {
            totalCount <= 800 -> totalCount.coerceAtLeast(1)
            highMemoryDevice -> (totalCount / parallelism).coerceIn(600, 2500)
            else -> (totalCount / parallelism).coerceIn(300, 1000)
        }
        val inFlight = if (highMemoryDevice) (parallelism * 2).coerceIn(12, 20) else (parallelism * 2).coerceIn(8, 12)
        val streamBuf = if (highMemoryDevice) 2 * 1024 * 1024 else 1024 * 1024
        val windowBytes = if (highMemoryDevice) 16L * 1024L * 1024L else 8L * 1024L * 1024L

        return ExportTuning(
            bookChunkSize = targetBookChunk,
            rssChunkSize = targetRssChunk,
            parallelism = parallelism,
            maxInFlightChunks = inFlight,
            streamBufferBytes = streamBuf,
            cursorWindowBytes = windowBytes,
        )
    }

    private const val BOOK_SOURCE_SELECT_PREFIX = """
        SELECT
            bookSourceUrl, bookSourceName, bookSourceGroup, bookSourceType, bookUrlPattern,
            customOrder, enabled, enabledExplore, jsLib, enabledCookieJar,
            concurrentRate, header, loginUrl, loginUi, loginCheckJs,
            coverDecodeJs, bookSourceComment, variableComment, lastUpdateTime, respondTime,
            weight, exploreUrl, exploreScreen, ruleExplore, searchUrl,
            ruleSearch, ruleBookInfo, ruleToc, ruleContent, ruleReview,
            mainJs, eventListener, customButton
        FROM book_sources
        WHERE bookSourceUrl IN (
    """

    fun openTargetOutputStream(context: Context, uri: Uri): OutputStream {
        return if (uri.isContentScheme()) {
            context.contentResolver.openOutputStream(uri, "wt")
                ?: context.contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("无法打开目标文件输出流")
        } else {
            val path = RealPathUtil.getPath(context, uri)
                ?: uri.path
                ?: throw IllegalStateException("无法解析保存路径")
            val dest = File(path)
            dest.parentFile?.mkdirs()
            FileOutputStream(dest, false)
        }
    }

    fun cleanupPartialUri(context: Context, uri: Uri) {
        runCatching {
            if (uri.isContentScheme()) {
                DocumentsContract.deleteDocument(context.contentResolver, uri)
            } else {
                val path = RealPathUtil.getPath(context, uri) ?: uri.path
                if (!path.isNullOrEmpty()) File(path).delete()
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun exportBookSourcesToStream(
        keys: List<String>,
        rawOutputStream: OutputStream,
        onProgress: (processed: Int, total: Int) -> Unit,
    ) = coroutineScope {
        val total = keys.size
        if (total == 0) {
            rawOutputStream.write("[]".toByteArray(Charsets.UTF_8))
            rawOutputStream.flush()
            return@coroutineScope
        }

        val tuning = computeDynamicTuning(total)
        val chunks = keys.chunked(tuning.bookChunkSize)
        val workerDispatcher = Dispatchers.IO.limitedParallelism(tuning.parallelism)

        BufferedOutputStream(rawOutputStream, tuning.streamBufferBytes).use { out ->
            out.write('['.code)
            val queue = ArrayDeque<Pair<Int, Deferred<ByteArray>>>(tuning.maxInFlightChunks + 2)
            var nextSubmitIndex = 0
            var writtenItems = 0
            var wroteAnyObject = false
            var lastEmitUptime = 0L

            fun submitUpToWindow(scope: CoroutineScope) {
                while (nextSubmitIndex < chunks.size && queue.size < tuning.maxInFlightChunks) {
                    val chunk = chunks[nextSubmitIndex]
                    val deferred = scope.async(workerDispatcher) {
                        serializeBookSourceChunk(chunk, tuning.cursorWindowBytes)
                    }
                    queue.addLast(chunk.size to deferred)
                    nextSubmitIndex++
                }
            }

            try {
                submitUpToWindow(this)
                while (queue.isNotEmpty()) {
                    coroutineContext.ensureActive()
                    val (chunkCount, deferred) = queue.removeFirst()
                    val chunkBytes = deferred.await()
                    submitUpToWindow(this)

                    if (chunkBytes.isNotEmpty()) {
                        if (wroteAnyObject) {
                            out.write(','.code)
                        }
                        out.write(chunkBytes)
                        wroteAnyObject = true
                    }
                    writtenItems = (writtenItems + chunkCount).coerceAtMost(total)
                    val now = SystemClock.uptimeMillis()
                    if (writtenItems >= total || now - lastEmitUptime >= PROGRESS_EMIT_INTERVAL_MS) {
                        lastEmitUptime = now
                        onProgress(writtenItems, total)
                    }
                }
                out.write(']'.code)
                out.flush()
            } catch (e: CancellationException) {
                queue.forEach { it.second.cancel() }
                throw e
            } catch (t: Throwable) {
                queue.forEach { it.second.cancel() }
                throw t
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun exportRssSourcesToStream(
        sources: List<RssSource>,
        rawOutputStream: OutputStream,
        onProgress: (processed: Int, total: Int) -> Unit,
    ) = coroutineScope {
        val total = sources.size
        if (total == 0) {
            rawOutputStream.write("[]".toByteArray(Charsets.UTF_8))
            rawOutputStream.flush()
            return@coroutineScope
        }

        val tuning = computeDynamicTuning(total)
        val chunks = sources.chunked(tuning.rssChunkSize)
        val workerDispatcher = Dispatchers.Default.limitedParallelism(tuning.parallelism)

        BufferedOutputStream(rawOutputStream, tuning.streamBufferBytes).use { out ->
            out.write('['.code)
            val queue = ArrayDeque<Pair<Int, Deferred<ByteArray>>>(tuning.maxInFlightChunks + 2)
            var nextSubmitIndex = 0
            var writtenItems = 0
            var wroteAnyObject = false
            var lastEmitUptime = 0L

            fun submitUpToWindow(scope: CoroutineScope) {
                while (nextSubmitIndex < chunks.size && queue.size < tuning.maxInFlightChunks) {
                    val chunk = chunks[nextSubmitIndex]
                    val deferred = scope.async(workerDispatcher) {
                        serializeRssSourceChunk(chunk)
                    }
                    queue.addLast(chunk.size to deferred)
                    nextSubmitIndex++
                }
            }

            try {
                submitUpToWindow(this)
                while (queue.isNotEmpty()) {
                    coroutineContext.ensureActive()
                    val (chunkCount, deferred) = queue.removeFirst()
                    val chunkBytes = deferred.await()
                    submitUpToWindow(this)

                    if (chunkBytes.isNotEmpty()) {
                        if (wroteAnyObject) {
                            out.write(','.code)
                        }
                        out.write(chunkBytes)
                        wroteAnyObject = true
                    }
                    writtenItems = (writtenItems + chunkCount).coerceAtMost(total)
                    val now = SystemClock.uptimeMillis()
                    if (writtenItems >= total || now - lastEmitUptime >= PROGRESS_EMIT_INTERVAL_MS) {
                        lastEmitUptime = now
                        onProgress(writtenItems, total)
                    }
                }
                out.write(']'.code)
                out.flush()
            } catch (e: CancellationException) {
                queue.forEach { it.second.cancel() }
                throw e
            } catch (t: Throwable) {
                queue.forEach { it.second.cancel() }
                throw t
            }
        }
    }

    private fun serializeBookSourceChunk(keys: List<String>, cursorWindowBytes: Long): ByteArray {
        if (keys.isEmpty()) return ByteArray(0)
        val sql = buildString(BOOK_SOURCE_SELECT_PREFIX.length + keys.size * 2 + 4) {
            append(BOOK_SOURCE_SELECT_PREFIX)
            for (i in keys.indices) {
                if (i > 0) append(',')
                append('?')
            }
            append(')')
        }
        val args = Array<Any>(keys.size) { keys[it] }
        val perRowMap = HashMap<String, ByteArray>(keys.size * 2)
        val rowBuffer = ByteArrayOutputStream(8 * 1024)

        val db = appDb.openHelper.readableDatabase
        db.query(SimpleSQLiteQuery(sql, args)).use { cursor ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && keys.size > 200 && cursor is AbstractWindowedCursor) {
                runCatching {
                    cursor.window = CursorWindow("fast_export", cursorWindowBytes)
                }
            }
            while (cursor.moveToNext()) {
                val url = cursor.getString(0) ?: continue
                rowBuffer.reset()
                OutputStreamWriter(rowBuffer, Charsets.UTF_8).use { osw ->
                    JsonWriter(osw).apply {
                        isHtmlSafe = false
                    }.use { writer ->
                        writeBookSourceCursorRow(cursor, writer, url)
                    }
                }
                perRowMap[url] = rowBuffer.toByteArray()
            }
        }

        if (perRowMap.isEmpty()) return ByteArray(0)
        var totalSize = 0
        var count = 0
        for (key in keys) {
            val bytes = perRowMap[key] ?: continue
            totalSize += bytes.size
            count++
        }
        if (count == 0) return ByteArray(0)
        val joined = ByteArrayOutputStream(totalSize + count)
        var first = true
        for (key in keys) {
            val bytes = perRowMap[key] ?: continue
            if (!first) joined.write(','.code)
            joined.write(bytes)
            first = false
        }
        return joined.toByteArray()
    }

    private fun writeBookSourceCursorRow(cursor: Cursor, writer: JsonWriter, url: String) {
        writer.beginObject()
        writer.name("bookSourceUrl").value(url)
        writer.name("bookSourceName").value(cursor.getString(1).orEmpty())
        writeOptionalString(writer, "bookSourceGroup", cursor, 2)
        writer.name("bookSourceType").value(cursor.getInt(3))
        writeOptionalString(writer, "bookUrlPattern", cursor, 4)
        writer.name("customOrder").value(cursor.getInt(5))
        writer.name("enabled").value(cursor.getInt(6) != 0)
        writer.name("enabledExplore").value(cursor.getInt(7) != 0)
        writeOptionalString(writer, "jsLib", cursor, 8)
        if (!cursor.isNull(9)) {
            writer.name("enabledCookieJar").value(cursor.getInt(9) != 0)
        }
        writeOptionalString(writer, "concurrentRate", cursor, 10)
        writeOptionalString(writer, "header", cursor, 11)
        writeOptionalString(writer, "loginUrl", cursor, 12)
        writeOptionalString(writer, "loginUi", cursor, 13)
        writeOptionalString(writer, "loginCheckJs", cursor, 14)
        writeOptionalString(writer, "coverDecodeJs", cursor, 15)
        writeOptionalString(writer, "bookSourceComment", cursor, 16)
        writeOptionalString(writer, "variableComment", cursor, 17)
        writer.name("lastUpdateTime").value(cursor.getLong(18))
        writer.name("respondTime").value(cursor.getLong(19))
        writer.name("weight").value(cursor.getInt(20))
        writeOptionalString(writer, "exploreUrl", cursor, 21)
        writeOptionalString(writer, "exploreScreen", cursor, 22)
        writeRawRuleJson(writer, "ruleExplore", cursor, 23)
        writeOptionalString(writer, "searchUrl", cursor, 24)
        writeRawRuleJson(writer, "ruleSearch", cursor, 25)
        writeRawRuleJson(writer, "ruleBookInfo", cursor, 26)
        writeRawRuleJson(writer, "ruleToc", cursor, 27)
        writeRawRuleJson(writer, "ruleContent", cursor, 28)
        writeRawRuleJson(writer, "ruleReview", cursor, 29)
        writeOptionalString(writer, "mainJs", cursor, 30)
        writer.name("eventListener").value(cursor.getInt(31) != 0)
        writer.name("customButton").value(cursor.getInt(32) != 0)
        writer.endObject()
    }

    private fun writeOptionalString(writer: JsonWriter, name: String, cursor: Cursor, index: Int) {
        if (!cursor.isNull(index)) {
            val v = cursor.getString(index)
            if (v != null) {
                writer.name(name).value(v)
            }
        }
    }

    private fun writeRawRuleJson(writer: JsonWriter, name: String, cursor: Cursor, index: Int) {
        if (cursor.isNull(index)) return
        val raw = cursor.getString(index) ?: return
        val len = raw.length
        if (len < 2) return
        var start = 0
        while (start < len && raw[start] <= ' ') start++
        var end = len - 1
        while (end >= start && raw[end] <= ' ') end--
        if (end > start && raw[start] == '{' && raw[end] == '}') {
            writer.name(name)
            writer.jsonValue(if (start == 0 && end == len - 1) raw else raw.substring(start, end + 1))
        }
    }

    private fun serializeRssSourceChunk(chunk: List<RssSource>): ByteArray {
        if (chunk.isEmpty()) return ByteArray(0)
        val out = ByteArrayOutputStream(chunk.size * 1024)
        val singleBuf = ByteArrayOutputStream(2048)
        var first = true
        for (src in chunk) {
            singleBuf.reset()
            OutputStreamWriter(singleBuf, Charsets.UTF_8).use { osw ->
                JsonWriter(osw).apply {
                    isHtmlSafe = false
                }.use { writer ->
                    writeRssSourceObject(src, writer)
                }
            }
            if (!first) out.write(','.code)
            singleBuf.writeTo(out)
            first = false
        }
        return out.toByteArray()
    }

    private fun writeRssSourceObject(src: RssSource, writer: JsonWriter) {
        writer.beginObject()
        writer.name("sourceUrl").value(src.sourceUrl)
        writer.name("sourceName").value(src.sourceName)
        writer.name("sourceIcon").value(src.sourceIcon)
        src.sourceGroup?.let { writer.name("sourceGroup").value(it) }
        src.sourceComment?.let { writer.name("sourceComment").value(it) }
        writer.name("enabled").value(src.enabled)
        src.variableComment?.let { writer.name("variableComment").value(it) }
        src.jsLib?.let { writer.name("jsLib").value(it) }
        src.enabledCookieJar?.let { writer.name("enabledCookieJar").value(it) }
        src.concurrentRate?.let { writer.name("concurrentRate").value(it) }
        src.header?.let { writer.name("header").value(it) }
        src.loginUrl?.let { writer.name("loginUrl").value(it) }
        src.loginUi?.let { writer.name("loginUi").value(it) }
        src.loginCheckJs?.let { writer.name("loginCheckJs").value(it) }
        src.coverDecodeJs?.let { writer.name("coverDecodeJs").value(it) }
        src.sortUrl?.let { writer.name("sortUrl").value(it) }
        writer.name("singleUrl").value(src.singleUrl)
        writer.name("articleStyle").value(src.articleStyle)
        src.ruleArticles?.let { writer.name("ruleArticles").value(it) }
        src.ruleNextPage?.let { writer.name("ruleNextPage").value(it) }
        src.ruleTitle?.let { writer.name("ruleTitle").value(it) }
        src.rulePubDate?.let { writer.name("rulePubDate").value(it) }
        src.ruleDescription?.let { writer.name("ruleDescription").value(it) }
        src.ruleImage?.let { writer.name("ruleImage").value(it) }
        src.ruleLink?.let { writer.name("ruleLink").value(it) }
        src.ruleContent?.let { writer.name("ruleContent").value(it) }
        src.contentWhitelist?.let { writer.name("contentWhitelist").value(it) }
        src.contentBlacklist?.let { writer.name("contentBlacklist").value(it) }
        src.shouldOverrideUrlLoading?.let { writer.name("shouldOverrideUrlLoading").value(it) }
        src.style?.let { writer.name("style").value(it) }
        writer.name("enableJs").value(src.enableJs)
        writer.name("loadWithBaseUrl").value(src.loadWithBaseUrl)
        src.injectJs?.let { writer.name("injectJs").value(it) }
        src.preloadJs?.let { writer.name("preloadJs").value(it) }
        src.startHtml?.let { writer.name("startHtml").value(it) }
        src.startStyle?.let { writer.name("startStyle").value(it) }
        src.startJs?.let { writer.name("startJs").value(it) }
        writer.name("showWebLog").value(src.showWebLog)
        writer.name("lastUpdateTime").value(src.lastUpdateTime)
        writer.name("customOrder").value(src.customOrder)
        writer.name("type").value(src.type)
        writer.name("preload").value(src.preload)
        writer.name("cacheFirst").value(src.cacheFirst)
        src.searchUrl?.let { writer.name("searchUrl").value(it) }
        writer.endObject()
    }
}
