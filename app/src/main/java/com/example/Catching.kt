package com.example

import kotlin.coroutines.cancellation.CancellationException

/**
 * K-8 hardened replacement for `kotlin.runCatching`.
 *
 * `kotlin.runCatching` catches **all** `Throwable`, including `CancellationException`
 * (breaks structured concurrency) and `Error` such as `OutOfMemoryError`. This variant
 * only captures ordinary `Exception`, rethrows `CancellationException`, and never
 * swallows serious `Error`s. Returns the same `kotlin.Result` API (`getOrNull`,
 * `getOrElse`, `getOrDefault`, `onFailure`, `fold`, ...).
 */
inline fun <T> runCatchingSafe(block: () -> T): Result<T> {
    return try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
