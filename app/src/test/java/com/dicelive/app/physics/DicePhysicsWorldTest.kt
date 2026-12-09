package com.dicelive.app.physics

import com.dicelive.app.model.DiceCount
import com.dicelive.app.model.DieResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

class DicePhysicsWorldTest {

    @Test
    fun `single die roll settles within bounds and reports valid face`() {
        val world = DicePhysicsWorld(random = Random(42))
        world.setDiceCount(DiceCount.ONE)

        var startedCount: DiceCount? = null
        var settledResults: List<DieResult>? = null

        world.listener = object : DicePhysicsWorld.Listener {
            override fun onRollStarted(diceCount: DiceCount) {
                startedCount = diceCount
            }

            override fun onRollSettled(diceCount: DiceCount, results: List<DieResult>) {
                settledResults = results
            }
        }

        world.roll()
        assertEquals(DiceCount.ONE, startedCount)
        assertTrue(world.isRolling())

        stepUntilSettled(world)

        assertFalse("Roll should have finished", world.isRolling())
        assertNotNull("Listener should receive settled results", settledResults)
        assertEquals(1, settledResults!!.size)
        assertTrue(settledResults!![0].faceValue in 1..6)

        val transforms = world.snapshotRenderTransforms()
        assertEquals(1, transforms.size)
        val die = transforms[0]
        assertTrue("Die X out of bounds: ${die.posX}", abs(die.posX) <= world.trayHalfWidth)
        assertTrue("Die Z out of bounds: ${die.posZ}", abs(die.posZ) <= world.trayHalfDepth)
        assertEquals(die.halfSize, die.posY, 0.02f)
    }

    @Test
    fun `two dice roll across multiple seeds settles without overlap or escaping tray`() {
        for (seed in 1..6) {
            val world = DicePhysicsWorld(random = Random(seed * 97))
            world.setDiceCount(DiceCount.TWO)

            var settledResults: List<DieResult>? = null
            world.listener = object : DicePhysicsWorld.Listener {
                override fun onRollStarted(diceCount: DiceCount) = Unit
                override fun onRollSettled(diceCount: DiceCount, results: List<DieResult>) {
                    settledResults = results
                }
            }

            world.roll()
            stepUntilSettled(world)

            assertFalse("Seed $seed did not settle in time", world.isRolling())
            assertNotNull(settledResults)
            assertEquals(2, settledResults!!.size)
            settledResults!!.forEach { result ->
                assertTrue(result.faceValue in 1..6)
            }

            val transforms = world.snapshotRenderTransforms()
            assertEquals(2, transforms.size)
            for (t in transforms) {
                assertTrue("Seed $seed X out of bounds: ${t.posX}", abs(t.posX) <= world.trayHalfWidth + 0.01f)
                assertTrue("Seed $seed Z out of bounds: ${t.posZ}", abs(t.posZ) <= world.trayHalfDepth + 0.01f)
                assertEquals(t.halfSize, t.posY, 0.03f)
            }

            val dx = transforms[0].posX - transforms[1].posX
            val dz = transforms[0].posZ - transforms[1].posZ
            val dist = sqrt(dx * dx + dz * dz)
            assertTrue(
                "Seed $seed dice overlapped after settling (dist=$dist)",
                dist >= transforms[0].halfSize * 1.85f
            )
        }
    }

    @Test
    fun `switching from one die to two spawns second die with non-overlapping clearance`() {
        val world = DicePhysicsWorld(random = Random(7))
        world.setDiceCount(DiceCount.ONE)
        assertEquals(1, world.snapshotRenderTransforms().size)

        world.setDiceCount(DiceCount.TWO)
        val transforms = world.snapshotRenderTransforms()
        assertEquals(2, transforms.size)

        val dx = transforms[0].posX - transforms[1].posX
        val dz = transforms[0].posZ - transforms[1].posZ
        val dist = sqrt(dx * dx + dz * dz)
        assertTrue("Expected clearance >= 1.2f, got $dist", dist >= 1.2f)
    }

    @Test
    fun `rapidly toggling dice count mid-roll stays safe and settles with final count`() {
        val world = DicePhysicsWorld(random = Random(123))
        var lastSettledCount: DiceCount? = null
        var lastSettledResults: List<DieResult>? = null

        world.listener = object : DicePhysicsWorld.Listener {
            override fun onRollStarted(diceCount: DiceCount) = Unit
            override fun onRollSettled(diceCount: DiceCount, results: List<DieResult>) {
                lastSettledCount = diceCount
                lastSettledResults = results
            }
        }

        world.roll()
        repeat(15) { world.step(1f / 60f) }
        world.setDiceCount(DiceCount.ONE)
        repeat(10) { world.step(1f / 60f) }
        world.setDiceCount(DiceCount.TWO)
        repeat(10) { world.step(1f / 60f) }
        world.setDiceCount(DiceCount.ONE)

        stepUntilSettled(world)

        assertFalse(world.isRolling())
        assertEquals(DiceCount.ONE, lastSettledCount)
        assertEquals(1, lastSettledResults?.size)
        assertEquals(1, world.snapshotRenderTransforms().size)
    }

    @Test
    fun `resetAndCenter stops active roll and centers dice cleanly`() {
        val world = DicePhysicsWorld(random = Random(55))
        world.setDiceCount(DiceCount.ONE)
        world.roll()
        repeat(10) { world.step(1f / 60f) }
        assertTrue(world.isRolling())

        world.resetAndCenter()
        assertFalse(world.isRolling())

        val die = world.snapshotRenderTransforms().single()
        assertEquals(0f, die.posX, 1e-4f)
        assertEquals(0f, die.posZ, 1e-4f)
        assertEquals(die.halfSize, die.posY, 1e-4f)
    }

    @Test
    fun `all five roll power levels stay inside tray and settle cleanly`() {
        for (powerLevel in 1..5) {
            val world = DicePhysicsWorld(random = Random(200 + powerLevel))
            world.setDiceCount(DiceCount.TWO)

            var settledResults: List<DieResult>? = null
            world.listener = object : DicePhysicsWorld.Listener {
                override fun onRollStarted(diceCount: DiceCount) = Unit
                override fun onRollSettled(diceCount: DiceCount, results: List<DieResult>) {
                    settledResults = results
                }
            }

            world.roll(powerLevel = powerLevel)
            stepUntilSettled(world, maxSeconds = 10f)

            assertFalse("Power level $powerLevel did not settle", world.isRolling())
            assertNotNull(settledResults)
            assertEquals(2, settledResults!!.size)

            val transforms = world.snapshotRenderTransforms()
            for (t in transforms) {
                assertTrue("Level $powerLevel X out of bounds: ${t.posX}", abs(t.posX) <= world.trayHalfWidth + 0.01f)
                assertTrue("Level $powerLevel Z out of bounds: ${t.posZ}", abs(t.posZ) <= world.trayHalfDepth + 0.01f)
                assertEquals(t.halfSize, t.posY, 0.03f)
            }
        }
    }

    @Test
    fun `settling a die never jumps orientation or swaps faces when stopping`() {
        val dt = 1f / 60f
        for (seed in 1..15) {
            val world = DicePhysicsWorld(random = Random(seed * 31))
            world.setDiceCount(DiceCount.ONE)
            world.roll(powerLevel = (seed % 5) + 1)

            var prev = world.snapshotRenderTransforms().single()
            var prevFace = world.readCurrentResults().single().faceValue
            var elapsed = 0f
            while (world.isRolling() && elapsed < 10f) {
                prev = world.snapshotRenderTransforms().single()
                prevFace = world.readCurrentResults().single().faceValue
                world.step(dt)
                elapsed += dt
            }

            assertFalse("Seed $seed did not settle", world.isRolling())
            val finalTransform = world.snapshotRenderTransforms().single()
            val finalFace = world.readCurrentResults().single().faceValue

            assertEquals("Top face must not change on final settle frame (seed=$seed)", prevFace, finalFace)

            // Quaternion dot product near 1.0 proves zero yaw jump or sudden rotation on stop
            val quatDot = abs(
                prev.quatX * finalTransform.quatX +
                    prev.quatY * finalTransform.quatY +
                    prev.quatZ * finalTransform.quatZ +
                    prev.quatW * finalTransform.quatW
            )
            assertTrue(
                "Seed $seed jumped orientation on settle (quatDot=$quatDot)",
                quatDot > 0.999f
            )
        }
    }

    @Test
    fun `directional swipe roll at strong level settles cleanly inside tray`() {
        val directions = listOf(1f to 0f, -1f to 0f, 0f to -1f, 0.7f to -0.7f)
        for ((index, dir) in directions.withIndex()) {
            val world = DicePhysicsWorld(random = Random(400 + index))
            world.setDiceCount(DiceCount.TWO)

            var settledResults: List<DieResult>? = null
            world.listener = object : DicePhysicsWorld.Listener {
                override fun onRollStarted(diceCount: DiceCount) = Unit
                override fun onRollSettled(diceCount: DiceCount, results: List<DieResult>) {
                    settledResults = results
                }
            }

            world.roll(powerLevel = 3, throwDirX = dir.first, throwDirZ = dir.second)
            stepUntilSettled(world, maxSeconds = 10f)

            assertFalse("Swipe direction $dir did not settle", world.isRolling())
            assertNotNull(settledResults)
            assertEquals(2, settledResults!!.size)
            for (t in world.snapshotRenderTransforms()) {
                assertTrue(abs(t.posX) <= world.trayHalfWidth + 0.01f)
                assertTrue(abs(t.posZ) <= world.trayHalfDepth + 0.01f)
                assertEquals(t.halfSize, t.posY, 0.03f)
            }
        }
    }

    private fun stepUntilSettled(world: DicePhysicsWorld, maxSeconds: Float = 8f) {
        val dt = 1f / 60f
        var elapsed = 0f
        while (world.isRolling() && elapsed < maxSeconds) {
            world.step(dt)
            elapsed += dt
        }
    }
}
