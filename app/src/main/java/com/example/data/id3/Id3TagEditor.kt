package com.example.data.id3

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets

data class Id3TagUpdate(
    val artworkJpegBytes: ByteArray? = null,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null
)

data class Id3Frame(
    val id: String,
    val flags: Int,
    val payload: ByteArray
)

/**
 * Pure-Kotlin stream-based ID3v2 reader & ID3v2.3 writer.
 * Works directly on InputStream/OutputStream so it is fully compatible with
 * Android 11-16 Scoped Storage (MediaStore & SAF content:// URIs) without requiring raw file paths.
 */
object Id3TagEditor {

    private const val ID3_HEADER_SIZE = 10
    private val V22_TO_V23_MAP = mapOf(
        "TT2" to "TIT2",
        "TP1" to "TPE1",
        "TP2" to "TPE2",
        "TAL" to "TALB",
        "TCO" to "TCON",
        "TYE" to "TYER",
        "TRK" to "TRCK",
        "COM" to "COMM"
    )

    /**
     * Checks if an MP3 stream contains an embedded ID3v2 APIC/PIC cover art frame.
     */
    fun hasEmbeddedCoverArt(input: InputStream): Boolean {
        return extractEmbeddedCoverArt(input) != null
    }

    /**
     * Extracts raw cover art bytes from an ID3v2 APIC frame if present.
     */
    fun extractEmbeddedCoverArt(input: InputStream): ByteArray? {
        val header = ByteArray(ID3_HEADER_SIZE)
        if (readFully(input, header) < ID3_HEADER_SIZE) return null
        if (!isId3Header(header)) return null

        val majorVersion = header[3].toInt() and 0xFF
        val flags = header[5].toInt() and 0xFF
        val tagSize = decodeSyncSafeInt(header, 6)
        if (tagSize <= 0 || tagSize > 32 * 1024 * 1024) return null

        val tagBody = ByteArray(tagSize)
        if (readFully(input, tagBody) < tagSize) return null

        val frames = parseFrames(tagBody, majorVersion, flags)
        val apic = frames.firstOrNull { it.id == "APIC" } ?: return null
        return extractImageFromApicPayload(apic.payload)
    }

    /**
     * Writes an updated ID3v2.3 header with the requested artwork and/or text tags,
     * preserving all unrelated existing ID3v2 frames and copying the entire MPEG audio payload intact.
     */
    fun writeId3v23Tags(
        input: InputStream,
        output: OutputStream,
        update: Id3TagUpdate
    ) {
        val header = ByteArray(ID3_HEADER_SIZE)
        val headerRead = readFully(input, header)

        val existingFrames = mutableListOf<Id3Frame>()
        val leadingBytesIfNoId3: ByteArray?

        if (headerRead == ID3_HEADER_SIZE && isId3Header(header)) {
            val majorVersion = header[3].toInt() and 0xFF
            val flags = header[5].toInt() and 0xFF
            val tagSize = decodeSyncSafeInt(header, 6)
            val hasFooter = (flags and 0x10) != 0

            if (tagSize in 1..(64 * 1024 * 1024)) {
                val tagBody = ByteArray(tagSize)
                val bodyRead = readFully(input, tagBody)
                if (bodyRead == tagSize) {
                    existingFrames.addAll(parseFrames(tagBody, majorVersion, flags))
                }
                if (hasFooter) {
                    val footer = ByteArray(ID3_HEADER_SIZE)
                    readFully(input, footer)
                }
            }
            leadingBytesIfNoId3 = null
        } else {
            leadingBytesIfNoId3 = if (headerRead > 0) header.copyOf(headerRead) else ByteArray(0)
        }

        // Determine which frame IDs we are replacing
        val idsToReplace = mutableSetOf<String>()
        if (update.artworkJpegBytes != null) {
            idsToReplace.add("APIC")
            idsToReplace.add("PIC")
        }
        if (!update.title.isNullOrBlank()) idsToReplace.add("TIT2")
        if (!update.artist.isNullOrBlank()) idsToReplace.add("TPE1")
        if (!update.album.isNullOrBlank()) idsToReplace.add("TALB")
        if (!update.genre.isNullOrBlank()) idsToReplace.add("TCON")

        val finalFrames = mutableListOf<Id3Frame>()
        for (frame in existingFrames) {
            if (frame.id !in idsToReplace && frame.id.length == 4) {
                finalFrames.add(frame)
            }
        }

        if (!update.title.isNullOrBlank()) {
            finalFrames.add(buildTextFrame("TIT2", update.title.trim()))
        }
        if (!update.artist.isNullOrBlank()) {
            finalFrames.add(buildTextFrame("TPE1", update.artist.trim()))
        }
        if (!update.album.isNullOrBlank()) {
            finalFrames.add(buildTextFrame("TALB", update.album.trim()))
        }
        if (!update.genre.isNullOrBlank()) {
            finalFrames.add(buildTextFrame("TCON", update.genre.trim()))
        }
        if (update.artworkJpegBytes != null) {
            finalFrames.add(buildApicFrame(update.artworkJpegBytes))
        }

        val tagPayload = ByteArrayOutputStream()
        for (frame in finalFrames) {
            tagPayload.write(frame.id.toByteArray(StandardCharsets.ISO_8859_1))
            tagPayload.write(encodeInt32BE(frame.payload.size))
            tagPayload.write((frame.flags shr 8) and 0xFF)
            tagPayload.write(frame.flags and 0xFF)
            tagPayload.write(frame.payload)
        }
        // Small standard padding (128 bytes)
        tagPayload.write(ByteArray(128))
        val tagPayloadBytes = tagPayload.toByteArray()

        // Write ID3v2.3 header ("ID3", version 3.0, flags 0, syncsafe size)
        val outHeader = ByteArray(ID3_HEADER_SIZE)
        outHeader[0] = 'I'.code.toByte()
        outHeader[1] = 'D'.code.toByte()
        outHeader[2] = '3'.code.toByte()
        outHeader[3] = 3 // v2.3
        outHeader[4] = 0
        outHeader[5] = 0
        val encodedSize = encodeSyncSafeInt(tagPayloadBytes.size)
        System.arraycopy(encodedSize, 0, outHeader, 6, 4)

        output.write(outHeader)
        output.write(tagPayloadBytes)

        // Write audio bytes untouched
        if (leadingBytesIfNoId3 != null && leadingBytesIfNoId3.isNotEmpty()) {
            output.write(leadingBytesIfNoId3)
        }
        val buffer = ByteArray(32 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
        }
        output.flush()
    }

    private fun parseFrames(rawTagBody: ByteArray, majorVersion: Int, headerFlags: Int): List<Id3Frame> {
        val unsync = (headerFlags and 0x80) != 0
        val data = if (unsync && majorVersion <= 3) removeUnsync(rawTagBody) else rawTagBody

        var offset = 0
        val hasExtendedHeader = (headerFlags and 0x40) != 0
        if (hasExtendedHeader && offset + 4 <= data.size) {
            val extSize = if (majorVersion == 4) {
                decodeSyncSafeInt(data, offset)
            } else {
                decodeInt32BE(data, offset) + 4
            }
            if (extSize > 0 && offset + extSize <= data.size) {
                offset += extSize
            }
        }

        val frames = mutableListOf<Id3Frame>()
        if (majorVersion == 2) {
            while (offset + 6 <= data.size) {
                if (data[offset].toInt() == 0) break
                val rawId = String(data, offset, 3, StandardCharsets.ISO_8859_1)
                if (!isValidFrameId(rawId)) break
                val size = ((data[offset + 3].toInt() and 0xFF) shl 16) or
                    ((data[offset + 4].toInt() and 0xFF) shl 8) or
                    (data[offset + 5].toInt() and 0xFF)
                offset += 6
                if (size <= 0 || offset + size > data.size) break
                val payload = data.copyOfRange(offset, offset + size)
                offset += size
                val mappedId = V22_TO_V23_MAP[rawId]
                if (mappedId != null) {
                    frames.add(Id3Frame(mappedId, 0, payload))
                }
            }
        } else if (majorVersion == 3 || majorVersion == 4) {
            while (offset + 10 <= data.size) {
                if (data[offset].toInt() == 0) break
                val frameId = String(data, offset, 4, StandardCharsets.ISO_8859_1)
                if (!isValidFrameId(frameId)) break

                var size = if (majorVersion == 4) {
                    decodeSyncSafeInt(data, offset + 4)
                } else {
                    decodeInt32BE(data, offset + 4)
                }
                // Some v2.4 writers incorrectly write non-syncsafe frame sizes for large APIC frames
                if (majorVersion == 4 && (size <= 0 || offset + 10 + size > data.size)) {
                    val altSize = decodeInt32BE(data, offset + 4)
                    if (altSize > 0 && offset + 10 + altSize <= data.size) {
                        size = altSize
                    }
                }
                val frameFlags = ((data[offset + 8].toInt() and 0xFF) shl 8) or
                    (data[offset + 9].toInt() and 0xFF)
                offset += 10
                if (size <= 0 || offset + size > data.size) break

                var payload = data.copyOfRange(offset, offset + size)
                offset += size

                if (majorVersion == 4) {
                    val frameUnsync = (frameFlags and 0x0002) != 0
                    val hasDataLen = (frameFlags and 0x0001) != 0
                    if (hasDataLen && payload.size > 4) {
                        payload = payload.copyOfRange(4, payload.size)
                    }
                    if (frameUnsync || unsync) {
                        payload = removeUnsync(payload)
                    }
                    // Convert v2.4 UTF-8 text frames (encoding byte 3) to v2.3 UTF-16 so v2.3 stays valid
                    if (frameId.startsWith("T") && frameId != "TXXX" && payload.isNotEmpty() && payload[0].toInt() == 3) {
                        val text = String(payload, 1, payload.size - 1, StandardCharsets.UTF_8)
                            .trimEnd('\u0000')
                        frames.add(buildTextFrame(frameId, text))
                        continue
                    }
                }
                // Clear v2.4-specific flags when emitting v2.3
                frames.add(Id3Frame(frameId, 0, payload))
            }
        }
        return frames
    }

    private fun buildTextFrame(frameId: String, text: String): Id3Frame {
        // ID3v2.3 UTF-16 with BOM (0x01 + FF FE + UTF-16LE bytes)
        val out = ByteArrayOutputStream()
        out.write(0x01) // UTF-16 with BOM
        out.write(0xFF)
        out.write(0xFE)
        out.write(text.toByteArray(StandardCharsets.UTF_16LE))
        return Id3Frame(frameId, 0, out.toByteArray())
    }

    private fun buildApicFrame(jpegBytes: ByteArray): Id3Frame {
        val out = ByteArrayOutputStream(jpegBytes.size + 24)
        out.write(0x00) // Text encoding: ISO-8859-1
        out.write("image/jpeg".toByteArray(StandardCharsets.ISO_8859_1))
        out.write(0x00) // MIME terminator
        out.write(0x03) // Picture type: 0x03 = Cover (front)
        out.write(0x00) // Empty description terminator
        out.write(jpegBytes)
        return Id3Frame("APIC", 0, out.toByteArray())
    }

    private fun extractImageFromApicPayload(payload: ByteArray): ByteArray? {
        if (payload.size < 6) return null
        val encoding = payload[0].toInt() and 0xFF
        var idx = 1
        // Skip null-terminated MIME type
        while (idx < payload.size && payload[idx].toInt() != 0) idx++
        idx++ // null terminator
        if (idx >= payload.size) return null
        idx++ // skip picture type byte
        if (idx >= payload.size) return null

        // Skip description terminated by single 0x00 (ISO/UTF-8) or double 0x00 0x00 (UTF-16)
        if (encoding == 1 || encoding == 2) {
            while (idx + 1 < payload.size) {
                if (payload[idx].toInt() == 0 && payload[idx + 1].toInt() == 0) {
                    idx += 2
                    break
                }
                idx += 2
            }
        } else {
            while (idx < payload.size && payload[idx].toInt() != 0) idx++
            idx++
        }
        if (idx >= payload.size) return null
        return payload.copyOfRange(idx, payload.size)
    }

    private fun isId3Header(header: ByteArray): Boolean {
        return header.size >= 10 &&
            header[0] == 'I'.code.toByte() &&
            header[1] == 'D'.code.toByte() &&
            header[2] == '3'.code.toByte() &&
            (header[3].toInt() and 0xFF) in 2..4
    }

    private fun isValidFrameId(id: String): Boolean {
        return id.all { ch -> ch in 'A'..'Z' || ch in '0'..'9' }
    }

    private fun decodeSyncSafeInt(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0x7F) shl 21) or
            ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
            ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
            (bytes[offset + 3].toInt() and 0x7F)
    }

    private fun encodeSyncSafeInt(value: Int): ByteArray {
        return byteArrayOf(
            ((value shr 21) and 0x7F).toByte(),
            ((value shr 14) and 0x7F).toByte(),
            ((value shr 7) and 0x7F).toByte(),
            (value and 0x7F).toByte()
        )
    }

    private fun decodeInt32BE(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    private fun encodeInt32BE(value: Int): ByteArray {
        return byteArrayOf(
            ((value shr 24) and 0xFF).toByte(),
            ((value shr 16) and 0xFF).toByte(),
            ((value shr 8) and 0xFF).toByte(),
            (value and 0xFF).toByte()
        )
    }

    private fun removeUnsync(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(data.size)
        var i = 0
        while (i < data.size) {
            out.write(data[i].toInt() and 0xFF)
            if ((data[i].toInt() and 0xFF) == 0xFF &&
                i + 1 < data.size &&
                (data[i + 1].toInt() and 0xFF) == 0x00
            ) {
                i += 2
            } else {
                i += 1
            }
        }
        return out.toByteArray()
    }

    private fun readFully(input: InputStream, target: ByteArray): Int {
        var total = 0
        while (total < target.size) {
            val read = input.read(target, total, target.size - total)
            if (read <= 0) break
            total += read
        }
        return total
    }
}
