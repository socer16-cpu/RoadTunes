package com.example

import com.example.data.lyrics.LrcParser
import com.example.model.LyricsSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun parsesStandardAndEnhancedTimestampsChronologically() {
        val raw = """
            [ti:Highway Star]
            [ar:RoadTunes Band]
            [al:Night Drive]
            [00:05.50]Starting up the engine
            [00:12.125]<00:12.125>Cruising <00:13.000>down the coast
            [00:08]Lights on the horizon
            [00:15.4]Feeling the bass
            [00:18:25]Midnight road ahead
        """.trimIndent()

        val parsed = LrcParser.parse("content://audio/1", raw, LyricsSource.LOCAL_LRC)
        assertNotNull(parsed)
        parsed!!
        assertTrue(parsed.isSynced)
        assertEquals(LyricsSource.LOCAL_LRC, parsed.source)
        assertEquals(5, parsed.lines.size)

        assertEquals(5_500L, parsed.lines[0].timestampMs)
        assertEquals("Starting up the engine", parsed.lines[0].text)

        assertEquals(8_000L, parsed.lines[1].timestampMs)
        assertEquals("Lights on the horizon", parsed.lines[1].text)

        assertEquals(12_125L, parsed.lines[2].timestampMs)
        assertEquals("Cruising down the coast", parsed.lines[2].text)

        assertEquals(15_400L, parsed.lines[3].timestampMs)
        assertEquals("Feeling the bass", parsed.lines[3].text)

        assertEquals(18_250L, parsed.lines[4].timestampMs)
        assertEquals("Midnight road ahead", parsed.lines[4].text)
    }

    @Test
    fun expandsMultiTimestampLinesAndAppliesOffsetTag() {
        val raw = "\uFEFF" + """
            [offset:500]
            [00:00.20]Intro line
            [00:10.00][01:05.50]Repeated chorus line
            [00:30.00]Verse two
        """.trimIndent()

        val parsed = LrcParser.parse("content://audio/2", raw, LyricsSource.ONLINE_SYNCED)
        assertNotNull(parsed)
        parsed!!
        assertTrue(parsed.isSynced)
        assertEquals(4, parsed.lines.size)

        // 200ms - 500ms clamps cleanly to 0ms
        assertEquals(0L, parsed.lines[0].timestampMs)
        assertEquals("Intro line", parsed.lines[0].text)

        assertEquals(9_500L, parsed.lines[1].timestampMs)
        assertEquals("Repeated chorus line", parsed.lines[1].text)

        assertEquals(29_500L, parsed.lines[2].timestampMs)
        assertEquals("Verse two", parsed.lines[2].text)

        assertEquals(65_000L, parsed.lines[3].timestampMs)
        assertEquals("Repeated chorus line", parsed.lines[3].text)
    }

    @Test
    fun normalizesInstrumentalBreaksAndSkipsLeadingTrailingEmpties() {
        val raw = """
            [00:01.00]
            [00:05.00]First verse
            [00:10.00]
            [00:12.00]
            [00:20.00]Second verse
            [00:25.00]
        """.trimIndent()

        val parsed = LrcParser.parse("content://audio/3", raw, LyricsSource.LOCAL_LRC)
        assertNotNull(parsed)
        parsed!!
        assertEquals(3, parsed.lines.size)
        assertEquals("First verse", parsed.lines[0].text)
        assertEquals("♪", parsed.lines[1].text)
        assertEquals(10_000L, parsed.lines[1].timestampMs)
        assertEquals("Second verse", parsed.lines[2].text)
    }

    @Test
    fun findActiveLineIndexTracksPlaybackAndUserSyncOffset() {
        val raw = """
            [00:10.00]Line one
            [00:20.00]Line two
            [00:35.50]Line three
        """.trimIndent()

        val lines = LrcParser.parse("content://audio/4", raw, LyricsSource.LOCAL_LRC)!!.lines

        assertEquals(-1, LrcParser.findActiveLineIndex(lines, 5_000L))
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 10_000L))
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 19_999L))
        assertEquals(1, LrcParser.findActiveLineIndex(lines, 20_000L))
        assertEquals(2, LrcParser.findActiveLineIndex(lines, 90_000L))

        // Positive user offset (+1000ms) advances lyrics 1s earlier
        assertEquals(1, LrcParser.findActiveLineIndex(lines, 19_200L, offsetMs = 1_000L))
        // Negative user offset (-1000ms) delays lyrics by 1s
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 20_500L, offsetMs = -1_000L))
    }

    @Test
    fun fallsBackToPlainUnsyncedLyricsWhenNoTimestampsExist() {
        val raw = """
            [ti:Acoustic Track]
            First plain line
            Second plain line
        """.trimIndent()

        val parsed = LrcParser.parse("content://audio/5", raw, LyricsSource.ONLINE_SYNCED)
        assertNotNull(parsed)
        parsed!!
        assertFalse(parsed.isSynced)
        assertEquals(LyricsSource.ONLINE_PLAIN, parsed.source)
        assertEquals(2, parsed.lines.size)
        assertEquals("First plain line", parsed.lines[0].text)
        assertEquals(-1, LrcParser.findActiveLineIndex(parsed.lines, 15_000L))
    }

    @Test
    fun returnsNullForBlankInput() {
        assertNull(LrcParser.parse("content://audio/6", "   \n  ", LyricsSource.LOCAL_LRC))
    }
}
