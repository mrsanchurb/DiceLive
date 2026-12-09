package com.dicelive.app.physics

import com.dicelive.app.model.DieRenderTransform

/**
 * Rigid-body state and D6 face mapping for a single physical die.
 *
 * Standard Western D6 layout (opposite faces always sum to 7):
 *  - +Y -> 1,  -Y -> 6
 *  - +Z -> 2,  -Z -> 5
 *  - +X -> 3,  -X -> 4
 */
class DieBody(
    val id: Int,
    val halfSize: Float = DEFAULT_HALF_SIZE,
    val mass: Float = DEFAULT_MASS
) {
    val size: Float = halfSize * 2f
    val invMass: Float = 1f / mass

    // Isotropic moment of inertia for a uniform cube: I = (1/6) * m * s^2
    val inertia: Float = (mass * size * size) / 6f
    val invInertia: Float = 1f / inertia

    val position: Vec3 = Vec3(0f, halfSize, 0f)
    val linearVelocity: Vec3 = Vec3()
    val orientation: Quat = Quat()
    val angularVelocity: Vec3 = Vec3()

    var isSleeping: Boolean = true
    var settleTimer: Float = 0f
    var elevatedStuckTimer: Float = 0f

    // Reusable scratch vectors for world-space vertices & face checks (zero allocation per step)
    val worldVertices: Array<Vec3> = Array(8) { Vec3() }
    private val tempNormal: Vec3 = Vec3()
    private val tempAxisX: Vec3 = Vec3()
    private val tempAxisY: Vec3 = Vec3()
    private val tempAxisZ: Vec3 = Vec3()

    /**
     * Recomputes the 8 world-space corners of this cube from current position and orientation.
     */
    fun updateWorldVertices() {
        orientation.toAxes(tempAxisX, tempAxisY, tempAxisZ)
        val hxX = tempAxisX.x * halfSize
        val hxY = tempAxisX.y * halfSize
        val hxZ = tempAxisX.z * halfSize

        val hyX = tempAxisY.x * halfSize
        val hyY = tempAxisY.y * halfSize
        val hyZ = tempAxisY.z * halfSize

        val hzX = tempAxisZ.x * halfSize
        val hzY = tempAxisZ.y * halfSize
        val hzZ = tempAxisZ.z * halfSize

        val px = position.x
        val py = position.y
        val pz = position.z

        var idx = 0
        for (sx in SIGNS) {
            for (sy in SIGNS) {
                for (sz in SIGNS) {
                    worldVertices[idx++].set(
                        px + sx * hxX + sy * hyX + sz * hzX,
                        py + sx * hxY + sy * hyY + sz * hzY,
                        pz + sx * hxZ + sy * hyZ + sz * hzZ
                    )
                }
            }
        }
    }

    /**
     * Applies a world-space impulse [jx, jy, jz] at contact offset [rx, ry, rz] from center of mass.
     */
    fun applyImpulse(jx: Float, jy: Float, jz: Float, rx: Float, ry: Float, rz: Float) {
        linearVelocity.x += jx * invMass
        linearVelocity.y += jy * invMass
        linearVelocity.z += jz * invMass

        // torque impulse = r x J
        val tx = ry * jz - rz * jy
        val ty = rz * jx - rx * jz
        val tz = rx * jy - ry * jx

        angularVelocity.x += tx * invInertia
        angularVelocity.y += ty * invInertia
        angularVelocity.z += tz * invInertia
    }

    /**
     * Computes which D6 face (1..6) is currently pointing most directly upward (+Y).
     */
    fun detectTopFace(): Int {
        var bestFace = 1
        var bestDot = Float.NEGATIVE_INFINITY
        for (face in FACE_DEFINITIONS) {
            orientation.rotateVector(face.nx, face.ny, face.nz, tempNormal)
            // World up is (0, 1, 0), so dot product is simply tempNormal.y
            if (tempNormal.y > bestDot) {
                bestDot = tempNormal.y
                bestFace = face.value
            }
        }
        return bestFace
    }

    /**
     * Returns the dot product between the current top face normal and world up (+Y).
     * A value near 1.0 indicates the die is resting flat on a face.
     */
    fun topFaceUpAlignment(): Float {
        var bestDot = Float.NEGATIVE_INFINITY
        for (face in FACE_DEFINITIONS) {
            orientation.rotateVector(face.nx, face.ny, face.nz, tempNormal)
            if (tempNormal.y > bestDot) {
                bestDot = tempNormal.y
            }
        }
        return bestDot
    }

    /**
     * Computes the world-space normal of the face currently closest to pointing upward.
     */
    fun getTopFaceWorldNormal(out: Vec3): Vec3 {
        var bestDot = Float.NEGATIVE_INFINITY
        var bestX = 0f
        var bestY = 1f
        var bestZ = 0f
        for (face in FACE_DEFINITIONS) {
            orientation.rotateVector(face.nx, face.ny, face.nz, tempNormal)
            if (tempNormal.y > bestDot) {
                bestDot = tempNormal.y
                bestX = tempNormal.x
                bestY = tempNormal.y
                bestZ = tempNormal.z
            }
        }
        return out.set(bestX, bestY, bestZ)
    }

    /**
     * Resets the die cleanly to a resting position on the table.
     */
    fun resetToRest(posX: Float, posZ: Float, faceUp: Int = 1) {
        position.set(posX, halfSize, posZ)
        linearVelocity.set(0f, 0f, 0f)
        angularVelocity.set(0f, 0f, 0f)
        orientation.set(orientationForTopFace(faceUp))
        isSleeping = true
        settleTimer = 0f
        elevatedStuckTimer = 0f
        updateWorldVertices()
    }

    fun wakeUp() {
        isSleeping = false
        settleTimer = 0f
        elevatedStuckTimer = 0f
    }

    fun toRenderTransform(): DieRenderTransform = DieRenderTransform(
        id = id,
        posX = position.x,
        posY = position.y,
        posZ = position.z,
        quatX = orientation.x,
        quatY = orientation.y,
        quatZ = orientation.z,
        quatW = orientation.w,
        halfSize = halfSize
    )

    data class FaceDefinition(
        val value: Int,
        val nx: Float,
        val ny: Float,
        val nz: Float
    )

    companion object {
        const val DEFAULT_HALF_SIZE: Float = 0.5f
        const val DEFAULT_MASS: Float = 1.0f

        private val SIGNS = floatArrayOf(-1f, 1f)

        val FACE_DEFINITIONS: List<FaceDefinition> = listOf(
            FaceDefinition(value = 1, nx = 0f, ny = 1f, nz = 0f),
            FaceDefinition(value = 6, nx = 0f, ny = -1f, nz = 0f),
            FaceDefinition(value = 2, nx = 0f, ny = 0f, nz = 1f),
            FaceDefinition(value = 5, nx = 0f, ny = 0f, nz = -1f),
            FaceDefinition(value = 3, nx = 1f, ny = 0f, nz = 0f),
            FaceDefinition(value = 4, nx = -1f, ny = 0f, nz = 0f)
        )

        /**
         * Returns an exact unit quaternion that places the requested [faceValue] (1..6) on +Y.
         */
        fun orientationForTopFace(faceValue: Int): Quat {
            val halfPi = (Math.PI / 2.0).toFloat()
            val pi = Math.PI.toFloat()
            return when (faceValue) {
                1 -> Quat().setIdentity()
                6 -> Quat().setFromAxisAngle(1f, 0f, 0f, pi)
                2 -> Quat().setFromAxisAngle(1f, 0f, 0f, -halfPi)
                5 -> Quat().setFromAxisAngle(1f, 0f, 0f, halfPi)
                3 -> Quat().setFromAxisAngle(0f, 0f, 1f, halfPi)
                4 -> Quat().setFromAxisAngle(0f, 0f, 1f, -halfPi)
                else -> Quat().setIdentity()
            }
        }
    }
}
