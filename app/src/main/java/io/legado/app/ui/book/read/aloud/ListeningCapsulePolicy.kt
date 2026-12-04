package io.legado.app.ui.book.read.aloud

internal enum class ListeningCapsuleHost {
    READER,
    MAIN,
    AUDIO_PLAYER,
    OTHER,
}

internal enum class ListeningPlayback {
    READ_ALOUD,
    AUDIO,
}

internal object ListeningCapsulePolicy {

    fun shouldAttach(
        host: ListeningCapsuleHost,
        showOnMain: Boolean,
        suppressOnMain: Boolean = false,
        audioRunning: Boolean = false,
    ): Boolean {
        if (host == ListeningCapsuleHost.AUDIO_PLAYER) return false
        if (audioRunning) return true
        return host == ListeningCapsuleHost.READER ||
            host == ListeningCapsuleHost.MAIN && showOnMain && !suppressOnMain
    }

    fun resolvePlayback(
        host: ListeningCapsuleHost,
        readAloudRunning: Boolean,
        readAloudPlaying: Boolean,
        audioRunning: Boolean,
        audioPlaying: Boolean,
        preferred: ListeningPlayback?,
    ): ListeningPlayback? {
        if (host == ListeningCapsuleHost.AUDIO_PLAYER) return null
        if (host == ListeningCapsuleHost.OTHER) {
            return ListeningPlayback.AUDIO.takeIf { audioRunning }
        }
        if (host == ListeningCapsuleHost.READER) {
            return when {
                readAloudRunning && readAloudPlaying -> ListeningPlayback.READ_ALOUD
                audioRunning && audioPlaying -> ListeningPlayback.AUDIO
                readAloudRunning -> ListeningPlayback.READ_ALOUD
                audioRunning -> ListeningPlayback.AUDIO
                else -> null
            }
        }
        val readAloudIsPlaying = readAloudRunning && readAloudPlaying
        val audioIsPlaying = audioRunning && audioPlaying
        if (audioIsPlaying && !readAloudIsPlaying) return ListeningPlayback.AUDIO
        if (readAloudIsPlaying && !audioIsPlaying) return ListeningPlayback.READ_ALOUD
        if (preferred == ListeningPlayback.AUDIO && audioRunning) {
            return ListeningPlayback.AUDIO
        }
        if (preferred == ListeningPlayback.READ_ALOUD && readAloudRunning) {
            return ListeningPlayback.READ_ALOUD
        }
        return when {
            audioRunning -> ListeningPlayback.AUDIO
            readAloudRunning -> ListeningPlayback.READ_ALOUD
            else -> null
        }
    }
}
