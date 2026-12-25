package com.pulse.player.ui.videos.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrubPreviewUnsupportedCacheTest {

    @Test
    fun expiresEntriesAfterFiveMinutes() {
        var now = 1_000L
        val cache = ExpiringKeyCache(
            ttlMs = SCRUB_UNSUPPORTED_TTL_MS,
            maxEntries = SCRUB_UNSUPPORTED_MAX_KEYS,
            clockMs = { now }
        )

        cache.add("video:1")
        assertTrue("video:1" in cache)

        now += SCRUB_UNSUPPORTED_TTL_MS - 1L
        assertTrue("video:1" in cache)

        now += 1L
        assertFalse("video:1" in cache)
        assertEquals(0, cache.size())
    }

    @Test
    fun capsEntriesAt200AndEvictsOldest() {
        var now = 1_000L
        val cache = ExpiringKeyCache(
            ttlMs = SCRUB_UNSUPPORTED_TTL_MS,
            maxEntries = SCRUB_UNSUPPORTED_MAX_KEYS,
            clockMs = { now }
        )

        for (i in 1..225) {
            cache.add("video:$i")
            now += 10L
        }

        assertEquals(200, cache.size())
        assertFalse("video:1" in cache)
        assertFalse("video:25" in cache)
        assertTrue("video:26" in cache)
        assertTrue("video:225" in cache)
    }

    @Test
    fun clear_removesAllEntries() {
        val cache = ExpiringKeyCache()
        cache.add("a")
        cache.add("b")
        assertEquals(2, cache.size())
        cache.clear()
        assertEquals(0, cache.size())
        assertFalse("a" in cache)
    }
}
