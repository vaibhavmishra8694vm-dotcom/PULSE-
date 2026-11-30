package com.vgm.player.data.lyrics

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.vgm.player.domain.model.Song
import com.vgm.player.domain.model.SongLyrics
import com.vgm.player.security.BoundedFileReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * Offline lyrics loader that resolves sidecar `.lrc` files and embedded audio tag lyrics
 * (ID3v2 USLT, FLAC/OGG Vorbis comments, and MP4/M4A ©lyr atoms) completely on-device.
 */
class LocalLyricsLoader(
    context: Context
) {
    private val appContext = context.applicationContext

    suspend fun loadLyrics(song: Song): SongLyrics = withContext(Dispatchers.IO) {
        loadSidecarLrc(song)?.let { return@withContext it }
        loadEmbeddedTagLyrics(song)?.let { return@withContext it }
        SongLyrics.None
    }

    private fun loadSidecarLrc(song: Song): SongLyrics? {
        val candidates = mutableListOf<File>()
        val path = song.filePath
        if (!path.isNullOrBlank()) {
            val audioFile = File(path)
            val baseName = audioFile.nameWithoutExtension
            val parent = audioFile.parentFile
            if (parent != null) {
                candidates.add(File(parent, "$baseName.lrc"))
                if (song.title.isNotBlank() && !song.title.equals(baseName, ignoreCase = true)) {
                    candidates.add(File(parent, "${song.title}.lrc"))
                }
            }
        }

        for (candidate in candidates) {
            if (candidate.exists() && candidate.isFile && candidate.canRead()) {
                val raw = BoundedFileReader.readFileTextWithinLimit(
                    file = candidate,
                    maxBytes = BoundedFileReader.MAX_LYRICS_BYTES,
                    charset = StandardCharsets.UTF_8
                )
                if (!raw.isNullOrBlank()) {
                    val parsed = runCatching {
                        LrcParser.parse(raw, sourceLabel = ".lrc file")
                    }.getOrDefault(SongLyrics.None)
                    if (parsed !is SongLyrics.None) return parsed
                }
            }
        }

        // Scoped storage fallback via MediaStore.Files
        val baseFromPath = path?.substringAfterLast('/')?.substringBeforeLast('.')?.trim()
        val displayNames = listOfNotNull(
            baseFromPath?.takeIf { it.isNotBlank() }?.let { "$it.lrc" },
            song.title.takeIf { it.isNotBlank() }?.let { "$it.lrc" }
        ).distinct()

        if (displayNames.isNotEmpty()) {
            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.SIZE
            )
            val placeholders = displayNames.joinToString(",") { "?" }
            val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} IN ($placeholders)"
            runCatching {
                appContext.contentResolver.query(
                    MediaStore.Files.getContentUri("external"),
                    projection,
                    selection,
                    displayNames.toTypedArray(),
                    null
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndex(MediaStore.Files.FileColumns._ID)
                    val sizeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                    while (idCol >= 0 && cursor.moveToNext()) {
                        val declaredSize = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                        if (declaredSize > BoundedFileReader.MAX_LYRICS_BYTES) continue
                        val fileId = cursor.getLong(idCol)
                        val fileUri = ContentUris.withAppendedId(
                            MediaStore.Files.getContentUri("external"),
                            fileId
                        )
                        val raw = appContext.contentResolver.openInputStream(fileUri)?.use { stream ->
                            BoundedFileReader.readTextWithinLimit(
                                input = stream,
                                maxBytes = BoundedFileReader.MAX_LYRICS_BYTES,
                                charset = StandardCharsets.UTF_8
                            )
                        }
                        if (!raw.isNullOrBlank()) {
                            val parsed = runCatching {
                                LrcParser.parse(raw, sourceLabel = ".lrc file")
                            }.getOrDefault(SongLyrics.None)
                            if (parsed !is SongLyrics.None) return parsed
                        }
                    }
                }
            }
        }

        return null
    }

    private fun loadEmbeddedTagLyrics(song: Song): SongLyrics? {
        val uri = runCatching { Uri.parse(song.contentUri) }.getOrNull() ?: return null
        val headerBytes = runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                readUpTo(input, MAX_TAG_SCAN_BYTES)
            }
        }.getOrNull() ?: return null

        if (headerBytes.size < 12) return null

        val rawLyrics = when {
            headerBytes[0] == 'I'.code.toByte() &&
                headerBytes[1] == 'D'.code.toByte() &&
                headerBytes[2] == '3'.code.toByte() -> parseId3v2Lyrics(headerBytes)
            headerBytes[0] == 'f'.code.toByte() &&
                headerBytes[1] == 'L'.code.toByte() &&
                headerBytes[2] == 'a'.code.toByte() &&
                headerBytes[3] == 'C'.code.toByte() -> parseFlacLyrics(headerBytes)
            headerBytes[0] == 'O'.code.toByte() &&
                headerBytes[1] == 'g'.code.toByte() &&
                headerBytes[2] == 'g'.code.toByte() &&
                headerBytes[3] == 'S'.code.toByte() -> parseVorbisCommentLyrics(headerBytes)
            else -> parseMp4Lyrics(headerBytes)
        }

        if (rawLyrics.isNullOrBlank()) return null
        val parsed = runCatching {
            LrcParser.parse(rawLyrics, sourceLabel = "Embedded tag")
        }.getOrDefault(SongLyrics.None)
        return parsed.takeIf { it !is SongLyrics.None }
    }

    private fun readUpTo(input: java.io.InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (total < maxBytes) {
            val read = input.read(buffer, 0, minOf(buffer.size, maxBytes - total))
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    companion object {
        private const val MAX_TAG_SCAN_BYTES = 262_144 // 256 KB bounded scan

        internal fun parseId3v2Lyrics(bytes: ByteArray): String? {
            if (bytes.size < 10 ||
                bytes[0] != 'I'.code.toByte() ||
                bytes[1] != 'D'.code.toByte() ||
                bytes[2] != '3'.code.toByte()
            ) {
                return null
            }
            val majorVersion = bytes[3].toInt() and 0xFF
            if (majorVersion !in 3..4) return null

            val flags = bytes[5].toInt() and 0xFF
            val tagSize = syncSafeInt(bytes, 6)
            val endLimit = minOf(bytes.size, 10 + tagSize)
            var pos = 10

            // Skip extended header if present
            if ((flags and 0x40) != 0 && pos + 4 <= endLimit) {
                val extSize = if (majorVersion == 4) syncSafeInt(bytes, pos) else bigEndianInt(bytes, pos)
                pos += if (majorVersion == 4) extSize else extSize + 4
            }

            while (pos + 10 <= endLimit) {
                val frameId = String(bytes, pos, 4, StandardCharsets.US_ASCII)
                if (frameId.all { it == '\u0000' }) break

                val frameSize = if (majorVersion == 4) {
                    syncSafeInt(bytes, pos + 4)
                } else {
                    bigEndianInt(bytes, pos + 4)
                }
                pos += 10
                if (frameSize <= 0 || pos + frameSize > endLimit) break

                if (frameId == "USLT") {
                    val encoding = bytes[pos].toInt() and 0xFF
                    // Skip 1 byte encoding + 3 bytes language
                    var textStart = pos + 4
                    if (textStart < pos + frameSize) {
                        textStart = skipNullTerminatedString(bytes, textStart, pos + frameSize, encoding)
                        if (textStart < pos + frameSize) {
                            val decoded = decodeId3String(bytes, textStart, pos + frameSize, encoding)
                            if (decoded.isNotBlank()) return decoded.trim()
                        }
                    }
                } else if (frameId == "TXXX") {
                    val encoding = bytes[pos].toInt() and 0xFF
                    val descStart = pos + 1
                    val valueStart = skipNullTerminatedString(bytes, descStart, pos + frameSize, encoding)
                    if (valueStart > descStart && valueStart < pos + frameSize) {
                        val descEnd = if (encoding == 1 || encoding == 2) valueStart - 2 else valueStart - 1
                        val desc = decodeId3String(bytes, descStart, descEnd.coerceAtLeast(descStart), encoding)
                        if (desc.equals("LYRICS", ignoreCase = true) ||
                            desc.equals("UNSYNCEDLYRICS", ignoreCase = true)
                        ) {
                            val value = decodeId3String(bytes, valueStart, pos + frameSize, encoding)
                            if (value.isNotBlank()) return value.trim()
                        }
                    }
                }

                pos += frameSize
            }
            return null
        }

        internal fun parseFlacLyrics(bytes: ByteArray): String? {
            if (bytes.size < 8) return null
            var pos = 4
            var isLastBlock = false
            while (!isLastBlock && pos + 4 <= bytes.size) {
                val header = bytes[pos].toInt() and 0xFF
                isLastBlock = (header and 0x80) != 0
                val blockType = header and 0x7F
                val blockLength = ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
                    ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
                    (bytes[pos + 3].toInt() and 0xFF)
                pos += 4
                if (pos + blockLength > bytes.size) break
                if (blockType == 4) { // VORBIS_COMMENT
                    return parseVorbisCommentBlock(bytes, pos, pos + blockLength)
                }
                pos += blockLength
            }
            return null
        }

        internal fun parseVorbisCommentLyrics(bytes: ByteArray): String? {
            val marker = byteArrayOf(
                0x03, 'v'.code.toByte(), 'o'.code.toByte(), 'r'.code.toByte(),
                'b'.code.toByte(), 'i'.code.toByte(), 's'.code.toByte()
            )
            val idx = indexOfPattern(bytes, marker)
            if (idx >= 0) {
                return parseVorbisCommentBlock(bytes, idx + marker.size, bytes.size)
            }
            val opusMarker = "OpusTags".toByteArray(StandardCharsets.US_ASCII)
            val opusIdx = indexOfPattern(bytes, opusMarker)
            if (opusIdx >= 0) {
                return parseVorbisCommentBlock(bytes, opusIdx + opusMarker.size, bytes.size)
            }
            return null
        }

        private fun parseVorbisCommentBlock(bytes: ByteArray, start: Int, end: Int): String? {
            var pos = start
            if (pos + 4 > end) return null
            val vendorLength = littleEndianInt(bytes, pos)
            pos += 4 + vendorLength
            if (vendorLength < 0 || pos + 4 > end) return null

            val commentCount = littleEndianInt(bytes, pos)
            pos += 4
            if (commentCount <= 0 || commentCount > 2048) return null

            for (i in 0 until commentCount) {
                if (pos + 4 > end) break
                val len = littleEndianInt(bytes, pos)
                pos += 4
                if (len <= 0 || pos + len > end) break
                val comment = String(bytes, pos, len, StandardCharsets.UTF_8)
                pos += len
                val eqIdx = comment.indexOf('=')
                if (eqIdx > 0) {
                    val key = comment.substring(0, eqIdx).trim()
                    if (key.equals("LYRICS", ignoreCase = true) ||
                        key.equals("UNSYNCEDLYRICS", ignoreCase = true) ||
                        key.equals("SYNCEDLYRICS", ignoreCase = true)
                    ) {
                        val value = comment.substring(eqIdx + 1).trim()
                        if (value.isNotEmpty()) return value
                    }
                }
            }
            return null
        }

        internal fun parseMp4Lyrics(bytes: ByteArray): String? {
            // ©lyr atom signature (0xA9, 'l', 'y', 'r')
            val lyrPattern = byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte())
            val idx = indexOfPattern(bytes, lyrPattern)
            if (idx < 4 || idx + 16 > bytes.size) return null
            val dataOffset = idx + 4
            if (dataOffset + 16 > bytes.size) return null
            val dataSize = bigEndianInt(bytes, dataOffset)
            val atomType = String(bytes, dataOffset + 4, 4, StandardCharsets.US_ASCII)
            if (atomType != "data" || dataSize <= 16) return null
            val textStart = dataOffset + 16
            val textEnd = (dataOffset + dataSize).coerceAtMost(bytes.size)
            if (textStart >= textEnd) return null
            return String(bytes, textStart, textEnd - textStart, StandardCharsets.UTF_8).trim()
                .takeIf { it.isNotEmpty() }
        }

        private fun syncSafeInt(bytes: ByteArray, offset: Int): Int {
            return ((bytes[offset].toInt() and 0x7F) shl 21) or
                ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
                ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
                (bytes[offset + 3].toInt() and 0x7F)
        }

        private fun bigEndianInt(bytes: ByteArray, offset: Int): Int {
            return ((bytes[offset].toInt() and 0xFF) shl 24) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
                (bytes[offset + 3].toInt() and 0xFF)
        }

        private fun littleEndianInt(bytes: ByteArray, offset: Int): Int {
            return (bytes[offset].toInt() and 0xFF) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 3].toInt() and 0xFF) shl 24)
        }

        private fun skipNullTerminatedString(
            bytes: ByteArray,
            start: Int,
            end: Int,
            encoding: Int
        ): Int {
            val isTwoByte = encoding == 1 || encoding == 2
            var i = start
            if (isTwoByte) {
                while (i + 1 < end) {
                    if (bytes[i].toInt() == 0 && bytes[i + 1].toInt() == 0) {
                        return i + 2
                    }
                    i += 2
                }
            } else {
                while (i < end) {
                    if (bytes[i].toInt() == 0) {
                        return i + 1
                    }
                    i++
                }
            }
            return end
        }

        private fun decodeId3String(
            bytes: ByteArray,
            start: Int,
            end: Int,
            encoding: Int
        ): String {
            if (start >= end) return ""
            val charset: Charset = when (encoding) {
                1 -> StandardCharsets.UTF_16
                2 -> StandardCharsets.UTF_16BE
                3 -> StandardCharsets.UTF_8
                else -> StandardCharsets.ISO_8859_1
            }
            return String(bytes, start, end - start, charset).trimEnd('\u0000')
        }

        private fun indexOfPattern(data: ByteArray, pattern: ByteArray): Int {
            if (pattern.isEmpty() || data.size < pattern.size) return -1
            outer@ for (i in 0..(data.size - pattern.size)) {
                for (j in pattern.indices) {
                    if (data[i + j] != pattern[j]) continue@outer
                }
                return i
            }
            return -1
        }
    }
}
