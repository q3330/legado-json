package io.legado.app.ui.book.info

import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isVideo
import io.legado.app.help.book.loadBookCacheStatus
import io.legado.app.help.gsyVideo.VideoBookExporter
import io.legado.app.help.gsyVideo.VideoDownloadCache

internal data class ChapterMergeResult(
    val chapters: List<BookChapter>,
    val hasChanges: Boolean,
    val addedCount: Int,
)

internal fun resolveCachedChapterUrls(
    book: Book,
    chapters: List<BookChapter>,
    checkActive: () -> Unit = {},
): Set<String> {
    if (chapters.isEmpty()) return emptySet()
    if (book.isVideo && !book.isLocal) {
        val exported = VideoBookExporter.findExportedEpisodeUrls(book, chapters)
        val localCached = HashSet<String>()
        for (chapter in chapters) {
            checkActive()
            if (!chapter.isVolume && VideoDownloadCache.isCached(book, chapter, null)) {
                localCached.add(chapter.url)
            }
        }
        return exported + localCached
    }
    return loadBookCacheStatus(book, chapters, checkActive).chapterUrls
}

/**
 * 对比并合并新旧目录：
 * 1. 已缓存章节（位于 [cachedUrls] 中）排除在覆盖更新之外，保留原有标题、链接、字数、时长等字段，
 *    避免改名/改链导致已落盘缓存文件（`%05d-titleMD5.nb` / 音视频缓存键）失效；
 * 2. 未缓存章节更新为最新内容，同时继承已探测/记录的字数、时长与扩展元数据；
 * 3. 返回是否存在实质差异，供上层决定是否落库与刷新 UI。
 */
internal fun mergeRefreshedChapters(
    existingChapters: List<BookChapter>,
    incomingChapters: List<BookChapter>,
    cachedUrls: Set<String>,
): ChapterMergeResult {
    if (existingChapters.isEmpty()) {
        val normalized = incomingChapters.mapIndexed { idx, ch -> ch.copy(index = idx) }
        return ChapterMergeResult(
            chapters = normalized,
            hasChanges = normalized.isNotEmpty(),
            addedCount = normalized.count { !it.isVolume },
        )
    }

    val existingByUrl = HashMap<String, BookChapter>(existingChapters.size)
    val existingByIndex = HashMap<Int, BookChapter>(existingChapters.size)
    for (ch in existingChapters) {
        existingByUrl[ch.url] = ch
        existingByIndex[ch.index] = ch
    }

    val merged = ArrayList<BookChapter>(incomingChapters.size)
    val usedUrls = HashSet<String>(incomingChapters.size)

    incomingChapters.forEachIndexed { idx, incoming ->
        val cachedSameUrl = existingByUrl[incoming.url]?.takeIf { it.url in cachedUrls }
        val cachedSameIndex = existingByIndex[idx]?.takeIf {
            it.url in cachedUrls && it.isVolume == incoming.isVolume
        }

        val chosen = when {
            cachedSameUrl != null && cachedSameUrl.url !in usedUrls -> {
                cachedSameUrl.copy(index = idx)
            }

            cachedSameIndex != null && cachedSameIndex.url !in usedUrls -> {
                cachedSameIndex.copy(index = idx)
            }

            incoming.url !in usedUrls -> {
                val prev = existingByUrl[incoming.url]
                    ?: existingByIndex[idx]?.takeIf { it.title == incoming.title }
                incoming.copy(index = idx).apply {
                    if (prev != null) {
                        if (wordCount.isNullOrBlank() && !prev.wordCount.isNullOrBlank()) {
                            wordCount = prev.wordCount
                        }
                        if ((end ?: 0L) <= 0L && (prev.end ?: 0L) > 0L) {
                            end = prev.end
                        }
                        if (variable.isNullOrBlank() && !prev.variable.isNullOrBlank()) {
                            variable = prev.variable
                        }
                        if (imgUrl.isNullOrBlank() && !prev.imgUrl.isNullOrBlank()) {
                            imgUrl = prev.imgUrl
                        }
                        if (resourceUrl.isNullOrBlank() && !prev.resourceUrl.isNullOrBlank()) {
                            resourceUrl = prev.resourceUrl
                        }
                    }
                }
            }

            else -> null
        }

        if (chosen != null) {
            usedUrls.add(chosen.url)
            merged.add(chosen)
        }
    }

    // 修正顺延序号，确保唯一索引 (bookUrl, index) 连续无冲突
    merged.forEachIndexed { idx, ch ->
        if (ch.index != idx) ch.index = idx
    }

    val changed = hasChapterListChanged(existingChapters, merged)
    val oldContentCount = existingChapters.count { !it.isVolume }
    val newContentCount = merged.count { !it.isVolume }
    return ChapterMergeResult(
        chapters = merged,
        hasChanges = changed,
        addedCount = (newContentCount - oldContentCount).coerceAtLeast(0),
    )
}

internal fun hasChapterListChanged(
    oldList: List<BookChapter>,
    newList: List<BookChapter>,
): Boolean {
    if (oldList.size != newList.size) return true
    for (i in oldList.indices) {
        val a = oldList[i]
        val b = newList[i]
        if (
            a.index != b.index ||
            a.url != b.url ||
            a.title != b.title ||
            a.isVolume != b.isVolume ||
            a.isVip != b.isVip ||
            a.isPay != b.isPay ||
            a.tag != b.tag ||
            a.wordCount != b.wordCount ||
            a.end != b.end ||
            a.imgUrl != b.imgUrl
        ) {
            return true
        }
    }
    return false
}
