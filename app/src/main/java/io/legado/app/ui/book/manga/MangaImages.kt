package io.legado.app.ui.book.manga

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.motionEventSpy
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bumptech.glide.Glide
import com.bumptech.glide.RequestBuilder
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.HttpException
import com.bumptech.glide.load.Transformation
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.glide.progress.ProgressManager
import io.legado.app.R
import io.legado.app.model.BookCover
import io.legado.app.model.ReadManga
import io.legado.app.ui.book.manga.entities.BaseMangaPage
import io.legado.app.ui.book.manga.entities.EpaperTransformation
import io.legado.app.ui.book.manga.entities.GrayscaleTransformation
import io.legado.app.ui.book.manga.entities.MangaPage
import io.legado.app.ui.book.manga.entities.ReaderLoading
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun MangaImages(ui: MangaReaderState, onPage: (BaseMangaPage) -> Unit,
    onMenu: () -> Unit, onRetryTail: () -> Unit) {
    key(ui.paged, ui.horizontal, ui.rtl) {
        if (ui.paged) MangaPagedImages(ui, onPage, onMenu, onRetryTail)
        else MangaContinuousImages(ui, onPage, onMenu, onRetryTail)
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun MangaContinuousImages(ui: MangaReaderState, onPage: (BaseMangaPage) -> Unit,
    onMenu: () -> Unit, onRetryTail: () -> Unit) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val latestPage by rememberUpdatedState(onPage)
    val latestMenu by rememberUpdatedState(onMenu)
    var pan by remember { mutableStateOf(Offset.Zero) }
    var pendingJump by remember { mutableStateOf(ui.jumpRevision > 0) }
    var appliedJump by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val imageRatios = remember(ui.bookUrl, ui.sourceOrigin) { MangaImageRatioCache() }
    val preloader = remember(context, ui.bookUrl, ui.sourceOrigin) {
        MangaImagePreloader(context, imageRatios, scope, ui.sourceOrigin)
    }
    DisposableEffect(preloader) { onDispose { preloader.clear() } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val viewportWidth = maxWidth
        val viewportHeight = maxHeight
        val normalFling = ScrollableDefaults.flingBehavior()

        LaunchedEffect(list) {
            if (!MangaScrollDiagnostics.enabled) return@LaunchedEffect
            snapshotFlow {
                val info = list.layoutInfo
                "first=${list.firstVisibleItemIndex} offset=${list.firstVisibleItemScrollOffset} " +
                    "scrolling=${list.isScrollInProgress} touch=${ui.touching} scale=${ui.scale} pan=$pan " +
                    "jump=${ui.jumpRevision} applied=$appliedJump pending=$pendingJump " +
                    "viewport=${info.viewportStartOffset}:${info.viewportEndOffset} total=${info.totalItemsCount} " +
                    "items=${info.visibleItemsInfo.joinToString(";") { "${it.key},${it.offset},${it.size}" }}"
            }.collect { details -> MangaScrollDiagnostics.event("LAYOUT") { details } }
        }

        LaunchedEffect(ui.scaleEnabled) {
            if (!ui.scaleEnabled) { ui.scale = 1f; pan = Offset.Zero }
        }
        LaunchedEffect(ui.jumpRevision) {
            if (ui.jumpRevision > 0 && ui.pages.isNotEmpty()) {
                val revision = ui.jumpRevision
                pendingJump = true
                try {
                    MangaScrollDiagnostics.event("JUMP") { "revision=$revision index=${ui.jumpIndex}" }
                    withFrameNanos { }
                    list.scrollToItem(ui.jumpIndex.coerceIn(ui.pages.indices))
                    withFrameNanos { }
                } finally { if (ui.jumpRevision == revision) { appliedJump = revision; pendingJump = false } }
            }
        }
        suspend fun turn(direction: Int) {
            val distance = (if (ui.horizontal) width else height / ui.scale.coerceAtMost(1f)) * direction
            list.animateScrollBy(distance)
        }
        LaunchedEffect(ui.turnRevision) {
            ui.claimTurn()?.takeIf { ui.pages.isNotEmpty() }?.let { turn(it) }
        }
        LaunchedEffect(ui.autoRunning, ui.autoMode, ui.autoScrollInterval) {
            if (!ui.autoRunning) return@LaunchedEffect
            when (ui.autoMode) {
                MangaAutoMode.SCROLL -> {
                    var previous = withFrameNanos { it }
                    while (isActive) {
                        if (!list.canScrollForward || list.isScrollInProgress) {
                            snapshotFlow { list.canScrollForward && !list.isScrollInProgress }.first { it }
                            previous = withFrameNanos { it }
                        }
                        val now = withFrameNanos { it }
                        if (!ui.autoRunning) break
                        val viewport = if (ui.horizontal) width else height
                        val distance = ((now - previous) / 1_000_000_000f).coerceAtMost(0.064f) * viewport / ui.autoScrollInterval
                        previous = now
                        if (!list.isScrollInProgress && list.canScrollForward) {
                            try { list.scrollBy(distance) } catch (_: CancellationException) {
                                currentCoroutineContext().ensureActive()
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
        LaunchedEffect(ui.pages, ui.horizontal) {
            snapshotFlow {
                val center = if (ui.horizontal) width / 2 - pan.x / ui.scale
                    else (height / 2 - pan.y) / ui.scale
                if (pendingJump || appliedJump != ui.jumpRevision) null else list.layoutInfo.visibleItemsInfo
                    .minByOrNull { abs(it.offset + it.size / 2 - center) }?.let { it.index to it.key }
            }.distinctUntilChanged().collect { item ->
                item?.let { (index, key) ->
                    if (key == mangaTailKey(ui.pages)) {
                        mangaTailPage(ui.pages)?.let(latestPage)
                    } else ui.pages.getOrNull(index)?.takeIf { mangaPageKey(it) == key }?.let(latestPage)
                }
            }
        }
        LaunchedEffect(
            ui.pages,
            ui.preload,
            ui.preloadImmediateForward,
            ui.preloadBackward,
            ui.preloadConcurrency,
            ui.active,
        ) {
            if (!ui.active) { preloader.clear(); return@LaunchedEffect }
            var previous = list.firstVisibleItemIndex
            snapshotFlow { list.firstVisibleItemIndex }.distinctUntilChanged().collect { position ->
                preloader.update(
                    pages = ui.pages,
                    position = position,
                    count = ui.preload,
                    forward = position >= previous,
                    immediateForwardCount = ui.preloadImmediateForward,
                    backwardCount = ui.preloadBackward,
                    maxInFlight = ui.preloadConcurrency,
                )
                previous = position
            }
        }

        fun bounded(offset: Offset, scale: Float): Offset {
            val x = width * (scale - 1f).coerceAtLeast(0f) / 2
            val y = height * (scale - 1f).coerceAtLeast(0f)
            return Offset(offset.x.coerceIn(-x, x), offset.y.coerceIn(-y, 0f))
        }
        // Preserve Android's pinch / double-tap-and-drag recognition without hosting an old View.
        val scaleDetector = remember(context, ui.scaleEnabled, width, height) {
            ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    val oldScale = ui.scale
                    val scale = (oldScale * detector.scaleFactor).coerceIn(0.5f, 3f)
                    pan = bounded(Offset(pan.x, pan.y + height * (oldScale - scale) / 2), scale)
                    ui.scale = scale
                    return true
                }
            })
        }
        val gestures = Modifier.mangaTouchObserver(ui)
            .motionEventSpy { event ->
                MangaScrollDiagnostics.event("TOUCH") {
                    "action=${event.actionMasked} eventTime=${event.eventTime} x=${event.x} y=${event.y} pointers=${event.pointerCount} " +
                        "scale=${ui.scale} scaling=${scaleDetector.isInProgress}"
                }
                if (event.actionMasked == MotionEvent.ACTION_UP) ui.touchUpRevision++
                if (ui.scaleEnabled && !ui.loading) scaleDetector.onTouchEvent(event)
            }
            .pointerInput(ui.scaleEnabled, ui.horizontal, ui.rtl, ui.loading) {
                if (ui.loading) return@pointerInput
                detectTapGestures(onTap = { point ->
                    when (mangaTapAction(point.x, point.y, width, height, ui.clickTurn, ui.horizontal && ui.rtl)) {
                        MangaTap.MENU -> latestMenu()
                        MangaTap.PREVIOUS -> ui.turn(-1)
                        MangaTap.NEXT -> ui.turn(1)
                        else -> Unit
                    }
                }, onDoubleTap = if (ui.scaleEnabled) { focus ->
                    scope.launch {
                        val target = if (ui.scale == 1f) 2f else 1f
                        val initialScale = ui.scale
                        val initialPan = pan
                        val targetPan = if (target == 1f) Offset.Zero else bounded(Offset(width / 2 - focus.x, -focus.y), target)
                        Animatable(0f).animateTo(1f, tween(200)) {
                            ui.scale = initialScale + (target - initialScale) * value
                            pan = bounded(initialPan + (targetPan - initialPan) * value, ui.scale)
                        }
                    }
                } else null)
            }
            .pointerInput(ui.scaleEnabled, ui.horizontal, ui.rtl, ui.loading, list, scaleDetector) {
                if (!ui.scaleEnabled || ui.loading) return@pointerInput
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val upRevision = ui.touchUpRevision
                    val tracker = VelocityTracker()
                    tracker.addPosition(first.uptimeMillis, first.position)
                    var drag = false
                    var scaled = false
                    var total = Offset.Zero
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull()
                        if (change != null) tracker.addPosition(change.uptimeMillis, change.position)
                        val movement = event.calculatePan()
                        total += movement
                        val boundary = !list.canScrollBackward || !list.canScrollForward
                        if (scaleDetector.isInProgress) {
                            scaled = true
                            event.changes.forEach { it.consume() }
                        } else if (!scaled && ui.scale > 1f &&
                            (drag || abs(total.x) > viewConfiguration.touchSlop || boundary && abs(total.y) > viewConfiguration.touchSlop)) {
                            drag = true
                            pan = bounded(pan + Offset(movement.x, if (boundary) movement.y else 0f), ui.scale)
                            event.changes.forEach { it.consume() }
                        } else if (scaled) {
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    if (drag && ui.scale > 1f && upRevision != ui.touchUpRevision) {
                        val velocity = tracker.calculateVelocity()
                        val boundary = !list.canScrollBackward || !list.canScrollForward
                        val target = bounded(pan + Offset(velocity.x, if (boundary) velocity.y else 0f) * 0.2f, ui.scale)
                        val start = pan
                        scope.launch {
                            Animatable(0f).animateTo(1f, tween(400)) {
                                pan = start + (target - start) * value
                            }
                        }
                    }
                }
            }
        val contentModifier = Modifier.fillMaxSize().then(gestures).layout { measurable, limits ->
            val h = if (ui.scale < 1f) (limits.maxHeight / ui.scale).roundToInt() else limits.maxHeight
            val placeable = measurable.measure(limits.copy(minHeight = h, maxHeight = h))
            layout(limits.maxWidth, limits.maxHeight) { placeable.place(0, 0) }
        }.graphicsLayer {
            scaleX = ui.scale; scaleY = ui.scale
            translationX = pan.x; translationY = pan.y
            transformOrigin = TransformOrigin(0.5f, 0f)
        }
        val content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
            items(ui.pages, key = ::mangaPageKey, contentType = { if (it is MangaPage) "image" else "edge" }) { page ->
                val modifier = if (ui.horizontal) Modifier.width(viewportWidth) else Modifier.fillMaxWidth()
                if (page is MangaPage) MangaImage(page, ui, viewportHeight,
                    if (ui.horizontal) modifier.height(viewportHeight / ui.scale.coerceAtMost(1f)) else modifier,
                    imageRatios = imageRatios)
                else if (page is ReaderLoading) {
                    val isRedundantBookEnd = !ui.hasNextChapter && !ui.tailLoading && !ui.tailRetry &&
                        !page.isVolume && page.index >= 0 && page === ui.pages.lastOrNull()
                    if (isRedundantBookEnd) {
                        Spacer(Modifier.size(0.dp))
                    } else if (page.isVolume || ui.horizontal) {
                        Box(modifier.height(viewportHeight), Alignment.Center) {
                            MangaEdgeDividerText(
                                text = page.mMessage.orEmpty(),
                                prominent = page.isVolume,
                                modifier = Modifier.padding(horizontal = 32.dp),
                            )
                        }
                    } else {
                        MangaEdgeDividerText(
                            text = page.mMessage.orEmpty(),
                            prominent = false,
                            modifier = modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                        )
                    }
                }
            }
            // Rebase a visible tail onto newly appended chapter content instead of anchoring past it.
            item(key = mangaTailKey(ui.pages), contentType = "tail") {
                val tailVisible = ui.tailLoading || ui.tailRetry || ui.tailMessage.isNotEmpty()
                if (ui.horizontal) {
                    Box(Modifier.width(viewportWidth).height(viewportHeight), Alignment.Center) {
                        MangaTailContent(ui, onRetryTail, Modifier.padding(horizontal = 32.dp))
                    }
                } else if (!tailVisible) {
                    Spacer(Modifier.fillMaxWidth().height(0.dp))
                } else {
                    val bottomInset = if (ui.footer.hideFooter) 8.dp else 28.dp
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = bottomInset),
                        Alignment.Center,
                    ) {
                        MangaTailContent(ui, onRetryTail, Modifier.fillMaxWidth())
                    }
                }
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            if (ui.horizontal) LazyRow(contentModifier, state = list, reverseLayout = ui.rtl,
                flingBehavior = normalFling,
                userScrollEnabled = !ui.loading, verticalAlignment = Alignment.Top, content = content)
            else LazyColumn(contentModifier, state = list, userScrollEnabled = !ui.loading, content = content)
        }
    }
}

/** Compose synthesizes cancellation without a MotionEvent; observe pointer lifetime, never consume it. */
internal fun Modifier.mangaTouchObserver(ui: MangaReaderState): Modifier = pointerInput(ui) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        ui.touching = true
        try {
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
            } while (event.changes.any { it.pressed })
        } finally { ui.touching = false }
    }
}

@Composable
internal fun MangaEdgeDividerText(
    text: String,
    prominent: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (text.isBlank()) return
    val lineColor = Color.White.copy(alpha = if (prominent) 0.24f else 0.14f)
    val textColor = Color.White.copy(alpha = if (prominent) 0.90f else 0.52f)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 0.5.dp,
            color = lineColor,
        )
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp),
            color = textColor,
            fontWeight = if (prominent) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = if (prominent) 15.sp else 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 0.5.dp,
            color = lineColor,
        )
    }
}

@Composable
internal fun MangaTailContent(
    ui: MangaReaderState,
    onRetryTail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!ui.tailLoading && !ui.tailRetry) {
        MangaEdgeDividerText(
            text = ui.tailMessage,
            prominent = false,
            modifier = modifier,
        )
    } else {
        Row(
            modifier = modifier.clickable(enabled = ui.tailRetry, onClick = onRetryTail),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (ui.tailLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = Color.White.copy(alpha = 0.72f),
                    strokeWidth = 2.dp,
                )
            }
            Text(
                text = ui.tailMessage,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                color = Color.White.copy(alpha = if (ui.tailRetry) 0.85f else 0.65f),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
internal fun MangaImage(page: MangaPage, ui: MangaReaderState, viewportHeight: androidx.compose.ui.unit.Dp,
    modifier: Modifier, paged: Boolean = false, imageRatios: MangaImageRatioCache? = null) {
    val context = LocalContext.current
    val background = colorResource(R.color.book_ant_10)
    var ratio by remember(page.mImageUrl, imageRatios) { mutableFloatStateOf(imageRatios?.get(page.mImageUrl) ?: 0f) }
    var loading by remember(page.mImageUrl) { mutableStateOf(true) }
    var failed by remember(page.mImageUrl) { mutableStateOf(false) }
    var failReason by remember(page.mImageUrl) { mutableStateOf<String?>(null) }
    var progress by remember(page.mImageUrl) { mutableIntStateOf(0) }
    var retry by remember(page.mImageUrl) { mutableIntStateOf(0) }
    val diagnosticInstance = remember(page.mImageUrl) { MangaScrollDiagnostics.nextInstance() }
    DisposableEffect(page.mImageUrl) {
        MangaScrollDiagnostics.event("IMAGE_CREATE") { "key=${mangaPageKey(page)} instance=$diagnosticInstance ratio=$ratio" }
        onDispose {
            MangaScrollDiagnostics.event("IMAGE_DISPOSE") { "key=${mangaPageKey(page)} instance=$diagnosticInstance ratio=$ratio" }
        }
    }
    val transform: Transformation<Bitmap>? = remember(ui.colorMode, ui.threshold) {
        when (ui.colorMode) {
            MangaColorMode.INK -> EpaperTransformation(ui.threshold)
            MangaColorMode.GRAY -> GrayscaleTransformation()
            else -> null
        }
    }
    val filter = remember(ui.filter) { ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        (255 - ui.filter.r) / 255f, 0f, 0f, 0f, 0f,
        0f, (255 - ui.filter.g) / 255f, 0f, 0f, 0f,
        0f, 0f, (255 - ui.filter.b) / 255f, 0f, 0f,
        0f, 0f, 0f, (255 - ui.filter.a) / 255f, 0f,
    ))) }
    val request: (RequestBuilder<Drawable>) -> RequestBuilder<Drawable> = remember(context, page.mImageUrl, ui.sourceOrigin, retry, transform) {
        {
            BookCover.loadManga(context, page.mImageUrl, sourceOrigin = ui.sourceOrigin, transformation = transform)
                .listener(object : RequestListener<Drawable> {
                    override fun onLoadFailed(e: GlideException?, model: Any?, target: Target<Drawable>, isFirstResource: Boolean): Boolean {
                        loading = false; failed = true; failReason = formatMangaLoadError(e); return false
                    }
                    override fun onResourceReady(resource: Drawable, model: Any, target: Target<Drawable>?, dataSource: DataSource, isFirstResource: Boolean): Boolean {
                        MangaScrollDiagnostics.event("IMAGE_READY") {
                            "key=${mangaPageKey(page)} instance=$diagnosticInstance oldRatio=$ratio " +
                                "width=${resource.intrinsicWidth} height=${resource.intrinsicHeight} source=$dataSource"
                        }
                        if (resource.intrinsicWidth > 0 && resource.intrinsicHeight > 0) {
                            imageRatios?.put(page.mImageUrl, resource.intrinsicWidth, resource.intrinsicHeight)
                            ratio = resource.intrinsicWidth.toFloat() / resource.intrinsicHeight
                        }
                        loading = false; failed = false; failReason = null; return false
                    }
                })
        }
    }
    DisposableEffect(page.mImageUrl, retry, transform) {
        loading = true; failed = false; failReason = null
        ProgressManager.addListener(page.mImageUrl) { _, percentage, _, _ -> progress = percentage }
        onDispose { ProgressManager.removeListener(page.mImageUrl) }
    }
    val diagnosticModifier = if (MangaScrollDiagnostics.enabled) Modifier.onSizeChanged {
        MangaScrollDiagnostics.event("IMAGE_SIZE") {
            "key=${mangaPageKey(page)} instance=$diagnosticInstance width=${it.width} height=${it.height} ratio=$ratio"
        }
    } else Modifier
    BoxWithConstraints(modifier.then(diagnosticModifier).background(background), contentAlignment = Alignment.Center) {
        val rotation = normalizeMangaRotation(ui.imageRotation)
        val quarterTurn = rotation == 90 || rotation == 270
        val displayRatio = if (ratio > 0f) {
            if (quarterTurn) 1f / ratio else ratio
        } else 0f
        val placeholderHeight = (viewportHeight * 0.32f)
            .coerceAtMost(240.dp)
            .coerceAtLeast(minOf(viewportHeight, 160.dp))
        val imageHeight = if (displayRatio > 0f) maxWidth / displayRatio else placeholderHeight
        val fit = paged || ui.horizontal
        val boxModifier = (if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(imageHeight))
            .clipToBounds()
        val imageModifier = when {
            fit && quarterTurn -> Modifier.requiredSize(width = maxHeight, height = maxWidth)
            fit -> Modifier.fillMaxSize()
            quarterTurn -> Modifier.requiredSize(width = imageHeight, height = maxWidth)
            else -> Modifier.fillMaxSize()
        }.let { base ->
            if (rotation != 0) base.graphicsLayer { rotationZ = rotation.toFloat() } else base
        }
        Box(boxModifier, Alignment.Center) {
            key(page.mImageUrl, ui.sourceOrigin, retry, transform) {
                GlideImage(page.mImageUrl, "${page.mChapterName} ${page.index + 1}", imageModifier,
                    contentScale = if (fit) ContentScale.Fit else ContentScale.FillBounds,
                    colorFilter = filter,
                    requestBuilderTransform = request)
            }
            if (loading || failed) Box(Modifier.fillMaxSize().background(background), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (failed) {
                        Text("重新加载", Modifier.clickable { retry++ }.padding(horizontal = 16.dp, vertical = 10.dp), color = Color.White, fontSize = 18.sp)
                        failReason?.let { reason ->
                            Text(
                                text = reason,
                                modifier = Modifier.padding(horizontal = 24.dp),
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        CircularProgressIndicator(Modifier.size(28.dp), color = Color.White, strokeWidth = 2.5.dp)
                        Text("$progress%", Modifier.padding(top = 6.dp), color = Color.White, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

private fun formatMangaLoadError(e: GlideException?): String {
    val root = e?.rootCauses?.firstOrNull() ?: e ?: return "加载失败"
    return when (root) {
        is HttpException -> when (root.statusCode) {
            429 -> "HTTP 429 请求过于频繁（图床限流）"
            403 -> "HTTP 403 访问被拒（防盗链或签名过期）"
            404 -> "HTTP 404 图片不存在"
            in 500..599 -> "HTTP ${root.statusCode} 图床服务异常"
            else -> "HTTP ${root.statusCode}"
        }
        is SocketTimeoutException -> "网络超时"
        is UnknownHostException -> "域名解析失败"
        is SSLException -> "SSL 连接异常"
        is NoStackTraceException -> root.message?.take(40) ?: "加载失败"
        is IOException -> "网络连接中断"
        else -> root.message?.take(40)?.ifBlank { "图片解码失败" } ?: "图片解码失败"
    }
}

/** 只替代 RecyclerViewPreloader 的视口消费端；下载/缓存仍走 BookCover，并限制同时在途预加载并发避免触发图床限流。 */
internal class MangaImagePreloader(
    context: android.content.Context,
    private val imageRatios: MangaImageRatioCache? = null,
    private val scope: CoroutineScope? = null,
    private val sourceOrigin: String? = null,
) {
    private val appContext = context.applicationContext
    private val inFlight = linkedMapOf<String, Target<File?>>()
    private val pendingQueue = ArrayDeque<String>()
    private val completed = hashSetOf<String>()
    private val metadataTargets = linkedMapOf<String, Target<File?>>()
    private var cleared = false
    private var maxPreloadInFlight = DEFAULT_PRELOAD_INFLIGHT

    companion object {
        private const val DEFAULT_PRELOAD_INFLIGHT = 2
        private const val DEFAULT_BACKWARD_PRELOAD_COUNT = 5
        private const val DEFAULT_IMMEDIATE_FORWARD_COUNT = 3
        private const val KEEP_INFLIGHT_PRIORITY_WINDOW = 12
    }

    fun update(
        pages: List<BaseMangaPage>,
        position: Int,
        count: Int,
        forward: Boolean = true,
        immediateForwardCount: Int = DEFAULT_IMMEDIATE_FORWARD_COUNT,
        backwardCount: Int = DEFAULT_BACKWARD_PRELOAD_COUNT,
        maxInFlight: Int = DEFAULT_PRELOAD_INFLIGHT,
    ) {
        cleared = false
        maxPreloadInFlight = maxInFlight.coerceIn(1, 8)
        if (pages.isEmpty()) {
            clear()
            return
        }
        val anchor = position.coerceIn(0, pages.lastIndex)
        // 只读取相邻已缓存文件的尺寸，不额外下载反方向图片。
        if (imageRatios != null) {
            val nearby = pages.subList((anchor - 4).coerceIn(0, pages.size), (anchor + 5).coerceIn(0, pages.size))
                .filterIsInstance<MangaPage>().map { it.mImageUrl }.filter { imageRatios.get(it) == 0f }.toSet()
            val metadataIterator = metadataTargets.iterator()
            while (metadataIterator.hasNext()) {
                val entry = metadataIterator.next()
                if (entry.key !in nearby) { runCatching { Glide.with(appContext).clear(entry.value) }; metadataIterator.remove() }
            }
            for (url in nearby) if (url !in metadataTargets) {
                metadataTargets[url] = request(url, trackQueue = false).onlyRetrieveFromCache(true).preload()
            }
        }
        // count == 0 表示按顺序预加载全部；> 0 表示按设定张数控制向后预加载数量。
        // 调度优先级：视口高优（MangaImage Priority.HIGH）> 紧邻向后优先 > 向前预加载 > 其余向后顺序队列（全量模式下最后补齐更早页）。
        val loadAll = count <= 0
        val forwardLimit = if (loadAll) Int.MAX_VALUE else count
        val safeImmediateForward = immediateForwardCount.coerceAtLeast(0)
        val safeBackward = backwardCount.coerceAtLeast(0)
        val forwardUrls = arrayListOf<String>()
        for (index in (anchor + 1)..pages.lastIndex) {
            if (forwardUrls.size >= forwardLimit) break
            val page = pages.getOrNull(index) as? MangaPage ?: continue
            forwardUrls.add(page.mImageUrl)
        }
        val backwardNearUrls = arrayListOf<String>()
        val backwardRestUrls = arrayListOf<String>()
        for (index in (anchor - 1) downTo 0) {
            val page = pages.getOrNull(index) as? MangaPage ?: continue
            if (backwardNearUrls.size < safeBackward) {
                backwardNearUrls.add(page.mImageUrl)
            } else if (loadAll) {
                backwardRestUrls.add(page.mImageUrl)
            } else {
                break
            }
        }
        val urls = linkedSetOf<String>()
        val immediateCount = minOf(safeImmediateForward, forwardUrls.size)
        for (i in 0 until immediateCount) urls.add(forwardUrls[i])
        urls.addAll(backwardNearUrls)
        for (i in immediateCount until forwardUrls.size) urls.add(forwardUrls[i])
        if (loadAll) urls.addAll(backwardRestUrls)

        // 跳转较远位置时取消远离当前视口的在途预加载，避免旧任务占住并发槽位；正常平滑滚动则保留已近完成的任务。
        val keepWindow = maxOf(KEEP_INFLIGHT_PRIORITY_WINDOW, safeImmediateForward + safeBackward + 4)
        val keepInFlight = if (loadAll) {
            urls.take(keepWindow).toHashSet()
        } else {
            urls
        }
        val iterator = inFlight.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key !in keepInFlight) {
                runCatching { Glide.with(appContext).clear(entry.value) }
                iterator.remove()
            }
        }
        pendingQueue.clear()
        for (url in urls) {
            if (url !in inFlight && url !in completed) {
                pendingQueue.addLast(url)
            }
        }
        pumpQueue()
    }

    private fun pumpQueue() {
        if (cleared) return
        while (inFlight.size < maxPreloadInFlight && pendingQueue.isNotEmpty()) {
            val url = pendingQueue.removeFirst()
            if (url in inFlight || url in completed) continue
            var finishedSync = false
            val target = request(url, trackQueue = true) { finishedSync = true }.preload()
            if (!finishedSync) {
                inFlight[url] = target
            }
        }
    }

    private fun request(
        url: String,
        trackQueue: Boolean,
        onDone: (() -> Unit)? = null,
    ): RequestBuilder<File?> {
        val request = BookCover.preloadManga(appContext, url, sourceOrigin = sourceOrigin ?: ReadManga.book?.origin)
        if (!trackQueue && (imageRatios == null || scope == null)) return request
        return request.addListener(object : RequestListener<File?> {
            override fun onLoadFailed(e: GlideException?, model: Any?, target: Target<File?>, isFirstResource: Boolean): Boolean {
                if (trackQueue) {
                    onDone?.invoke()
                    inFlight.remove(url)
                    pumpQueue()
                }
                return false
            }
            override fun onResourceReady(resource: File?, model: Any, target: Target<File?>?, dataSource: DataSource, isFirstResource: Boolean): Boolean {
                if (resource != null && imageRatios != null && scope != null && imageRatios.get(url) == 0f) {
                    scope.launch(Dispatchers.IO) {
                        if (imageRatios.get(url) != 0f) return@launch
                        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(resource.absolutePath, options)
                        imageRatios.put(url, options.outWidth, options.outHeight)
                        MangaScrollDiagnostics.event("IMAGE_METADATA") { "width=${options.outWidth} height=${options.outHeight} source=$dataSource" }
                    }
                }
                if (trackQueue) {
                    onDone?.invoke()
                    completed.add(url)
                    inFlight.remove(url)
                    pumpQueue()
                }
                return false
            }
        })
    }

    fun clear() {
        cleared = true
        (inFlight.values + metadataTargets.values).forEach { runCatching { Glide.with(appContext).clear(it) } }
        inFlight.clear()
        pendingQueue.clear()
        completed.clear()
        metadataTargets.clear()
    }
}
