package io.legado.app.ui.video

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import io.legado.app.ui.design.theme.NgColorMath
import io.legado.app.ui.design.theme.NgTheme

@Immutable
internal data class VideoContentColors(
    val surface: Color,
    val cell: Color,
    val content: Color,
    val muted: Color,
    val accent: Color,
    val selectedContainer: Color,
    val onAccent: Color,
)

/** Video surfaces follow the active NG theme roles (and E-Ink) while keeping opaque contrast for playback overlays. */
@Composable
internal fun videoContentColors(): VideoContentColors {
    val theme = NgTheme.snapshot
    return remember(theme) {
        if (theme.isEInk) {
            VideoContentColors(
                surface = Color(theme.colors.dialogContainer),
                cell = Color(theme.colors.surfaceContainerLow),
                content = Color(theme.colors.onSurface),
                muted = Color(theme.colors.onSurfaceVariant),
                accent = Color(theme.colors.primary),
                selectedContainer = Color(theme.colors.inverseSurface),
                onAccent = Color(theme.colors.inverseOnSurface),
            )
        } else {
            val surfaceInt = NgColorMath.opaque(theme.colors.surface)
            val rawCell = NgColorMath.opaque(theme.colors.surfaceContainer)
            val cellInt = if (NgColorMath.contrastRatio(surfaceInt, rawCell) >= 1.07) {
                rawCell
            } else {
                val target = if (theme.isDark) android.graphics.Color.WHITE else android.graphics.Color.BLACK
                NgColorMath.blend(surfaceInt, target, if (theme.isDark) 0.08f else 0.045f)
            }
            VideoContentColors(
                surface = Color(surfaceInt),
                cell = Color(cellInt),
                content = Color(theme.colors.onSurface),
                muted = Color(theme.colors.onSurfaceVariant),
                accent = Color(theme.colors.primary),
                selectedContainer = Color(videoSelectedContainer(theme.colors.primary)),
                onAccent = Color.White,
            )
        }
    }
}

/** Only filled selections are darkened, so white labels and checks remain readable. */
private fun videoSelectedContainer(primary: Int): Int {
    val background = NgColorMath.opaque(primary)
    val white = android.graphics.Color.WHITE
    if (NgColorMath.contrastRatio(background, white) >= 4.5) return background
    var low = 0f
    var high = 1f
    repeat(12) {
        val amount = (low + high) / 2
        val candidate = NgColorMath.blend(background, android.graphics.Color.BLACK, amount)
        if (NgColorMath.contrastRatio(candidate, white) >= 4.5) high = amount else low = amount
    }
    return NgColorMath.blend(background, android.graphics.Color.BLACK, high)
}
