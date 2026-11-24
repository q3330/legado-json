package io.legado.app.help.ai

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class AiPendingConfirmationRequest(
    val toolCalls: List<AiPendingToolCall>,
    val deferred: CompletableDeferred<Boolean>,
)

data class AiChatLiveRunState(
    val conversationId: String,
    val loadingMessageId: String,
    val startedAt: Long,
    val streamContent: String = "",
    val streamReasoning: String = "",
    val toolTrace: List<String> = emptyList(),
    val memoryTrace: List<AiMemoryTraceItem> = emptyList(),
    val contextStatusText: String? = null,
    val pendingConfirmation: AiPendingConfirmationRequest? = null,
)

/**
 * 应用级 AI 聊天后台执行器：
 * 1. 脱离 Activity / Compose 生命周期运行，退出聊天页面后书源制作等长耗时任务不会中断；
 * 2. 通过 StateFlow 向重新进入页面的 UI 实时同步流式进度与待确认弹窗；
 * 3. 在任务结束时直接在应用级 IO 作用域持久化最终结果到 Room，避免页面销毁导致写入被取消。
 */
object AiChatSessionRunner {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val jobs = ConcurrentHashMap<String, Job>()
    private val drafts = ConcurrentHashMap<String, String>()

    private val _activeRuns = MutableStateFlow<Map<String, AiChatLiveRunState>>(emptyMap())
    val activeRuns: StateFlow<Map<String, AiChatLiveRunState>> = _activeRuns.asStateFlow()

    private val _completedSessionEvent = MutableStateFlow<Pair<String, Long>?>(null)
    val completedSessionEvent: StateFlow<Pair<String, Long>?> = _completedSessionEvent.asStateFlow()

    fun saveDraft(conversationId: String?, text: String) {
        val key = conversationId?.takeIf { it.isNotBlank() } ?: "__new__"
        if (text.isBlank()) {
            drafts.remove(key)
        } else {
            drafts[key] = text
        }
    }

    fun getDraft(conversationId: String?): String {
        val key = conversationId?.takeIf { it.isNotBlank() } ?: "__new__"
        return drafts[key].orEmpty()
    }

    fun isRunning(conversationId: String?): Boolean {
        if (conversationId.isNullOrBlank()) return false
        return conversationId in _activeRuns.value
    }

    fun latestRunningSessionId(): String? {
        return _activeRuns.value.values.maxByOrNull { it.startedAt }?.conversationId
    }

    fun launchRun(
        conversationId: String,
        loadingMessageId: String,
        startedAt: Long,
        block: suspend () -> Unit,
    ): Job {
        cancelRun(conversationId)
        _activeRuns.update { current ->
            current + (
                conversationId to AiChatLiveRunState(
                    conversationId = conversationId,
                    loadingMessageId = loadingMessageId,
                    startedAt = startedAt,
                )
            )
        }
        val job = appScope.launch {
            try {
                block()
            } finally {
                val removed = _activeRuns.value[conversationId]
                removed?.pendingConfirmation?.deferred?.complete(false)
                _activeRuns.update { it - conversationId }
                jobs.remove(conversationId)
                _completedSessionEvent.value = conversationId to System.currentTimeMillis()
            }
        }
        jobs[conversationId] = job
        return job
    }

    fun updateStream(
        conversationId: String,
        content: String,
        reasoning: String,
        toolTrace: List<String>,
        memoryTrace: List<AiMemoryTraceItem>,
    ) {
        _activeRuns.update { current ->
            val existing = current[conversationId] ?: return@update current
            current + (
                conversationId to existing.copy(
                    streamContent = content,
                    streamReasoning = reasoning,
                    toolTrace = toolTrace,
                    memoryTrace = memoryTrace,
                )
            )
        }
    }

    fun updateContextStatus(conversationId: String, statusText: String?) {
        _activeRuns.update { current ->
            val existing = current[conversationId] ?: return@update current
            current + (conversationId to existing.copy(contextStatusText = statusText))
        }
    }

    suspend fun awaitConfirmation(
        conversationId: String,
        toolCalls: List<AiPendingToolCall>,
    ): Boolean {
        if (toolCalls.isEmpty()) return true
        val deferred = CompletableDeferred<Boolean>()
        _activeRuns.update { current ->
            val existing = current[conversationId] ?: return@update current
            current + (
                conversationId to existing.copy(
                    pendingConfirmation = AiPendingConfirmationRequest(toolCalls, deferred)
                )
            )
        }
        return try {
            deferred.await()
        } finally {
            _activeRuns.update { current ->
                val existing = current[conversationId] ?: return@update current
                if (existing.pendingConfirmation?.deferred === deferred) {
                    current + (conversationId to existing.copy(pendingConfirmation = null))
                } else {
                    current
                }
            }
        }
    }

    fun resolveConfirmation(conversationId: String, approved: Boolean) {
        val pending = _activeRuns.value[conversationId]?.pendingConfirmation ?: return
        pending.deferred.complete(approved)
    }

    fun cancelRun(conversationId: String?) {
        if (conversationId.isNullOrBlank()) return
        _activeRuns.value[conversationId]?.pendingConfirmation?.deferred?.complete(false)
        jobs.remove(conversationId)?.cancel()
    }
}
