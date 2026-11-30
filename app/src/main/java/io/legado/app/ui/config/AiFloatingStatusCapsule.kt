package io.legado.app.ui.config

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.ai.AiChatSessionRunner
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.design.theme.NgTheme

private enum class AiCapsuleVisualState {
    PENDING_CONFIRM,
    RUNNING,
    COMPLETED,
}

private val CapsuleAmber = Color(0xFFF59E0B)
private val CapsuleEmerald = Color(0xFF22C55E)
private val CapsuleError = Color(0xFFEF4444)

fun openAiChatForSession(context: Context, sessionId: String) {
    val intent = Intent(context, AiChatActivity::class.java).apply {
        putExtra(AiChatActivity.EXTRA_SESSION_ID, sessionId)
        addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
    context.startActivity(intent)
}

/**
 * 全局 AI 后台任务悬浮进度胶囊：
 * - 运行中：外框流光旋转加载动效 + 实时中文工具进度或并发任务数
 * - 待确认：外框琥珀色呼吸脉冲 + 审批提示
 * - 已完成：外框翠绿色高亮边框 + 勾选图标与关闭按钮
 * - E-Ink 模式自动降级为静态高对比度边框
 */
@Composable
fun AiFloatingStatusCapsule(
    modifier: Modifier = Modifier,
    onOpenSession: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val activeRuns by AiChatSessionRunner.activeRuns.collectAsState()
    val completedNotices by AiChatSessionRunner.completedNotices.collectAsState()

    val pendingRun = activeRuns.values.firstOrNull { it.pendingConfirmation != null }
    val latestRun = activeRuns.values.maxByOrNull { it.startedAt }
    val latestNotice = completedNotices.maxByOrNull { it.completedAt }

    val visualState = when {
        pendingRun != null -> AiCapsuleVisualState.PENDING_CONFIRM
        latestRun != null -> AiCapsuleVisualState.RUNNING
        latestNotice != null -> AiCapsuleVisualState.COMPLETED
        else -> null
    }

    val targetSessionId = pendingRun?.conversationId
        ?: latestRun?.conversationId
        ?: latestNotice?.conversationId

    AnimatedVisibility(
        visible = visualState != null && targetSessionId != null,
        enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.92f),
        exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.92f),
        modifier = modifier,
    ) {
        if (visualState == null || targetSessionId == null) return@AnimatedVisibility

        val isEInk = AppConfig.isEInkMode
        val primaryColor = Color(NgTheme.colors.primary)
        val surfaceColor = if (isEInk) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f)
        }
        val textColor = MaterialTheme.colorScheme.onSurface
        val subTextColor = MaterialTheme.colorScheme.onSurfaceVariant

        val sweepAngle: Float
        val pulseAlpha: Float
        if (!isEInk && (visualState == AiCapsuleVisualState.RUNNING || visualState == AiCapsuleVisualState.PENDING_CONFIRM)) {
            val transition = rememberInfiniteTransition(label = "ai_capsule_border")
            val animatedSweep by transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1800, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "sweep_angle",
            )
            val animatedPulse by transition.animateFloat(
                initialValue = 0.42f,
                targetValue = 1.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "pulse_alpha",
            )
            sweepAngle = animatedSweep
            pulseAlpha = animatedPulse
        } else {
            sweepAngle = 0f
            pulseAlpha = 1f
        }

        val completedSucceeded = latestNotice?.succeeded != false
        val completedAccent = if (completedSucceeded) CapsuleEmerald else CapsuleError

        val labelText = when (visualState) {
            AiCapsuleVisualState.PENDING_CONFIRM -> "AI 待确认 · 点击审批"
            AiCapsuleVisualState.RUNNING -> {
                if (activeRuns.size > 1) {
                    "AI 运行中 · ${activeRuns.size} 个任务"
                } else {
                    val toolName = latestRun?.latestToolDisplayName()
                    if (!toolName.isNullOrBlank()) {
                        "AI · $toolName"
                    } else {
                        "AI 正在执行..."
                    }
                }
            }
            AiCapsuleVisualState.COMPLETED -> {
                when {
                    !completedSucceeded -> "AI 任务已结束 · 查看"
                    completedNotices.size > 1 -> "AI 已完成 ${completedNotices.size} 项"
                    else -> "AI 已完成 · 点击查看"
                }
            }
        }

        val pillShape = RoundedCornerShape(50)

        Box(
            modifier = Modifier
                .shadow(
                    elevation = if (isEInk) 0.dp else 6.dp,
                    shape = pillShape,
                    clip = false,
                )
                .clip(pillShape)
                .background(surfaceColor, pillShape)
                .drawWithContent {
                    drawContent()
                    val strokePx = 2.2.dp.toPx()
                    val inset = strokePx / 2f
                    val rectSize = Size(size.width - strokePx, size.height - strokePx)
                    val corner = CornerRadius(size.height / 2f, size.height / 2f)
                    when (visualState) {
                        AiCapsuleVisualState.RUNNING -> {
                            if (isEInk) {
                                drawRoundRect(
                                    color = textColor,
                                    topLeft = Offset(inset, inset),
                                    size = rectSize,
                                    cornerRadius = corner,
                                    style = Stroke(width = 1.5.dp.toPx()),
                                )
                            } else {
                                // Base subtle ring + rotating sweep glow
                                drawRoundRect(
                                    color = primaryColor.copy(alpha = 0.22f),
                                    topLeft = Offset(inset, inset),
                                    size = rectSize,
                                    cornerRadius = corner,
                                    style = Stroke(width = strokePx),
                                )
                                rotate(degrees = sweepAngle, pivot = center) {
                                    drawRoundRect(
                                        brush = Brush.sweepGradient(
                                            0.0f to primaryColor.copy(alpha = 0.0f),
                                            0.55f to primaryColor.copy(alpha = 0.08f),
                                            0.82f to primaryColor.copy(alpha = 0.85f),
                                            0.95f to primaryColor,
                                            1.0f to primaryColor.copy(alpha = 0.0f),
                                            center = center,
                                        ),
                                        topLeft = Offset(inset, inset),
                                        size = rectSize,
                                        cornerRadius = corner,
                                        style = Stroke(width = strokePx),
                                    )
                                }
                            }
                        }

                        AiCapsuleVisualState.PENDING_CONFIRM -> {
                            drawRoundRect(
                                color = if (isEInk) textColor else CapsuleAmber.copy(alpha = pulseAlpha),
                                topLeft = Offset(inset, inset),
                                size = rectSize,
                                cornerRadius = corner,
                                style = Stroke(width = strokePx),
                            )
                        }

                        AiCapsuleVisualState.COMPLETED -> {
                            drawRoundRect(
                                color = if (isEInk) textColor else completedAccent,
                                topLeft = Offset(inset, inset),
                                size = rectSize,
                                cornerRadius = corner,
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        }
                    }
                }
                .clickable {
                    if (onOpenSession != null) {
                        onOpenSession(targetSessionId)
                    } else {
                        openAiChatForSession(context, targetSessionId)
                    }
                }
                .heightIn(min = 38.dp)
                .widthIn(max = 260.dp)
                .padding(
                    start = 12.dp,
                    end = if (visualState == AiCapsuleVisualState.COMPLETED) 8.dp else 14.dp,
                    top = 7.dp,
                    bottom = 7.dp,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                when (visualState) {
                    AiCapsuleVisualState.RUNNING -> {
                        if (isEInk) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(textColor),
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = primaryColor,
                                trackColor = primaryColor.copy(alpha = 0.2f),
                            )
                        }
                    }

                    AiCapsuleVisualState.PENDING_CONFIRM -> {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = if (isEInk) textColor else CapsuleAmber,
                            modifier = Modifier.size(16.dp),
                        )
                    }

                    AiCapsuleVisualState.COMPLETED -> {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (isEInk) textColor else completedAccent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                Text(
                    text = labelText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (visualState == AiCapsuleVisualState.COMPLETED) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .clickable { AiChatSessionRunner.dismissCompletedNotices() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭提示",
                            tint = subTextColor,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}
