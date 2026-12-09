package com.dicelive.app.rendering

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.opengl.GLES20
import android.opengl.GLUtils
import kotlin.math.sin

/**
 * Generates crisp procedural OpenGL textures on the GL thread with zero external asset overhead.
 *
 * D6 Atlas Layout (3 columns x 2 rows):
 *   Row 0: [1] [2] [3]
 *   Row 1: [4] [5] [6]
 */
object DiceTextures {

    fun createDiceAtlasTexture(): Int {
        val cellSize = 256
        val width = cellSize * 3
        val height = cellSize * 2
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Base ivory resin fill
        canvas.drawColor(Color.rgb(245, 241, 232))

        for (face in 1..6) {
            val col = (face - 1) % 3
            val row = (face - 1) / 3
            drawDieFace(
                canvas = canvas,
                left = col * cellSize.toFloat(),
                top = row * cellSize.toFloat(),
                size = cellSize.toFloat(),
                faceValue = face
            )
        }

        return uploadBitmapTexture(bitmap, repeat = false)
    }

    fun createFeltTexture(): Int {
        val size = 256
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Deep emerald felt base
        canvas.drawColor(Color.rgb(22, 94, 58))

        // Subtle woven felt texture noise
        val speckPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        var seed = 1337
        for (i in 0 until 2600) {
            seed = (seed * 1103515245 + 12345) and 0x7fffffff
            val x = (seed % size).toFloat()
            seed = (seed * 1103515245 + 12345) and 0x7fffffff
            val y = (seed % size).toFloat()
            val bright = (seed and 1) == 0
            speckPaint.color = if (bright) Color.argb(18, 255, 255, 255) else Color.argb(24, 0, 25, 12)
            canvas.drawCircle(x, y, 1.4f, speckPaint)
        }

        // Soft radial table highlight + edge vignette
        val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                size * 0.5f,
                size * 0.5f,
                size * 0.72f,
                intArrayOf(
                    Color.argb(36, 95, 210, 145),
                    Color.argb(0, 22, 94, 58),
                    Color.argb(105, 6, 36, 20)
                ),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), vignettePaint)

        return uploadBitmapTexture(bitmap, repeat = false)
    }

    fun createWoodTexture(): Int {
        val size = 256
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val basePaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, size.toFloat(),
                intArrayOf(
                    Color.rgb(92, 56, 34),
                    Color.rgb(74, 43, 24),
                    Color.rgb(98, 60, 36)
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), basePaint)

        // Subtle horizontal wood grain streaks
        val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 2.2f
            style = Paint.Style.STROKE
        }
        for (y in 0 until size step 5) {
            val wave = sin(y * 0.14).toFloat()
            grainPaint.color = if (wave > 0f) Color.argb(26, 40, 20, 10) else Color.argb(22, 165, 115, 75)
            canvas.drawLine(0f, y.toFloat(), size.toFloat(), y + wave * 3.5f, grainPaint)
        }

        return uploadBitmapTexture(bitmap, repeat = true)
    }

    fun createShadowTexture(): Int {
        val size = 128
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                size * 0.5f,
                size * 0.5f,
                size * 0.48f,
                intArrayOf(
                    Color.argb(210, 0, 0, 0),
                    Color.argb(130, 0, 0, 0),
                    Color.argb(0, 0, 0, 0)
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(size * 0.5f, size * 0.5f, size * 0.48f, paint)
        return uploadBitmapTexture(bitmap, repeat = false)
    }

    private fun drawDieFace(
        canvas: Canvas,
        left: Float,
        top: Float,
        size: Float,
        faceValue: Int
    ) {
        val rect = RectF(left, top, left + size, top + size)

        // Soft edge bevel shading around each face
        val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(218, 211, 198)
        }
        canvas.drawRect(rect, edgePaint)

        val innerInset = size * 0.055f
        val innerRect = RectF(
            left + innerInset,
            top + innerInset,
            left + size - innerInset,
            top + size - innerInset
        )
        val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                left + size * 0.44f,
                top + size * 0.40f,
                size * 0.65f,
                intArrayOf(
                    Color.rgb(255, 253, 248),
                    Color.rgb(245, 240, 230),
                    Color.rgb(228, 221, 208)
                ),
                floatArrayOf(0f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(innerRect, size * 0.14f, size * 0.14f, facePaint)

        // Subtle rim border
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = size * 0.015f
            color = Color.argb(45, 110, 100, 88)
        }
        canvas.drawRoundRect(innerRect, size * 0.14f, size * 0.14f, rimPaint)

        // Draw pips
        val pipRadius = if (faceValue == 1) size * 0.115f else size * 0.088f
        val pipColor = if (faceValue == 1) Color.rgb(196, 36, 36) else Color.rgb(30, 36, 46)

        val lo = 0.27f
        val mid = 0.50f
        val hi = 0.73f

        val positions: List<Pair<Float, Float>> = when (faceValue) {
            1 -> listOf(mid to mid)
            2 -> listOf(lo to lo, hi to hi)
            3 -> listOf(lo to lo, mid to mid, hi to hi)
            4 -> listOf(lo to lo, hi to lo, lo to hi, hi to hi)
            5 -> listOf(lo to lo, hi to lo, mid to mid, lo to hi, hi to hi)
            6 -> listOf(lo to lo, hi to lo, lo to mid, hi to mid, lo to hi, hi to hi)
            else -> emptyList()
        }

        val rimHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(115, 255, 255, 255)
        }
        val pipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pipColor
        }
        val pipDepthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(55, 0, 0, 0)
        }

        for ((ux, uy) in positions) {
            val cx = left + ux * size
            val cy = top + uy * size
            // Subtle concave rim highlight below pip
            canvas.drawCircle(cx + pipRadius * 0.08f, cy + pipRadius * 0.10f, pipRadius * 1.04f, rimHighlightPaint)
            // Main pip body
            canvas.drawCircle(cx, cy, pipRadius, pipPaint)
            // Inner recessed shadow toward top-left
            canvas.drawCircle(cx - pipRadius * 0.12f, cy - pipRadius * 0.12f, pipRadius * 0.62f, pipDepthPaint)
        }
    }

    private fun uploadBitmapTexture(bitmap: Bitmap, repeat: Boolean): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        val texId = textures[0]

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)

        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        bitmap.recycle()

        return texId
    }
}
