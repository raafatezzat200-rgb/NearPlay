package com.nearplay.vpn

import com.nearplay.vpn.core.HttpStatusException
import com.nearplay.vpn.core.Retry
import com.nearplay.vpn.model.PingResult
import com.nearplay.vpn.model.Proximity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import kotlin.random.Random

class RetryAndModelTest {
    @Test fun retriesTransientErrorsThenSucceeds() = runTest {
        var calls = 0
        val result = Retry.withBackoff(attempts = 3) {
            calls++
            if (calls < 3) throw IOException("temporary")
            "ok"
        }
        assertEquals("ok", result)
        assertEquals(3, calls)
    }

    @Test fun doesNotRetryClientErrors() = runTest {
        var calls = 0
        try {
            Retry.withBackoff(attempts = 3) { calls++; throw HttpStatusException(403) }
        } catch (e: HttpStatusException) {
            assertEquals(403, e.code)
        }
        assertEquals(1, calls)
    }

    @Test fun backoffGrowsAndIsCapped() {
        val r = Random(42)
        val d0 = Retry.backoffDelay(0, 500, 4000, r)
        val d5 = Retry.backoffDelay(5, 500, 4000, r)
        assertTrue(d0 in 250..500)
        assertTrue(d5 in 2000..4000)
    }

    @Test fun proximityBuckets() {
        assertEquals(Proximity.VERY_NEAR, Proximity.of(PingResult(30, 0, 0)))
        assertEquals(Proximity.NEAR, Proximity.of(PingResult(80, 0, 0)))
        assertEquals(Proximity.MEDIUM, Proximity.of(PingResult(120, 0, 0)))
        assertEquals(Proximity.FAR, Proximity.of(PingResult(300, 0, 0)))
        assertEquals(Proximity.DOWN, Proximity.of(PingResult.FAILED))
        assertEquals(Proximity.DOWN, Proximity.of(null))
    }
}
