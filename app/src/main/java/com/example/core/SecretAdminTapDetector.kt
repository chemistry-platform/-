package com.example.core

/**
 * Detects a sequence of [requiredTaps] taps completed within [windowMs] total duration,
 * resetting whenever the gap between consecutive taps exceeds [maxGapMs] or the window expires.
 */
class SecretAdminTapDetector(
    private val requiredTaps: Int = 10,
    private val windowMs: Long = 6_000L,
    private val maxGapMs: Long = 2_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private var tapCount: Int = 0
    private var firstTapTimestampMs: Long = 0L
    private var lastTapTimestampMs: Long = 0L

    val currentTapCount: Int
        get() = tapCount

    fun reset() {
        tapCount = 0
        firstTapTimestampMs = 0L
        lastTapTimestampMs = 0L
    }

    fun registerTap(): Boolean {
        val now = clockMs()
        if (tapCount == 0 ||
            (now - lastTapTimestampMs) > maxGapMs ||
            (now - firstTapTimestampMs) > windowMs
        ) {
            tapCount = 1
            firstTapTimestampMs = now
            lastTapTimestampMs = now
            return false
        }

        lastTapTimestampMs = now
        tapCount += 1
        if (tapCount >= requiredTaps) {
            reset()
            return true
        }
        return false
    }
}
