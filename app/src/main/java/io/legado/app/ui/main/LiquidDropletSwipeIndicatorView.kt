package io.legado.app.ui.main

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewParent
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.DrawableCompat
import androidx.viewpager.widget.ViewPager
import io.legado.app.R
import io.legado.app.help.config.FloatingBottomBarConfig
import io.legado.app.help.config.MainBottomBarStyle
import io.legado.app.ui.design.theme.NgThemeResolver
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 主界面左右滑动液态水滴指示器。
 *
 * 仅在主界面 ViewPager 左右滑动时显示纯图标，切换完成后立即收缩/回流消融。
 * 两种形态均接入 Android 13+ RenderNode + AGSL RuntimeShader 实时背景透镜折射：
 * - [LiquidDropletStyle.DUAL_METABALL]：新旧双水滴 Metaball 融球拉丝过渡
 * - [LiquidDropletStyle.BOTTOM_CONNECTED]：底部独立显示全部导航微水珠（无外框容器），
 *   选中位置由与屏幕底边相连的凸起液态水滴包裹；通过双弹簧物理引擎驱动头尾错位拖尾与果冻回弹，
 *   滑动经过各图标时液态吞并微水珠并随后吐出，切换完成后向下回流进屏幕底边消散
 */
class LiquidDropletSwipeIndicatorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    data class DropletIconItem(
        val iconDrawable: Drawable?,
        val tintIcon: Boolean = true,
        val iconSizeDp: Int = 26,
    )

    private var items: List<DropletIconItem> = emptyList()
    private var dropletStyle: MainBottomBarStyle = MainBottomBarStyle.DUAL_METABALL
    private var bottomDistancePx: Int = 40
    private var navBarBottomInsetPx: Int = 0
    private var surfaceAlpha: Float = FloatingBottomBarConfig.surfaceAlpha(
        FloatingBottomBarConfig.DEFAULT_TRANSPARENCY_PERCENT,
    )

    var onTabClicked: ((Int) -> Unit)? = null
    private var touchDownX: Float = 0f
    private var touchDownY: Float = 0f
    private var trackingTouchSlot: Int = -1
    private val touchSlopPx: Float = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    private var currentPage: Int = 0
    private var anchorPage: Int = 0
    private var scrollPositionFloat: Float = 0f
    private var scrollState: Int = ViewPager.SCROLL_STATE_IDLE
    private var lastDirection: Int = 1

    private var appearProgress: Float = 0f
    private var appearAnimator: ValueAnimator? = null
    private var isHiding: Boolean = false

    // Dual-spring fluid physics for BOTTOM_CONNECTED mode (in normalized slot index space 0..count-1).
    private var headSlot: Float = 0f
    private var headVelSlot: Float = 0f
    private var footSlot: Float = 0f
    private var footVelSlot: Float = 0f
    private var physicsRunning: Boolean = false
    private var lastFrameNanos: Long = 0L

    // Real-time background refraction pipeline (Android 13+ minSdk = 33).
    private var backdropSourceView: View? = null
    private val backdropRenderNode = RenderNode("LiquidDropletBackdrop")
    private val refractionShader = RuntimeShader(LIQUID_DROPLET_REFRACTION_AGSL)
    private val fallbackShader = RuntimeShader(LIQUID_DROPLET_FALLBACK_AGSL)
    private val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = fallbackShader
    }
    private val ownerLocation = IntArray(2)
    private val sourceLocation = IntArray(2)
    private var isRecordingBackdrop: Boolean = false

    @ColorInt
    private var glassSurfaceColor: Int = Color.WHITE

    @ColorInt
    private var accentColor: Int = Color.BLUE

    @ColorInt
    private var iconTintColor: Int = Color.BLACK

    @ColorInt
    private var unselectedIconTintColor: Int = Color.GRAY

    private var isDarkTheme: Boolean = false

    private val showInterpolator = PathInterpolator(0.20f, 1.14f, 0.34f, 1f)
    private val hideInterpolator = DecelerateInterpolator(1.6f)

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!physicsRunning || visibility != VISIBLE) {
                physicsRunning = false
                return
            }
            val dt = if (lastFrameNanos == 0L) {
                0.016f
            } else {
                ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.033f)
            }
            lastFrameNanos = frameTimeNanos

            val target = scrollPositionFloat.coerceIn(0f, max(0, items.lastIndex).toFloat())

            // Snappy slightly-underdamped spring for the droplet head (lively jelly settle).
            val headStiffness = 340f
            val headDamping = 21f
            val headAcc = (target - headSlot) * headStiffness - headVelSlot * headDamping
            headVelSlot += headAcc * dt
            headSlot += headVelSlot * dt

            // Trailing surface-tension spring for the bottom foot (lags behind head for slanted neck).
            val footStiffness = 155f
            val footDamping = 19f
            val footAcc = (target - footSlot) * footStiffness - footVelSlot * footDamping
            footVelSlot += footAcc * dt
            footSlot += footVelSlot * dt

            invalidate()

            val settled = abs(target - headSlot) < 0.0015f &&
                abs(headVelSlot) < 0.008f &&
                abs(target - footSlot) < 0.0015f &&
                abs(footVelSlot) < 0.008f

            if (settled && scrollState == ViewPager.SCROLL_STATE_IDLE && !isHiding) {
                headSlot = target
                footSlot = target
                headVelSlot = 0f
                footVelSlot = 0f
                physicsRunning = false
            } else {
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
    }

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        visibility = GONE
        refreshThemeColors()
    }

    fun setBackdropSource(sourceView: View?) {
        if (backdropSourceView === sourceView) return
        backdropSourceView = sourceView
        if (visibility == VISIBLE) {
            invalidate()
        }
    }

    fun refreshThemeColors() {
        val snapshot = NgThemeResolver.resolve(context)
        isDarkTheme = snapshot.isDark
        accentColor = snapshot.colors.primary
        iconTintColor = snapshot.colors.primary
        unselectedIconTintColor = ColorUtils.setAlphaComponent(
            snapshot.colors.onSurface,
            if (isDarkTheme) 216 else 196,
        )
        glassSurfaceColor = if (isDarkTheme) {
            ColorUtils.blendARGB(snapshot.colors.surfaceContainerHigh, Color.WHITE, 0.10f)
        } else {
            ColorUtils.blendARGB(snapshot.colors.surface, Color.WHITE, 0.60f)
        }
        if (visibility == VISIBLE) {
            invalidate()
        }
    }

    fun setItems(newItems: List<DropletIconItem>, selectedPage: Int) {
        items = newItems.map { item ->
            item.copy(
                iconDrawable = item.iconDrawable?.constantState?.newDrawable(resources)?.mutate()
                    ?: item.iconDrawable
            )
        }
        val safePage = selectedPage.coerceIn(0, max(0, items.lastIndex))
        currentPage = safePage
        anchorPage = safePage
        scrollPositionFloat = safePage.toFloat()
        snapPhysicsTo(safePage.toFloat())
        if (visibility == VISIBLE) {
            invalidate()
        }
    }

    fun setDropletStyle(style: MainBottomBarStyle) {
        if (!style.isLiquidDroplet || dropletStyle == style) return
        dropletStyle = style
        snapPhysicsTo(scrollPositionFloat)
        if (visibility == VISIBLE) {
            invalidate()
        }
    }

    fun estimatedOccupiedHeightPx(): Int {
        val extra = if (dropletStyle == MainBottomBarStyle.BOTTOM_CONNECTED) {
            (bottomDistancePx * 0.28f).coerceIn(0f, 28f.dp) + 64f.dp
        } else {
            bottomDistancePx + 72f.dp
        }
        return (navBarBottomInsetPx + extra).roundToInt()
    }

    fun showPersistent(animate: Boolean) {
        if (items.isEmpty()) return
        isHiding = false
        appearAnimator?.cancel()
        appearAnimator = null
        refreshThemeColors()
        if (visibility != VISIBLE) {
            visibility = VISIBLE
            snapPhysicsTo(scrollPositionFloat)
        }
        if (!animate) {
            appearProgress = 1f
            invalidate()
        } else {
            showDroplet()
        }
    }

    fun revealTemporarily() {
        refreshThemeColors()
        showDroplet()
        if (dropletStyle == MainBottomBarStyle.BOTTOM_CONNECTED) {
            ensurePhysicsRunning()
        }
    }

    fun hideWithAnimation() {
        hideDropletImmediately()
    }

    fun isPointInInteractiveArea(rawX: Float, rawY: Float): Boolean {
        if (visibility != VISIBLE || appearProgress <= 0.25f || items.isEmpty()) return false
        getLocationOnScreen(ownerLocation)
        val localX = rawX - ownerLocation[0]
        val localY = rawY - ownerLocation[1]
        return hitTestSlot(localX, localY) >= 0
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (visibility != VISIBLE || appearProgress <= 0.25f || items.isEmpty()) {
            trackingTouchSlot = -1
            return false
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val slot = hitTestSlot(event.x, event.y)
                if (slot >= 0) {
                    trackingTouchSlot = slot
                    touchDownX = event.x
                    touchDownY = event.y
                    return true
                }
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                if (trackingTouchSlot >= 0) {
                    val dx = abs(event.x - touchDownX)
                    val dy = abs(event.y - touchDownY)
                    if (dx > touchSlopPx || dy > touchSlopPx) {
                        trackingTouchSlot = -1
                        return false
                    }
                    return true
                }
                return false
            }

            MotionEvent.ACTION_UP -> {
                val slot = trackingTouchSlot
                trackingTouchSlot = -1
                if (slot >= 0 && hitTestSlot(event.x, event.y) == slot) {
                    onTabClicked?.invoke(slot)
                    return true
                }
                return false
            }

            MotionEvent.ACTION_CANCEL -> {
                trackingTouchSlot = -1
                return false
            }
        }
        return false
    }

    private fun hitTestSlot(x: Float, y: Float): Int {
        val count = items.size
        if (count <= 0 || width <= 0 || height <= 0) return -1
        return when (dropletStyle) {
            MainBottomBarStyle.BOTTOM_CONNECTED -> {
                val extraLift = (bottomDistancePx * 0.28f).coerceIn(0f, 28f.dp)
                val topBound = height - navBarBottomInsetPx - 74f.dp - extraLift
                if (y < topBound || y > height) return -1
                val sideMargin = 18f.dp
                val usableWidth = (width - sideMargin * 2f).coerceAtLeast(1f)
                val slotWidth = usableWidth / count.toFloat()
                ((x - sideMargin) / slotWidth).toInt().coerceIn(0, count - 1)
            }

            MainBottomBarStyle.DUAL_METABALL -> {
                val baseRadius = 29f.dp
                val centerY = height - navBarBottomInsetPx - bottomDistancePx - baseRadius - 10f.dp
                val dx = x - width * 0.5f
                val dy = y - centerY
                val hitR = 40f.dp
                if (dx * dx + dy * dy <= hitR * hitR) currentPage.coerceIn(0, count - 1) else -1
            }

            else -> -1
        }
    }

    fun setBottomDistancePx(distancePx: Int) {
        bottomDistancePx = distancePx.coerceAtLeast(0)
        if (visibility == VISIBLE) {
            invalidate()
        }
    }

    fun setNavBarBottomInsetPx(insetPx: Int) {
        navBarBottomInsetPx = insetPx.coerceAtLeast(0)
        if (visibility == VISIBLE) {
            invalidate()
        }
    }

    fun setSurfaceAlpha(alpha: Float) {
        surfaceAlpha = alpha.coerceIn(0.15f, 1f)
        if (visibility == VISIBLE) {
            invalidate()
        }
    }

    fun syncSelectedPage(position: Int) {
        val safePage = position.coerceIn(0, max(0, items.lastIndex))
        currentPage = safePage
        if (scrollState == ViewPager.SCROLL_STATE_IDLE) {
            anchorPage = safePage
            scrollPositionFloat = safePage.toFloat()
            if (visibility != VISIBLE) {
                snapPhysicsTo(safePage.toFloat())
            } else if (dropletStyle == MainBottomBarStyle.BOTTOM_CONNECTED) {
                ensurePhysicsRunning()
                invalidate()
            } else {
                invalidate()
            }
        }
    }

    fun onPageScrollStateChanged(state: Int, currentItem: Int) {
        scrollState = state
        val safeItem = currentItem.coerceIn(0, max(0, items.lastIndex))
        currentPage = safeItem
        when (state) {
            ViewPager.SCROLL_STATE_DRAGGING -> {
                anchorPage = safeItem
                scrollPositionFloat = safeItem.toFloat()
                if (visibility != VISIBLE) {
                    snapPhysicsTo(safeItem.toFloat())
                }
                refreshThemeColors()
                showDroplet()
                if (dropletStyle == MainBottomBarStyle.BOTTOM_CONNECTED) {
                    ensurePhysicsRunning()
                }
            }

            ViewPager.SCROLL_STATE_SETTLING -> {
                if (visibility != VISIBLE && appearProgress <= 0f) {
                    snapPhysicsTo(safeItem.toFloat())
                    refreshThemeColors()
                    showDroplet()
                }
                if (dropletStyle == MainBottomBarStyle.BOTTOM_CONNECTED) {
                    ensurePhysicsRunning()
                }
            }

            ViewPager.SCROLL_STATE_IDLE -> {
                anchorPage = safeItem
                scrollPositionFloat = safeItem.toFloat()
                if (visibility == VISIBLE) {
                    if (dropletStyle == MainBottomBarStyle.BOTTOM_CONNECTED) {
                        ensurePhysicsRunning()
                    }
                    invalidate()
                }
            }
        }
    }

    fun onPageScrolled(position: Int, positionOffset: Float) {
        if (items.isEmpty()) return
        val newScroll = (position + positionOffset).coerceIn(0f, items.lastIndex.toFloat())
        val diffFromAnchor = newScroll - anchorPage
        if (abs(diffFromAnchor) > 0.002f) {
            lastDirection = if (diffFromAnchor > 0f) 1 else -1
        }
        while (newScroll - anchorPage >= 1f && anchorPage < items.lastIndex) {
            anchorPage += 1
        }
        while (anchorPage - newScroll >= 1f && anchorPage > 0) {
            anchorPage -= 1
        }
        scrollPositionFloat = newScroll

        if (scrollState != ViewPager.SCROLL_STATE_IDLE || positionOffset > 0.002f) {
            if (visibility != VISIBLE || isHiding) {
                if (visibility != VISIBLE) {
                    snapPhysicsTo(newScroll)
                }
                refreshThemeColors()
                showDroplet()
            }
            if (dropletStyle == MainBottomBarStyle.BOTTOM_CONNECTED) {
                ensurePhysicsRunning()
            }
            invalidate()
        }
    }

    fun hideImmediatelyWithoutAnimation() {
        appearAnimator?.cancel()
        appearAnimator = null
        stopPhysics()
        isHiding = false
        appearProgress = 0f
        scrollState = ViewPager.SCROLL_STATE_IDLE
        visibility = GONE
    }

    private fun snapPhysicsTo(slot: Float) {
        headSlot = slot
        footSlot = slot
        headVelSlot = 0f
        footVelSlot = 0f
    }

    private fun ensurePhysicsRunning() {
        if (physicsRunning) return
        physicsRunning = true
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun stopPhysics() {
        if (!physicsRunning) return
        physicsRunning = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    private fun showDroplet() {
        if (items.isEmpty()) return
        isHiding = false
        if (visibility != VISIBLE) {
            visibility = VISIBLE
        }
        if (appearProgress >= 0.99f && appearAnimator?.isRunning != true) {
            appearProgress = 1f
            invalidate()
            return
        }
        appearAnimator?.cancel()
        appearAnimator = ValueAnimator.ofFloat(appearProgress, 1f).apply {
            duration = 125L
            interpolator = showInterpolator
            addUpdateListener { anim ->
                appearProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun hideDropletImmediately() {
        if (visibility != VISIBLE && appearProgress <= 0f) {
            stopPhysics()
            return
        }
        isHiding = true
        appearAnimator?.cancel()
        val hideDuration = if (dropletStyle == MainBottomBarStyle.BOTTOM_CONNECTED) 175L else 140L
        appearAnimator = ValueAnimator.ofFloat(appearProgress, 0f).apply {
            duration = hideDuration
            interpolator = hideInterpolator
            addUpdateListener { anim ->
                appearProgress = anim.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (isHiding && scrollState == ViewPager.SCROLL_STATE_IDLE) {
                        appearProgress = 0f
                        stopPhysics()
                        visibility = GONE
                    }
                }
            })
            start()
        }
    }

    override fun onDetachedFromWindow() {
        appearAnimator?.cancel()
        appearAnimator = null
        stopPhysics()
        backdropRenderNode.discardDisplayList()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (isRecordingBackdrop || items.isEmpty() || appearProgress <= 0.005f || width <= 0 || height <= 0) {
            return
        }

        val clampedAppear = appearProgress.coerceIn(0f, 1.08f)
        val alphaScale = appearProgress.coerceIn(0f, 1f)

        val delta = (scrollPositionFloat - anchorPage).coerceIn(-1f, 1f)
        val direction = when {
            delta > 0.001f -> 1
            delta < -0.001f -> -1
            else -> lastDirection
        }
        val progress = abs(delta).coerceIn(0f, 1f)
        val fromPage = anchorPage.coerceIn(0, items.lastIndex)
        val toPage = (anchorPage + direction).coerceIn(0, items.lastIndex)

        when (dropletStyle) {
            MainBottomBarStyle.DUAL_METABALL -> drawDualMetaballDroplets(
                canvas = canvas,
                fromPage = fromPage,
                toPage = toPage,
                progress = progress,
                direction = direction,
                appear = clampedAppear,
                alpha = alphaScale,
            )

            MainBottomBarStyle.BOTTOM_CONNECTED -> drawBottomConnectedDroplet(
                canvas = canvas,
                appear = clampedAppear,
                alpha = alphaScale,
            )

            else -> Unit
        }
    }

    /** 形态 1：双水滴 Metaball 融球拉丝过渡（接入实时背景液态玻璃折射）。 */
    private fun drawDualMetaballDroplets(
        canvas: Canvas,
        fromPage: Int,
        toPage: Int,
        progress: Float,
        direction: Int,
        appear: Float,
        alpha: Float,
    ) {
        val baseRadius = 29f.dp
        val centerY = height - navBarBottomInsetPx - bottomDistancePx - baseRadius - 10f.dp +
            (1f - alpha) * 14f.dp
        val midX = width * 0.5f

        val params: LiquidShaderParams
        val rectLeft: Float
        val rectTop: Float
        val rectRight: Float
        val rectBottom: Float

        if (fromPage == toPage || progress <= 0.005f) {
            val r = baseRadius * appear
            val pad = 30f.dp
            rectLeft = (midX - r - pad).coerceAtLeast(0f)
            rectTop = (centerY - r - pad).coerceAtLeast(0f)
            rectRight = (midX + r + pad).coerceAtMost(width.toFloat())
            rectBottom = (centerY + r + pad).coerceAtMost(height.toFloat())
            params = LiquidShaderParams(
                cx1 = midX,
                cy1 = centerY,
                rx1 = r,
                ry1 = r,
                cx2 = -1000f,
                cy2 = -1000f,
                r2 = 0f,
                smoothK = 0f,
                bottomMode = 0f,
                footX = midX,
                bottomY = height.toFloat(),
                miniSmoothK = 0f,
                alpha = alpha,
            )
            drawLiquidSurface(canvas, rectLeft, rectTop, rectRight, rectBottom, params)
            drawDropletIcon(canvas, fromPage, midX, centerY, appear, alpha, iconTintColor)
            return
        }

        val eased = (0.5f - 0.5f * cos(progress * PI)).toFloat()
        val spread = 66f.dp
        val oldX = midX - direction * spread * eased
        val newX = midX + direction * spread * (1f - eased)

        val oldR = baseRadius * (1f - 0.52f * eased).coerceAtLeast(0.18f) * appear
        val newR = baseRadius * (0.48f + 0.52f * eased).coerceAtLeast(0.18f) * appear

        val bridgeWave = sin(progress * PI).toFloat().coerceIn(0f, 1f)
        val smoothK = (18f.dp + 12f.dp * bridgeWave) * appear

        val pad = 36f.dp
        rectLeft = (min(oldX - oldR, newX - newR) - pad).coerceAtLeast(0f)
        rectTop = (centerY - baseRadius - pad).coerceAtLeast(0f)
        rectRight = (max(oldX + oldR, newX + newR) + pad).coerceAtMost(width.toFloat())
        rectBottom = (centerY + baseRadius + pad).coerceAtMost(height.toFloat())

        params = LiquidShaderParams(
            cx1 = oldX,
            cy1 = centerY,
            rx1 = oldR,
            ry1 = oldR,
            cx2 = newX,
            cy2 = centerY,
            r2 = newR,
            smoothK = smoothK,
            bottomMode = 0f,
            footX = midX,
            bottomY = height.toFloat(),
            miniSmoothK = 0f,
            alpha = alpha,
        )
        drawLiquidSurface(canvas, rectLeft, rectTop, rectRight, rectBottom, params)

        val oldIconAlpha = (1f - eased * 1.15f).coerceIn(0f, 1f) * alpha
        val newIconAlpha = ((eased - 0.08f) / 0.72f).coerceIn(0f, 1f) * alpha
        if (oldIconAlpha > 0.02f) {
            drawDropletIcon(
                canvas = canvas,
                pageIndex = fromPage,
                cx = oldX,
                cy = centerY,
                scale = (oldR / baseRadius).coerceIn(0.45f, 1.05f),
                alpha = oldIconAlpha,
                tintColor = iconTintColor,
            )
        }
        if (newIconAlpha > 0.02f) {
            drawDropletIcon(
                canvas = canvas,
                pageIndex = toPage,
                cx = newX,
                cy = centerY,
                scale = (newR / baseRadius).coerceIn(0.45f, 1.05f),
                alpha = newIconAlpha,
                tintColor = iconTintColor,
            )
        }
    }

    /**
     * 形态 2：底边水滴（升级版）。
     * - 未选中图标各自包裹在一颗极小巧的独立微水珠里（无任何整条外框容器）
     * - 选中图标由与屏幕底边相连的凸起大水滴包裹，通过双弹簧物理引擎驱动头尾错位拖尾与速度形变
     * - 大水滴滑过各图标时通过统一 AGSL Metaball 场液态吞并微水珠并放大，滑走后再吐出微水珠
     * - 切换完成后向下塌陷回流进屏幕底边消融
     */
    private fun drawBottomConnectedDroplet(
        canvas: Canvas,
        appear: Float,
        alpha: Float,
    ) {
        val count = items.size
        if (count <= 0) return

        val sideMargin = 18f.dp
        val usableWidth = (width - sideMargin * 2f).coerceAtLeast(1f)
        val slotWidth = usableWidth / count.toFloat()

        val clampedHeadSlot = headSlot.coerceIn(-0.15f, count - 0.85f)
        val clampedFootSlot = footSlot.coerceIn(-0.15f, count - 0.85f)
        val headX = sideMargin + slotWidth * (clampedHeadSlot + 0.5f)
        val footX = sideMargin + slotWidth * (clampedFootSlot + 0.5f)

        // Fluid velocity & head-foot shear drive organic squash-and-stretch.
        val speedFactor = (abs(headVelSlot) * 0.22f).coerceIn(0f, 0.34f)
        val shearFactor = (abs(headSlot - footSlot) * 0.45f).coerceIn(0f, 0.24f)
        val clampedScroll = scrollPositionFloat.coerceIn(0f, (count - 1).toFloat())
        val frac = clampedScroll - floor(clampedScroll)
        val moveWave = sin(frac * PI).toFloat().coerceIn(0f, 1f)
        val stretch = (max(speedFactor + shearFactor * 0.6f, moveWave * 0.24f)).coerceIn(0f, 0.40f)

        val bottomY = height.toFloat()
        val baseRadius = 27.5f.dp
        val miniBaseRadius = 17.5f.dp
        val extraLift = (bottomDistancePx * 0.28f).coerceIn(0f, 28f.dp)

        // Flow-back collapse: as appear -> 0, droplets sink smoothly into the screen bottom.
        val riseEase = appear.coerceIn(0f, 1.06f)
        val unselectedY = height - navBarBottomInsetPx - 27f.dp - extraLift * 0.45f +
            (1f - alpha) * 18f.dp
        val targetDropY = (unselectedY - 8.5f.dp - extraLift * 0.55f)
            .coerceAtMost(height - baseRadius - 12f.dp)
        // Slight vertical dip while traveling fast between slots, then proud pop on arrival.
        val travelDip = moveWave * 2.5f.dp
        val dropY = bottomY + ((targetDropY + travelDip) - bottomY) * riseEase

        val rx = baseRadius * (1f + stretch) * (0.68f + 0.32f * riseEase)
        val ry = baseRadius * (1f - stretch * 0.36f) * (0.68f + 0.32f * riseEase)
        val smoothK = (19f.dp + 7f.dp * (moveWave + shearFactor).coerceAtMost(1f)) *
            alpha.coerceAtLeast(0.25f)
        val miniSmoothK = (15f.dp + 5f.dp * moveWave) * alpha.coerceAtLeast(0.25f)

        // Prepare up to 4 independent mini-droplets for swallow & spit metaball blending.
        val miniX = FloatArray(4) { -2000f }
        val miniY = FloatArray(4) { -2000f }
        val miniR = FloatArray(4) { 0f }

        val iconCentersX = FloatArray(count)
        val iconCentersY = FloatArray(count)
        val iconFocuses = FloatArray(count)

        for (index in 0 until count) {
            val slotX = sideMargin + slotWidth * (index + 0.5f)
            // Focus tracks the physical head position so icons react directly to the liquid wave.
            val dist = abs(clampedHeadSlot - index)
            val focus = (1f - dist).coerceIn(0f, 1f)
            val smoothFocus = focus * focus * (3f - 2f * focus)

            val iconY = unselectedY + (dropY - unselectedY) * smoothFocus
            iconCentersX[index] = slotX
            iconCentersY[index] = iconY
            iconFocuses[index] = smoothFocus

            if (index < 4) {
                // As the main droplet approaches & swallows this slot, the mini-droplet is pulled
                // slightly toward the main droplet and shrinks seamlessly inside it; when it leaves,
                // it re-emerges cleanly as a crisp independent mini-droplet!
                val pullWeight = smoothFocus * 0.45f
                val beadX = slotX + (headX - slotX) * pullWeight
                val beadY = iconY
                val swallowFactor = (1f - smoothFocus * 0.62f).coerceAtLeast(0.25f)
                miniX[index] = beadX
                miniY[index] = beadY
                miniR[index] = miniBaseRadius * swallowFactor * (0.55f + 0.45f * alpha)
            }
        }

        val padTop = 36f.dp
        val rectLeft = 0f
        val rectTop = (min(dropY - ry, unselectedY - miniBaseRadius) - padTop).coerceAtLeast(0f)
        val rectRight = width.toFloat()
        val rectBottom = bottomY

        val params = LiquidShaderParams(
            cx1 = headX,
            cy1 = dropY,
            rx1 = rx,
            ry1 = ry,
            cx2 = -1000f,
            cy2 = -1000f,
            r2 = 0f,
            smoothK = smoothK,
            bottomMode = 1f,
            footX = footX,
            bottomY = bottomY,
            miniSmoothK = miniSmoothK,
            mini0X = miniX[0], mini0Y = miniY[0], mini0R = miniR[0],
            mini1X = miniX[1], mini1Y = miniY[1], mini1R = miniR[1],
            mini2X = miniX[2], mini2Y = miniY[2], mini2R = miniR[2],
            mini3X = miniX[3], mini3Y = miniY[3], mini3R = miniR[3],
            alpha = alpha,
        )
        drawLiquidSurface(canvas, rectLeft, rectTop, rectRight, rectBottom, params)

        // Draw all navigation icons independently inside their respective droplets.
        for (index in 0 until count) {
            val focus = iconFocuses[index]
            val iconScale = (0.76f + 0.30f * focus) * (0.78f + 0.22f * alpha)
            val iconAlpha = (0.78f + 0.22f * focus) * alpha
            val tintColor = ColorUtils.blendARGB(unselectedIconTintColor, iconTintColor, focus)
            drawDropletIcon(
                canvas = canvas,
                pageIndex = index,
                cx = iconCentersX[index],
                cy = iconCentersY[index],
                scale = iconScale,
                alpha = iconAlpha,
                tintColor = tintColor,
            )
        }
    }

    private data class LiquidShaderParams(
        val cx1: Float,
        val cy1: Float,
        val rx1: Float,
        val ry1: Float,
        val cx2: Float,
        val cy2: Float,
        val r2: Float,
        val smoothK: Float,
        val bottomMode: Float,
        val footX: Float,
        val bottomY: Float,
        val miniSmoothK: Float,
        val mini0X: Float = -2000f,
        val mini0Y: Float = -2000f,
        val mini0R: Float = 0f,
        val mini1X: Float = -2000f,
        val mini1Y: Float = -2000f,
        val mini1R: Float = 0f,
        val mini2X: Float = -2000f,
        val mini2Y: Float = -2000f,
        val mini2R: Float = 0f,
        val mini3X: Float = -2000f,
        val mini3Y: Float = -2000f,
        val mini3R: Float = 0f,
        val alpha: Float,
    )

    private fun drawLiquidSurface(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        params: LiquidShaderParams,
    ) {
        val l = floor(left).toInt().coerceIn(0, width)
        val t = floor(top).toInt().coerceIn(0, height)
        val r = ceil(right).toInt().coerceIn(l, width)
        val b = ceil(bottom).toInt().coerceIn(t, height)
        val rectW = r - l
        val rectH = b - t
        if (rectW <= 0 || rectH <= 0) return

        val source = backdropSourceView?.takeIf {
            it.isAttachedToWindow && it.width > 0 && it.height > 0 && !it.containsDescendant(this)
        }

        if (canvas.isHardwareAccelerated && source != null) {
            if (drawWithRealRefraction(canvas, source, l, t, r, b, params)) {
                return
            }
        }

        // Fallback path when hardware acceleration or backdrop source is unavailable.
        applyShaderUniforms(fallbackShader, params, offsetX = 0f, offsetY = 0f, rectW = 0f, rectH = 0f)
        canvas.drawRect(left, top, right, bottom, fallbackPaint)
    }

    private fun drawWithRealRefraction(
        canvas: Canvas,
        source: View,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        params: LiquidShaderParams,
    ): Boolean {
        val rectW = right - left
        val rectH = bottom - top
        if (rectW <= 0 || rectH <= 0) return false

        isRecordingBackdrop = true
        return try {
            getLocationInWindow(ownerLocation)
            backdropRenderNode.setPosition(left, top, right, bottom)
            val rc = backdropRenderNode.beginRecording(rectW, rectH)
            try {
                // 1. Draw page-level background source if present (for gradient/wallpaper themes).
                val pageBgSource = rootView.findViewById<View>(R.id.ng_liquid_glass_backdrop_source)
                    ?.takeIf { it !== source && it.isAttachedToWindow && !it.containsDescendant(this) }
                if (pageBgSource != null) {
                    pageBgSource.getLocationInWindow(sourceLocation)
                    rc.save()
                    rc.translate(
                        (sourceLocation[0] - ownerLocation[0] - left).toFloat(),
                        (sourceLocation[1] - ownerLocation[1] - top).toFloat(),
                    )
                    pageBgSource.draw(rc)
                    rc.restore()
                } else {
                    rootView.background?.let { bg ->
                        rc.save()
                        rc.translate(-left.toFloat(), -top.toFloat())
                        bg.draw(rc)
                        rc.restore()
                    }
                }

                // 2. Draw live ViewPager content behind the droplets.
                source.getLocationInWindow(sourceLocation)
                rc.save()
                rc.translate(
                    (sourceLocation[0] - ownerLocation[0] - left).toFloat(),
                    (sourceLocation[1] - ownerLocation[1] - top).toFloat(),
                )
                source.draw(rc)
                rc.restore()
            } finally {
                backdropRenderNode.endRecording()
            }

            applyShaderUniforms(
                shader = refractionShader,
                params = params,
                offsetX = left.toFloat(),
                offsetY = top.toFloat(),
                rectW = rectW.toFloat(),
                rectH = rectH.toFloat(),
            )

            val blurPx = (4.5f * resources.displayMetrics.density).coerceAtLeast(1f)
            val blurEffect = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
            val liquidEffect = RenderEffect.createRuntimeShaderEffect(refractionShader, "uBackdrop")
            backdropRenderNode.setRenderEffect(
                RenderEffect.createChainEffect(liquidEffect, blurEffect)
            )
            canvas.drawRenderNode(backdropRenderNode)
            true
        } catch (_: Throwable) {
            false
        } finally {
            isRecordingBackdrop = false
        }
    }

    private fun applyShaderUniforms(
        shader: RuntimeShader,
        params: LiquidShaderParams,
        offsetX: Float,
        offsetY: Float,
        rectW: Float,
        rectH: Float,
    ) {
        shader.setFloatUniform("uCenter1", params.cx1 - offsetX, params.cy1 - offsetY)
        shader.setFloatUniform("uRadii1", max(params.rx1, 1f), max(params.ry1, 1f))
        shader.setFloatUniform("uCenter2", params.cx2 - offsetX, params.cy2 - offsetY)
        shader.setFloatUniform("uRadius2", max(params.r2, 0f))
        shader.setFloatUniform("uSmoothK", max(params.smoothK, 0.001f))
        shader.setFloatUniform("uBottomMode", params.bottomMode)
        shader.setFloatUniform("uFootX", params.footX - offsetX)
        shader.setFloatUniform("uBottomY", params.bottomY - offsetY)
        shader.setFloatUniform("uMiniSmoothK", max(params.miniSmoothK, 0.001f))
        shader.setFloatUniform("uMini0", params.mini0X - offsetX, params.mini0Y - offsetY, params.mini0R)
        shader.setFloatUniform("uMini1", params.mini1X - offsetX, params.mini1Y - offsetY, params.mini1R)
        shader.setFloatUniform("uMini2", params.mini2X - offsetX, params.mini2Y - offsetY, params.mini2R)
        shader.setFloatUniform("uMini3", params.mini3X - offsetX, params.mini3Y - offsetY, params.mini3R)
        shader.setFloatUniform("uDensity", resources.displayMetrics.density)
        shader.setFloatUniform("uAlpha", params.alpha.coerceIn(0f, 1f))
        if (rectW > 0f && rectH > 0f) {
            shader.setFloatUniform("uResolution", rectW, rectH)
        }
        shader.setFloatUniform(
            "uBaseColor",
            Color.red(glassSurfaceColor) / 255f,
            Color.green(glassSurfaceColor) / 255f,
            Color.blue(glassSurfaceColor) / 255f,
            surfaceAlpha.coerceIn(0.15f, 1f),
        )
        shader.setFloatUniform(
            "uAccentColor",
            Color.red(accentColor) / 255f,
            Color.green(accentColor) / 255f,
            Color.blue(accentColor) / 255f,
            1f,
        )
        shader.setFloatUniform("uIsDark", if (isDarkTheme) 1f else 0f)
    }

    private fun drawDropletIcon(
        canvas: Canvas,
        pageIndex: Int,
        cx: Float,
        cy: Float,
        scale: Float,
        alpha: Float,
        @ColorInt tintColor: Int,
    ) {
        val item = items.getOrNull(pageIndex) ?: return
        val drawable = item.iconDrawable ?: return
        val clampedAlpha = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
        if (clampedAlpha <= 2) return

        val baseSizePx = item.iconSizeDp.coerceIn(20, 36).toFloat().dp
        val halfSize = (baseSizePx * scale * 0.5f).roundToInt().coerceAtLeast(1)

        if (item.tintIcon) {
            DrawableCompat.setTint(drawable, tintColor)
        } else {
            DrawableCompat.setTintList(drawable, null)
        }
        drawable.alpha = clampedAlpha
        drawable.setBounds(
            (cx - halfSize).roundToInt(),
            (cy - halfSize).roundToInt(),
            (cx + halfSize).roundToInt(),
            (cy + halfSize).roundToInt(),
        )
        drawable.draw(canvas)
    }

    private fun View.containsDescendant(target: View): Boolean {
        var current: ViewParent? = target.parent
        while (current is View) {
            if (current === this) return true
            current = current.parent
        }
        return false
    }

    private val Float.dp: Float
        get() = this * resources.displayMetrics.density

    companion object {
        private const val SHARED_SDF_AGSL = """
            uniform float2 uCenter1;
            uniform float2 uRadii1;
            uniform float2 uCenter2;
            uniform float uRadius2;
            uniform float uSmoothK;
            uniform float uBottomMode;
            uniform float uFootX;
            uniform float uBottomY;
            uniform float uMiniSmoothK;
            uniform float3 uMini0;
            uniform float3 uMini1;
            uniform float3 uMini2;
            uniform float3 uMini3;
            uniform float uDensity;
            uniform float uAlpha;
            uniform float4 uBaseColor;
            uniform float4 uAccentColor;
            uniform float uIsDark;

            float sdEllipse(float2 p, float2 c, float2 r) {
                float2 safeR = max(r, float2(1.0));
                float2 q = (p - c) / safeR;
                float lenQ = length(q);
                if (lenQ < 0.0001) {
                    return -min(safeR.x, safeR.y);
                }
                float2 grad = q / safeR;
                return (lenQ - 1.0) * lenQ / max(length(grad), 0.0001);
            }

            float sdCapsuleSegment(float2 p, float2 a, float2 b, float r) {
                float2 pa = p - a;
                float2 ba = b - a;
                float denom = max(dot(ba, ba), 0.0001);
                float h = clamp(dot(pa, ba) / denom, 0.0, 1.0);
                return length(pa - ba * h) - r;
            }

            float sdHorizontalCapsule(float2 p, float2 c, float halfW, float r) {
                float2 d = p - c;
                d.x -= clamp(d.x, -halfW, halfW);
                return length(d) - r;
            }

            float smin(float a, float b, float k) {
                float h = clamp(0.5 + 0.5 * (b - a) / max(k, 0.001), 0.0, 1.0);
                return mix(b, a, h) - k * h * (1.0 - h);
            }

            float mapSdf(float2 p) {
                float d = sdEllipse(p, uCenter1, uRadii1);
                if (uRadius2 > 0.5) {
                    float d2 = length(p - uCenter2) - uRadius2;
                    d = smin(d, d2, uSmoothK);
                }
                if (uBottomMode > 0.5) {
                    // Organic slanted liquid neck from head (uCenter1) to trailing foot (uFootX, uBottomY).
                    float waistR = max(uRadii1.x * 0.42, 5.0 * uDensity);
                    float2 neckBottom = float2(uFootX, uBottomY + 10.0 * uDensity);
                    float dNeck = sdCapsuleSegment(p, uCenter1, neckBottom, waistR);

                    // Wide flared meniscus foot seamlessly rising out of the screen bottom edge.
                    float footR = 20.0 * uDensity;
                    float footHalfW = max(uRadii1.x * 1.18, 24.0 * uDensity);
                    float2 footCenter = float2(uFootX, uBottomY + footR * 0.80);
                    float dFoot = sdHorizontalCapsule(p, footCenter, footHalfW, footR);

                    float dMerged = smin(d, dNeck, uSmoothK * 0.90);
                    d = smin(dMerged, dFoot, uSmoothK * 1.35);

                    // Swallow & spit independent mini-droplets for all navigation icons.
                    if (uMini0.z > 0.5) {
                        d = smin(d, length(p - uMini0.xy) - uMini0.z, uMiniSmoothK);
                    }
                    if (uMini1.z > 0.5) {
                        d = smin(d, length(p - uMini1.xy) - uMini1.z, uMiniSmoothK);
                    }
                    if (uMini2.z > 0.5) {
                        d = smin(d, length(p - uMini2.xy) - uMini2.z, uMiniSmoothK);
                    }
                    if (uMini3.z > 0.5) {
                        d = smin(d, length(p - uMini3.xy) - uMini3.z, uMiniSmoothK);
                    }
                }
                return d;
            }
        """

        private const val LIQUID_DROPLET_REFRACTION_AGSL = """
            uniform shader uBackdrop;
            uniform float2 uResolution;
        """ + SHARED_SDF_AGSL + """
            half4 main(float2 fragCoord) {
                float d = mapSdf(fragCoord);

                float shadowDist = max(d, 0.0);
                float shadowStrength = mix(0.20, 0.36, uIsDark);
                float shadowAlpha = exp(-shadowDist * 0.095) * shadowStrength * smoothstep(26.0, 0.0, shadowDist);

                float inside = 1.0 - smoothstep(-1.1, 1.1, d);
                if (inside <= 0.001 && shadowAlpha <= 0.002) {
                    return half4(0.0);
                }

                float eps = 1.5;
                float2 grad = float2(
                    mapSdf(fragCoord + float2(eps, 0.0)) - mapSdf(fragCoord - float2(eps, 0.0)),
                    mapSdf(fragCoord + float2(0.0, eps)) - mapSdf(fragCoord - float2(0.0, eps))
                );
                float2 normal = normalize(grad + float2(0.0001));

                float depth = clamp(-d / (26.0 * uDensity), 0.0, 1.0);
                float rim = pow(1.0 - depth, 2.3);
                float outerBevel = smoothstep(-5.0, -0.5, d) * inside;

                // Real optical lens refraction + subtle chromatic dispersion along the curved meniscus.
                float refractStrength = 13.5 * uDensity * (0.28 + 0.72 * rim);
                float2 refractShift = -normal * refractStrength;
                float2 maxCoord = max(uResolution - float2(1.0), float2(1.0));
                float2 uvR = clamp(fragCoord + refractShift * 1.16, float2(0.0), maxCoord);
                float2 uvG = clamp(fragCoord + refractShift, float2(0.0), maxCoord);
                float2 uvB = clamp(fragCoord + refractShift * 0.84, float2(0.0), maxCoord);

                float3 refractedRgb = float3(
                    uBackdrop.eval(uvR).r,
                    uBackdrop.eval(uvG).g,
                    uBackdrop.eval(uvB).b
                );

                // Blend real refracted backdrop with translucent liquid glass tint (respects transparency slider).
                float tintMix = clamp(0.18 + 0.44 * uBaseColor.a + 0.14 * rim, 0.16, 0.78);
                float3 bodyRgb = mix(refractedRgb, uBaseColor.rgb, tintMix);

                // Curved wet specular glint + primary accent caustic glow.
                float topSpec = pow(max(dot(normal, normalize(float2(-0.32, -0.95))), 0.0), 3.0);
                float bottomCaustic = pow(max(dot(normal, float2(0.0, 1.0)), 0.0), 2.2);

                bodyRgb = mix(bodyRgb, uAccentColor.rgb, (0.09 + 0.18 * bottomCaustic) * rim);
                float highlightBoost = mix(0.68, 0.44, uIsDark);
                bodyRgb += float3(1.0) * (topSpec * rim * highlightBoost + outerBevel * mix(0.42, 0.26, uIsDark));

                float3 shadowRgb = float3(0.0);
                float outAlpha = clamp((inside + (1.0 - inside) * shadowAlpha) * uAlpha, 0.0, 1.0);
                float3 outRgb = mix(shadowRgb, clamp(bodyRgb, 0.0, 1.0), inside);
                return half4(outRgb * outAlpha, outAlpha);
            }
        """

        private const val LIQUID_DROPLET_FALLBACK_AGSL = SHARED_SDF_AGSL + """
            half4 main(float2 fragCoord) {
                float d = mapSdf(fragCoord);

                float shadowDist = max(d, 0.0);
                float shadowStrength = mix(0.20, 0.36, uIsDark);
                float shadowAlpha = exp(-shadowDist * 0.095) * shadowStrength * smoothstep(26.0, 0.0, shadowDist);

                float inside = 1.0 - smoothstep(-1.1, 1.1, d);
                if (inside <= 0.001 && shadowAlpha <= 0.002) {
                    return half4(0.0);
                }

                float eps = 1.5;
                float2 grad = float2(
                    mapSdf(fragCoord + float2(eps, 0.0)) - mapSdf(fragCoord - float2(eps, 0.0)),
                    mapSdf(fragCoord + float2(0.0, eps)) - mapSdf(fragCoord - float2(0.0, eps))
                );
                float2 normal = normalize(grad + float2(0.0001));

                float depth = clamp(-d / (26.0 * uDensity), 0.0, 1.0);
                float rim = pow(1.0 - depth, 2.5);
                float outerBevel = smoothstep(-5.5, -0.5, d) * inside;

                float topSpec = pow(max(dot(normal, normalize(float2(-0.32, -0.95))), 0.0), 3.2);
                float bottomCaustic = pow(max(dot(normal, float2(0.0, 1.0)), 0.0), 2.2);

                float3 bodyRgb = uBaseColor.rgb;
                bodyRgb = mix(bodyRgb, uAccentColor.rgb, (0.08 + 0.16 * bottomCaustic) * rim);
                float highlightBoost = mix(0.58, 0.36, uIsDark);
                bodyRgb += float3(1.0) * (topSpec * rim * highlightBoost + outerBevel * mix(0.32, 0.20, uIsDark));

                float baseBodyAlpha = clamp(0.60 + 0.30 * uBaseColor.a, 0.45, 0.94);
                float bodyAlpha = clamp(baseBodyAlpha * (0.76 + 0.24 * rim) + outerBevel * 0.14, 0.0, 0.96);

                float3 shadowRgb = float3(0.0);
                float outAlpha = clamp((inside * bodyAlpha + (1.0 - inside) * shadowAlpha) * uAlpha, 0.0, 1.0);
                float3 outRgb = mix(shadowRgb, clamp(bodyRgb, 0.0, 1.0), inside);
                return half4(outRgb * outAlpha, outAlpha);
            }
        """
    }
}
