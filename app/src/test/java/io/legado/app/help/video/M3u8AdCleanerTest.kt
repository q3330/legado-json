package io.legado.app.help.video

import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M3u8AdCleanerTest {

    @Test
    fun `removes discontinuity ad block from different host`() {
        val raw = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:6
            #EXTINF:5.0,
            https://cdn.main.com/ep1/001.ts
            #EXTINF:5.0,
            https://cdn.main.com/ep1/002.ts
            #EXTINF:5.0,
            https://cdn.main.com/ep1/003.ts
            #EXT-X-DISCONTINUITY
            #EXTINF:4.0,
            https://ad.thirdparty.net/promo/ad1.ts
            #EXTINF:4.0,
            https://ad.thirdparty.net/promo/ad2.ts
            #EXT-X-DISCONTINUITY
            #EXTINF:5.0,
            https://cdn.main.com/ep1/004.ts
            #EXTINF:5.0,
            https://cdn.main.com/ep1/005.ts
            #EXTINF:5.0,
            https://cdn.main.com/ep1/006.ts
            #EXT-X-ENDLIST
        """.trimIndent()

        val result = M3u8AdCleaner.clean(raw, "https://cdn.main.com/ep1/index.m3u8")
        assertEquals(2, result.removedSegments)
        assertFalse(result.content.contains("ad.thirdparty.net"))
        assertTrue(result.content.contains("001.ts"))
        assertTrue(result.content.contains("006.ts"))
    }

    @Test
    fun `keeps master playlist untouched`() {
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=1280000,RESOLUTION=1280x720
            720p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2560000,RESOLUTION=1920x1080
            1080p/index.m3u8
        """.trimIndent()

        val result = M3u8AdCleaner.clean(master)
        assertEquals(0, result.removedSegments)
        assertEquals(master, result.content)
    }

    @Test
    fun `infers mime types and sanitizes headers`() {
        assertEquals(MimeTypes.APPLICATION_M3U8, Media3VideoEngine.inferMimeType("https://example.com/live/index.m3u8?token=1"))
        assertEquals(MimeTypes.APPLICATION_MPD, Media3VideoEngine.inferMimeType("https://example.com/video.mpd"))
        assertNull(Media3VideoEngine.inferMimeType("https://example.com/video.mp4"))

        val (ua, cleaned) = VideoOkHttpDataSource.sanitizeHeaders(
            mapOf(
                " User-Agent " to " Chrome/120 ",
                "Referer" to "https://site.com/",
                "Empty" to "   ",
            )
        )
        assertEquals("Chrome/120", ua)
        assertEquals(2, cleaned.size)
        assertEquals("https://site.com/", cleaned["Referer"])
    }
}
