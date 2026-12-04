package io.legado.app.utils

import android.app.Notification
import android.os.Build
import androidx.core.app.NotificationCompat

/**
 * Android 16 (API 36) 进度中心实时通知辅助扩展。
 * 在 API 36+ 上使用 NotificationCompat.ProgressStyle 渲染分段进度条，
 * 在 Android 14/15 上保持标准 setProgress 兼容。
 */
fun NotificationCompat.Builder.applyAdaptiveProgress(
    max: Int,
    progress: Int,
    indeterminate: Boolean,
): NotificationCompat.Builder {
    setProgress(max.coerceAtLeast(1), progress.coerceIn(0, max.coerceAtLeast(1)), indeterminate)
    if (Build.VERSION.SDK_INT >= 36) {
        if (indeterminate || max <= 0) {
            setStyle(
                NotificationCompat.ProgressStyle()
                    .setProgressIndeterminate(true)
            )
        } else {
            val safeMax = max.coerceAtLeast(1)
            val safeProgress = progress.coerceIn(0, safeMax)
            setStyle(
                NotificationCompat.ProgressStyle()
                    .setProgress(safeProgress)
                    .setProgressSegments(
                        listOf(NotificationCompat.ProgressStyle.Segment(safeMax))
                    )
            )
        }
    }
    return this
}

/**
 * 构建带有 Android 16 进度样式的 Notification 实例（兼容标准 NotificationCompat.Builder）。
 */
fun NotificationCompat.Builder.buildWithAndroid16Progress(
    max: Int,
    progress: Int,
    indeterminate: Boolean,
): Notification = applyAdaptiveProgress(max, progress, indeterminate).build()
