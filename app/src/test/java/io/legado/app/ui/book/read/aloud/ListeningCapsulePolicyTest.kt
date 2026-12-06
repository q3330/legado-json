package io.legado.app.ui.book.read.aloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningCapsulePolicyTest {

    @Test
    fun aHomeWidgetSuppressesOnlyTheMainCapsuleWithoutChangingOtherHostRules() {
        assertFalse(ListeningCapsulePolicy.shouldAttach(
            ListeningCapsuleHost.MAIN, showOnMain = true, suppressOnMain = true,
        ))
        assertTrue(ListeningCapsulePolicy.shouldAttach(
            ListeningCapsuleHost.MAIN, showOnMain = true, suppressOnMain = false,
        ))
        assertFalse(ListeningCapsulePolicy.shouldAttach(
            ListeningCapsuleHost.MAIN, showOnMain = false, suppressOnMain = false,
        ))
        assertTrue(ListeningCapsulePolicy.shouldAttach(
            ListeningCapsuleHost.READER, showOnMain = false, suppressOnMain = true,
        ))
        assertFalse(ListeningCapsulePolicy.shouldAttach(
            ListeningCapsuleHost.OTHER, showOnMain = true, suppressOnMain = false,
        ))
    }

    @Test
    fun globalToggleControlsAudioAndOtherPagesWhileMainReadAloudStaysIndependent() {
        assertTrue(
            ListeningCapsulePolicy.shouldAttach(
                ListeningCapsuleHost.READER,
                showOnMain = false,
                showGlobalCapsule = false,
            )
        )
        assertFalse(
            ListeningCapsulePolicy.shouldAttach(
                ListeningCapsuleHost.MAIN,
                showOnMain = false,
                showGlobalCapsule = true,
                readAloudRunning = true,
            )
        )
        assertTrue(
            ListeningCapsulePolicy.shouldAttach(
                ListeningCapsuleHost.MAIN,
                showOnMain = true,
                showGlobalCapsule = false,
                readAloudRunning = true,
            )
        )
        assertTrue(
            ListeningCapsulePolicy.shouldAttach(
                ListeningCapsuleHost.OTHER,
                showOnMain = false,
                showGlobalCapsule = true,
                readAloudRunning = true,
            )
        )
        assertFalse(
            ListeningCapsulePolicy.shouldAttach(
                ListeningCapsuleHost.OTHER,
                showOnMain = true,
                showGlobalCapsule = false,
                readAloudRunning = true,
                audioRunning = true,
            )
        )
        assertTrue(
            ListeningCapsulePolicy.shouldAttach(
                ListeningCapsuleHost.OTHER,
                showOnMain = false,
                showGlobalCapsule = true,
                audioRunning = true,
            )
        )
        assertTrue(
            ListeningCapsulePolicy.shouldAttach(
                ListeningCapsuleHost.MAIN,
                showOnMain = false,
                showGlobalCapsule = true,
                audioRunning = true,
            )
        )
        assertFalse(
            ListeningCapsulePolicy.shouldAttach(
                ListeningCapsuleHost.MAIN,
                showOnMain = false,
                showGlobalCapsule = false,
                audioRunning = true,
            )
        )
        assertFalse(
            ListeningCapsulePolicy.shouldAttach(
                ListeningCapsuleHost.AUDIO_PLAYER,
                showOnMain = true,
                showGlobalCapsule = true,
                readAloudRunning = true,
                audioRunning = true,
            )
        )
        assertFalse(
            ListeningCapsulePolicy.shouldAttach(
                ListeningCapsuleHost.READ_ALOUD_PLAYER,
                showOnMain = true,
                showGlobalCapsule = true,
                readAloudRunning = true,
                audioRunning = true,
            )
        )
    }

    @Test
    fun readerAndOtherPagesRespectGlobalToggleAndMainRespectsShowOnMain() {
        assertEquals(
            ListeningPlayback.AUDIO,
            resolve(
                host = ListeningCapsuleHost.READER,
                readAloudRunning = false,
                audioRunning = true,
                audioPlaying = true,
                showGlobalCapsule = true,
            )
        )
        assertNull(
            resolve(
                host = ListeningCapsuleHost.READER,
                readAloudRunning = false,
                audioRunning = true,
                audioPlaying = true,
                showGlobalCapsule = false,
            )
        )
        assertEquals(
            ListeningPlayback.READ_ALOUD,
            resolve(
                host = ListeningCapsuleHost.READER,
                readAloudRunning = true,
                readAloudPlaying = true,
                audioRunning = true,
                audioPlaying = true,
                showGlobalCapsule = true,
            )
        )
        assertEquals(
            ListeningPlayback.READ_ALOUD,
            resolve(
                host = ListeningCapsuleHost.OTHER,
                readAloudRunning = true,
                readAloudPlaying = true,
                audioRunning = false,
                showGlobalCapsule = true,
            )
        )
        assertNull(
            resolve(
                host = ListeningCapsuleHost.OTHER,
                readAloudRunning = true,
                readAloudPlaying = true,
                audioRunning = true,
                audioPlaying = true,
                showGlobalCapsule = false,
            )
        )
        assertNull(
            resolve(
                host = ListeningCapsuleHost.MAIN,
                readAloudRunning = true,
                readAloudPlaying = true,
                showOnMain = false,
                showGlobalCapsule = true,
            )
        )
        assertEquals(
            ListeningPlayback.READ_ALOUD,
            resolve(
                host = ListeningCapsuleHost.MAIN,
                readAloudRunning = true,
                readAloudPlaying = true,
                showOnMain = true,
                showGlobalCapsule = false,
            )
        )
        assertEquals(
            ListeningPlayback.AUDIO,
            resolve(
                host = ListeningCapsuleHost.MAIN,
                readAloudRunning = true,
                readAloudPlaying = true,
                audioRunning = true,
                audioPlaying = false,
                showOnMain = false,
                showGlobalCapsule = true,
            )
        )
        assertNull(
            resolve(
                host = ListeningCapsuleHost.AUDIO_PLAYER,
                audioRunning = true,
                audioPlaying = true,
            )
        )
        assertNull(
            resolve(
                host = ListeningCapsuleHost.READ_ALOUD_PLAYER,
                readAloudRunning = true,
                readAloudPlaying = true,
            )
        )
    }

    @Test
    fun mainPageUsesTheActuallyPlayingSessionBeforeAStalePreference() {
        assertEquals(
            ListeningPlayback.AUDIO,
            resolve(
                readAloudRunning = true,
                audioRunning = true,
                audioPlaying = true,
                preferred = ListeningPlayback.READ_ALOUD,
            )
        )
        assertEquals(
            ListeningPlayback.READ_ALOUD,
            resolve(
                readAloudRunning = true,
                readAloudPlaying = true,
                audioRunning = true,
                preferred = ListeningPlayback.AUDIO,
            )
        )
        assertEquals(
            ListeningPlayback.READ_ALOUD,
            resolve(
                readAloudRunning = true,
                audioPlaying = true,
            )
        )
    }

    @Test
    fun mainPageFallsBackToTheRemainingOrPreferredPausedSession() {
        assertEquals(
            ListeningPlayback.AUDIO,
            resolve(
                readAloudRunning = true,
                audioRunning = true,
                preferred = ListeningPlayback.AUDIO,
            )
        )
        assertEquals(
            ListeningPlayback.AUDIO,
            resolve(audioRunning = true)
        )
        assertEquals(
            ListeningPlayback.READ_ALOUD,
            resolve(readAloudRunning = true)
        )
        assertNull(resolve())
    }

    private fun resolve(
        host: ListeningCapsuleHost = ListeningCapsuleHost.MAIN,
        readAloudRunning: Boolean = false,
        readAloudPlaying: Boolean = false,
        audioRunning: Boolean = false,
        audioPlaying: Boolean = false,
        preferred: ListeningPlayback? = null,
        showOnMain: Boolean = true,
        suppressOnMain: Boolean = false,
        showGlobalCapsule: Boolean = true,
    ): ListeningPlayback? {
        return ListeningCapsulePolicy.resolvePlayback(
            host = host,
            readAloudRunning = readAloudRunning,
            readAloudPlaying = readAloudPlaying,
            audioRunning = audioRunning,
            audioPlaying = audioPlaying,
            preferred = preferred,
            showOnMain = showOnMain,
            suppressOnMain = suppressOnMain,
            showGlobalCapsule = showGlobalCapsule,
        )
    }
}
