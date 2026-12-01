package app.pocketless.phone.relay

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RateLimiterTest {

    @Test
    fun allowsUpToLimitThenBlocksUntilWindowSlides() {
        var now = 0L
        val limiter = RateLimiter(maxRequests = 3, windowMillis = 1_000) { now }
        repeat(3) { assertTrue(limiter.tryAcquire()) }
        assertFalse(limiter.tryAcquire())
        now = 999
        assertFalse(limiter.tryAcquire())
        now = 1_000
        assertTrue(limiter.tryAcquire())
    }
}
