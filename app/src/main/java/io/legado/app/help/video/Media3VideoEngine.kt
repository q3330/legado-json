package io.legado.app.help.video

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Looper
import android.view.Surface
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor

/**
 * 直连 AndroidX Media3 (ExoPlayer) 的主播放内核，彻底去除 GSY 中间封装层：
 * - 统一走 [VideoOkHttpDataSource]（全局 OkHttp + 动态防盗链 Header + M3U8 广告切片清洗）
 * - 开启 DefaultExtractorsFactory 宽容模式，支持伪装后缀切片与非标 TS 流
 * - 解析格式失败时自动执行一次强制 `MimeTypes.APPLICATION_M3U8` 兜底重试
 * - 暴露真实缓冲百分比、带宽估算、实时无卡顿倍速与后续 IJK 降级建议
 */
@SuppressLint("UnsafeOptInUsageError")
class Media3VideoEngine(
    private val context: Context,
) : VideoPlayerEngine {

    override val engineType: VideoEngineType = VideoEngineType.EXO

    private var listener: VideoPlayerEngine.Listener? = null
    private var exoPlayer: ExoPlayer? = null
    private var bandwidthMeter: DefaultBandwidthMeter? = null
    private var currentSurface: Surface? = null

    private var preparedNotified = false
    private var lastBufferedPercent = -1
    private var lastUrl: String? = null
    private var lastHeaders: Map<String, String>? = null
    private var lastSpeed: Float = 1f
    private var lastStartPosMs: Long = 0L
    private var lastPlayWhenReady: Boolean = true
    private var retriedForceHls: Boolean = false

    private var cachedVideoWidth = 0
    private var cachedVideoHeight = 0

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
        lastUrl = url
        lastHeaders = headers
        lastSpeed = speed.coerceIn(0.25f, 6f)
        lastStartPosMs = startPositionMs.coerceAtLeast(0L)
        lastPlayWhenReady = playWhenReady
        retriedForceHls = false
        prepareInternal(url, headers, forcedMimeType = inferMimeType(url))
    }

    private fun prepareInternal(
        url: String,
        headers: Map<String, String>?,
        forcedMimeType: String?,
    ) {
        releasePlayerOnly()
        preparedNotified = false
        lastBufferedPercent = -1
        cachedVideoWidth = 0
        cachedVideoHeight = 0

        val dataSourceFactory = VideoOkHttpDataSource.createDataSourceFactory(headers)
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
            )
            .setTsExtractorTimestampSearchBytes(TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES * 2)

        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
            .setLiveTargetOffsetMs(5_000L)

        val renderersFactory = DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            .setEnableDecoderFallback(true)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000, // minBufferMs
                60_000, // maxBufferMs
                1_500,  // bufferForPlaybackMs（首帧起播更快）
                3_000,  // bufferForPlaybackAfterRebufferMs
            )
            .build()

        val meter = DefaultBandwidthMeter.Builder(context).build()
        bandwidthMeter = meter

        val trackSelector = DefaultTrackSelector(context)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(context, renderersFactory)
            .setLooper(Looper.getMainLooper())
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setBandwidthMeter(meter)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, false) // 音频焦点由 VideoPlaybackBridge 统一管理
            .build()

        exoPlayer = player
        player.addListener(playerListener)
        currentSurface?.let { player.setVideoSurface(it) }
        if (lastSpeed != 1f) {
            player.playbackParameters = PlaybackParameters(lastSpeed)
        }

        val mediaItemBuilder = MediaItem.Builder().setUri(Uri.parse(url))
        if (!forcedMimeType.isNullOrBlank()) {
            mediaItemBuilder.setMimeType(forcedMimeType)
        }
        val mediaItem = mediaItemBuilder.build()

        if (lastStartPosMs > 0L) {
            player.setMediaItem(mediaItem, lastStartPosMs)
        } else {
            player.setMediaItem(mediaItem)
        }
        player.playWhenReady = lastPlayWhenReady
        player.prepare()
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = exoPlayer ?: return
            reportBufferedPercent(player)
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    listener?.onBufferingChanged(true)
                }
                Player.STATE_READY -> {
                    listener?.onBufferingChanged(false)
                    if (!preparedNotified) {
                        preparedNotified = true
                        val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                        listener?.onPrepared(dur)
                    }
                }
                Player.STATE_ENDED -> {
                    listener?.onBufferingChanged(false)
                    listener?.onPlayingChanged(false)
                    listener?.onCompleted()
                }
                Player.STATE_IDLE -> Unit
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            listener?.onPlayingChanged(isPlaying)
        }

        override fun onTracksChanged(tracks: Tracks) {
            listener?.onTracksChanged(getAudioTracks(), getSubtitleTracks())
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width <= 0 || videoSize.height <= 0) return
            val adjustedWidth = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt().coerceAtLeast(1)
            val adjustedHeight = videoSize.height
            cachedVideoWidth = adjustedWidth
            cachedVideoHeight = adjustedHeight
            listener?.onVideoSizeChanged(adjustedWidth, adjustedHeight, 0)
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                listener?.onSeekComplete()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val url = lastUrl
            val isParsingFailure = error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED

            // 伪装后缀/无后缀 HLS 流兜底：若尚未强制 HLS，自动以 APPLICATION_M3U8 重试一次
            if (isParsingFailure && !retriedForceHls && !url.isNullOrBlank() && inferMimeType(url) != MimeTypes.APPLICATION_M3U8) {
                retriedForceHls = true
                prepareInternal(url, lastHeaders, forcedMimeType = MimeTypes.APPLICATION_M3U8)
                return
            }

            val detail = buildReadableErrorMessage(error)
            val suggestFallback = isParsingFailure ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
            listener?.onError(error.errorCode, detail, suggestFallback)
        }
    }

    private fun reportBufferedPercent(player: ExoPlayer) {
        val pct = player.bufferedPercentage.coerceIn(0, 100)
        if (pct != lastBufferedPercent) {
            lastBufferedPercent = pct
            listener?.onBufferedPercentChanged(pct)
        }
    }

    override fun start() {
        exoPlayer?.let { player ->
            player.playWhenReady = true
            player.play()
        }
    }

    override fun pause() {
        exoPlayer?.let { player ->
            player.playWhenReady = false
            player.pause()
        }
    }

    override fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        exoPlayer?.seekTo(target)
    }

    override fun setSpeed(speed: Float) {
        val safeSpeed = speed.coerceIn(0.25f, 6f)
        lastSpeed = safeSpeed
        exoPlayer?.playbackParameters = PlaybackParameters(safeSpeed)
    }

    override fun setSurface(surface: Surface?) {
        currentSurface = surface
        exoPlayer?.setVideoSurface(surface)
    }

    override fun setVolume(volume: Float) {
        exoPlayer?.volume = volume.coerceIn(0f, 1f)
    }

    override fun getAudioTracks(): List<VideoTrackOption> =
        extractTracks(C.TRACK_TYPE_AUDIO, defaultPrefix = "音轨")

    override fun selectAudioTrack(trackId: String) {
        selectTrackInternal(C.TRACK_TYPE_AUDIO, trackId)
    }

    override fun getSubtitleTracks(): List<VideoTrackOption> =
        extractTracks(C.TRACK_TYPE_TEXT, defaultPrefix = "字幕")

    override fun selectSubtitleTrack(trackId: String?) {
        val player = exoPlayer ?: return
        val builder = player.trackSelectionParameters.buildUpon()
        if (trackId == null) {
            builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            player.trackSelectionParameters = builder.build()
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            player.trackSelectionParameters = builder.build()
            selectTrackInternal(C.TRACK_TYPE_TEXT, trackId)
        }
    }

    private fun extractTracks(trackType: Int, defaultPrefix: String): List<VideoTrackOption> {
        val player = exoPlayer ?: return emptyList()
        val result = mutableListOf<VideoTrackOption>()
        var seq = 1
        player.currentTracks.groups.forEachIndexed { groupIdx, group ->
            if (group.type != trackType) return@forEachIndexed
            for (trackIdx in 0 until group.length) {
                if (!group.isTrackSupported(trackIdx)) continue
                val format = group.getTrackFormat(trackIdx)
                val lang = format.language?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }
                val rawLabel = format.label?.takeIf { it.isNotBlank() }
                val label = when {
                    rawLabel != null && lang != null -> "$rawLabel ($lang)"
                    rawLabel != null -> rawLabel
                    lang != null -> "$defaultPrefix $seq ($lang)"
                    else -> "$defaultPrefix $seq"
                }
                result.add(
                    VideoTrackOption(
                        id = "$groupIdx:$trackIdx",
                        label = label,
                        language = lang,
                        selected = group.isTrackSelected(trackIdx),
                    )
                )
                seq++
            }
        }
        return result
    }

    private fun selectTrackInternal(trackType: Int, trackId: String) {
        val player = exoPlayer ?: return
        val parts = trackId.split(":")
        val groupIdx = parts.getOrNull(0)?.toIntOrNull() ?: return
        val trackIdx = parts.getOrNull(1)?.toIntOrNull() ?: return
        val group = player.currentTracks.groups.getOrNull(groupIdx) ?: return
        if (group.type != trackType || trackIdx !in 0 until group.length) return
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(trackType, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, listOf(trackIdx)))
            .build()
    }

    override val currentPosition: Long
        get() = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L

    override val duration: Long
        get() = exoPlayer?.duration?.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L

    override val bufferedPercentage: Int
        get() = exoPlayer?.bufferedPercentage?.coerceIn(0, 100) ?: 0

    override val isPlaying: Boolean
        get() = exoPlayer?.isPlaying == true

    override val videoWidth: Int
        get() = cachedVideoWidth

    override val videoHeight: Int
        get() = cachedVideoHeight

    override val estimatedBandwidthBps: Long
        get() = bandwidthMeter?.bitrateEstimate?.coerceAtLeast(0L) ?: 0L

    override fun release() {
        listener = null
        currentSurface = null
        releasePlayerOnly()
    }

    private fun releasePlayerOnly() {
        exoPlayer?.let { player ->
            runCatching {
                player.removeListener(playerListener)
                player.setVideoSurface(null)
                player.release()
            }
        }
        exoPlayer = null
        bandwidthMeter = null
    }

    companion object {
        internal fun inferMimeType(url: String): String? {
            val clean = url.substringBefore('?').substringBefore('#').lowercase()
            return when {
                clean.endsWith(".m3u8") || clean.endsWith(".m3u") -> MimeTypes.APPLICATION_M3U8
                clean.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
                clean.endsWith(".ism") || clean.endsWith(".isml") -> MimeTypes.APPLICATION_SS
                url.contains("m3u8", ignoreCase = true) && !clean.endsWith(".mp4") -> MimeTypes.APPLICATION_M3U8
                else -> null
            }
        }

        private fun buildReadableErrorMessage(error: PlaybackException): String {
            val codeName = error.errorCodeName
            val causeMsg = error.cause?.localizedMessage?.takeIf { it.isNotBlank() }
            return if (causeMsg != null) {
                "$codeName: $causeMsg"
            } else {
                "$codeName (${error.errorCode})"
            }
        }
    }
}
