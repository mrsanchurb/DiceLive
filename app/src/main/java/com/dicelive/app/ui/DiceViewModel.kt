package com.dicelive.app.ui

import androidx.lifecycle.ViewModel
import com.dicelive.app.model.DiceCount
import com.dicelive.app.model.DiceUiState
import com.dicelive.app.model.DieResult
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
     * Triggers a 3D physics roll (from Roll button, tray tap, or shake) with a brief debounce.
     */
    fun rollDice() {
        val now = timeProvider()
        if (now - lastRollTriggerMs < rollCooldownMs) return
        lastRollTriggerMs = now
        physicsWorld.roll()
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
                totalSum = null
            )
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
    }
}
