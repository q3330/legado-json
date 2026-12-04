@file:Suppress("unused")

package splitties.init

import android.content.Context

@Volatile
private var internalCtx: Context? = null

val appCtx: Context
    get() = internalCtx ?: error("appCtx has not been initialized yet")

fun injectAsAppCtx(context: Context) {
    internalCtx = context.applicationContext ?: context
}
