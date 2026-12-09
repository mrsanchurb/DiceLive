package com.dicelive.app.model

/**
 * Supported number of active D6 dice in the 3D tray.
 */
enum class DiceCount(val value: Int) {
    ONE(1),
    TWO(2);

    companion object {
        fun fromInt(count: Int): DiceCount = if (count <= 1) ONE else TWO
    }
}

/**
 * High-level lifecycle of a dice roll.
 */
enum class RollStatus {
    READY,
    ROLLING,
    SETTLED
}

/**
 * Immutable snapshot of one die's result for the UI layer.
 */
data class DieResult(
    val dieIndex: Int,
    val faceValue: Int
)

/**
 * Live state of a press-and-hold power charge (5 levels, 1/3s per level, ~1.67s max).
 */
data class RollChargeState(
    val isCharging: Boolean = false,
    val powerLevel: Int = MIN_POWER_LEVEL,
    val progress: Float = 0f
) {
    companion object {
        const val MIN_POWER_LEVEL: Int = 1
        const val MAX_POWER_LEVEL: Int = 5
        const val LEVEL_STEP_DURATION_MS: Long = 333L
        const val MAX_HOLD_DURATION_MS: Long = LEVEL_STEP_DURATION_MS * MAX_POWER_LEVEL // 1,665 ms
        const val HOLD_ACTIVATION_MS: Long = 180L
    }
}

/**
 * Immutable UI state exposed by [com.dicelive.app.ui.DiceViewModel].
 */
data class DiceUiState(
    val diceCount: DiceCount = DiceCount.TWO,
    val rollStatus: RollStatus = RollStatus.READY,
    val results: List<DieResult> = emptyList(),
    val totalSum: Int? = null,
    val rollGeneration: Long = 0L,
    val chargeState: RollChargeState = RollChargeState()
) {
    val isRolling: Boolean
        get() = rollStatus == RollStatus.ROLLING
}

/**
 * Lightweight immutable transform snapshot passed from the physics engine
 * to the 3D renderer without leaking mutable physics state.
 */
data class DieRenderTransform(
    val id: Int,
    val posX: Float,
    val posY: Float,
    val posZ: Float,
    val quatX: Float,
    val quatY: Float,
    val quatZ: Float,
    val quatW: Float,
    val halfSize: Float
)
