package io.legado.app.help.video

import android.view.Surface

/**
 * 播放内核类型：主内核 Media3，兜底内核精简 arm64 IJKPlayer（含 FFmpeg 软解）。
 */
enum class VideoEngineType(val label: String) {
    EXO("Media3"),
    IJK("IJKPlayer");

    fun other(): VideoEngineType = if (this == EXO) IJK else EXO

    companion object {
        fun fromName(name: String?): VideoEngineType =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: EXO
    }
}

/**
 * 音轨 / 字幕轨选项模型。
 */
data class VideoTrackOption(
    val id: String,
    val label: String,
    val language: String? = null,
    val selected: Boolean = false,
)

/**
 * 统一视频播放内核抽象，隔离 Media3 / IJKPlayer 等底层实现差异。
 */
interface VideoPlayerEngine {

    val engineType: VideoEngineType

    interface Listener {
        fun onPrepared(durationMs: Long)
        fun onVideoSizeChanged(width: Int, height: Int, rotation: Int)
        fun onBufferingChanged(buffering: Boolean)
        fun onBufferedPercentChanged(percent: Int)
        fun onPlayingChanged(playing: Boolean)
        fun onTracksChanged(audioTracks: List<VideoTrackOption>, subtitleTracks: List<VideoTrackOption>) {}
        fun onCompleted()
        fun onSeekComplete()
        fun onError(code: Int, message: String, suggestFallback: Boolean)
    }

    fun setListener(listener: Listener?)

    fun prepare(
        url: String,
        headers: Map<String, String>?,
        speed: Float = 1f,
        startPositionMs: Long = 0L,
        playWhenReady: Boolean = true,
    )

    fun start()

    fun pause()

    fun seekTo(positionMs: Long)

    fun setSpeed(speed: Float)

    fun setSurface(surface: Surface?)

    fun setVolume(volume: Float)

    fun getAudioTracks(): List<VideoTrackOption> = emptyList()

    fun selectAudioTrack(trackId: String) {}

    fun getSubtitleTracks(): List<VideoTrackOption> = emptyList()

    fun selectSubtitleTrack(trackId: String?) {}

    val currentPosition: Long
    val duration: Long
    val bufferedPercentage: Int
    val isPlaying: Boolean
    val videoWidth: Int
    val videoHeight: Int
    val estimatedBandwidthBps: Long

    fun release()
}
