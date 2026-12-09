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
 * Immutable UI state exposed by [com.dicelive.app.ui.DiceViewModel].
 */
data class DiceUiState(
    val diceCount: DiceCount = DiceCount.TWO,
    val rollStatus: RollStatus = RollStatus.READY,
    val results: List<DieResult> = emptyList(),
    val totalSum: Int? = null,
    val rollGeneration: Long = 0L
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
