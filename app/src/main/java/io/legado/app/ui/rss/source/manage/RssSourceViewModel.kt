package io.legado.app.ui.rss.source.manage

import android.app.Application
import android.net.Uri
import android.text.TextUtils
import androidx.lifecycle.viewModelScope
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppPattern
import io.legado.app.data.appDb
import io.legado.app.data.entities.RssSource
import io.legado.app.help.DefaultData
import io.legado.app.help.source.FastSourceExporter
import io.legado.app.help.source.RssCheckOptions
import io.legado.app.help.source.RssSourceChecker
import io.legado.app.help.source.RssSourceDedupe
import io.legado.app.help.source.RssSourceDedupeMode
import io.legado.app.help.source.SourceHelp
import io.legado.app.ui.book.manage.SourceExportProgressState
import io.legado.app.utils.normalizeFileName
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.stackTraceStr
import io.legado.app.utils.toastOnUi
import java.io.File
import java.io.FileOutputStream
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 订阅源管理数据修改
 * 修改数据要copy,直接修改会导致界面不刷新
 */
class RssSourceViewModel(application: Application) : BaseViewModel(application) {

    companion object {
        private const val SQL_CHUNK_SIZE = 500
    }

    fun topSource(vararg sources: RssSource) {
        execute {
            sources.sortBy { it.customOrder }
            val minOrder = appDb.rssSourceDao.minOrder - 1
            val array = Array(sources.size) {
                sources[it].copy(customOrder = minOrder - it)
            }
            appDb.rssSourceDao.update(*array)
        }
    }

    fun bottomSource(vararg sources: RssSource) {
        execute {
            sources.sortBy { it.customOrder }
            val maxOrder = appDb.rssSourceDao.maxOrder + 1
            val array = Array(sources.size) {
                sources[it].copy(customOrder = maxOrder + it)
            }
            appDb.rssSourceDao.update(*array)
        }
    }

    fun del(vararg rssSource: RssSource) {
        execute {
            SourceHelp.deleteRssSources(rssSource.toList())
        }
    }

    fun update(vararg rssSource: RssSource) {
        execute { appDb.rssSourceDao.update(*rssSource) }
    }

    fun upOrder() {
        execute {
            val sources = appDb.rssSourceDao.all
            for ((index: Int, source: RssSource) in sources.withIndex()) {
                source.customOrder = index + 1
            }
            appDb.rssSourceDao.update(*sources.toTypedArray())
        }
    }

    fun enableSelection(sources: List<RssSource>) {
        val urls = sources.asSequence().filter { !it.enabled }.map(RssSource::sourceUrl).distinct().toList()
        if (urls.isEmpty()) return
        execute {
            appDb.runInTransaction {
                urls.chunked(SQL_CHUNK_SIZE).forEach { chunk ->
                    appDb.rssSourceDao.enableByUrls(chunk, true)
                }
            }
        }
    }

    fun disableSelection(sources: List<RssSource>) {
        val urls = sources.asSequence().filter { it.enabled }.map(RssSource::sourceUrl).distinct().toList()
        if (urls.isEmpty()) return
        execute {
            appDb.runInTransaction {
                urls.chunked(SQL_CHUNK_SIZE).forEach { chunk ->
                    appDb.rssSourceDao.enableByUrls(chunk, false)
                }
            }
        }
    }

    fun updateSelectionType(sources: List<RssSource>, type: Int) {
        val urls = sources.asSequence().filter { it.type != type }.map(RssSource::sourceUrl).distinct().toList()
        if (urls.isEmpty()) return
        execute {
            appDb.runInTransaction {
                urls.chunked(SQL_CHUNK_SIZE).forEach { chunk ->
                    appDb.rssSourceDao.updateTypeByUrls(chunk, type)
                }
            }
        }
    }

    fun clearSelectionGroups(sources: List<RssSource>) {
        val urls = sources.asSequence()
            .filter { !it.sourceGroup.isNullOrBlank() }
            .map(RssSource::sourceUrl)
            .distinct()
            .toList()
        if (urls.isEmpty()) return
        execute {
            appDb.runInTransaction {
                urls.chunked(SQL_CHUNK_SIZE).forEach { chunk ->
                    appDb.rssSourceDao.clearGroupsByUrls(chunk)
                }
            }
        }
    }

    fun applyDedupeAutoDisable(
        mode: RssSourceDedupeMode,
        preferredPrimaries: Map<String, String>,
        promotedPrimaryUrl: String? = null,
        onComplete: ((disabledCount: Int) -> Unit)? = null,
    ) {
        if (mode == RssSourceDedupeMode.NONE) return
        execute {
            val allSources = appDb.rssSourceDao.all
            if (allSources.size <= 1) return@execute 0
            val tree = RssSourceDedupe.buildTree(allSources, mode, preferredPrimaries)
            val urlsToDisable = ArrayList<String>()
            var shouldEnablePromoted = false
            for (node in tree) {
                if (!node.hasDuplicates) continue
                val primary = node.primary
                if (promotedPrimaryUrl != null && primary.sourceUrl == promotedPrimaryUrl && !primary.enabled) {
                    shouldEnablePromoted = true
                }
                for (candidate in node.allSources) {
                    if (candidate.sourceUrl == primary.sourceUrl) continue
                    if (candidate.enabled) {
                        urlsToDisable.add(candidate.sourceUrl)
                    }
                }
            }
            if (shouldEnablePromoted && promotedPrimaryUrl != null) {
                appDb.rssSourceDao.enable(promotedPrimaryUrl, true)
            }
            if (urlsToDisable.isNotEmpty()) {
                urlsToDisable.chunked(SQL_CHUNK_SIZE).forEach { chunk ->
                    appDb.rssSourceDao.enableByUrls(chunk, false)
                }
            }
            urlsToDisable.size
        }.onSuccess { disabledCount ->
            onComplete?.invoke(disabledCount)
        }
    }

    fun checkSelection(sources: List<RssSource>, options: RssCheckOptions) {
        if (sources.isEmpty()) return
        RssSourceChecker.start(sources, options)
    }

    fun stopCheck() {
        RssSourceChecker.stop()
    }

    fun dismissCheck() {
        RssSourceChecker.dismiss()
    }

    private var exportJob: Job? = null
    private val mutableExportProgressState = MutableStateFlow<SourceExportProgressState?>(null)
    val exportProgressState: StateFlow<SourceExportProgressState?> = mutableExportProgressState.asStateFlow()

    val isExporting: Boolean get() = exportJob?.isActive == true || mutableExportProgressState.value != null

    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
        mutableExportProgressState.value = null
    }

    fun setWritingExternalFile(writing: Boolean) {
        mutableExportProgressState.value = if (writing) {
            SourceExportProgressState(
                title = "正在保存订阅源文件",
                message = "正在写入本地文件夹，请稍候…",
                indeterminate = true,
            )
        } else {
            null
        }
    }

    fun buildDefaultExportName(sources: List<RssSource>): String {
        return if (sources.size == 1) {
            "rssSource_${sources.first().sourceName.normalizeFileName()}.json"
        } else {
            val timestamp = java.text.SimpleDateFormat("yyyyMMddHHmm", Locale.getDefault()).format(Date())
            "rssSource_$timestamp.json"
        }
    }

    fun exportSelectionToUri(
        targetUri: Uri,
        sources: List<RssSource>,
        onSuccess: () -> Unit,
    ) {
        if (sources.isEmpty()) return
        if (isExporting) {
            context.toastOnUi("正在导出订阅源，请稍候…")
            return
        }
        val snapshot = sources.toList()
        val total = snapshot.size
        exportJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                mutableExportProgressState.value = SourceExportProgressState(
                    title = "正在导出订阅源",
                    message = "正在多核并行导出到本地文件夹…",
                    processed = 0,
                    total = total,
                )
                FastSourceExporter.openTargetOutputStream(context, targetUri).use { out ->
                    FastSourceExporter.exportRssSourcesToStream(snapshot, out) { done, all ->
                        mutableExportProgressState.value = SourceExportProgressState(
                            title = "正在导出订阅源",
                            message = "正在多核并行导出到本地文件夹…",
                            processed = done,
                            total = all,
                        )
                    }
                }
                mutableExportProgressState.value = null
                withContext(Dispatchers.Main) {
                    onSuccess()
                }
            } catch (e: CancellationException) {
                FastSourceExporter.cleanupPartialUri(context, targetUri)
                mutableExportProgressState.value = null
                throw e
            } catch (t: Throwable) {
                FastSourceExporter.cleanupPartialUri(context, targetUri)
                mutableExportProgressState.value = null
                context.toastOnUi(t.localizedMessage ?: t.stackTraceStr)
            }
        }
    }

    fun saveToFile(sources: List<RssSource>, success: (file: File, name: String) -> Unit) {
        if (sources.isEmpty()) return
        if (isExporting) {
            context.toastOnUi("正在导出订阅源，请稍候…")
            return
        }
        val snapshot = sources.toList()
        val total = snapshot.size
        val name = buildDefaultExportName(snapshot)
        exportJob = viewModelScope.launch(Dispatchers.IO) {
            val tmpFile = File(context.filesDir, "shareRssSource.json.tmp")
            try {
                mutableExportProgressState.value = SourceExportProgressState(
                    title = "正在导出订阅源",
                    message = "正在多核并行打包订阅源数据…",
                    processed = 0,
                    total = total,
                )
                val finalFile = File(context.filesDir, "shareRssSource.json")
                FileOutputStream(tmpFile).use { fos ->
                    FastSourceExporter.exportRssSourcesToStream(snapshot, fos) { done, all ->
                        mutableExportProgressState.value = SourceExportProgressState(
                            title = "正在导出订阅源",
                            message = "正在多核并行打包订阅源数据…",
                            processed = done,
                            total = all,
                        )
                    }
                }
                coroutineContext.ensureActive()
                if (!tmpFile.renameTo(finalFile)) {
                    tmpFile.copyTo(finalFile, overwrite = true)
                    tmpFile.delete()
                }
                mutableExportProgressState.value = null
                withContext(Dispatchers.Main) {
                    success.invoke(finalFile, name)
                }
            } catch (e: CancellationException) {
                runCatching { tmpFile.delete() }
                mutableExportProgressState.value = null
                throw e
            } catch (t: Throwable) {
                runCatching { tmpFile.delete() }
                mutableExportProgressState.value = null
                context.toastOnUi(t.localizedMessage ?: t.stackTraceStr)
            }
        }
    }

    fun selectionAddToGroups(sources: List<RssSource>, groups: String) {
        if (sources.isEmpty()) return
        execute {
            val array = Array(sources.size) {
                sources[it].copy().addGroup(groups)
            }
            appDb.rssSourceDao.update(*array)
        }
    }

    fun selectionRemoveFromGroups(sources: List<RssSource>, groups: String) {
        if (sources.isEmpty()) return
        execute {
            val array = Array(sources.size) {
                sources[it].copy().removeGroup(groups)
            }
            appDb.rssSourceDao.update(*array)
        }
    }

    fun addGroup(group: String) {
        val trimmed = group.trim()
        if (trimmed.isEmpty()) return
        execute {
            appDb.rssSourceDao.assignGroupToNoGroup(trimmed)
        }
    }

    fun upGroup(oldGroup: String, newGroup: String?) {
        replaceGroup(oldGroup, newGroup)
    }

    fun delGroup(group: String) {
        replaceGroup(group, null)
    }

    private fun replaceGroup(oldGroup: String, newGroup: String?) {
        val target = oldGroup.trim()
        if (target.isEmpty()) return
        val replacement = newGroup?.trim()?.takeIf { it.isNotEmpty() }
        execute {
            val entries = appDb.rssSourceDao.allGroupEntries()
            val updates = LinkedHashMap<String?, MutableList<String>>()
            for (entry in entries) {
                val rawGroup = entry.sourceGroup ?: continue
                val set = rawGroup.splitNotBlank(AppPattern.splitGroupRegex).toCollection(linkedSetOf())
                if (!set.remove(target)) continue
                if (replacement != null) {
                    set.add(replacement)
                }
                val updated = TextUtils.join(",", set).takeIf(String::isNotBlank)
                if (updated != rawGroup) {
                    updates.getOrPut(updated) { arrayListOf() }.add(entry.sourceUrl)
                }
            }
            if (updates.isNotEmpty()) {
                appDb.rssSourceDao.upGroupBatch(updates)
            }
        }
    }

    fun importDefault() {
        execute {
            DefaultData.importDefaultRssSources()
        }
    }

    fun disable(rssSource: RssSource) {
        execute {
            appDb.rssSourceDao.enable(rssSource.sourceUrl, false)
        }
    }

}
