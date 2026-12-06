package io.legado.app.ui.book.read.aloud

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import io.legado.app.R
import io.legado.app.constant.Status
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.NgThemeRuntimeAssets
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ReadFloatingAppearanceConfig
import io.legado.app.lib.theme.accentColor
import io.legado.app.model.AudioPlay
import io.legado.app.model.BookCover
import io.legado.app.model.ReadAloud
import io.legado.app.model.ReadBook
import io.legado.app.service.AudioPlayService
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.book.audio.AudioPlayActivity
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.read.ReadDrawerStyle
import io.legado.app.ui.main.MainActivity
import io.legado.app.utils.dpToPx
import io.legado.app.utils.startActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.WeakHashMap
import kotlin.math.abs

object ReadAloudMiniPlayer {

    private data class DockState(
        var onLeft: Boolean = true,
        var expandedX: Float? = null,
        var y: Float? = null,
        var collapsed: Boolean = false,
        var compact: Boolean = false,
    )

    private const val TAG_ID = R.id.read_aloud_mini_player
    private const val ROTATION_DURATION = 16000L
    private const val PREPARATION_VISUAL_DELAY = 120L
    private const val PREPARATION_REVEAL_DELAY = 500L
    private const val PREPARATION_ANIMATION_DURATION = 280L
    private const val COVER_REVEAL_DURATION = 200L
    private const val DOCK_ANIMATION_DURATION = 720L
    private const val EXPAND_ANIMATION_DURATION = 220L
    private const val COMPACT_ANIMATION_DURATION = 240L
    private const val AUTO_COMPACT_INITIAL_DELAY = 1800L
    private const val AUTO_COMPACT_INTERACTION_DELAY = 3500L
    private const val DOCK_TRIGGER_DISTANCE_DP = 12
    private const val EXPANDED_EDGE_INSET_DP = 20
    private const val DOCK_OVERSHOOT_DP = 4
    private const val CAPSULE_EXPANDED_PADDING_START_DP = 5
    private const val CAPSULE_EXPANDED_PADDING_VERTICAL_DP = 5
    private const val CAPSULE_EXPANDED_PADDING_END_DP = 9
    private const val CAPSULE_COMPACT_PADDING_DP = 4
    private const val EDGE_TOUCH_WIDTH_DP = 40
    private const val EDGE_HANDLE_HEIGHT_DP = 52
    private const val EDGE_BUTTON_WIDTH_DP = 20
    private const val EDGE_BUTTON_HEIGHT_DP = 44
    private const val EDGE_BUTTON_HIDDEN_DP = 8
    private const val EDGE_HANDLE_TAG = "read_aloud_mini_edge_handle"
    private const val EDGE_BUTTON_TAG = "read_aloud_mini_edge_button"
    private const val CONTROLS_CONTAINER_TAG = "read_aloud_mini_controls"
    private val coverAnimators = WeakHashMap<ImageView, ObjectAnimator>()
    private val coverRevealAnimators = WeakHashMap<ImageView, ValueAnimator>()
    private val preparationAnimators = WeakHashMap<View, ValueAnimator>()
    private val preparationVisualRunnables = WeakHashMap<View, Runnable>()
    private val preparationVisualStates = WeakHashMap<View, Boolean>()
    private val preparationRevealRunnables = WeakHashMap<View, Runnable>()
    private val preparationStates = WeakHashMap<View, Boolean>()
    private val launchPendingStates = WeakHashMap<View, Boolean>()
    private val coverLoadKeys = WeakHashMap<ImageView, String>()
    private val preloadedCoverKeys = WeakHashMap<Activity, String>()
    private val collapsedStates = WeakHashMap<View, Boolean>()
    private val compactStates = WeakHashMap<View, Boolean>()
    private val compactAnimators = WeakHashMap<View, ValueAnimator>()
    private val autoCompactRunnables = WeakHashMap<View, Runnable>()
    private val preparationInterpolator = PathInterpolator(0.4f, 0f, 0.2f, 1f)
    private val coverRevealInterpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
    private val edgeSnapInterpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
    private val dockInterpolator = PathInterpolator(0.4f, 0f, 0.2f, 1f)
    private val readerDockState = DockState()
    private val globalDockState = DockState()
    private var readerStartPending = false
    private var preferredMainPlayback: ListeningPlayback? = null
    private val mainPlaybackChanges = MutableStateFlow(0L)
    internal val mainPlaybackUpdates = mainPlaybackChanges.asStateFlow()

    fun attach(activity: Activity) {
        if (!shouldShowOn(activity)) {
            detach(activity)
            return
        }
        val view = getOrCreateView(activity) ?: return
        refresh(activity)
        restorePosition(activity, view)
        view.bringToFront()
        syncEdgeHandle(activity, view)
    }

    fun showStarting(activity: Activity) {
        if (!shouldShowOn(activity)) return
        val view = getOrCreateView(activity) ?: return
        val state = dockState(activity)
        cancelAutoCompact(view)
        compactAnimators.remove(view)?.cancel()
        state.collapsed = false
        state.compact = false
        if (activity is ReadBookActivity) {
            readerStartPending = true
        }
        collapsedStates[view] = false
        updateCollapsedContent(view, collapsed = false)
        applyCompactImmediate(view, compact = false)
        launchPendingStates[view] = true
        view.isVisible = true
        render(
            activity = activity,
            view = view,
            playback = ListeningPlayback.READ_ALOUD,
            preparing = true,
            immediatePreparation = true,
        )
        restorePosition(activity, view)
        view.bringToFront()
        syncEdgeHandle(activity, view)
    }

    fun preloadCover(activity: Activity) {
        val book = ReadBook.book ?: return
        val path = book.getDisplayCover()
        if (path.isNullOrEmpty()) return
        val sourceOrigin = ReadBook.bookSource?.bookSourceUrl
        val loadKey = coverLoadKey(book.bookUrl, path, sourceOrigin)
        if (preloadedCoverKeys[activity] == loadKey) return
        preloadedCoverKeys[activity] = loadKey
        BookCover.load(
            context = activity,
            path = path,
            sourceOrigin = sourceOrigin
        ).preload(42.dpToPx(), 42.dpToPx())
    }

    private fun getOrCreateView(activity: Activity): View? {
        val content = activity.findViewById<FrameLayout>(android.R.id.content) ?: return null
        val view = content.findViewById<View>(TAG_ID) ?: createView(activity).also {
            content.addView(it)
        }
        if (supportsEdgeDock(activity)) {
            ensureEdgeHandle(activity, content, view)
        }
        return view
    }

    fun refresh(activity: Activity) {
        // Keep home content informed even when the floating capsule is hidden or absent.
        if (activity is MainActivity) mainPlaybackChanges.value += 1
        val content = activity.findViewById<FrameLayout>(android.R.id.content) ?: return
        val view = content.findViewById<View>(TAG_ID) ?: return
        val launchPending = launchPendingStates[view] == true
        val playback = activePlayback(activity)
        if (BaseReadAloudService.isRun) {
            launchPendingStates.remove(view)
        }
        view.isVisible = (playback != null || launchPending) && shouldShowOn(activity)
        syncEdgeHandle(activity, view)
        val cover = view.findViewById<ImageView>(R.id.iv_read_aloud_mini_cover)
        val play = view.findViewById<ImageButton>(R.id.btn_read_aloud_mini_play)
        val status = view.findViewById<TextView>(R.id.tv_read_aloud_mini_status)
        if (!view.isVisible) {
            cancelAutoCompact(view)
            compactAnimators.remove(view)?.cancel()
            if (playback == null) {
                readerStartPending = false
                readerDockState.compact = false
                globalDockState.compact = false
            }
            resetPreparationState(view, status)
            stopCoverRotation(cover)
            (play.drawable as? Animatable)?.stop()
            play.isEnabled = true
            return
        }
        val waitingForFirstPlayback = activity is ReadBookActivity &&
                readerStartPending &&
                !BaseReadAloudService.isActualPlaybackConfirmed()
        if (activity is ReadBookActivity && BaseReadAloudService.isActualPlaybackConfirmed()) {
            readerStartPending = false
        }
        val renderedPlayback = playback ?: ListeningPlayback.READ_ALOUD
        val preparing = renderedPlayback == ListeningPlayback.READ_ALOUD &&
            (launchPending || BaseReadAloudService.isPreparing() || waitingForFirstPlayback)
        if (preparing && compactStates[view] == true && collapsedStates[view] != true) {
            expandFromCompact(activity, view, scheduleAutoCompact = false)
        }
        render(activity, view, renderedPlayback, preparing = preparing)
        if (preparing) {
            cancelAutoCompact(view)
        } else {
            scheduleAutoCompactIfNeeded(activity, view, AUTO_COMPACT_INITIAL_DELAY)
        }
    }

    private fun render(
        activity: Activity,
        view: View,
        playback: ListeningPlayback,
        preparing: Boolean,
        immediatePreparation: Boolean = false
    ) {
        val cover = view.findViewById<ImageView>(R.id.iv_read_aloud_mini_cover)
        val play = view.findViewById<ImageButton>(R.id.btn_read_aloud_mini_play)
        val status = view.findViewById<TextView>(R.id.tv_read_aloud_mini_status)
        updateCover(activity, cover, playback)
        updatePreparationState(view, status, preparing)
        updatePreparationVisualState(
            view,
            cover,
            play,
            playback,
            preparing,
            immediatePreparation
        )
    }

    private fun shouldShowOn(activity: Activity): Boolean {
        return ListeningCapsulePolicy.shouldAttach(
            host = capsuleHost(activity),
            showOnMain = AppConfig.showListeningCapsuleOnMain,
            suppressOnMain = false,
            showGlobalCapsule = AppConfig.showGlobalListeningCapsule,
            readAloudRunning = BaseReadAloudService.isRun,
            audioRunning = AudioPlayService.isRun,
        )
    }

    internal fun refreshMainVisibility(activity: MainActivity) {
        val content = activity.findViewById<FrameLayout>(android.R.id.content) ?: return
        if (shouldShowOn(activity) && content.findViewById<View>(TAG_ID) == null) {
            attach(activity)
        } else {
            refresh(activity)
        }
    }

    internal fun currentMainPlayback(): ListeningPlayback? = resolvePlayback(ListeningCapsuleHost.MAIN)

    internal fun openMainPlayer(activity: MainActivity) = openActivePlayer(activity)

    internal fun toggleMainPlayback(activity: MainActivity) = toggleActivePlayback(activity)

    fun onReadAloudStateChanged(activity: Activity, state: Int) {
        when {
            state == Status.STOP -> updatePreferredMainPlayback(
                ListeningPlayback.READ_ALOUD,
                active = false,
            )
            state == Status.PLAY || !AudioPlayService.isRun -> updatePreferredMainPlayback(
                ListeningPlayback.READ_ALOUD,
                active = true,
            )
        }
        val content = activity.findViewById<FrameLayout>(android.R.id.content)
        if (shouldShowOn(activity) && content?.findViewById<View>(TAG_ID) == null) {
            attach(activity)
        } else {
            refresh(activity)
        }
    }

    fun onAudioStateChanged(activity: Activity, state: Int) {
        updatePreferredMainPlayback(
            ListeningPlayback.AUDIO,
            active = AudioPlayService.isRun || state != Status.STOP,
        )
        val content = activity.findViewById<FrameLayout>(android.R.id.content)
        if (shouldShowOn(activity) && content?.findViewById<View>(TAG_ID) == null) {
            attach(activity)
        } else {
            refresh(activity)
        }
    }

    private fun updatePreferredMainPlayback(
        playback: ListeningPlayback,
        active: Boolean,
    ) {
        if (active) {
            preferredMainPlayback = playback
        } else if (preferredMainPlayback == playback) {
            preferredMainPlayback = null
        }
    }

    private fun capsuleHost(activity: Activity): ListeningCapsuleHost {
        return when (activity) {
            is AudioPlayActivity -> ListeningCapsuleHost.AUDIO_PLAYER
            is ReadAloudPlayerActivity -> ListeningCapsuleHost.READ_ALOUD_PLAYER
            is ReadBookActivity -> ListeningCapsuleHost.READER
            is MainActivity -> ListeningCapsuleHost.MAIN
            else -> ListeningCapsuleHost.OTHER
        }
    }

    private fun activePlayback(activity: Activity): ListeningPlayback? {
        return resolvePlayback(capsuleHost(activity))
    }

    private fun resolvePlayback(host: ListeningCapsuleHost): ListeningPlayback? {
        return ListeningCapsulePolicy.resolvePlayback(
            host = host,
            readAloudRunning = BaseReadAloudService.isRun,
            readAloudPlaying = BaseReadAloudService.isPlay(),
            audioRunning = AudioPlayService.isRun,
            audioPlaying = AudioPlay.status == Status.PLAY,
            preferred = preferredMainPlayback,
            showOnMain = AppConfig.showListeningCapsuleOnMain,
            suppressOnMain = false,
            showGlobalCapsule = AppConfig.showGlobalListeningCapsule,
        )
    }

    private fun dockState(activity: Activity): DockState {
        return when (activity) {
            is ReadBookActivity -> readerDockState
            else -> globalDockState
        }
    }

    private fun supportsEdgeDock(@Suppress("UNUSED_PARAMETER") activity: Activity): Boolean = true

    fun detach(activity: Activity) {
        val content = activity.findViewById<FrameLayout>(android.R.id.content) ?: return
        content.findViewById<View>(TAG_ID)?.let {
            cancelPreparationVisualDelay(it)
            cancelPreparationReveal(it)
            preparationAnimators.remove(it)?.cancel()
            preparationVisualStates.remove(it)
            preparationStates.remove(it)
            launchPendingStates.remove(it)
            cancelAutoCompact(it)
            compactAnimators.remove(it)?.cancel()
            compactStates.remove(it)
            it.findViewById<ImageView>(R.id.iv_read_aloud_mini_cover)?.let { cover ->
                coverLoadKeys.remove(cover)
                coverRevealAnimators.remove(cover)?.cancel()
                stopCoverRotation(cover)
            }
            content.removeView(it)
            collapsedStates.remove(it)
        }
        content.findViewWithTag<View>(EDGE_HANDLE_TAG)?.let(content::removeView)
    }

    fun refreshAppearance(activity: Activity) {
        val capsule = activity.findViewById<FrameLayout>(android.R.id.content)
            ?.findViewById<LinearLayout>(TAG_ID)
            ?: return
        val contentColor = miniPlayerContentColor(activity)
        capsule.background = if (activity is ReadBookActivity) {
            readerCapsuleBackground(activity)
        } else {
            capsuleBackground(activity.accentColor)
        }
        capsule.findViewById<ImageButton>(R.id.btn_read_aloud_mini_play)?.run {
            background = if (activity is ReadBookActivity) {
                readerPlayButtonBackground(activity)
            } else {
                playButtonBackground(activity.accentColor)
            }
            setColorFilter(contentColor)
        }
        capsule.findViewById<TextView>(R.id.tv_read_aloud_mini_status)?.setTextColor(
            ColorUtils.setAlphaComponent(contentColor, (255 * 0.92f).toInt())
        )
        capsule.findViewById<ImageButton>(R.id.btn_read_aloud_mini_close)
            ?.setColorFilter(contentColor)
        if (supportsEdgeDock(activity)) {
            syncEdgeHandle(activity, capsule)
        }
    }

    private fun createView(activity: Activity): View {
        val contentColor = miniPlayerContentColor(activity)
        val capsule = LinearLayout(activity).apply {
            id = TAG_ID
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = if (activity is ReadBookActivity) {
                readerCapsuleBackground(activity)
            } else {
                capsuleBackground(activity.accentColor)
            }
            elevation = 2.dpToPx().toFloat()
            setPadding(
                CAPSULE_EXPANDED_PADDING_START_DP.dpToPx(),
                CAPSULE_EXPANDED_PADDING_VERTICAL_DP.dpToPx(),
                CAPSULE_EXPANDED_PADDING_END_DP.dpToPx(),
                CAPSULE_EXPANDED_PADDING_VERTICAL_DP.dpToPx(),
            )
            isClickable = true
            isFocusable = true
        }
        installDragTouch(activity, capsule, capsule) {
            if (compactStates[capsule] == true) {
                expandFromCompact(activity, capsule)
            } else {
                openActivePlayer(activity)
            }
        }
        val cover = ImageView(activity).apply {
            id = R.id.iv_read_aloud_mini_cover
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = circleBackground(
                Color.TRANSPARENT,
                Color.WHITE
            )
            setPadding(1.dpToPx(), 1.dpToPx(), 1.dpToPx(), 1.dpToPx())
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
        }
        installDragTouch(activity, capsule, cover) {
            if (compactStates[capsule] == true) {
                expandFromCompact(activity, capsule)
            } else {
                openActivePlayer(activity)
            }
        }
        capsule.addView(cover, LinearLayout.LayoutParams(42.dpToPx(), 42.dpToPx()))
        val controls = LinearLayout(activity).apply {
            tag = CONTROLS_CONTAINER_TAG
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = true
        }
        val play = ImageButton(activity).apply {
            id = R.id.btn_read_aloud_mini_play
            background = if (activity is ReadBookActivity) {
                readerPlayButtonBackground(activity)
            } else {
                playButtonBackground(activity.accentColor)
            }
            setColorFilter(contentColor)
            setPadding(11.dpToPx(), 11.dpToPx(), 11.dpToPx(), 11.dpToPx())
        }
        installDragTouch(activity, capsule, play) {
            toggleActivePlayback(activity)
            scheduleAutoCompactIfNeeded(activity, capsule, AUTO_COMPACT_INTERACTION_DELAY, restart = true)
        }
        controls.addView(
            play,
            LinearLayout.LayoutParams(42.dpToPx(), 42.dpToPx()).apply {
                marginStart = 7.dpToPx()
            }
        )
        val status = TextView(activity).apply {
            NgThemeRuntimeAssets.applyAppTypeface(activity, this)
            id = R.id.tv_read_aloud_mini_status
            alpha = 0f
            gravity = Gravity.CENTER_VERTICAL
            includeFontPadding = false
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(ColorUtils.setAlphaComponent(contentColor, (255 * 0.92f).toInt()))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(9.dpToPx(), 0, 1.dpToPx(), 0)
            visibility = View.GONE
        }
        controls.addView(
            status,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        val close = ImageButton(activity).apply {
            id = R.id.btn_read_aloud_mini_close
            setImageResource(R.drawable.ic_read_aloud_mini_close)
            setBackgroundColor(Color.TRANSPARENT)
            setColorFilter(contentColor)
            scaleType = ImageView.ScaleType.CENTER
            setPadding(0, 0, 0, 0)
        }
        installDragTouch(activity, capsule, close) {
            stopActivePlayback(activity)
        }
        controls.addView(
            close,
            LinearLayout.LayoutParams(30.dpToPx(), 30.dpToPx()).apply {
                marginStart = 8.dpToPx()
            }
        )
        capsule.addView(
            controls,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        )
        capsule.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.START or Gravity.BOTTOM
        ).apply {
            marginStart = 24.dpToPx()
            bottomMargin = 108.dpToPx()
        }
        if (supportsEdgeDock(activity)) {
            capsule.addOnLayoutChangeListener { view, left, _, right, _, oldLeft, _, oldRight, _ ->
                if (collapsedStates[view] == true &&
                    right - left != oldRight - oldLeft
                ) {
                    val parentView = view.parent as? View ?: return@addOnLayoutChangeListener
                    val state = dockState(activity)
                    view.x = collapsedX(view, parentView, state.onLeft)
                    syncEdgeHandle(activity, view)
                }
            }
        }
        return capsule
    }

    private fun openActivePlayer(activity: Activity) {
        when (activePlayback(activity)) {
            ListeningPlayback.READ_ALOUD -> ReadAloudLauncher.openPlayer(activity)
            ListeningPlayback.AUDIO -> activity.startActivity<AudioPlayActivity> {
                putExtra("bookUrl", AudioPlay.book?.bookUrl)
                putExtra("inBookshelf", AudioPlay.inBookshelf)
            }
            null -> Unit
        }
    }

    private fun toggleActivePlayback(activity: Activity) {
        when (activePlayback(activity)) {
            ListeningPlayback.READ_ALOUD -> {
                if (BaseReadAloudService.isPlay()) {
                    ReadAloud.pause(activity)
                } else {
                    ReadAloud.resume(activity)
                }
            }
            ListeningPlayback.AUDIO -> {
                if (AudioPlay.status == Status.PLAY) {
                    AudioPlay.pause(activity)
                } else {
                    AudioPlay.resume(activity)
                }
            }
            null -> Unit
        }
    }

    private fun stopActivePlayback(activity: Activity) {
        when (activePlayback(activity)) {
            ListeningPlayback.READ_ALOUD -> ReadAloud.stop(activity)
            ListeningPlayback.AUDIO -> AudioPlay.stop()
            null -> Unit
        }
    }

    private fun updateCover(
        activity: Activity,
        cover: ImageView,
        playback: ListeningPlayback,
    ) {
        val book = when (playback) {
            ListeningPlayback.READ_ALOUD -> ReadBook.book
            ListeningPlayback.AUDIO -> AudioPlay.book
        }
        val sourceOrigin = when (playback) {
            ListeningPlayback.READ_ALOUD -> ReadBook.bookSource?.bookSourceUrl
            ListeningPlayback.AUDIO -> AudioPlay.bookSource?.bookSourceUrl
        }
        val path = book?.getDisplayCover()
        val loadKey = coverLoadKey(book?.bookUrl, path, sourceOrigin)
        if (coverLoadKeys[cover] == loadKey) return
        coverLoadKeys[cover] = loadKey
        coverRevealAnimators.remove(cover)?.cancel()
        cover.animate().cancel()
        cover.imageAlpha = 0
        cover.scaleX = 0.96f
        cover.scaleY = 0.96f
        val defaultCover = BookCover.getDefaultDrawable(seed = book?.bookUrl ?: path)
        BookCover.load(
            context = activity,
            path = path,
            sourceOrigin = sourceOrigin
        ).placeholder(defaultCover)
            .error(defaultCover)
            .addListener(object : RequestListener<Drawable> {
                override fun onLoadFailed(
                    e: GlideException?,
                    model: Any?,
                    target: Target<Drawable?>,
                    isFirstResource: Boolean
                ): Boolean {
                    cover.post {
                        if (coverLoadKeys[cover] == loadKey) {
                            coverRevealAnimators.remove(cover)?.cancel()
                            cover.imageAlpha = 255
                            cover.scaleX = 1f
                            cover.scaleY = 1f
                        }
                    }
                    return false
                }

                override fun onResourceReady(
                    resource: Drawable,
                    model: Any,
                    target: Target<Drawable?>?,
                    dataSource: DataSource,
                    isFirstResource: Boolean
                ): Boolean {
                    cover.post {
                        if (coverLoadKeys[cover] == loadKey) {
                            revealCover(cover, animate = dataSource != DataSource.MEMORY_CACHE)
                        }
                    }
                    return false
                }
            })
            .into(cover)
    }

    private fun revealCover(cover: ImageView, animate: Boolean) {
        coverRevealAnimators.remove(cover)?.cancel()
        if (!animate) {
            cover.imageAlpha = 255
            cover.scaleX = 1f
            cover.scaleY = 1f
            return
        }
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = COVER_REVEAL_DURATION
            interpolator = coverRevealInterpolator
            addUpdateListener { animator ->
                val fraction = animator.animatedValue as Float
                cover.imageAlpha = (255 * fraction).toInt()
                val scale = 0.96f + 0.04f * fraction
                cover.scaleX = scale
                cover.scaleY = scale
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    cover.imageAlpha = 255
                    cover.scaleX = 1f
                    cover.scaleY = 1f
                    coverRevealAnimators.remove(cover)
                }
            })
            coverRevealAnimators[cover] = this
            start()
        }
    }

    private fun coverLoadKey(bookUrl: String?, path: String?, sourceOrigin: String?): String {
        return "${bookUrl.orEmpty()}\n${path.orEmpty()}\n${sourceOrigin.orEmpty()}"
    }

    private fun installDragTouch(
        activity: Activity,
        capsule: View,
        touchView: View,
        clickAction: () -> Unit
    ) {
        val touchSlop = ViewConfiguration.get(activity).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0f
        var startY = 0f
        var dragging = false
        touchView.setOnTouchListener { _, event ->
            val parentView = capsule.parent as? View ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    capsule.animate().cancel()
                    cancelAutoCompact(capsule)
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = capsule.x
                    startY = capsule.y
                    dragging = false
                    parentView.parent?.requestDisallowInterceptTouchEvent(true)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragging && abs(dx) + abs(dy) > touchSlop) {
                        dragging = true
                    }
                    if (dragging) {
                        val margin = 8.dpToPx().toFloat()
                        val maxX = (parentView.width - capsule.width - margin).coerceAtLeast(margin)
                        val maxY = (parentView.height - capsule.height - margin).coerceAtLeast(margin)
                        capsule.x = (startX + dx).coerceIn(margin, maxX)
                        capsule.y = (startY + dy).coerceIn(margin, maxY)
                    }
                    true
                }

                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    parentView.parent?.requestDisallowInterceptTouchEvent(false)
                    if (dragging) {
                        finishDockDrag(activity, capsule, parentView, dockState(activity))
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                        clickAction()
                    }
                    dragging = false
                    true
                }

                else -> false
            }
        }
    }

    private fun restorePosition(activity: Activity, view: View) {
        val state = dockState(activity)
        val shouldBeCompact = state.compact && !state.collapsed
        applyCompactImmediate(view, compact = shouldBeCompact)
        view.doOnLayout {
            val parentView = view.parent as? View ?: return@doOnLayout
            val (measuredW, measuredH) = measureCapsuleSize(view)
            val capsuleWidth = if (measuredW > 0) measuredW else view.width
            val capsuleHeight = if (measuredH > 0) measuredH else view.height
            val margin = 8.dpToPx().toFloat()
            val maxX = (parentView.width - capsuleWidth - margin).coerceAtLeast(margin)
            val maxY = (parentView.height - capsuleHeight - margin).coerceAtLeast(margin)
            view.animate().cancel()
            val defaultY = bottomDockY(capsuleHeight, view, parentView)
            view.y = state.y?.coerceIn(margin, maxY) ?: defaultY
            collapsedStates[view] = state.collapsed
            updateCollapsedContent(view, state.collapsed)
            view.x = if (state.collapsed) {
                collapsedX(capsuleWidth, parentView, state.onLeft)
            } else {
                state.expandedX?.coerceIn(margin, maxX)
                    ?: run {
                        val inset = EXPANDED_EDGE_INSET_DP.dpToPx().toFloat()
                        if (state.onLeft) inset else {
                            (parentView.width - capsuleWidth - inset).coerceAtLeast(margin)
                        }
                    }
            }
            syncEdgeHandle(activity, view)
        }
    }

    private fun finishDockDrag(
        activity: Activity,
        capsule: View,
        parentView: View,
        state: DockState,
    ) {
        val triggerDistance = DOCK_TRIGGER_DISTANCE_DP.dpToPx().toFloat()
        val rightDistance = parentView.width - capsule.x - capsule.width
        state.y = capsule.y
        when {
            capsule.x <= triggerDistance -> {
                state.onLeft = true
                collapseDockedCapsule(activity, capsule, parentView, state)
            }

            rightDistance <= triggerDistance -> {
                state.onLeft = false
                collapseDockedCapsule(activity, capsule, parentView, state)
            }

            else -> {
                state.onLeft = (capsule.x + capsule.width / 2f) < parentView.width / 2f
                state.expandedX = capsule.x
                state.collapsed = false
                collapsedStates[capsule] = false
                updateCollapsedContent(capsule, collapsed = false)
                syncEdgeHandle(activity, capsule)
                if (!state.compact) {
                    scheduleAutoCompactIfNeeded(
                        activity,
                        capsule,
                        AUTO_COMPACT_INTERACTION_DELAY,
                        restart = true,
                    )
                }
            }
        }
    }

    private fun scheduleAutoCompactIfNeeded(
        activity: Activity,
        capsule: View,
        delayMs: Long,
        restart: Boolean = false,
    ) {
        val state = dockState(activity)
        if (state.collapsed ||
            collapsedStates[capsule] == true ||
            state.compact ||
            compactStates[capsule] == true ||
            isPreparingCapsule(activity, capsule)
        ) {
            return
        }
        if (restart) {
            cancelAutoCompact(capsule)
        } else if (autoCompactRunnables[capsule] != null) {
            return
        }
        val runnable = Runnable {
            autoCompactRunnables.remove(capsule)
            if (!capsule.isVisible ||
                collapsedStates[capsule] == true ||
                state.collapsed ||
                state.compact ||
                isPreparingCapsule(activity, capsule)
            ) {
                return@Runnable
            }
            animateCompactState(activity, capsule, compact = true)
        }
        autoCompactRunnables[capsule] = runnable
        capsule.postDelayed(runnable, delayMs)
    }

    private fun isPreparingCapsule(activity: Activity, capsule: View): Boolean {
        val waitingForFirstPlayback = activity is ReadBookActivity &&
                readerStartPending &&
                !BaseReadAloudService.isActualPlaybackConfirmed()
        return launchPendingStates[capsule] == true ||
                preparationStates[capsule] == true ||
                (activePlayback(activity) == ListeningPlayback.READ_ALOUD &&
                        (BaseReadAloudService.isPreparing() || waitingForFirstPlayback))
    }

    private fun cancelAutoCompact(capsule: View) {
        autoCompactRunnables.remove(capsule)?.let(capsule::removeCallbacks)
    }

    private fun expandFromCompact(
        activity: Activity,
        capsule: View,
        scheduleAutoCompact: Boolean = true,
    ) {
        cancelAutoCompact(capsule)
        animateCompactState(activity, capsule, compact = false)
        if (scheduleAutoCompact) {
            scheduleAutoCompactIfNeeded(
                activity,
                capsule,
                AUTO_COMPACT_INTERACTION_DELAY,
                restart = true,
            )
        }
    }

    private fun applyCompactImmediate(capsule: View, compact: Boolean) {
        compactAnimators.remove(capsule)?.cancel()
        compactStates[capsule] = compact
        val controls = capsule.findViewWithTag<View>(CONTROLS_CONTAINER_TAG)
        if (compact) {
            val pad = CAPSULE_COMPACT_PADDING_DP.dpToPx()
            capsule.setPadding(pad, pad, pad, pad)
            controls?.apply {
                visibility = View.GONE
                alpha = 0f
                layoutParams = layoutParams.apply { width = 0 }
            }
        } else {
            capsule.setPadding(
                CAPSULE_EXPANDED_PADDING_START_DP.dpToPx(),
                CAPSULE_EXPANDED_PADDING_VERTICAL_DP.dpToPx(),
                CAPSULE_EXPANDED_PADDING_END_DP.dpToPx(),
                CAPSULE_EXPANDED_PADDING_VERTICAL_DP.dpToPx(),
            )
            controls?.apply {
                visibility = View.VISIBLE
                alpha = 1f
                layoutParams = layoutParams.apply {
                    width = LinearLayout.LayoutParams.WRAP_CONTENT
                }
            }
        }
    }

    private fun animateCompactState(
        activity: Activity,
        capsule: View,
        compact: Boolean,
    ) {
        val state = dockState(activity)
        val controls = capsule.findViewWithTag<View>(CONTROLS_CONTAINER_TAG)
        if (controls == null) {
            state.compact = compact
            compactStates[capsule] = compact
            return
        }
        if (compactStates[capsule] == compact && compactAnimators[capsule] == null) {
            state.compact = compact
            return
        }
        compactAnimators.remove(capsule)?.cancel()
        state.compact = compact
        compactStates[capsule] = compact

        val parentView = capsule.parent as? View
        val margin = 8.dpToPx().toFloat()
        val prevVisibility = controls.visibility
        val prevWidthParam = controls.layoutParams.width
        controls.visibility = View.VISIBLE
        controls.layoutParams = controls.layoutParams.apply {
            width = LinearLayout.LayoutParams.WRAP_CONTENT
        }
        controls.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val expandedControlsWidth = controls.measuredWidth.coerceAtLeast(1)
        controls.visibility = prevVisibility
        controls.layoutParams = controls.layoutParams.apply { width = prevWidthParam }

        val startFraction = if (compact) 1f else 0f
        val endFraction = if (compact) 0f else 1f
        val compactPad = CAPSULE_COMPACT_PADDING_DP.dpToPx().toFloat()
        val expandedPadStart = CAPSULE_EXPANDED_PADDING_START_DP.dpToPx().toFloat()
        val expandedPadVert = CAPSULE_EXPANDED_PADDING_VERTICAL_DP.dpToPx().toFloat()
        val expandedPadEnd = CAPSULE_EXPANDED_PADDING_END_DP.dpToPx().toFloat()
        val coverWidth = 42.dpToPx()
        val compactCapsuleWidth = coverWidth + (compactPad * 2f).toInt()
        val expandedCapsuleWidth =
            coverWidth + expandedControlsWidth + (expandedPadStart + expandedPadEnd).toInt()

        val startX = capsule.x
        val anchorRight = if (parentView != null && parentView.width > 0) {
            (startX + capsule.width / 2f) >= parentView.width / 2f
        } else {
            !state.onLeft
        }
        val targetX = if (parentView != null && parentView.width > 0) {
            val targetWidth = if (compact) compactCapsuleWidth else expandedCapsuleWidth
            val maxX = (parentView.width - targetWidth - margin).coerceAtLeast(margin)
            val rawX = if (anchorRight) {
                startX + (capsule.width - targetWidth)
            } else {
                startX
            }
            rawX.coerceIn(margin, maxX)
        } else {
            startX
        }

        controls.visibility = View.VISIBLE
        ValueAnimator.ofFloat(startFraction, endFraction).apply {
            duration = COMPACT_ANIMATION_DURATION
            interpolator = if (compact) dockInterpolator else edgeSnapInterpolator
            addUpdateListener { animator ->
                val f = animator.animatedValue as Float
                val progress = if (compact) 1f - f else f
                controls.layoutParams = controls.layoutParams.apply {
                    width = (expandedControlsWidth * f).toInt()
                }
                controls.alpha = f
                capsule.setPadding(
                    (compactPad + (expandedPadStart - compactPad) * f).toInt(),
                    (compactPad + (expandedPadVert - compactPad) * f).toInt(),
                    (compactPad + (expandedPadEnd - compactPad) * f).toInt(),
                    (compactPad + (expandedPadVert - compactPad) * f).toInt(),
                )
                capsule.x = startX + (targetX - startX) * progress
                capsule.requestLayout()
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false

                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    compactAnimators.remove(capsule)
                    if (cancelled) return
                    applyCompactImmediate(capsule, compact)
                    capsule.x = targetX
                    state.expandedX = targetX
                    if (parentView != null && parentView.width > 0) {
                        val finalWidth = if (compact) compactCapsuleWidth else expandedCapsuleWidth
                        state.onLeft = (targetX + finalWidth / 2f) < parentView.width / 2f
                    }
                }
            })
            compactAnimators[capsule] = this
            start()
        }
    }

    private fun measureCapsuleSize(capsule: View): Pair<Int, Int> {
        capsule.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        return capsule.measuredWidth to capsule.measuredHeight
    }

    private fun bottomDockY(capsuleHeight: Int, capsule: View, parentView: View): Float {
        val margin = 8.dpToPx().toFloat()
        val maxY = (parentView.height - capsuleHeight - margin).coerceAtLeast(margin)
        val bottomMargin = (capsule.layoutParams as? FrameLayout.LayoutParams)
            ?.bottomMargin
            ?: 0
        return (parentView.height - capsuleHeight - bottomMargin)
            .toFloat()
            .coerceIn(margin, maxY)
    }

    private fun collapseDockedCapsule(
        activity: Activity,
        capsule: View,
        parentView: View,
        state: DockState,
        duration: Long = DOCK_ANIMATION_DURATION,
    ) {
        if (capsule.parent !== parentView || !capsule.isVisible) return
        cancelAutoCompact(capsule)
        compactAnimators.remove(capsule)?.cancel()
        state.collapsed = true
        state.expandedX = null
        collapsedStates[capsule] = false
        updateCollapsedContent(capsule, collapsed = false)
        syncEdgeHandle(activity, capsule)
        capsule.animate().cancel()
        capsule.animate()
            .x(collapsedX(capsule, parentView, state.onLeft))
            .setDuration(duration)
            .setInterpolator(dockInterpolator)
            .withEndAction {
                if (capsule.parent !== parentView || !capsule.isVisible) return@withEndAction
                collapsedStates[capsule] = true
                updateCollapsedContent(capsule, collapsed = true)
                syncEdgeHandle(activity, capsule)
            }
            .start()
    }

    private fun expandDockedCapsule(
        activity: Activity,
        capsule: View,
        parentView: View,
        state: DockState,
    ) {
        if (collapsedStates[capsule] != true) return
        cancelAutoCompact(capsule)
        state.collapsed = false
        state.compact = false
        collapsedStates[capsule] = false
        updateCollapsedContent(capsule, collapsed = false)
        applyCompactImmediate(capsule, compact = false)
        syncEdgeHandle(activity, capsule)
        val (expandedWidth, _) = measureCapsuleSize(capsule)
        val effectiveWidth = if (expandedWidth > 0) expandedWidth else capsule.width
        capsule.x = collapsedX(effectiveWidth, parentView, state.onLeft)
        val inset = EXPANDED_EDGE_INSET_DP.dpToPx().toFloat()
        val maxX = (parentView.width - effectiveWidth - inset).coerceAtLeast(inset)
        val targetX = if (state.onLeft) inset else maxX
        state.expandedX = targetX
        capsule.bringToFront()
        capsule.animate().cancel()
        capsule.animate()
            .x(targetX)
            .setDuration(EXPAND_ANIMATION_DURATION)
            .setInterpolator(edgeSnapInterpolator)
            .withEndAction {
                if (capsule.parent !== parentView || !capsule.isVisible) return@withEndAction
                scheduleAutoCompactIfNeeded(
                    activity,
                    capsule,
                    AUTO_COMPACT_INTERACTION_DELAY,
                    restart = true,
                )
            }
            .start()
    }

    private fun collapsedX(capsule: View, parentView: View, onLeft: Boolean): Float {
        return collapsedX(capsule.width, parentView, onLeft)
    }

    private fun collapsedX(capsuleWidth: Int, parentView: View, onLeft: Boolean): Float {
        val overshoot = DOCK_OVERSHOOT_DP.dpToPx().toFloat()
        return if (onLeft) {
            -capsuleWidth.toFloat() - overshoot
        } else {
            parentView.width.toFloat() + overshoot
        }
    }

    private fun updateCollapsedContent(capsule: View, collapsed: Boolean) {
        val cover = capsule.findViewById<ImageView>(R.id.iv_read_aloud_mini_cover)
        val close = capsule.findViewById<ImageButton>(R.id.btn_read_aloud_mini_close)
        cover.alpha = 1f
        close.alpha = 1f
        capsule.importantForAccessibility = if (collapsed) {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }
    }

    private fun ensureEdgeHandle(
        activity: Activity,
        content: FrameLayout,
        capsule: View
    ): View {
        content.findViewWithTag<View>(EDGE_HANDLE_TAG)?.let { return it }
        return FrameLayout(activity).apply {
            tag = EDGE_HANDLE_TAG
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            contentDescription = activity.getString(R.string.read_aloud)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            layoutParams = FrameLayout.LayoutParams(
                EDGE_TOUCH_WIDTH_DP.dpToPx(),
                EDGE_HANDLE_HEIGHT_DP.dpToPx(),
                Gravity.START or Gravity.TOP
            )
            addView(
                ImageView(activity).apply {
                    tag = EDGE_BUTTON_TAG
                    scaleType = ImageView.ScaleType.CENTER_INSIDE
                },
                FrameLayout.LayoutParams(
                    EDGE_BUTTON_WIDTH_DP.dpToPx(),
                    EDGE_BUTTON_HEIGHT_DP.dpToPx(),
                    Gravity.START or Gravity.CENTER_VERTICAL
                )
            )
        }.also { handle ->
            content.addView(handle)
            handle.setOnClickListener {
                val parentView = capsule.parent as? View ?: return@setOnClickListener
                expandDockedCapsule(activity, capsule, parentView, dockState(activity))
            }
        }
    }

    private fun syncEdgeHandle(activity: Activity, capsule: View) {
        val state = dockState(activity)
        val content = activity.findViewById<FrameLayout>(android.R.id.content) ?: return
        val handle = ensureEdgeHandle(activity, content, capsule)
        handle.contentDescription = activity.getString(
            if (activePlayback(activity) == ListeningPlayback.AUDIO) {
                R.string.audio
            } else {
                R.string.read_aloud
            }
        )
        val shouldShow = capsule.isVisible && collapsedStates[capsule] == true
        handle.isVisible = shouldShow
        if (shouldShow) {
            positionEdgeHandle(handle, capsule, content, state.onLeft)
            handle.bringToFront()
        }
    }

    private fun positionEdgeHandle(
        handle: View,
        capsule: View,
        parentView: View,
        onLeft: Boolean
    ) {
        val touchWidth = EDGE_TOUCH_WIDTH_DP.dpToPx()
        val handleHeight = EDGE_HANDLE_HEIGHT_DP.dpToPx()
        val params = handle.layoutParams as FrameLayout.LayoutParams
        if (params.width != touchWidth || params.height != handleHeight) {
            params.width = touchWidth
            params.height = handleHeight
            handle.layoutParams = params
        }
        handle.x = if (onLeft) {
            0f
        } else {
            (parentView.width - touchWidth).coerceAtLeast(0).toFloat()
        }
        handle.y = capsule.y + (capsule.height - handleHeight) / 2f
        val button = handle.findViewWithTag<ImageView>(EDGE_BUTTON_TAG) ?: return
        val buttonParams = button.layoutParams as FrameLayout.LayoutParams
        buttonParams.gravity = if (onLeft) {
            Gravity.START or Gravity.CENTER_VERTICAL
        } else {
            Gravity.END or Gravity.CENTER_VERTICAL
        }
        button.layoutParams = buttonParams
        button.translationX = if (onLeft) {
            -EDGE_BUTTON_HIDDEN_DP.dpToPx().toFloat()
        } else {
            EDGE_BUTTON_HIDDEN_DP.dpToPx().toFloat()
        }
        val iconInset = EDGE_BUTTON_HIDDEN_DP.dpToPx()
        button.setPadding(
            if (onLeft) iconInset else 0,
            0,
            if (onLeft) 0 else iconInset,
            0
        )
        button.setImageResource(
            if (onLeft) R.drawable.ic_chevron_right_20
            else R.drawable.ic_chevron_left_20
        )
        val activity = handle.context as? Activity ?: return
        button.setColorFilter(miniPlayerContentColor(activity))
        button.background = edgeHandleBackground(activity, onLeft)
    }

    private fun updatePreparationVisualState(
        capsule: View,
        cover: ImageView,
        play: ImageButton,
        playback: ListeningPlayback,
        preparing: Boolean,
        immediate: Boolean
    ) {
        if (!preparing) {
            cancelPreparationVisualDelay(capsule)
            preparationVisualStates[capsule] = false
            upCoverRotation(cover, playback, preparing = false)
            updatePlayButton(play, playback, preparing = false)
            return
        }
        if (immediate || preparationVisualStates[capsule] == true) {
            cancelPreparationVisualDelay(capsule)
            preparationVisualStates[capsule] = true
            upCoverRotation(cover, playback, preparing = true)
            updatePlayButton(play, playback, preparing = true)
            return
        }
        if (preparationVisualRunnables[capsule] != null) return
        val runnable = Runnable {
            preparationVisualRunnables.remove(capsule)
            val stillPreparing = launchPendingStates[capsule] == true ||
                    BaseReadAloudService.isPreparing()
            if (capsule.isVisible && stillPreparing) {
                preparationVisualStates[capsule] = true
                upCoverRotation(cover, playback, preparing = true)
                updatePlayButton(play, playback, preparing = true)
            }
        }
        preparationVisualRunnables[capsule] = runnable
        capsule.postDelayed(runnable, PREPARATION_VISUAL_DELAY)
    }

    private fun cancelPreparationVisualDelay(capsule: View) {
        preparationVisualRunnables.remove(capsule)?.let(capsule::removeCallbacks)
    }

    private fun updatePreparationState(
        capsule: View,
        status: TextView,
        preparing: Boolean
    ) {
        val label = preparationLabel()
        val previous = preparationStates[capsule]
        val labelChanged = preparing && status.text.toString() != label
        if (preparing) {
            status.text = label
        }
        if (previous == preparing) {
            if (preparing && status.visibility == View.VISIBLE && labelChanged) {
                animatePreparationStatus(capsule, status, expanded = true)
            }
            return
        }
        preparationStates[capsule] = preparing
        if (preparing) {
            schedulePreparationReveal(capsule, status)
        } else {
            cancelPreparationReveal(capsule)
            animatePreparationStatus(capsule, status, expanded = false)
        }
    }

    private fun schedulePreparationReveal(capsule: View, status: TextView) {
        cancelPreparationReveal(capsule)
        val runnable = Runnable {
            preparationRevealRunnables.remove(capsule)
            val stillPreparing = launchPendingStates[capsule] == true ||
                    BaseReadAloudService.isPreparing()
            if (preparationStates[capsule] == true && stillPreparing) {
                animatePreparationStatus(capsule, status, expanded = true)
            }
        }
        preparationRevealRunnables[capsule] = runnable
        capsule.postDelayed(runnable, PREPARATION_REVEAL_DELAY)
    }

    private fun cancelPreparationReveal(capsule: View) {
        preparationRevealRunnables.remove(capsule)?.let(capsule::removeCallbacks)
    }

    private fun animatePreparationStatus(
        capsule: View,
        status: TextView,
        expanded: Boolean
    ) {
        preparationAnimators.remove(capsule)?.cancel()
        if (expanded) {
            status.visibility = View.VISIBLE
        }
        val startWidth = status.layoutParams.width.coerceAtLeast(0)
        val targetWidth = if (expanded) measurePreparationStatusWidth(status) else 0
        val startAlpha = status.alpha
        val targetAlpha = if (expanded) 1f else 0f
        if (startWidth == targetWidth && startAlpha == targetAlpha) {
            if (!expanded) status.visibility = View.GONE
            return
        }
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = PREPARATION_ANIMATION_DURATION
            interpolator = preparationInterpolator
            addUpdateListener { animator ->
                val fraction = animator.animatedValue as Float
                status.layoutParams = status.layoutParams.apply {
                    width = (startWidth + (targetWidth - startWidth) * fraction).toInt()
                }
                status.alpha = startAlpha + (targetAlpha - startAlpha) * fraction
                capsule.requestLayout()
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false

                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled) return
                    status.layoutParams = status.layoutParams.apply { width = targetWidth }
                    status.alpha = targetAlpha
                    if (!expanded) status.visibility = View.GONE
                    preparationAnimators.remove(capsule)
                }
            })
            preparationAnimators[capsule] = this
            start()
        }
    }

    private fun measurePreparationStatusWidth(status: TextView): Int {
        status.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        return status.measuredWidth.coerceAtMost(108.dpToPx())
    }

    private fun resetPreparationState(capsule: View, status: TextView) {
        cancelPreparationVisualDelay(capsule)
        cancelPreparationReveal(capsule)
        preparationAnimators.remove(capsule)?.cancel()
        preparationVisualStates.remove(capsule)
        preparationStates.remove(capsule)
        status.layoutParams = status.layoutParams.apply { width = 0 }
        status.alpha = 0f
        status.visibility = View.GONE
    }

    private fun preparationLabel(): String = when (BaseReadAloudService.preparationStage) {
        BaseReadAloudService.PREPARATION_STORYBOARD -> "生成分镜中…"
        BaseReadAloudService.PREPARATION_CASTING -> "分配发音人中…"
        BaseReadAloudService.PREPARATION_AUDIO -> "准备朗读中…"
        else -> "准备朗读中…"
    }

    private fun updatePlayButton(
        play: ImageButton,
        playback: ListeningPlayback,
        preparing: Boolean,
    ) {
        if (preparing) {
            if (play.isEnabled || play.drawable !is Animatable) {
                (play.drawable as? Animatable)?.stop()
                play.setImageResource(R.drawable.avd_read_aloud_loading_bars)
                (play.drawable as? Animatable)?.start()
            }
            play.isEnabled = false
            play.contentDescription = BaseReadAloudService.preparationMessage()
                .ifEmpty { "正在准备朗读…" }
            return
        }
        (play.drawable as? Animatable)?.stop()
        play.isEnabled = true
        val playing = when (playback) {
            ListeningPlayback.READ_ALOUD -> BaseReadAloudService.isPlay()
            ListeningPlayback.AUDIO -> AudioPlay.status == Status.PLAY
        }
        play.setImageResource(if (playing) R.drawable.ic_pause_24dp else R.drawable.ic_play_24dp)
        play.contentDescription = when (playback) {
            ListeningPlayback.READ_ALOUD -> if (playing) "暂停朗读" else "继续朗读"
            ListeningPlayback.AUDIO -> play.context.getString(
                if (playing) R.string.pause else R.string.resume
            )
        }
    }

    private fun upCoverRotation(
        cover: ImageView,
        playback: ListeningPlayback,
        preparing: Boolean,
    ) {
        val animator = coverAnimators.getOrPut(cover) {
            ObjectAnimator.ofFloat(cover, View.ROTATION, 0f, 360f).apply {
                duration = ROTATION_DURATION
                interpolator = LinearInterpolator()
                repeatCount = ObjectAnimator.INFINITE
            }
        }
        val playing = when (playback) {
            ListeningPlayback.READ_ALOUD -> BaseReadAloudService.isPlay()
            ListeningPlayback.AUDIO -> AudioPlay.status == Status.PLAY
        }
        if (playing && !preparing) {
            if (!animator.isStarted) {
                animator.start()
            } else if (animator.isPaused) {
                animator.resume()
            }
        } else if (animator.isStarted && !animator.isPaused) {
            animator.pause()
        }
    }

    private fun stopCoverRotation(cover: ImageView) {
        coverAnimators.remove(cover)?.cancel()
        cover.rotation = 0f
    }

    private fun capsuleBackground(accent: Int): Drawable {
        val halo = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 28.dpToPx().toFloat()
            setColor(
                ColorUtils.setAlphaComponent(
                    ColorUtils.blendARGB(accent, Color.WHITE, 0.34f),
                    (255 * 0.14f).toInt()
                )
            )
        }
        val fill = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                ColorUtils.setAlphaComponent(
                    ColorUtils.blendARGB(accent, Color.WHITE, 0.30f),
                    (255 * 0.38f).toInt()
                ),
                ColorUtils.setAlphaComponent(accent, (255 * 0.34f).toInt()),
                ColorUtils.setAlphaComponent(
                    ColorUtils.blendARGB(accent, Color.BLACK, 0.04f),
                    (255 * 0.36f).toInt()
                )
            )
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 28.dpToPx().toFloat()
        }
        val topGlow = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                ColorUtils.setAlphaComponent(Color.WHITE, (255 * 0.08f).toInt()),
                Color.TRANSPARENT
            )
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 28.dpToPx().toFloat()
        }
        val lowerShade = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                Color.TRANSPARENT,
                ColorUtils.setAlphaComponent(Color.BLACK, (255 * 0.03f).toInt())
            )
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 28.dpToPx().toFloat()
        }
        return LayerDrawable(arrayOf(halo, fill, topGlow, lowerShade)).apply {
            setLayerInset(1, 1.dpToPx(), 1.dpToPx(), 1.dpToPx(), 1.dpToPx())
            setLayerInset(2, 8.dpToPx(), 3.dpToPx(), 8.dpToPx(), 40.dpToPx())
            setLayerInset(3, 3.dpToPx(), 28.dpToPx(), 3.dpToPx(), 3.dpToPx())
        }
    }

    private fun readerCapsuleBackground(activity: Activity): Drawable {
        val accent = readerMiniPlayerThemeSnapshot(activity).colors.primary
        val alphaScale = readerMiniPlayerAlphaScale()
        fun alpha(base: Float): Int {
            return (255 * base * alphaScale)
                .toInt()
                .coerceIn(0, 255)
        }
        val halo = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 28.dpToPx().toFloat()
            setColor(
                ColorUtils.setAlphaComponent(
                    accent,
                    alpha(0.14f)
                )
            )
        }
        val fill = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                ColorUtils.setAlphaComponent(
                    accent,
                    alpha(0.38f)
                ),
                ColorUtils.setAlphaComponent(accent, alpha(0.34f)),
                ColorUtils.setAlphaComponent(
                    ColorUtils.blendARGB(accent, Color.BLACK, 0.04f),
                    alpha(0.36f)
                )
            )
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 28.dpToPx().toFloat()
        }
        val topGlow = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                ColorUtils.setAlphaComponent(Color.WHITE, alpha(0.08f)),
                Color.TRANSPARENT
            )
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 28.dpToPx().toFloat()
        }
        val lowerShade = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                Color.TRANSPARENT,
                ColorUtils.setAlphaComponent(Color.BLACK, alpha(0.03f))
            )
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 28.dpToPx().toFloat()
        }
        return LayerDrawable(arrayOf(halo, fill, topGlow, lowerShade)).apply {
            setLayerInset(1, 1.dpToPx(), 1.dpToPx(), 1.dpToPx(), 1.dpToPx())
            setLayerInset(2, 8.dpToPx(), 3.dpToPx(), 8.dpToPx(), 40.dpToPx())
            setLayerInset(3, 3.dpToPx(), 28.dpToPx(), 3.dpToPx(), 3.dpToPx())
        }
    }

    private fun edgeHandleBackground(activity: Activity, onLeft: Boolean): Drawable {
        val isReader = activity is ReadBookActivity
        val accent = if (isReader) {
            readerMiniPlayerThemeSnapshot(activity).colors.primary
        } else {
            activity.accentColor
        }
        val alphaScale = if (isReader) readerMiniPlayerAlphaScale() else 1f
        fun alpha(base: Float): Int = (255 * base * alphaScale)
            .toInt()
            .coerceIn(0, 255)
        val topColor = if (isReader) {
            accent
        } else {
            ColorUtils.blendARGB(accent, Color.WHITE, 0.30f)
        }
        val radius = 22.dpToPx().toFloat()
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                ColorUtils.setAlphaComponent(topColor, alpha(0.46f)),
                ColorUtils.setAlphaComponent(accent, alpha(0.38f)),
                ColorUtils.setAlphaComponent(
                    ColorUtils.blendARGB(accent, Color.BLACK, 0.04f),
                    alpha(0.40f)
                )
            )
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = if (onLeft) {
                floatArrayOf(0f, 0f, radius, radius, radius, radius, 0f, 0f)
            } else {
                floatArrayOf(radius, radius, 0f, 0f, 0f, 0f, radius, radius)
            }
            setStroke(
                1.dpToPx(),
                ColorUtils.setAlphaComponent(Color.WHITE, alpha(0.34f))
            )
        }
    }

    private fun circleBackground(fill: Int, stroke: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fill)
            setStroke(1.dpToPx(), ColorUtils.setAlphaComponent(stroke, (255 * 0.20f).toInt()))
        }
    }

    private fun playButtonBackground(accent: Int): Drawable {
        val softHalo = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ColorUtils.setAlphaComponent(Color.WHITE, (255 * 0.08f).toInt()))
        }
        val glass = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                ColorUtils.setAlphaComponent(Color.WHITE, (255 * 0.12f).toInt()),
                ColorUtils.setAlphaComponent(
                    ColorUtils.blendARGB(accent, Color.WHITE, 0.20f),
                    (255 * 0.10f).toInt()
                )
            )
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(
                2.dpToPx(),
                ColorUtils.setAlphaComponent(Color.WHITE, (255 * 0.58f).toInt())
            )
        }
        return LayerDrawable(arrayOf(softHalo, glass)).apply {
            setLayerInset(1, 3.dpToPx(), 3.dpToPx(), 3.dpToPx(), 3.dpToPx())
        }
    }

    private fun readerPlayButtonBackground(activity: Activity): Drawable {
        val accent = readerMiniPlayerThemeSnapshot(activity).colors.primary
        val alphaScale = readerMiniPlayerAlphaScale()
        fun alpha(base: Float): Int = (255 * base * alphaScale)
            .toInt()
            .coerceIn(0, 255)
        val softHalo = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ColorUtils.setAlphaComponent(Color.WHITE, alpha(0.08f)))
        }
        val glass = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                ColorUtils.setAlphaComponent(Color.WHITE, alpha(0.12f)),
                ColorUtils.setAlphaComponent(
                    accent,
                    alpha(0.10f)
                )
            )
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(2.dpToPx(), ColorUtils.setAlphaComponent(Color.WHITE, alpha(0.58f)))
        }
        return LayerDrawable(arrayOf(softHalo, glass)).apply {
            setLayerInset(1, 3.dpToPx(), 3.dpToPx(), 3.dpToPx(), 3.dpToPx())
        }
    }

    private fun miniPlayerContentColor(activity: Activity): Int {
        return if (activity is ReadBookActivity) {
            readerMiniPlayerThemeSnapshot(activity).colors.onPrimary
        } else {
            Color.WHITE
        }
    }

    private fun readerMiniPlayerThemeSnapshot(activity: Activity) =
        ReadDrawerStyle.themeSnapshot(
            context = activity,
            primaryStrengthPercent = ReadFloatingAppearanceConfig.miniPlayerPrimaryStrengthPercent(
                ReadBookConfig.durConfig.curReadFloatingPrimaryStrength()
            ),
        )

    private fun readerMiniPlayerAlphaScale(): Float {
        val fixedAlpha = ReadFloatingAppearanceConfig.miniPlayerSurfaceAlpha(
            ReadFloatingAppearanceConfig.MINI_PLAYER_TRANSPARENCY_PERCENT
        )
        val baselineAlpha = ReadFloatingAppearanceConfig.miniPlayerSurfaceAlpha(
            ReadFloatingAppearanceConfig.TRANSPARENCY_CURVE_PIVOT_PERCENT
        )
        return if (baselineAlpha > 0f) fixedAlpha / baselineAlpha else 0f
    }

}
