package app.pocketless.phone.relay

/**
 * Sliding-window limiter. Caps how fast the watch (or anything impersonating it)
 * can spend the user's API credit, independent of Anthropic's own limits.
 */
class RateLimiter(
    private val maxRequests: Int,
    private val windowMillis: Long,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val timestamps = ArrayDeque<Long>()

    @Synchronized
    fun tryAcquire(): Boolean {
        val now = clock()
        while (timestamps.isNotEmpty() && now - timestamps.first() >= windowMillis) {
            timestamps.removeFirst()
        }
        if (timestamps.size >= maxRequests) return false
        timestamps.addLast(now)
        return true
    }
}
