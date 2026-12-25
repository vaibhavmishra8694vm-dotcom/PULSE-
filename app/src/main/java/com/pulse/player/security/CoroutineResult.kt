package com.pulse.player.security

import kotlinx.coroutines.CancellationException

/**
 * Like Kotlin's [runCatching], except [CancellationException] is always rethrown so structured
 * coroutine cancellation is never swallowed.
 */
public inline fun <R> runCatchingCancellable(block: () -> R): Result<R> {
    return try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
}

/**
 * Receiver variant of [runCatchingCancellable], mirroring `T.runCatching`.
 */
public inline fun <T, R> T.runCatchingCancellable(block: T.() -> R): Result<R> {
    return try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
}
