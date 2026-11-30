package io.legado.app.help.book

import com.google.gson.reflect.TypeToken
import io.legado.app.constant.BookSourceType
import io.legado.app.constant.BookType
import io.legado.app.constant.SourceType
import io.legado.app.data.appDb
import io.legado.app.data.entities.BaseSource
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookSource
import io.legado.app.utils.GSON
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import splitties.init.appCtx
import java.io.File

data class BrowseHistoryEntry(
    val bookUrl: String = "",
    val tocUrl: String = "",
    val origin: String = "",
    val originName: String = "",
    val name: String = "",
    val author: String = "",
    val kind: String? = null,
    val coverUrl: String? = null,
    val intro: String? = null,
    val wordCount: String? = null,
    val latestChapterTitle: String? = null,
    val durChapterTitle: String? = null,
    val durChapterIndex: Int = 0,
    val durChapterPos: Int = 0,
    val type: Int = BookType.text,
    val variable: String? = null,
    val visitedAt: Long = 0L,
    val directVideo: Boolean = false,
    val sourceType: Int = SourceType.book,
) {
    fun toBook(): Book {
        val normalizedType = (if ((type and BookType.allBookTypeLocal) != 0) type else BookType.text) or BookType.notShelf
        return Book(
            bookUrl = bookUrl,
            tocUrl = tocUrl,
            origin = origin,
            originName = originName,
            name = name,
            author = author,
            kind = kind,
            coverUrl = coverUrl,
            intro = intro,
            type = normalizedType,
            wordCount = wordCount,
            latestChapterTitle = latestChapterTitle,
            durChapterTitle = durChapterTitle,
            durChapterIndex = durChapterIndex,
            durChapterPos = durChapterPos,
            durChapterTime = visitedAt,
            variable = variable,
        )
    }
}

object BrowseHistoryStore {

    const val FILE_NAME = "browse_history.json"
    private const val MAX_ENTRIES = 1000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fileMutex = Mutex()
    private val lock = Any()

    @Volatile
    private var initialized = false
    private val entriesMap = LinkedHashMap<String, BrowseHistoryEntry>()
    private val mutableEntriesFlow = MutableStateFlow<List<BrowseHistoryEntry>>(emptyList())
    val entriesFlow: StateFlow<List<BrowseHistoryEntry>>
        get() {
            ensureLoaded()
            return mutableEntriesFlow.asStateFlow()
        }

    private fun storeFile(): File = File(appCtx.filesDir, FILE_NAME)

    private fun ensureLoaded() {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            loadFromDiskLocked()
            initialized = true
        }
    }

    private fun loadFromDiskLocked() {
        entriesMap.clear()
        val file = storeFile()
        if (file.isFile && file.length() > 0L) {
            runCatching {
                val listType = object : TypeToken<List<BrowseHistoryEntry>>() {}.type
                val parsed = GSON.fromJson<List<BrowseHistoryEntry>>(file.readText(), listType).orEmpty()
                parsed
                    .filter { it.bookUrl.isNotBlank() && it.name.isNotBlank() }
                    .sortedByDescending { it.visitedAt }
                    .take(MAX_ENTRIES)
                    .forEach { entry ->
                        entriesMap[entry.bookUrl] = entry
                    }
            }
        }
        mutableEntriesFlow.value = entriesMap.values.toList()
    }

    fun reloadFromDisk() {
        synchronized(lock) {
            loadFromDiskLocked()
            initialized = true
        }
    }

    fun getAll(): List<BrowseHistoryEntry> {
        ensureLoaded()
        return synchronized(lock) {
            entriesMap.values.toList()
        }
    }

    fun findBook(bookUrl: String, name: String = "", author: String = ""): Book? {
        ensureLoaded()
        val entry = synchronized(lock) {
            if (bookUrl.isNotBlank()) {
                entriesMap[bookUrl]?.let { return@synchronized it }
            }
            if (name.isNotBlank()) {
                entriesMap.values.firstOrNull {
                    !it.directVideo && it.name == name && (author.isBlank() || it.author == author)
                } ?: entriesMap.values.firstOrNull { !it.directVideo && it.name == name }
            } else {
                null
            }
        }
        return entry?.takeUnless { it.directVideo }?.toBook()
    }

    fun recordBook(
        book: Book,
        source: BookSource? = null,
        touchTimestamp: Boolean = true,
    ) {
        val rawUrl = book.bookUrl.trim()
        val rawName = book.name.trim()
        if (rawUrl.isEmpty() || rawName.isEmpty()) return
        val snapshot = book.copy()
        scope.launch {
            ensureLoaded()
            val savedByUrl = runCatching { appDb.bookDao.getBook(rawUrl) }.getOrNull()
            val savedByName = if (savedByUrl == null) {
                runCatching { appDb.bookDao.getBook(rawName, snapshot.author) }.getOrNull()
            } else {
                null
            }
            val inShelf = (savedByUrl != null && !savedByUrl.isNotShelf) ||
                (savedByName != null && !savedByName.isNotShelf)
            if (inShelf) {
                removeByBookInternal(rawUrl, rawName, snapshot.author)
                return@launch
            }
            val resolvedSource = source ?: if (!snapshot.isLocal && snapshot.origin.isNotBlank()) {
                runCatching { appDb.bookSourceDao.getBookSource(snapshot.origin) }.getOrNull()
            } else {
                null
            }
            val resolvedType = resolveEffectiveBookType(snapshot, resolvedSource)
            val resolvedOriginName = snapshot.originName.ifBlank {
                resolvedSource?.bookSourceName.orEmpty()
            }
            val resolvedCover = snapshot.getDisplayCover()?.takeIf { it.isNotBlank() }
            val now = System.currentTimeMillis()
            val toPersist = synchronized(lock) {
                val existing = entriesMap[rawUrl]
                val visitedAt = when {
                    touchTimestamp -> now
                    existing != null && existing.visitedAt > 0L -> existing.visitedAt
                    snapshot.durChapterTime > 0L -> snapshot.durChapterTime
                    else -> now
                }
                val merged = BrowseHistoryEntry(
                    bookUrl = rawUrl,
                    tocUrl = snapshot.tocUrl.ifBlank { existing?.tocUrl.orEmpty() },
                    origin = snapshot.origin.ifBlank { existing?.origin.orEmpty() },
                    originName = resolvedOriginName.ifBlank { existing?.originName.orEmpty() },
                    name = rawName,
                    author = snapshot.author.ifBlank { existing?.author.orEmpty() },
                    kind = snapshot.kind?.takeIf { it.isNotBlank() } ?: existing?.kind,
                    coverUrl = resolvedCover ?: existing?.coverUrl,
                    intro = snapshot.getDisplayIntro()?.takeIf { it.isNotBlank() } ?: existing?.intro,
                    wordCount = snapshot.wordCount?.takeIf { it.isNotBlank() } ?: existing?.wordCount,
                    latestChapterTitle = snapshot.latestChapterTitle?.takeIf { it.isNotBlank() }
                        ?: existing?.latestChapterTitle,
                    durChapterTitle = snapshot.durChapterTitle?.takeIf { it.isNotBlank() }
                        ?: existing?.durChapterTitle,
                    durChapterIndex = if (snapshot.durChapterIndex > 0) snapshot.durChapterIndex else (existing?.durChapterIndex ?: 0),
                    durChapterPos = if (snapshot.durChapterPos > 0) snapshot.durChapterPos else (existing?.durChapterPos ?: 0),
                    type = resolvedType,
                    variable = snapshot.variable?.takeIf { it.isNotBlank() } ?: existing?.variable,
                    visitedAt = visitedAt,
                    directVideo = false,
                    sourceType = SourceType.book,
                )
                upsertLocked(merged)
            }
            persistSnapshot(toPersist)
        }
    }

    fun recordDirectVideo(
        videoUrl: String,
        title: String,
        source: BaseSource?,
    ) {
        val cleanUrl = videoUrl.trim()
        if (cleanUrl.isEmpty() || cleanUrl.startsWith("file:", ignoreCase = true)) return
        val cleanTitle = title.trim().ifEmpty { cleanUrl.substringAfterLast('/').ifEmpty { "视频播放" } }
        val originKey = source?.getKey().orEmpty()
        val originLabel = source?.getTag().orEmpty()
        val srcType = when (source) {
            is io.legado.app.data.entities.RssSource -> SourceType.rss
            else -> SourceType.book
        }
        scope.launch {
            ensureLoaded()
            val now = System.currentTimeMillis()
            val toPersist = synchronized(lock) {
                val existing = entriesMap[cleanUrl]
                val entry = BrowseHistoryEntry(
                    bookUrl = cleanUrl,
                    origin = originKey.ifBlank { existing?.origin.orEmpty() },
                    originName = originLabel.ifBlank { existing?.originName.orEmpty() },
                    name = cleanTitle,
                    type = BookType.video,
                    visitedAt = now,
                    directVideo = true,
                    sourceType = srcType,
                )
                upsertLocked(entry)
            }
            persistSnapshot(toPersist)
        }
    }

    fun removeByBook(bookUrl: String, name: String = "", author: String = "") {
        scope.launch {
            ensureLoaded()
            removeByBookInternal(bookUrl, name, author)
        }
    }

    private suspend fun removeByBookInternal(bookUrl: String, name: String, author: String) {
        val snapshot = synchronized(lock) {
            var changed = false
            if (bookUrl.isNotBlank() && entriesMap.remove(bookUrl) != null) {
                changed = true
            }
            if (name.isNotBlank()) {
                val iter = entriesMap.entries.iterator()
                while (iter.hasNext()) {
                    val item = iter.next().value
                    if (item.name == name && (author.isBlank() || item.author == author)) {
                        iter.remove()
                        changed = true
                    }
                }
            }
            if (!changed) return
            val list = entriesMap.values.toList()
            mutableEntriesFlow.value = list
            list
        }
        persistSnapshot(snapshot)
    }

    fun removeEntry(bookUrl: String) {
        if (bookUrl.isBlank()) return
        scope.launch {
            ensureLoaded()
            val snapshot = synchronized(lock) {
                if (entriesMap.remove(bookUrl) == null) return@launch
                val list = entriesMap.values.toList()
                mutableEntriesFlow.value = list
                list
            }
            persistSnapshot(snapshot)
        }
    }

    fun clearAll() {
        scope.launch {
            ensureLoaded()
            synchronized(lock) {
                entriesMap.clear()
                mutableEntriesFlow.value = emptyList()
            }
            persistSnapshot(emptyList())
        }
    }

    private fun upsertLocked(entry: BrowseHistoryEntry): List<BrowseHistoryEntry> {
        entriesMap.remove(entry.bookUrl)
        val sorted = ArrayList<BrowseHistoryEntry>(entriesMap.size + 1)
        sorted.add(entry)
        sorted.addAll(entriesMap.values)
        sorted.sortByDescending { it.visitedAt }
        entriesMap.clear()
        val limit = sorted.size.coerceAtMost(MAX_ENTRIES)
        for (i in 0 until limit) {
            val item = sorted[i]
            entriesMap[item.bookUrl] = item
        }
        val list = entriesMap.values.toList()
        mutableEntriesFlow.value = list
        return list
    }

    private suspend fun persistSnapshot(snapshot: List<BrowseHistoryEntry>) {
        fileMutex.withLock {
            runCatching {
                val target = storeFile()
                val tmp = File(target.parentFile, "$FILE_NAME.tmp")
                tmp.writeText(GSON.toJson(snapshot))
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
            }
        }
    }

    private fun resolveEffectiveBookType(book: Book, source: BookSource?): Int {
        val masked = book.type and BookType.allBookTypeLocal
        if (masked != 0 && masked != BookType.text) {
            return masked
        }
        val customType = book.readConfig?.customBookType
        if (customType != null && (customType and BookType.allBookTypeLocal) != 0) {
            return customType and BookType.allBookTypeLocal
        }
        return when (source?.bookSourceType) {
            BookSourceType.video -> BookType.video
            BookSourceType.image -> BookType.image
            BookSourceType.audio -> BookType.audio
            BookSourceType.file -> BookType.webFile
            else -> if (masked != 0) masked else BookType.text
        }
    }
}
