package com.dicelive.app.physics

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Mutable 3D vector designed for reuse in physics hot loops without excessive allocations.
 */
class Vec3(
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f
) {
    fun set(nx: Float, ny: Float, nz: Float): Vec3 {
        x = nx
        y = ny
        z = nz
        return this
    }

    fun set(other: Vec3): Vec3 {
        x = other.x
        y = other.y
        z = other.z
        return this
    }

    fun addScaled(other: Vec3, scale: Float): Vec3 {
        x += other.x * scale
        y += other.y * scale
        z += other.z * scale
        return this
    }

    fun scale(s: Float): Vec3 {
        x *= s
        y *= s
        z *= s
        return this
    }

    fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z

    fun lengthSq(): Float = x * x + y * y + z * z

    fun length(): Float = sqrt(lengthSq())

    fun normalize(): Vec3 {
        val len = length()
        if (len > 1e-6f) {
            val inv = 1f / len
            x *= inv
            y *= inv
            z *= inv
        }
        return this
    }

    fun copy(): Vec3 = Vec3(x, y, z)

    override fun toString(): String = "Vec3($x, $y, $z)"

    companion object {
        fun cross(a: Vec3, b: Vec3, out: Vec3 = Vec3()): Vec3 {
            val cx = a.y * b.z - a.z * b.y
            val cy = a.z * b.x - a.x * b.z
            val cz = a.x * b.y - a.y * b.x
            return out.set(cx, cy, cz)
        }

        fun sub(a: Vec3, b: Vec3, out: Vec3 = Vec3()): Vec3 {
            return out.set(a.x - b.x, a.y - b.y, a.z - b.z)
        }
    }
}

/**
 * Unit quaternion (x, y, z, w) representing 3D orientation without gimbal lock.
 */
class Quat(
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
    var w: Float = 1f
) {
    fun setIdentity(): Quat {
        x = 0f
        y = 0f
        z = 0f
        w = 1f
        return this
    }

    fun set(nx: Float, ny: Float, nz: Float, nw: Float): Quat {
        x = nx
        y = ny
        z = nz
        w = nw
        return this
    }

    fun set(other: Quat): Quat {
        x = other.x
        y = other.y
        z = other.z
        w = other.w
        return this
    }

    fun setFromAxisAngle(axisX: Float, axisY: Float, axisZ: Float, radians: Float): Quat {
        val len = sqrt(axisX * axisX + axisY * axisY + axisZ * axisZ)
        if (len < 1e-6f) return setIdentity()
        val half = radians * 0.5f
        val s = sin(half) / len
        x = axisX * s
        y = axisY * s
        z = axisZ * s
        w = cos(half)
        return normalize()
    }

    fun normalize(): Quat {
        val lenSq = x * x + y * y + z * z + w * w
        if (lenSq < 1e-12f) {
            return setIdentity()
        }
        val inv = 1f / sqrt(lenSq)
        x *= inv
        y *= inv
        z *= inv
        w *= inv
        return this
    }

    /**
     * Integrates angular velocity (rad/s) over time step dt.
     */
    fun integrateAngularVelocity(omega: Vec3, dt: Float) {
        val halfDt = 0.5f * dt
        val ox = omega.x
        val oy = omega.y
        val oz = omega.z

        // dq = 0.5 * (omega, 0) * q
        val dx = (ox * w + oy * z - oz * y) * halfDt
        val dy = (oy * w + oz * x - ox * z) * halfDt
        val dz = (oz * w + ox * y - oy * x) * halfDt
        val dw = (-ox * x - oy * y - oz * z) * halfDt

        x += dx
        y += dy
        z += dz
        w += dw
        normalize()
    }

    /**
     * Rotates vector v by this unit quaternion into [out].
     */
    fun rotateVector(vx: Float, vy: Float, vz: Float, out: Vec3): Vec3 {
        // t = 2 * cross(q.xyz, v)
        val tx = 2f * (y * vz - z * vy)
        val ty = 2f * (z * vx - x * vz)
        val tz = 2f * (x * vy - y * vx)

        // v' = v + w * t + cross(q.xyz, t)
        val rx = vx + w * tx + (y * tz - z * ty)
        val ry = vy + w * ty + (z * tx - x * tz)
        val rz = vz + w * tz + (x * ty - y * tx)
        return out.set(rx, ry, rz)
    }

    fun rotateVector(v: Vec3, out: Vec3 = Vec3()): Vec3 {
        return rotateVector(v.x, v.y, v.z, out)
    }

    /**
     * Extracts the 3 orthonormal world-space basis axes (X, Y, Z) of this orientation.
     */
    fun toAxes(axisX: Vec3, axisY: Vec3, axisZ: Vec3) {
        val xx = x * x
        val yy = y * y
        val zz = z * z
        val xy = x * y
        val xz = x * z
        val yz = y * z
        val wx = w * x
        val wy = w * y
        val wz = w * z

        axisX.set(1f - 2f * (yy + zz), 2f * (xy + wz), 2f * (xz - wy))
        axisY.set(2f * (xy - wz), 1f - 2f * (xx + zz), 2f * (yz + wx))
        axisZ.set(2f * (xz + wy), 2f * (yz - wx), 1f - 2f * (xx + yy))
    }

    /**
     * Writes a column-major 4x4 model matrix (translation + rotation) for OpenGL ES.
     */
    fun toModelMatrix(posX: Float, posY: Float, posZ: Float, outMatrix: FloatArray) {
        val xx = x * x
        val yy = y * y
        val zz = z * z
        val xy = x * y
        val xz = x * z
        val yz = y * z
        val wx = w * x
        val wy = w * y
        val wz = w * z

        outMatrix[0] = 1f - 2f * (yy + zz)
        outMatrix[1] = 2f * (xy + wz)
        outMatrix[2] = 2f * (xz - wy)
        outMatrix[3] = 0f

        outMatrix[4] = 2f * (xy - wz)
        outMatrix[5] = 1f - 2f * (xx + zz)
        outMatrix[6] = 2f * (yz + wx)
        outMatrix[7] = 0f

        outMatrix[8] = 2f * (xz + wy)
        outMatrix[9] = 2f * (yz - wx)
        outMatrix[10] = 1f - 2f * (xx + yy)
        outMatrix[11] = 0f

        outMatrix[12] = posX
        outMatrix[13] = posY
        outMatrix[14] = posZ
        outMatrix[15] = 1f
    }

    fun copy(): Quat = Quat(x, y, z, w)

    companion object {
        fun multiply(a: Quat, b: Quat, out: Quat = Quat()): Quat {
            val rx = a.w * b.x + a.x * b.w + a.y * b.z - a.z * b.y
            val ry = a.w * b.y - a.x * b.z + a.y * b.w + a.z * b.x
            val rz = a.w * b.z + a.x * b.y - a.y * b.x + a.z * b.w
            val rw = a.w * b.w - a.x * b.x - a.y * b.y - a.z * b.z
            return out.set(rx, ry, rz, rw)
        }

        fun isNearlyEqual(a: Float, b: Float, eps: Float = 1e-4f): Boolean = abs(a - b) <= eps
    }
}
