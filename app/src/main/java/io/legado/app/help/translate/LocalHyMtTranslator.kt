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

enum class LocalModelRuntimePhase {
    UNLOADED,
    LOADING,
    LOADED,
    UNLOADING,
}

data class LocalModelRuntimeState(
    val phase: LocalModelRuntimePhase = LocalModelRuntimePhase.UNLOADED,
    val modelId: String? = null,
    val error: String? = null,
)

object LocalHyMtTranslator {

    private const val TRANSLATE_CONTEXT_SIZE = 2048
    private const val CHAT_CONTEXT_SIZE = 8192
    private val PLAMO_TAG_REGEX = Regex("<\\|plamo:[^|>]*\\|>")
    private val THINK_BLOCK_REGEX = Regex("(?s)(?:<think>.*?</think>|<\\|channel>thought\\s*.*?<channel\\|>|<\\|thought\\|>.*?<\\|/thought\\|>)\\s*")
    private val UNCLOSED_THINK_REGEX = Regex("(?s)(?:<think>|<\\|channel>thought|<\\|thought\\|>).*$")
    private val PLAMO_STOP_SEQS = listOf("<|plamo:tag|>", "<|plamo:bos|>")
    private val GENERIC_CHAT_STOP_SEQS = listOf("<|im_end|>", "<end_of_turn>", "<turn|>", "<|eot_id|>", "<｜end▁of▁sentence｜>")
    private val BATCH_LINE_PREFIX_REGEX = Regex("""^\s*(?:\[(\d+)]|【(\d+)】|(\d+)\s*[.、:：)])\s*(.+)$""")

    private val mutex = Mutex()
    private val unloadScope = CoroutineScope(SupervisorJob() + IO)
    private var idleUnloadJob: Job? = null

    @Volatile
    private var activeModelId: String? = null

    @Volatile
    private var activeContextSize: Int = 0

    private val _loadedModelIdFlow = MutableStateFlow<String?>(null)
    val loadedModelIdFlow: StateFlow<String?> = _loadedModelIdFlow.asStateFlow()

    private val _runtimeStateFlow = MutableStateFlow(LocalModelRuntimeState())
    val runtimeStateFlow: StateFlow<LocalModelRuntimeState> = _runtimeStateFlow.asStateFlow()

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
        val prevId = activeModelId
        if (prevId != null || HyMtNative.isLoaded()) {
            _runtimeStateFlow.value = LocalModelRuntimeState(
                phase = LocalModelRuntimePhase.UNLOADING,
                modelId = prevId,
            )
        }
        HyMtNative.unloadModel()
        activeModelId = null
        activeContextSize = 0
        _loadedModelIdFlow.value = null
        _runtimeStateFlow.value = LocalModelRuntimeState(
            phase = LocalModelRuntimePhase.UNLOADED,
            modelId = null,
        )
    }

    suspend fun preloadChatModel(modelId: String): Result<Unit> = runCatching {
        if (!HyMtNative.isLibraryLoaded) {
            error("端侧 GGUF 原生推理库未加载：${HyMtNative.loadError ?: "仅支持 arm64-v8a 设备"}")
        }
        val spec = resolveModelSpec(modelId)
            ?: error("未找到本地 GGUF 模型，请先在「AI 设置 → 本地模型」导入或下载")
        mutex.withLock {
            cancelScheduledUnload()
            if (activeModelId == spec.id && activeContextSize >= CHAT_CONTEXT_SIZE && HyMtNative.isLoaded()) {
                _runtimeStateFlow.value = LocalModelRuntimeState(
                    phase = LocalModelRuntimePhase.LOADED,
                    modelId = spec.id,
                )
                return@withLock
            }
            _runtimeStateFlow.value = LocalModelRuntimeState(
                phase = LocalModelRuntimePhase.LOADING,
                modelId = spec.id,
            )
            try {
                ensureModelLoadedLocked(spec, CHAT_CONTEXT_SIZE)
                _runtimeStateFlow.value = LocalModelRuntimeState(
                    phase = LocalModelRuntimePhase.LOADED,
                    modelId = spec.id,
                )
            } catch (e: Throwable) {
                _runtimeStateFlow.value = LocalModelRuntimeState(
                    phase = LocalModelRuntimePhase.UNLOADING,
                    modelId = spec.id,
                    error = e.localizedMessage ?: e.javaClass.simpleName,
                )
                delay(220L)
                unload()
                _runtimeStateFlow.value = LocalModelRuntimeState(
                    phase = LocalModelRuntimePhase.UNLOADED,
                    modelId = null,
                    error = e.localizedMessage ?: e.javaClass.simpleName,
                )
                throw e
            }
        }
    }

    suspend fun unloadChatModel() {
        val prevId = activeModelId
        _runtimeStateFlow.value = LocalModelRuntimeState(
            phase = LocalModelRuntimePhase.UNLOADING,
            modelId = prevId,
        )
        // Lock-free abort so any running prefill/decode exits immediately and yields mutex to unload.
        HyMtNative.requestAbort()
        mutex.withLock {
            unload()
        }
    }

    fun unloadAsync() {
        cancelScheduledUnload()
        HyMtNative.requestAbort()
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

    data class LocalChatTurnMessage(
        val role: String,
        val content: String,
        val toolCallsRendered: String = "",
    )

    data class LocalChatTurnOutput(
        val content: String,
        val reasoning: String?,
        val rawOutput: String,
    )

    suspend fun generateChat(
        modelId: String,
        messages: List<io.legado.app.help.ai.AiMessage>,
        params: io.legado.app.help.ai.AiTextParams = io.legado.app.help.ai.AiTextParams(),
    ): String {
        val turnMessages = messages.map { msg ->
            LocalChatTurnMessage(
                role = when (msg.role) {
                    io.legado.app.help.ai.AiMessage.Role.SYSTEM -> "system"
                    io.legado.app.help.ai.AiMessage.Role.ASSISTANT -> "assistant"
                    io.legado.app.help.ai.AiMessage.Role.USER -> "user"
                },
                content = msg.content,
            )
        }
        return generateStructuredChat(
            modelId = modelId,
            messages = turnMessages,
            toolsSystemAppendix = "",
            params = params,
            defaultEnableThinking = false,
        ).content
    }

    suspend fun generateStructuredChat(
        modelId: String,
        messages: List<LocalChatTurnMessage>,
        toolsSystemAppendix: String = "",
        params: io.legado.app.help.ai.AiTextParams = io.legado.app.help.ai.AiTextParams(),
        defaultEnableThinking: Boolean = true,
        onPartial: ((content: String, reasoning: String?) -> Boolean)? = null,
    ): LocalChatTurnOutput {
        if (!HyMtNative.isLibraryLoaded) {
            error("端侧 GGUF 原生推理库未加载：${HyMtNative.loadError ?: "仅支持 arm64-v8a 设备"}")
        }
        val spec = resolveModelSpec(modelId)
            ?: error("未安装本地 GGUF 模型，请先在「AI 设置 → 本地模型」中导入或下载 GGUF 文件")
        val wantThinking = when {
            !spec.effectiveSupportsReasoning() -> false
            params.disableThinking -> false
            params.enableThinking -> true
            else -> defaultEnableThinking
        }
        val effortMaxTokens = when (params.reasoningEffort?.lowercase()) {
            "high" -> 3584
            "medium" -> 2560
            "low" -> 1792
            else -> if (wantThinking) 2560 else 1536
        }
        val maxTokens = (params.maxTokens ?: effortMaxTokens).coerceIn(128, 4096)
        val temp = (params.temperature ?: if (wantThinking) 0.6f else 0.7f).coerceIn(0f, 1.5f)
        val safeToolsAppendix = if (toolsSystemAppendix.length > 5_500) {
            toolsSystemAppendix.take(5_500) + "\n</tools>"
        } else {
            toolsSystemAppendix
        }
        val trimmedMessages = trimMessagesForLocalBudget(
            messages,
            maxChars = 11_000 - safeToolsAppendix.length.coerceAtMost(5_500),
        )

        return mutex.withLock {
            cancelScheduledUnload()
            ensureModelLoadedLocked(spec, CHAT_CONTEXT_SIZE)
            val tmpl = HyMtNative.chatTemplate()
            val arch = HyMtNative.modelArchitecture().trim().lowercase()
            val formattedReq = formatMultiTurnChatPrompt(
                spec = spec,
                arch = arch,
                tmpl = tmpl,
                messages = trimmedMessages,
                toolsSystemAppendix = safeToolsAppendix,
                wantThinking = wantThinking,
            )
            val raw = HyMtNative.generateStream(
                prompt = formattedReq.prompt,
                maxTokens = maxTokens,
                temperature = temp,
                topP = if (wantThinking) 0.95f else 0.9f,
                repeatPenalty = 1.06f,
                rawPrompt = formattedReq.rawPrompt,
                stopSequences = formattedReq.stopSequences,
                onSnapshot = onPartial?.let { listener ->
                    { partialRaw ->
                        val (partialContent, partialReasoning) = splitReasoningAndContent(
                            raw = partialRaw,
                            prefilledThinkOpen = formattedReq.prefilledThinkOpen,
                        )
                        listener(partialContent, partialReasoning)
                    }
                },
            )
            if (raw.isEmpty()) {
                val nativeErr = HyMtNative.lastError()
                if (nativeErr.isNotBlank()) {
                    error("${spec.name} 推理失败：$nativeErr")
                }
            }
            val (content, reasoning) = splitReasoningAndContent(
                raw = raw,
                prefilledThinkOpen = formattedReq.prefilledThinkOpen,
            )
            val chatUnloadSec = TranslateConfig.hyMtUnloadDelaySeconds
            if (chatUnloadSec > 0) {
                scheduleUnloadAfterSession(maxOf(chatUnloadSec, 300))
            }
            LocalChatTurnOutput(
                content = content,
                reasoning = reasoning?.takeIf { it.isNotBlank() },
                rawOutput = raw,
            )
        }
    }

    private data class FormattedLocalChatRequest(
        val prompt: String,
        val rawPrompt: Boolean,
        val prefilledThinkOpen: Boolean,
        val stopSequences: List<String>,
    )

    private fun trimMessagesForLocalBudget(
        messages: List<LocalChatTurnMessage>,
        maxChars: Int,
    ): List<LocalChatTurnMessage> {
        val safeBudget = maxChars.coerceAtLeast(4_000)
        val nonEmpty = messages.filter { it.content.isNotBlank() || it.toolCallsRendered.isNotBlank() }
        val total = nonEmpty.sumOf { it.content.length + it.toolCallsRendered.length }
        if (total <= safeBudget || nonEmpty.size <= 3) return nonEmpty
        val systems = nonEmpty.filter { it.role == "system" }
        val others = nonEmpty.filter { it.role != "system" }
        val kept = ArrayList<LocalChatTurnMessage>()
        var used = systems.sumOf { it.content.length.coerceAtMost(4_000) }
        for (msg in others.asReversed()) {
            val len = msg.content.length + msg.toolCallsRendered.length
            if (kept.size >= 2 && used + len > safeBudget) break
            kept.add(msg)
            used += len
        }
        kept.reverse()
        return systems.map {
            if (it.content.length > 4_000) it.copy(content = it.content.take(4_000)) else it
        } + kept
    }

    private fun formatMultiTurnChatPrompt(
        spec: LocalHyMtModelSpec,
        arch: String,
        tmpl: String,
        messages: List<LocalChatTurnMessage>,
        toolsSystemAppendix: String,
        wantThinking: Boolean,
    ): FormattedLocalChatRequest {
        val systemText = buildString {
            val sysMsgs = messages.filter { it.role == "system" }.map { it.content.trim() }.filter { it.isNotEmpty() }
            if (sysMsgs.isNotEmpty()) {
                append(sysMsgs.joinToString("\n\n"))
            }
            if (toolsSystemAppendix.isNotBlank()) {
                if (isNotEmpty()) append("\n\n")
                append(toolsSystemAppendix.trim())
            }
        }
        val dialog = messages.filter { it.role != "system" }

        // 1. Gemma 4 (<|turn>system / <|turn>user / <|turn>model + <|think|> / <|channel>thought)
        if (tmpl.contains("<|turn>") || arch.startsWith("gemma4")) {
            val sb = StringBuilder()
            if (wantThinking || systemText.isNotEmpty()) {
                sb.append("<|turn>system\n")
                if (wantThinking) {
                    sb.append("<|think|>\n")
                }
                if (systemText.isNotEmpty()) {
                    sb.append(systemText)
                }
                sb.append("<turn|>\n")
            }
            for (msg in dialog) {
                when (msg.role) {
                    "assistant" -> {
                        sb.append("<|turn>model\n")
                        if (msg.content.isNotBlank()) sb.append(msg.content.trim())
                        if (msg.toolCallsRendered.isNotBlank()) {
                            if (msg.content.isNotBlank()) sb.append("\n")
                            sb.append(msg.toolCallsRendered.trim())
                        }
                        sb.append("<turn|>\n")
                    }
                    "tool" -> {
                        sb.append("<|turn>user\n<tool_response>\n")
                        sb.append(msg.content.trim())
                        sb.append("\n</tool_response><turn|>\n")
                    }
                    else -> {
                        sb.append("<|turn>user\n")
                        sb.append(msg.content.trim())
                        sb.append("<turn|>\n")
                    }
                }
            }
            sb.append("<|turn>model\n")
            return FormattedLocalChatRequest(
                prompt = sb.toString(),
                rawPrompt = true,
                prefilledThinkOpen = false,
                stopSequences = listOf("<turn|>", "<end_of_turn>", "<|eos|>"),
            )
        }

        // 2. Qwen3 / Qwen3.5 / ChatML (<|im_start|>role\n...<|im_end|>)
        if (tmpl.contains("<|im_start|>") || arch.startsWith("qwen")) {
            val sb = StringBuilder()
            if (systemText.isNotEmpty()) {
                sb.append("<|im_start|>system\n").append(systemText).append("<|im_end|>\n")
            }
            for (msg in dialog) {
                when (msg.role) {
                    "assistant" -> {
                        sb.append("<|im_start|>assistant\n")
                        if (msg.content.isNotBlank()) sb.append(msg.content.trim())
                        if (msg.toolCallsRendered.isNotBlank()) {
                            if (msg.content.isNotBlank()) sb.append("\n\n")
                            sb.append(msg.toolCallsRendered.trim())
                        }
                        sb.append("<|im_end|>\n")
                    }
                    "tool" -> {
                        sb.append("<|im_start|>user\n<tool_response>\n")
                        sb.append(msg.content.trim())
                        sb.append("\n</tool_response><|im_end|>\n")
                    }
                    else -> {
                        sb.append("<|im_start|>user\n")
                        sb.append(msg.content.trim())
                        sb.append("<|im_end|>\n")
                    }
                }
            }
            sb.append("<|im_start|>assistant\n")
            val supportsThinkTag = tmpl.contains("<think>") && spec.effectiveSupportsReasoning()
            var prefilledOpen = false
            if (supportsThinkTag) {
                if (wantThinking) {
                    sb.append("<think>\n")
                    prefilledOpen = true
                } else {
                    sb.append("<think>\n\n</think>\n\n")
                }
            }
            return FormattedLocalChatRequest(
                prompt = sb.toString(),
                rawPrompt = true,
                prefilledThinkOpen = prefilledOpen,
                stopSequences = listOf("<|im_end|>", "<|endoftext|>"),
            )
        }

        // 3. DeepSeek-R1 (<｜begin▁of▁sentence｜>{system}<｜User｜>...<｜Assistant｜><think>)
        if (tmpl.contains("<｜Assistant｜>") || arch.startsWith("deepseek")) {
            val sb = StringBuilder()
            if (systemText.isNotEmpty()) {
                sb.append(systemText)
            }
            for (msg in dialog) {
                when (msg.role) {
                    "assistant" -> {
                        sb.append("<｜Assistant｜>")
                        if (msg.content.isNotBlank()) sb.append(msg.content.trim())
                        if (msg.toolCallsRendered.isNotBlank()) {
                            if (msg.content.isNotBlank()) sb.append("\n")
                            sb.append(msg.toolCallsRendered.trim())
                        }
                        sb.append("<｜end▁of▁sentence｜>")
                    }
                    "tool" -> {
                        sb.append("<｜User｜><tool_response>\n")
                        sb.append(msg.content.trim())
                        sb.append("\n</tool_response>")
                    }
                    else -> {
                        sb.append("<｜User｜>").append(msg.content.trim())
                    }
                }
            }
            sb.append("<｜Assistant｜>")
            var prefilledOpen = false
            if (spec.effectiveSupportsReasoning()) {
                if (wantThinking) {
                    sb.append("<think>\n")
                    prefilledOpen = true
                } else {
                    sb.append("<think>\n\n</think>\n\n")
                }
            }
            return FormattedLocalChatRequest(
                prompt = sb.toString(),
                rawPrompt = true,
                prefilledThinkOpen = prefilledOpen,
                stopSequences = listOf("<｜end▁of▁sentence｜>", "<|endoftext|>"),
            )
        }

        // 4. General fallback (Llama 3 / Phi / Hunyuan / custom GGUF)
        val fallbackPrompt = buildString {
            if (systemText.isNotEmpty()) {
                appendLine(systemText)
                appendLine()
            }
            if (dialog.size == 1 && dialog[0].role == "user") {
                append(dialog[0].content.trim())
            } else {
                for (msg in dialog) {
                    val label = when (msg.role) {
                        "assistant" -> "Assistant"
                        "tool" -> "ToolResult"
                        else -> "User"
                    }
                    appendLine("$label: ${(msg.content + " " + msg.toolCallsRendered).trim()}")
                }
                append("Assistant:")
            }
        }
        return FormattedLocalChatRequest(
            prompt = fallbackPrompt,
            rawPrompt = false,
            prefilledThinkOpen = false,
            stopSequences = GENERIC_CHAT_STOP_SEQS,
        )
    }

    internal fun splitReasoningAndContent(
        raw: String,
        prefilledThinkOpen: Boolean,
    ): Pair<String, String?> {
        if (raw.isEmpty()) return "" to null
        val normalized = if (prefilledThinkOpen && !raw.trimStart().startsWith("<think>")) {
            "<think>\n$raw"
        } else {
            raw
        }
        val thoughts = ArrayList<String>()
        var remainder = normalized

        // Closed <think>...</think>, <|channel>thought...<channel|>, <|thought|>...</|/thought|>
        THINK_BLOCK_REGEX.findAll(remainder).forEach { m ->
            val inner = m.value
                .removePrefix("<think>")
                .removeSuffix("</think>")
                .let { s ->
                    val stripped = s.trim()
                    when {
                        stripped.startsWith("<|channel>thought") ->
                            stripped.removePrefix("<|channel>thought").substringBeforeLast("<channel|>")
                        stripped.startsWith("<|thought|>") ->
                            stripped.removePrefix("<|thought|>").substringBeforeLast("<|/thought|>")
                        else -> stripped.removeSuffix("</think>")
                    }
                }
                .trim()
            if (inner.isNotEmpty()) thoughts.add(inner)
        }
        remainder = THINK_BLOCK_REGEX.replace(remainder, "")

        // Unclosed streaming thinking block
        val unclosedMatch = UNCLOSED_THINK_REGEX.find(remainder)
        if (unclosedMatch != null) {
            val partial = unclosedMatch.value
                .removePrefix("<think>")
                .removePrefix("<|channel>thought")
                .removePrefix("<|thought|>")
                .trim()
            if (partial.isNotEmpty()) thoughts.add(partial)
            remainder = remainder.substring(0, unclosedMatch.range.first)
        }

        val cleanedContent = cleanControlTokensOnly(remainder)
        val combinedReasoning = thoughts.joinToString("\n\n").trim().ifEmpty { null }
        return cleanedContent to combinedReasoning
    }

    private fun cleanControlTokensOnly(text: String): String {
        return text
            .replace("<|eos|>", "")
            .replace("<|endoftext|>", "")
            .replace("<|extra_0|>", "")
            .replace("<|startoftext|>", "")
            .replace("<|im_end|>", "")
            .replace("<end_of_turn>", "")
            .replace("<|turn>", "")
            .replace("<turn|>", "")
            .replace("<|eot_id|>", "")
            .replace("<｜end▁of▁sentence｜>", "")
            .replace("<｜hy_place▁holder▁no▁2｜>", "")
            .replace("<｜hy_place▁holder▁no▁8｜>", "")
            .replace("<｜hy_end▁of▁sentence｜>", "")
            .replace("<｜hy_EOT｜>", "")
            .replace("<｜hy_User｜>", "")
            .replace("<｜hy_Assistant｜>", "")
            .replace("<｜hy_begin▁of▁sentence｜>", "")
            .trim()
    }

    suspend fun translateByModelId(
        modelId: String,
        texts: List<String>,
        lang: TranslateTargetLang,
        onItemTranslated: ((String, String) -> Unit)? = null,
    ): Map<String, String> {
        val dummyEngine = TranslateEngineItem(
            id = "local_gguf_$modelId",
            name = LocalHyMtModelManager.findSpec(modelId)?.name ?: "本地模型",
            type = TranslateProvider.HY_MT_OFFLINE,
            enabled = true,
            localModelId = modelId,
        )
        return translate(dummyEngine, texts, lang, onItemTranslated)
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
        val maxTokens = if (format == LocalLlmPromptFormat.GENERIC_CHAT) {
            (item.length * 3 + 384).coerceIn(256, 1280)
        } else {
            (item.length * 3 + 48).coerceIn(64, 768)
        }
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
        val maxTokens = if (format == LocalLlmPromptFormat.GENERIC_CHAT) {
            (totalChars * 3 + items.size * 24 + 512).coerceIn(384, 1792)
        } else {
            (totalChars * 3 + items.size * 24 + 64).coerceIn(128, 1280)
        }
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
            val fallback = LocalHyMtModelManager.installedModels().firstOrNull()
            if (fallback != null) {
                return fallback
            }
            if (preferred != null) {
                error("所选模型「${preferred.name}」尚未安装，请先在「AI 设置 → 本地模型」导入或下载 GGUF")
            }
        }
        return LocalHyMtModelManager.installedModels().firstOrNull()
    }

    private fun ensureModelLoadedLocked(
        spec: LocalHyMtModelSpec,
        requiredCtxSize: Int = TRANSLATE_CONTEXT_SIZE,
    ) {
        if (activeModelId == spec.id && activeContextSize >= requiredCtxSize && HyMtNative.isLoaded()) return
        val file = LocalHyMtModelManager.modelFile(spec.id)
        if (!file.isFile || file.length() <= 1024L) {
            error("模型文件不存在：${spec.name}")
        }
        BookTitleTranslator.withModelLoading {
            _runtimeStateFlow.value = LocalModelRuntimeState(
                phase = LocalModelRuntimePhase.LOADING,
                modelId = spec.id,
            )
            if (activeModelId != null || HyMtNative.isLoaded()) {
                HyMtNative.unloadModel()
                activeModelId = null
                activeContextSize = 0
                _loadedModelIdFlow.value = null
            }
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
            val ok = HyMtNative.loadModel(file.absolutePath, threads, requiredCtxSize)
            if (!ok) {
                activeModelId = null
                activeContextSize = 0
                _loadedModelIdFlow.value = null
                val errMsg = "加载 ${spec.name} 模型失败：${HyMtNative.lastError().ifBlank { file.name }}"
                _runtimeStateFlow.value = LocalModelRuntimeState(
                    phase = LocalModelRuntimePhase.UNLOADED,
                    modelId = null,
                    error = errMsg,
                )
                error(errMsg)
            }
            activeModelId = spec.id
            activeContextSize = requiredCtxSize
            _loadedModelIdFlow.value = spec.id
            _runtimeStateFlow.value = LocalModelRuntimeState(
                phase = LocalModelRuntimePhase.LOADED,
                modelId = spec.id,
            )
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
        val withoutThink = THINK_BLOCK_REGEX.replace(raw, "").let { stripped ->
            if (stripped.contains("<think>") || stripped.contains("<|thought|>")) {
                UNCLOSED_THINK_REGEX.replace(stripped, "")
            } else {
                stripped
            }
        }
        return withoutThink
            .replace("<|eos|>", "")
            .replace("<|endoftext|>", "")
            .replace("<|extra_0|>", "")
            .replace("<|startoftext|>", "")
            .replace("<|im_end|>", "")
            .replace("<end_of_turn>", "")
            .replace("<|turn>", "")
            .replace("<turn|>", "")
            .replace("<|eot_id|>", "")
            .replace("<｜end▁of▁sentence｜>", "")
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
