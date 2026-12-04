package io.legado.app.help.storage

import android.content.Context
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.cache.DiskCache
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.help.book.BookHelp
import io.legado.app.help.config.AppConfig
import io.legado.app.utils.ArchiveUtils
import io.legado.app.utils.FileUtils
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.externalFiles
import io.legado.app.utils.getPrefBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import splitties.init.appCtx
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class CacheUsageSnapshot(
    val imageBytes: Long = 0L,
    val nonBookshelfMediaBytes: Long = 0L,
    val webAndTempBytes: Long = 0L,
) {
    val totalBytes: Long
        get() = imageBytes + nonBookshelfMediaBytes + webAndTempBytes
}

/**
 * 智能浏览缓存管理器：
 * 1. 仅管理「图片浏览缓存（Glide）、未入书架的临时书籍/视频缓存、网页 HTTP/Shader 缓存及搜索发现临时列表」；
 * 2. 严格保护已加入书架的离线章节与视频下载，且绝不删除 WebView Cookie / LocalStorage 登录态；
 * 3. 当总占用达到设定额度时，按文件最后修改时间从最旧开始清理，直至回落到额度的 80%。
 */
object SmartCacheCleaner {

    private const val MIN_AUTO_TRIM_INTERVAL_MS = 5 * 60 * 1000L
    private const val TARGET_RATIO_AFTER_TRIM = 0.80
    private val WEBVIEW_SAFE_CACHE_SUBDIRS = listOf(
        "Default/Cache",
        "Default/Code Cache",
        "Default/GPUCache",
        "Default/GrShaderCache",
        "Default/ShaderCache",
        "Cache",
        "Code Cache",
        "GPUCache",
    )

    private val running = AtomicBoolean(false)
    private val lastAutoTrimAt = AtomicLong(0L)
    private val bgScope = CoroutineScope(SupervisorJob() + IO)

    fun scheduleTrimInBackground(context: Context = appCtx, force: Boolean = false) {
        bgScope.launch {
            runCatching { trimToQuotaIfNeeded(context.applicationContext, force = force) }
        }
    }

    suspend fun measureUsage(context: Context = appCtx): CacheUsageSnapshot = withContext(IO) {
        val appContext = context.applicationContext
        val imageBytes = dirSize(glideCacheDir(appContext))
        val nonBookshelfMediaBytes = collectNonBookshelfMediaRoots(appContext).sumOf(::dirSize)
        val webAndTempBytes = collectWebAndTempRoots(appContext).sumOf(::dirSize)
        CacheUsageSnapshot(
            imageBytes = imageBytes,
            nonBookshelfMediaBytes = nonBookshelfMediaBytes,
            webAndTempBytes = webAndTempBytes,
        )
    }

    suspend fun trimToQuotaIfNeeded(
        context: Context = appCtx,
        force: Boolean = false,
    ): Long = withContext(IO) {
        val appContext = context.applicationContext
        val quotaMb = AppConfig.autoCacheQuotaMb
        if (quotaMb <= 0) return@withContext 0L

        val now = System.currentTimeMillis()
        if (!force && now - lastAutoTrimAt.get() < MIN_AUTO_TRIM_INTERVAL_MS) {
            return@withContext 0L
        }
        if (!running.compareAndSet(false, true)) {
            return@withContext 0L
        }
        try {
            lastAutoTrimAt.set(now)
            clearExpiredBrowseRecords(appContext, now)

            val quotaBytes = quotaMb * 1024L * 1024L
            val targetBytes = (quotaBytes * TARGET_RATIO_AFTER_TRIM).toLong()

            val evictableFiles = collectEvictableFiles(appContext)
            var currentTotal = evictableFiles.sumOf { it.length }
            if (currentTotal <= quotaBytes) {
                return@withContext 0L
            }

            // 按时间从最旧开始清理，直到回到额度的 80%
            evictableFiles.sortBy { it.lastModified }
            var freed = 0L
            for (entry in evictableFiles) {
                if (currentTotal <= targetBytes) break
                if (entry.file.delete()) {
                    currentTotal -= entry.length
                    freed += entry.length
                }
            }
            pruneEmptyDirs(collectNonBookshelfMediaRoots(appContext))
            pruneEmptyDirs(collectWebAndTempRoots(appContext))
            freed
        } finally {
            running.set(false)
        }
    }

    /**
     * 安全一键清理临时浏览缓存：
     * - 清空 Glide 图片浏览缓存、未入书架的孤立书籍/视频缓存、WebView HTTP 缓存、过期搜索/发现列表；
     * - 保留书架离线缓存与 WebView 登录 Cookie，无需重启应用。
     */
    suspend fun clearBrowsingCache(context: Context = appCtx): Long = withContext(IO) {
        val appContext = context.applicationContext
        val before = measureUsage(appContext).totalBytes
        runCatching {
            val now = System.currentTimeMillis()
            appDb.cacheDao.clearDeadline(now)
            appDb.searchBookDao.clearExpired(now + 1L)
        }
        runCatching {
            Glide.get(appContext).clearDiskCache()
        }
        collectNonBookshelfMediaRoots(appContext).forEach { root ->
            runCatching { FileUtils.delete(root) }
        }
        collectWebAndTempRoots(appContext).forEach { root ->
            runCatching { FileUtils.delete(root) }
        }
        val after = measureUsage(appContext).totalBytes
        (before - after).coerceAtLeast(0L)
    }

    fun formatSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }

    private fun clearExpiredBrowseRecords(context: Context, now: Long) {
        runCatching {
            appDb.cacheDao.clearDeadline(now)
            if (context.getPrefBoolean(PreferKey.autoClearExpired, true)) {
                val clearTime = now - TimeUnit.DAYS.toMillis(1)
                appDb.searchBookDao.clearExpired(clearTime)
            }
        }
    }

    private fun glideCacheDir(context: Context): File {
        return File(context.cacheDir, DiskCache.Factory.DEFAULT_DISK_CACHE_DIR)
    }

    private fun collectNonBookshelfMediaRoots(context: Context): List<File> {
        val roots = arrayListOf<File>()
        val books = runCatching { appDb.bookDao.all }.getOrDefault(emptyList())
        val bookshelfBookFolders = books.mapTo(hashSetOf()) { it.getFolderName() }
        val bookshelfVideoFolders = books.mapTo(hashSetOf()) { MD5Utils.md5Encode(it.bookUrl) }

        val bookCacheRoot = File(BookHelp.cachePath)
        if (bookCacheRoot.isDirectory) {
            bookCacheRoot.listFiles()?.forEach { child ->
                if (!bookshelfBookFolders.contains(child.name)) {
                    roots.add(child)
                }
            }
        }

        val legacyVideoCacheRoot = File(context.externalFiles, "video_cache")
        if (legacyVideoCacheRoot.isDirectory) {
            legacyVideoCacheRoot.listFiles()?.forEach { child ->
                if (!bookshelfVideoFolders.contains(child.name)) {
                    roots.add(child)
                }
            }
        }

        val archiveTemp = File(ArchiveUtils.TEMP_PATH)
        if (archiveTemp.exists()) {
            roots.add(archiveTemp)
        }
        return roots
    }

    private fun collectWebAndTempRoots(context: Context): List<File> {
        val roots = arrayListOf<File>()
        val glideDirName = DiskCache.Factory.DEFAULT_DISK_CACHE_DIR

        // cacheDir 下除 Glide 目录外的临时文件（含 cacheDir/WebView 及其他临时下载缓存）
        context.cacheDir.listFiles()?.forEach { child ->
            if (child.name != glideDirName) {
                roots.add(child)
            }
        }

        // app_webview / app_hws_webview 中仅清理安全缓存子目录，保留 Cookies / LocalStorage
        val dataDir = context.dataDir
        listOf("app_webview", "app_hws_webview").forEach { webDirName ->
            val webRoot = File(dataDir, webDirName)
            if (webRoot.isDirectory) {
                WEBVIEW_SAFE_CACHE_SUBDIRS.forEach { subPath ->
                    val subDir = File(webRoot, subPath)
                    if (subDir.exists()) {
                        roots.add(subDir)
                    }
                }
            }
        }
        return roots
    }

    private data class EvictableFile(
        val file: File,
        val length: Long,
        val lastModified: Long,
    )

    private fun collectEvictableFiles(context: Context): ArrayList<EvictableFile> {
        val result = arrayListOf<EvictableFile>()
        val glideDir = glideCacheDir(context)
        if (glideDir.isDirectory) {
            collectFiles(glideDir, result, skipGlideJournal = true)
        }
        collectNonBookshelfMediaRoots(context).forEach { root ->
            collectFiles(root, result, skipGlideJournal = false)
        }
        collectWebAndTempRoots(context).forEach { root ->
            collectFiles(root, result, skipGlideJournal = false)
        }
        return result
    }

    private fun collectFiles(
        target: File,
        out: MutableList<EvictableFile>,
        skipGlideJournal: Boolean,
    ) {
        if (!target.exists()) return
        if (target.isFile) {
            if (skipGlideJournal && target.name.startsWith("journal")) return
            val len = target.length()
            if (len > 0L) {
                out.add(EvictableFile(target, len, target.lastModified()))
            }
            return
        }
        target.listFiles()?.forEach { child ->
            collectFiles(child, out, skipGlideJournal)
        }
    }

    private fun dirSize(target: File): Long {
        if (!target.exists()) return 0L
        if (target.isFile) return target.length()
        var total = 0L
        target.listFiles()?.forEach { child ->
            total += dirSize(child)
        }
        return total
    }

    private fun pruneEmptyDirs(roots: List<File>) {
        roots.forEach { pruneEmptyDirRecursive(it) }
    }

    private fun pruneEmptyDirRecursive(dir: File) {
        if (!dir.isDirectory) return
        val children = dir.listFiles() ?: return
        children.forEach { child ->
            if (child.isDirectory) pruneEmptyDirRecursive(child)
        }
        if (dir.listFiles().isNullOrEmpty()) {
            dir.delete()
        }
    }
}
