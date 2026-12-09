package com.dicelive.app.rendering

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Interleaved vertex buffer (position 3f, normal 3f, uv 2f = 8 floats / 32 bytes per vertex).
 */
class MeshBuffer(
    val buffer: FloatBuffer,
    val vertexCount: Int
) {
    companion object {
        const val FLOATS_PER_VERTEX = 8
        const val STRIDE_BYTES = FLOATS_PER_VERTEX * 4
        const val POSITION_OFFSET = 0
        const val NORMAL_OFFSET = 3
        const val UV_OFFSET = 6
    }
}

/**
 * Procedural 3D mesh builders for the D6 cube, tray felt floor, wooden walls, and drop shadow quad.
 *
 * Face-to-atlas mapping matches [com.dicelive.app.physics.DieBody.FACE_DEFINITIONS]:
 *   +Y -> 1 (col 0, row 0)
 *   +Z -> 2 (col 1, row 0)
 *   +X -> 3 (col 2, row 0)
 *   -X -> 4 (col 0, row 1)
 *   -Z -> 5 (col 1, row 1)
 *   -Y -> 6 (col 2, row 1)
 */
object MeshData {

    fun createDieCubeMesh(halfSize: Float = 0.5f): MeshBuffer {
        val data = ArrayList<Float>(36 * MeshBuffer.FLOATS_PER_VERTEX)
        val h = halfSize

        // Helper for 3x2 atlas UVs with tiny margin to avoid filtering bleed
        fun addFace(
            v0: FloatArray,
            v1: FloatArray,
            v2: FloatArray,
            v3: FloatArray,
            nx: Float,
            ny: Float,
            nz: Float,
            faceValue: Int
        ) {
            val col = (faceValue - 1) % 3
            val row = (faceValue - 1) / 3
            val eps = 0.004f
            val u0 = col / 3f + eps
            val u1 = (col + 1) / 3f - eps
            val vTop = row / 2f + eps
            val vBot = (row + 1) / 2f - eps

            // Triangle 1: v0, v1, v2
            pushVertex(data, v0, nx, ny, nz, u0, vTop)
            pushVertex(data, v1, nx, ny, nz, u0, vBot)
            pushVertex(data, v2, nx, ny, nz, u1, vBot)

            // Triangle 2: v0, v2, v3
            pushVertex(data, v0, nx, ny, nz, u0, vTop)
            pushVertex(data, v2, nx, ny, nz, u1, vBot)
            pushVertex(data, v3, nx, ny, nz, u1, vTop)
        }

        // +Y -> Face 1
        addFace(
            floatArrayOf(-h, h, -h),
            floatArrayOf(-h, h, h),
            floatArrayOf(h, h, h),
            floatArrayOf(h, h, -h),
            0f, 1f, 0f,
            faceValue = 1
        )

        // +Z -> Face 2
        addFace(
            floatArrayOf(-h, h, h),
            floatArrayOf(-h, -h, h),
            floatArrayOf(h, -h, h),
            floatArrayOf(h, h, h),
            0f, 0f, 1f,
            faceValue = 2
        )

        // +X -> Face 3
        addFace(
            floatArrayOf(h, h, h),
            floatArrayOf(h, -h, h),
            floatArrayOf(h, -h, -h),
            floatArrayOf(h, h, -h),
            1f, 0f, 0f,
            faceValue = 3
        )

        // -X -> Face 4
        addFace(
            floatArrayOf(-h, h, -h),
            floatArrayOf(-h, -h, -h),
            floatArrayOf(-h, -h, h),
            floatArrayOf(-h, h, h),
            -1f, 0f, 0f,
            faceValue = 4
        )

        // -Z -> Face 5
        addFace(
            floatArrayOf(h, h, -h),
            floatArrayOf(h, -h, -h),
            floatArrayOf(-h, -h, -h),
            floatArrayOf(-h, h, -h),
            0f, 0f, -1f,
            faceValue = 5
        )

        // -Y -> Face 6
        addFace(
            floatArrayOf(-h, -h, h),
            floatArrayOf(-h, -h, -h),
            floatArrayOf(h, -h, -h),
            floatArrayOf(h, -h, h),
            0f, -1f, 0f,
            faceValue = 6
        )

        return toMeshBuffer(data)
    }

    fun createTrayFloorMesh(halfWidth: Float, halfDepth: Float): MeshBuffer {
        val data = ArrayList<Float>(6 * MeshBuffer.FLOATS_PER_VERTEX)
        val v0 = floatArrayOf(-halfWidth, 0f, -halfDepth)
        val v1 = floatArrayOf(-halfWidth, 0f, halfDepth)
        val v2 = floatArrayOf(halfWidth, 0f, halfDepth)
        val v3 = floatArrayOf(halfWidth, 0f, -halfDepth)

        pushVertex(data, v0, 0f, 1f, 0f, 0f, 0f)
        pushVertex(data, v1, 0f, 1f, 0f, 0f, 1f)
        pushVertex(data, v2, 0f, 1f, 0f, 1f, 1f)

        pushVertex(data, v0, 0f, 1f, 0f, 0f, 0f)
        pushVertex(data, v2, 0f, 1f, 0f, 1f, 1f)
        pushVertex(data, v3, 0f, 1f, 0f, 1f, 0f)

        return toMeshBuffer(data)
    }

    /**
     * Builds the recessed wooden border rim and extended outer tabletop apron so the
     * 3D wood table fills the entire screen seamlessly on any phone aspect ratio.
     */
    fun createTrayWallsMesh(
        halfWidth: Float,
        halfDepth: Float,
        wallThickness: Float = 14.0f,
        wallHeight: Float = 0.62f
    ): MeshBuffer {
        val data = ArrayList<Float>(4 * 36 * MeshBuffer.FLOATS_PER_VERTEX)

        // Back wall + extended upper tabletop (-Z)
        appendBox(
            data,
            minX = -halfWidth - wallThickness,
            maxX = halfWidth + wallThickness,
            minY = -0.05f,
            maxY = wallHeight,
            minZ = -halfDepth - wallThickness,
            maxZ = -halfDepth,
            uvScale = 0.45f
        )
        // Front wall + extended lower tabletop (+Z)
        appendBox(
            data,
            minX = -halfWidth - wallThickness,
            maxX = halfWidth + wallThickness,
            minY = -0.05f,
            maxY = wallHeight,
            minZ = halfDepth,
            maxZ = halfDepth + wallThickness,
            uvScale = 0.45f
        )
        // Left wall + extended left tabletop (-X)
        appendBox(
            data,
            minX = -halfWidth - wallThickness,
            maxX = -halfWidth,
            minY = -0.05f,
            maxY = wallHeight,
            minZ = -halfDepth,
            maxZ = halfDepth,
            uvScale = 0.45f
        )
        // Right wall + extended right tabletop (+X)
        appendBox(
            data,
            minX = halfWidth,
            maxX = halfWidth + wallThickness,
            minY = -0.05f,
            maxY = wallHeight,
            minZ = -halfDepth,
            maxZ = halfDepth,
            uvScale = 0.45f
        )

        return toMeshBuffer(data)
    }

    fun createShadowQuadMesh(): MeshBuffer {
        val data = ArrayList<Float>(6 * MeshBuffer.FLOATS_PER_VERTEX)
        val s = 0.85f
        val y = 0.006f
        val v0 = floatArrayOf(-s, y, -s)
        val v1 = floatArrayOf(-s, y, s)
        val v2 = floatArrayOf(s, y, s)
        val v3 = floatArrayOf(s, y, -s)

        pushVertex(data, v0, 0f, 1f, 0f, 0f, 0f)
        pushVertex(data, v1, 0f, 1f, 0f, 0f, 1f)
        pushVertex(data, v2, 0f, 1f, 0f, 1f, 1f)

        pushVertex(data, v0, 0f, 1f, 0f, 0f, 0f)
        pushVertex(data, v2, 0f, 1f, 0f, 1f, 1f)
        pushVertex(data, v3, 0f, 1f, 0f, 1f, 0f)

        return toMeshBuffer(data)
    }

    private fun appendBox(
        data: MutableList<Float>,
        minX: Float,
        maxX: Float,
        minY: Float,
        maxY: Float,
        minZ: Float,
        maxZ: Float,
        uvScale: Float = 1f
    ) {
        fun quad(
            v0: FloatArray,
            v1: FloatArray,
            v2: FloatArray,
            v3: FloatArray,
            nx: Float,
            ny: Float,
            nz: Float,
            uSpan: Float,
            vSpan: Float
        ) {
            pushVertex(data, v0, nx, ny, nz, 0f, 0f)
            pushVertex(data, v1, nx, ny, nz, 0f, vSpan)
            pushVertex(data, v2, nx, ny, nz, uSpan, vSpan)

            pushVertex(data, v0, nx, ny, nz, 0f, 0f)
            pushVertex(data, v2, nx, ny, nz, uSpan, vSpan)
            pushVertex(data, v3, nx, ny, nz, uSpan, 0f)
        }

        val dx = (maxX - minX) * uvScale
        val dy = (maxY - minY) * uvScale
        val dz = (maxZ - minZ) * uvScale

        // Top (+Y)
        quad(
            floatArrayOf(minX, maxY, minZ),
            floatArrayOf(minX, maxY, maxZ),
            floatArrayOf(maxX, maxY, maxZ),
            floatArrayOf(maxX, maxY, minZ),
            0f, 1f, 0f,
            uSpan = dx, vSpan = dz
        )
        // Front (+Z)
        quad(
            floatArrayOf(minX, maxY, maxZ),
            floatArrayOf(minX, minY, maxZ),
            floatArrayOf(maxX, minY, maxZ),
            floatArrayOf(maxX, maxY, maxZ),
            0f, 0f, 1f,
            uSpan = dx, vSpan = dy
        )
        // Back (-Z)
        quad(
            floatArrayOf(maxX, maxY, minZ),
            floatArrayOf(maxX, minY, minZ),
            floatArrayOf(minX, minY, minZ),
            floatArrayOf(minX, maxY, minZ),
            0f, 0f, -1f,
            uSpan = dx, vSpan = dy
        )
        // Right (+X)
        quad(
            floatArrayOf(maxX, maxY, maxZ),
            floatArrayOf(maxX, minY, maxZ),
            floatArrayOf(maxX, minY, minZ),
            floatArrayOf(maxX, maxY, minZ),
            1f, 0f, 0f,
            uSpan = dz, vSpan = dy
        )
        // Left (-X)
        quad(
            floatArrayOf(minX, maxY, minZ),
            floatArrayOf(minX, minY, minZ),
            floatArrayOf(minX, minY, maxZ),
            floatArrayOf(minX, maxY, maxZ),
            -1f, 0f, 0f,
            uSpan = dz, vSpan = dy
        )
    }

    private fun pushVertex(
        out: MutableList<Float>,
        pos: FloatArray,
        nx: Float,
        ny: Float,
        nz: Float,
        u: Float,
        v: Float
    ) {
        out.add(pos[0])
        out.add(pos[1])
        out.add(pos[2])
        out.add(nx)
        out.add(ny)
        out.add(nz)
        out.add(u)
        out.add(v)
    }

    private fun toMeshBuffer(data: List<Float>): MeshBuffer {
        val array = FloatArray(data.size) { data[it] }
        val buffer = ByteBuffer.allocateDirect(array.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        buffer.put(array)
        buffer.position(0)
        return MeshBuffer(buffer, array.size / MeshBuffer.FLOATS_PER_VERTEX)
    }
}
