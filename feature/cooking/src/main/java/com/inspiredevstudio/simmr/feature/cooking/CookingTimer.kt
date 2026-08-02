package com.inspiredevstudio.simmr.feature.cooking

import com.inspiredevstudio.simmr.core.model.AppConstants

class CookingTimer(
    private val suggestedSeconds: Int,
    restoredTotalSeconds: Int? = null,
    restoredRemainingSeconds: Int? = null,
    restoredDeadlineMillis: Long? = null,
) {
    var totalSeconds: Int = (restoredTotalSeconds ?: suggestedSeconds).coerceAtLeast(MINIMUM_SECONDS)
        private set
    private var pausedRemaining: Int = (restoredRemainingSeconds ?: totalSeconds).coerceAtLeast(0)
    var deadlineMillis: Long? = restoredDeadlineMillis
        private set

    val isRunning: Boolean get() = deadlineMillis != null
    val canSubtractMinute: Boolean get() = totalSeconds > MINIMUM_SECONDS
    fun remaining(nowMillis: Long = System.currentTimeMillis()): Int {
        val deadline = deadlineMillis ?: return pausedRemaining
        val value = kotlin.math.ceil(
            (deadline - nowMillis).coerceAtLeast(0) / AppConstants.Timer.MILLIS_PER_SECOND.toDouble(),
        ).toInt()
        if (value == 0) {
            pausedRemaining = 0
            deadlineMillis = null
        }
        return value
    }
    fun start(nowMillis: Long = System.currentTimeMillis()) {
        if (pausedRemaining > 0 && deadlineMillis == null) deadlineMillis = nowMillis + pausedRemaining * AppConstants.Timer.MILLIS_PER_SECOND
    }
    fun pause(nowMillis: Long = System.currentTimeMillis()) {
        pausedRemaining = remaining(nowMillis)
        deadlineMillis = null
    }
    fun reset() {
        deadlineMillis = null
        totalSeconds = suggestedSeconds.coerceAtLeast(MINIMUM_SECONDS)
        pausedRemaining = totalSeconds
    }
    fun addMinute(nowMillis: Long = System.currentTimeMillis()) = adjustMinute(1, nowMillis)
    fun subtractMinute(nowMillis: Long = System.currentTimeMillis()) = adjustMinute(-1, nowMillis)
    private fun adjustMinute(direction: Int, nowMillis: Long) {
        if (direction < 0 && !canSubtractMinute) return
        val running = isRunning
        val adjusted = (remaining(nowMillis) + direction * AppConstants.Timer.SECONDS_PER_MINUTE)
            .coerceAtLeast(if (direction < 0) MINIMUM_SECONDS.coerceAtMost(remaining(nowMillis)) else 0)
        totalSeconds = (totalSeconds + direction * AppConstants.Timer.SECONDS_PER_MINUTE)
            .coerceAtLeast(MINIMUM_SECONDS)
        pausedRemaining = adjusted
        deadlineMillis = if (running && adjusted > 0) nowMillis + adjusted * AppConstants.Timer.MILLIS_PER_SECOND else null
    }

    companion object {
        const val MINIMUM_SECONDS = 60
    }
}
