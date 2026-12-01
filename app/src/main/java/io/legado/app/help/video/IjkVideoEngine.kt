package io.legado.app.help.video

import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Surface
import tv.danmaku.ijk.media.player.IMediaPlayer
import tv.danmaku.ijk.media.player.IjkMediaPlayer

/**
 * 精简 arm64 IJKPlayer 兜底内核（借鉴 FongMi/TV 参数配置）：
 * - 开启 FFmpeg 软解兜底与 MediaCodec 硬解自动回退
 * - 放开 `allowed_extensions=ALL` 与全协议白名单，兼容伪装 `.png/.jpg` 切片与冷门封装
 * - 注入书源嗅探获得的防盗链 Headers（User-Agent / Referer / Cookie）
 * - 开启 SoundTouch 支持变倍速不变调
 */
class IjkVideoEngine(
    private val context: Context,
) : VideoPlayerEngine {

    override val engineType: VideoEngineType = VideoEngineType.IJK

    private val mainHandler = Handler(Looper.getMainLooper())
    private var listener: VideoPlayerEngine.Listener? = null
    private var player: IjkMediaPlayer? = null
    private var currentSurface: Surface? = null

    private var prepared = false
    private var playWhenReady = true
    private var pendingSeekMs = 0L
    private var currentSpeed = 1f
    private var cachedBufferedPercent = 0
    private var cachedWidth = 0
    private var cachedHeight = 0

    override fun setListener(listener: VideoPlayerEngine.Listener?) {
        this.listener = listener
    }

    override fun prepare(
        url: String,
        headers: Map<String, String>?,
        speed: Float,
        startPositionMs: Long,
        playWhenReady: Boolean,
    ) {
        releasePlayerOnly()
        prepared = false
        this.playWhenReady = playWhenReady
        pendingSeekMs = startPositionMs.coerceAtLeast(0L)
        currentSpeed = speed.coerceIn(0.25f, 6f)
        cachedBufferedPercent = 0
        cachedWidth = 0
        cachedHeight = 0

        val ijk = try {
            IjkMediaPlayer()
        } catch (t: Throwable) {
            listener?.onError(-1001, "IJKPlayer 原生库初始化失败：${t.localizedMessage ?: t.javaClass.simpleName}", false)
            return
        }
        player = ijk

        runCatching {
            // 播放器核心参数（参考 FongMi/TV & TVBoxOS）
            val useHardware = io.legado.app.model.VideoPlay.ijkHardwareDecode
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec", if (useHardware) 1L else 0L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec-auto-rotate", if (useHardware) 1L else 0L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec-handle-resolution-change", if (useHardware) 1L else 0L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "opensles", 0L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "framedrop", 1L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "start-on-prepared", if (playWhenReady) 1L else 0L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "enable-accurate-seek", 1L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "soundtouch", 1L)

            // 格式与网络防盗链/非标切片参数
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "reconnect", 1L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "timeout", 15_000_000L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "dns_cache_clear", 1L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "allowed_extensions", "ALL")
            ijk.setOption(
                IjkMediaPlayer.OPT_CATEGORY_FORMAT,
                "protocol_whitelist",
                "async,cache,crypto,file,http,https,ijkhttphook,ijkinject,ijklivehook,ijklongurl,ijksegment,ijktcphook,pipe,rtp,tcp,tls,udp,ijkurlhook,data",
            )
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "http-detect-range-support", 0L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_CODEC, "skip_loop_filter", 48L)

            val (ua, safeHeaders) = VideoOkHttpDataSource.sanitizeHeaders(headers)
            if (!ua.isNullOrBlank()) {
                ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "user_agent", ua)
            }
            if (safeHeaders.isNotEmpty()) {
                val headerBlock = buildString {
                    for ((k, v) in safeHeaders) {
                        if (!k.equals("User-Agent", ignoreCase = true)) {
                            append(k).append(": ").append(v).append("\r\n")
                        }
                    }
                }
                if (headerBlock.isNotEmpty()) {
                    ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "headers", headerBlock)
                }
            }

            @Suppress("DEPRECATION")
            ijk.setAudioStreamType(AudioManager.STREAM_MUSIC)
            ijk.setScreenOnWhilePlaying(true)
            bindListeners(ijk)
            currentSurface?.let { ijk.setSurface(it) }
            ijk.setDataSource(context, Uri.parse(url), safeHeaders)
            ijk.prepareAsync()
        }.onFailure { err ->
            listener?.onError(-1002, "IJKPlayer 起播失败：${err.localizedMessage ?: err.javaClass.simpleName}", false)
        }
    }

    private fun bindListeners(ijk: IjkMediaPlayer) {
        ijk.setOnPreparedListener { mp ->
            mainHandler.post {
                if (player !== ijk) return@post
                prepared = true
                currentSurface?.let { mp.setSurface(it) }
                if (currentSpeed != 1f) {
                    runCatching { ijk.setSpeed(currentSpeed) }
                }
                val dur = mp.duration.coerceAtLeast(0L)
                if (pendingSeekMs > 0L && (dur <= 0L || pendingSeekMs + 3000L < dur)) {
                    runCatching { mp.seekTo(pendingSeekMs) }
                }
                if (playWhenReady) {
                    runCatching { mp.start() }
                } else {
                    runCatching { mp.pause() }
                }
                listener?.onPrepared(dur)
                listener?.onPlayingChanged(playWhenReady)
            }
        }

        ijk.setOnVideoSizeChangedListener { _, width, height, sarNum, sarDen ->
            mainHandler.post {
                if (player !== ijk || width <= 0 || height <= 0) return@post
                val num = sarNum.coerceAtLeast(1)
                val den = sarDen.coerceAtLeast(1)
                cachedWidth = (width.toLong() * num / den).toInt().coerceAtLeast(1)
                cachedHeight = height
                listener?.onVideoSizeChanged(cachedWidth, cachedHeight, 0)
            }
        }

        ijk.setOnBufferingUpdateListener { _, percent ->
            mainHandler.post {
                if (player !== ijk) return@post
                val pct = percent.coerceIn(0, 100)
                cachedBufferedPercent = pct
                listener?.onBufferedPercentChanged(pct)
            }
        }

        ijk.setOnInfoListener { _, what, extra ->
            mainHandler.post {
                if (player !== ijk) return@post
                when (what) {
                    IMediaPlayer.MEDIA_INFO_BUFFERING_START -> listener?.onBufferingChanged(true)
                    IMediaPlayer.MEDIA_INFO_BUFFERING_END,
                    IMediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> listener?.onBufferingChanged(false)
                    IMediaPlayer.MEDIA_INFO_VIDEO_ROTATION_CHANGED -> {
                        if (cachedWidth > 0 && cachedHeight > 0) {
                            listener?.onVideoSizeChanged(cachedWidth, cachedHeight, extra)
                        }
                    }
                }
            }
            true
        }

        ijk.setOnSeekCompleteListener {
            mainHandler.post {
                if (player === ijk) listener?.onSeekComplete()
            }
        }

        ijk.setOnCompletionListener {
            mainHandler.post {
                if (player === ijk) {
                    listener?.onBufferingChanged(false)
                    listener?.onPlayingChanged(false)
                    listener?.onCompleted()
                }
            }
        }

        ijk.setOnErrorListener { _, what, extra ->
            mainHandler.post {
                if (player === ijk) {
                    listener?.onError(what, "IJKPlayer 播放失败 ($what / $extra)", false)
                }
            }
            true
        }
    }

    override fun start() {
        playWhenReady = true
        if (prepared) {
            runCatching { player?.start() }
            listener?.onPlayingChanged(true)
        }
    }

    override fun pause() {
        playWhenReady = false
        if (prepared) {
            runCatching { player?.pause() }
            listener?.onPlayingChanged(false)
        }
    }

    override fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        if (prepared) {
            runCatching { player?.seekTo(target) }
        } else {
            pendingSeekMs = target
        }
    }

    override fun setSpeed(speed: Float) {
        currentSpeed = speed.coerceIn(0.25f, 6f)
        runCatching { player?.setSpeed(currentSpeed) }
    }

    override fun setSurface(surface: Surface?) {
        currentSurface = surface
        runCatching { player?.setSurface(surface) }
    }

    override fun setVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        runCatching { player?.setVolume(v, v) }
    }

    override val currentPosition: Long
        get() = runCatching { player?.currentPosition?.coerceAtLeast(0L) }.getOrNull() ?: 0L

    override val duration: Long
        get() = runCatching { player?.duration?.coerceAtLeast(0L) }.getOrNull() ?: 0L

    override val bufferedPercentage: Int
        get() = cachedBufferedPercent

    override val isPlaying: Boolean
        get() = runCatching { player?.isPlaying == true }.getOrDefault(false)

    override val videoWidth: Int
        get() = cachedWidth

    override val videoHeight: Int
        get() = cachedHeight

    override val estimatedBandwidthBps: Long
        get() = runCatching { (player?.tcpSpeed ?: 0L).coerceAtLeast(0L) * 8L }.getOrDefault(0L)

    override fun release() {
        listener = null
        currentSurface = null
        releasePlayerOnly()
    }

    private fun releasePlayerOnly() {
        val old = player ?: return
        player = null
        prepared = false
        runCatching {
            old.setOnPreparedListener(null)
            old.setOnVideoSizeChangedListener(null)
            old.setOnBufferingUpdateListener(null)
            old.setOnInfoListener(null)
            old.setOnSeekCompleteListener(null)
            old.setOnCompletionListener(null)
            old.setOnErrorListener(null)
            old.setSurface(null)
            old.stop()
            old.release()
        }
    }
}
