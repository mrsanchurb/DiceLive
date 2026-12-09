package com.dicelive.app.rendering

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.dicelive.app.model.DieRenderTransform
import com.dicelive.app.physics.DicePhysicsWorld
import com.dicelive.app.physics.Quat
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * OpenGL ES 2.0 renderer that steps [DicePhysicsWorld] and draws the 3D dice tray,
 * projected soft shadows, and textured D6 dice at smooth 60 FPS without per-frame allocations.
 */
class DiceGLRenderer(
    private val physicsWorld: DicePhysicsWorld
) : GLSurfaceView.Renderer {

    private lateinit var litShader: LitTextureShaderProgram
    private lateinit var shadowShader: ShadowShaderProgram

    private lateinit var dieMesh: MeshBuffer
    private lateinit var floorMesh: MeshBuffer
    private lateinit var wallsMesh: MeshBuffer
    private lateinit var shadowMesh: MeshBuffer

    private var diceAtlasTextureId: Int = 0
    private var feltTextureId: Int = 0
    private var woodTextureId: Int = 0
    private var shadowTextureId: Int = 0

    // Pre-allocated matrices & scratch helpers (zero GC churn per frame)
    private val viewMatrix = FloatArray(16)
    private val projectionMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val identityMatrix = FloatArray(16)
    private val tempQuat = Quat()

    private var cameraEyeX = 0f
    private var cameraEyeY = 9.2f
    private var cameraEyeZ = 4.2f

    private var lastFrameNanos: Long = 0L

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.06f, 0.10f, 0.08f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        litShader = LitTextureShaderProgram()
        shadowShader = ShadowShaderProgram()

        dieMesh = MeshData.createDieCubeMesh(halfSize = 0.5f)
        floorMesh = MeshData.createTrayFloorMesh(
            halfWidth = physicsWorld.trayHalfWidth,
            halfDepth = physicsWorld.trayHalfDepth
        )
        wallsMesh = MeshData.createTrayWallsMesh(
            halfWidth = physicsWorld.trayHalfWidth,
            halfDepth = physicsWorld.trayHalfDepth
        )
        shadowMesh = MeshData.createShadowQuadMesh()

        diceAtlasTextureId = DiceTextures.createDiceAtlasTexture()
        feltTextureId = DiceTextures.createFeltTexture()
        woodTextureId = DiceTextures.createWoodTexture()
        shadowTextureId = DiceTextures.createShadowTexture()

        Matrix.setIdentityM(identityMatrix, 0)
        lastFrameNanos = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        GLES20.glViewport(0, 0, width, height)

        val aspect = width.toFloat() / height.toFloat()
        val fovYDegrees = 45f
        val tanHalfFovY = kotlin.math.tan(Math.toRadians((fovYDegrees * 0.5f).toDouble())).toFloat()

        // Frame the recessed felt tray closely edge-to-edge across both portrait and landscape screens
        val neededHeightForWidth = (physicsWorld.trayHalfWidth + 0.28f) / (aspect * tanHalfFovY)
        val neededHeightForDepth = (physicsWorld.trayHalfDepth + 0.65f) / tanHalfFovY
        val eyeY = maxOf(neededHeightForWidth, neededHeightForDepth).coerceIn(8.5f, 18.0f)

        // Subtle perspective angle so the 3D depth of dice & wooden rails pops clearly
        cameraEyeX = 0f
        cameraEyeY = eyeY
        cameraEyeZ = eyeY * 0.22f

        Matrix.perspectiveM(projectionMatrix, 0, fovYDegrees, aspect, 1.0f, 55.0f)
        Matrix.setLookAtM(
            viewMatrix,
            0,
            cameraEyeX, cameraEyeY, cameraEyeZ,
            0f, 0f, 0.25f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projectionMatrix, 0, viewMatrix, 0)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val deltaSeconds = if (lastFrameNanos == 0L) {
            1f / 60f
        } else {
            ((now - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
        }
        lastFrameNanos = now

        // Advance rigid-body physics
        physicsWorld.step(deltaSeconds)
        val diceTransforms = physicsWorld.snapshotRenderTransforms()

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // 1. Draw felt surface & wooden walls
        litShader.use()
        GLES20.glUniform3f(litShader.uLightDir, 0.35f, 0.90f, 0.32f)
        GLES20.glUniform3f(litShader.uCameraPos, cameraEyeX, cameraEyeY, cameraEyeZ)
        GLES20.glUniform1i(litShader.uTexture, 0)

        drawLitMesh(
            mesh = floorMesh,
            textureId = feltTextureId,
            model = identityMatrix,
            tintR = 1.0f, tintG = 1.0f, tintB = 1.0f,
            specStrength = 0.05f,
            shininess = 8f
        )

        drawLitMesh(
            mesh = wallsMesh,
            textureId = woodTextureId,
            model = identityMatrix,
            tintR = 1.0f, tintG = 1.0f, tintB = 1.0f,
            specStrength = 0.18f,
            shininess = 24f
        )

        // 2. Draw soft drop shadows onto the felt floor
        drawShadows(diceTransforms)

        // 3. Draw active 3D dice
        litShader.use()
        GLES20.glUniform3f(litShader.uLightDir, 0.35f, 0.90f, 0.32f)
        GLES20.glUniform3f(litShader.uCameraPos, cameraEyeX, cameraEyeY, cameraEyeZ)
        GLES20.glUniform1i(litShader.uTexture, 0)

        for (i in diceTransforms.indices) {
            val die = diceTransforms[i]
            tempQuat.set(die.quatX, die.quatY, die.quatZ, die.quatW)
            tempQuat.toModelMatrix(die.posX, die.posY, die.posZ, modelMatrix)

            // Subtle warm/cool tint distinction when 2 dice are active so Die 1 & Die 2 are easy to track
            val tintR = if (i == 0) 1.0f else 0.96f
            val tintG = if (i == 0) 1.0f else 0.98f
            val tintB = if (i == 0) 0.98f else 1.0f

            drawLitMesh(
                mesh = dieMesh,
                textureId = diceAtlasTextureId,
                model = modelMatrix,
                tintR = tintR, tintG = tintG, tintB = tintB,
                specStrength = 0.38f,
                shininess = 48f
            )
        }
    }

    private fun drawLitMesh(
        mesh: MeshBuffer,
        textureId: Int,
        model: FloatArray,
        tintR: Float,
        tintG: Float,
        tintB: Float,
        specStrength: Float,
        shininess: Float
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
        GLES20.glUniformMatrix4fv(litShader.uMvpMatrix, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(litShader.uModelMatrix, 1, false, model, 0)
        GLES20.glUniform3f(litShader.uTint, tintR, tintG, tintB)
        GLES20.glUniform1f(litShader.uSpecStrength, specStrength)
        GLES20.glUniform1f(litShader.uShininess, shininess)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)

        val buf = mesh.buffer
        buf.position(MeshBuffer.POSITION_OFFSET)
        GLES20.glEnableVertexAttribArray(litShader.aPosition)
        GLES20.glVertexAttribPointer(
            litShader.aPosition, 3, GLES20.GL_FLOAT, false, MeshBuffer.STRIDE_BYTES, buf
        )

        buf.position(MeshBuffer.NORMAL_OFFSET)
        GLES20.glEnableVertexAttribArray(litShader.aNormal)
        GLES20.glVertexAttribPointer(
            litShader.aNormal, 3, GLES20.GL_FLOAT, false, MeshBuffer.STRIDE_BYTES, buf
        )

        buf.position(MeshBuffer.UV_OFFSET)
        GLES20.glEnableVertexAttribArray(litShader.aTexCoord)
        GLES20.glVertexAttribPointer(
            litShader.aTexCoord, 2, GLES20.GL_FLOAT, false, MeshBuffer.STRIDE_BYTES, buf
        )

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)

        GLES20.glDisableVertexAttribArray(litShader.aPosition)
        GLES20.glDisableVertexAttribArray(litShader.aNormal)
        GLES20.glDisableVertexAttribArray(litShader.aTexCoord)
    }

    private fun drawShadows(diceTransforms: List<DieRenderTransform>) {
        shadowShader.use()
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadowTextureId)
        GLES20.glUniform1i(shadowShader.uTexture, 0)

        val buf = shadowMesh.buffer
        buf.position(MeshBuffer.POSITION_OFFSET)
        GLES20.glEnableVertexAttribArray(shadowShader.aPosition)
        GLES20.glVertexAttribPointer(
            shadowShader.aPosition, 3, GLES20.GL_FLOAT, false, MeshBuffer.STRIDE_BYTES, buf
        )

        buf.position(MeshBuffer.UV_OFFSET)
        GLES20.glEnableVertexAttribArray(shadowShader.aTexCoord)
        GLES20.glVertexAttribPointer(
            shadowShader.aTexCoord, 2, GLES20.GL_FLOAT, false, MeshBuffer.STRIDE_BYTES, buf
        )

        for (i in diceTransforms.indices) {
            val die = diceTransforms[i]
            val heightAboveFloor = (die.posY - die.halfSize).coerceAtLeast(0f)
            val shadowScale = (1.0f + heightAboveFloor * 0.24f).coerceAtMost(1.8f)
            val shadowAlpha = (0.48f - heightAboveFloor * 0.11f).coerceIn(0.10f, 0.48f)

            Matrix.setIdentityM(modelMatrix, 0)
            // Slight offset opposite the main directional light
            Matrix.translateM(
                modelMatrix, 0,
                die.posX - heightAboveFloor * 0.16f - 0.06f,
                0f,
                die.posZ - heightAboveFloor * 0.14f - 0.05f
            )
            Matrix.scaleM(modelMatrix, 0, shadowScale, 1f, shadowScale)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

            GLES20.glUniformMatrix4fv(shadowShader.uMvpMatrix, 1, false, mvpMatrix, 0)
            GLES20.glUniform1f(shadowShader.uAlpha, shadowAlpha)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, shadowMesh.vertexCount)
        }

        GLES20.glDisableVertexAttribArray(shadowShader.aPosition)
        GLES20.glDisableVertexAttribArray(shadowShader.aTexCoord)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    fun resetFrameClock() {
        lastFrameNanos = System.nanoTime()
    }
}
