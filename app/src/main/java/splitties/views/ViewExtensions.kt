@file:Suppress("unused")

package splitties.views

import android.view.View
import androidx.annotation.ColorInt

inline var View.topPadding: Int
    get() = paddingTop
    set(value) = setPadding(paddingLeft, value, paddingRight, paddingBottom)

inline var View.bottomPadding: Int
    get() = paddingBottom
    set(value) = setPadding(paddingLeft, paddingTop, paddingRight, value)

var View.backgroundColor: Int
    @Deprecated("Write-only property", level = DeprecationLevel.HIDDEN)
    get() = throw UnsupportedOperationException()
    set(@ColorInt color) = setBackgroundColor(color)

inline fun View.onClick(crossinline block: (View) -> Unit) {
    setOnClickListener { block(it) }
}

inline fun View.onLongClick(
    consume: Boolean = true,
    crossinline block: (View) -> Unit,
) {
    setOnLongClickListener {
        block(it)
        consume
    }
}
