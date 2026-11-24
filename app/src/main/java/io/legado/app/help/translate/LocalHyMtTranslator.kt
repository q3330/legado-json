package io.legado.app.help.translate

import android.content.ComponentCallbacks2
import android.content.res.Configuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import splitties.init.appCtx

/**
 * 端侧翻译大模型（GGUF / llama.cpp：Hy-MT2 / PLaMo-3 / 通用 GGUF）离线推理引擎。
 */
data class LocalHyMtUnloadCountdown(
    val totalMs: Long = 0L,
    val remainingMs: Long = 0L,
) {
    val active: Boolean get() = totalMs > 0L && remainingMs > 0L
    val progress: Float
        get() = if (totalMs > 0L) (remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f
}

object LocalHyMtTranslator {

    private const val CONTEXT_SIZE = 2048
    private val PLAMO_TAG_REGEX = Regex("<\\|plamo:[^|>]*\\|>")
    private val PLAMO_STOP_SEQS = listOf("<|plamo:tag|>", "<|plamo:bos|>")
    private val GENERIC_CHAT_STOP_SEQS = listOf("<|im_end|>", "<end_of_turn>", "<|eot_id|>")
    private val BATCH_LINE_PREFIX_REGEX = Regex("""^\s*(?:\[(\d+)]|【(\d+)】|(\d+)\s*[.、:：)])\s*(.+)$""")

    private val mutex = Mutex()
    private val unloadScope = CoroutineScope(SupervisorJob() + IO)
    private var idleUnloadJob: Job? = null

    @Volatile
    private var activeModelId: String? = null

    private val _loadedModelIdFlow = MutableStateFlow<String?>(null)
    val loadedModelIdFlow: StateFlow<String?> = _loadedModelIdFlow.asStateFlow()

    private val _unloadCountdownFlow = MutableStateFlow(LocalHyMtUnloadCountdown())
    val unloadCountdownFlow: StateFlow<LocalHyMtUnloadCountdown> = _unloadCountdownFlow.asStateFlow()

    fun loadedModelId(): String? = activeModelId?.takeIf { HyMtNative.isLoaded() }

    fun cancelScheduledUnload() {
        idleUnloadJob?.cancel()
        idleUnloadJob = null
        _unloadCountdownFlow.value = LocalHyMtUnloadCountdown()
    }

    fun unload() {
        cancelScheduledUnload()
        HyMtNative.unloadModel()
        activeModelId = null
        _loadedModelIdFlow.value = null
    }

    fun unloadAsync() {
        cancelScheduledUnload()
        unloadScope.launch {
            mutex.withLock {
                unload()
            }
        }
    }

    fun scheduleUnloadAfterSession(delaySeconds: Int = TranslateConfig.hyMtUnloadDelaySeconds) {
        if (activeModelId == null && !HyMtNative.isLoaded()) {
            cancelScheduledUnload()
            return
        }
        val clampedSec = delaySeconds.coerceAtLeast(0)
        if (clampedSec <= 0) {
            unloadAsync()
            return
        }
        val totalMs = clampedSec * 1000L
        idleUnloadJob?.cancel()
        val deadlineMs = System.currentTimeMillis() + totalMs
        _unloadCountdownFlow.value = LocalHyMtUnloadCountdown(
            totalMs = totalMs,
            remainingMs = totalMs,
        )
        idleUnloadJob = unloadScope.launch {
            try {
                while (true) {
                    val left = deadlineMs - System.currentTimeMillis()
                    if (left <= 0L) break
                    _unloadCountdownFlow.value = LocalHyMtUnloadCountdown(
                        totalMs = totalMs,
                        remainingMs = left,
                    )
                    delay(minOf(left, 200L))
                }
                _unloadCountdownFlow.value = LocalHyMtUnloadCountdown()
                mutex.withLock {
                    if (activeModelId != null || HyMtNative.isLoaded()) {
                        unload()
                    }
                }
            } finally {
                if (_unloadCountdownFlow.value.totalMs == totalMs && idleUnloadJob?.isActive != true) {
                    _unloadCountdownFlow.value = LocalHyMtUnloadCountdown()
                }
            }
        }
    }

    suspend fun translate(
        engine: TranslateEngineItem,
        texts: List<String>,
        lang: TranslateTargetLang,
        onItemTranslated: ((String, String) -> Unit)? = null,
    ): Map<String, String> {
        if (!HyMtNative.isLibraryLoaded) {
            error("端侧 GGUF 原生推理库未加载：${HyMtNative.loadError ?: "仅支持 arm64-v8a 设备"}")
        }
        val spec = resolveModelSpec(engine.localModelId)
            ?: error("未安装端侧翻译大模型，请先在「端侧大模型 (GGUF)」配置页下载或导入 GGUF")

        val tgtFamily = if (lang.code.startsWith("zh", ignoreCase = true)) {
            "zh"
        } else {
            lang.code.substringBefore('-').lowercase()
        }
        val out = LinkedHashMap<String, String>()

        mutex.withLock {
            cancelScheduledUnload()
            ensureModelLoadedLocked(spec)
            val format = resolveEffectivePromptFormatLocked(spec)
            val pendingItems = ArrayList<String>()
            val pendingSrcLangs = ArrayList<String>()
            for (item in texts) {
                val srcLang = LocalLanguageDetector.detect(item)
                if (srcLang == tgtFamily) {
                    out[item] = item
                    onItemTranslated?.invoke(item, item)
                } else {
                    pendingItems.add(item)
                    pendingSrcLangs.add(srcLang)
                }
            }
            if (pendingItems.size > 1) {
                val dominantSrcLang = pendingSrcLangs.firstOrNull().orEmpty()
                val batchTranslated = translateMergedBatchLocked(
                    spec = spec,
                    items = pendingItems,
                    srcLang = dominantSrcLang,
                    targetCode = lang.code,
                    format = format,
                )
                val remaining = ArrayList<Pair<String, String>>()
                for (i in pendingItems.indices) {
                    val item = pendingItems[i]
                    val dst = batchTranslated[item]?.trim().orEmpty()
                    if (dst.isNotEmpty()) {
                        out[item] = dst
                        onItemTranslated?.invoke(item, dst)
                    } else {
                        remaining.add(item to pendingSrcLangs[i])
                    }
                }
                for ((item, srcLang) in remaining) {
                    val single = translateSingleItemLocked(spec, item, srcLang, lang.code, format)
                    if (single.isNotEmpty()) {
                        out[item] = single
                        onItemTranslated?.invoke(item, single)
                    }
                }
            } else if (pendingItems.size == 1) {
                val item = pendingItems[0]
                val srcLang = pendingSrcLangs[0]
                val cleaned = translateSingleItemLocked(spec, item, srcLang, lang.code, format)
                if (cleaned.isNotEmpty()) {
                    out[item] = cleaned
                    onItemTranslated?.invoke(item, cleaned)
                }
            }
            scheduleIdleUnloadLocked()
        }
        return out
    }

    private fun translateSingleItemLocked(
        spec: LocalHyMtModelSpec,
        item: String,
        srcLang: String,
        targetCode: String,
        format: LocalLlmPromptFormat,
    ): String {
        val maxTokens = (item.length * 3 + 48).coerceIn(64, 768)
        val raw = runGenerationLocked(
            prompt = when (format) {
                LocalLlmPromptFormat.PLAMO3_PFML3 -> buildPlamo3Prompt(item, targetCode)
                else -> buildPrompt(item, srcLang, targetCode)
            },
            maxTokens = maxTokens,
            format = format,
        )
        val cleaned = cleanOutput(raw, format)
        if (cleaned.isEmpty() && raw.isEmpty()) {
            val nativeErr = HyMtNative.lastError()
            if (nativeErr.isNotBlank()) {
                error("${spec.name} 推理失败：$nativeErr")
            }
        }
        return cleaned
    }

    private fun translateMergedBatchLocked(
        spec: LocalHyMtModelSpec,
        items: List<String>,
        srcLang: String,
        targetCode: String,
        format: LocalLlmPromptFormat,
    ): Map<String, String> {
        if (items.isEmpty()) return emptyMap()
        val sanitized = items.map { it.replace('\r', ' ').replace('\n', ' ').trim() }
        val numberedText = sanitized.mapIndexed { idx, text -> "[${idx + 1}] $text" }.joinToString("\n")
        val totalChars = sanitized.sumOf { it.length }
        val maxTokens = (totalChars * 3 + items.size * 24 + 64).coerceIn(128, 1280)
        val prompt = when (format) {
            LocalLlmPromptFormat.PLAMO3_PFML3 -> buildPlamo3Prompt(numberedText, targetCode)
            else -> buildBatchPrompt(numberedText, srcLang, targetCode)
        }
        val raw = runGenerationLocked(
            prompt = prompt,
            maxTokens = maxTokens,
            format = format,
        )
        val cleaned = cleanOutput(raw, format)
        if (cleaned.isEmpty() && raw.isEmpty()) {
            val nativeErr = HyMtNative.lastError()
            if (nativeErr.isNotBlank()) {
                error("${spec.name} 推理失败：$nativeErr")
            }
            return emptyMap()
        }
        return parseMergedBatchOutput(items, cleaned)
    }

    private fun runGenerationLocked(
        prompt: String,
        maxTokens: Int,
        format: LocalLlmPromptFormat,
    ): String = when (format) {
        LocalLlmPromptFormat.PLAMO3_PFML3 -> HyMtNative.generate(
            prompt = prompt,
            maxTokens = maxTokens,
            temperature = 0.0f,
            topP = 1.0f,
            repeatPenalty = 1.0f,
            rawPrompt = true,
            stopSequences = PLAMO_STOP_SEQS,
        )
        LocalLlmPromptFormat.HY_MT -> HyMtNative.generate(
            prompt = prompt,
            maxTokens = maxTokens,
            temperature = 0.0f,
            topP = 0.6f,
            repeatPenalty = 1.05f,
            rawPrompt = false,
            stopSequences = emptyList(),
        )
        LocalLlmPromptFormat.GENERIC_CHAT,
        LocalLlmPromptFormat.AUTO -> HyMtNative.generate(
            prompt = prompt,
            maxTokens = maxTokens,
            temperature = 0.0f,
            topP = 0.6f,
            repeatPenalty = 1.05f,
            rawPrompt = false,
            stopSequences = GENERIC_CHAT_STOP_SEQS,
        )
    }

    private fun parseMergedBatchOutput(
        items: List<String>,
        cleanedOutput: String,
    ): Map<String, String> {
        if (cleanedOutput.isBlank()) return emptyMap()
        val lines = cleanedOutput.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyMap()

        val result = LinkedHashMap<String, String>(items.size)
        val numberedMatches = HashMap<Int, String>()
        for (line in lines) {
            val match = BATCH_LINE_PREFIX_REGEX.matchEntire(line) ?: continue
            val idxStr = match.groupValues[1]
                .ifEmpty { match.groupValues[2] }
                .ifEmpty { match.groupValues[3] }
            val idx = idxStr.toIntOrNull() ?: continue
            val text = match.groupValues[4].trim()
            if (idx in 1..items.size && text.isNotEmpty()) {
                numberedMatches[idx - 1] = text
            }
        }
        if (numberedMatches.isNotEmpty()) {
            for ((i, translated) in numberedMatches) {
                result[items[i]] = translated
            }
            if (result.size == items.size) return result
        }
        if (lines.size == items.size) {
            for (i in items.indices) {
                val stripped = BATCH_LINE_PREFIX_REGEX.matchEntire(lines[i])?.groupValues?.get(4)?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: lines[i]
                if (stripped.isNotEmpty()) {
                    result[items[i]] = stripped
                }
            }
        }
        return result
    }

    private fun resolveModelSpec(preferredModelId: String): LocalHyMtModelSpec? {
        if (preferredModelId.isNotBlank()) {
            val preferred = LocalHyMtModelManager.findSpec(preferredModelId)
            if (preferred != null && LocalHyMtModelManager.isInstalled(preferred.id)) {
                return preferred
            }
            val fallback = LocalHyMtModelManager.catalog.firstOrNull { LocalHyMtModelManager.isInstalled(it.id) }
            if (fallback != null) {
                return fallback
            }
            if (preferred != null) {
                error("所选模型「${preferred.name}」尚未安装，请先在引擎配置页下载或导入 GGUF")
            }
        }
        return LocalHyMtModelManager.catalog.firstOrNull { LocalHyMtModelManager.isInstalled(it.id) }
    }

    private fun ensureModelLoadedLocked(spec: LocalHyMtModelSpec) {
        if (activeModelId == spec.id && HyMtNative.isLoaded()) return
        val file = LocalHyMtModelManager.modelFile(spec.id)
        if (!file.isFile || file.length() <= 1024L) {
            error("模型文件不存在：${spec.name}")
        }
        BookTitleTranslator.withModelLoading {
            unload()
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
            val ok = HyMtNative.loadModel(file.absolutePath, threads, CONTEXT_SIZE)
            if (!ok) {
                activeModelId = null
                _loadedModelIdFlow.value = null
                error("加载 ${spec.name} 模型失败：${HyMtNative.lastError().ifBlank { file.name }}")
            }
            activeModelId = spec.id
            _loadedModelIdFlow.value = spec.id
        }
    }

    private fun resolveEffectivePromptFormatLocked(spec: LocalHyMtModelSpec): LocalLlmPromptFormat {
        if (spec.promptFormat != LocalLlmPromptFormat.AUTO) return spec.promptFormat
        val arch = HyMtNative.modelArchitecture().trim().lowercase()
        return when {
            arch.startsWith("plamo") || HyMtNative.isPlamoTemplate() -> LocalLlmPromptFormat.PLAMO3_PFML3
            arch.startsWith("hunyuan") -> LocalLlmPromptFormat.HY_MT
            else -> LocalLlmPromptFormat.GENERIC_CHAT
        }
    }

    private fun buildPlamo3Prompt(text: String, targetCode: String): String {
        val safeText = text.replace("<|plamo:", "<|plamo ")
        val plamoTarget = plamoTargetCode(targetCode)
        return "<|plamo:bos|><|plamo:tag|>dataset<|plamo:msg|>translation<|plamo:tag|>input<|plamo:msg|>$safeText<|plamo:tag|>output<|plamo:key|>lang<|plamo:val|>$plamoTarget<|plamo:msg|>"
    }

    private fun plamoTargetCode(code: String): String = when (code.lowercase()) {
        "zh-tw", "zh-hant" -> "zh-hant"
        "zh-cn", "zh-hans", "zh" -> "zh-hans"
        "en" -> "en"
        "ja", "jp" -> "ja"
        "ko", "kor" -> "ko"
        else -> "zh-hans"
    }

    private fun buildPrompt(text: String, srcLang: String, targetCode: String): String {
        val involvesChinese = targetCode.startsWith("zh", ignoreCase = true) || srcLang == "zh"
        return if (involvesChinese) {
            "将以下文本翻译为${zhTargetName(targetCode)}，注意只需要输出翻译后的结果，不要额外解释：\n\n$text"
        } else {
            "Translate the following text into ${enTargetName(targetCode)}. Note that you should only output the translated result without any additional explanation:\n\n$text"
        }
    }

    private fun buildBatchPrompt(numberedText: String, srcLang: String, targetCode: String): String {
        val involvesChinese = targetCode.startsWith("zh", ignoreCase = true) || srcLang == "zh"
        return if (involvesChinese) {
            "将以下多行编号书名逐行翻译为${zhTargetName(targetCode)}，严格保留每行开头的 [序号] 编号并按原顺序逐行输出，不要合并也不要额外解释：\n\n$numberedText"
        } else {
            "Translate each numbered line below into ${enTargetName(targetCode)}. Strictly keep the leading [number] prefix on each line in the same order without any extra explanation:\n\n$numberedText"
        }
    }

    private fun zhTargetName(code: String): String = when (code.lowercase()) {
        "zh-tw", "zh-hant" -> "繁体中文"
        "zh-cn", "zh-hans", "zh" -> "中文"
        "en" -> "英语"
        "ja", "jp" -> "日语"
        "ko", "kor" -> "韩语"
        else -> "中文"
    }

    private fun enTargetName(code: String): String = when {
        code.startsWith("en", ignoreCase = true) -> "English"
        code.startsWith("ja", ignoreCase = true) -> "Japanese"
        code.startsWith("ko", ignoreCase = true) -> "Korean"
        code.equals("zh-TW", ignoreCase = true) -> "Traditional Chinese"
        code.startsWith("zh", ignoreCase = true) -> "Chinese"
        else -> "English"
    }

    private fun cleanOutput(raw: String, format: LocalLlmPromptFormat): String {
        if (format == LocalLlmPromptFormat.PLAMO3_PFML3) {
            val stopIdx = raw.indexOfAny(listOf("<|plamo:tag|>", "<|plamo:bos|>", "<|plamo:eos|>"))
            val cut = if (stopIdx >= 0) raw.substring(0, stopIdx) else raw
            return PLAMO_TAG_REGEX.replace(cut, "").trim()
        }
        return raw
            .replace("<|eos|>", "")
            .replace("<|endoftext|>", "")
            .replace("<|extra_0|>", "")
            .replace("<|startoftext|>", "")
            .replace("<|im_end|>", "")
            .replace("<end_of_turn>", "")
            .replace("<|eot_id|>", "")
            .replace("<｜hy_place▁holder▁no▁2｜>", "")
            .replace("<｜hy_place▁holder▁no▁8｜>", "")
            .replace("<｜hy_end▁of▁sentence｜>", "")
            .replace("<｜hy_EOT｜>", "")
            .replace("<｜hy_User｜>", "")
            .replace("<｜hy_Assistant｜>", "")
            .replace("<｜hy_begin▁of▁sentence｜>", "")
            .trim()
    }

    private fun scheduleIdleUnloadLocked() {
        if (activeModelId != null) {
            scheduleUnloadAfterSession()
        }
    }

    init {
        appCtx.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                    unloadAsync()
                }
            }

            override fun onConfigurationChanged(newConfig: Configuration) = Unit

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() {
                unloadAsync()
            }
        })
    }
}
