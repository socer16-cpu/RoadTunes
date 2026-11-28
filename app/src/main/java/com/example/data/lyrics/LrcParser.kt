package com.example.data.lyrics

import com.example.model.LyricLine
import com.example.model.LyricsSource
import com.example.model.TrackLyrics

object LrcParser {

    private val timestampRegex = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val offsetRegex = Regex("""^\[offset\s*:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)
    private val metadataTagRegex = Regex("""^\[[a-zA-Z]{1,10}\s*:.*]$""")
    private val inlineWordTimestampRegex = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")

    /**
     * Parses LRC (standard or enhanced) or plain text lyrics into a [TrackLyrics] structure.
     * Returns null if the input contains no usable lyric lines.
     */
    fun parse(
        trackUri: String,
        rawText: String,
        source: LyricsSource,
        sourceDetail: String? = null
    ): TrackLyrics? {
        val cleaned = rawText.removePrefix("\uFEFF").replace("\r\n", "\n").replace("\r", "\n")
        if (cleaned.isBlank()) return null

        val rawLines = cleaned.split("\n")
        var tagOffsetMs = 0L
        val timedEntries = mutableListOf<Pair<Long, String>>()

        for (rawLine in rawLines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue

            val offsetMatch = offsetRegex.matchEntire(trimmed)
            if (offsetMatch != null) {
                tagOffsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
                continue
            }

            val matches = timestampRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) {
                // Skip pure metadata header tags like [ti:...], [ar:...], [al:...], [by:...]
                continue
            }

            // Extract text after stripping all bracketed timestamps and inline enhanced <mm:ss.xx> tags
            val lyricText = trimmed
                .replace(timestampRegex, "")
                .replace(inlineWordTimestampRegex, "")
                .replace(Regex("""\s+"""), " ")
                .trim()

            for (match in matches) {
                val minutes = match.groupValues[1].toLongOrNull() ?: continue
                val seconds = match.groupValues[2].toLongOrNull() ?: continue
                val fractionStr = match.groupValues[3]
                val fractionMs = when (fractionStr.length) {
                    0 -> 0L
                    1 -> (fractionStr.toLongOrNull() ?: 0L) * 100L
                    2 -> (fractionStr.toLongOrNull() ?: 0L) * 10L
                    else -> (fractionStr.take(3).toLongOrNull() ?: 0L)
                }
                val rawTimeMs = (minutes * 60_000L) + (seconds * 1_000L) + fractionMs
                // Standard LRC offset convention: positive [offset:] shifts timestamps earlier
                val adjustedTimeMs = (rawTimeMs - tagOffsetMs).coerceAtLeast(0L)
                timedEntries.add(adjustedTimeMs to lyricText)
            }
        }

        if (timedEntries.isNotEmpty()) {
            val sorted = timedEntries.sortedBy { it.first }
            val normalizedLines = normalizeTimedLines(sorted)
            if (normalizedLines.isNotEmpty()) {
                return TrackLyrics(
                    trackUri = trackUri,
                    lines = normalizedLines,
                    isSynced = true,
                    source = source,
                    rawText = cleaned,
                    sourceDetail = sourceDetail
                )
            }
        }

        // Fallback: treat as plain unsynced lyrics (filtering out LRC header tags if any)
        val plainLines = rawLines
            .map { it.trim() }
            .filter { it.isNotEmpty() && !metadataTagRegex.matches(it) }
            .map { LyricLine(timestampMs = -1L, text = it) }

        if (plainLines.isEmpty()) return null

        val resolvedSource = if (source == LyricsSource.ONLINE_SYNCED) {
            LyricsSource.ONLINE_PLAIN
        } else {
            source
        }

        return TrackLyrics(
            trackUri = trackUri,
            lines = plainLines,
            isSynced = false,
            source = resolvedSource,
            rawText = cleaned,
            sourceDetail = sourceDetail
        )
    }

    /**
     * Trims leading/trailing empty timestamp markers and collapses internal empty markers
     * into a single subtle instrumental cue ("♪") so playback doesn't stick on the previous lyric
     * during long instrumental breaks.
     */
    private fun normalizeTimedLines(sorted: List<Pair<Long, String>>): List<LyricLine> {
        val firstTextIndex = sorted.indexOfFirst { it.second.isNotEmpty() }
        if (firstTextIndex == -1) return emptyList()
        val lastTextIndex = sorted.indexOfLast { it.second.isNotEmpty() }

        val result = mutableListOf<LyricLine>()
        var previousWasBreak = false

        for (i in firstTextIndex..lastTextIndex) {
            val (timeMs, text) = sorted[i]
            if (text.isEmpty()) {
                if (!previousWasBreak) {
                    result.add(LyricLine(timestampMs = timeMs, text = "♪"))
                    previousWasBreak = true
                }
            } else {
                // Merge duplicate exact timestamps with same text
                val last = result.lastOrNull()
                if (last != null && last.timestampMs == timeMs && last.text == text) {
                    continue
                }
                result.add(LyricLine(timestampMs = timeMs, text = text))
                previousWasBreak = false
            }
        }
        return result
    }

    /**
     * Finds the index of the active lyric line for [positionMs] with optional user [offsetMs].
     * Positive [offsetMs] makes lyrics advance earlier; negative delays them.
     * Returns -1 if lyrics are empty, unsynced, or playback hasn't reached the first line yet.
     */
    fun findActiveLineIndex(
        lines: List<LyricLine>,
        positionMs: Long,
        offsetMs: Long = 0L
    ): Int {
        if (lines.isEmpty()) return -1
        if (lines.first().timestampMs < 0L) return -1

        val effectivePos = positionMs + offsetMs
        if (effectivePos < lines.first().timestampMs) return -1

        var low = 0
        var high = lines.lastIndex
        var active = 0

        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timestampMs <= effectivePos) {
                active = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return active
    }
}
