package com.dicelive.app.physics

import com.dicelive.app.model.DiceCount
import com.dicelive.app.model.DieRenderTransform
import com.dicelive.app.model.DieResult
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure Kotlin 3D rigid-body physics world managing 1 or 2 D6 dice inside a bounded tray.
 *
 * All public operations are synchronized via [worldLock] so the UI/ViewModel thread
 * and the OpenGL simulation thread can safely switch dice counts, trigger rolls, or reset
 * even mid-roll without race conditions or overlapping dice.
 */
class DicePhysicsWorld(
    val trayHalfWidth: Float = DEFAULT_TRAY_HALF_WIDTH,
    val trayHalfDepth: Float = DEFAULT_TRAY_HALF_DEPTH,
    private val random: Random = Random.Default
) {
    interface Listener {
        fun onRollStarted(diceCount: DiceCount)
        fun onRollSettled(diceCount: DiceCount, results: List<DieResult>)
    }

    private val worldLock = Any()
    private val solver = CollisionSolver(trayHalfWidth = trayHalfWidth, trayHalfDepth = trayHalfDepth)
    private val dicePool = listOf(DieBody(id = 0), DieBody(id = 1))

    private var activeDiceCount: DiceCount = DiceCount.TWO
    private var isRollActive: Boolean = false
    private var timeAccumulator: Float = 0f
    private var rollElapsedTime: Float = 0f

    private val tempTopNormal = Vec3()
    private val tempAlignTorque = Vec3()

    @Volatile
    var listener: Listener? = null

    init {
        resetDiceInternal()
    }

    fun getDiceCount(): DiceCount = synchronized(worldLock) { activeDiceCount }

    fun isRolling(): Boolean = synchronized(worldLock) { isRollActive }

    /**
     * Switches between 1 die and 2 dice safely at any time (idle or mid-roll).
     * - 2 -> 1: hides the second die cleanly.
     * - 1 -> 2: spawns the second die with guaranteed non-overlapping spacing.
     */
    fun setDiceCount(newCount: DiceCount): List<DieResult> {
        var settledCallback: Pair<DiceCount, List<DieResult>>? = null
        val results = synchronized(worldLock) {
            if (activeDiceCount == newCount) {
                return@synchronized readCurrentResultsLocked()
            }
            val previousCount = activeDiceCount
            activeDiceCount = newCount

            if (previousCount == DiceCount.ONE && newCount == DiceCount.TWO) {
                spawnSecondDieWithoutOverlapLocked()
                if (isRollActive) {
                    // Give the newly added die a toss so both dice settle together cleanly
                    applyThrowImpulseLocked(dicePool[1], laneSign = 1f)
                    dicePool[1].wakeUp()
                }
            } else if (previousCount == DiceCount.TWO && newCount == DiceCount.ONE) {
                // Put second die back to clean resting state off-stage
                dicePool[1].resetToRest(posX = SPAWN_OFFSET_X, posZ = 0f, faceUp = 6)
                // If die 0 had already settled while waiting on die 1, complete the roll cleanly
                if (isRollActive && dicePool[0].isSleeping) {
                    val finished = finishRollLocked()
                    settledCallback = activeDiceCount to finished
                }
            }

            readCurrentResultsLocked()
        }

        settledCallback?.let { (count, settledResults) ->
            listener?.onRollSettled(count, settledResults)
        }
        return results
    }

    /**
     * Launches all active dice upward and forward (or along an optional swipe direction)
     * with randomized spin (torque).
     *
     * @param powerLevel Throw strength from 1 (normal single tap) to 5 (max hold).
     * @param throwDirX Optional world-X swipe direction component.
     * @param throwDirZ Optional world-Z swipe direction component.
     */
    fun roll(
        powerLevel: Int = 1,
        throwDirX: Float? = null,
        throwDirZ: Float? = null
    ) {
        val clampedLevel = powerLevel.coerceIn(1, 5)
        val hasDirection = throwDirX != null && throwDirZ != null &&
            (throwDirX * throwDirX + throwDirZ * throwDirZ) > 1e-4f

        val dirLen = if (hasDirection) {
            kotlin.math.sqrt(throwDirX!! * throwDirX + throwDirZ!! * throwDirZ)
        } else {
            1f
        }
        val normDirX = if (hasDirection) throwDirX!! / dirLen else 0f
        val normDirZ = if (hasDirection) throwDirZ!! / dirLen else -1f

        val activeCountSnapshot = synchronized(worldLock) {
            val count = activeDiceCount.value
            val baseAngle = randomRange(-0.45f, 0.45f)

            for (i in 0 until count) {
                val die = dicePool[i]
                val laneSign = if (count == 1) 0f else if (i == 0) -1f else 1f

                if (hasDirection) {
                    // Place dice slightly behind the swipe vector so they sweep cleanly across the tray
                    val perpX = -normDirZ
                    val perpZ = normDirX
                    val laneOffset = if (count == 1) 0f else laneSign * 0.95f
                    val startX = (-normDirX * 1.15f + perpX * laneOffset)
                        .coerceIn(-(trayHalfWidth - 0.85f), trayHalfWidth - 0.85f)
                    val startZ = (-normDirZ * 1.35f + perpZ * laneOffset)
                        .coerceIn(-(trayHalfDepth - 0.85f), trayHalfDepth - 0.85f)
                    val startY = 1.35f + i * 0.25f

                    die.position.set(startX, startY, startZ)
                    randomizeOrientationLocked(die)
                    applyDirectionalThrowImpulseLocked(die, normDirX, normDirZ, clampedLevel)
                } else {
                    val startX = if (count == 1) {
                        randomRange(-0.4f, 0.4f)
                    } else {
                        laneSign * 1.15f + randomRange(-0.15f, 0.15f)
                    }
                    val startZ = trayHalfDepth * 0.45f + randomRange(-0.25f, 0.25f)
                    val startY = 1.45f + i * 0.28f

                    die.position.set(startX, startY, startZ)
                    randomizeOrientationLocked(die)
                    applyThrowImpulseLocked(die, laneSign, baseAngle, clampedLevel)
                }
                die.wakeUp()
            }

            isRollActive = true
            rollElapsedTime = 0f
            timeAccumulator = 0f
            activeDiceCount
        }

        listener?.onRollStarted(activeCountSnapshot)
    }

    /**
     * Resets and centers active dice neatly on the tray surface.
     */
    fun resetAndCenter(): List<DieResult> = synchronized(worldLock) {
        resetDiceInternal()
        readCurrentResultsLocked()
    }

    /**
     * Advances the physics simulation using fixed-timestep sub-stepping.
     * Safe to call from a render loop with variable frame deltas (clamped for stability).
     */
    fun step(deltaSeconds: Float) {
        val clampedDelta = deltaSeconds.coerceIn(0f, MAX_FRAME_DELTA)
        if (clampedDelta <= 0f) return

        var settledSnapshot: Pair<DiceCount, List<DieResult>>? = null

        synchronized(worldLock) {
            if (!isRollActive) return

            timeAccumulator += clampedDelta
            var subSteps = 0
            while (timeAccumulator >= FIXED_DT && subSteps < MAX_SUBSTEPS_PER_FRAME) {
                stepFixedLocked(FIXED_DT)
                timeAccumulator -= FIXED_DT
                subSteps++
            }

            if (isRollActive && areAllActiveDiceSettledLocked()) {
                val results = finishRollLocked()
                settledSnapshot = activeDiceCount to results
            }
        }

        settledSnapshot?.let { (count, results) ->
            listener?.onRollSettled(count, results)
        }
    }

    /**
     * Returns an immutable snapshot of active dice transforms for rendering.
     */
    fun snapshotRenderTransforms(): List<DieRenderTransform> = synchronized(worldLock) {
        val count = activeDiceCount.value
        List(count) { i -> dicePool[i].toRenderTransform() }
    }

    /**
     * Reads current top face values (1..6) for all active dice.
     */
    fun readCurrentResults(): List<DieResult> = synchronized(worldLock) {
        readCurrentResultsLocked()
    }

    private fun readCurrentResultsLocked(): List<DieResult> {
        val count = activeDiceCount.value
        return List(count) { i ->
            DieResult(dieIndex = i + 1, faceValue = dicePool[i].detectTopFace())
        }
    }

    private fun resetDiceInternal() {
        isRollActive = false
        timeAccumulator = 0f
        rollElapsedTime = 0f

        if (activeDiceCount == DiceCount.ONE) {
            dicePool[0].resetToRest(posX = 0f, posZ = 0f, faceUp = 1)
            dicePool[1].resetToRest(posX = SPAWN_OFFSET_X, posZ = 0f, faceUp = 6)
        } else {
            dicePool[0].resetToRest(posX = -SPAWN_OFFSET_X, posZ = 0f, faceUp = 1)
            dicePool[1].resetToRest(posX = SPAWN_OFFSET_X, posZ = 0f, faceUp = 6)
        }
    }

    private fun spawnSecondDieWithoutOverlapLocked() {
        val die1 = dicePool[0]
        val die2 = dicePool[1]

        // Choose a side opposite die 1 along X with generous clearance (>= 2.1 * die size)
        val candidateX = if (die1.position.x <= 0f) {
            (die1.position.x + 1.85f).coerceAtMost(trayHalfWidth - die2.halfSize - 0.35f)
        } else {
            (die1.position.x - 1.85f).coerceAtLeast(-(trayHalfWidth - die2.halfSize - 0.35f))
        }

        // If X clearance is still tight, offset along Z as well
        val dx = candidateX - die1.position.x
        val candidateZ = if (kotlin.math.abs(dx) < 1.35f) {
            if (die1.position.z <= 0f) {
                (die1.position.z + 1.55f).coerceAtMost(trayHalfDepth - die2.halfSize - 0.35f)
            } else {
                (die1.position.z - 1.55f).coerceAtLeast(-(trayHalfDepth - die2.halfSize - 0.35f))
            }
        } else {
            die1.position.z.coerceIn(-(trayHalfDepth - 1.0f), trayHalfDepth - 1.0f)
        }

        die2.resetToRest(posX = candidateX, posZ = candidateZ, faceUp = random.nextInt(1, 7))
    }

    private fun applyThrowImpulseLocked(
        die: DieBody,
        laneSign: Float,
        baseAngle: Float = 0f,
        powerLevel: Int = 1
    ) {
        val idx = (powerLevel.coerceIn(1, 5) - 1)
        val linearScale = LINEAR_FORCE_SCALES[idx]
        val liftScale = LIFT_FORCE_SCALES[idx]
        val spinScale = SPIN_FORCE_SCALES[idx]

        val forwardSpeed = randomRange(4.4f, 6.8f) * linearScale
        val lateralSpeed = (-laneSign * randomRange(0.4f, 1.4f) + sin(baseAngle) * 1.5f + randomRange(-1.0f, 1.0f)) * linearScale
        val upwardSpeed = randomRange(4.8f, 6.6f) * liftScale

        die.linearVelocity.set(
            lateralSpeed,
            upwardSpeed,
            -forwardSpeed * cos(baseAngle)
        )

        // Strong randomized 3-axis angular velocity scaled by throw power
        die.angularVelocity.set(
            randomSignedSpeed(8.5f, 16.5f) * spinScale,
            randomSignedSpeed(6.0f, 13.5f) * spinScale,
            randomSignedSpeed(8.5f, 16.5f) * spinScale
        )
    }

    private fun applyDirectionalThrowImpulseLocked(
        die: DieBody,
        dirX: Float,
        dirZ: Float,
        powerLevel: Int
    ) {
        val idx = (powerLevel.coerceIn(1, 5) - 1)
        val linearScale = LINEAR_FORCE_SCALES[idx]
        val liftScale = LIFT_FORCE_SCALES[idx]
        val spinScale = SPIN_FORCE_SCALES[idx]

        val speed = randomRange(5.4f, 7.2f) * linearScale
        val jitterX = randomRange(-1.1f, 1.1f)
        val jitterZ = randomRange(-1.1f, 1.1f)
        val upwardSpeed = randomRange(4.4f, 6.0f) * liftScale

        die.linearVelocity.set(
            dirX * speed + jitterX,
            upwardSpeed,
            dirZ * speed + jitterZ
        )

        // Forward rolling tumble bias aligned with swipe direction + random 3-axis spin
        val rollSpin = randomRange(10.0f, 15.5f) * spinScale
        die.angularVelocity.set(
            dirZ * rollSpin + randomRange(-4.5f, 4.5f),
            randomSignedSpeed(6.0f, 13.0f) * spinScale,
            -dirX * rollSpin + randomRange(-4.5f, 4.5f)
        )
    }

    private fun randomizeOrientationLocked(die: DieBody) {
        // Uniform-ish random quaternion via random axis & angle composed twice
        val ax = randomRange(-1f, 1f)
        val ay = randomRange(-1f, 1f)
        val az = randomRange(-1f, 1f)
        val q1 = Quat().setFromAxisAngle(ax, ay, az, randomRange(0f, (2.0 * PI).toFloat()))
        val q2 = Quat().setFromAxisAngle(
            randomRange(-1f, 1f),
            randomRange(-1f, 1f),
            randomRange(-1f, 1f),
            randomRange(0f, (2.0 * PI).toFloat())
        )
        Quat.multiply(q1, q2, die.orientation).normalize()
    }

    private fun stepFixedLocked(dt: Float) {
        rollElapsedTime += dt
        val count = activeDiceCount.value

        // 1. Integrate forces (gravity + air damping) and positions/orientations
        for (i in 0 until count) {
            val die = dicePool[i]
            if (die.isSleeping) continue

            die.linearVelocity.y += GRAVITY * dt

            // Subtle air drag
            val airLinDamp = 1f - 0.18f * dt
            val airAngDamp = 1f - 0.25f * dt
            die.linearVelocity.scale(airLinDamp)
            die.angularVelocity.scale(airAngDamp)

            die.position.addScaled(die.linearVelocity, dt)
            die.orientation.integrateAngularVelocity(die.angularVelocity, dt)
        }

        // 2. Resolve collisions (tray walls/floor + die-vs-die)
        val touchedFloor = BooleanArray(count)
        for (iter in 0 until SOLVER_ITERATIONS) {
            for (i in 0 until count) {
                val die = dicePool[i]
                if (!die.isSleeping || count == 2) {
                    if (solver.resolveTrayCollisions(die)) {
                        touchedFloor[i] = true
                    }
                }
            }
            if (count == 2) {
                solver.resolveDieVsDie(dicePool[0], dicePool[1])
            }
        }

        // 3. Apply ground damping, anti-cocked stabilization, and sleep checks
        for (i in 0 until count) {
            val die = dicePool[i]
            if (die.isSleeping) continue

            if (touchedFloor[i]) {
                // Additional rolling/surface friction damping so dice settle crisply
                val groundLinDamp = (1f - 1.6f * dt).coerceAtLeast(0f)
                val groundAngDamp = (1f - 2.1f * dt).coerceAtLeast(0f)
                die.linearVelocity.x *= groundLinDamp
                die.linearVelocity.z *= groundLinDamp
                die.angularVelocity.scale(groundAngDamp)
            }

            val vx = die.linearVelocity.x
            val vy = die.linearVelocity.y
            val vz = die.linearVelocity.z
            val horizLinSq = vx * vx + vz * vz
            val linSq = horizLinSq + vy * vy
            val angSq = die.angularVelocity.lengthSq()
            val topAlignment = die.topFaceUpAlignment()
            val isNearFloor = die.position.y <= die.halfSize + 0.08f

            // Smoothly settle any small residual tilt onto the nearest face without overshooting
            if (isNearFloor && horizLinSq < 0.08f && kotlin.math.abs(vy) < 0.35f && angSq < 0.6f && topAlignment < 0.9998f) {
                die.getTopFaceWorldNormal(tempTopNormal)
                // torque = topNormal x worldUp(0, 1, 0) = (-topNormal.z, 0, topNormal.x)
                tempAlignTorque.set(-tempTopNormal.z, 0f, tempTopNormal.x)
                die.angularVelocity.addScaled(tempAlignTorque, 18f * dt)
                // Extra angular damping while settling flat so it never overshoots onto another face
                val settleAngDamp = (1f - 6.0f * dt).coerceAtLeast(0f)
                die.angularVelocity.scale(settleAngDamp)
            }

            // If stacked/elevated on top of the other die and nearly stationary, nudge sideways so it slides off
            if (!isNearFloor && linSq < 0.04f && angSq < 0.25f) {
                die.elevatedStuckTimer += dt
                if (die.elevatedStuckTimer > 0.22f) {
                    val pushX = if (die.position.x >= 0f) -1.2f else 1.2f
                    val pushZ = if (die.position.z >= 0f) -0.8f else 0.8f
                    die.linearVelocity.x += pushX
                    die.linearVelocity.z += pushZ
                    die.angularVelocity.x += 2.5f
                    die.elevatedStuckTimer = 0f
                }
            } else {
                die.elevatedStuckTimer = 0f
            }

            // Sleep/settle only once truly flat and still so stopping has zero visual snap.
            // Check horizontal speed separately because single-substep resting gravity adds ~0.10 u/s to vy.
            val isVerticallyResting = kotlin.math.abs(vy) < SLEEP_VERT_VEL_MAX
            if (isNearFloor && horizLinSq < SLEEP_HORIZ_VEL_SQ && isVerticallyResting && angSq < SLEEP_ANG_VEL_SQ && topAlignment > 0.996f) {
                die.settleTimer += dt
                if (die.settleTimer >= SETTLE_HOLD_SECONDS) {
                    snapDieFlatLocked(die)
                }
            } else {
                die.settleTimer = 0f
            }

            // Absolute safety timeout so a roll can never hang indefinitely
            if (rollElapsedTime >= MAX_ROLL_SECONDS && isNearFloor) {
                snapDieFlatLocked(die)
            }
        }
    }

    /**
     * Removes any sub-degree residual tilt using the exact shortest-arc quaternion to world up (+Y),
     * preserving the die's exact top face, side faces, and yaw with zero visual jump.
     */
    private fun snapDieFlatLocked(die: DieBody) {
        die.getTopFaceWorldNormal(tempTopNormal)
        val nx = tempTopNormal.x
        val ny = tempTopNormal.y
        val nz = tempTopNormal.z

        // Shortest-arc quaternion from topNormal -> (0, 1, 0):
        // q = normalize(cross(n, up), 1 + dot(n, up)) = normalize(-nz, 0, nx, 1 + ny)
        if (ny < 0.999999f && ny > -0.999f) {
            val alignQuat = Quat(-nz, 0f, nx, 1f + ny).normalize()
            Quat.multiply(alignQuat, die.orientation, die.orientation).normalize()
        }

        die.position.y = die.halfSize
        die.linearVelocity.set(0f, 0f, 0f)
        die.angularVelocity.set(0f, 0f, 0f)
        die.isSleeping = true
        die.updateWorldVertices()

        // Ensure all rotated corners stay cleanly inside the tray walls
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        for (v in die.worldVertices) {
            if (v.x < minX) minX = v.x
            if (v.x > maxX) maxX = v.x
            if (v.z < minZ) minZ = v.z
            if (v.z > maxZ) maxZ = v.z
        }
        if (minX < -trayHalfWidth) die.position.x += (-trayHalfWidth - minX)
        if (maxX > trayHalfWidth) die.position.x -= (maxX - trayHalfWidth)
        if (minZ < -trayHalfDepth) die.position.z += (-trayHalfDepth - minZ)
        if (maxZ > trayHalfDepth) die.position.z -= (maxZ - trayHalfDepth)
        die.updateWorldVertices()
    }

    private fun areAllActiveDiceSettledLocked(): Boolean {
        val count = activeDiceCount.value
        for (i in 0 until count) {
            if (!dicePool[i].isSleeping) return false
        }
        return true
    }

    private fun finishRollLocked(): List<DieResult> {
        isRollActive = false
        return readCurrentResultsLocked()
    }

    private fun randomRange(minVal: Float, maxVal: Float): Float {
        return minVal + random.nextFloat() * (maxVal - minVal)
    }

    private fun randomSignedSpeed(minMag: Float, maxMag: Float): Float {
        val mag = randomRange(minMag, maxMag)
        return if (random.nextBoolean()) mag else -mag
    }

    companion object {
        const val DEFAULT_TRAY_HALF_WIDTH: Float = 2.6f
        const val DEFAULT_TRAY_HALF_DEPTH: Float = 3.8f
        private const val SPAWN_OFFSET_X: Float = 1.05f

        private const val GRAVITY: Float = -24.0f
        private const val FIXED_DT: Float = 1f / 240f
        private const val MAX_FRAME_DELTA: Float = 0.05f
        private const val MAX_SUBSTEPS_PER_FRAME: Int = 24
        private const val SOLVER_ITERATIONS: Int = 4

        // Power level 1 (normal tap) through level 5 (5-second max hold)
        private val LINEAR_FORCE_SCALES = floatArrayOf(1.00f, 1.32f, 1.68f, 2.08f, 2.55f)
        private val LIFT_FORCE_SCALES = floatArrayOf(1.00f, 1.15f, 1.32f, 1.50f, 1.72f)
        private val SPIN_FORCE_SCALES = floatArrayOf(1.00f, 1.25f, 1.55f, 1.88f, 2.25f)

        private const val SLEEP_HORIZ_VEL_SQ: Float = 0.004f
        private const val SLEEP_VERT_VEL_MAX: Float = 0.18f
        private const val SLEEP_ANG_VEL_SQ: Float = 0.025f
        private const val SETTLE_HOLD_SECONDS: Float = 0.16f
        private const val MAX_ROLL_SECONDS: Float = 6.5f
    }
}
