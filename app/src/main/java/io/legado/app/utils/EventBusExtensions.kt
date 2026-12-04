@file:Suppress("unused")

package io.legado.app.utils

import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight Kotlin Coroutines event bus replacing the unmaintained LiveEventBus library.
 * Preserves LiveEventBus's `lifecycleObserverAlwaysActive(true)` semantics (delivers on Main
 * while the LifecycleOwner is alive and auto-cancels on ON_DESTROY).
 */
object AppEventBus {

    @Volatile
    var loggingEnabled: Boolean = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val channels = ConcurrentHashMap<String, MutableSharedFlow<Any?>>()
    private val stickyValues = ConcurrentHashMap<String, Any>()
    private val NULL_SENTINEL = Any()

    fun flowFor(tag: String): SharedFlow<Any?> =
        channels.computeIfAbsent(tag) {
            MutableSharedFlow(
                replay = 0,
                extraBufferCapacity = 64,
                onBufferOverflow = BufferOverflow.DROP_OLDEST,
            )
        }

    fun stickyValue(tag: String): Pair<Boolean, Any?> {
        val raw = stickyValues[tag] ?: return false to null
        return true to (if (raw === NULL_SENTINEL) null else raw)
    }

    fun post(tag: String, event: Any?) {
        stickyValues[tag] = event ?: NULL_SENTINEL
        val flow = channels.computeIfAbsent(tag) {
            MutableSharedFlow(
                replay = 0,
                extraBufferCapacity = 64,
                onBufferOverflow = BufferOverflow.DROP_OLDEST,
            )
        }
        if (loggingEnabled) {
            LogUtils.d("[AppEventBus]", "post tag=$tag event=$event")
        }
        if (!flow.tryEmit(event)) {
            scope.launch { flow.emit(event) }
        }
    }

    fun postDelay(tag: String, event: Any?, delayMillis: Long) {
        scope.launch {
            if (delayMillis > 0L) delay(delayMillis)
            post(tag, event)
        }
    }

    fun postOrderly(tag: String, event: Any?) {
        scope.launch(Dispatchers.Main) {
            post(tag, event)
        }
    }
}

inline fun <reified EVENT> postEvent(tag: String, event: EVENT) {
    AppEventBus.post(tag, event)
}

inline fun <reified EVENT> postEventDelay(tag: String, event: EVENT, delay: Long) {
    AppEventBus.postDelay(tag, event, delay)
}

inline fun <reified EVENT> postEventOrderly(tag: String, event: EVENT) {
    AppEventBus.postOrderly(tag, event)
}

inline fun <reified EVENT> LifecycleOwner.observeEventInternal(
    vararg tags: String,
    sticky: Boolean,
    noinline observer: (EVENT) -> Unit,
) {
    tags.forEach { tag ->
        lifecycleScope.launch(Dispatchers.Main.immediate) {
            if (sticky) {
                val (hasSticky, value) = AppEventBus.stickyValue(tag)
                if (hasSticky && value is EVENT) {
                    observer(value)
                }
            }
            AppEventBus.flowFor(tag).collect { value ->
                if (value is EVENT) {
                    observer(value)
                }
            }
        }
    }
}

inline fun <reified EVENT> AppCompatActivity.observeEvent(
    vararg tags: String,
    noinline observer: (EVENT) -> Unit,
) {
    observeEventInternal(*tags, sticky = false, observer = observer)
}

inline fun <reified EVENT> AppCompatActivity.observeEventSticky(
    vararg tags: String,
    noinline observer: (EVENT) -> Unit,
) {
    observeEventInternal(*tags, sticky = true, observer = observer)
}

inline fun <reified EVENT> Fragment.observeEvent(
    vararg tags: String,
    noinline observer: (EVENT) -> Unit,
) {
    observeEventInternal(*tags, sticky = false, observer = observer)
}

inline fun <reified EVENT> Fragment.observeEventSticky(
    vararg tags: String,
    noinline observer: (EVENT) -> Unit,
) {
    observeEventInternal(*tags, sticky = true, observer = observer)
}

inline fun <reified EVENT> LifecycleService.observeEvent(
    vararg tags: String,
    noinline observer: (EVENT) -> Unit,
) {
    observeEventInternal(*tags, sticky = false, observer = observer)
}

inline fun <reified EVENT> LifecycleService.observeEventSticky(
    vararg tags: String,
    noinline observer: (EVENT) -> Unit,
) {
    observeEventInternal(*tags, sticky = true, observer = observer)
}
