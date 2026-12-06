package io.legado.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadAloudRelayoutPolicyTest {

    @Test
    fun sameBookSameChapterRelayoutSwapsSeamlesslyWhenParagraphTextUnchanged() {
        assertEquals(
            ReadAloudRelayoutAction.SEAMLESS_SWAP,
            ReadAloudRelayoutPolicy.decide(
                serviceRunning = true,
                activeBookUrl = "book://1",
                activeChapterIndex = 12,
                loadedBookUrl = "book://1",
                loadedChapterIndex = 12,
                readAloudByPage = false,
                contentUnchanged = true,
            ),
        )
    }

    @Test
    fun readByPageOrModifiedContentRebuildsPreservingExactPosition() {
        assertEquals(
            ReadAloudRelayoutAction.REBUILD_PRESERVING_POSITION,
            ReadAloudRelayoutPolicy.decide(
                serviceRunning = true,
                activeBookUrl = "book://1",
                activeChapterIndex = 12,
                loadedBookUrl = "book://1",
                loadedChapterIndex = 12,
                readAloudByPage = true,
                contentUnchanged = true,
            ),
        )
        assertEquals(
            ReadAloudRelayoutAction.REBUILD_PRESERVING_POSITION,
            ReadAloudRelayoutPolicy.decide(
                serviceRunning = true,
                activeBookUrl = "book://1",
                activeChapterIndex = 12,
                loadedBookUrl = "book://1",
                loadedChapterIndex = 12,
                readAloudByPage = false,
                contentUnchanged = false,
            ),
        )
    }

    @Test
    fun differentBookChapterOrStoppedServiceUsesDefaultBehavior() {
        assertEquals(
            ReadAloudRelayoutAction.DEFAULT,
            ReadAloudRelayoutPolicy.decide(
                serviceRunning = false,
                activeBookUrl = "book://1",
                activeChapterIndex = 12,
                loadedBookUrl = "book://1",
                loadedChapterIndex = 12,
                readAloudByPage = false,
                contentUnchanged = true,
            ),
        )
        assertEquals(
            ReadAloudRelayoutAction.DEFAULT,
            ReadAloudRelayoutPolicy.decide(
                serviceRunning = true,
                activeBookUrl = "book://1",
                activeChapterIndex = 12,
                loadedBookUrl = "book://1",
                loadedChapterIndex = 13,
                readAloudByPage = false,
                contentUnchanged = true,
            ),
        )
        assertEquals(
            ReadAloudRelayoutAction.DEFAULT,
            ReadAloudRelayoutPolicy.decide(
                serviceRunning = true,
                activeBookUrl = "book://1",
                activeChapterIndex = 12,
                loadedBookUrl = "book://2",
                loadedChapterIndex = 12,
                readAloudByPage = false,
                contentUnchanged = true,
            ),
        )
    }

    @Test
    fun upDataPreservesLiveProgressOnlyForTheActivelyReadBook() {
        assertTrue(
            ReadAloudRelayoutPolicy.shouldPreserveLiveProgressOnUpData(
                serviceRunning = true,
                activeBookUrl = "book://1",
                incomingBookUrl = "book://1",
            ),
        )
        assertFalse(
            ReadAloudRelayoutPolicy.shouldPreserveLiveProgressOnUpData(
                serviceRunning = false,
                activeBookUrl = "book://1",
                incomingBookUrl = "book://1",
            ),
        )
        assertFalse(
            ReadAloudRelayoutPolicy.shouldPreserveLiveProgressOnUpData(
                serviceRunning = true,
                activeBookUrl = "book://1",
                incomingBookUrl = "book://2",
            ),
        )
    }
}
