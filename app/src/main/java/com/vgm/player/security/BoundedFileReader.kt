package com.vgm.player.security

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.Charset

/**
 * Bounded stream and file reading helpers to prevent memory exhaustion or oversized
 * sidecar subtitle/lyrics payloads from destabilizing the app.
 */
object BoundedFileReader {

    const val MAX_SUBTITLE_BYTES: Int = 5 * 1024 * 1024 // 5 MB
    const val MAX_LYRICS_BYTES: Int = 2 * 1024 * 1024   // 2 MB

    private const val BUFFER_SIZE: Int = 8 * 1024

    /**
     * Reads text from [input] only if its byte length does not exceed [maxBytes].
     * Returns `null` immediately if the stream contains more than [maxBytes] bytes.
     */
    fun readTextWithinLimit(
        input: InputStream,
        maxBytes: Int,
        charset: Charset = Charsets.UTF_8
    ): String? {
        if (maxBytes <= 0) return null
        val buffer = ByteArray(BUFFER_SIZE)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                return null
            }
            out.write(buffer, 0, read)
        }
        return out.toString(charset.name())
    }

    /**
     * Reads a local [file] as text only if it exists, is readable, and its size does not exceed [maxBytes].
     */
    fun readFileTextWithinLimit(
        file: File,
        maxBytes: Int,
        charset: Charset = Charsets.UTF_8
    ): String? {
        if (!file.exists() || !file.isFile || !file.canRead()) return null
        val declaredLen = file.length()
        if (declaredLen > maxBytes.toLong()) return null
        return runCatching {
            file.inputStream().use { stream ->
                readTextWithinLimit(stream, maxBytes, charset)
            }
        }.getOrNull()
    }

    /**
     * Copies bytes from [input] to [output], aborting and returning `false` if total bytes exceed [maxBytes].
     */
    fun copyStreamWithinLimit(
        input: InputStream,
        output: OutputStream,
        maxBytes: Int
    ): Boolean {
        if (maxBytes <= 0) return false
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                return false
            }
            output.write(buffer, 0, read)
        }
        output.flush()
        return true
    }
}
