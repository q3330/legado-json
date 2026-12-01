package io.legado.app.help.gsyVideo

import android.content.Context
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.view.Surface
import io.legado.app.help.video.IjkVideoEngine
import io.legado.app.help.video.Media3VideoEngine
import io.legado.app.help.video.VideoEngineType
import io.legado.app.help.video.VideoPlayerEngine
import io.legado.app.help.video.VideoTrackOption
import io.legado.app.model.VideoPlay
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import splitties.init.appCtx
import java.io.File

data class VideoPlaybackState(
    val title: String = "",
    val preparing: Boolean = false,
    val prepared: Boolean = false,
    val playing: Boolean = false,
    val ended: Boolean = false,
    val buffering: Boolean = false,
    val position: Long = 0,
    val duration: Long = 0,
    val buffered: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
    val rotation: Int = 0,
    val speed: Float = 1f,
    val error: String? = null,
    val suggestFallback: Boolean = false,
    val engineType: VideoEngineType = VideoEngineType.EXO,
    val estimatedBandwidthBps: Long = 0L,
    val outroCountdownSec: Int? = null,
    val audioTracks: List<VideoTrackOption> = emptyList(),
    val subtitleTracks: List<VideoTrackOption> = emptyList(),
    val mediaRevision: Int = 0,
    val seekRevision: Int = 0,
    val networkConfirmation: Boolean = false,
) {
    val aspect: Float get() = if (width > 0 && height > 0) {
        if (rotation % 180 == 0) width.toFloat() / height else height.toFloat() / width
    } else 16f / 9f
}

/** A single media session shared by the activity and the overlay, independent of composition. */
object VideoPlaybackBridge : VideoPlaybackTarget, VideoPlayerEngine.Listener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(VideoPlaybackState())
    val state = mutableState.asStateFlow()
    private val mutableOwner = MutableStateFlow<Any?>(null)
    val owner = mutableOwner.asStateFlow()
    private val completionEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val completions = completionEvents.asSharedFlow()

    private val audio by lazy { appCtx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    private val connectivity by lazy { appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }

    private val focus = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            scope.launch {
                onVideoPause()
                if (change == AudioManager.AUDIOFOCUS_LOSS) {
                    seekOnStart = state.value.position
                    ticker?.cancel()
                    releaseEngine()
                    mutableState.update { it.copy(prepared = false, preparing = false, buffering = false) }
                }
            }
        }
    }

    override var seekOnStart = 0L
    override var mapHeadData: Map<String, String>? = null

    val currentPlayUrl: String? get() = url
    val currentHeaders: Map<String, String>? get() = mapHeadData
    val currentPositionMs: Long get() = engine?.currentPosition ?: state.value.position
    val netSpeedBytesPerSec: Long get() = (engine?.estimatedBandwidthBps ?: 0L) / 8L

    private var engine: VideoPlayerEngine? = null
    private var activeEngineType: VideoEngineType = VideoEngineType.EXO
    private var autoFallbackAttempted = false
    private var url: String? = null
    private var cachePath: File? = null
    private var cache = false
    private val lease = VideoOutputLease<Surface>()
    private var ticker: Job? = null
    private var hasPlaybackPosition = false
    private var outroSkipped = false
    private var outroCancelledForEpisode = false
    private var playWhenReady = true
    private var selectedSpeed = 1f
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var networkChanged = false
    private var networkRetry: Job? = null

    private fun createEngine(type: VideoEngineType): VideoPlayerEngine {
        return when (type) {
            VideoEngineType.EXO -> Media3VideoEngine(appCtx)
            VideoEngineType.IJK -> IjkVideoEngine(appCtx)
        }
    }

    private fun releaseEngine() {
        engine?.let {
            it.setListener(null)
            it.release()
        }
        engine = null
    }

    fun attach(owner: Any, surface: Surface) {
        lease.attach(owner, surface)
        engine?.setSurface(surface)
        // A paused decoder needs to render its current frame into the new texture.
        if (state.value.prepared && !state.value.playing) {
            engine?.seekTo(state.value.position.coerceAtMost((state.value.duration - 1).coerceAtLeast(0)))
        }
        mutableOwner.value = owner
    }

    fun detach(owner: Any, surface: Surface) {
        if (lease.detach(owner, surface)) {
            engine?.setSurface(null)
            if (mutableOwner.value === owner) {
                mutableOwner.value = null
            }
        }
    }

    override fun loading() {
        onVideoPause()
        ticker?.cancel()
        networkRetry?.cancel()
        // A failed new source must never resume the previous source's resolved URL.
        url = null
        hasPlaybackPosition = false
        outroSkipped = false
        outroCancelledForEpisode = false
        autoFallbackAttempted = false
        releaseEngine()
        mutableState.update {
            it.copy(
                preparing = true,
                prepared = false,
                ended = false,
                position = seekOnStart,
                duration = 0,
                buffered = 0,
                buffering = false,
                error = null,
                suggestFallback = false,
                outroCountdownSec = null,
                audioTracks = emptyList(),
                subtitleTracks = emptyList(),
                networkConfirmation = false,
            )
        }
    }

    override fun loadError(message: String) {
        mutableState.update { it.copy(preparing = false, error = message, suggestFallback = false) }
    }

    override fun setUp(url: String?, cache: Boolean, cachePath: File?, title: String?): Boolean {
        networkRetry?.cancel()
        ticker?.cancel()
        hasPlaybackPosition = false
        outroSkipped = false
        outroCancelledForEpisode = false
        autoFallbackAttempted = false
        releaseEngine()
        this.url = url
        this.cache = cache
        this.cachePath = cachePath
        activeEngineType = VideoEngineType.fromName(VideoPlay.preferredEngine)
        mutableState.value = VideoPlaybackState(
            title = title.orEmpty(),
            speed = selectedSpeed,
            position = seekOnStart,
            engineType = activeEngineType,
            mediaRevision = state.value.mediaRevision + 1,
        )
        return !url.isNullOrBlank()
    }

    @Suppress("DEPRECATION")
    override fun startPlayLogic() {
        val playUrl = url ?: return
        if (state.value.preparing) return
        playWhenReady = true
        registerNetworkMonitor()
        audio.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)

        releaseEngine()
        val newEngine = createEngine(activeEngineType)
        engine = newEngine
        newEngine.setListener(this)
        lease.output?.let { newEngine.setSurface(it) }

        mutableState.update {
            it.copy(
                preparing = true,
                error = null,
                suggestFallback = false,
                outroCountdownSec = null,
                engineType = newEngine.engineType,
            )
        }
        newEngine.prepare(
            url = playUrl,
            headers = mapHeadData,
            speed = selectedSpeed,
            startPositionMs = seekOnStart.coerceAtLeast(0L),
            playWhenReady = playWhenReady,
        )
    }

    /**
     * 无缝切换播放内核（Media3 <-> IJKPlayer），保留当前播放进度。
     */
    fun switchEngine(target: VideoEngineType, persist: Boolean = true) {
        if (persist) {
            VideoPlay.preferredEngine = target.name
        }
        if (activeEngineType == target && state.value.prepared && state.value.error == null) return
        val resumePos = currentPositionMs.coerceAtLeast(seekOnStart)
        activeEngineType = target
        seekOnStart = resumePos
        ticker?.cancel()
        releaseEngine()
        mutableState.update {
            it.copy(
                preparing = false,
                prepared = false,
                playing = false,
                buffering = false,
                error = null,
                suggestFallback = false,
                outroCountdownSec = null,
                engineType = target,
                audioTracks = emptyList(),
                subtitleTracks = emptyList(),
            )
        }
        if (!url.isNullOrBlank()) {
            startPlayLogic()
        }
    }

    fun cancelOutroSkipForCurrentEpisode() {
        outroCancelledForEpisode = true
        mutableState.update { it.copy(outroCountdownSec = null) }
    }

    fun selectAudioTrack(trackId: String) {
        engine?.selectAudioTrack(trackId)
    }

    fun selectSubtitleTrack(trackId: String?) {
        engine?.selectSubtitleTrack(trackId)
    }

    override fun onPrepared(durationMs: Long) {
        val activeEngine = engine ?: return
        activeEngine.setSurface(lease.output)
        val initialDuration = durationMs.coerceAtLeast(activeEngine.duration).coerceAtLeast(0L)
        if (seekOnStart > 0 && (initialDuration <= 0 || seekOnStart + 3000L < initialDuration)) {
            if (kotlin.math.abs(activeEngine.currentPosition - seekOnStart) > 2500L) {
                activeEngine.seekTo(seekOnStart)
            }
        }
        if (playWhenReady) {
            activeEngine.start()
        } else {
            activeEngine.pause()
        }
        hasPlaybackPosition = true
        outroSkipped = false
        mutableState.update {
            it.copy(
                preparing = false,
                prepared = true,
                playing = playWhenReady,
                ended = false,
                duration = initialDuration,
                buffered = activeEngine.bufferedPercentage,
                audioTracks = activeEngine.getAudioTracks(),
                subtitleTracks = activeEngine.getSubtitleTracks(),
                error = null,
                suggestFallback = false,
            )
        }
        startProgressTicker()
    }

    private fun startProgressTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val activeEngine = engine ?: break
                val curPos = activeEngine.currentPosition.coerceAtLeast(0)
                val curDur = activeEngine.duration.coerceAtLeast(0)
                val bufferedPct = activeEngine.bufferedPercentage.coerceIn(0, 100)
                val bandwidth = activeEngine.estimatedBandwidthBps
                val outroMs = VideoPlay.skipOutroSec * 1000L
                val canSkipOutro = !outroSkipped &&
                    !outroCancelledForEpisode &&
                    state.value.playing &&
                    outroMs > 0L &&
                    curDur > outroMs + 5000L

                val remainingUntilOutroMs = if (canSkipOutro) (curDur - outroMs) - curPos else Long.MAX_VALUE
                if (canSkipOutro && remainingUntilOutroMs <= 0L) {
                    outroSkipped = true
                    mutableState.update { it.copy(outroCountdownSec = null) }
                    onCompleted()
                    break
                }
                val countdownSec = if (canSkipOutro && remainingUntilOutroMs in 1L..3500L) {
                    ((remainingUntilOutroMs + 999L) / 1000L).toInt().coerceIn(1, 3)
                } else {
                    null
                }
                // Reattaching a completed video seeks just before its end to paint the last frame.
                // That decoder position must not turn a completed session into a paused one.
                mutableState.update {
                    if (it.ended) it
                    else it.copy(
                        position = curPos,
                        duration = curDur,
                        buffered = bufferedPct,
                        estimatedBandwidthBps = bandwidth,
                        outroCountdownSec = countdownSec,
                    )
                }
                delay(500)
            }
        }
    }

    fun toggle() {
        if (state.value.playing) onVideoPause()
        else if (!state.value.prepared && url?.startsWith("http", true) == true &&
            !isWifiConnected()
        ) {
            mutableState.update { it.copy(networkConfirmation = true) }
        } else onVideoResume()
    }

    fun confirmNetwork(play: Boolean) {
        mutableState.update { it.copy(networkConfirmation = false) }
        if (play) onVideoResume()
    }

    fun onVideoPause() {
        playWhenReady = false
        if (state.value.prepared) engine?.pause()
        mutableState.update { it.copy(playing = false) }
    }

    fun onVideoResume() = onVideoResume(false)

    fun onVideoResume(seek: Boolean) {
        playWhenReady = true
        if (state.value.ended || state.value.duration > 0 && state.value.position >= state.value.duration) {
            val dur = state.value.duration
            val introMs = VideoPlay.skipIntroSec * 1000L
            seekTo(if (introMs > 0L && (dur <= 0L || introMs + 3000L < dur)) introMs else 0L)
        }
        if (!state.value.prepared) {
            if (url == null && state.value.error != null) {
                retry()
                return
            }
            startPlayLogic()
            return
        }
        @Suppress("DEPRECATION")
        audio.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        engine?.start()
        mutableState.update { it.copy(playing = true) }
    }

    fun seekTo(position: Long) {
        val target = position.coerceIn(0, state.value.duration.coerceAtLeast(0))
        outroSkipped = false
        if (state.value.prepared) engine?.seekTo(target) else seekOnStart = target
        mutableState.update {
            it.copy(
                position = target,
                ended = false,
                outroCountdownSec = null,
                seekRevision = it.seekRevision + 1,
            )
        }
    }

    fun speed(value: Float, temporary: Boolean = false) {
        if (!temporary) selectedSpeed = value
        engine?.setSpeed(value)
        mutableState.update { it.copy(speed = value) }
    }

    fun restoreSpeed() = speed(selectedSpeed)
    fun next(offset: Int) = VideoPlay.upDurIndex(offset, this)
    fun retry() = VideoPlay.startPlay(this)

    /**
     * 从头重播当前剧集（若设置了跳过片头则跳到片头结束位置）。
     */
    fun replay() {
        val dur = state.value.duration
        val introMs = VideoPlay.skipIntroSec * 1000L
        val target = if (introMs > 0L && (dur <= 0L || introMs + 3000L < dur)) introMs else 0L
        seekTo(target)
        if (!state.value.playing) {
            onVideoResume()
        }
    }

    /**
     * 刷新重载当前流并尽量保持当前播放进度（参考 TVBoxOS「刷新」按钮）。
     */
    fun refreshStream() {
        val resumePos = currentPositionMs.coerceAtLeast(seekOnStart)
        seekOnStart = resumePos
        if (!url.isNullOrBlank()) {
            ticker?.cancel()
            releaseEngine()
            mutableState.update {
                it.copy(
                    preparing = false,
                    prepared = false,
                    playing = false,
                    buffering = false,
                    error = null,
                    outroCountdownSec = null,
                )
            }
            startPlayLogic()
        } else {
            retry()
        }
    }

    /**
     * 切换 IJKPlayer 硬解 / 软解模式并原地重载续播。
     */
    fun toggleIjkDecodeMode(): Boolean {
        val nextHardware = !VideoPlay.ijkHardwareDecode
        VideoPlay.ijkHardwareDecode = nextHardware
        if (activeEngineType == VideoEngineType.IJK && !url.isNullOrBlank()) {
            refreshStream()
        }
        return nextHardware
    }

    override fun onCompleted() {
        mutableState.update {
            it.copy(
                playing = false,
                buffering = false,
                ended = true,
                outroCountdownSec = null,
                position = it.duration,
            )
        }
        VideoPlay.saveRead()
        if (!next(1)) {
            onVideoPause()
            completionEvents.tryEmit(Unit)
        }
    }

    override fun onBufferingChanged(buffering: Boolean) {
        mutableState.update { it.copy(buffering = buffering) }
    }

    override fun onBufferedPercentChanged(percent: Int) {
        mutableState.update { it.copy(buffered = percent) }
    }

    override fun onPlayingChanged(playing: Boolean) {
        if (!state.value.ended) {
            mutableState.update { it.copy(playing = playing) }
        }
    }

    override fun onTracksChanged(
        audioTracks: List<VideoTrackOption>,
        subtitleTracks: List<VideoTrackOption>,
    ) {
        mutableState.update {
            it.copy(audioTracks = audioTracks, subtitleTracks = subtitleTracks)
        }
    }

    override fun onSeekComplete() {
        mutableState.update { it.copy(seekRevision = it.seekRevision + 1) }
    }

    override fun onError(code: Int, message: String, suggestFallback: Boolean) {
        ticker?.cancel()
        seekOnStart = state.value.position
        VideoPlay.saveRead(seekOnStart.toInt())

        // 双内核自动降级兜底：Media3 遇到不支持的编码/容器且未尝试过 IJK 时自动降级
        if (activeEngineType == VideoEngineType.EXO &&
            suggestFallback &&
            VideoPlay.autoFallbackIjk &&
            !autoFallbackAttempted &&
            !url.isNullOrBlank()
        ) {
            autoFallbackAttempted = true
            appCtx.toastOnUi("Media3 解码受限，已自动切换 IJKPlayer 重试")
            switchEngine(VideoEngineType.IJK, persist = false)
            return
        }

        mutableState.update {
            it.copy(
                preparing = false,
                prepared = false,
                playing = false,
                buffering = false,
                outroCountdownSec = null,
                error = message,
                suggestFallback = suggestFallback || activeEngineType == VideoEngineType.EXO,
            )
        }
        if (networkChanged) {
            networkChanged = false
            networkRetry?.cancel()
            networkRetry = scope.launch {
                releaseEngine()
                delay(500)
                startPlayLogic()
            }
        }
    }

    override fun onVideoSizeChanged(width: Int, height: Int, rotation: Int) {
        mutableState.update { it.copy(width = width, height = height, rotation = rotation) }
        VideoPlay.isPortraitVideo = state.value.aspect < 1f / 1.2f
    }

    @Suppress("DEPRECATION")
    private fun isWifiConnected(): Boolean {
        val cm = connectivity ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } else {
            cm.activeNetworkInfo?.type == ConnectivityManager.TYPE_WIFI
        }
    }

    private fun registerNetworkMonitor() {
        if (networkCallback != null) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        val cm = connectivity ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                networkChanged = true
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        }
    }

    private fun unregisterNetworkMonitor() {
        val cb = networkCallback ?: return
        networkCallback = null
        runCatching { connectivity?.unregisterNetworkCallback(cb) }
    }

    @Suppress("DEPRECATION")
    fun release(owner: Any) {
        if (!lease.release(owner)) return
        // Until the decoder is prepared, UI position can still be a loading placeholder.
        // Keep the book/RSS/cache bookmark, including when source resolution failed.
        if (hasPlaybackPosition) VideoPlay.saveRead(state.value.position.toInt())
        VideoPlay.stopLoading()
        ticker?.cancel()
        networkRetry?.cancel()
        unregisterNetworkMonitor()
        networkChanged = false
        autoFallbackAttempted = false
        audio.abandonAudioFocus(focus)
        releaseEngine()
        mutableOwner.value = null
        VideoPlay.releaseAllVideos()
        url = null
        selectedSpeed = 1f
        hasPlaybackPosition = false
        mutableState.value = VideoPlaybackState()
    }
}
