package com.dicelive.app.physics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class DieFaceDetectionTest {

    @Test
    fun `detectTopFace returns exact face for all six canonical orientations`() {
        val die = DieBody(id = 0)
        for (expectedFace in 1..6) {
            die.orientation.set(DieBody.orientationForTopFace(expectedFace))
            assertEquals("Expected face $expectedFace on top", expectedFace, die.detectTopFace())
            assertTrue("Expected top face alignment near 1.0", die.topFaceUpAlignment() > 0.999f)
        }
    }

    @Test
    fun `detectTopFace is invariant to yaw rotation around world up`() {
        val die = DieBody(id = 0)
        val yawAngles = listOf(0f, 0.35f, 1.1f, (PI / 2.0).toFloat(), 2.4f, 4.7f, 5.9f)

        for (expectedFace in 1..6) {
            val base = DieBody.orientationForTopFace(expectedFace)
            for (yaw in yawAngles) {
                val yawQuat = Quat().setFromAxisAngle(0f, 1f, 0f, yaw)
                Quat.multiply(yawQuat, base, die.orientation).normalize()
                assertEquals(
                    "Face $expectedFace should remain on top after yaw=$yaw",
                    expectedFace,
                    die.detectTopFace()
                )
            }
        }
    }

    @Test
    fun `opposite faces on standard D6 always sum to seven`() {
        val faces = DieBody.FACE_DEFINITIONS
        assertEquals(6, faces.size)

        for (face in faces) {
            val opposite = faces.first {
                it.nx == -face.nx && it.ny == -face.ny && it.nz == -face.nz
            }
            assertEquals(
                "Opposite faces ${face.value} and ${opposite.value} must sum to 7",
                7,
                face.value + opposite.value
            )
        }
    }
}
