package com.pulse.player.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LocalPlaybackLogTest {

    @Test
    fun ringBuffer_dropsOldestWhenExceedingLineCap() {
        var lines = emptyList<String>()
        for (i in 1..225) {
            lines = LocalPlaybackLog.trimRingBuffer(lines, "line-$i", maxLines = 200, maxBytes = 64 * 1024)
        }
        assertEquals(200, lines.size)
        assertEquals("line-26", lines.first())
        assertEquals("line-225", lines.last())
    }

    @Test
    fun ringBuffer_dropsOldestWhenExceedingByteCap() {
        val bigLine = "x".repeat(400)
        var lines = emptyList<String>()
        for (i in 1..20) {
            lines = LocalPlaybackLog.trimRingBuffer(lines, "$i-$bigLine", maxLines = 200, maxBytes = 2048)
        }
        val totalBytes = lines.sumOf { it.toByteArray(Charsets.UTF_8).size + 1 }
        assertTrue("Expected <= 2048 bytes, got $totalBytes", totalBytes <= 2048)
        assertTrue(lines.last().startsWith("20-"))
        assertFalse(lines.first().startsWith("1-"))
    }

    @Test
    fun formatEntry_redactsPathsUrisEmailsAndBucketsTime() {
        val entry = LocalPlaybackLog.formatEntry(
            engine = "exo",
            event = "error",
            errorName = "content://media/external/video/MySecretMovie.mkv",
            positionMs = 37_400L,
            durationMs = 124_000L,
            extension = ".MKV",
            container = "video/x-matroska",
            codec = "user@example.com",
            timestampEpochMs = 0L
        )
        assertTrue(entry.startsWith("1970-01-01T00:00:00Z EXO error"))
        assertTrue(entry.contains("pos=00:35-00:40"))
        assertTrue(entry.contains("dur=02:00-02:05"))
        assertTrue(entry.contains("ext=mkv"))
        assertTrue(entry.contains("container=video/x-matroska"))
        assertFalse(entry.contains("MySecretMovie"))
        assertFalse(entry.contains("content://"))
        assertFalse(entry.contains("user@example.com"))
    }

    @Test
    fun formatTimeBucket_handlesHours() {
        assertEquals("00:00-00:05", LocalPlaybackLog.formatTimeBucket(1_200L))
        assertEquals("00:35-00:40", LocalPlaybackLog.formatTimeBucket(35_000L))
        assertEquals("1:01:05-1:01:10", LocalPlaybackLog.formatTimeBucket(3_666_000L))
    }

    @Test
    fun appendReadClear_roundTripOnTempFile() {
        val tempFile = File.createTempFile("pulse_log_test", ".txt")
        try {
            tempFile.delete()
            LocalPlaybackLog.appendLineToFile(tempFile, "2026-01-01T00:00:00Z VLC prepared pos=00:00-00:05")
            LocalPlaybackLog.appendLineToFile(tempFile, "2026-01-01T00:00:10Z VLC ended pos=00:10-00:15")
            val text = LocalPlaybackLog.readLogFromFile(tempFile)
            assertTrue(text != null && text.contains("VLC prepared") && text.contains("VLC ended"))
            LocalPlaybackLog.clearFile(tempFile)
            assertEquals(null, LocalPlaybackLog.readLogFromFile(tempFile))
        } finally {
            tempFile.delete()
        }
    }
}
