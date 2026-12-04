package io.legado.app.ui.book.read

import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.core.view.WindowInsetsCompat
import io.legado.app.utils.setOnApplyWindowInsetsListenerCompat

/** The reader and its focused overlay must request the same system bar visibility. */
internal fun applyReadSystemBarVisibility(
    window: Window,
    isInMultiWindow: Boolean,
    toolBarHide: Boolean,
    hideStatusBar: Boolean,
    hideNavigationBar: Boolean,
    hideStatusBarForOverlay: Boolean = false,
) {
    val fullscreen = hideStatusBarForOverlay || toolBarHide && hideStatusBar
    window.insetsController?.run {
        systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hideNavigationBar) hide(WindowInsets.Type.navigationBars())
        else show(WindowInsets.Type.navigationBars())
        if (fullscreen) hide(WindowInsets.Type.statusBars())
        else show(WindowInsets.Type.statusBars())
    }
}

/** Temporary bar visibility changes must not resize the text viewport and restart speech. */
internal fun View.applyReadStatusBarPadding() {
    setOnApplyWindowInsetsListenerCompat { _, insets ->
        val top = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars()).top
        setPadding(paddingLeft, top, paddingRight, paddingBottom)
        insets
    }
}
