package com.inspiredevstudio.simmr.core.model

import java.util.UUID

enum class CookingSessionStatus {
    NOT_STARTED,
    ACTIVE,
    PAUSED,
    COMPLETED,
}

data class CookingSession(
    val id: String = UUID.randomUUID().toString(),
    val recipe: Recipe,
    val currentStepIndex: Int = 0,
    val completedStepIndices: Set<Int> = emptySet(),
    val servings: Int = recipe.servings,
    val timerEndMillis: Long? = null,
    val timerRemainingSeconds: Int = recipe.steps.firstOrNull()?.timerSeconds ?: 0,
    val isTimerRunning: Boolean = false,
    val isTimerComplete: Boolean = false,
    val timerTotalOverride: Int? = null,
    val activeTimerStepIndex: Int? = null,
    val startedAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val status: CookingSessionStatus = CookingSessionStatus.NOT_STARTED,
) {
    fun restarted(nowMillis: Long = System.currentTimeMillis()): CookingSession = copy(
        currentStepIndex = 0,
        completedStepIndices = emptySet(),
        timerEndMillis = null,
        timerRemainingSeconds = recipe.steps.firstOrNull()?.timerSeconds ?: 0,
        isTimerRunning = false,
        isTimerComplete = false,
        timerTotalOverride = null,
        activeTimerStepIndex = null,
        startedAtMillis = nowMillis,
        updatedAtMillis = nowMillis,
        status = CookingSessionStatus.ACTIVE,
    )
}
