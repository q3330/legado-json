package io.legado.app.help.translate

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.edit
import com.google.gson.reflect.TypeToken
import io.legado.app.constant.AppLog
import io.legado.app.help.http.okHttpClient
import io.legado.app.utils.GSON
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.Request
import splitties.init.appCtx
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException

enum class LocalLlmPromptFormat(val label: String) {
    HY_MT("混元协议"),
    PLAMO3_PFML3("PLaMo3 PFML3"),
    GENERIC_CHAT("通用对话模板"),
    AUTO("自动识别"),
}

data class LocalHyMtModelSpec(
    val id: String,
    val name: String,
    val summary: String,
    val repoId: String,
    val fileName: String,
    val approxSizeMb: Int,
    val downloadable: Boolean = true,
    val promptFormat: LocalLlmPromptFormat = LocalLlmPromptFormat.HY_MT,
    val badgeLabel: String = "本地 GGUF",
    val supportsReasoning: Boolean? = null,
    val supportsTools: Boolean? = null,
) {
    fun effectiveSupportsTools(): Boolean {
        supportsTools?.let { return it }
        if (promptFormat == LocalLlmPromptFormat.HY_MT || promptFormat == LocalLlmPromptFormat.PLAMO3_PFML3) {
            return false
        }
        val lower = "$id $name $repoId $fileName".lowercase()
        if ("hy-mt" in lower || "hymt" in lower || "plamo-3-translate" in lower || "nllb" in lower || "opus-mt" in lower) {
            return false
        }
        return true
    }

    fun effectiveSupportsReasoning(): Boolean {
        supportsReasoning?.let { return it }
        if (promptFormat == LocalLlmPromptFormat.HY_MT || promptFormat == LocalLlmPromptFormat.PLAMO3_PFML3) {
            return false
        }
        val lower = "$id $name $repoId $fileName".lowercase()
        if ("2507" in lower || "non-thinking" in lower) return false
        return listOf(
            "qwen3", "qwen3.5", "gemma-4", "gemma4", "deepseek-r1", "r1-",
            "qwq", "think", "reason", "glm-z1", "smollm3"
        ).any { it in lower }
    }
}

data class LocalHyMtDownloadState(
    val modelId: String,
    val downloading: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val error: String? = null,
)

/**
 * 端侧翻译大模型（GGUF：腾讯混元 Hy-MT2 / PFN PLaMo-3 / 自定义 GGUF）下载、导入与存储管理器。
 */
object LocalHyMtModelManager {

    private val scope = CoroutineScope(SupervisorJob() + IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val activeCalls = ConcurrentHashMap<String, Call>()

    private val _downloadStates = MutableStateFlow<Map<String, LocalHyMtDownloadState>>(emptyMap())
    val downloadStates: StateFlow<Map<String, LocalHyMtDownloadState>> = _downloadStates.asStateFlow()

    private val _installedRevision = MutableStateFlow(0)
    val installedRevision: StateFlow<Int> = _installedRevision.asStateFlow()

    val catalog: List<LocalHyMtModelSpec> = listOf(
        LocalHyMtModelSpec(
            id = "hymt2-1.8b-q4km",
            name = "Hy-MT2-1.8B · Q4_K_M",
            summary = "腾讯混元 2.0 官方 33 语种直译专用模型，极速低耗，专为书名/目录/正文离线翻译打造（约 1.08GB）",
            repoId = "tencent/Hy-MT2-1.8B-GGUF",
            fileName = "Hy-MT2-1.8B-Q4_K_M.gguf",
            approxSizeMb = 1081,
            downloadable = true,
            promptFormat = LocalLlmPromptFormat.HY_MT,
            badgeLabel = "翻译专精",
            supportsReasoning = false,
            supportsTools = false,
        ),
        LocalHyMtModelSpec(
            id = "qwen35-4b-q4km",
            name = "Qwen3.5-4B · Q4_K_M",
            summary = "12G 内存黄金甜点首选：支持思考与工具调用，AI 助理、净化、听书与翻译最均衡（约 2.55GB）",
            repoId = "unsloth/Qwen3.5-4B-GGUF",
            fileName = "Qwen3.5-4B-Q4_K_M.gguf",
            approxSizeMb = 2614,
            downloadable = true,
            promptFormat = LocalLlmPromptFormat.AUTO,
            badgeLabel = "思考+工具 · 首选",
            supportsReasoning = true,
            supportsTools = true,
        ),
        LocalHyMtModelSpec(
            id = "qwen3-4b-instruct-2507-q4km",
            name = "Qwen3-4B-Instruct-2507 · Q4_K_M",
            summary = "千问官方非思考指令增强版：支持工具调用，无思维链等待延迟，适合正文净化与高频翻译（约 2.33GB）",
            repoId = "unsloth/Qwen3-4B-Instruct-2507-GGUF",
            fileName = "Qwen3-4B-Instruct-2507-Q4_K_M.gguf",
            approxSizeMb = 2382,
            downloadable = true,
            promptFormat = LocalLlmPromptFormat.AUTO,
            badgeLabel = "工具 · 非思考直出",
            supportsReasoning = false,
            supportsTools = true,
        ),
        LocalHyMtModelSpec(
            id = "gemma4-e2b-it-q4km",
            name = "Gemma-4-E2B-it · Q4_K_M",
            summary = "Google Gemma 4 端侧轻量版：原生支持思考与工具调用，多语种理解与文风润色细腻（约 2.89GB）",
            repoId = "unsloth/gemma-4-E2B-it-GGUF",
            fileName = "gemma-4-E2B-it-Q4_K_M.gguf",
            approxSizeMb = 2963,
            downloadable = true,
            promptFormat = LocalLlmPromptFormat.AUTO,
            badgeLabel = "Gemma 4 · 思考+工具",
            supportsReasoning = true,
            supportsTools = true,
        ),
        LocalHyMtModelSpec(
            id = "gemma4-e4b-it-q4km",
            name = "Gemma-4-E4B-it · Q4_K_M",
            summary = "Google Gemma 4 高阶端侧版：原生支持思考与工具调用，充分发挥 8 Elite Gen5 算力（约 4.64GB）",
            repoId = "unsloth/gemma-4-E4B-it-GGUF",
            fileName = "gemma-4-E4B-it-Q4_K_M.gguf",
            approxSizeMb = 4747,
            downloadable = true,
            promptFormat = LocalLlmPromptFormat.AUTO,
            badgeLabel = "Gemma 4 旗舰",
            supportsReasoning = true,
            supportsTools = true,
        ),
        LocalHyMtModelSpec(
            id = "qwen35-9b-q4km",
            name = "Qwen3.5-9B · Q4_K_M",
            summary = "12GB 内存满血上限：支持深度思考与高准确率工具调用，书源排错与复杂问答最强（约 5.29GB）",
            repoId = "unsloth/Qwen3.5-9B-GGUF",
            fileName = "Qwen3.5-9B-Q4_K_M.gguf",
            approxSizeMb = 5417,
            downloadable = true,
            promptFormat = LocalLlmPromptFormat.AUTO,
            badgeLabel = "12G 满血上限",
            supportsReasoning = true,
            supportsTools = true,
        ),
        LocalHyMtModelSpec(
            id = "deepseek-r1-0528-qwen3-8b-q4km",
            name = "DeepSeek-R1-0528-Qwen3-8B · Q4_K_M",
            summary = "DeepSeek R1 0528 蒸馏 8B 强推理模型：支持深度思考与工具调用，擅长逻辑分析（约 4.68GB）",
            repoId = "unsloth/DeepSeek-R1-0528-Qwen3-8B-GGUF",
            fileName = "DeepSeek-R1-0528-Qwen3-8B-Q4_K_M.gguf",
            approxSizeMb = 4795,
            downloadable = true,
            promptFormat = LocalLlmPromptFormat.AUTO,
            badgeLabel = "强思考+工具",
            supportsReasoning = true,
            supportsTools = true,
        ),
    )

    val modelsRoot: File by lazy {
        val base = appCtx.getExternalFilesDir(null) ?: appCtx.filesDir
        File(base, "translate_hymt_models").apply { mkdirs() }
    }

    private val prefs by lazy {
        appCtx.getSharedPreferences("local_gguf_models", Context.MODE_PRIVATE)
    }

    private val customListType by lazy {
        object : TypeToken<List<LocalHyMtModelSpec>>() {}.type
    }

    fun customModels(): List<LocalHyMtModelSpec> {
        val raw = prefs.getString("custom_models_json", null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            GSON.fromJson<List<LocalHyMtModelSpec>>(raw, customListType).orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun saveCustomModels(list: List<LocalHyMtModelSpec>) {
        prefs.edit { putString("custom_models_json", GSON.toJson(list)) }
    }

    fun allCatalogModels(): List<LocalHyMtModelSpec> {
        val base = catalog.filter { it.downloadable || isInstalled(it.id) }
        val custom = customModels()
        return (custom + base).distinctBy { it.id }
    }

    fun installedModels(): List<LocalHyMtModelSpec> {
        return allCatalogModels().filter { isInstalled(it.id) }
    }

    fun findSpec(modelId: String): LocalHyMtModelSpec? =
        customModels().firstOrNull { it.id == modelId }
            ?: catalog.firstOrNull { it.id == modelId }

    fun modelFile(modelId: String): File {
        val spec = findSpec(modelId)
        val rawName = spec?.fileName ?: "$modelId.gguf"
        val safeLocalName = rawName.substringAfterLast('/')
        return File(modelsRoot, safeLocalName)
    }

    fun isInstalled(modelId: String): Boolean {
        val file = modelFile(modelId)
        return file.isFile && file.length() > 1024L
    }

    fun installedSizeBytes(modelId: String): Long {
        val file = modelFile(modelId)
        return if (file.isFile) file.length() else 0L
    }

    fun downloadUrl(spec: LocalHyMtModelSpec, mirrorBaseUrl: String = TranslateConfig.hyMtMirrorBaseUrl): String? {
        if (!spec.downloadable || spec.repoId.isBlank()) return null
        val mirror = mirrorBaseUrl.trimEnd('/')
        return "$mirror/${spec.repoId}/resolve/main/${spec.fileName}"
    }

    fun startDownload(spec: LocalHyMtModelSpec) {
        if (!spec.downloadable || spec.repoId.isBlank()) return
        if (jobs[spec.id]?.isActive == true) return
        val job = scope.launch {
            modelsRoot.mkdirs()
            val targetFile = modelFile(spec.id)
            val tmpFile = File(modelsRoot, "${targetFile.name}.tmp")
            if (tmpFile.exists()) tmpFile.delete()
            val url = downloadUrl(spec) ?: return@launch
            var call: Call? = null
            try {
                updateState(
                    LocalHyMtDownloadState(
                        modelId = spec.id,
                        downloading = true,
                        downloadedBytes = 0L,
                        totalBytes = -1L,
                    )
                )
                val request = Request.Builder().url(url).build()
                call = okHttpClient.newCall(request)
                activeCalls[spec.id] = call
                call.execute().use { resp ->
                    ensureActive()
                    if (!resp.isSuccessful) {
                        error("下载 ${spec.fileName} 失败 (HTTP ${resp.code})")
                    }
                    val body = resp.body ?: error("响应体为空")
                    val contentLength = body.contentLength()
                    var downloaded = 0L
                    var lastUiAt = 0L
                    body.byteStream().use { input ->
                        tmpFile.outputStream().use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                ensureActive()
                                val read = input.read(buf)
                                if (read <= 0) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastUiAt >= 200L) {
                                    lastUiAt = now
                                    ensureActive()
                                    updateState(
                                        LocalHyMtDownloadState(
                                            modelId = spec.id,
                                            downloading = true,
                                            downloadedBytes = downloaded,
                                            totalBytes = contentLength,
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                ensureActive()
                if (!hasGgufMagic(tmpFile)) {
                    tmpFile.delete()
                    error("下载文件校验失败：非有效 GGUF 格式")
                }
                replaceFile(tmpFile, targetFile)
                _downloadStates.update { it - spec.id }
                _installedRevision.value += 1
            } catch (e: CancellationException) {
                tmpFile.delete()
                _downloadStates.update { it - spec.id }
            } catch (e: Throwable) {
                tmpFile.delete()
                if (call?.isCanceled() == true || jobs[spec.id] == null) {
                    _downloadStates.update { it - spec.id }
                } else {
                    AppLog.put("下载端侧大模型失败(${spec.id})：${e.localizedMessage}", e)
                    updateState(
                        LocalHyMtDownloadState(
                            modelId = spec.id,
                            downloading = false,
                            error = e.localizedMessage ?: e.javaClass.simpleName,
                        )
                    )
                }
            } finally {
                if (call != null) {
                    activeCalls.remove(spec.id, call)
                } else {
                    activeCalls.remove(spec.id)
                }
                jobs.remove(spec.id)
            }
        }
        jobs[spec.id] = job
    }

    fun cancelDownload(modelId: String) {
        activeCalls.remove(modelId)?.cancel()
        jobs.remove(modelId)?.cancel()
        File(modelsRoot, "${modelFile(modelId).name}.tmp").delete()
        _downloadStates.update { it - modelId }
    }

    fun importGgufFile(context: Context, uri: Uri, spec: LocalHyMtModelSpec): Result<Unit> = runCatching {
        modelsRoot.mkdirs()
        val targetFile = modelFile(spec.id)
        val tmpFile = File(modelsRoot, "${targetFile.name}.import.tmp")
        if (tmpFile.exists()) tmpFile.delete()
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val magic = ByteArray(4)
                var headerRead = 0
                while (headerRead < 4) {
                    val r = input.read(magic, headerRead, 4 - headerRead)
                    if (r < 0) break
                    headerRead += r
                }
                if (headerRead < 4 ||
                    magic[0] != 'G'.code.toByte() ||
                    magic[1] != 'G'.code.toByte() ||
                    magic[2] != 'U'.code.toByte() ||
                    magic[3] != 'F'.code.toByte()
                ) {
                    error("所选文件不是有效的 GGUF 模型文件")
                }
                tmpFile.outputStream().use { output ->
                    output.write(magic, 0, headerRead)
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            } ?: error("无法读取所选 GGUF 文件")

            if (LocalHyMtTranslator.loadedModelId() == spec.id) {
                LocalHyMtTranslator.unload()
            }
            replaceFile(tmpFile, targetFile)
            _installedRevision.value += 1
        } finally {
            if (tmpFile.exists()) tmpFile.delete()
        }
    }

    fun importAnyGgufFile(context: Context, uri: Uri): Result<LocalHyMtModelSpec> = runCatching {
        val displayName = resolveDisplayName(context, uri)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "local_model_${System.currentTimeMillis()}.gguf"
        val cleanBase = displayName
            .removeSuffix(".gguf")
            .removeSuffix(".GGUF")
            .trim()
            .ifBlank { "自定义 GGUF 模型" }
        val id = "custom_${java.util.UUID.randomUUID().toString().take(8)}"
        val fileName = "${id}.gguf"
        val spec = LocalHyMtModelSpec(
            id = id,
            name = cleanBase,
            summary = "本地导入 GGUF 文件（$displayName）",
            repoId = "",
            fileName = fileName,
            approxSizeMb = 0,
            downloadable = false,
            promptFormat = LocalLlmPromptFormat.AUTO,
            badgeLabel = "本地导入",
        )
        importGgufFile(context, uri, spec).getOrThrow()
        val sizeMb = ((modelFile(spec.id).length() + 1024L * 1024L - 1) / (1024L * 1024L)).toInt()
        val saved = spec.copy(approxSizeMb = sizeMb)
        saveCustomModels(listOf(saved) + customModels().filterNot { it.id == saved.id })
        _installedRevision.value += 1
        saved
    }

    data class HfGgufRepoItem(
        val repoId: String,
        val downloads: Long,
        val likes: Int,
        val lastModified: String,
    )

    data class HfGgufFileItem(
        val rfilename: String,
        val sizeBytes: Long,
    ) {
        val sizeMb: Int get() = ((sizeBytes + 1024L * 1024L - 1) / (1024L * 1024L)).toInt()
    }

    fun searchHuggingFaceGgufRepos(
        query: String,
        sort: String = "trendingScore",
        mirrorBaseUrl: String = TranslateConfig.hyMtMirrorBaseUrl,
    ): Result<List<HfGgufRepoItem>> = runCatching {
        val mirror = mirrorBaseUrl.trimEnd('/')
        val encodedQuery = Uri.encode(query.trim())
        val searchPart = if (encodedQuery.isNotEmpty()) "&search=$encodedQuery" else ""
        val url = "$mirror/api/models?filter=gguf&sort=$sort&direction=-1&limit=15$searchPart"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0")
            .build()
        okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) error("HuggingFace 请求失败 (HTTP ${resp.code})")
            val raw = resp.body.string()
            val arr = com.google.gson.JsonParser.parseString(raw).asJsonArray
            buildList {
                for (el in arr) {
                    val obj = el.asJsonObject
                    val id = obj.get("id")?.asString?.trim().orEmpty()
                    if (id.isEmpty()) continue
                    val dl = obj.get("downloads")?.asLong ?: 0L
                    val likes = obj.get("likes")?.asInt ?: 0
                    val updated = obj.get("lastModified")?.asString.orEmpty().take(10)
                    add(HfGgufRepoItem(id, dl, likes, updated))
                }
            }
        }
    }

    fun fetchHuggingFaceRepoGgufFiles(
        repoId: String,
        mirrorBaseUrl: String = TranslateConfig.hyMtMirrorBaseUrl,
    ): Result<List<HfGgufFileItem>> = runCatching {
        val mirror = mirrorBaseUrl.trimEnd('/')
        val url = "$mirror/api/models/${repoId.trim()}?blobs=true"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0")
            .build()
        val shardPartRegex = Regex("-0000[2-9]-of-\\d+\\.gguf$", RegexOption.IGNORE_CASE)
        okHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) error("获取仓库文件失败 (HTTP ${resp.code})")
            val raw = resp.body.string()
            val obj = com.google.gson.JsonParser.parseString(raw).asJsonObject
            val siblings = obj.getAsJsonArray("siblings") ?: return@use emptyList()
            buildList {
                for (el in siblings) {
                    val s = el.asJsonObject
                    val fname = s.get("rfilename")?.asString?.trim().orEmpty()
                    if (!fname.endsWith(".gguf", ignoreCase = true)) continue
                    if (fname.contains("mmproj", ignoreCase = true)) continue
                    if (shardPartRegex.containsMatchIn(fname)) continue
                    val size = s.get("size")?.asLong
                        ?: s.getAsJsonObject("lfs")?.get("size")?.asLong
                        ?: 0L
                    add(HfGgufFileItem(fname, size))
                }
            }.sortedBy { item ->
                val lower = item.rfilename.lowercase()
                when {
                    "q4_k_m" in lower -> 0
                    "q4_0" in lower -> 1
                    "q5_k_m" in lower -> 2
                    "q3_k_m" in lower -> 3
                    else -> 4
                }
            }
        }
    }

    fun addAndDownloadRemoteGguf(
        repoId: String,
        rfilename: String,
        sizeBytes: Long,
    ): LocalHyMtModelSpec {
        val cleanRepo = repoId.trim()
        val cleanFile = rfilename.trim()
        val existing = allCatalogModels().firstOrNull {
            it.repoId.equals(cleanRepo, ignoreCase = true) &&
                it.fileName.equals(cleanFile, ignoreCase = true)
        }
        val spec = existing ?: run {
            val idSeed = "${cleanRepo}_${cleanFile}".lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(48)
            val id = "hf_$idSeed"
            val displayTitle = cleanFile.substringAfterLast('/')
                .removeSuffix(".gguf")
                .removeSuffix(".GGUF")
            val mb = if (sizeBytes > 0L) {
                ((sizeBytes + 1024L * 1024L - 1) / (1024L * 1024L)).toInt()
            } else 0
            val created = LocalHyMtModelSpec(
                id = id,
                name = displayTitle,
                summary = "来自 HuggingFace：$cleanRepo",
                repoId = cleanRepo,
                fileName = cleanFile,
                approxSizeMb = mb,
                downloadable = true,
                promptFormat = LocalLlmPromptFormat.AUTO,
                badgeLabel = "HF 在线",
            )
            saveCustomModels(listOf(created) + customModels().filterNot { it.id == created.id })
            _installedRevision.value += 1
            created
        }
        startDownload(spec)
        return spec
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    fun deleteModel(modelId: String) {
        cancelDownload(modelId)
        if (LocalHyMtTranslator.loadedModelId() == modelId) {
            LocalHyMtTranslator.unload()
        }
        val file = modelFile(modelId)
        if (file.exists()) file.delete()
        val existingCustom = customModels()
        if (existingCustom.any { it.id == modelId }) {
            saveCustomModels(existingCustom.filterNot { it.id == modelId })
        }
        _installedRevision.value += 1
    }

    private fun hasGgufMagic(file: File): Boolean {
        if (!file.isFile || file.length() < 16L) return false
        return runCatching {
            file.inputStream().use { input ->
                val magic = ByteArray(4)
                input.read(magic) == 4 &&
                    magic[0] == 'G'.code.toByte() &&
                    magic[1] == 'G'.code.toByte() &&
                    magic[2] == 'U'.code.toByte() &&
                    magic[3] == 'F'.code.toByte()
            }
        }.getOrDefault(false)
    }

    private fun replaceFile(tmpFile: File, targetFile: File) {
        if (targetFile.exists()) targetFile.delete()
        if (!tmpFile.renameTo(targetFile)) {
            tmpFile.copyTo(targetFile, overwrite = true)
            tmpFile.delete()
        }
    }

    private fun updateState(state: LocalHyMtDownloadState) {
        _downloadStates.update { it + (state.modelId to state) }
    }
}
