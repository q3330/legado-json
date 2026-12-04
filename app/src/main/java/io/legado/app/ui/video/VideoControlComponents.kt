package io.legado.app.ui.video

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.legado.app.ui.design.components.compose.NgDialogSurface
import io.legado.app.R
import io.legado.app.help.gsyVideo.VideoPlaybackBridge
import io.legado.app.help.gsyVideo.VideoPlaybackState
import io.legado.app.help.video.VideoTrackOption
import io.legado.app.model.VideoPlay
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

internal sealed interface VideoHudState {
    data class Seek(
        val targetMs: Long,
        val durationMs: Long,
        val deltaSec: Int,
    ) : VideoHudState

    data class Volume(val percent: Int) : VideoHudState
    data class Brightness(val percent: Int) : VideoHudState
    data class Speed(val speed: Float) : VideoHudState
    data class Toast(val message: String) : VideoHudState
}

/**
 * 独立手势识别层：
 * - 四边防误触安全区（避免与系统侧滑返回/状态栏下拉冲突）
 * - 横向固定窗口灵敏度 Seek（满屏对应 30s~120s，长电影也可精细微调）
 * - 左侧亮度读取真实系统亮度起点、右侧音量、长按倍速、双击左快退10s/中暂停/右快进10s
 * - 锁屏态拦截所有手势，仅轻点唤醒解锁按钮
 */
@Composable
internal fun VideoGestureOverlay(
    state: VideoPlaybackState,
    mode: VideoPresentation,
    locked: Boolean,
    enabled: Boolean,
    onTap: () -> Unit,
    onHudChange: (VideoHudState?) -> Unit,
    onFlashHud: (VideoHudState) -> Unit,
) {
    val current by rememberUpdatedState(state)
    val context = LocalContext.current
    val density = LocalDensity.current
    val canSwitchEpisode = VideoPlay.episodes.orEmpty().size > 1
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val edgeGuardHorizontalPx = with(density) { 24.dp.toPx() }
    val edgeGuardTopPx = with(density) { 32.dp.toPx() }
    val edgeGuardBottomPx = with(density) { 28.dp.toPx() }
    val episodeSwipeThresholdPx = with(density) { 64.dp.toPx() }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(locked, enabled) {
                if (!enabled) return@pointerInput
                var inLongPressSpeed = false
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { offset ->
                        if (locked) return@detectTapGestures
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val dur = current.duration
                        when {
                            dur > 0 && offset.x < width * 0.28f -> {
                                val target = (current.position - 10_000L).coerceAtLeast(0L)
                                VideoPlaybackBridge.seekTo(target)
                                onFlashHud(VideoHudState.Seek(target, dur, -10))
                            }
                            dur > 0 && offset.x > width * 0.72f -> {
                                val target = (current.position + 10_000L).coerceAtMost(dur)
                                VideoPlaybackBridge.seekTo(target)
                                onFlashHud(VideoHudState.Seek(target, dur, 10))
                            }
                            else -> {
                                VideoPlaybackBridge.toggle()
                            }
                        }
                    },
                    onLongPress = {
                        if (!locked && current.playing) {
                            inLongPressSpeed = true
                            val holdSpeed = VideoPlay.longPressSpeed / 10f
                            VideoPlaybackBridge.speed(holdSpeed, temporary = true)
                            onHudChange(VideoHudState.Speed(holdSpeed))
                        }
                    },
                    onPress = {
                        try {
                            awaitRelease()
                        } finally {
                            if (inLongPressSpeed) {
                                inLongPressSpeed = false
                                VideoPlaybackBridge.restoreSpeed()
                                onHudChange(null)
                            }
                        }
                    },
                )
            }
            .pointerInput(mode, locked, enabled, canSwitchEpisode) {
                if (locked || !enabled) return@pointerInput
                var startX = 0f
                var dx = 0f
                var dy = 0f
                var position = 0L
                var axis = 0 // 0=未定, 1=横向进度, 2=纵向音量/亮度/切集
                var ignoredByEdge = false
                var startVolume = 0
                var startBrightness = 0.5f
                val activity = context as? Activity
                val maxVolume = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

                detectDragGestures(
                    onDragStart = { start ->
                        startX = start.x
                        dx = 0f
                        dy = 0f
                        axis = 0
                        position = current.position
                        ignoredByEdge = start.x < edgeGuardHorizontalPx ||
                            start.x > size.width - edgeGuardHorizontalPx ||
                            start.y < edgeGuardTopPx ||
                            start.y > size.height - edgeGuardBottomPx
                        if (!ignoredByEdge) {
                            startVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                            startBrightness = resolveInitialBrightness(activity, context)
                        }
                    },
                    onDrag = { change, amount ->
                        if (ignoredByEdge) return@detectDragGestures
                        change.consume()
                        dx += amount.x
                        dy += amount.y
                        if (axis == 0) {
                            if (abs(dx) < 8f && abs(dy) < 8f) return@detectDragGestures
                            axis = if (abs(dx) > abs(dy)) 1 else 2
                        }
                        if (axis == 1) {
                            val dur = current.duration
                            if (dur <= 0L) return@detectDragGestures
                            val windowMs = dur.coerceIn(30_000L, 120_000L)
                            val deltaMs = (dx / size.width.coerceAtLeast(1) * windowMs).roundToLong()
                            val targetMs = (position + deltaMs).coerceIn(0L, dur)
                            val actualDeltaSec = ((targetMs - position) / 1000L).toInt()
                            onHudChange(VideoHudState.Seek(targetMs, dur, actualDeltaSec))
                        } else if (mode == VideoPresentation.IMMERSIVE &&
                            canSwitchEpisode &&
                            startX in size.width * 0.22f..size.width * 0.78f
                        ) {
                            onHudChange(VideoHudState.Toast(if (dy < 0) "松手切换下一集" else "松手切换上一集"))
                        } else if (startX > size.width / 2f) {
                            val height = size.height.coerceAtLeast(1).toFloat()
                            val target = (startVolume - dy / (height * 0.8f) * maxVolume)
                                .roundToLong()
                                .toInt()
                                .coerceIn(0, maxVolume)
                            audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                            onHudChange(VideoHudState.Volume(target * 100 / maxVolume))
                        } else {
                            val height = size.height.coerceAtLeast(1).toFloat()
                            val target = (startBrightness - dy / (height * 0.8f)).coerceIn(0.01f, 1f)
                            activity?.window?.let { win ->
                                win.attributes = win.attributes.apply { screenBrightness = target }
                            }
                            onHudChange(VideoHudState.Brightness((target * 100).toInt()))
                        }
                    },
                    onDragCancel = {
                        ignoredByEdge = false
                        onHudChange(null)
                    },
                    onDragEnd = {
                        if (!ignoredByEdge) {
                            if (axis == 1 && current.duration > 0L) {
                                val windowMs = current.duration.coerceIn(30_000L, 120_000L)
                                val deltaMs = (dx / size.width.coerceAtLeast(1) * windowMs).roundToLong()
                                val targetMs = (position + deltaMs).coerceIn(0L, current.duration)
                                VideoPlaybackBridge.seekTo(targetMs)
                            } else if (axis == 2 &&
                                mode == VideoPresentation.IMMERSIVE &&
                                canSwitchEpisode &&
                                startX in size.width * 0.22f..size.width * 0.78f &&
                                abs(dy) >= episodeSwipeThresholdPx
                            ) {
                                VideoPlaybackBridge.next(if (dy < 0) 1 else -1)
                            }
                        }
                        ignoredByEdge = false
                        onHudChange(null)
                    },
                )
            }
    )
}

private fun resolveInitialBrightness(activity: Activity?, context: Context): Float {
    val winBrightness = activity?.window?.attributes?.screenBrightness ?: -1f
    if (winBrightness in 0f..1f) return winBrightness.coerceAtLeast(0.01f)
    val sysBrightness = runCatching {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
    }.getOrDefault(128)
    return (sysBrightness / 255f).coerceIn(0.01f, 1f)
}

/**
 * 居中/顶部半透明 HUD：结构化展示进度预览、音量、亮度、长按倍速与轻提示。
 */
@Composable
internal fun BoxScope.VideoHudOverlay(
    hud: VideoHudState?,
    accentColor: Color,
) {
    hud ?: return
    when (hud) {
        is VideoHudState.Speed -> {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "${hud.speed}× 倍速播放中",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        is VideoHudState.Seek -> {
            val deltaLabel = when {
                hud.deltaSec > 0 -> "+${hud.deltaSec}s"
                hud.deltaSec < 0 -> "${hud.deltaSec}s"
                else -> "0s"
            }
            val fraction = if (hud.durationMs > 0L) {
                (hud.targetMs.toFloat() / hud.durationMs).coerceIn(0f, 1f)
            } else 0f
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(min = 172.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.76f))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (hud.deltaSec >= 0) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "${videoTime(hud.targetMs)} / ${videoTime(hud.durationMs)}",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = deltaLabel,
                    color = accentColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .width(136.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = accentColor,
                    trackColor = Color.White.copy(alpha = 0.24f),
                )
            }
        }
        is VideoHudState.Volume -> {
            VideoMeterHud(
                icon = if (hud.percent <= 0) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                label = "音量 ${hud.percent}%",
                fraction = hud.percent / 100f,
                accentColor = accentColor,
            )
        }
        is VideoHudState.Brightness -> {
            VideoMeterHud(
                icon = Icons.Rounded.BrightnessMedium,
                label = "亮度 ${hud.percent}%",
                fraction = hud.percent / 100f,
                accentColor = accentColor,
            )
        }
        is VideoHudState.Toast -> {
            Text(
                text = hud.message,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun BoxScope.VideoMeterHud(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    fraction: Float,
    accentColor: Color,
) {
    Column(
        modifier = Modifier
            .align(Alignment.Center)
            .widthIn(min = 148.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.76f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier
                .width(116.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = accentColor,
            trackColor = Color.White.copy(alpha = 0.24f),
        )
    }
}

/**
 * 带二级缓冲条与片头/片尾刻度标记的自定义视频进度条。
 */
@Composable
internal fun VideoSeekBar(
    state: VideoPlaybackState,
    accentColor: Color,
    skipIntroSec: Int,
    skipOutroSec: Int,
    onTouch: () -> Unit,
    onScrubbing: (Boolean) -> Unit,
) {
    DisposableEffect(Unit) { onDispose { onScrubbing(false) } }
    var draggingPosMs by remember { mutableStateOf<Long?>(null) }
    var trackWidthPx by remember { mutableIntStateOf(1) }

    val duration = state.duration.coerceAtLeast(0L)
    val displayPos = draggingPosMs ?: state.position.coerceIn(0L, duration.coerceAtLeast(0L))
    val playFraction = if (duration > 0L) (displayPos.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val bufferedFraction = (state.buffered.coerceIn(0, 100) / 100f).coerceAtLeast(playFraction)
    val introFraction = if (duration > 0L && skipIntroSec > 0) {
        (skipIntroSec * 1000f / duration).coerceIn(0f, 0.45f)
    } else null
    val outroFraction = if (duration > 0L && skipOutroSec > 0 && duration > skipOutroSec * 1000L + 5000L) {
        ((duration - skipOutroSec * 1000f) / duration).coerceIn(0.55f, 1f)
    } else null

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = videoTime(displayPos),
            color = Color.White,
            fontSize = 11.sp,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(34.dp)
                .padding(horizontal = 10.dp)
                .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
                .pointerInput(duration) {
                    if (duration <= 0L) return@pointerInput
                    detectTapGestures { offset ->
                        val frac = (offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                        VideoPlaybackBridge.seekTo((frac * duration).roundToLong())
                        onTouch()
                    }
                }
                .pointerInput(duration) {
                    if (duration <= 0L) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val frac = (offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                            draggingPosMs = (frac * duration).roundToLong()
                            onScrubbing(true)
                            onTouch()
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val frac = (change.position.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                            draggingPosMs = (frac * duration).roundToLong()
                            onTouch()
                        },
                        onDragCancel = {
                            draggingPosMs = null
                            onScrubbing(false)
                        },
                        onDragEnd = {
                            draggingPosMs?.let { VideoPlaybackBridge.seekTo(it) }
                            draggingPosMs = null
                            onScrubbing(false)
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
            ) {
                val trackHeight = 3.dp.toPx()
                val cy = size.height / 2f
                val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)

                // 底轨
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.26f),
                    topLeft = Offset(0f, cy - trackHeight / 2f),
                    size = Size(size.width, trackHeight),
                    cornerRadius = corner,
                )
                // 二级缓冲条
                if (bufferedFraction > 0f) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.50f),
                        topLeft = Offset(0f, cy - trackHeight / 2f),
                        size = Size(size.width * bufferedFraction, trackHeight),
                        cornerRadius = corner,
                    )
                }
                // 已播放进度
                if (playFraction > 0f) {
                    drawRoundRect(
                        color = accentColor,
                        topLeft = Offset(0f, cy - trackHeight / 2f),
                        size = Size(size.width * playFraction, trackHeight),
                        cornerRadius = corner,
                    )
                }
                // 片头 / 片尾刻度标记
                val markRadius = 2.5.dp.toPx()
                introFraction?.let { frac ->
                    drawCircle(
                        color = Color.Yellow.copy(alpha = 0.9f),
                        radius = markRadius,
                        center = Offset(size.width * frac, cy),
                    )
                }
                outroFraction?.let { frac ->
                    drawCircle(
                        color = Color.Yellow.copy(alpha = 0.9f),
                        radius = markRadius,
                        center = Offset(size.width * frac, cy),
                    )
                }
                // 滑块圆点
                val thumbRadius = if (draggingPosMs != null) 6.5.dp.toPx() else 5.dp.toPx()
                drawCircle(
                    color = Color.White,
                    radius = thumbRadius,
                    center = Offset((size.width * playFraction).coerceIn(thumbRadius, (size.width - thumbRadius).coerceAtLeast(thumbRadius)), cy),
                )
            }
        }
        Text(
            text = videoTime(duration),
            color = Color.White,
            fontSize = 11.sp,
            maxLines = 1,
        )
    }
}

/**
 * 左侧居中锁屏/解锁图标按钮。
 */
@Composable
internal fun BoxScope.VideoLockButton(
    locked: Boolean,
    onToggle: () -> Unit,
) {
    IconButton(
        onClick = onToggle,
        modifier = Modifier
            .align(Alignment.CenterStart)
            .padding(start = 12.dp)
            .size(42.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f)),
    ) {
        Icon(
            imageVector = if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
            contentDescription = if (locked) "解锁屏幕" else "锁定屏幕",
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * 居中播放错误卡片：支持重试、一键切换播放内核（Media3 <-> IJKPlayer）与外部播放器兜底。
 */
@Composable
internal fun BoxScope.VideoErrorOverlay(
    error: String,
    accentColor: Color,
    otherEngineLabel: String,
    onRetry: () -> Unit,
    onSwitchEngine: () -> Unit,
    onOpenExternal: () -> Unit,
) {
    Column(
        Modifier
            .align(Alignment.Center)
            .widthIn(max = 360.dp)
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.82f))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "暂时无法播放",
            color = Color.White,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = error,
            modifier = Modifier.padding(top = 6.dp),
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 12.sp,
            lineHeight = 17.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onRetry) {
                Text("重试", color = accentColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            TextButton(onClick = onSwitchEngine) {
                Text("切$otherEngineLabel", color = Color.White, fontSize = 13.sp)
            }
            TextButton(onClick = onOpenExternal) {
                Text("外部播放器", color = Color.White.copy(alpha = 0.88f), fontSize = 13.sp)
            }
        }
    }
}

/**
 * 即将跳过片尾的可取消轻提示条。
 */
@Composable
internal fun BoxScope.VideoOutroSkipBanner(
    countdownSec: Int?,
    accentColor: Color,
    onCancel: () -> Unit,
) {
    countdownSec ?: return
    Row(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 14.dp, bottom = 72.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black.copy(alpha = 0.76f))
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "${countdownSec}s 后跳过片尾",
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = "取消",
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = onCancel)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            color = accentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * 多音轨与字幕轨选择弹窗。
 */
@Composable
internal fun VideoTrackSheet(
    audioTracks: List<VideoTrackOption>,
    subtitleTracks: List<VideoTrackOption>,
    onSelectAudio: (String) -> Unit,
    onSelectSubtitle: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismiss) {
        NgDialogSurface {
            val colors = videoContentColors()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "音轨与字幕",
                    color = colors.content,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (audioTracks.isNotEmpty()) {
                    Text("音轨", color = colors.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    audioTracks.forEach { track ->
                        TrackOptionRow(
                            label = track.label,
                            selected = track.selected,
                            onClick = { onSelectAudio(track.id); onDismiss() },
                        )
                    }
                }
                if (subtitleTracks.isNotEmpty()) {
                    Text("字幕", color = colors.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    val noneSelected = subtitleTracks.none { it.selected }
                    TrackOptionRow(
                        label = "关闭字幕",
                        selected = noneSelected,
                        onClick = { onSelectSubtitle(null); onDismiss() },
                    )
                    subtitleTracks.forEach { track ->
                        TrackOptionRow(
                            label = track.label,
                            selected = track.selected,
                            onClick = { onSelectSubtitle(track.id); onDismiss() },
                        )
                    }
                }
                if (audioTracks.isEmpty() && subtitleTracks.isEmpty()) {
                    Text("当前视频无可选多音轨或内封字幕", color = colors.muted, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun TrackOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = videoContentColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.selectedContainer else colors.cell)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            color = if (selected) colors.onAccent else colors.content,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = colors.onAccent,
            )
        }
    }
}

/**
 * 复刻 TVBoxOS 底部横向可滚动胶囊按钮，支持任意数量追剧功能按钮而不挤压换行。
 */
@Composable
internal fun VideoActionPill(
    text: String,
    active: Boolean = false,
    accentColor: Color = Color.White,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val bgColor = when {
        !enabled -> Color.White.copy(alpha = 0.08f)
        active -> accentColor.copy(alpha = 0.24f)
        else -> Color.White.copy(alpha = 0.14f)
    }
    val textColor = when {
        !enabled -> Color.White.copy(alpha = 0.42f)
        active -> accentColor
        else -> Color.White
    }
    Box(
        modifier = Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(bgColor)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/**
 * 顶部左右独立悬浮徽章：
 * - 左上角：系统时间（HH:mm），由 [showTime] 独立控制
 * - 右上角：实时网速（及全屏控制栏展开时的分辨率），由 [showNetSpeed] 独立控制
 */
@Composable
internal fun BoxScope.VideoScreenDisplayOverlay(
    state: VideoPlaybackState,
    netSpeedText: String,
    windowed: Boolean,
    controlsVisible: Boolean,
    showNetSpeed: Boolean,
    showTime: Boolean,
) {
    val showResolution = !windowed && controlsVisible && state.width > 0 && state.height > 0
    if (!showTime && !showNetSpeed && !showResolution) return

    val topPadding = if (!windowed && controlsVisible) 48.dp else 10.dp

    if (showTime) {
        val clockText by produceState(initialValue = formatSystemClock()) {
            while (true) {
                value = formatSystemClock()
                delay(5_000L)
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = topPadding, start = 12.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black.copy(alpha = 0.56f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                text = clockText,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }

    if (showNetSpeed || showResolution) {
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = topPadding, end = 12.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black.copy(alpha = 0.56f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showResolution) {
                Text(
                    text = "${state.width}×${state.height}",
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
            if (showNetSpeed) {
                Text(
                    text = netSpeedText,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun formatSystemClock(): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

/**
 * 屏幕居中三键控制组：[上一集] [播放/暂停] [下一集]，纯图标圆钮样式。
 */
@Composable
internal fun BoxScope.VideoCenterTransportControls(
    playing: Boolean,
    ended: Boolean,
    showEpisodeButtons: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    compact: Boolean,
    onPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
) {
    val mainSize = if (compact) 48.dp else 58.dp
    val mainIconSize = if (compact) 28.dp else 34.dp
    val sideSize = if (compact) 38.dp else 46.dp
    val sideIconSize = if (compact) 22.dp else 26.dp
    val spacing = if (compact) 22.dp else 32.dp

    Row(
        modifier = Modifier.align(Alignment.Center),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing),
    ) {
        if (showEpisodeButtons) {
            IconButton(
                onClick = onPrevious,
                enabled = hasPrevious,
                modifier = Modifier
                    .size(sideSize)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = if (hasPrevious) 0.52f else 0.24f)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "上一集",
                    tint = Color.White.copy(alpha = if (hasPrevious) 1f else 0.4f),
                    modifier = Modifier.size(sideIconSize),
                )
            }
        }

        IconButton(
            onClick = onTogglePlay,
            modifier = Modifier
                .size(mainSize)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.58f)),
        ) {
            Icon(
                imageVector = when {
                    playing -> Icons.Rounded.Pause
                    ended -> Icons.Rounded.Replay
                    else -> Icons.Rounded.PlayArrow
                },
                contentDescription = if (playing) "暂停" else if (ended) "重播" else "播放",
                tint = Color.White,
                modifier = Modifier.size(mainIconSize),
            )
        }

        if (showEpisodeButtons) {
            IconButton(
                onClick = onNext,
                enabled = hasNext,
                modifier = Modifier
                    .size(sideSize)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = if (hasNext) 0.52f else 0.24f)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "下一集",
                    tint = Color.White.copy(alpha = if (hasNext) 1f else 0.4f),
                    modifier = Modifier.size(sideIconSize),
                )
            }
        }
    }
}

/**
 * 紧凑型控制栏图标按钮（支持激活态高亮）。
 */
@Composable
internal fun VideoControlIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean = false,
    accentColor: Color = Color.White,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(36.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> Color.White.copy(alpha = 0.4f)
                active -> accentColor
                else -> Color.White
            },
            modifier = Modifier.size(20.dp),
        )
    }
}

internal data class VideoToolItem(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
    val active: Boolean = false,
    val enabled: Boolean = true,
    val dismissOnClick: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * 整合播放工具面板：将重播、刷新、片头尾、比例、内核、硬软解、音轨字幕、弹幕、屏显、小窗、外部播放器以及播放配置统一以按钮卡片收纳。
 */
@Composable
internal fun VideoToolsSheet(
    items: List<VideoToolItem>,
    onDismiss: () -> Unit,
) {
    Dialog(onDismiss) {
        NgDialogSurface {
            val colors = videoContentColors()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "播放工具",
                    color = colors.content,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                items.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowItems.forEach { item ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (item.active) colors.selectedContainer else colors.cell)
                                    .clickable(enabled = item.enabled, role = Role.Button) {
                                        if (item.dismissOnClick) onDismiss()
                                        item.onClick()
                                    }
                                    .padding(horizontal = 6.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = when {
                                        !item.enabled -> colors.muted.copy(alpha = 0.45f)
                                        item.active -> colors.onAccent
                                        else -> colors.content
                                    },
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = item.label,
                                    color = when {
                                        !item.enabled -> colors.muted.copy(alpha = 0.45f)
                                        item.active -> colors.onAccent
                                        else -> colors.content
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = if (item.active) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

internal object VideoIcons {
    val AspectRatio = Icons.Rounded.AspectRatio
    val AutoPlay = Icons.Rounded.PlayArrow
    val BottomProgress = Icons.Rounded.LinearScale
    val Danmaku = Icons.Rounded.Subtitles
    val Decode = Icons.Rounded.ViewInAr
    val Engine = Icons.Rounded.Memory
    val Episodes = Icons.Rounded.VideoLibrary
    val External = Icons.AutoMirrored.Rounded.OpenInNew
    val FallbackEngine = Icons.Rounded.SwapHoriz
    val Fullscreen = Icons.Rounded.Fullscreen
    val FullscreenExit = Icons.Rounded.FullscreenExit
    val HoldSpeed = Icons.Rounded.FastForward
    val NetSpeed = Icons.Rounded.NetworkCheck
    val Pip = Icons.Rounded.PictureInPictureAlt
    val Refresh = Icons.Rounded.Refresh
    val Replay = Icons.Rounded.Replay
    val Rotate = Icons.Rounded.ScreenRotation
    val ScreenDisplay = Icons.Rounded.Visibility
    val Skip = Icons.Rounded.Timer
    val Speed = Icons.Rounded.Speed
    val Time = Icons.Rounded.Schedule
    val Tracks = Icons.Rounded.ClosedCaption
    val Tune = Icons.Rounded.Tune
}
