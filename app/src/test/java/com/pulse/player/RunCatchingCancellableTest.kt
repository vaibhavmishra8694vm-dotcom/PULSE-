package com.pulse.player

import com.pulse.player.security.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RunCatchingCancellableTest {

    @Test
    fun `plain variant returns success value and captures non-cancellation exceptions`() {
        val ok = runCatchingCancellable { 42 }
        assertTrue(ok.isSuccess)
        assertEquals(42, ok.getOrNull())

        val boom = IllegalStateException("boom")
        val failed = runCatchingCancellable<Int> { throw boom }
        assertTrue(failed.isFailure)
        assertEquals(boom, failed.exceptionOrNull())
    }

    @Test(expected = CancellationException::class)
    fun `plain variant always rethrows CancellationException`() {
        runCatchingCancellable<Unit> {
            throw CancellationException("cancelled")
        }
    }

    @Test
    fun `receiver variant returns success value and captures non-cancellation exceptions`() {
        val ok = "pulse".runCatchingCancellable { length }
        assertTrue(ok.isSuccess)
        assertEquals(5, ok.getOrNull())

        val boom = IllegalArgumentException("bad input")
        val failed = "pulse".runCatchingCancellable<String, Int> { throw boom }
        assertTrue(failed.isFailure)
        assertEquals(boom, failed.exceptionOrNull())
    }

    @Test(expected = CancellationException::class)
    fun `receiver variant always rethrows CancellationException`() {
        "pulse".runCatchingCancellable<String, Unit> {
            throw CancellationException("receiver cancelled")
        }
    }
}
