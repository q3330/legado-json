package io.legado.app.help.video

import java.net.URI

/**
 * 借鉴 TVBox（FongMi/TV）的 M3U8 文本流清洗逻辑：
 * 1. 过滤第三方影视资源站通过 `#EXT-X-DISCONTINUITY` 插入的独立短广告切片段；
 * 2. 过滤路径含明显广告特征的切片条目；
 * 3. 保守兜底：遇到 Master Playlist（`#EXT-X-STREAM-INF`）或清洗后有效切片比例过低时原样返回，避免误杀正片。
 */
object M3u8AdCleaner {

    private val adKeywordRegex = Regex(
        """(?i)(/adjump/|/ad_ts/|/advert/|/ads?/|guanggao|ad_segment|_ad_\d+\.ts|macao|bet\d+)"""
    )

    private const val MAX_AD_BLOCK_SEGMENTS = 12
    private const val MAX_AD_BLOCK_DURATION_SEC = 35.0

    data class CleanResult(
        val content: String,
        val removedSegments: Int,
    )

    fun clean(rawPlaylist: String, playlistUrl: String? = null): CleanResult {
        if (!rawPlaylist.contains("#EXTM3U")) {
            return CleanResult(rawPlaylist, 0)
        }
        // 多码率 Master Playlist 直接放行，只清洗具体分片 Media Playlist
        if (rawPlaylist.contains("#EXT-X-STREAM-INF")) {
            return CleanResult(rawPlaylist, 0)
        }

        val lines = rawPlaylist.lines()
        val headerLines = mutableListOf<String>()
        val footerLines = mutableListOf<String>()
        val blocks = mutableListOf<DiscontinuityBlock>()

        var currentBlockLines = mutableListOf<String>()
        var currentBlockSegments = mutableListOf<SegmentInfo>()
        var inBody = false
        var pendingDuration = 0.0
        var pendingKeyOrMeta = mutableListOf<String>()
        var hasDiscontinuityBeforeBlock = false

        fun flushBlock() {
            if (currentBlockLines.isNotEmpty() || currentBlockSegments.isNotEmpty()) {
                blocks.add(
                    DiscontinuityBlock(
                        hasLeadingDiscontinuity = hasDiscontinuityBeforeBlock,
                        lines = currentBlockLines,
                        segments = currentBlockSegments,
                    )
                )
            }
            currentBlockLines = mutableListOf()
            currentBlockSegments = mutableListOf()
        }

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue

            if (!inBody) {
                if (trimmed.startsWith("#EXTINF:") ||
                    trimmed.startsWith("#EXT-X-DISCONTINUITY") ||
                    trimmed.startsWith("#EXT-X-KEY:")
                ) {
                    inBody = true
                } else {
                    headerLines.add(rawLine)
                    continue
                }
            }

            if (trimmed.startsWith("#EXT-X-ENDLIST")) {
                flushBlock()
                footerLines.add(rawLine)
                continue
            }

            if (trimmed == "#EXT-X-DISCONTINUITY") {
                flushBlock()
                hasDiscontinuityBeforeBlock = true
                continue
            }

            if (trimmed.startsWith("#EXTINF:")) {
                pendingDuration = parseExtInfDuration(trimmed)
                pendingKeyOrMeta.add(rawLine)
            } else if (trimmed.startsWith("#")) {
                pendingKeyOrMeta.add(rawLine)
            } else {
                // 这是一条切片 URI
                val segmentLines = pendingKeyOrMeta.toList() + rawLine
                currentBlockLines.addAll(segmentLines)
                currentBlockSegments.add(
                    SegmentInfo(
                        uri = trimmed,
                        durationSec = pendingDuration,
                        lines = segmentLines,
                        hostOrDirKey = extractHostDirKey(trimmed, playlistUrl),
                    )
                )
                pendingDuration = 0.0
                pendingKeyOrMeta = mutableListOf()
            }
        }
        if (pendingKeyOrMeta.isNotEmpty()) {
            currentBlockLines.addAll(pendingKeyOrMeta)
        }
        flushBlock()

        val totalSegments = blocks.sumOf { it.segments.size }
        if (totalSegments == 0) {
            return CleanResult(rawPlaylist, 0)
        }

        // 统计主正片的域名/目录特征（占比最高者视为主流）
        val dominantKey = blocks.asSequence()
            .flatMap { it.segments.asSequence() }
            .groupingBy { it.hostOrDirKey }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key

        var removedCount = 0
        val keptBlocks = mutableListOf<DiscontinuityBlock>()

        for ((index, block) in blocks.withIndex()) {
            val segCount = block.segments.size
            val blockDuration = block.segments.sumOf { it.durationSec }

            // 规则 1：被 DISCONTINUITY 切出来的短片段，且路径前缀/域名与正片主流不同，高度疑似插播广告
            val isDiscontinuityAdBlock = blocks.size >= 2 &&
                block.hasLeadingDiscontinuity &&
                segCount in 1..MAX_AD_BLOCK_SEGMENTS &&
                blockDuration in 0.1..MAX_AD_BLOCK_DURATION_SEC &&
                dominantKey != null &&
                block.segments.all { it.hostOrDirKey != dominantKey } &&
                // 首段若是片头且不是明显广告关键词，不轻易删除，只过滤中间或尾部的异源短插播
                index > 0

            if (isDiscontinuityAdBlock) {
                removedCount += segCount
                continue
            }

            // 规则 2：逐条过滤路径命中明显广告关键词的切片
            val filteredLines = mutableListOf<String>()
            var keptInBlock = 0
            for (seg in block.segments) {
                if (adKeywordRegex.containsMatchIn(seg.uri)) {
                    removedCount++
                } else {
                    filteredLines.addAll(seg.lines)
                    keptInBlock++
                }
            }
            if (keptInBlock > 0) {
                keptBlocks.add(
                    block.copy(
                        lines = filteredLines,
                    )
                )
            }
        }

        // 安全阀：如果没有删减，或者误删超过 40% 切片，直接原样返回
        if (removedCount == 0 || removedCount * 100 / totalSegments > 40) {
            return CleanResult(rawPlaylist, 0)
        }

        val out = buildString {
            headerLines.forEach { appendLine(it) }
            keptBlocks.forEachIndexed { idx, block ->
                if (idx > 0 && block.hasLeadingDiscontinuity) {
                    appendLine("#EXT-X-DISCONTINUITY")
                }
                block.lines.forEach { appendLine(it) }
            }
            footerLines.forEach { appendLine(it) }
        }
        return CleanResult(out, removedCount)
    }

    private fun parseExtInfDuration(line: String): Double {
        val raw = line.substringAfter("#EXTINF:").substringBefore(",").trim()
        return raw.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    }

    private fun extractHostDirKey(segmentUri: String, baseUrl: String?): String {
        val resolved = runCatching {
            if (segmentUri.startsWith("http://", true) || segmentUri.startsWith("https://", true)) {
                URI(segmentUri)
            } else if (!baseUrl.isNullOrBlank()) {
                URI(baseUrl).resolve(segmentUri)
            } else {
                null
            }
        }.getOrNull()

        if (resolved != null) {
            val host = resolved.host.orEmpty().lowercase()
            val path = resolved.path.orEmpty()
            val parentDir = path.substringBeforeLast('/', "")
            return "$host$parentDir"
        }
        return segmentUri.substringBeforeLast('/', "")
    }

    private data class SegmentInfo(
        val uri: String,
        val durationSec: Double,
        val lines: List<String>,
        val hostOrDirKey: String,
    )

    private data class DiscontinuityBlock(
        val hasLeadingDiscontinuity: Boolean,
        val lines: List<String>,
        val segments: List<SegmentInfo>,
    )
}
