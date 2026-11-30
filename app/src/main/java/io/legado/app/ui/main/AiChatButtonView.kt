package io.legado.app.ui.main

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.graphics.ColorUtils
import io.legado.app.help.ai.AiChatSessionRunner
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.NgThemeRuntimeAssets
import io.legado.app.lib.theme.accentColor
import io.legado.app.ui.main.chatentry.AiEntryRingStatus
import io.legado.app.utils.dpToPx
import kotlin.math.abs
import kotlin.math.sin

class AiChatButtonView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        maskFilter = BlurMaskFilter(6f.dp, BlurMaskFilter.Blur.NORMAL)
    }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val breathPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 1.2f.dp
        alpha = (255 * 0.22f).toInt()
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.LEFT
        typeface = Typeface.create(NgThemeRuntimeAssets.appTypeface(context) ?: Typeface.DEFAULT, Typeface.BOLD)
    }
    private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val statusRingTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f.dp
    }
    private val statusRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.8f.dp
        strokeCap = Paint.Cap.ROUND
    }
    private val statusBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val statusBadgeCheckPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 1.6f.dp
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val statusSweepMatrix = Matrix()
    private val sparkPath = Path()
    private val frameCallback = object : Runnable {
        override fun run() {
            invalidate()
            if (isShown) {
                postOnAnimation(this)
            }
        }
    }

    private var accent = context.accentColor
    var debugRingStatus: AiEntryRingStatus = AiEntryRingStatus.NONE
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0f
    private var startY = 0f
    private var dragging = false
    private var framePosted = false

    init {
        isClickable = true
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startTicker()
    }

    override fun onDetachedFromWindow() {
        stopTicker()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) {
            startTicker()
        } else {
            stopTicker()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height).toFloat()
        if (size <= 0f) return
        val elapsed = SystemClock.uptimeMillis()
        val breathe = wave(elapsed, 3600L)
        val spark = wave(elapsed, 2800L)
        val cx = width * 0.5f
        val cy = height * 0.5f
        val radius = size * 27f / 72f
        val main = accent
        val deep = ColorUtils.blendARGB(accent, Color.BLACK, 0.22f)
        val light = ColorUtils.blendARGB(accent, Color.WHITE, 0.42f)

        // Soft ambient colored glow shadow
        shadowPaint.color = ColorUtils.setAlphaComponent(main, (255 * 0.32f).toInt())
        canvas.drawCircle(cx, cy + size * 3.8f / 72f, size * 25f / 72f, shadowPaint)

        // Jewel-like rich 3-stop gradient orb
        bgPaint.shader = LinearGradient(
            cx - radius,
            cy - radius,
            cx + radius,
            cy + radius,
            intArrayOf(light, main, deep),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, bgPaint)
        bgPaint.shader = null

        // Top-left glass specular highlight
        breathPaint.alpha = ((0.16f + 0.12f * breathe) * 255).toInt()
        canvas.drawOval(
            cx - radius * 0.62f,
            cy - radius * 0.78f,
            cx + radius * 0.34f,
            cy - radius * 0.12f,
            breathPaint
        )
        breathPaint.alpha = 255

        // Crisp translucent glass rim
        strokePaint.strokeWidth = 1.4f.dp
        strokePaint.alpha = (255 * 0.36f).toInt()
        canvas.drawCircle(cx, cy, radius - 0.8f.dp, strokePaint)

        // Centered modern AI label + animated 4-point sparkle
        textPaint.textSize = size * 21.5f / 72f
        val textW = textPaint.measureText("AI")
        val fm = textPaint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) * 0.5f + size * 1.2f / 72f
        canvas.drawText("AI", cx - textW * 0.5f - size * 2.2f / 72f, baseline, textPaint)

        sparkPaint.alpha = ((0.52f + 0.48f * spark) * 255).toInt()
        buildSparkPath()
        canvas.save()
        canvas.scale(
            0.90f + 0.16f * spark,
            0.90f + 0.16f * spark,
            width * 51f / 72f,
            height * 23f / 72f
        )
        canvas.drawPath(sparkPath, sparkPaint)
        canvas.restore()
        sparkPaint.alpha = 255

        drawAiTaskStatusRing(canvas, cx, cy, radius, elapsed)
    }

    private fun drawAiTaskStatusRing(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        buttonRadius: Float,
        elapsed: Long,
    ) {
        val ringRadius = buttonRadius + 3.2f.dp
        val isEInk = AppConfig.isEInkMode
        if (debugRingStatus != AiEntryRingStatus.NONE) {
            when (debugRingStatus) {
                AiEntryRingStatus.RUNNING -> {
                    val amber = Color.parseColor("#F59E0B")
                    statusRingTrackPaint.color = ColorUtils.setAlphaComponent(amber, 64)
                    canvas.drawCircle(cx, cy, ringRadius, statusRingTrackPaint)
                    if (isEInk) {
                        statusRingPaint.shader = null
                        statusRingPaint.color = amber
                        canvas.drawCircle(cx, cy, ringRadius, statusRingPaint)
                    } else {
                        val angle = ((elapsed % 1600L).toFloat() / 1600f) * 360f
                        val sweep = SweepGradient(
                            cx,
                            cy,
                            intArrayOf(
                                ColorUtils.setAlphaComponent(amber, 20),
                                ColorUtils.setAlphaComponent(amber, 90),
                                amber,
                                Color.parseColor("#FEF08A"),
                                ColorUtils.setAlphaComponent(amber, 20),
                            ),
                            floatArrayOf(0f, 0.45f, 0.82f, 0.94f, 1f),
                        )
                        statusSweepMatrix.setRotate(angle, cx, cy)
                        sweep.setLocalMatrix(statusSweepMatrix)
                        statusRingPaint.shader = sweep
                        canvas.drawCircle(cx, cy, ringRadius, statusRingPaint)
                        statusRingPaint.shader = null
                    }
                }

                AiEntryRingStatus.SUCCESS -> {
                    val emerald = Color.parseColor("#22C55E")
                    statusRingPaint.shader = null
                    statusRingPaint.color = emerald
                    canvas.drawCircle(cx, cy, ringRadius, statusRingPaint)
                    val bx = cx + buttonRadius * 0.72f
                    val by = cy - buttonRadius * 0.72f
                    statusBadgePaint.color = emerald
                    canvas.drawCircle(bx, by, 6.5f.dp, statusBadgePaint)
                    canvas.drawLine(bx - 2.6f.dp, by + 0.2f.dp, bx - 0.6f.dp, by + 2.2f.dp, statusBadgeCheckPaint)
                    canvas.drawLine(bx - 0.6f.dp, by + 2.2f.dp, bx + 2.8f.dp, by - 1.8f.dp, statusBadgeCheckPaint)
                }

                AiEntryRingStatus.ERROR -> {
                    val errorRed = Color.parseColor("#EF4444")
                    val pulse = if (isEInk) 1f else 0.48f + 0.52f * wave(elapsed, 1000L)
                    statusRingPaint.shader = null
                    statusRingPaint.color = ColorUtils.setAlphaComponent(errorRed, (pulse * 255).toInt())
                    canvas.drawCircle(cx, cy, ringRadius, statusRingPaint)
                    statusBadgePaint.color = errorRed
                    canvas.drawCircle(cx + buttonRadius * 0.72f, cy - buttonRadius * 0.72f, 5.5f.dp, statusBadgePaint)
                }

                AiEntryRingStatus.NONE -> Unit
            }
            return
        }

        val runs = AiChatSessionRunner.activeRuns.value
        val notices = AiChatSessionRunner.completedNotices.value
        val hasPending = runs.values.any { it.pendingConfirmation != null }
        val isRunning = runs.isNotEmpty()
        val latestNotice = notices.maxByOrNull { it.completedAt }
        if (!hasPending && !isRunning && latestNotice == null) return

        when {
            hasPending -> {
                val pulse = if (isEInk) 1f else 0.45f + 0.55f * wave(elapsed, 900L)
                val amber = Color.parseColor("#F59E0B")
                statusRingPaint.shader = null
                statusRingPaint.color = ColorUtils.setAlphaComponent(amber, (pulse * 255).toInt())
                canvas.drawCircle(cx, cy, ringRadius, statusRingPaint)
                statusBadgePaint.color = amber
                canvas.drawCircle(cx + buttonRadius * 0.72f, cy - buttonRadius * 0.72f, 5.5f.dp, statusBadgePaint)
            }

            isRunning -> {
                statusRingTrackPaint.color = ColorUtils.setAlphaComponent(accent, 56)
                canvas.drawCircle(cx, cy, ringRadius, statusRingTrackPaint)
                if (isEInk) {
                    statusRingPaint.shader = null
                    statusRingPaint.color = accent
                    canvas.drawCircle(cx, cy, ringRadius, statusRingPaint)
                } else {
                    val angle = ((elapsed % 1800L).toFloat() / 1800f) * 360f
                    val sweep = SweepGradient(
                        cx,
                        cy,
                        intArrayOf(
                            ColorUtils.setAlphaComponent(accent, 0),
                            ColorUtils.setAlphaComponent(accent, 40),
                            ColorUtils.setAlphaComponent(accent, 220),
                            Color.WHITE,
                            ColorUtils.setAlphaComponent(accent, 0),
                        ),
                        floatArrayOf(0f, 0.55f, 0.84f, 0.96f, 1f),
                    )
                    statusSweepMatrix.setRotate(angle, cx, cy)
                    sweep.setLocalMatrix(statusSweepMatrix)
                    statusRingPaint.shader = sweep
                    canvas.drawCircle(cx, cy, ringRadius, statusRingPaint)
                    statusRingPaint.shader = null
                }
            }

            latestNotice != null -> {
                val badgeColor = if (latestNotice.succeeded) {
                    Color.parseColor("#22C55E")
                } else {
                    Color.parseColor("#EF4444")
                }
                statusRingPaint.shader = null
                statusRingPaint.color = badgeColor
                canvas.drawCircle(cx, cy, ringRadius, statusRingPaint)
                val bx = cx + buttonRadius * 0.72f
                val by = cy - buttonRadius * 0.72f
                statusBadgePaint.color = badgeColor
                canvas.drawCircle(bx, by, 6.5f.dp, statusBadgePaint)
                if (latestNotice.succeeded) {
                    canvas.drawLine(bx - 2.6f.dp, by + 0.2f.dp, bx - 0.6f.dp, by + 2.2f.dp, statusBadgeCheckPaint)
                    canvas.drawLine(bx - 0.6f.dp, by + 2.2f.dp, bx + 2.8f.dp, by - 1.8f.dp, statusBadgeCheckPaint)
                }
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val parentView = parent as? View ?: return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                startX = x
                startY = y
                dragging = false
                parentView.parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!dragging && abs(dx) + abs(dy) > touchSlop) {
                    dragging = true
                }
                if (dragging) {
                    val margin = 8.dpToPx().toFloat()
                    val maxX = (parentView.width - width - margin).coerceAtLeast(margin)
                    val maxY = (parentView.height - height - margin).coerceAtLeast(margin)
                    x = (startX + dx).coerceIn(margin, maxX)
                    y = (startY + dy).coerceIn(margin, maxY)
                }
                return true
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                parentView.parent?.requestDisallowInterceptTouchEvent(false)
                if (!dragging && event.actionMasked == MotionEvent.ACTION_UP) {
                    performClick()
                }
                dragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    fun updateAccentColor(color: Int) {
        if (accent != color) {
            accent = color
            invalidate()
        }
    }

    private fun buildSparkPath() {
        fun sx(value: Float) = width * value / 72f
        fun sy(value: Float) = height * value / 72f
        sparkPath.reset()
        sparkPath.moveTo(sx(52f), sy(15f))
        sparkPath.lineTo(sx(54f), sy(20f))
        sparkPath.lineTo(sx(59f), sy(22f))
        sparkPath.lineTo(sx(54f), sy(24f))
        sparkPath.lineTo(sx(52f), sy(29f))
        sparkPath.lineTo(sx(50f), sy(24f))
        sparkPath.lineTo(sx(45f), sy(22f))
        sparkPath.lineTo(sx(50f), sy(20f))
        sparkPath.close()
    }

    private fun wave(elapsed: Long, duration: Long): Float {
        val phase = (elapsed % duration).toFloat() / duration
        return ((sin((phase * Math.PI * 2 - Math.PI / 2)).toFloat() + 1f) / 2f)
    }

    private fun startTicker() {
        if (!framePosted) {
            framePosted = true
            postOnAnimation(frameCallback)
        }
    }

    private fun stopTicker() {
        framePosted = false
        removeCallbacks(frameCallback)
    }

    private val Float.dp: Float
        get() = this * resources.displayMetrics.density
}
