package com.pulse.player.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackWakeLockHelperTest {

    @Test
    fun renewsPeriodicallyWhilePlaying_andNeverHoldsMoreThanOneLock() = runBlocking {
        var isHeld = false
        var acquireCalls = 0
        var releaseCalls = 0
        var playing = true
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val controller = WakeLockRenewalController(
                acquireLock = {
                    isHeld = true
                    acquireCalls++
                },
                releaseLock = {
                    isHeld = false
                    releaseCalls++
                },
                isLockHeld = { isHeld },
                renewIntervalMs = 25L,
                timeoutMs = 1_000L
            )

            controller.setPlaying(isPlaying = true, scope = scope, isStillPlaying = { playing })
            assertEquals(1, controller.currentHeldCount)
            assertEquals(1, acquireCalls)
            assertTrue(isHeld)

            // Calling setPlaying(true) again must not acquire a second lock
            controller.setPlaying(isPlaying = true, scope = scope, isStillPlaying = { playing })
            assertEquals(1, controller.currentHeldCount)
            assertEquals(1, acquireCalls)

            // Wait enough time for at least 2 renewal ticks
            delay(85L)
            assertTrue("Expected renewal calls >= 2, got $acquireCalls", acquireCalls >= 2)
            assertEquals(1, controller.currentHeldCount)

            // Pause releases immediately and stops further renewals
            playing = false
            controller.setPlaying(isPlaying = false, scope = scope)
            assertFalse(isHeld)
            assertEquals(0, controller.currentHeldCount)
            assertEquals(1, releaseCalls)

            val callsAfterRelease = acquireCalls
            delay(60L)
            assertEquals(callsAfterRelease, acquireCalls)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun defaultRenewalInterval_isThirtyMinutesWithTwoHourTimeout() {
        assertEquals(30L * 60L * 1000L, WakeLockRenewalController.DEFAULT_RENEW_INTERVAL_MS)
        assertEquals(2L * 60L * 60L * 1000L, WakeLockRenewalController.DEFAULT_WAKE_LOCK_TIMEOUT_MS)
    }
}
