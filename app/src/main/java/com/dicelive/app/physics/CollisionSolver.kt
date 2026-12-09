package com.dicelive.app.physics

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Resolves rigid-body collisions between dice and tray boundaries (floor + 4 walls),
 * as well as 3D OBB-vs-OBB (SAT) collisions between two dice.
 */
class CollisionSolver(
    private val trayHalfWidth: Float,
    private val trayHalfDepth: Float,
    private val ceilingHeight: Float = 6.2f,
    private val floorRestitution: Float = 0.42f,
    private val wallRestitution: Float = 0.56f,
    private val dieRestitution: Float = 0.48f,
    private val floorFriction: Float = 0.55f,
    private val wallFriction: Float = 0.35f,
    private val dieFriction: Float = 0.40f
) {
    // Reusable scratch buffers to keep physics allocation-free per substep
    private val penetratingIndices = IntArray(8)
    private val axesA = Array(3) { Vec3() }
    private val axesB = Array(3) { Vec3() }
    private val testAxis = Vec3()
    private val bestAxis = Vec3()
    private val deltaPos = Vec3()
    private val contactPoint = Vec3()
    private val rA = Vec3()
    private val rB = Vec3()

    /**
     * Resolves collisions of a die against the tray floor (y = 0) and all 4 walls.
     * Returns true if the die touched the floor during this step.
     */
    fun resolveTrayCollisions(die: DieBody): Boolean {
        die.updateWorldVertices()
        var touchedFloor = false

        // Floor plane: y >= 0, normal (0, 1, 0)
        if (resolvePlane(die, nx = 0f, ny = 1f, nz = 0f, planeOffset = 0f, floorRestitution, floorFriction)) {
            touchedFloor = true
            die.updateWorldVertices()
        }

        // Left wall: x >= -trayHalfWidth, normal (1, 0, 0)
        if (resolvePlane(die, nx = 1f, ny = 0f, nz = 0f, planeOffset = -trayHalfWidth, wallRestitution, wallFriction)) {
            die.updateWorldVertices()
        }

        // Right wall: x <= trayHalfWidth -> -x >= -trayHalfWidth, normal (-1, 0, 0)
        if (resolvePlane(die, nx = -1f, ny = 0f, nz = 0f, planeOffset = -trayHalfWidth, wallRestitution, wallFriction)) {
            die.updateWorldVertices()
        }

        // Back wall: z >= -trayHalfDepth, normal (0, 0, 1)
        if (resolvePlane(die, nx = 0f, ny = 0f, nz = 1f, planeOffset = -trayHalfDepth, wallRestitution, wallFriction)) {
            die.updateWorldVertices()
        }

        // Front wall: z <= trayHalfDepth -> -z >= -trayHalfDepth, normal (0, 0, -1)
        if (resolvePlane(die, nx = 0f, ny = 0f, nz = -1f, planeOffset = -trayHalfDepth, wallRestitution, wallFriction)) {
            die.updateWorldVertices()
        }

        // Invisible ceiling plane: y <= ceilingHeight -> -y >= -ceilingHeight, normal (0, -1, 0)
        // Keeps max-power (Level 5) throws smoothly inside the camera's view.
        if (resolvePlane(die, nx = 0f, ny = -1f, nz = 0f, planeOffset = -ceilingHeight, wallRestitution * 0.6f, 0.1f)) {
            die.updateWorldVertices()
        }

        return touchedFloor
    }

    /**
     * Resolves a single plane defined by `dot(p, n) >= planeOffset`.
     */
    private fun resolvePlane(
        die: DieBody,
        nx: Float,
        ny: Float,
        nz: Float,
        planeOffset: Float,
        restitution: Float,
        friction: Float
    ): Boolean {
        var count = 0
        var maxPenetration = 0f

        for (i in 0 until 8) {
            val v = die.worldVertices[i]
            val signedDist = v.x * nx + v.y * ny + v.z * nz - planeOffset
            if (signedDist < 0f) {
                val pen = -signedDist
                penetratingIndices[count++] = i
                if (pen > maxPenetration) {
                    maxPenetration = pen
                }
            }
        }

        if (count == 0) return false

        // Positional correction to prevent sinking or wall tunneling
        val corr = max(0f, maxPenetration - POSITION_SLOP)
        if (corr > 0f) {
            die.position.x += nx * corr
            die.position.y += ny * corr
            die.position.z += nz * corr
        }

        // Distribute contact impulse evenly across simultaneous penetrating vertices
        val invCount = 1f / count.toFloat()
        val px = die.position.x
        val py = die.position.y
        val pz = die.position.z

        for (c in 0 until count) {
            val v = die.worldVertices[penetratingIndices[c]]
            val rx = v.x - px
            val ry = v.y - py
            val rz = v.z - pz

            // Contact point velocity: v_c = v + omega x r
            val wx = die.angularVelocity.x
            val wy = die.angularVelocity.y
            val wz = die.angularVelocity.z

            val vcx = die.linearVelocity.x + (wy * rz - wz * ry)
            val vcy = die.linearVelocity.y + (wz * rx - wx * rz)
            val vcz = die.linearVelocity.z + (wx * ry - wy * rx)

            val vn = vcx * nx + vcy * ny + vcz * nz
            if (vn >= 0f) continue

            // Zero out bounce on slow resting contacts to eliminate micro-jitter
            val effectiveRestitution = if (-vn < RESTING_VELOCITY_THRESHOLD) 0f else restitution

            // r x n
            val rnx = ry * nz - rz * ny
            val rny = rz * nx - rx * nz
            val rnz = rx * ny - ry * nx

            val denomN = die.invMass + die.invInertia * (rnx * rnx + rny * rny + rnz * rnz)
            if (denomN <= 1e-6f) continue

            val jn = (-(1f + effectiveRestitution) * vn / denomN) * invCount
            die.applyImpulse(nx * jn, ny * jn, nz * jn, rx, ry, rz)

            // Recompute contact velocity for Coulomb friction
            val wx2 = die.angularVelocity.x
            val wy2 = die.angularVelocity.y
            val wz2 = die.angularVelocity.z
            val vcx2 = die.linearVelocity.x + (wy2 * rz - wz2 * ry)
            val vcy2 = die.linearVelocity.y + (wz2 * rx - wx2 * rz)
            val vcz2 = die.linearVelocity.z + (wx2 * ry - wy2 * rx)
            val vn2 = vcx2 * nx + vcy2 * ny + vcz2 * nz

            val vtx = vcx2 - vn2 * nx
            val vty = vcy2 - vn2 * ny
            val vtz = vcz2 - vn2 * nz
            val vtLen = sqrt(vtx * vtx + vty * vty + vtz * vtz)

            if (vtLen > 1e-5f) {
                val tx = vtx / vtLen
                val ty = vty / vtLen
                val tz = vtz / vtLen

                val rtx = ry * tz - rz * ty
                val rty = rz * tx - rx * tz
                val rtz = rx * ty - ry * tx
                val denomT = die.invMass + die.invInertia * (rtx * rtx + rty * rty + rtz * rtz)
                if (denomT > 1e-6f) {
                    val rawJt = (-vtLen / denomT) * invCount
                    val maxFriction = friction * jn
                    val jt = rawJt.coerceIn(-maxFriction, maxFriction)
                    die.applyImpulse(tx * jt, ty * jt, tz * jt, rx, ry, rz)
                }
            }
        }

        return true
    }

    /**
     * Resolves 3D OBB-vs-OBB collision between two dice using the 15-axis Separating Axis Theorem.
     * Returns true if the two dice collided.
     */
    fun resolveDieVsDie(dieA: DieBody, dieB: DieBody): Boolean {
        // Broad-phase bounding sphere rejection (cube bounding radius = sqrt(3) * halfSize)
        val dx = dieB.position.x - dieA.position.x
        val dy = dieB.position.y - dieA.position.y
        val dz = dieB.position.z - dieA.position.z
        val maxDist = (dieA.halfSize + dieB.halfSize) * 1.7321f
        if (dx * dx + dy * dy + dz * dz > maxDist * maxDist) {
            return false
        }

        dieA.orientation.toAxes(axesA[0], axesA[1], axesA[2])
        dieB.orientation.toAxes(axesB[0], axesB[1], axesB[2])
        deltaPos.set(dx, dy, dz)

        var minOverlap = Float.POSITIVE_INFINITY
        var bestAxisIndex = -1 // 0..2 = A face, 3..5 = B face, 6..14 = edge-edge

        // Test 3 face normals of A
        for (i in 0 until 3) {
            val overlap = computeOverlapOnAxis(axesA[i], dieA.halfSize, dieB.halfSize)
            if (overlap <= 0f) return false
            if (overlap < minOverlap) {
                minOverlap = overlap
                bestAxis.set(axesA[i])
                bestAxisIndex = i
            }
        }

        // Test 3 face normals of B
        for (i in 0 until 3) {
            val overlap = computeOverlapOnAxis(axesB[i], dieA.halfSize, dieB.halfSize)
            if (overlap <= 0f) return false
            if (overlap < minOverlap) {
                minOverlap = overlap
                bestAxis.set(axesB[i])
                bestAxisIndex = 3 + i
            }
        }

        // Test 9 edge-edge cross-product axes
        for (i in 0 until 3) {
            for (j in 0 until 3) {
                Vec3.cross(axesA[i], axesB[j], testAxis)
                val lenSq = testAxis.lengthSq()
                if (lenSq < 1e-5f) continue // Parallel edges
                testAxis.scale(1f / sqrt(lenSq))
                val overlap = computeOverlapOnAxis(testAxis, dieA.halfSize, dieB.halfSize)
                if (overlap <= 0f) return false
                // Slight bias toward face axes for stability
                if (overlap < minOverlap * 0.96f) {
                    minOverlap = overlap
                    bestAxis.set(testAxis)
                    bestAxisIndex = 6 + i * 3 + j
                }
            }
        }

        if (bestAxisIndex < 0) return false

        // Ensure collision normal points from A toward B
        if (bestAxis.dot(deltaPos) < 0f) {
            bestAxis.scale(-1f)
        }

        val nx = bestAxis.x
        val ny = bestAxis.y
        val nz = bestAxis.z

        // Wake both bodies if either is moving significantly
        if (!dieA.isSleeping || !dieB.isSleeping) {
            dieA.wakeUp()
            dieB.wakeUp()
        }

        // Positional separation (half each)
        val sep = max(0f, minOverlap - POSITION_SLOP) * 0.5f
        if (sep > 0f) {
            dieA.position.x -= nx * sep
            dieA.position.y -= ny * sep
            dieA.position.z -= nz * sep

            dieB.position.x += nx * sep
            dieB.position.y += ny * sep
            dieB.position.z += nz * sep
        }

        // Estimate contact point from deepest supporting vertices
        dieA.updateWorldVertices()
        dieB.updateWorldVertices()
        estimateContactPoint(dieA, dieB, bestAxis, bestAxisIndex, contactPoint)

        rA.set(
            contactPoint.x - dieA.position.x,
            contactPoint.y - dieA.position.y,
            contactPoint.z - dieA.position.z
        )
        rB.set(
            contactPoint.x - dieB.position.x,
            contactPoint.y - dieB.position.y,
            contactPoint.z - dieB.position.z
        )

        // Contact velocities
        val vAx = dieA.linearVelocity.x + (dieA.angularVelocity.y * rA.z - dieA.angularVelocity.z * rA.y)
        val vAy = dieA.linearVelocity.y + (dieA.angularVelocity.z * rA.x - dieA.angularVelocity.x * rA.z)
        val vAz = dieA.linearVelocity.z + (dieA.angularVelocity.x * rA.y - dieA.angularVelocity.y * rA.x)

        val vBx = dieB.linearVelocity.x + (dieB.angularVelocity.y * rB.z - dieB.angularVelocity.z * rB.y)
        val vBy = dieB.linearVelocity.y + (dieB.angularVelocity.z * rB.x - dieB.angularVelocity.x * rB.z)
        val vBz = dieB.linearVelocity.z + (dieB.angularVelocity.x * rB.y - dieB.angularVelocity.y * rB.x)

        // Relative velocity of B with respect to A
        val rvx = vBx - vAx
        val rvy = vBy - vAy
        val rvz = vBz - vAz

        val velAlongNormal = rvx * nx + rvy * ny + rvz * nz
        if (velAlongNormal > 0f) {
            return true // Already separating
        }

        val effectiveRestitution = if (-velAlongNormal < RESTING_VELOCITY_THRESHOLD) 0f else dieRestitution

        val rAnx = rA.y * nz - rA.z * ny
        val rAny = rA.z * nx - rA.x * nz
        val rAnz = rA.x * ny - rA.y * nx

        val rBnx = rB.y * nz - rB.z * ny
        val rBny = rB.z * nx - rB.x * nz
        val rBnz = rB.x * ny - rB.y * nx

        val denom = dieA.invMass + dieB.invMass +
            dieA.invInertia * (rAnx * rAnx + rAny * rAny + rAnz * rAnz) +
            dieB.invInertia * (rBnx * rBnx + rBny * rBny + rBnz * rBnz)

        if (denom <= 1e-6f) return true

        val jn = -(1f + effectiveRestitution) * velAlongNormal / denom
        // Apply -J to A and +J to B (since normal points A -> B)
        dieA.applyImpulse(-nx * jn, -ny * jn, -nz * jn, rA.x, rA.y, rA.z)
        dieB.applyImpulse(nx * jn, ny * jn, nz * jn, rB.x, rB.y, rB.z)

        // Tangential friction between dice
        val txRaw = rvx - velAlongNormal * nx
        val tyRaw = rvy - velAlongNormal * ny
        val tzRaw = rvz - velAlongNormal * nz
        val tLen = sqrt(txRaw * txRaw + tyRaw * tyRaw + tzRaw * tzRaw)
        if (tLen > 1e-5f) {
            val tx = txRaw / tLen
            val ty = tyRaw / tLen
            val tz = tzRaw / tLen

            val rAtx = rA.y * tz - rA.z * ty
            val rAty = rA.z * tx - rA.x * tz
            val rAtz = rA.x * ty - rA.y * tx

            val rBtx = rB.y * tz - rB.z * ty
            val rBty = rB.z * tx - rB.x * tz
            val rBtz = rB.x * ty - rB.y * tx

            val denomT = dieA.invMass + dieB.invMass +
                dieA.invInertia * (rAtx * rAtx + rAty * rAty + rAtz * rAtz) +
                dieB.invInertia * (rBtx * rBtx + rBty * rBty + rBtz * rBtz)

            if (denomT > 1e-6f) {
                val jt = (-tLen / denomT).coerceIn(-dieFriction * jn, dieFriction * jn)
                dieA.applyImpulse(-tx * jt, -ty * jt, -tz * jt, rA.x, rA.y, rA.z)
                dieB.applyImpulse(tx * jt, ty * jt, tz * jt, rB.x, rB.y, rB.z)
            }
        }

        return true
    }

    private fun computeOverlapOnAxis(axis: Vec3, halfA: Float, halfB: Float): Float {
        val projA = halfA * (abs(axis.dot(axesA[0])) + abs(axis.dot(axesA[1])) + abs(axis.dot(axesA[2])))
        val projB = halfB * (abs(axis.dot(axesB[0])) + abs(axis.dot(axesB[1])) + abs(axis.dot(axesB[2])))
        val dist = abs(deltaPos.dot(axis))
        return (projA + projB) - dist
    }

    private fun estimateContactPoint(
        dieA: DieBody,
        dieB: DieBody,
        normalAtoB: Vec3,
        bestAxisIndex: Int,
        out: Vec3
    ) {
        when {
            // A's face normal: average deepest vertices of B along -normal
            bestAxisIndex in 0..2 -> {
                averageExtremeVertices(dieB, normalAtoB, findMin = true, out = out)
            }
            // B's face normal: average deepest vertices of A along +normal
            bestAxisIndex in 3..5 -> {
                averageExtremeVertices(dieA, normalAtoB, findMin = false, out = out)
            }
            // Edge-edge: midpoint between supporting extremes of A and B
            else -> {
                val pA = Vec3()
                val pB = Vec3()
                averageExtremeVertices(dieA, normalAtoB, findMin = false, out = pA)
                averageExtremeVertices(dieB, normalAtoB, findMin = true, out = pB)
                out.set(
                    (pA.x + pB.x) * 0.5f,
                    (pA.y + pB.y) * 0.5f,
                    (pA.z + pB.z) * 0.5f
                )
            }
        }
    }

    private fun averageExtremeVertices(die: DieBody, axis: Vec3, findMin: Boolean, out: Vec3) {
        var extreme = if (findMin) Float.POSITIVE_INFINITY else Float.NEGATIVE_INFINITY
        for (i in 0 until 8) {
            val d = die.worldVertices[i].dot(axis)
            if (findMin) {
                extreme = min(extreme, d)
            } else {
                extreme = max(extreme, d)
            }
        }

        var sx = 0f
        var sy = 0f
        var sz = 0f
        var count = 0
        for (i in 0 until 8) {
            val v = die.worldVertices[i]
            val d = v.dot(axis)
            val isClose = if (findMin) (d - extreme) <= CONTACT_CLUSTER_EPS else (extreme - d) <= CONTACT_CLUSTER_EPS
            if (isClose) {
                sx += v.x
                sy += v.y
                sz += v.z
                count++
            }
        }

        if (count > 0) {
            val inv = 1f / count.toFloat()
            out.set(sx * inv, sy * inv, sz * inv)
        } else {
            out.set(die.position)
        }
    }

    companion object {
        private const val POSITION_SLOP = 0.001f
        private const val RESTING_VELOCITY_THRESHOLD = 0.65f
        private const val CONTACT_CLUSTER_EPS = 0.03f
    }
}
