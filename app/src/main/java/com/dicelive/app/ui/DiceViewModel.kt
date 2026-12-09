package com.dicelive.app.ui

import androidx.lifecycle.ViewModel
import com.dicelive.app.model.DiceCount
import com.dicelive.app.model.DiceUiState
import com.dicelive.app.model.DieResult
import com.dicelive.app.model.RollChargeState
import com.dicelive.app.model.RollStatus
import com.dicelive.app.physics.DicePhysicsWorld
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Holds UI state and owns [DicePhysicsWorld] across configuration changes (e.g., screen rotation).
 * All state transitions, cooldowns, and total sum calculations stay here—outside Composables.
 */
class DiceViewModel(
    val physicsWorld: DicePhysicsWorld = DicePhysicsWorld(),
    private val rollCooldownMs: Long = DEFAULT_ROLL_COOLDOWN_MS,
    private val timeProvider: () -> Long = { System.currentTimeMillis() }
) : ViewModel(), DicePhysicsWorld.Listener {

    private val _uiState = MutableStateFlow(
        DiceUiState(
            diceCount = physicsWorld.getDiceCount(),
            rollStatus = RollStatus.READY,
            results = emptyList(),
            totalSum = null
        )
    )
    val uiState: StateFlow<DiceUiState> = _uiState.asStateFlow()

    private var lastRollTriggerMs: Long = Long.MIN_VALUE / 2

    init {
        physicsWorld.listener = this
    }

    /**
     * Switches between 1 die and 2 dice safely before, between, or even during a roll.
     */
    fun selectDiceCount(newCount: DiceCount) {
        if (_uiState.value.diceCount == newCount) return

        val updatedResults = physicsWorld.setDiceCount(newCount)
        val currentlyRolling = physicsWorld.isRolling()

        _uiState.update { current ->
            when {
                currentlyRolling -> current.copy(
                    diceCount = newCount,
                    rollStatus = RollStatus.ROLLING,
                    results = emptyList(),
                    totalSum = null
                )
                current.rollStatus == RollStatus.SETTLED -> current.copy(
                    diceCount = newCount,
                    results = updatedResults,
                    totalSum = computeTotal(newCount, updatedResults)
                )
                else -> current.copy(
                    diceCount = newCount,
                    rollStatus = RollStatus.READY,
                    results = emptyList(),
                    totalSum = null
                )
            }
        }
    }

    /**
     * Triggers a 3D physics roll (from tap, hold-release, swipe, or shake) with a brief debounce.
     *
     * @param powerLevel Throw force level from 1 (normal tap) to 5 (max hold).
     * @param throwDirX Optional world-X swipe direction.
     * @param throwDirZ Optional world-Z swipe direction.
     */
    fun rollDice(
        powerLevel: Int = RollChargeState.MIN_POWER_LEVEL,
        throwDirX: Float? = null,
        throwDirZ: Float? = null
    ) {
        val now = timeProvider()
        if (now - lastRollTriggerMs < rollCooldownMs) return
        lastRollTriggerMs = now
        val clampedLevel = powerLevel.coerceIn(
            RollChargeState.MIN_POWER_LEVEL,
            RollChargeState.MAX_POWER_LEVEL
        )
        clearChargeState()
        physicsWorld.roll(
            powerLevel = clampedLevel,
            throwDirX = throwDirX,
            throwDirZ = throwDirZ
        )
    }

    /**
     * Triggers a directional Strong-level (Level 3) throw from a swipe/fling gesture.
     */
    fun rollBySwipe(dirX: Float, dirZ: Float) {
        rollDice(
            powerLevel = SWIPE_POWER_LEVEL,
            throwDirX = dirX,
            throwDirZ = dirZ
        )
    }

    /**
     * Updates the live 5-level charge indicator while the user holds down on the 3D tray.
     */
    fun onChargeUpdated(holdDurationMs: Long) {
        val clampedMs = holdDurationMs.coerceIn(0L, RollChargeState.MAX_HOLD_DURATION_MS)
        val progress = clampedMs.toFloat() / RollChargeState.MAX_HOLD_DURATION_MS.toFloat()
        val level = powerLevelForHoldMs(clampedMs)

        _uiState.update { current ->
            current.copy(
                chargeState = RollChargeState(
                    isCharging = true,
                    powerLevel = level,
                    progress = progress
                )
            )
        }
    }

    /**
     * Releases a charged hold and immediately throws the dice at the corresponding power level (1..5).
     */
    fun onChargeReleased(holdDurationMs: Long) {
        val level = powerLevelForHoldMs(holdDurationMs)
        clearChargeState()
        rollDice(powerLevel = level)
    }

    /**
     * Cancels an active charge without triggering a roll.
     */
    fun onChargeCancelled() {
        clearChargeState()
    }

    /**
     * Resets and centers active dice on the tray surface and clears the previous roll state.
     */
    fun resetDice() {
        physicsWorld.resetAndCenter()
        val currentCount = physicsWorld.getDiceCount()
        _uiState.update { current ->
            current.copy(
                diceCount = currentCount,
                rollStatus = RollStatus.READY,
                results = emptyList(),
                totalSum = null,
                chargeState = RollChargeState()
            )
        }
    }

    private fun clearChargeState() {
        if (!_uiState.value.chargeState.isCharging) return
        _uiState.update { current ->
            current.copy(chargeState = RollChargeState())
        }
    }

    override fun onRollStarted(diceCount: DiceCount) {
        _uiState.update { current ->
            current.copy(
                diceCount = diceCount,
                rollStatus = RollStatus.ROLLING,
                results = emptyList(),
                totalSum = null,
                rollGeneration = current.rollGeneration + 1L
            )
        }
    }

    override fun onRollSettled(diceCount: DiceCount, results: List<DieResult>) {
        _uiState.update { current ->
            current.copy(
                diceCount = diceCount,
                rollStatus = RollStatus.SETTLED,
                results = results,
                totalSum = computeTotal(diceCount, results)
            )
        }
    }

    override fun onCleared() {
        physicsWorld.listener = null
        super.onCleared()
    }

    private fun computeTotal(diceCount: DiceCount, results: List<DieResult>): Int? {
        return if (diceCount == DiceCount.TWO && results.size == 2) {
            results.sumOf { it.faceValue }
        } else {
            null
        }
    }

    companion object {
        const val DEFAULT_ROLL_COOLDOWN_MS: Long = 350L
        const val SWIPE_POWER_LEVEL: Int = 3

        /**
         * Maps press-and-hold duration (0..1665 ms, 1/3s per level) into 5 discrete throw force levels:
         * - 0..332 ms -> Level 1 (Normal)
         * - 333..665 ms -> Level 2 (Firm)
         * - 666..998 ms -> Level 3 (Strong)
         * - 999..1331 ms -> Level 4 (Hard)
         * - 1332..1665 ms -> Level 5 (MAX)
         */
        fun powerLevelForHoldMs(holdDurationMs: Long): Int {
            val clamped = holdDurationMs.coerceIn(0L, RollChargeState.MAX_HOLD_DURATION_MS)
            val rawLevel = (clamped / RollChargeState.LEVEL_STEP_DURATION_MS).toInt() + 1
            return rawLevel.coerceIn(
                RollChargeState.MIN_POWER_LEVEL,
                RollChargeState.MAX_POWER_LEVEL
            )
        }
    }
}
