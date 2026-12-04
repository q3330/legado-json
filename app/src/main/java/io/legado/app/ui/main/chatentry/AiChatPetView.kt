package io.legado.app.ui.main.chatentry

import io.legado.app.help.pet.rethrowFatalPetError
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import io.legado.app.R
import io.legado.app.help.ai.AiChatSessionRunner
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.NgThemeRuntimeAssets
import io.legado.app.lib.theme.accentColor
import io.legado.pet.api.PetSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

// A cancelled synchronous decoder may still be allocating until it returns.
private val petPreparation = Mutex()

enum class AiEntryRingStatus {
    NONE,
    RUNNING,
    SUCCESS,
    ERROR,
}

/** Transparent app-local surface. Coordinates passed across the plugin boundary are viewport dp. */
class AiChatPetView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val hitBounds = RectF()
    private val statusBubbleBounds = RectF()
    private val screenLocation = IntArray(2)
    private val loadScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loadJob: Job? = null
    private var aiStatusObserveJob: Job? = null
    private var bubblePressed = false
    private val statusBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val statusTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f
    }
    private val statusBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.0f
    }
    private val statusDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val statusTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11f
        typeface = Typeface.create(NgThemeRuntimeAssets.appTypeface(context) ?: Typeface.DEFAULT, Typeface.BOLD)
    }
    private val statusSweepMatrix = Matrix()
    private val debugRingTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
    }
    private val debugRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.8f
        strokeCap = Paint.Cap.ROUND
    }
    var debugRingStatus: AiEntryRingStatus = AiEntryRingStatus.NONE
        set(value) {
            if (field == value) return
            field = value
            invalidate()
            updateTicker()
        }
    private var generation = 0L
    private var binding: PetBinding? = null
    private var hostActive = false
    private var visibleToPlugin: Boolean? = null
    private var lastFrameTime = 0L
    private var insetLeft = 0f
    private var insetTop = 0f
    private var insetRight = 0f
    private var insetBottom = 0f
    private val viewportWidth get() = (width - insetLeft - insetRight) / density
    private val viewportHeight get() = (height - insetTop - insetBottom) / density
    private var pointerId = MotionEvent.INVALID_POINTER_ID
    private var downX = 0f
    private var downY = 0f
    private var maxDragDistance = 0f
    private var lifecycleReady = false

    var onAssetLoadFailed: (() -> Unit)? = null

    private val frameCallback = Runnable {
        if (visibleToPlugin == true) {
            advanceClock()
            invalidate()
            updateTicker()
        }
    }

    init {
        isClickable = true
        isFocusable = true
        isSaveEnabled = false
        contentDescription = context.getString(R.string.ai_pet_open_chat)
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            if (insetLeft != bars.left.toFloat() || insetTop != bars.top.toFloat() ||
                insetRight != bars.right.toFloat() || insetBottom != bars.bottom.toFloat()) {
                cancelPointer()
                insetLeft = bars.left.toFloat()
                insetTop = bars.top.toFloat()
                insetRight = bars.right.toFloat()
                insetBottom = bars.bottom.toFloat()
                resize()
            }
            insets
        }
        lifecycleReady = true
    }

    internal fun bindPet(value: PetBinding?) {
        if (binding !== value) {
            cancelPointer()
            cancelPreparation()
            pauseSession()
            binding?.onFailure = null
            binding = value
            visibleToPlugin = null
            hitBounds.setEmpty()
            listenForFailure()
            resize()
        }
        syncVisibility()
        invalidate()
    }

    private fun listenForFailure() {
        binding?.onFailure = {
            clearPointer()
            stopTicker()
            hitBounds.setEmpty()
            invalidate()
            onAssetLoadFailed?.invoke()
        }
    }

    private fun cancelPreparation() {
        generation++
        loadJob?.cancel()
        loadJob = null
    }

    private fun prepare(current: PetBinding) {
        if (current.session != null || current.failed || current.retired || loadJob?.isActive == true) return
        val ticket = generation
        loadJob = loadScope.launch {
            petPreparation.withLock {
                // withContext can discard a completed result when the view detaches during preparation.
                var candidate: PetSession? = null
                try {
                    withContext(Dispatchers.IO) { candidate = current.openSession() }
                    if (generation == ticket && binding === current && !current.retired && !current.failed) {
                        val ready = requireNotNull(candidate)
                        candidate = null
                        current.attach(ready)
                        resize()
                        syncVisibility()
                        invalidate()
                    }
                } catch (cancelled: CancellationException) {
                    if (!isActive) throw cancelled
                    if (generation == ticket) current.fail("createSession", cancelled)
                } catch (failure: Throwable) {
                    failure.rethrowFatalPetError()
                    if (generation == ticket) current.fail("createSession", failure)
                } finally {
                    candidate?.let(current::closeSession)
                    if (generation == ticket) loadJob = null
                }
            }
        }
    }

    fun setHostActive(active: Boolean) {
        hostActive = active
        syncVisibility()
    }

    fun isTouchOnPet(rawX: Float, rawY: Float): Boolean {
        if (visibleToPlugin != true) return false
        getLocationOnScreen(screenLocation)
        return hitTest(xDp(rawX - screenLocation[0]), yDp(rawY - screenLocation[1]))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ViewCompat.requestApplyInsets(this)
        listenForFailure()
        startObservingAiStatus()
        resize()
        syncVisibility()
    }

    override fun onDetachedFromWindow() {
        aiStatusObserveJob?.cancel()
        aiStatusObserveJob = null
        cancelPreparation()
        pauseSession()
        binding?.onFailure = null
        super.onDetachedFromWindow()
    }

    private fun startObservingAiStatus() {
        aiStatusObserveJob?.cancel()
        aiStatusObserveJob = loadScope.launch {
            combine(
                AiChatSessionRunner.activeRuns,
                AiChatSessionRunner.completedNotices,
            ) { runs, notices -> runs.size to notices.size }
                .collect {
                    invalidate()
                    updateTicker()
                }
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (lifecycleReady) syncVisibility()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (lifecycleReady) syncVisibility()
    }

    private fun syncVisibility() {
        val current = binding
        if (!hostActive || !isAttachedToWindow || !isShown || windowVisibility != VISIBLE ||
            current == null || current.retired || current.failed) {
            if (loadJob?.isActive == true) cancelPreparation()
            pauseSession()
            return
        }
        if (current.session == null) {
            prepare(current)
            return
        }
        if (visibleToPlugin != true) {
            visibleToPlugin = true
            current.invoke("setVisible", Unit) { it.setVisible(true) }
        }
        updateTicker()
    }

    private fun pauseSession() {
        if (visibleToPlugin == true) {
            visibleToPlugin = false
            advanceClock()
            cancelPointer()
            binding?.invoke("setVisible", Unit) { it.setVisible(false) }
        }
        stopTicker()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cancelPointer()
        resize()
    }

    private fun resize() {
        val w = viewportWidth
        val h = viewportHeight
        if (w > 0f && h > 0f) binding?.invoke("resize", Unit) { it.resize(w, h) }
        hitBounds.setEmpty()
        invalidate()
        updateTicker()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (viewportWidth <= 0f || viewportHeight <= 0f) return
        binding?.invoke("draw", Unit) {
            val save = canvas.save()
            try {
                canvas.translate(insetLeft, insetTop)
                canvas.scale(density, density)
                canvas.clipRect(0f, 0f, viewportWidth, viewportHeight)
                it.draw(canvas)
                hitBounds.set(it.hitBounds)
                if (!hitBounds.intersect(0f, 0f, viewportWidth, viewportHeight)) hitBounds.setEmpty()
                drawDebugStatusRing(canvas)
                drawAiStatusBubble(canvas)
            } finally {
                canvas.restoreToCount(save)
            }
        }
    }

    private fun hasActiveAiAnimation(): Boolean {
        if (AppConfig.isEInkMode) return false
        return AiChatSessionRunner.activeRuns.value.isNotEmpty() ||
            debugRingStatus == AiEntryRingStatus.RUNNING ||
            debugRingStatus == AiEntryRingStatus.ERROR
    }

    private fun drawDebugStatusRing(canvas: Canvas) {
        if (debugRingStatus == AiEntryRingStatus.NONE || hitBounds.isEmpty) return
        val cx = hitBounds.centerX()
        val cy = hitBounds.centerY()
        val ringRadius = (maxOf(hitBounds.width(), hitBounds.height()) * 0.52f + 4f).coerceAtLeast(18f)
        val isEInk = AppConfig.isEInkMode
        val elapsed = SystemClock.uptimeMillis()
        when (debugRingStatus) {
            AiEntryRingStatus.RUNNING -> {
                val amber = Color.parseColor("#F59E0B")
                debugRingTrackPaint.color = ColorUtils.setAlphaComponent(amber, 64)
                canvas.drawCircle(cx, cy, ringRadius, debugRingTrackPaint)
                if (isEInk) {
                    debugRingPaint.shader = null
                    debugRingPaint.color = amber
                    canvas.drawCircle(cx, cy, ringRadius, debugRingPaint)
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
                    debugRingPaint.shader = sweep
                    canvas.drawCircle(cx, cy, ringRadius, debugRingPaint)
                    debugRingPaint.shader = null
                }
            }

            AiEntryRingStatus.SUCCESS -> {
                val emerald = Color.parseColor("#22C55E")
                debugRingTrackPaint.color = ColorUtils.setAlphaComponent(emerald, 48)
                canvas.drawCircle(cx, cy, ringRadius + 1.5f, debugRingTrackPaint)
                debugRingPaint.shader = null
                debugRingPaint.color = emerald
                canvas.drawCircle(cx, cy, ringRadius, debugRingPaint)
            }

            AiEntryRingStatus.ERROR -> {
                val errorRed = Color.parseColor("#EF4444")
                val pulse = if (isEInk) 1f else {
                    val phase = (elapsed % 1000L).toFloat() / 1000f
                    0.48f + 0.52f * ((sin((phase * Math.PI * 2 - Math.PI / 2)).toFloat() + 1f) / 2f)
                }
                debugRingTrackPaint.color = ColorUtils.setAlphaComponent(errorRed, 52)
                canvas.drawCircle(cx, cy, ringRadius + 1.5f, debugRingTrackPaint)
                debugRingPaint.shader = null
                debugRingPaint.color = ColorUtils.setAlphaComponent(errorRed, (pulse * 255).toInt())
                canvas.drawCircle(cx, cy, ringRadius, debugRingPaint)
            }

            AiEntryRingStatus.NONE -> Unit
        }
    }

    private fun drawAiStatusBubble(canvas: Canvas) {
        statusBubbleBounds.setEmpty()
        if (hitBounds.isEmpty) return
        val runs = AiChatSessionRunner.activeRuns.value
        val notices = AiChatSessionRunner.completedNotices.value
        val pendingRun = runs.values.firstOrNull { it.pendingConfirmation != null }
        val latestRun = runs.values.maxByOrNull { it.startedAt }
        val latestNotice = notices.maxByOrNull { it.completedAt }
        if (pendingRun == null && latestRun == null && latestNotice == null) return

        val label = when {
            pendingRun != null -> "待确认 · 点我审批"
            latestRun != null -> {
                if (runs.size > 1) {
                    "AI 运行中 · ${runs.size}"
                } else {
                    latestRun.latestToolDisplayName()?.let { "AI · $it" } ?: "AI 执行中..."
                }
            }
            latestNotice != null -> {
                if (latestNotice.succeeded) "已完成 ✓" else "任务已结束"
            }
            else -> return
        }

        val maxTextWidth = 140f
        var displayLabel = label
        while (displayLabel.length > 4 && statusTextPaint.measureText(displayLabel) > maxTextWidth) {
            displayLabel = displayLabel.dropLast(2) + "…"
        }
        val textWidth = statusTextPaint.measureText(displayLabel)
        val dotSpace = 10f
        val padH = 9f
        val bubbleW = padH + dotSpace + textWidth + padH
        val bubbleH = 24f
        val centerX = hitBounds.centerX().coerceIn(bubbleW / 2f + 6f, (viewportWidth - bubbleW / 2f - 6f).coerceAtLeast(bubbleW / 2f + 6f))
        val preferredTop = hitBounds.top - bubbleH - 6f
        val top = if (preferredTop >= 6f) preferredTop else (hitBounds.bottom + 6f).coerceAtMost((viewportHeight - bubbleH - 6f).coerceAtLeast(6f))
        statusBubbleBounds.set(centerX - bubbleW / 2f, top, centerX + bubbleW / 2f, top + bubbleH)

        val isNight = AppConfig.isNightTheme
        val isEInk = AppConfig.isEInkMode
        statusBgPaint.color = when {
            isEInk -> if (isNight) Color.BLACK else Color.WHITE
            isNight -> Color.argb(242, 30, 32, 38)
            else -> Color.argb(245, 255, 255, 255)
        }
        statusTextPaint.color = if (isNight) Color.argb(245, 240, 242, 246) else Color.argb(242, 28, 32, 38)

        val radius = bubbleH / 2f
        canvas.drawRoundRect(statusBubbleBounds, radius, radius, statusBgPaint)

        val elapsed = SystemClock.uptimeMillis()
        val accent = context.accentColor
        val amber = Color.parseColor("#F59E0B")
        val emerald = Color.parseColor("#22C55E")
        val errorRed = Color.parseColor("#EF4444")

        when {
            pendingRun != null -> {
                val pulse = if (isEInk) 1f else {
                    val phase = (elapsed % 900L).toFloat() / 900f
                    0.45f + 0.55f * ((sin((phase * Math.PI * 2 - Math.PI / 2)).toFloat() + 1f) / 2f)
                }
                statusBorderPaint.shader = null
                statusBorderPaint.color = ColorUtils.setAlphaComponent(amber, (pulse * 255).toInt())
                canvas.drawRoundRect(statusBubbleBounds, radius, radius, statusBorderPaint)
                statusDotPaint.color = amber
            }

            latestRun != null -> {
                statusTrackPaint.color = ColorUtils.setAlphaComponent(accent, 55)
                canvas.drawRoundRect(statusBubbleBounds, radius, radius, statusTrackPaint)
                if (isEInk) {
                    statusBorderPaint.shader = null
                    statusBorderPaint.color = statusTextPaint.color
                    canvas.drawRoundRect(statusBubbleBounds, radius, radius, statusBorderPaint)
                } else {
                    val angle = ((elapsed % 1800L).toFloat() / 1800f) * 360f
                    val sweep = SweepGradient(
                        statusBubbleBounds.centerX(),
                        statusBubbleBounds.centerY(),
                        intArrayOf(
                            ColorUtils.setAlphaComponent(accent, 0),
                            ColorUtils.setAlphaComponent(accent, 45),
                            ColorUtils.setAlphaComponent(accent, 230),
                            accent,
                            ColorUtils.setAlphaComponent(accent, 0),
                        ),
                        floatArrayOf(0f, 0.55f, 0.85f, 0.96f, 1f),
                    )
                    statusSweepMatrix.setRotate(angle, statusBubbleBounds.centerX(), statusBubbleBounds.centerY())
                    sweep.setLocalMatrix(statusSweepMatrix)
                    statusBorderPaint.shader = sweep
                    canvas.drawRoundRect(statusBubbleBounds, radius, radius, statusBorderPaint)
                    statusBorderPaint.shader = null
                }
                statusDotPaint.color = accent
            }

            latestNotice != null -> {
                val accentColor = if (latestNotice.succeeded) emerald else errorRed
                statusBorderPaint.shader = null
                statusBorderPaint.color = accentColor
                canvas.drawRoundRect(statusBubbleBounds, radius, radius, statusBorderPaint)
                statusDotPaint.color = accentColor
            }
        }

        val dotCx = statusBubbleBounds.left + padH + 3.2f
        val dotCy = statusBubbleBounds.centerY()
        canvas.drawCircle(dotCx, dotCy, 3.2f, statusDotPaint)

        val fm = statusTextPaint.fontMetrics
        val textBaseline = statusBubbleBounds.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(displayLabel, statusBubbleBounds.left + padH + dotSpace, textBaseline, statusTextPaint)
    }

    private fun xDp(value: Float) = (value - insetLeft) / density
    private fun yDp(value: Float) = (value - insetTop) / density

    private fun hitTest(x: Float, y: Float) =
        (!statusBubbleBounds.isEmpty && statusBubbleBounds.contains(x, y)) ||
            (hitBounds.contains(x, y) && binding?.invoke("hitTest", false) { it.hitTest(x, y) } == true)

    private fun movePointer(event: MotionEvent, index: Int) {
        val x = event.getX(index)
        val y = event.getY(index)
        maxDragDistance = maxOf(maxDragDistance, hypot(x - downX, y - downY))
        binding?.invoke("move", Unit) {
            it.move(xDp(x), yDp(y), event.eventTime, maxDragDistance > 6f * density)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val current = binding ?: return false
        if (current.session == null || visibleToPlugin != true) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val x = xDp(event.x)
                val y = yDp(event.y)
                if (!statusBubbleBounds.isEmpty && statusBubbleBounds.contains(x, y)) {
                    bubblePressed = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                bubblePressed = false
                if (!hitTest(x, y)) return false
                advanceClock()
                pointerId = event.getPointerId(0)
                downX = event.x
                downY = event.y
                maxDragDistance = 0f
                current.invoke("press", Unit) { it.press(x, y, event.eventTime) }
                if (!current.failed) parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                if (bubblePressed) return true
                val index = event.findPointerIndex(pointerId)
                if (index < 0) return false
                movePointer(event, index)
            }
            MotionEvent.ACTION_UP -> {
                if (bubblePressed) {
                    val inside = statusBubbleBounds.contains(xDp(event.x), yDp(event.y))
                    bubblePressed = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                    if (inside) performClick()
                    return true
                }
                val index = event.findPointerIndex(pointerId)
                if (index < 0) { cancelPointer(); return false }
                movePointer(event, index)
                val clicked = current.invoke("release", false) { it.release(xDp(event.getX(index)), yDp(event.getY(index))) }
                clearPointer()
                if (clicked) performClick()
            }
            MotionEvent.ACTION_POINTER_UP -> if (event.getPointerId(event.actionIndex) == pointerId) cancelPointer()
            MotionEvent.ACTION_CANCEL -> {
                bubblePressed = false
                cancelPointer()
            }
            MotionEvent.ACTION_POINTER_DOWN -> return pointerId != MotionEvent.INVALID_POINTER_ID
            else -> return false
        }
        updateTicker()
        invalidate()
        return true
    }

    override fun performClick(): Boolean {
        if (binding?.session == null || visibleToPlugin != true) return false
        return super.performClick()
    }

    private fun clearPointer() {
        pointerId = MotionEvent.INVALID_POINTER_ID
        parent?.requestDisallowInterceptTouchEvent(false)
    }

    private fun cancelPointer() {
        if (pointerId == MotionEvent.INVALID_POINTER_ID) return
        clearPointer()
        binding?.invoke("cancel", Unit) { it.cancel() }
        invalidate()
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "android.widget.Button"
        if (!hitBounds.isEmpty) {
            val bounds = Rect(
                (hitBounds.left * density + insetLeft).roundToInt(), (hitBounds.top * density + insetTop).roundToInt(),
                (hitBounds.right * density + insetLeft).roundToInt(), (hitBounds.bottom * density + insetTop).roundToInt(),
            )
            @Suppress("DEPRECATION")
            info.setBoundsInParent(bounds)
            getLocationOnScreen(screenLocation)
            bounds.offset(screenLocation[0], screenLocation[1])
            info.setBoundsInScreen(bounds)
        }
    }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_HOVER_EXIT && !hitTest(xDp(event.x), yDp(event.y))) return false
        return super.dispatchHoverEvent(event)
    }

    private fun updateTicker() {
        removeCallbacks(frameCallback)
        val pluginDelay = if (visibleToPlugin == true) binding?.invoke("nextFrameDelayMs", null as Long?) { it.nextFrameDelayMs() } else null
        val delay = when {
            visibleToPlugin == true && hasActiveAiAnimation() -> 16L
            else -> pluginDelay
        }
        if (delay == null) {
            lastFrameTime = 0L
            return
        }
        if (lastFrameTime == 0L) lastFrameTime = SystemClock.uptimeMillis()
        if (delay <= 16L) postOnAnimation(frameCallback) else postOnAnimationDelayed(frameCallback, delay)
    }

    private fun advanceClock() {
        if (lastFrameTime == 0L) return
        val now = SystemClock.uptimeMillis()
        val delta = (now - lastFrameTime).coerceAtLeast(0L)
        lastFrameTime = now
        binding?.invoke("advance", Unit) { it.advance(delta) }
    }

    private fun stopTicker() {
        removeCallbacks(frameCallback)
        lastFrameTime = 0L
    }
}
