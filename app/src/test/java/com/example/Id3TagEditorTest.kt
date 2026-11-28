package com.example

import com.example.data.id3.Id3TagEditor
import com.example.data.id3.Id3TagUpdate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class Id3TagEditorTest {

    private val sampleMpegPayload = byteArrayOf(
        0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x64.toByte(),
        0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x88.toByte(),
        0x99.toByte(), 0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte()
    )

    private val sampleJpegBytes = byteArrayOf(
        0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(),
        0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01,
        0x01, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00,
        0xFF.toByte(), 0xD9.toByte()
    )

    private val secondJpegBytes = byteArrayOf(
        0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(),
        0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01,
        0x02, 0x03, 0x04, 0x05,
        0xFF.toByte(), 0xD9.toByte()
    )

    @Test
    fun embedsApicCoverArtIntoRawMp3AndPreservesAudioPayload() {
        assertFalse(Id3TagEditor.hasEmbeddedCoverArt(ByteArrayInputStream(sampleMpegPayload)))

        val output = ByteArrayOutputStream()
        Id3TagEditor.writeId3v23Tags(
            input = ByteArrayInputStream(sampleMpegPayload),
            output = output,
            update = Id3TagUpdate(
                artworkJpegBytes = sampleJpegBytes,
                title = "Highway Star",
                artist = "Deep Purple",
                album = "Machine Head"
            )
        )
        val taggedMp3 = output.toByteArray()

        // Verify ID3v2.3 header
        assertEquals('I'.code.toByte(), taggedMp3[0])
        assertEquals('D'.code.toByte(), taggedMp3[1])
        assertEquals('3'.code.toByte(), taggedMp3[2])
        assertEquals(3.toByte(), taggedMp3[3])

        // Verify cover art extraction matches written JPEG bytes exactly
        assertTrue(Id3TagEditor.hasEmbeddedCoverArt(ByteArrayInputStream(taggedMp3)))
        val extracted = Id3TagEditor.extractEmbeddedCoverArt(ByteArrayInputStream(taggedMp3))
        assertNotNull(extracted)
        assertArrayEquals(sampleJpegBytes, extracted)

        // Verify raw MPEG payload bytes at the tail are untouched
        val tail = taggedMp3.copyOfRange(taggedMp3.size - sampleMpegPayload.size, taggedMp3.size)
        assertArrayEquals(sampleMpegPayload, tail)
    }

    @Test
    fun updatesExistingId3v23TagPreservingUnrelatedFramesAndReplacingApic() {
        // Build an existing ID3v2.3 MP3 with TYER + old APIC
        val firstPass = ByteArrayOutputStream()
        val initialRaw = buildRawId3v23Mp3(
            frames = listOf(
                "TYER" to byteArrayOf(0x00, '1'.code.toByte(), '9'.code.toByte(), '7'.code.toByte(), '2'.code.toByte()),
                "TIT2" to byteArrayOf(0x00) + "Old Title".toByteArray(StandardCharsets.ISO_8859_1)
            ),
            audioPayload = sampleMpegPayload
        )
        Id3TagEditor.writeId3v23Tags(
            input = ByteArrayInputStream(initialRaw),
            output = firstPass,
            update = Id3TagUpdate(artworkJpegBytes = sampleJpegBytes)
        )

        // Now replace APIC with secondJpegBytes and update TIT2
        val secondPass = ByteArrayOutputStream()
        Id3TagEditor.writeId3v23Tags(
            input = ByteArrayInputStream(firstPass.toByteArray()),
            output = secondPass,
            update = Id3TagUpdate(
                artworkJpegBytes = secondJpegBytes,
                title = "Updated Title"
            )
        )

        val result = secondPass.toByteArray()
        val extracted = Id3TagEditor.extractEmbeddedCoverArt(ByteArrayInputStream(result))
        assertArrayEquals(secondJpegBytes, extracted)

        // Verify TYER frame was preserved in the tag bytes
        val asLatin1 = String(result, StandardCharsets.ISO_8859_1)
        assertTrue(asLatin1.contains("TYER"))
        assertTrue(asLatin1.contains("1972"))

        // Verify raw MPEG audio payload is still byte-identical
        val tail = result.copyOfRange(result.size - sampleMpegPayload.size, result.size)
        assertArrayEquals(sampleMpegPayload, tail)
    }

    @Test
    fun upgradesId3v24SyncsafeFramesToId3v23WhileAddingCoverArt() {
        val v24Mp3 = buildRawId3v24Mp3(
            frames = listOf(
                "TCON" to (byteArrayOf(0x03) + "Classic Rock".toByteArray(StandardCharsets.UTF_8))
            ),
            audioPayload = sampleMpegPayload
        )

        val output = ByteArrayOutputStream()
        Id3TagEditor.writeId3v23Tags(
            input = ByteArrayInputStream(v24Mp3),
            output = output,
            update = Id3TagUpdate(
                artworkJpegBytes = sampleJpegBytes,
                album = "Road Classics"
            )
        )

        val upgraded = output.toByteArray()
        assertEquals(3.toByte(), upgraded[3]) // upgraded to ID3v2.3
        assertArrayEquals(sampleJpegBytes, Id3TagEditor.extractEmbeddedCoverArt(ByteArrayInputStream(upgraded)))

        val tail = upgraded.copyOfRange(upgraded.size - sampleMpegPayload.size, upgraded.size)
        assertArrayEquals(sampleMpegPayload, tail)
    }

    private fun buildRawId3v23Mp3(frames: List<Pair<String, ByteArray>>, audioPayload: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        for ((id, payload) in frames) {
            body.write(id.toByteArray(StandardCharsets.ISO_8859_1))
            val len = payload.size
            body.write(byteArrayOf((len shr 24).toByte(), (len shr 16).toByte(), (len shr 8).toByte(), len.toByte()))
            body.write(byteArrayOf(0, 0))
            body.write(payload)
        }
        val bodyBytes = body.toByteArray()
        return buildId3Container(majorVersion = 3, bodyBytes = bodyBytes, audioPayload = audioPayload)
    }

    private fun buildRawId3v24Mp3(frames: List<Pair<String, ByteArray>>, audioPayload: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        for ((id, payload) in frames) {
            body.write(id.toByteArray(StandardCharsets.ISO_8859_1))
            val len = payload.size
            body.write(
                byteArrayOf(
                    ((len shr 21) and 0x7F).toByte(),
                    ((len shr 14) and 0x7F).toByte(),
                    ((len shr 7) and 0x7F).toByte(),
                    (len and 0x7F).toByte()
                )
            )
            body.write(byteArrayOf(0, 0))
            body.write(payload)
        }
        val bodyBytes = body.toByteArray()
        return buildId3Container(majorVersion = 4, bodyBytes = bodyBytes, audioPayload = audioPayload)
    }

    private fun buildId3Container(majorVersion: Int, bodyBytes: ByteArray, audioPayload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        val size = bodyBytes.size
        out.write(
            byteArrayOf(
                'I'.code.toByte(),
                'D'.code.toByte(),
                '3'.code.toByte(),
                majorVersion.toByte(),
                0,
                0,
                ((size shr 21) and 0x7F).toByte(),
                ((size shr 14) and 0x7F).toByte(),
                ((size shr 7) and 0x7F).toByte(),
                (size and 0x7F).toByte()
            )
        )
        out.write(bodyBytes)
        out.write(audioPayload)
        return out.toByteArray()
    }
}
