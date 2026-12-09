package com.nearplay.vpn.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.io.IOException
import kotlin.math.min
import kotlin.random.Random

/** خطأ HTTP بكود الاستجابة، عشان نقرر نعيد المحاولة ولا لأ */
class HttpStatusException(val code: Int) : IOException("HTTP $code")

/**
 * إعادة المحاولة بـ Exponential Backoff + Jitter:
 * التأخير = نص المدة الأسية + قيمة عشوائية لحد نصها التاني (Equal Jitter)،
 * عشان الأجهزة الكتير ما تعيدش المحاولة كلها في نفس اللحظة.
 */
object Retry {

    /** بنعيد بس في أخطاء الشبكة المؤقتة و 5xx و 429، مش في 4xx */
    val transient: (Throwable) -> Boolean = { e ->
        when (e) {
            is HttpStatusException -> e.code >= 500 || e.code == 429
            is IOException -> true
            else -> false
        }
    }

    fun backoffDelay(attempt: Int, baseDelayMs: Long, maxDelayMs: Long, random: Random = Random.Default): Long {
        val exp = min(maxDelayMs, baseDelayMs shl attempt.coerceAtMost(20))
        val half = exp / 2
        return half + random.nextLong(half + 1)
    }

    suspend fun <T> withBackoff(
        attempts: Int = 3,
        baseDelayMs: Long = 500,
        maxDelayMs: Long = 4_000,
        retryIf: (Throwable) -> Boolean = transient,
        block: suspend (attempt: Int) -> T,
    ): T {
        require(attempts >= 1) { "attempts must be >= 1" }
        var attempt = 0
        while (true) {
            try {
                return block(attempt)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (attempt >= attempts - 1 || !retryIf(e)) throw e
                delay(backoffDelay(attempt, baseDelayMs, maxDelayMs))
                attempt++
            }
        }
    }
}
