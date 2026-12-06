package io.legado.app.help.config

import kotlin.math.roundToInt

enum class MainBottomBarStyle(val value: Int) {
    TRADITIONAL(0),
    FLOATING(1),
    DUAL_METABALL(2),
    BOTTOM_CONNECTED(3);

    val isLiquidDroplet: Boolean
        get() = this == DUAL_METABALL || this == BOTTOM_CONNECTED

    companion object {
        fun fromValue(value: Int): MainBottomBarStyle {
            return entries.firstOrNull { it.value == value } ?: FLOATING
        }
    }
}

object FloatingBottomBarConfig {

    const val AUTOMATIC_BOTTOM_DISTANCE_PX = -1
    const val DEFAULT_BOTTOM_DISTANCE_PX = 40
    const val MIN_BOTTOM_DISTANCE_PX = 0
    const val MAX_BOTTOM_DISTANCE_PX = 100
    const val BOTTOM_DISTANCE_STEP_PX = 5
    const val BOTTOM_DISTANCE_SLIDER_STEPS =
        (MAX_BOTTOM_DISTANCE_PX - MIN_BOTTOM_DISTANCE_PX) / BOTTOM_DISTANCE_STEP_PX - 1
    const val DEFAULT_TRANSPARENCY_PERCENT = 40
    const val MIN_TRANSPARENCY_PERCENT = 0
    const val MAX_TRANSPARENCY_PERCENT = 100
    const val DEFAULT_AUTO_HIDE_DELAY_SECONDS = 5
    val AUTO_HIDE_DELAY_OPTIONS_SECONDS = listOf(0, 2, 5)
    const val DEFAULT_HIDDEN_CONTENT_INSET_PX = 24
    const val MIN_HIDDEN_CONTENT_INSET_PX = 0
    const val MAX_HIDDEN_CONTENT_INSET_PX = 100
    const val HIDDEN_CONTENT_INSET_STEP_PX = 5
    const val HIDDEN_CONTENT_INSET_SLIDER_STEPS =
        (MAX_HIDDEN_CONTENT_INSET_PX - MIN_HIDDEN_CONTENT_INSET_PX) / HIDDEN_CONTENT_INSET_STEP_PX - 1

    private const val AUTOMATIC_BOTTOM_DISTANCE_DP = 12

    /** 自动距离沿用旧版 12dp，显式值按物理像素解析。 */
    fun resolveBottomDistancePx(storedDistancePx: Int, density: Float): Int {
        if (storedDistancePx != AUTOMATIC_BOTTOM_DISTANCE_PX) {
            return normalizeBottomDistancePx(storedDistancePx)
        }
        val safeDensity = density.takeIf { it > 0f } ?: 1f
        return (AUTOMATIC_BOTTOM_DISTANCE_DP * safeDensity).roundToInt()
            .coerceIn(MIN_BOTTOM_DISTANCE_PX, MAX_BOTTOM_DISTANCE_PX)
    }

    fun normalizeBottomDistancePx(value: Int): Int {
        val clamped = value.coerceIn(MIN_BOTTOM_DISTANCE_PX, MAX_BOTTOM_DISTANCE_PX)
        return (
            (clamped - MIN_BOTTOM_DISTANCE_PX).toFloat() / BOTTOM_DISTANCE_STEP_PX
        ).roundToInt() * BOTTOM_DISTANCE_STEP_PX + MIN_BOTTOM_DISTANCE_PX
    }

    fun normalizeTransparencyPercent(value: Int): Int {
        return value.coerceIn(MIN_TRANSPARENCY_PERCENT, MAX_TRANSPARENCY_PERCENT)
    }

    fun surfaceAlpha(transparencyPercent: Int): Float {
        return 1f - normalizeTransparencyPercent(transparencyPercent) / 100f
    }

    fun normalizeAutoHideDelaySeconds(value: Int): Int {
        return if (value in AUTO_HIDE_DELAY_OPTIONS_SECONDS) value else DEFAULT_AUTO_HIDE_DELAY_SECONDS
    }

    fun normalizeHiddenContentInsetPx(value: Int): Int {
        val clamped = value.coerceIn(MIN_HIDDEN_CONTENT_INSET_PX, MAX_HIDDEN_CONTENT_INSET_PX)
        return (
            (clamped - MIN_HIDDEN_CONTENT_INSET_PX).toFloat() / HIDDEN_CONTENT_INSET_STEP_PX
        ).roundToInt() * HIDDEN_CONTENT_INSET_STEP_PX + MIN_HIDDEN_CONTENT_INSET_PX
    }
}
