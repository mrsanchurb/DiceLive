package com.dicelive.app.ui

import com.dicelive.app.model.DiceCount
import com.dicelive.app.model.RollStatus
import com.dicelive.app.physics.DicePhysicsWorld
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DiceViewModelTest {

    @Test
    fun `initial state starts ready with two dice and no total`() {
        val vm = DiceViewModel(physicsWorld = DicePhysicsWorld(random = Random(1)))
        val state = vm.uiState.value

        assertEquals(DiceCount.TWO, state.diceCount)
        assertEquals(RollStatus.READY, state.rollStatus)
        assertTrue(state.results.isEmpty())
        assertNull(state.totalSum)
    }

    @Test
    fun `rolling two dice computes accurate total sum when settled`() {
        var nowMs = 1_000L
        val world = DicePhysicsWorld(random = Random(11))
        val vm = DiceViewModel(physicsWorld = world, timeProvider = { nowMs })

        vm.rollDice()
        assertEquals(RollStatus.ROLLING, vm.uiState.value.rollStatus)
        assertTrue(vm.uiState.value.results.isEmpty())
        assertNull(vm.uiState.value.totalSum)

        stepWorldUntilSettled(world)

        val settled = vm.uiState.value
        assertEquals(RollStatus.SETTLED, settled.rollStatus)
        assertEquals(2, settled.results.size)
        val expectedSum = settled.results[0].faceValue + settled.results[1].faceValue
        assertEquals(expectedSum, settled.totalSum)
    }

    @Test
    fun `rolling one die shows single value and leaves totalSum null`() {
        var nowMs = 1_000L
        val world = DicePhysicsWorld(random = Random(29))
        val vm = DiceViewModel(physicsWorld = world, timeProvider = { nowMs })

        vm.selectDiceCount(DiceCount.ONE)
        vm.rollDice()
        stepWorldUntilSettled(world)

        val settled = vm.uiState.value
        assertEquals(DiceCount.ONE, settled.diceCount)
        assertEquals(RollStatus.SETTLED, settled.rollStatus)
        assertEquals(1, settled.results.size)
        assertTrue(settled.results[0].faceValue in 1..6)
        assertNull(settled.totalSum)
    }

    @Test
    fun `roll cooldown ignores rapid duplicate roll triggers`() {
        var nowMs = 5_000L
        val world = DicePhysicsWorld(random = Random(3))
        val vm = DiceViewModel(
            physicsWorld = world,
            rollCooldownMs = 400L,
            timeProvider = { nowMs }
        )

        vm.rollDice()
        val firstGen = vm.uiState.value.rollGeneration

        // Within cooldown: should be ignored
        nowMs += 150L
        vm.rollDice()
        assertEquals(firstGen, vm.uiState.value.rollGeneration)

        // Past cooldown: should trigger new roll
        nowMs += 300L
        vm.rollDice()
        assertEquals(firstGen + 1L, vm.uiState.value.rollGeneration)
    }

    @Test
    fun `resetDice clears results and returns to ready status`() {
        var nowMs = 1_000L
        val world = DicePhysicsWorld(random = Random(77))
        val vm = DiceViewModel(physicsWorld = world, timeProvider = { nowMs })

        vm.rollDice()
        stepWorldUntilSettled(world)
        assertEquals(RollStatus.SETTLED, vm.uiState.value.rollStatus)

        vm.resetDice()
        val state = vm.uiState.value
        assertEquals(RollStatus.READY, state.rollStatus)
        assertTrue(state.results.isEmpty())
        assertNull(state.totalSum)
    }

    @Test
    fun `powerLevelForHoldMs maps third-second steps across five levels up to max`() {
        assertEquals(1, DiceViewModel.powerLevelForHoldMs(0L))
        assertEquals(1, DiceViewModel.powerLevelForHoldMs(332L))
        assertEquals(2, DiceViewModel.powerLevelForHoldMs(333L))
        assertEquals(2, DiceViewModel.powerLevelForHoldMs(665L))
        assertEquals(3, DiceViewModel.powerLevelForHoldMs(666L))
        assertEquals(4, DiceViewModel.powerLevelForHoldMs(1_000L))
        assertEquals(5, DiceViewModel.powerLevelForHoldMs(1_332L))
        assertEquals(5, DiceViewModel.powerLevelForHoldMs(1_665L))
        assertEquals(5, DiceViewModel.powerLevelForHoldMs(5_000L))
    }

    @Test
    fun `charge update release and cancel manage chargeState and trigger roll`() {
        var nowMs = 2_000L
        val world = DicePhysicsWorld(random = Random(88))
        val vm = DiceViewModel(physicsWorld = world, timeProvider = { nowMs })

        vm.onChargeUpdated(holdDurationMs = 833L)
        assertTrue(vm.uiState.value.chargeState.isCharging)
        assertEquals(3, vm.uiState.value.chargeState.powerLevel)
        assertEquals(833f / 1_665f, vm.uiState.value.chargeState.progress, 0.001f)

        vm.onChargeCancelled()
        assertEquals(false, vm.uiState.value.chargeState.isCharging)
        assertEquals(RollStatus.READY, vm.uiState.value.rollStatus)

        vm.onChargeUpdated(holdDurationMs = 1_665L)
        assertEquals(5, vm.uiState.value.chargeState.powerLevel)
        assertEquals(1.0f, vm.uiState.value.chargeState.progress, 0.001f)

        vm.onChargeReleased(holdDurationMs = 1_665L)
        assertEquals(false, vm.uiState.value.chargeState.isCharging)
        assertEquals(RollStatus.ROLLING, vm.uiState.value.rollStatus)
    }

    @Test
    fun `rollBySwipe triggers strong directional roll and settles with total`() {
        val nowMs = 3_000L
        val world = DicePhysicsWorld(random = Random(99))
        val vm = DiceViewModel(physicsWorld = world, timeProvider = { nowMs })

        vm.rollBySwipe(dirX = 0.6f, dirZ = -0.8f)
        assertEquals(RollStatus.ROLLING, vm.uiState.value.rollStatus)

        stepWorldUntilSettled(world)
        val settled = vm.uiState.value
        assertEquals(RollStatus.SETTLED, settled.rollStatus)
        assertEquals(2, settled.results.size)
        assertEquals(settled.results[0].faceValue + settled.results[1].faceValue, settled.totalSum)
    }

    private fun stepWorldUntilSettled(world: DicePhysicsWorld) {
        val dt = 1f / 60f
        var elapsed = 0f
        while (world.isRolling() && elapsed < 8f) {
            world.step(dt)
            elapsed += dt
        }
    }
}
