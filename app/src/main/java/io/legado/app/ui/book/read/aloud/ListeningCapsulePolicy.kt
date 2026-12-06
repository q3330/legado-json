package io.legado.app.ui.book.read.aloud

internal enum class ListeningCapsuleHost {
    READER,
    MAIN,
    AUDIO_PLAYER,
    READ_ALOUD_PLAYER,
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
        showGlobalCapsule: Boolean = true,
        readAloudRunning: Boolean = false,
        audioRunning: Boolean = false,
    ): Boolean {
        return when (host) {
            ListeningCapsuleHost.AUDIO_PLAYER,
            ListeningCapsuleHost.READ_ALOUD_PLAYER -> false
            ListeningCapsuleHost.READER -> true
            ListeningCapsuleHost.MAIN -> {
                (showOnMain && !suppressOnMain) || (showGlobalCapsule && audioRunning)
            }
            ListeningCapsuleHost.OTHER -> {
                showGlobalCapsule && (audioRunning || readAloudRunning)
            }
        }
    }

    fun resolvePlayback(
        host: ListeningCapsuleHost,
        readAloudRunning: Boolean,
        readAloudPlaying: Boolean,
        audioRunning: Boolean,
        audioPlaying: Boolean,
        preferred: ListeningPlayback?,
        showOnMain: Boolean = true,
        suppressOnMain: Boolean = false,
        showGlobalCapsule: Boolean = true,
    ): ListeningPlayback? {
        if (host == ListeningCapsuleHost.AUDIO_PLAYER ||
            host == ListeningCapsuleHost.READ_ALOUD_PLAYER
        ) {
            return null
        }
        val allowReadAloud = when (host) {
            ListeningCapsuleHost.READER -> readAloudRunning
            ListeningCapsuleHost.MAIN -> readAloudRunning && showOnMain && !suppressOnMain
            ListeningCapsuleHost.OTHER -> readAloudRunning && showGlobalCapsule
            ListeningCapsuleHost.AUDIO_PLAYER,
            ListeningCapsuleHost.READ_ALOUD_PLAYER -> false
        }
        val allowAudio = audioRunning && showGlobalCapsule
        if (!allowReadAloud && !allowAudio) return null
        if (host == ListeningCapsuleHost.READER) {
            return when {
                allowReadAloud && readAloudPlaying -> ListeningPlayback.READ_ALOUD
                allowAudio && audioPlaying -> ListeningPlayback.AUDIO
                allowReadAloud -> ListeningPlayback.READ_ALOUD
                allowAudio -> ListeningPlayback.AUDIO
                else -> null
            }
        }
        val readAloudIsPlaying = allowReadAloud && readAloudPlaying
        val audioIsPlaying = allowAudio && audioPlaying
        if (audioIsPlaying && !readAloudIsPlaying) return ListeningPlayback.AUDIO
        if (readAloudIsPlaying && !audioIsPlaying) return ListeningPlayback.READ_ALOUD
        if (preferred == ListeningPlayback.AUDIO && allowAudio) {
            return ListeningPlayback.AUDIO
        }
        if (preferred == ListeningPlayback.READ_ALOUD && allowReadAloud) {
            return ListeningPlayback.READ_ALOUD
        }
        return when {
            allowAudio -> ListeningPlayback.AUDIO
            allowReadAloud -> ListeningPlayback.READ_ALOUD
            else -> null
        }
    }
}
